package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.LogicEngine;
import com.siberanka.vibecore.logic.Outcome;
import com.siberanka.vibecore.menu.CommandTemplate;
import com.siberanka.vibecore.menu.MenuEffect;
import com.siberanka.vibecore.menu.MenuModule;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ModuleContext;
import com.siberanka.vibecore.variable.VariableContext;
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
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitTask;

/** Owns all cursor sessions and handles their input on the server thread. */
public final class CursorModule implements VibeModule, Listener {
    private static final long DEBOUNCE_NANOS = TimeUnit.MILLISECONDS.toNanos(150);
    private static final double MAX_TRAVEL_SQUARED = 9;

    private final ModuleContext context;
    private final Supplier<Set<String>> allowedCommands;
    private final Supplier<Optional<MenuModule>> menus;
    private final Map<UUID, CursorSession> sessions = new HashMap<>();
    private final Map<UUID, ClickGate> gates = new HashMap<>();
    private ScreenCatalog catalog = new ScreenCatalog(Map.of());
    private BukkitTask ticker;
    private boolean loadedCatalog;

    public CursorModule(ModuleContext context, Supplier<Set<String>> allowedCommands,
                        Supplier<Optional<MenuModule>> menus) {
        this.context = context;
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

    private Result<ScreenCatalog> load() {
        return ScreenCatalog.load(context.plugin().getDataFolder().toPath(), key -> {
            Material material = Material.matchMaterial(key);
            return material != null && !material.isLegacy() && material.isItem() && !material.isAir();
        }, allowedCommands.get(), context.variables().definitions());
    }

    @Override
    public void start() {
        var loaded = load();
        if (!loaded.isAccepted()) {
            log("Screen files rejected", loaded.problems());
            if (!loadedCatalog) {
                throw new IllegalStateException("screen files are invalid");
            }
        } else {
            catalog = loaded.orThrow();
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
    }

    @Override
    public List<Problem> reload() {
        closeAll();
        var loaded = load();
        if (loaded.isAccepted()) {
            catalog = loaded.orThrow();
        }
        return loaded.problems();
    }

    public Collection<ScreenDefinition> screens() {
        return catalog.screens().values();
    }

    public Optional<ScreenDefinition> screen(Identifier id) {
        return Optional.ofNullable(catalog.screens().get(id));
    }

    public boolean mayOpen(Player viewer, ScreenDefinition screen) {
        return screen.permission() == null || viewer.hasPermission(screen.permission());
    }

    public boolean open(Player viewer, ScreenDefinition screen) {
        if (!viewer.isOnline() || viewer.isDead() || !mayOpen(viewer, screen)) {
            return false;
        }
        viewer.closeInventory();
        close(viewer);
        CursorSession session = new CursorSession(context, viewer, screen);
        sessions.put(viewer.getUniqueId(), session);
        try {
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

    public boolean close(Player viewer) {
        CursorSession session = sessions.remove(viewer.getUniqueId());
        if (session == null) {
            return false;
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
        if (!session.viewer().isOnline() || session.viewer().isDead() || !mayOpen(session.viewer(), session.screen())
                || !session.inRange(eye, MAX_TRAVEL_SQUARED)) {
            close(session.viewer());
            return false;
        }
        return true;
    }

    private void tick() {
        for (CursorSession session : new ArrayList<>(sessions.values())) {
            if (!current(session)) {
                continue;
            }
            try {
                Location eye = session.viewer().getEyeLocation();
                if (usable(session, eye)) {
                    draw(session, eye);
                }
            } catch (RuntimeException failure) {
                failed(session, failure);
            }
        }
    }

    private void draw(CursorSession session, Location eye) {
        var hit = session.hit(eye);
        var visible = session.screen().elements().stream().filter(element -> test(session, element.visible())).toList();
        var hovered = hit.flatMap(point -> session.screen().elementAt(point,
                element -> visible.contains(element) && test(session, element.enabled())));
        session.draw(visible, hovered.orElse(null), hit.orElse(null));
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
        if (session == null) {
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
            var selected = session.hit(eye).flatMap(point -> session.screen().elementAt(point,
                    element -> test(session, element.visible()) && test(session, element.enabled())));
            if (selected.isPresent() && !selected.get().click().isEmpty() && current(session)) {
                run(session, selected.get().click());
            }
        } catch (RuntimeException failure) {
            failed(session, failure);
        } finally {
            gate.end();
        }
    }

    private void run(CursorSession session, List<Action> actions) {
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
        switch (effect.type()) {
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
            default -> throw new IllegalStateException("Unsupported screen effect " + effect.type());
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

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!sessions.containsKey(event.getPlayer().getUniqueId())) {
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
        if (sessions.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND) {
                click(event.getPlayer());
            }
        }
    }

    /** Left-clicking a mob through the panel must not hurt it. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player attacker && sessions.containsKey(attacker.getUniqueId())) {
            event.setCancelled(true);
            click(attacker);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreak(BlockBreakEvent event) {
        if (sessions.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent event) {
        if (sessions.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() == PlayerAnimationType.ARM_SWING
                && sessions.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            click(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (event.isSneaking()) {
            close(event.getPlayer());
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
    }
}
