package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.variable.VariableDefinition;
import java.nio.file.Path;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.runtime.ChatInput;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.cursor.ScreenDefinition.Button;
import com.siberanka.vibecore.cursor.ScreenDefinition.ScrollList;
import com.siberanka.vibecore.cursor.ScreenDefinition.Slider;
import com.siberanka.vibecore.cursor.ScreenDefinition.Toggle;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.LogicEngine;
import com.siberanka.vibecore.logic.Operand;
import com.siberanka.vibecore.logic.Outcome;
import com.siberanka.vibecore.menu.CommandTemplate;
import com.siberanka.vibecore.menu.MenuEffect;
import com.siberanka.vibecore.menu.MenuModule;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ModuleContext;
import com.siberanka.vibecore.shop.ShopCurrency;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableValue;
import com.siberanka.vibecore.world.PlayerWorld;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitTask;

/** Owns all cursor sessions and handles their input on the server thread. */
public final class CursorModule implements VibeModule, Listener {
    private static final Set<String> LOCAL_EFFECTS = Set.of("tab", "next-tab", "previous-tab", "modal",
            "scroll");
    private static final long DEBOUNCE_NANOS = TimeUnit.MILLISECONDS.toNanos(150);
    private static final long WHEEL_DEBOUNCE_NANOS = TimeUnit.MILLISECONDS.toNanos(40);
    private static final double MAX_TRAVEL_SQUARED = 9;

    private final ModuleContext context;
    private final BedrockScreens bedrockScreens;
    private final Supplier<Set<String>> allowedCommands;
    private final Supplier<Optional<MenuModule>> menus;
    private final Map<UUID, CursorSession> sessions = new HashMap<>();
    private final Map<UUID, ClickGate> gates = new HashMap<>();
    private final Map<UUID, ClickGate> wheelGates = new HashMap<>();
    private ScreenCatalog catalog = new ScreenCatalog(Map.of());
    /** The currencies the active catalog was validated against. */
    private volatile Map<String, ShopCurrency> currencies = Map.of();
    private BukkitTask ticker;
    private boolean loadedCatalog;

    public CursorModule(ModuleContext context, Supplier<Set<String>> allowedCommands,
                        Supplier<Optional<MenuModule>> menus) {
        this.context = context;
        this.bedrockScreens = new BedrockScreens(context, new BedrockActions());
        this.allowedCommands = allowedCommands;
        this.menus = menus;
    }

    @Override
    public ModuleId id() {
        return ModuleId.CURSOR;
    }

    @Override
    public Optional<String> unsupportedReason() {
        return context.variables().running() ? Optional.empty() : Optional.of("variables are not loaded");
    }

    private Result<ScreenCatalog> load(Map<String, ShopCurrency> configured) {
        return ScreenCatalog.load(context.plugin().getDataFolder().toPath(), key -> {
            Material material = Material.matchMaterial(key);
            return material != null && !material.isLegacy() && material.isItem() && !material.isAir();
        }, allowedCommands.get(), context.variables().definitions(), configured.keySet());
    }

    @Override
    public void start() {
        var configured = context.currencies().get();
        var loaded = load(configured);
        if (!loaded.isAccepted()) {
            log("Screen files rejected", loaded.problems());
            if (!loadedCatalog) {
                throw new IllegalStateException("screen files are invalid");
            }
        } else {
            catalog = loaded.orThrow();
            currencies = configured;
            loadedCatalog = true;
        }
        context.plugin().getServer().getPluginManager().registerEvents(this, context.plugin());
        ticker = context.tasks().runTimer(this::tick, 1, 1);
    }

    @Override
    public void stop() {
        if (ticker != null) {
            context.tasks().cancel(ticker);
            ticker = null;
        }
        HandlerList.unregisterAll(this);
        closeAll();
        gates.clear();
        wheelGates.clear();
    }

    @Override
    public List<Problem> validate(Path candidate, Map<Identifier, VariableDefinition> variables) {
        return ScreenCatalog.load(candidate, key -> {
            Material material = Material.matchMaterial(key);
            return material != null && !material.isLegacy() && material.isItem() && !material.isAir();
        }, allowedCommands.get(), variables, context.currencies().get().keySet()).problems();
    }

