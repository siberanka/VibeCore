package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.variable.VariableDefinition;
import java.nio.file.Path;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.event.ClickEvent;
import com.google.common.io.ByteStreams;
import com.destroystokyo.paper.profile.PlayerProfile;
import com.siberanka.vibecore.bedrock.FormModel;
import com.siberanka.vibecore.bedrock.FormText;
import java.util.function.IntConsumer;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import com.siberanka.vibecore.shop.ShopCurrency;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.core.task.TaskTracker;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Facts;
import com.siberanka.vibecore.logic.LogicEngine;
import com.siberanka.vibecore.logic.Outcome;
import com.siberanka.vibecore.logic.SideEffects;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ModuleContext;
import com.siberanka.vibecore.runtime.ChatInput;
import com.siberanka.vibecore.shop.QuotaSpec;
import com.siberanka.vibecore.shop.ShopDefinition;
import com.siberanka.vibecore.shop.ShopLedger;
import com.siberanka.vibecore.shop.ShopQuotas;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableValue;
import com.siberanka.vibecore.world.PlayerWorld;
import com.siberanka.vibecore.world.TransactionPlan;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Inventory menus. Every interaction with an open menu is cancelled; only a
 * permitted click on a visible item runs that item's action chain, which
 * re-checks its own conditions and commits its variable changes all or none.
 */
public final class MenuModule implements VibeModule, Listener {

    /** The plugin message channel proxies listen on. */
    public static final String PROXY_CHANNEL = "BungeeCord";

    private static final String SHOP_PERMISSION = "vibecore.shop.open";
    private static final net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer TITLE_SERIALIZER =
            net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.builder().character('\u00a7')
                    .hexColors().useUnusualXRepeatedCharacterHexFormat().build();
    private static final long DEBOUNCE_NANOS = TimeUnit.MILLISECONDS.toNanos(150);
    private static final long FORM_LIFETIME_NANOS = TimeUnit.MINUTES.toNanos(5);

    private final ModuleContext context;
    private final JavaPlugin plugin;
    private final TaskTracker tasks;
    private final Messages messages;
    private final Supplier<Set<String>> allowedCommands;
    private final Map<UUID, MenuSession> sessions = new ConcurrentHashMap<>();

    private final OpenCommands openCommands;
    private final ShopQuotas quotas;
    private final ShopLedger ledger;
    private final Supplier<ZoneId> shopZone;
    private final Supplier<Map<String, ShopCurrency>> currencies;
    private volatile MenuCatalog catalog;

    public MenuModule(ModuleContext context, Supplier<Set<String>> allowedCommands, Supplier<ZoneId> shopZone,
                      Supplier<Map<String, ShopCurrency>> currencies) {
        this.currencies = currencies;
        this.context = context;
        this.shopZone = shopZone;
        this.quotas = new ShopQuotas(() -> context.variables().store(), Clock.systemUTC(), shopZone);
        this.ledger = new ShopLedger(context.plugin().getDataFolder().toPath().resolve("data")
                .resolve("transactions.log"), context.plugin().getLogger());
        this.plugin = context.plugin();
        this.tasks = context.tasks();
        this.messages = context.messages();
        this.allowedCommands = allowedCommands;
        this.openCommands = new OpenCommands(plugin, this::runOpenCommand);
    }

    private VariableStore store() {
        return context.variables().store();
    }

    private LogicEngine engine() {
        return context.variables().engine();
    }

    @Override
    public ModuleId id() {
        return ModuleId.MENU;
    }

    @Override
    public Optional<String> unsupportedReason() {
        return context.variables().running() ? Optional.empty() : Optional.of("variables are not loaded");
    }

    /** Material keys accepted for menu items: existing, non-legacy items other than air. */
    static boolean isItem(String key) {
        Material material = Material.matchMaterial(key);
        return material != null && !material.isLegacy() && material.isItem() && !material.isAir();
    }

    private static int maxStack(String key) {
        Material material = Material.matchMaterial(key);
        return material == null ? 1 : Math.max(1, material.getMaxStackSize());
    }

    private Result<MenuCatalog> loadCatalog() {
        return MenuCatalog.load(plugin.getDataFolder().toPath(), MenuModule::isItem, MenuModule::maxStack,
                allowedCommands.get(), context.variables().definitions(), openCommands::foreign, currencies.get());
    }

    @Override
    public void start() {
        Result<MenuCatalog> loaded = loadCatalog();
        if (!loaded.isAccepted()) {
            logProblems("Menu files rejected", loaded.problems());
            throw new IllegalStateException("menu files are invalid");
        }
        Result<Integer> declared = declareQuotas(loaded.orThrow());
        if (!declared.isAccepted()) {
            logProblems("Shop limits could not be set up", declared.problems());
            throw new IllegalStateException("shop limits could not be declared");
        }
        catalog = loaded.orThrow();
        syncOpenCommands();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info("Loaded " + catalog.menus().size() + " menu(s)");
    }

    @Override
    public void stop() {
        closeAll();
        openCommands.clear();
        HandlerList.unregisterAll(this);
        context.chatInput().cancel(this);
    }

    @Override
    public List<Problem> validate(Path candidate, Map<Identifier, VariableDefinition> variables) {
        return MenuCatalog.load(candidate, MenuModule::isItem, MenuModule::maxStack, allowedCommands.get(),
                variables, openCommands::foreign, currencies.get()).problems();
    }

