package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.cursor.CursorModule;
import com.siberanka.vibecore.hologram.HologramCatalog;
import com.siberanka.vibecore.hologram.HologramDesign;
import com.siberanka.vibecore.hologram.HologramModule;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ChatInput;
import com.siberanka.vibecore.runtime.ModuleContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Chest forms that change a draft: the properties of a menu item, the entries of a shop and the text of a
 * hologram. Nothing here touches the live files; applying the draft keeps its own checks, so a command entered
 * here still needs the command-effect rights to go live.
 */
public final class DraftForms implements Listener {

    private static final int INPUT_SECONDS = 60;
    private static final int MAX_TEXT = 256;
    private static final Pattern PRICE = Pattern.compile("[0-9]{1,9}(\\.[0-9]{1,2})?");
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,48}");
    /** Properties whose value is one of a few words. */
    private static final Set<String> CHOICES = Set.of("gradient", "highlight", "rounded", "loop");
    private static final Set<String> SELF_DESCRIBED = Set.of("editor.form.line", "editor.form.element",
            "editor.form.entry", "editor.form.layer", "editor.form.pixel", "editor.form.slide",
            "editor.screen.widget", "editor.screen.part", "editor.screen.entry", "editor.screen.tab-item");
    /** The pictures of lines and elements that are controls; anything else there shows the item itself. */
    private static final Set<Material> CONTENT_ICONS = EnumSet.of(Material.PAPER, Material.PAINTING, Material.MAP,
            Material.BRICKS, Material.LIGHT_BLUE_WOOL, Material.ITEM_FRAME);

    /** A page that changes one file of a draft. */
    interface Page {
        String draft();

        String path();

        /** The message key of the title, followed by placeholder names and values. */
        String[] title();

        /** Fills the form; {@code text} is the file as it is now. */
        void draw(Form form, String text) throws MenuFile.Refused;
    }

    interface Change {
        String apply(String text) throws MenuFile.Refused;
    }

    static final class Form implements InventoryHolder {
        private final Page page;
        final Map<Integer, Consumer<ClickType>> clicks = new HashMap<>();
        Consumer<Material> picked = material -> { };
        Inventory inventory;

        private Form(Page page) {
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    final ModuleContext context;
    final DesignEditor editor;

    private final ScreenForms screens;
    private final Supplier<Optional<HologramModule>> holograms;

    DraftForms(ModuleContext context, DesignEditor editor, Supplier<Optional<CursorModule>> cursor,
               Supplier<Optional<HologramModule>> holograms) {
        this.context = context;
        this.editor = editor;
        this.holograms = holograms;
        this.screens = new ScreenForms(this, cursor);
    }

    Optional<HologramModule> holograms() {
        return holograms.get();
    }

    /** The builder of a draft cursor screen; a missing screen starts from a template. */
    public boolean screen(Player player, String draft, String name) throws IOException {
        if (!NAME.matcher(name).matches()) {
            return false;
        }
        screens.open(player, draft, name);
        return true;
    }

    /** Shows a draft hologram design in front of the player for a while; sneaking goes back to {@code page}. */
    void previewHologram(Player player, Page page, String design, int slide) {
        Optional<HologramModule> module = holograms();
        if (module.isEmpty()) {
            context.messages().send(player, "editor.form.no-holograms");
            return;
        }
        var loaded = HologramCatalog.load(editor.drafts().files(page.draft()), context.variables().definitions(),
                context.currencies().get().keySet());
        var parsed = loaded.isAccepted() ? loaded.orThrow().design(Identifier.parse("design", design).orThrow())
                : Optional.<HologramDesign>empty();
        if (parsed.isEmpty()) {
            context.messages().send(player, "editor.menu-refused", "reason", loaded.isAccepted() ? design
                    : loaded.problems().getFirst().toString());
            return;
        }
        player.closeInventory();
        if (module.get().preview(player, parsed.get(), slide, () -> {
            if (player.isOnline() && permitted(player, page.draft())) {
                show(player, page);
            }
        })) {
            context.messages().send(player, "editor.form.previewing");
        } else {
            show(player, page);
        }
    }

    /** Whether the screen of a builder page has a widget of this key. */
    boolean has(Page page, String key) {
        try {
            return ScreenDraft.widgets(read(page)).stream().anyMatch(widget -> widget.key().equals(key));
        } catch (MenuFile.Refused | IOException failure) {
            return false;
        }
    }

    /** Set when the editor stops, so a live view that outlives it cannot change drafts any more. */
    private boolean stopped;

    void closeAll() {
        stopped = true;
        context.chatInput().cancel(this);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Form) {
                player.closeInventory();
            }
        }
    }

    /** The properties of the item {@code key} of a draft menu; {@code back} returns to the layout. */
    void item(Player player, String draft, Identifier menu, String key, Runnable back) {
        show(player, new ItemPage(player, draft, "menus/" + menu.path() + ".yml", key, back));
    }

    /** The entries of a draft shop, which is created when the draft has none of that name. */
    public boolean shop(Player player, String draft, String shop) throws IOException {
        if (!NAME.matcher(shop).matches()) {
            return false;
        }
        String path = "shops/" + shop + ".yml";
        create(draft, path, "schema-version: 1\ntitle: \"Shop\"\nrows: 4\nentries:\n  stone: {material: stone, "
                + "amount: 1, buy: 1}\n");
        show(player, new ShopPage(player, draft, path, shop));
        return true;
    }

    /** The text lines of a draft hologram design, which is created when the draft has none of that name. */
    public boolean hologram(Player player, String draft, String design) throws IOException {
        if (!NAME.matcher(design).matches()) {
            return false;
        }
        String path = "holograms/" + design + ".yml";
        create(draft, path, "schema-version: 1\nbillboard: center\nslides:\n  - seconds: 5\n    lines:\n"
                + "      - \"" + design + "\"\n");
        show(player, new CanvasForms(this).page(player, draft, path, design));
        return true;
    }

    /** The style of a draft badge, which is created when the draft has none of that name. */
    public boolean badge(Player player, String draft, String badge) throws IOException {
        if (!badge.matches("[a-z0-9_]{1,24}")) {
            return false;
        }
        String path = "badges/" + badge + ".yml";
        String text = badge.replace("_", " ").toUpperCase(java.util.Locale.ROOT);
        create(draft, path, "schema-version: 1\nname: \"<white>" + badge + "\"\nstyle:\n  text: \""
                + text.substring(0, Math.min(16, text.length())) + "\"\n  preset: dark\n");
        show(player, new BadgeForms(this).page(player, draft, path, badge));
        return true;
    }

    void create(String draft, String path, String content) throws IOException {
        Path file = AtomicFiles.resolveContained(editor.drafts().files(draft), path);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            editor.drafts().write(draft, path, content.getBytes(StandardCharsets.UTF_8));
        }
    }

    String read(Page page) throws IOException {
        Path file = AtomicFiles.resolveContained(editor.drafts().files(page.draft()), page.path());
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            return "";
        }
        if (Files.size(file) > 256 * 1024) {
            throw new IOException("The file is too large");
        }
        return Files.readString(file);
    }

    void show(Player player, Page page) {
        context.chatInput().cancelViewer(player.getUniqueId());
        try {
            Form form = new Form(page);
            UUID viewer = player.getUniqueId();
            boolean themed = context.theme().themed(viewer);
            String[] heading = page.title();
            Component title = context.messages().render(context.messages().localeOf(player), heading[0],
                    Arrays.copyOfRange(heading, 1, heading.length));
            form.inventory = Bukkit.createInventory(form, 54,
                    themed ? context.theme().title(viewer, title, false) : title);
            page.draw(form, read(page));
            footer(form, player);
            player.openInventory(form.inventory);
        } catch (MenuFile.Refused refused) {
            context.messages().send(player, "editor.menu-refused", "reason", context.messages()
                    .reason(context.messages().localeOf(player), refused.getMessage()));
        } catch (IOException failure) {
            failed(player, failure);
        }
    }

    /** The versions and the close button, where the hub's own pages have them, unless a form uses the slot. */
    private void footer(Form form, Player player) {
        String locale = context.messages().localeOf(player);
        ItemStack info = icon(Material.NETHER_STAR, plain(context.messages().render(locale, "hub.info.name",
                "version", context.plugin().getPluginMeta().getVersion())), List.of(plain(context.messages()
                .render(locale, "hub.info.server", "server",
                        Bukkit.getName() + " " + Bukkit.getMinecraftVersion()))));
        if (context.theme().themed(player.getUniqueId())) {
            context.theme().dress(info, "nether_star", "hub.info.name");
        }
        if (form.inventory.getItem(52) == null) {
            form.inventory.setItem(52, info);
        }
        if (form.inventory.getItem(53) == null) {
            button(form, player, 53, Material.BARRIER, "hub.close", List.of(), click -> player.closeInventory());
        }
    }

    void change(Player player, Page page, Change change) {
        try {
            String text = read(page);
            String changed = change.apply(text);
            if (!changed.equals(text)) {
                editor.drafts().write(page.draft(), page.path(), changed.getBytes(StandardCharsets.UTF_8));
                editor.note(player.getName() + "(" + player.getUniqueId() + ")",
                        "edit " + page.draft() + " " + page.path());
            }
        } catch (MenuFile.Refused refused) {
            context.messages().send(player, "editor.menu-refused", "reason", context.messages()
                    .reason(context.messages().localeOf(player), refused.getMessage()));
        } catch (IOException failure) {
            failed(player, failure);
        }
    }

    private void failed(Player player, IOException failure) {
        context.plugin().getLogger().log(Level.WARNING, "The editor form could not save", failure);
        context.messages().send(player, "editor.failed");
        context.tasks().runOnMain(player::closeInventory);
    }

    boolean permitted(Player player, String draft) {
        return !stopped && player.hasPermission(ChestEditor.PERMISSION) && player.hasPermission("vibecore.editor.use")
                && editor.drafts().exists(draft);
    }

    /** Asks in chat and shows the page again with the answer applied by {@code answer}. */
    void ask(Player player, Page page, String prompt, Consumer<String> answer) {
        player.closeInventory();
        context.chatInput().request(player, this,
                context.messages().render(context.messages().localeOf(player), prompt), INPUT_SECONDS,
                (text, movedOn) -> {
                    if (!permitted(player, page.draft())) {
                        return;
                    }
                    if (ChatInput.cancelled(text)) {
                        context.messages().send(player, "menu.input-cancelled");
                    } else if (text.isBlank() || text.length() > MAX_TEXT
                            || text.chars().anyMatch(Character::isISOControl)) {
                        context.messages().send(player, "editor.form.invalid");
                    } else {
                        answer.accept(text);
                    }
                    if (!movedOn) {
                        show(player, page);
                    }
                });
    }

    void button(Form form, Player player, int slot, Material icon, String key, List<String> detail,
                        Consumer<ClickType> click, String... arguments) {
        String locale = context.messages().localeOf(player);
        List<Component> lore = new ArrayList<>();
        detail.forEach(line -> lore.add(plain(Component.text(line))));
        // names that already say what each click does get no hint
        if (click != null && !SELF_DESCRIBED.contains(key)) {
            lore.add(plain(context.messages().render(locale,
                    key.equals("editor.form.adjust") ? "hub.hint.change" : "hub.hint.left")));
        }
        ItemStack stack = icon(icon, plain(context.messages().render(locale, key, worded(locale, arguments))), lore);
        if (dressable(key, icon) && context.theme().themed(player.getUniqueId())) {
            context.theme().dress(stack, icon.getKey().getKey(), key);
        }
        form.inventory.setItem(slot, stack);
        if (click != null) {
            form.clicks.put(slot, click);
        }
    }

    /**
     * Arguments with the names of properties and layer kinds, and the on/off style values, in the player's
     * language. Values the owner typed are never changed.
     */
    private String[] worded(String locale, String[] arguments) {
        String[] words = arguments.clone();
        boolean choice = false;
        for (int index = 0; index + 1 < words.length; index += 2) {
            boolean property = words[index].equals("name") || words[index].equals("type");
            if (words[index].equals("name")) {
                choice = CHOICES.contains(words[index + 1]);
            }
            if (property || choice && words[index].equals("value")) {
                words[index + 1] = context.messages().word(locale, words[index + 1]);
            }
        }
        return words;
    }

    /** A shop entry, a painted pixel, a colour swatch and an item of a hologram keep their real picture. */
    private static boolean dressable(String key, Material icon) {
        return switch (key) {
            case "editor.form.entry", "editor.form.pixel", "editor.form.colour-pick",
                    "editor.form.colour-chosen", "editor.screen.colour-pick", "editor.screen.theme",
                    "editor.screen.theme-chosen" -> false;
            case "editor.form.line", "editor.form.element" -> CONTENT_ICONS.contains(icon);
            default -> true;
        };
    }

    static Component plain(Component text) {
        return text.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    static ItemStack icon(Material material, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(name);
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    static Material material(Object key, Material otherwise) {
        Material material = key instanceof String text ? Material.matchMaterial(text) : null;
        return material != null && !material.isLegacy() && material.isItem() && !material.isAir() ? material : otherwise;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Form form)) {
            return;
        }
        event.setCancelled(true);
        Player player = (Player) event.getWhoClicked();
        int slot = event.getRawSlot();
        ClickType click = event.getClick();
        ItemStack current = event.getCurrentItem();
        if (slot < 0 || click != ClickType.LEFT && click != ClickType.RIGHT && click != ClickType.DROP) {
            return;
        }
        // inventories cannot be changed from inside their own click event
        context.tasks().runOnMain(() -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory() != form.inventory) {
                return;
            }
            if (!permitted(player, form.page.draft())) {
                player.closeInventory();
                return;
            }
            if (slot < form.inventory.getSize()) {
                Consumer<ClickType> action = form.clicks.get(slot);
                if (action != null) {
                    action.accept(click);
                }
            } else if (current != null && !current.getType().isAir() && click == ClickType.LEFT) {
                form.picked.accept(current.getType());
            }
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Form) {
            event.setCancelled(true);
        }
    }

    /** Name, lore, material, glow and click actions of one menu item. */
    private final class ItemPage implements Page {
        private final Player player;
        private final String draft;
        private final String path;
        private final String key;
        private final Runnable back;

        private ItemPage(Player player, String draft, String path, String key, Runnable back) {
            this.player = player;
            this.draft = draft;
            this.path = path;
            this.key = key;
            this.back = back;
        }

        @Override
        public String draft() {
            return draft;
        }

        @Override
        public String path() {
            return path;
        }

        @Override
        public String[] title() {
            return new String[] {"editor.title.item", "key", key, "draft", draft};
        }

        private List<Object> at(Object... steps) {
            List<Object> full = new ArrayList<>(List.of("items", key));
            full.addAll(Arrays.asList(steps));
            return full;
        }

        private void set(Object value, Object... steps) {
            change(player, this, text -> YamlEdit.set(text, at(steps), value));
        }

        @Override
        public void draw(Form form, String text) throws MenuFile.Refused {
            if (!(YamlEdit.get(text, at()) instanceof Map<?, ?> item)) {
                throw new MenuFile.Refused("the item is gone");
            }
            form.inventory.setItem(4, icon(material(item.get("material"), Material.BARRIER),
                    plain(Component.text(key)), List.of()));
            String name = item.get("name") instanceof String value ? value : "-";
            button(form, player, 19, Material.NAME_TAG, "editor.form.name", List.of(name),
                    click -> ask(player, this, "editor.form.name-prompt", answer -> set(answer, "name")));
            List<String> lore = item.get("lore") instanceof List<?> lines
                    ? lines.stream().map(String::valueOf).toList() : List.of();
            button(form, player, 20, Material.WRITABLE_BOOK, "editor.form.lore", lore,
                    click -> ask(player, this, "editor.form.lore-prompt",
                            answer -> set(answer.equals("-") ? null : List.of(answer.split("\\|", -1)), "lore")));
            button(form, player, 21, Material.CRAFTING_TABLE, "editor.form.material",
                    List.of(String.valueOf(item.get("material"))), null);
            form.picked = chosen -> {
                set(chosen.getKey().getKey(), "material");
                show(player, this);
            };
            boolean glow = Boolean.TRUE.equals(item.get("glow"));
            button(form, player, 22, glow ? Material.GLOWSTONE_DUST : Material.GUNPOWDER,
                    glow ? "editor.form.glow-on" : "editor.form.glow-off", List.of(), click -> {
                        set(glow ? null : true, "glow");
                        show(player, this);
                    });
            actions(form, item, 23, "left");
            actions(form, item, 24, "right");
            button(form, player, 45, Material.ARROW, "hub.back", List.of(), click -> back.run());
        }

        private void actions(Form form, Map<?, ?> item, int slot, String channel) {
            Object chain = item.get("actions") instanceof Map<?, ?> actions ? actions.get(channel) : null;
            button(form, player, slot, chain == null ? Material.LEVER : Material.REDSTONE_TORCH,
                    "editor.form.action-" + channel, chain == null ? List.of("-") : List.of(String.valueOf(chain)),
                    click -> show(player, new ActionPage(this, channel)));
        }
    }

    /** Replaces the action chain of one click of an item with a single common action. */
    private final class ActionPage implements Page {
        private final ItemPage item;
        private final String channel;

        private ActionPage(ItemPage item, String channel) {
            this.item = item;
            this.channel = channel;
        }

        @Override
        public String draft() {
            return item.draft;
        }

        @Override
        public String path() {
            return item.path;
        }

        @Override
        public String[] title() {
            return new String[] {"editor.title." + channel + "-click", "key", item.key};
        }

        @Override
        public void draw(Form form, String text) {
            Player player = item.player;
            action(form, 19, Material.PAPER, "editor.form.do-message", "editor.form.message-prompt",
                    answer -> List.of(emit("message", "text", answer)));
            action(form, 20, Material.CHEST, "editor.form.do-open", "editor.form.open-prompt",
                    answer -> List.of(emit("open", "menu", answer)));
            button(form, player, 21, Material.OAK_DOOR, "editor.form.do-close", List.of(),
                    click -> choose(List.of(emit("close"))));
            if (player.hasPermission("vibecore.editor.admin")) {
                action(form, 22, Material.COMMAND_BLOCK, "editor.form.do-command", "editor.form.command-prompt",
                        answer -> List.of(emit("command", "as", "console", "run", answer.startsWith("/")
                                ? answer.substring(1) : answer)));
            }
            button(form, player, 24, Material.BARRIER, "editor.form.do-nothing", List.of(), click -> choose(null));
            button(form, player, 45, Material.ARROW, "hub.back", List.of(), click -> show(player, item));
        }

        private interface Chain {
            Object of(String answer);
        }

        private void action(Form form, int slot, Material icon, String label, String prompt, Chain chain) {
            button(form, item.player, slot, icon, label, List.of(), click -> ask(item.player, item, prompt,
                    answer -> item.set(chain.of(answer), "actions", channel)));
        }

        private void choose(Object chain) {
            change(item.player, item, text -> {
                if (chain == null && YamlEdit.get(text, item.at("actions", channel)) == null) {
                    return text;
                }
                return YamlEdit.set(text, item.at("actions", channel), chain);
            });
            show(item.player, item);
        }
    }

    static Map<String, Object> emit(String type, String... arguments) {
        Map<String, Object> effect = new LinkedHashMap<>();
        effect.put("type", type);
        for (int index = 0; index < arguments.length; index += 2) {
            effect.put(arguments[index], arguments[index + 1]);
        }
        return Map.of("emit", effect);
    }

    /** The entries of a shop file: prices, new entries from the own inventory and removal. */
    private final class ShopPage implements Page {
        private final Player player;
        private final String draft;
        private final String path;
        private final String shop;

        private ShopPage(Player player, String draft, String path, String shop) {
            this.player = player;
            this.draft = draft;
            this.path = path;
            this.shop = shop;
        }

        @Override
        public String draft() {
            return draft;
        }

        @Override
        public String path() {
            return path;
        }

        @Override
        public String[] title() {
            return new String[] {"editor.title.shop", "shop", shop, "draft", draft};
        }

        @Override
        public void draw(Form form, String text) throws MenuFile.Refused {
            Map<?, ?> entries = YamlEdit.get(text, List.of("entries")) instanceof Map<?, ?> map ? map : Map.of();
            int slot = 0;
            for (Map.Entry<?, ?> entry : entries.entrySet()) {
                if (slot >= 45 || !(entry.getValue() instanceof Map<?, ?> values)) {
                    continue;
                }
                String key = String.valueOf(entry.getKey());
                Object buy = values.get("buy");
                Object sell = values.get("sell");
                button(form, player, slot, material(values.get("material"), Material.BARRIER), "editor.form.entry",
                        List.of("buy: " + (buy == null ? "-" : buy), "sell: " + (sell == null ? "-" : sell),
                                "amount: " + (values.get("amount") == null ? 1 : values.get("amount"))),
                        click -> {
                            if (click == ClickType.DROP) {
                                change(player, this, now -> YamlEdit.set(now, List.of("entries", key), null));
                                show(player, this);
                            } else {
                                price(key, click == ClickType.LEFT ? "buy" : "sell");
                            }
                        }, "entry", key);
                slot++;
            }
            form.picked = chosen -> add(chosen);
            button(form, player, 49, Material.BOOK, "editor.form.shop-help", List.of(), null);
        }

        private void price(String key, String direction) {
            ask(player, this, "editor.form." + direction + "-prompt", answer -> {
                Object value = answer.equals("-") ? null : price(answer);
                if (value == null && !answer.equals("-")) {
                    context.messages().send(player, "editor.form.invalid");
                    return;
                }
                change(player, this, now -> {
                    String other = direction.equals("buy") ? "sell" : "buy";
                    if (value == null && YamlEdit.get(now, List.of("entries", key, other)) == null) {
                        throw new MenuFile.Refused("an entry keeps a buy or a sell price");
                    }
                    return YamlEdit.set(now, List.of("entries", key, direction), value);
                });
            });
        }

        private void add(Material material) {
            String name = material.getKey().getKey();
            ask(player, this, "editor.form.buy-prompt", answer -> {
                Object value = price(answer);
                if (value == null) {
                    context.messages().send(player, "editor.form.invalid");
                    return;
                }
                change(player, this, now -> {
                    String key = name;
                    for (int number = 2; YamlEdit.get(now, List.of("entries", key)) != null; number++) {
                        key = name + "_" + number;
                    }
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("material", name);
                    entry.put("amount", 1);
                    entry.put("buy", value);
                    return YamlEdit.set(now, List.of("entries", key), entry);
                });
            });
        }

        private static Object price(String text) {
            if (!PRICE.matcher(text).matches() || Double.parseDouble(text) <= 0) {
                return null;
            }
            return text.contains(".") ? (Object) Double.parseDouble(text) : (Object) Integer.parseInt(text);
        }
    }
}