    @Override
    public List<Problem> reload() {
        closeAll();
        var configured = context.currencies().get();
        var loaded = load(configured);
        if (loaded.isAccepted()) {
            catalog = loaded.orThrow();
            currencies = configured;
        }
        return loaded.problems();
    }

    public Collection<ScreenDefinition> screens() {
        return catalog.screens().values();
    }

    public Optional<ScreenDefinition> screen(Identifier id) {
        return Optional.ofNullable(catalog.screens().get(id));
    }

    public boolean isOpen(Player viewer, Identifier id) {
        CursorSession session = sessions.get(viewer.getUniqueId());
        return session != null && session.screen().id().equals(id);
    }

    public boolean mayOpen(Player viewer, ScreenDefinition screen) {
        return screen.permission() == null || viewer.hasPermission(screen.permission());
    }

    public boolean open(Player viewer, ScreenDefinition screen) {
        if (!viewer.isOnline() || viewer.isDead() || !mayOpen(viewer, screen)) {
            return false;
        }
        context.chatInput().cancelViewer(viewer.getUniqueId());
        viewer.closeInventory();
        close(viewer);
        CursorSession session = new CursorSession(context, viewer, screen, currencies);
        sessions.put(viewer.getUniqueId(), session);
        try {
            if (context.bedrock().player(viewer.getUniqueId())) {
                session.useForms();
                bedrockScreens.present(session);
                return current(session);
            }
            session.spawn();
            draw(session, viewer.getEyeLocation());
            if (screen.sneakHint() == null) {
                context.messages().send(viewer, "screen.sneak-hint");
            } else if (!screen.sneakHint().isEmpty()) {
                viewer.sendMessage(session.render(screen.sneakHint()));
            }
            return true;
        } catch (RuntimeException failure) {
            failed(session, failure);
            return false;
        }
    }

    /**
     * Shows a screen for the builder: in design mode clicks and the wheel change it, otherwise it can be tried
     * out and nothing it would do happens. The caller checks the editor permissions.
     */
    public boolean preview(Player viewer, ScreenPreview preview) {
        if (!viewer.isOnline() || viewer.isDead() || context.bedrock().player(viewer.getUniqueId())) {
            return false;
        }
        context.chatInput().cancelViewer(viewer.getUniqueId());
        viewer.closeInventory();
        close(viewer);
        return show(new CursorSession(context, viewer, preview.screen(), currencies, preview, null));
    }

    private boolean show(CursorSession session) {
        Player viewer = session.viewer();
        sessions.put(viewer.getUniqueId(), session);
        try {
            session.spawn();
            draw(session, viewer.getEyeLocation());
            viewer.sendActionBar(session.preview().status());
            return true;
        } catch (RuntimeException failure) {
            failed(session, failure);
            return false;
        }
    }

    /** Rebuilds a preview after an edit, where it stood. */
    private void redraw(CursorSession session) {
        if (!current(session)) {
            return;
        }
        CursorSession next = new CursorSession(context, session.viewer(), session.preview().screen(), currencies,
                session.preview(), session);
        session.close();
        show(next);
    }

    public boolean close(Player viewer) {
        CursorSession session = sessions.remove(viewer.getUniqueId());
        if (session == null) {
            return false;
        }
        context.chatInput().cancel(session);
        if (session.form()) {
            bedrockScreens.forget(viewer.getUniqueId());
            context.bedrock().close(viewer.getUniqueId());
        }
        session.close();
        return true;
    }

    private void closeAll() {
        for (CursorSession session : List.copyOf(sessions.values())) {
            close(session.viewer());
        }
    }

    private boolean current(CursorSession session) {
        return sessions.get(session.viewer().getUniqueId()) == session;
    }

    private boolean usable(CursorSession session, Location eye) {
        if (!session.viewer().isOnline() || session.viewer().isDead()
                || session.preview() == null && !mayOpen(session.viewer(), session.screen())
                || !session.inRange(eye, MAX_TRAVEL_SQUARED)) {
            close(session.viewer());
            return false;
        }
        return true;
    }

    private void tick() {
        for (CursorSession session : new ArrayList<>(sessions.values())) {
            if (!current(session) || session.form()) {
                continue;
            }
            try {
                Location eye = session.viewer().getEyeLocation();
                if (usable(session, eye)) {
                    draw(session, eye);
                    if (session.preview() != null && context.plugin().getServer().getCurrentTick() % 20 == 0) {
                        session.viewer().sendActionBar(session.preview().status());
                    }
                }
            } catch (RuntimeException failure) {
                failed(session, failure);
            }
        }
    }