    @Override
    public List<Problem> reload() {
        Result<MenuCatalog> loaded = loadCatalog();
        if (!loaded.isAccepted()) {
            return loaded.problems();
        }
        Result<Integer> declared = declareQuotas(loaded.orThrow());
        if (!declared.isAccepted()) {
            return declared.problems();
        }
        closeAll();
        context.chatInput().cancel(this);
        catalog = loaded.orThrow();
        syncOpenCommands();
        return List.of();
    }

    /**
     * Declares the hidden counters of shop limits and stock to the variable store, so they are saved with the
     * other persistent values, keep their numbers across reloads and never clash with user variables.
     */
    private Result<Integer> declareQuotas(MenuCatalog loaded) {
        List<QuotaSpec> specs = loaded.shopCatalog().quotas();
        Result<Integer> declared = context.variables().registerGenerated("shops",
                specs.stream().map(QuotaSpec::definition).toList());
        if (declared.isAccepted()) {
            quotas.replace(specs);
        }
        return declared;
    }

    /** Limits and stock of the loaded shops. */
    public ShopQuotas quotas() {
        return quotas;
    }

    /** The time zone that day and week boundaries of shop limits follow. */
    public ZoneId shopZone() {
        return shopZone.get();
    }

    /** The log of completed shop transactions. */
    public ShopLedger ledger() {
        return ledger;
    }

    private void syncOpenCommands() {
        Map<String, Identifier> wanted = new java.util.TreeMap<>();
        catalog.menus().values().forEach(menu -> menu.openCommands().forEach(name -> wanted.put(name, menu.id())));
        openCommands.replace(wanted);
    }

    /** Runs a menu's open-command: same checks as {@code /vibecore menu open}, for the sender only. */
    private void runOpenCommand(CommandSender sender, Identifier id, List<String> words) {
        MenuDefinition menu = catalog.menu(id).orElse(null);
        if (menu == null) {
            messages.send(sender, "menu.unknown", "menu", id.toString());
            return;
        }
        if (!(sender instanceof Player viewer)) {
            messages.send(sender, "menu.console-target");
            return;
        }
        if (!mayOpenByCommand(sender, menu)) {
            messages.send(sender, "command.no-permission");
            return;
        }
        Result<MenuArguments> arguments = MenuArguments.sanitize(words);
        if (!arguments.isAccepted()) {
            messages.send(sender, "menu.args-invalid", "reason", arguments.problems().getFirst().detail());
            return;
        }
        openFor(sender, viewer, menu, arguments.orThrow());
    }

    /** Opens a menu for a viewer and tells the sender why it did not open. */
    public void openFor(CommandSender sender, Player viewer, MenuDefinition menu, MenuArguments arguments) {
        openFor(sender, viewer, menu, arguments, 0);
    }

    /** Opens a menu on a 0-based page, which is kept inside the pages the viewer can see. */
    public void openFor(CommandSender sender, Player viewer, MenuDefinition menu, MenuArguments arguments, int page) {
        Result<MenuSession> opened = open(viewer, menu.id(), arguments, page, null);
        boolean self = viewer.equals(sender);
        if (opened.isAccepted()) {
            if (!self) {
                messages.send(sender, "menu.opened-for", "menu", menu.id().toString(), "player", viewer.getName());
            }
            return;
        }
        String code = opened.problems().getFirst().code();
        if (code.equals("no-permission") || code.equals("condition")) {
            messages.send(sender, self ? "menu.denied" : "menu.target-denied", "player", viewer.getName());
        } else if (!self) {
            messages.send(sender, "menu.action-error");
        }
    }

    private void closeAll() {
        for (MenuSession session : List.copyOf(sessions.values())) {
            Player viewer = plugin.getServer().getPlayer(session.viewer());
            if (viewer != null && viewer.getOpenInventory().getTopInventory().getHolder(false) == session) {
                viewer.closeInventory();
            }
            if (session.form()) {
                context.bedrock().close(session.viewer());
            }
            finish(session, viewer);
        }
    }

    public Collection<MenuDefinition> menus() {
        return catalog.menus().values();
    }

    public Optional<MenuDefinition> menu(Identifier id) {
        return catalog.menu(id);
    }

    /** Shops by id, from the {@code shops/} folder. */
    public Collection<ShopDefinition> shops() {
        return catalog.shopCatalog().shops().values();
    }

    public Optional<ShopDefinition> shop(Identifier id) {
        return Optional.ofNullable(catalog.shopCatalog().shops().get(id));
    }

    /**
     * Whether a command sender may open this menu. A shop's menu needs the shop permission as well,
     * however it is asked for.
     */
    public boolean mayOpenByCommand(CommandSender sender, MenuDefinition menu) {
        return allowed(shopMenuIds(), menu, sender::hasPermission);
    }

    /** The menus generated for the shops, and their hub. */
    private Set<Identifier> shopMenuIds() {
        Set<Identifier> shopMenus = new HashSet<>();
        hubMenu().ifPresent(hub -> shopMenus.add(hub.id()));
        shops().forEach(shop -> shopMenu(shop).ifPresent(found -> shopMenus.add(found.id())));
        return shopMenus;
    }

    /** The one rule for opening and using a menu: its own permission, and the shop permission for shops. */
    static boolean allowed(Set<Identifier> shopMenus, MenuDefinition menu, Predicate<String> has) {
        return (!shopMenus.contains(menu.id()) || has.test(SHOP_PERMISSION))
                && menu.permissionNode().map(has::test).orElse(true);
    }

    /** The generated menu of a shop. */
    public Optional<MenuDefinition> shopMenu(ShopDefinition shop) {
        return catalog.menu(new Identifier(Identifier.DEFAULT_NAMESPACE, "shops/" + shop.id().path()));
    }

    /** The category hub, when at least one shop declares a category. */
    public Optional<MenuDefinition> hubMenu() {
        Identifier hub = catalog.shopCatalog().hub();
        return hub == null ? Optional.empty() : catalog.menu(hub);
    }


    /** Checked when a menu opens, from a command, an effect, the hub or a screen, and again on each click. */
    public boolean mayOpen(Player viewer, MenuDefinition menu) {
        return allowed(shopMenuIds(), menu, viewer::hasPermission);
    }

    public Optional<MenuSession> session(UUID viewer) {
        return Optional.ofNullable(sessions.get(viewer));
    }

    /** Opens a menu after checking its permission, open condition and open actions for the viewer. */
    public Result<MenuSession> open(Player viewer, Identifier id) {
        return open(viewer, id, MenuArguments.NONE);
    }

    /** Opens a menu whose text can use the given command arguments. */
    public Result<MenuSession> open(Player viewer, Identifier id, MenuArguments arguments) {
        return open(viewer, id, arguments, 0, null);
    }

    /**
     * Opens a menu on a 0-based page.
     *
     * @param origin the menu and page the viewer came from, or null
     */
    public Result<MenuSession> open(Player viewer, Identifier id, MenuArguments arguments, int page,
                                    MenuSession.Origin origin) {
        MenuDefinition menu = catalog.menu(id).orElse(null);
        if (menu == null) {
            return Result.rejected(id.toString(), "unknown-menu", "no such menu");
        }
        if (!mayOpen(viewer, menu)) {
            return Result.rejected(id.toString(), "no-permission", "viewer may not open this menu");
        }
        if (menu.openCondition() != null) {
            Result<Boolean> allowed = engine().test(menu.openCondition(),
                    VariableContext.player(viewer.getUniqueId()), LogicEngine.Limits.DEFAULT, context.world(viewer, catalog.currencies()));
            if (!allowed.isAccepted()) {
                logProblems("Open condition of " + id + " could not be evaluated", allowed.problems());
                return Result.rejected(allowed.problems());
            }
            if (!allowed.orThrow()) {
                return Result.rejected(id.toString(), "condition", "open condition is not met");
            }
        }
        MenuSession session = new MenuSession(viewer.getUniqueId(), menu, arguments, origin);
        VariableContext variables = VariableContext.session(viewer.getUniqueId(), session.id());
        if (!menu.onOpen().isEmpty()) {
            PlayerWorld world = context.world(viewer, catalog.currencies());
            Outcome outcome = engine().run(menu.onOpen(), variables, LogicEngine.Limits.DEFAULT, world, world);
            if (!(outcome instanceof Outcome.Committed committed)) {
                store().closeSession(session.id());
                report(viewer, menu, outcome);
                return Result.rejected(id.toString(), "on-open", "open actions did not complete");
            }
            perform(viewer, session, committed.effects(), false);
        }
        layout(session, viewer);
        session.setPage(page);
        session.attach(renderTitle(viewer, arguments, session));
        draw(session, viewer);
        boolean bedrock = context.bedrock().player(viewer.getUniqueId());
        if (bedrock) {
            session.showAsForm();
        }
        MenuSession previous = sessions.put(viewer.getUniqueId(), session);
        if (previous != null && previous.form()) {
            // a form leaves no close event behind, so the session it replaces ends here
            finish(previous, viewer);
        }
        if (bedrock) {
            // no inventory opens, so what an opening inventory ends is ended here
            context.chatInput().cancelViewer(viewer.getUniqueId());
            viewer.closeInventory();
            present(session, viewer);
        } else {
            viewer.openInventory(session.getInventory());
        }
        return Result.accepted(session);
    }

    /** Sends the form of what the session's inventory would show. */
    private void present(MenuSession session, Player viewer) {
        List<MenuForms.Entry> entries = new ArrayList<>();
        Set<MenuItem> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (int slot = 0; slot < session.menu().size(); slot++) {
            MenuItem item = session.item(slot);
            ItemStack stack = session.getInventory().getItem(slot);
            if (item == null || stack == null || !seen.add(item)) {
                continue;
            }
            ItemMeta meta = stack.getItemMeta();
            List<ClickChannel> clicks = MenuForms.clicks(item);
            if (clicks.isEmpty() && (meta == null || meta.isHideTooltip())) {
                continue;
            }
            Component name = meta == null ? null : meta.displayName();
            List<Component> lore = meta == null ? null : meta.lore();
            entries.add(new MenuForms.Entry(slot, item,
                    name == null ? FormText.readable(stack.getType().translationKey()) : formText(viewer, name),
                    lore == null ? List.of() : lore.stream().map(line -> formText(viewer, line)).toList(), clicks));
        }
        String title = MenuPlaceholders.expand(session.menu().title(), placeholders(viewer, session));
        MenuForms.Page page = MenuForms.menu(formText(viewer, context.text().render(MenuArguments.rewrite(title), viewer,
                context.world(viewer, catalog.currencies()), session.id(), session.arguments().resolver())),
                entries);
        send(session, viewer, page.form(), index -> {
            MenuForms.Entry entry = index < page.buttons().size() ? page.buttons().get(index) : null;
            if (entry == null) {
                finish(session, viewer);
            } else if (entry.clicks().size() == 1) {
                press(viewer, session, entry, entry.clicks().getFirst());
            } else {
                choose(viewer, session, entry);
            }
        });
    }