    private void draw(CursorSession session, Location eye) {
        session.draw(condition -> test(session, condition), session.hit(eye).orElse(null));
    }

    private boolean test(CursorSession session, Condition condition) {
        if (condition == null) {
            return true;
        }
        Result<Boolean> checked = context.variables().engine().test(condition, session.variables(),
                LogicEngine.Limits.DEFAULT, session.world());
        return checked.isAccepted() && checked.orThrow();
    }

    private void click(Player viewer) {
        UUID viewerId = viewer.getUniqueId();
        CursorSession session = sessions.get(viewerId);
        if (session == null || session.form()) {
            return;
        }
        ClickGate gate = gates.computeIfAbsent(viewerId, ignored -> new ClickGate(System::nanoTime, DEBOUNCE_NANOS));
        if (!gate.begin(context.plugin().getServer().getCurrentTick())) {
            return;
        }
        try {
            Location eye = viewer.getEyeLocation();
            if (!usable(session, eye)) {
                return;
            }
            var point = session.hit(eye).orElse(null);
            if (session.designing()) {
                if (point != null && !session.overTabBar(point)) {
                    session.preview().click(session.widgetAt(point), point.u(), point.v());
                    redraw(session);
                }
                return;
            }
            if (session.overTabBar(point)) {
                session.selectTab(session.tabAt(point));
            } else if (!session.dismissOutside(point) && point != null) {
                session.target(point, condition -> test(session, condition)).ifPresent(element -> {
                    var hit = session.rowTarget(element, point, condition -> test(session, condition), true);
                    if (session.preview() != null) {
                        tryOut(session, element, hit);
                        return;
                    }
                    switch (element.widget()) {
                        case ScreenDefinition.TextInput input -> requestInput(session, element, input);
                        case Slider slider -> {
                            var bounds = element.bounds();
                            setSlider(session, slider, WidgetMath.sliderFraction(
                                    (point.u() - bounds.x()) / bounds.width(), CursorSession.BAR_CELLS), 0);
                        }
                        default -> activate(session, element, hit.entry());
                    }
                });
            }
            if (current(session)) {
                draw(session, viewer.getEyeLocation());
            }
        } catch (RuntimeException failure) {
            failed(session, failure);
        } finally {
            gate.end();
        }
    }

    /** A click while trying a preview: only what stays inside the panel happens, the rest is named. */
    private void tryOut(CursorSession session, ScreenDefinition.Element element, CursorSession.Hit hit) {
        List<Action> actions = switch (element.widget()) {
            case Button button -> button.click();
            case Toggle toggle -> {
                if (toggle.variable() != null) {
                    session.preview().effect("toggle", String.valueOf(toggle.variable()));
                }
                yield toggle.onChange();
            }
            case Slider slider -> {
                session.preview().effect("set", String.valueOf(slider.variable()));
                yield slider.onChange();
            }
            case ScreenDefinition.TextInput input -> {
                session.preview().effect("ask", String.valueOf(input.variable()));
                yield List.of();
            }
            case ScrollList ignored -> hit.entry() == null ? List.of() : hit.entry().button().click();
            default -> List.of();
        };
        for (Action action : actions) {
            if (!current(session)) {
                return;
            }
            if (action instanceof Action.Emit emit && (emit.type().startsWith("tab:")
                    || LOCAL_EFFECTS.contains(emit.type()))) {
                perform(session, emit);
            } else if (action instanceof Action.Emit emit) {
                session.preview().effect("other", emit.type() + " " + emit.arguments());
            } else {
                session.preview().effect("other", action.getClass().getSimpleName());
            }
        }
    }

    /** What a click or a form choice on a button, toggle or list row does. */
    private void activate(CursorSession session, ScreenDefinition.Element element, ScreenDefinition.Entry row) {
        switch (element.widget()) {
            case Button button -> run(session, button.click());
            case Toggle toggle -> {
                if (toggle.state() != null) {
                    run(session, toggle.onChange());
                } else {
                    change(session, new Action.ToggleVariable(toggle.variable()), toggle.onChange());
                }
            }
            case ScrollList ignored -> {
                if (row != null) {
                    run(session, row.button().click());
                }
            }
            default -> {
            }
        }
    }

    private void requestInput(CursorSession session, ScreenDefinition.Element element, ScreenDefinition.TextInput input) {
        Player viewer = session.viewer();
        context.chatInput().request(viewer, session, session.render(input.prompt()), input.timeout(), (text, movedOn) -> {
            if (!current(session) || !usable(session, viewer.getEyeLocation()) || !session.active(element, condition -> test(session, condition))) {
                return;
            }
            if (ChatInput.cancelled(text)) {
                context.messages().send(viewer, "menu.input-cancelled");
                return;
            }
            store(session, input, text);
            draw(session, viewer.getEyeLocation());
        });
    }

    private void store(CursorSession session, ScreenDefinition.TextInput input, String text) {
        var store = context.variables().store();
        var stored = ChatInput.validate(text, input.maxLength(), input.pattern())
                .flatMap(plain -> store.definition(input.variable()).flatMap(definition -> definition.parse(plain)))
                .flatMap(value -> store.set(input.variable(), session.variables(), value));
        if (!stored.isAccepted()) {
            context.messages().send(session.viewer(), "menu.input-invalid", "reason",
                    stored.problems().getFirst().detail());
        }
    }

    private final class BedrockActions implements BedrockScreens.Actions {
        @Override
        public boolean current(CursorSession session) {
            return CursorModule.this.current(session);
        }

        @Override
        public boolean usable(CursorSession session) {
            Player viewer = session.viewer();
            if (!viewer.isOnline() || viewer.isDead() || !mayOpen(viewer, session.screen())) {
                CursorModule.this.close(viewer);
                return false;
            }
            return true;
        }

        @Override
        public boolean test(CursorSession session, Condition condition) {
            return CursorModule.this.test(session, condition);
        }

        @Override
        public void use(CursorSession session, ScreenDefinition.Element element, ScreenDefinition.Entry row) {
            activate(session, element, row);
        }

        @Override
        public void slide(CursorSession session, Slider slider, double value) {
            var variable = new Operand.Variable(slider.variable());
            if (session.value(variable).orElse(null) instanceof VariableValue.NumberValue current
                    && current.value() != value) {
                change(session, new Action.SetVariable(slider.variable(),
                        new Operand.Literal(VariableValue.number(value))), slider.onChange());
            }
        }

        @Override
        public void typed(CursorSession session, ScreenDefinition.TextInput input, String text) {
            store(session, input, text);
        }

        @Override
        public void close(Player viewer) {
            CursorModule.this.close(viewer);
        }

        @Override
        public void leave(CursorSession session) {
            if (sessions.remove(session.viewer().getUniqueId(), session)) {
                context.chatInput().cancel(session);
                bedrockScreens.forget(session.viewer().getUniqueId());
                session.close();
            }
        }
    }

    private void setSlider(CursorSession session, Slider slider, double fraction, int direction) {
        var variable = new Operand.Variable(slider.variable());
        if (session.value(variable).orElse(null) instanceof VariableValue.NumberValue current) {
            double next = direction == 0 ? slider.range().at(fraction, slider.step())
                    : slider.range().nudge(current.value(), slider.step(), direction);
            if (next != current.value()) {
                change(session, new Action.SetVariable(slider.variable(),
                        new Operand.Literal(VariableValue.number(next))), slider.onChange());
            }
        }
    }

    private void change(CursorSession session, Action write, List<Action> after) {
        List<Action> chain = new ArrayList<>(after.size() + 1);
        chain.add(write);
        chain.addAll(after);
        run(session, chain);
    }

    private void run(CursorSession session, List<Action> actions) {
        if (actions.isEmpty() || !current(session)) {
            return;
        }
        PlayerWorld world = session.world();
        Outcome outcome = context.variables().engine().run(actions, session.variables(),
                LogicEngine.Limits.DEFAULT, world, world);
        switch (outcome) {
            case Outcome.Committed committed -> {
                for (Action.Emit effect : committed.effects()) {
                    if (!current(session)) {
                        break;
                    }
                    perform(session, effect);
                }
            }
            case Outcome.Failed failed -> session.viewer().sendMessage(session.render(failed.reason()));
            case Outcome.Rejected rejected -> {
                log("Action chain in screen " + session.screen().id() + " was rejected", rejected.problems());
                context.messages().send(session.viewer(), "screen.action-error");
            }
        }
    }