    /** Text for a form, with the pack characters only when the reader's client has them. */
    private String formText(Player viewer, Component component) {
        boolean lacking = context.bedrock().lacksGlyphs(viewer.getUniqueId());
        return FormText.of(component, point -> !lacking && context.glyphs().isGlyph(point));
    }

    /** Asks which of an item's click kinds is meant. */
    private void choose(Player viewer, MenuSession session, MenuForms.Entry entry) {
        var form = MenuForms.clicks(entry,
                click -> messages.template(viewer, "bedrock.click." + click.key()),
                messages.template(viewer, "bedrock.back"));
        send(session, viewer, form, index -> {
            if (index < entry.clicks().size()) {
                press(viewer, session, entry, entry.clicks().get(index));
            } else {
                draw(session, viewer);
                present(session, viewer);
            }
        });
    }

    /** Sends one form; only the first answer to the latest form of a session is acted on. */
    private void send(MenuSession session, Player viewer, FormModel form, IntConsumer answered) {
        int number = session.nextForm();
        long sent = System.nanoTime();
        boolean shown = context.bedrock().send(viewer.getUniqueId(), form,
                index -> tasks.runOnMain(() -> {
                    if (!viewer.isOnline() || sessions.get(viewer.getUniqueId()) != session || !session.awaits(number)) {
                        return;
                    }
                    session.nextForm();
                    if (index < 0 || System.nanoTime() - sent > FORM_LIFETIME_NANOS) {
                        messages.send(viewer, "bedrock.form-expired");
                        finish(session, viewer);
                        return;
                    }
                    answered.accept(index);
                }),
                () -> tasks.runOnMain(() -> {
                    if (sessions.get(viewer.getUniqueId()) == session && session.awaits(number)) {
                        finish(session, viewer);
                    }
                }));
        if (!shown) {
            messages.send(viewer, "bedrock.form-failed");
            finish(session, viewer);
        }
    }

    /** A form button: the same checks and effects as an inventory click, then the form again. */
    private void press(Player viewer, MenuSession session, MenuForms.Entry entry, ClickChannel click) {
        long forms = context.bedrock().formsSent(viewer.getUniqueId());
        if (session.item(entry.slot()) == entry.item()) {
            activate(viewer, session, entry.item(), click);
        }
        // two ticks: navigation effects run on the next tick and replace or end this session
        tasks.runLater(() -> {
            if (viewer.isOnline() && sessions.get(viewer.getUniqueId()) == session && !session.isClosed()) {
                if (context.bedrock().formsSent(viewer.getUniqueId()) != forms) {
                    // the click opened another interface as a form, which stays on screen
                    finish(session, viewer);
                    return;
                }
                draw(session, viewer);
                present(session, viewer);
            }
        }, 2);
    }

    private Component render(String template, Player viewer, MenuSession session) {
        return render(template, viewer, session, session == null ? MenuArguments.NONE : session.arguments());
    }

    private Component render(String template, Player viewer, MenuSession session, MenuArguments arguments) {
        return render(template, viewer, session, arguments, null);
    }

    private Component render(String template, Player viewer, MenuSession session, MenuArguments arguments,
                             TransactionPlan plan) {
        String expanded = MenuPlaceholders.expand(template, placeholders(viewer, session));
        if (plan != null && expanded.contains("{sale-total}")) {
            expanded = expanded.replace("{sale-total}", saleTotal(viewer, plan));
        }
        return context.text().render(MenuArguments.rewrite(expanded), viewer, context.world(viewer, catalog.currencies()),
                session == null ? null : session.id(), arguments.resolver());
    }

    /** The first title, rendered with the real page and page count of the entries this viewer can see. */
    private Component renderTitle(Player viewer, MenuArguments arguments, MenuSession session) {
        MenuPlaceholders.Context first = placeholders(viewer, session.page(), session.pageCount(), 1);
        String expanded = MenuPlaceholders.expand(session.menu().title(), first);
        return backed(session.menu(), viewer, context.text().render(MenuArguments.rewrite(expanded), viewer,
                context.world(viewer, catalog.currencies()), null, arguments.resolver()));
    }

    /** Puts the menu's background, if it has one and the viewer can show it, in front of the title. */
    private Component backed(MenuDefinition menu, Player viewer, Component title) {
        return menu.background() == null ? title
                : context.glyphs().behind(menu.background(), viewer.getUniqueId(), title);
    }

    private MenuPlaceholders.Context placeholders(Player viewer, MenuSession session) {
        return placeholders(viewer, session == null ? 0 : session.page(), session == null ? 1 : session.pageCount(),
                session == null ? 1 : session.quantity());
    }

    private MenuPlaceholders.Context placeholders(Player viewer, int page, int pages, int quantity) {
        return new MenuPlaceholders.Context(page + 1, pages, quantity,
                messages.localeOf(viewer),
                key -> {
                    try {
                        return messages.template(viewer, key);
                    } catch (IllegalArgumentException unknown) {
                        return null;
                    }
                },
                MenuModule::itemName,
                reference -> quotas.text(reference, viewer.getUniqueId(), key -> {
                    try {
                        return messages.template(viewer, key);
                    } catch (IllegalArgumentException unknown) {
                        return null;
                    }
                }), catalog.currencies());
    }

    /** MiniMessage for the translated name of a material, falling back to its key. */
    private static String itemName(String key) {
        Material material = Material.matchMaterial(key);
        return material == null ? key : "<lang:" + material.translationKey() + ">";
    }

    private Facts facts(MenuSession session, Player viewer) {
        return new SessionFacts(session, quotas.facts(viewer.getUniqueId(), context.world(viewer, catalog.currencies())));
    }