    private void perform(CursorSession session, Action.Emit effect) {
        Player viewer = session.viewer();
        Map<String, String> args = effect.arguments();
        if (effect.type().startsWith("tab:")) {
            session.selectTab(effect.type().substring(4));
            return;
        }
        switch (effect.type()) {
            case "tab" -> session.selectTab(args.get("id"));
            case "next-tab" -> session.stepTab(1);
            case "previous-tab" -> session.stepTab(-1);
            case "admin" -> context.panel().effect(viewer, args);
            case "panel-open-menu" -> context.tasks().runLater(() -> {
                if (viewer.hasPermission("vibecore.admin.panel") && viewer.hasPermission("vibecore.menu.open")) {
                    openMenu(session, args);
                }
            }, 1);
            case "open-screen" -> context.tasks().runLater(() -> {
                if (current(session) && viewer.hasPermission("vibecore.admin.panel")
                        && viewer.hasPermission("vibecore.screen.open")) {
                    screen(Identifier.parse("screen", args.get("screen")).orThrow())
                            .ifPresent(target -> open(viewer, target));
                }
            }, 1);
            case "message" -> viewer.sendMessage(session.render(args.get("text")));
            case "sound" -> viewer.playSound(viewer.getLocation(), args.get("sound"),
                    MenuEffect.number(args.get("volume"), 1f), MenuEffect.number(args.get("pitch"), 1f));
            case "close" -> context.tasks().runLater(() -> {
                if (current(session)) {
                    close(viewer);
                }
            }, 1);
            case "open" -> {
                context.tasks().runLater(() -> openMenu(session, args), 1);
            }
            case "command" -> runCommand(session, args);
            case "hud-element", "hud-animation" ->
                    context.hud().get().ifPresent(hud -> hud.effect(viewer, effect.type(), args));
            case "modal" -> session.modal(args.get("open"), args.get("close"));
            case "scroll" -> session.scroll(args.get("list"), Integer.parseInt(args.get("by")),
                    condition -> test(session, condition));
            default -> throw new IllegalStateException("Unsupported screen effect " + effect.type());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player viewer = event.getPlayer();
        CursorSession session = sessions.get(viewer.getUniqueId());
        if (session == null || session.form()) {
            return;
        }
        int direction = WidgetMath.wheelDirection(event.getPreviousSlot(), event.getNewSlot());
        if (direction == 0) {
            return;
        }
        if (session.designing()) {
            event.setCancelled(true);
            ClickGate gate = wheelGates.computeIfAbsent(viewer.getUniqueId(),
                    ignored -> new ClickGate(System::nanoTime, WHEEL_DEBOUNCE_NANOS));
            if (gate.begin(context.plugin().getServer().getCurrentTick())) {
                try {
                    session.preview().wheel(direction);
                    redraw(session);
                } catch (RuntimeException failure) {
                    failed(session, failure);
                } finally {
                    gate.end();
                }
            }
            return;
        }
        try {
            Location eye = viewer.getEyeLocation();
            if (!usable(session, eye)) {
                return;
            }
            var hit = session.hit(eye);
            boolean tabBar = session.tabAt(hit.orElse(null)) != null;
            var target = hit.flatMap(point ->
                    session.target(point, condition -> test(session, condition))).orElse(null);
            if (!tabBar && (target == null || !(target.widget() instanceof Slider || target.widget() instanceof ScrollList))) {
                return;
            }
            // The hotbar event does not distinguish a wheel notch from a number key.
            event.setCancelled(true);
            // Wheel notches have their own, shorter gate so fast scrolling is not swallowed by the click gate.
            ClickGate gate = wheelGates.computeIfAbsent(viewer.getUniqueId(),
                    ignored -> new ClickGate(System::nanoTime, WHEEL_DEBOUNCE_NANOS));
            if (!gate.begin(context.plugin().getServer().getCurrentTick())) {
                return;
            }
            try {
                if (tabBar) {
                    session.stepTab(direction);
                } else if (target.widget() instanceof Slider slider) {
                    // Wheel up selects a lower hotbar slot; it should raise the value.
                    setSlider(session, slider, 0, -direction);
                } else {
                    session.scroll(target.key(), direction, condition -> test(session, condition));
                }
                if (current(session)) {
                    draw(session, viewer.getEyeLocation());
                }
            } finally {
                gate.end();
            }
        } catch (RuntimeException failure) {
            failed(session, failure);
        }
    }

    private void openMenu(CursorSession session, Map<String, String> args) {
        if (!current(session)) {
            return;
        }
        Player viewer = session.viewer();
        var menu = menus.get();
        if (menu.isEmpty()) {
            context.messages().send(viewer, "menu.disabled");
            return;
        }
        var opened = menu.get().open(viewer, Identifier.parse("menu", args.get("menu")).orThrow());
        if (!opened.isAccepted()) {
            if (Set.of("no-permission", "condition").contains(opened.problems().getFirst().code())) {
                context.messages().send(viewer, "menu.denied");
            } else {
                context.messages().send(viewer, "screen.action-error");
            }
        }
    }

    private void runCommand(CursorSession session, Map<String, String> args) {
        CommandTemplate command = CommandTemplate.parse("run", args.get("run")).orThrow();
        String label = "Screen " + session.screen().id();
        var denied = command.checkAllowed(label, allowedCommands.get());
        if (denied.isPresent()) {
            log("Command was not run", List.of(denied.get()));
            return;
        }
        Player viewer = session.viewer();
        VariableContext variables = session.variables();
        var line = command.render(viewer.getName(), viewer.getUniqueId(),
                key -> context.variables().store().get(key, variables));
        if (!line.isAccepted()) {
            log("Command in " + label + " was not run", line.problems());
            return;
        }
        if ("console".equals(args.get("as"))) {
            if (context.panel().runAsViewer(command.root(), viewer, line.orThrow())) {
                return;
            }
            var server = context.plugin().getServer();
            context.plugin().getLogger().info(label + " runs console command for " + viewer.getName() + ": "
                    + line.orThrow());
            server.dispatchCommand(server.getConsoleSender(), line.orThrow());
        } else {
            viewer.performCommand(line.orThrow());
        }
    }

    private void log(String message, List<Problem> problems) {
        context.plugin().getLogger().warning(message);
        problems.forEach(problem -> context.plugin().getLogger().warning("  " + problem));
    }

    private void failed(CursorSession session, RuntimeException failure) {
        if (current(session)) {
            close(session.viewer());
        }
        context.plugin().getLogger().log(Level.WARNING, "Cursor screen " + session.screen().id() + " failed", failure);
        context.messages().send(session.viewer(), "screen.action-error");
    }

    /** Whether this player has a panel in the world that clicks go to. */
    private boolean pointing(UUID player) {
        CursorSession session = sessions.get(player);
        return session != null && !session.form();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!pointing(event.getPlayer().getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND && switch (event.getAction()) {
            case LEFT_CLICK_AIR, LEFT_CLICK_BLOCK, RIGHT_CLICK_AIR, RIGHT_CLICK_BLOCK -> true;
            default -> false;
        }) {
            click(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (pointing(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND) {
                click(event.getPlayer());
            }
        }
    }

    /** Left-clicking a mob through the panel must not hurt it. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player attacker && pointing(attacker.getUniqueId())) {
            event.setCancelled(true);
            click(attacker);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreak(BlockBreakEvent event) {
        if (pointing(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent event) {
        if (pointing(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() == PlayerAnimationType.ARM_SWING
                && pointing(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            click(event.getPlayer());
        }
    }

    /** The swap-hands key changes what the wheel does while designing. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        CursorSession session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null && session.designing()) {
            event.setCancelled(true);
            session.preview().nextMode();
            event.getPlayer().sendActionBar(session.preview().status());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (event.isSneaking()) {
            CursorSession session = sessions.get(event.getPlayer().getUniqueId());
            if (close(event.getPlayer()) && session.preview() != null) {
                context.tasks().runLater(session.preview()::left, 1);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventory(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player viewer) {
            close(viewer);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        close(event.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        close(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        close(event.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        close(event.getPlayer());
        gates.remove(event.getPlayer().getUniqueId());
        wheelGates.remove(event.getPlayer().getUniqueId());
    }
}