    private boolean test(Condition condition, VariableContext variables, MenuSession session, Player viewer) {
        if (condition == null) {
            return true;
        }
        Result<Boolean> result = engine().test(condition, variables, LogicEngine.Limits.DEFAULT, facts(session, viewer));
        if (!result.isAccepted()) {
            // a shop without an economy is a normal state, not a defect to log on every redraw
            if (!result.problems().getFirst().code().equals("economy-missing")) {
                logProblems("Condition in " + session.menu().id() + " could not be evaluated", result.problems());
            }
            return false;
        }
        return result.orThrow();
    }

    private void draw(MenuSession session, Player viewer) {
        VariableContext variables = VariableContext.session(viewer.getUniqueId(), session.id());
        MenuDefinition menu = session.menu();
        session.getInventory().clear();
        for (MenuItem item : menu.items()) {
            drawItem(session, viewer, variables, item, item.slots());
        }
        if (menu.pages() != null) {
            layout(session, viewer);
            if (session.pageCountChanged()) {
                refreshTitle(session, viewer);
            }
            session.drawn().forEach((slot, entry) -> drawItem(session, viewer, variables, entry, List.of(slot)));
        }
    }

    /**
     * Cuts the pages from the entries this viewer can see right now. An entry hidden by a permission or a
     * visible condition leaves no gap: the entries after it move up, and the page count follows.
     */
    private void layout(MenuSession session, Player viewer) {
        MenuDefinition menu = session.menu();
        if (menu.pages() == null) {
            return;
        }
        VariableContext variables = VariableContext.session(viewer.getUniqueId(), session.id());
        session.layout(menu.pages().entries().stream()
                .filter(entry -> test(entry.visible(), variables, session, viewer)).toList());
    }

    private void drawItem(MenuSession session, Player viewer, VariableContext variables, MenuItem item,
                          List<Integer> slots) {
        if (!test(item.visible(), variables, session, viewer)) {
            return;
        }
        ItemLook look = item.base();
        for (MenuItem.State state : item.states()) {
            if (test(state.when(), variables, session, viewer)) {
                look = state.look().over(item.base());
                break;
            }
        }
        ItemStack stack = build(look, viewer, session);
        for (int slot : slots) {
            session.getInventory().setItem(slot, stack.clone());
        }
    }

    /**
     * Re-renders the title of an open paginated menu, whose title may show the page number. Paper has
     * no non-deprecated way to retitle an open inventory in 1.21.4, and the legacy setter drops fonts, so a
     * title with a background or glyphs is shown by reopening the same session with a new inventory.
     */
    // 1.21.4 offers no component-based retitling of an open view; only the legacy string setter exists
    @SuppressWarnings("deprecation")
    private void refreshTitle(MenuSession session, Player viewer) {
        if (session.menu().pages() == null || session.isClosed()
                || viewer.getOpenInventory().getTopInventory().getHolder(false) != session) {
            return;
        }
        if (!session.menu().fontTitle()) {
            viewer.getOpenInventory().setTitle(TITLE_SERIALIZER.serialize(render(session.menu().title(), viewer, session)));
        } else if (session.scheduleReopen()) {
            // next tick: an inventory must not be opened from inside its own click event
            tasks.runLater(() -> reopen(session, viewer), 1);
        }
    }

    private void reopen(MenuSession session, Player viewer) {
        session.reopened();
        if (session.isClosed() || !viewer.isOnline()
                || viewer.getOpenInventory().getTopInventory().getHolder(false) != session) {
            return;
        }
        layout(session, viewer);
        session.attach(backed(session.menu(), viewer, render(session.menu().title(), viewer, session)));
        draw(session, viewer);
        // closing the replaced inventory is ignored: it no longer belongs to the session
        viewer.openInventory(session.getInventory());
    }

    private ItemStack build(ItemLook look, Player viewer, MenuSession session) {
        Material material = Material.matchMaterial(look.material());
        ItemStack stack = new ItemStack(material == null ? Material.BARRIER : material, look.amount());
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (look.name() != null) {
                meta.displayName(plain(render(look.name(), viewer, session)));
            }
            if (!look.lore().isEmpty()) {
                List<Component> lore = new ArrayList<>();
                look.lore().forEach(line -> lore.add(plain(render(line, viewer, session))));
                meta.lore(lore);
            }
            if (Boolean.TRUE.equals(look.glow())) {
                meta.setEnchantmentGlintOverride(true);
            }
            if (look.model() != null && context.glyphs().showsModel(look.model(), viewer.getUniqueId())) {
                meta.setItemModel(NamespacedKey.fromString(look.model()));
            }
            if (look.customModelData() != null) {
                meta.setCustomModelData(look.customModelData());
            }
            if (Boolean.TRUE.equals(look.hideTooltip())) {
                meta.setHideTooltip(true);
            }
            if (look.head() != null && meta instanceof SkullMeta skull) {
                skull.setPlayerProfile(profile(look.head(), viewer));
            }
            meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP, ItemFlag.HIDE_ENCHANTS);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static PlayerProfile profile(String head, Player viewer) {
        if (head.equals(HeadSpec.VIEWER)) {
            return viewer.getPlayerProfile();
        }
        UUID id = HeadSpec.uuid(head);
        if (id != null) {
            return viewer.getServer().createProfile(id);
        }
        PlayerProfile profile = viewer.getServer().createProfile(
                UUID.nameUUIDFromBytes(head.getBytes(StandardCharsets.UTF_8)), "VibeCore");
        profile.setProperty(new ProfileProperty("textures", head));
        return profile;
    }

    private static Component plain(Component component) {
        return Component.empty().decoration(TextDecoration.ITALIC, false).append(component);
    }

    private static ClickChannel channel(org.bukkit.event.inventory.ClickType click) {
        return switch (click) {
            case LEFT -> ClickChannel.LEFT;
            case RIGHT -> ClickChannel.RIGHT;
            case SHIFT_LEFT -> ClickChannel.SHIFT_LEFT;
            case SHIFT_RIGHT -> ClickChannel.SHIFT_RIGHT;
            case MIDDLE -> ClickChannel.MIDDLE;
            default -> null;
        };
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof MenuSession session)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player viewer) || sessions.get(viewer.getUniqueId()) != session
                || event.getClickedInventory() != session.getInventory()) {
            return;
        }
        ClickChannel channel = channel(event.getClick());
        MenuItem item = channel == null ? null : session.item(event.getSlot());
        if (item != null && !item.actionsFor(channel).isEmpty()) {
            activate(viewer, session, item, channel);
        }
    }

    /** Runs what a permitted click on a visible item does. */
    private void activate(Player viewer, MenuSession session, MenuItem item, ClickChannel channel) {
        VariableContext variables = VariableContext.session(viewer.getUniqueId(), session.id());
        if (!test(item.visible(), variables, session, viewer)
                || !session.tryBeginClick(System.nanoTime(), DEBOUNCE_NANOS)) {
            return;
        }
        try {
            if (!mayOpen(viewer, session.menu())) {
                messages.send(viewer, "menu.denied");
                tasks.runLater(() -> closeIfCurrent(viewer, session), 1);
                return;
            }
            PlayerWorld world = context.world(viewer, catalog.currencies());
            SideEffects scaled = effects -> transact(viewer, session, world, effects);
            Outcome outcome = engine().run(item.actionsFor(channel), variables, LogicEngine.Limits.DEFAULT,
                    facts(session, viewer), scaled);
            if (outcome instanceof Outcome.Committed committed) {
                record(viewer, world, committed.effects());
                perform(viewer, session, committed.effects(), true, world.lastPlan().orElse(null));
            } else {
                report(viewer, session.menu(), outcome);
            }
            if (!session.isClosed()) {
                draw(session, viewer);
            }
        } finally {
            session.endClick();
        }
    }

    /**
     * The money, item and limit part of one click. The limits and stock are checked first, then the money and
     * items move, and only then the counters are written in one atomic write; when that write fails, the
     * transfer is taken back, so a purchase never goes through without being counted nor is counted without
     * going through.
     */
    private Result<SideEffects.Undo> transact(Player viewer, MenuSession session, PlayerWorld world,
                                              List<Action.Emit> effects) {
        Result<List<Action.Emit>> amounts = QuantityScaling.scale(effects, session.quantity());
        if (!amounts.isAccepted()) {
            return Result.rejected(amounts.problems());
        }
        Result<SideEffects.Undo> result = quotas.transact(viewer.getUniqueId(), amounts.orThrow(), world::perform,
                problem -> quotaRefusal(viewer, problem), messages.template(viewer, "shop.msg.limit-failed"));
        if (result.isAccepted() && (!ShopQuotas.claims(amounts.orThrow()).isEmpty()
                || world.lastPlan().stream().flatMap(plan -> plan.currencies().keySet().stream())
                .map(catalog.currencies()::get).anyMatch(currency -> currency.backing()
                        instanceof ShopCurrency.Variable))) {
            // limits and stock are worth a prompt save, so a crash cannot hand a player a second purchase
            context.variables().saveSoon();
        }
        return result;
    }

    /** The message for a refused limit or stock, with the bundles left and the time until it resets. */
    private String quotaRefusal(Player viewer, Problem problem) {
        String key = switch (problem.code()) {
            case "stock" -> "shop.msg.out-of-stock";
            case "buy-limit" -> "shop.msg.limit-buy";
            case "sell-limit" -> "shop.msg.limit-sell";
            default -> "shop.msg.limit-failed";
        };
        String reset = "";
        Result<Identifier> parsed = Identifier.parse("key", problem.path());
        Identifier quota = parsed.isAccepted() ? parsed.orThrow() : null;
        Optional<ShopQuotas.View> view = quota == null ? Optional.empty() : quotas.view(quota, viewer.getUniqueId());
        if (view.isPresent() && view.get().resetAt() != null) {
            long seconds = Math.max(1, java.time.Duration.between(java.time.Instant.now(), view.get().resetAt()).toSeconds());
            reset = messages.template(viewer, "shop.quota.reset").replace("{0}", ShopQuotas.format(seconds));
        }
        return messages.template(viewer, key).replace("<left>", problem.detail()).replace("<reset>", reset);
    }

    /** Writes the shop transactions of a committed click to the transaction log. */
    private void record(Player viewer, PlayerWorld world, List<Action.Emit> effects) {
        var plan = world.lastPlan();
        for (Action.Emit effect : effects) {
            if (!effect.type().equals("shop-trade") || plan.isEmpty()) {
                continue;
            }
            Map<String, String> arguments = effect.arguments();
            boolean buying = arguments.get("kind").equals("buy");
            Map<String, Integer> moved = buying ? plan.get().itemGive() : plan.get().itemTake();
            String currency = arguments.getOrDefault("currency", "vault");
            var payment = plan.get().payment(currency);
            BigDecimal price = buying ? payment.take() : payment.give();
            String material = moved.keySet().stream().findFirst().orElse("-");
            long amount = moved.values().stream().mapToLong(Integer::longValue).sum();
            ledger.append(new ShopLedger.Trade(java.time.Instant.now(), viewer.getUniqueId(), viewer.getName(),
                    arguments.get("shop"), arguments.get("entry"), arguments.get("kind"), material, amount, price, currency));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof MenuSession) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder(false) instanceof MenuSession session
                && event.getInventory().equals(session.getInventory())) {
            finish(session, event.getPlayer() instanceof Player player ? player : null);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        UUID viewer = event.getPlayer().getUniqueId();
        MenuSession session = sessions.get(viewer);
        if (session != null) {
            finish(session, event.getPlayer());
        }
    }

    /** An inventory closes by itself on death and on a world change; a form session has to be ended. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        endForm(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        endForm(event.getPlayer());
    }

    private void endForm(Player viewer) {
        MenuSession session = sessions.get(viewer.getUniqueId());
        if (session != null && session.form()) {
            context.bedrock().close(viewer.getUniqueId());
            finish(session, viewer);
        }
    }

    /** Ends a session exactly once: runs its close actions, then drops its session values. */
    private void finish(MenuSession session, Player viewer) {
        if (!session.close()) {
            return;
        }
        sessions.remove(session.viewer(), session);
        List<Action> onClose = session.menu().onClose();
        if (!onClose.isEmpty()) {
            VariableContext variables = VariableContext.session(session.viewer(), session.id());
            Outcome outcome;
            if (viewer != null) {
                PlayerWorld world = context.world(viewer, catalog.currencies());
                outcome = engine().run(onClose, variables, LogicEngine.Limits.DEFAULT, world, world);
            } else {
                outcome = engine().run(onClose, variables, LogicEngine.Limits.DEFAULT, context.panel()::fact, effects ->
                        TransactionPlan.of(effects).empty() ? SideEffects.NONE.perform(effects)
                                : Result.rejected("on-close", "viewer-offline", "money and items need the viewer"));
            }
            if (viewer != null && viewer.isOnline()) {
                if (outcome instanceof Outcome.Committed committed) {
                    perform(viewer, session, committed.effects(), false);
                } else {
                    report(viewer, session.menu(), outcome);
                }
            }
        }
        store().closeSession(session.id());
    }

    private void closeIfCurrent(Player viewer, MenuSession session) {
        if (session.form()) {
            if (sessions.get(viewer.getUniqueId()) == session) {
                finish(session, viewer);
            }
        } else if (viewer.isOnline() && viewer.getOpenInventory().getTopInventory().getHolder(false) == session) {
            viewer.closeInventory();
        }
    }

    /**
     * Performs committed effects. Navigation effects run on the next tick and
     * only from clicks, so open and close actions can never reopen a menu.
     */
    private void perform(Player viewer, MenuSession session, List<Action.Emit> effects, boolean navigation) {
        perform(viewer, session, effects, navigation, null);
    }

    private void perform(Player viewer, MenuSession session, List<Action.Emit> effects, boolean navigation,
                         TransactionPlan plan) {
        for (Action.Emit effect : effects) {
            Map<String, String> arguments = effect.arguments();
            switch (effect.type()) {
                case "admin" -> context.panel().effect(viewer, arguments);
                case "hud-element", "hud-animation" ->
                        context.hud().get().ifPresent(hud -> hud.effect(viewer, effect.type(), arguments));
                case "message" -> viewer.sendMessage(render(arguments.get("text"), viewer, session,
                        session == null ? MenuArguments.NONE : session.arguments(), plan));
                case "sound" -> viewer.playSound(viewer.getLocation(), arguments.get("sound"),
                        MenuEffect.number(arguments.get("volume"), 1f), MenuEffect.number(arguments.get("pitch"), 1f));
                case "close" -> {
                    if (navigation) {
                        tasks.runLater(() -> closeIfCurrent(viewer, session), 1);
                    }
                }
                case "open" -> {
                    if (navigation) {
                        Identifier target = Identifier.parse("menu", arguments.get("menu")).orThrow();
                        int page = openPage(session, target, arguments.get("page"));
                        MenuSession.Origin from = new MenuSession.Origin(session.menu().id(), session.page());
                        tasks.runLater(() -> {
                            if (viewer.isOnline() && sessions.get(viewer.getUniqueId()) == session) {
                                Result<MenuSession> opened = open(viewer, target, MenuArguments.NONE, page, from);
                                if (!opened.isAccepted() && opened.problems().getFirst().code().equals("no-permission")) {
                                    messages.send(viewer, "menu.denied");
                                }
                            }
                        }, 1);
                    }
                }
                case "page" -> {
                    if (navigation && session.turn(arguments.get("to"))) {
                        refreshTitle(session, viewer);
                    }
                }
                case "quantity" -> {
                    if (navigation) {
                        session.setQuantity(arguments.containsKey("set") ? Integer.parseInt(arguments.get("set"))
                                : session.quantity() + Integer.parseInt(arguments.get("add")));
                    }
                }
                case "command" -> runCommand(viewer, session, arguments);
                case "link" -> {
                    if (navigation) {
                        viewer.sendMessage(render(arguments.get("text"), viewer, session,
                                session == null ? MenuArguments.NONE : session.arguments(), plan)
                                .clickEvent(ClickEvent.openUrl(arguments.get("url")))
                                .hoverEvent(HoverEvent.showText(Component.text(arguments.get("url")))));
                    }
                }
                case "connect" -> {
                    if (navigation) {
                        // the proxy answers this channel; without one the player simply stays
                        var message = ByteStreams.newDataOutput();
                        message.writeUTF("Connect");
                        message.writeUTF(arguments.get("server"));
                        viewer.sendPluginMessage(context.plugin(), PROXY_CHANNEL, message.toByteArray());
                    }
                }
                case "input" -> {
                    if (navigation) {
                        requestInput(viewer, session, arguments);
                    }
                }
                default -> {
                    // refresh: the menu is redrawn after every committed click
                }
            }
        }
    }

    private String saleTotal(Player viewer, TransactionPlan plan) {
        var totals = new java.util.ArrayList<String>();
        if (plan.moneyGive().signum() > 0) {
            totals.add(formatAmount(plan.moneyGive(), "vault", messages.localeOf(viewer)));
        }
        plan.currencies().forEach((id, payment) -> {
            if (payment.give().signum() > 0) {
                totals.add(formatAmount(payment.give(), id, messages.localeOf(viewer)));
            }
        });
        return net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(String.join(", ", totals));
    }

    public String formatAmount(BigDecimal amount, String id, String locale) {
        var currency = catalog.currencies().get(id);
        if (currency == null) {
            return MoneyFormat.format(amount, locale) + ("vault".equals(id) ? "" : " " + id);
        }
        return currency.symbol() + MoneyFormat.format(amount, locale, currency.decimals())
                + (currency.symbol().isEmpty() && !"vault".equals(id) ? " " + currency.name() : "");
    }

    /**
     * The 0-based page an {@code open} effect asks for: a number from 1, or {@code return} for the page this
     * session was opened from when it was opened from the target menu.
     */
    private static int openPage(MenuSession session, Identifier target, String page) {
        if (page == null) {
            return 0;
        }
        if (page.equals("return")) {
            MenuSession.Origin origin = session.origin();
            return origin != null && origin.menu().equals(target) ? origin.page() : 0;
        }
        return Integer.parseInt(page) - 1;
    }

    /**
     * Runs an owner-written command after the chain committed. Console commands
     * are logged with the menu and viewer for auditing; player commands run with
     * the viewer's own permissions only.
     */
    private void runCommand(Player viewer, MenuSession session, Map<String, String> arguments) {
        MenuDefinition menu = session.menu();
        CommandTemplate template = CommandTemplate.parse("run", arguments.get("run")).orThrow();
        if (!allowedCommands.get().contains(template.root())) {
            plugin.getLogger().warning("Menu " + menu.id() + " tried to run '" + template.root()
                    + "', which is no longer allowed");
            return;
        }
        VariableContext variables = VariableContext.session(viewer.getUniqueId(), session.id());
        Result<String> line = template.render(viewer.getName(), viewer.getUniqueId(), key -> store().get(key, variables));
        if (!line.isAccepted()) {
            logProblems("Command in " + menu.id() + " was not run", line.problems());
            return;
        }
        if ("console".equals(arguments.get("as"))) {
            if (context.panel().runAsViewer(template.root(), viewer, line.orThrow())) {
                return;
            }
            plugin.getLogger().info("Menu " + menu.id() + " runs console command for " + viewer.getName() + ": "
                    + line.orThrow());
            plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), line.orThrow());
        } else {
            viewer.performCommand(line.orThrow());
        }
    }

    private void requestInput(Player viewer, MenuSession session, Map<String, String> arguments) {
        Identifier variable = Identifier.parse("var", arguments.get("var")).orThrow();
        int seconds = (int) Double.parseDouble(arguments.getOrDefault("timeout", "30"));
        tasks.runLater(() -> {
            if (!viewer.isOnline() || sessions.get(viewer.getUniqueId()) != session) {
                return;
            }
            closeIfCurrent(viewer, session);
            context.chatInput().request(viewer, this, render(arguments.get("prompt"), viewer, null), seconds,
                    (text, movedOn) -> completeInput(viewer, session.menu().id(), variable, text, movedOn));
        }, 1);
    }

    private void completeInput(Player viewer, Identifier menuId, Identifier variable, String text, boolean movedOn) {
        MenuDefinition menu = catalog.menu(menuId).orElse(null);
        if (menu == null || !mayOpen(viewer, menu)) {
            return;
        }
        if (ChatInput.cancelled(text)) {
            messages.send(viewer, "menu.input-cancelled");
        } else {
            var stored = ChatInput.validate(text, 256, null)
                    .flatMap(plain -> store().definition(variable).flatMap(definition -> definition.parse(plain)))
                    .flatMap(value -> store().set(variable, VariableContext.player(viewer.getUniqueId()), value));
            if (!stored.isAccepted()) {
                messages.send(viewer, "menu.input-invalid", "reason", stored.problems().getFirst().detail());
            }
        }
        MenuSession current = sessions.get(viewer.getUniqueId());
        if (current != null) {
            // opened after the answer was sent: it stays, and shows the new value
            if (!current.form()) {
                draw(current, viewer);
            }
        } else if (!movedOn) {
            open(viewer, menuId);
        }
    }

    private void report(Player viewer, MenuDefinition menu, Outcome outcome) {
        switch (outcome) {
            case Outcome.Failed failed -> viewer.sendMessage(render(failed.reason(), viewer, null));
            case Outcome.Rejected rejected -> {
                logProblems("Action chain in " + menu.id() + " was rejected", rejected.problems());
                messages.send(viewer, "menu.action-error");
            }
            case Outcome.Committed ignored -> {
            }
        }
    }

    private void logProblems(String headline, List<Problem> problems) {
        plugin.getLogger().warning(headline + ":");
        problems.forEach(problem -> plugin.getLogger().warning("  " + problem));
    }
}
