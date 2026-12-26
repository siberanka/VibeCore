package com.siberanka.vibecore.hud;

import com.siberanka.vibecore.variable.VariableDefinition;
import java.nio.file.Path;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.LogicEngine;
import com.siberanka.vibecore.logic.Operand;
import com.siberanka.vibecore.pack.PackCompiler;
import net.kyori.adventure.key.Key;
import org.bukkit.GameMode;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ModuleContext;
import com.siberanka.vibecore.shop.ShopCurrency;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableValue;
import com.siberanka.vibecore.world.PlayerWorld;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import com.siberanka.vibecore.pack.GlyphIndex;
import net.kyori.adventure.title.Title;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

/**
 * Persistent HUDs on the action bar, boss bar and sidebar, and queued popups.
 *
 * <p>Each player sees the first HUD whose condition holds, re-evaluated at
 * the HUD's refresh rate, unless an operator chose one manually. Text is only
 * re-sent when it changed or the action bar is about to fade. An action-bar
 * popup takes the action bar while it is shown; title popups do not. Manual
 * choices and queued popups last until the player leaves.
 *
 * <p>Elements are drawn with glyphs of the pack into the name of a boss bar of
 * their own, which the pack makes invisible, so they are only sent while a
 * built pack holds them and the player is not known to lack it.
 */
public final class HudModule implements VibeModule, Listener {

    public static final int MAX_QUEUED_POPUPS = 8;
    private static final long TICK_STEP = 2;
    private static final long ACTIONBAR_RESEND_TICKS = 40;
    private static final Identifier HIDDEN = new Identifier("vibecore", "hidden");

    public static final String ELEMENT_PERMISSION = "vibecore.hud.element";
    public static final String ANIMATION_PERMISSION = "vibecore.hud.animation";

    public enum Visibility { SHOW, HIDE, TOGGLE }

    public enum Playback { PLAY, PAUSE, RESTART }

    /** What one player chose for one element name. */
    private static final class ElementState {
        Boolean shown;
        Boolean playing;
        long elapsed;
        long since;
    }

    /** Why a player sees what they see. */
    public record Selection(Optional<Identifier> hud, String reason) {
    }

    private static final class Viewer {
        Identifier manual;
        Identifier current;
        Component actionbar;
        long actionbarSentAt = Long.MIN_VALUE;
        BossBar bar;
        SidebarView sidebar;
        /** The HUD whose sidebar was created; a sidebar replaced by another plugin is not taken back. */
        Identifier sidebarHud;
        long nextRefresh;
        final Deque<PopupDefinition> popups = new ArrayDeque<>();
        PopupDefinition popup;
        long popupEnds;
        BossBar carrier;
        final Map<String, ElementState> elements = new java.util.HashMap<>();
    }

    private final ModuleContext context;
    private final Map<UUID, Viewer> viewers = new ConcurrentHashMap<>();
    private volatile HudCatalog catalog;
    /** The currencies the active catalog was validated against. */
    private volatile Map<String, ShopCurrency> currencies = Map.of();
    private BukkitTask task;
    private long tick;

    public HudModule(ModuleContext context) {
        this.context = context;
    }

    @Override
    public ModuleId id() {
        return ModuleId.HUD;
    }

    @Override
    public Optional<String> unsupportedReason() {
        return context.variables().running() ? Optional.empty() : Optional.of("variables are not loaded");
    }

    private Result<HudCatalog> load(Map<String, ShopCurrency> configured) {
        return HudCatalog.load(context.plugin().getDataFolder().toPath(), context.variables().definitions(),
                key -> {
                    Material material = Material.matchMaterial(key);
                    return material != null && material.isItem();
                }, configured.keySet());
    }

    @Override
    public void start() {
        var configured = context.currencies().get();
        Result<HudCatalog> loaded = load(configured);
        if (!loaded.isAccepted()) {
            loaded.problems().forEach(problem -> context.plugin().getLogger().warning("  " + problem));
            throw new IllegalStateException("HUD files are invalid");
        }
        catalog = loaded.orThrow();
        currencies = configured;
        context.plugin().getServer().getPluginManager().registerEvents(this, context.plugin());
        task = context.tasks().runTimer(this::step, TICK_STEP, TICK_STEP);
    }

    @Override
    public void stop() {
        if (task != null) {
            context.tasks().cancel(task);
            task = null;
        }
        HandlerList.unregisterAll(this);
        for (Map.Entry<UUID, Viewer> entry : viewers.entrySet()) {
            Player player = context.plugin().getServer().getPlayer(entry.getKey());
            if (player != null) {
                clear(player, entry.getValue());
            }
        }
        viewers.clear();
    }

    @Override
    public List<Problem> validate(Path candidate, Map<Identifier, VariableDefinition> variables) {
        return HudCatalog.load(candidate, variables, key -> {
            Material material = Material.matchMaterial(key);
            return material != null && material.isItem();
        }, context.currencies().get().keySet()).problems();
    }

    @Override
    public List<Problem> reload() {
        var configured = context.currencies().get();
        Result<HudCatalog> loaded = load(configured);
        if (!loaded.isAccepted()) {
            return loaded.problems();
        }
        catalog = loaded.orThrow();
        currencies = configured;
        viewers.values().forEach(viewer -> viewer.nextRefresh = 0);
        return List.of();
    }

    public HudCatalog catalog() {
        return catalog;
    }

    private Viewer viewer(Player player) {
        return viewers.computeIfAbsent(player.getUniqueId(), id -> new Viewer());
    }

    /**
     * Whether a player may pick this HUD for themself: its condition has to hold, whatever it checks
     * (permission, group or any other data). Operators choose for others regardless.
     */
    public boolean selfSelectable(Player player, Identifier hud) {
        Condition when = catalog.hud(hud).map(HudDefinition::when).orElse(null);
        return selfSelectable(when, condition -> context.variables().engine().test(condition,
                VariableContext.player(player.getUniqueId()), LogicEngine.Limits.DEFAULT,
                context.world(player, currencies)));
    }

    /** A condition that cannot be evaluated does not hold. */
    static boolean selfSelectable(Condition when, Function<Condition, Result<Boolean>> test) {
        if (when == null) {
            return true;
        }
        Result<Boolean> holds = test.apply(when);
        return holds.isAccepted() && holds.orThrow();
    }

    /** Shows a HUD regardless of conditions until reset or the player leaves. */
    public boolean show(Player player, Identifier hud) {
        if (catalog.hud(hud).isEmpty()) {
            return false;
        }
        viewer(player).manual = hud;
        viewer(player).nextRefresh = 0;
        return true;
    }

    public void hide(Player player) {
        viewer(player).manual = HIDDEN;
        viewer(player).nextRefresh = 0;
    }

    public void reset(Player player) {
        viewer(player).manual = null;
        viewer(player).elements.clear();
        viewer(player).nextRefresh = 0;
    }

    /** Names of the elements of every HUD; {@code animated} keeps those with an animation. */
    public java.util.SortedSet<String> elementNames(boolean animated) {
        return catalog.huds().stream().flatMap(hud -> hud.elements().stream())
                .filter(element -> !animated || element.animation() != null).map(HudElement::name)
                .collect(java.util.stream.Collectors.toCollection(java.util.TreeSet::new));
    }

    /** The element of this name in the player's current HUD, else in any HUD. */
    private Optional<HudElement> element(Viewer viewer, String name, boolean animated) {
        return java.util.stream.Stream.concat(
                        Optional.ofNullable(viewer.current).flatMap(catalog::hud).stream(), catalog.huds().stream())
                .flatMap(hud -> hud.elements().stream())
                .filter(element -> element.name().equals(name) && (!animated || element.animation() != null))
                .findFirst();
    }

    /**
     * Shows, hides or toggles an element for a player until the HUD is reset or
     * the player leaves; its condition still applies.
     *
     * @return whether it is now wanted, or empty when no HUD has such an element
     */
    public Optional<Boolean> setElement(Player player, String name, Visibility visibility) {
        Viewer viewer = viewer(player);
        Optional<HudElement> element = element(viewer, name, false);
        if (element.isEmpty()) {
            return Optional.empty();
        }
        ElementState state = viewer.elements.computeIfAbsent(name, key -> new ElementState());
        boolean wanted = switch (visibility) {
            case SHOW -> true;
            case HIDE -> false;
            case TOGGLE -> !(state.shown == null ? !element.get().hidden() : state.shown);
        };
        state.shown = wanted;
        viewer.nextRefresh = 0;
        return Optional.of(wanted);
    }

    /** Plays, pauses or restarts an element's animation; false when no element of that name has one. */
    public boolean animate(Player player, String name, Playback playback) {
        Viewer viewer = viewer(player);
        Optional<HudElement> element = element(viewer, name, true);
        if (element.isEmpty()) {
            return false;
        }
        ElementState state = viewer.elements.computeIfAbsent(name, key -> new ElementState());
        long elapsed = playback == Playback.RESTART ? 0 : elapsed(state, element.get().animation());
        state.playing = playback != Playback.PAUSE;
        state.elapsed = elapsed;
        state.since = tick;
        viewer.nextRefresh = 0;
        return true;
    }

    /** Ticks an animation has run for this player. */
    private long elapsed(ElementState state, HudElement.Animation animation) {
        if (state == null || state.playing == null) {
            return animation.play() ? tick : 0;
        }
        return state.playing ? state.elapsed + tick - state.since : state.elapsed;
    }

    /** A {@code hud-element} or {@code hud-animation} effect of a menu or screen, for the player who clicked. */
    public void effect(Player player, String type, Map<String, String> arguments) {
        boolean element = type.equals("hud-element");
        if (!player.hasPermission(element ? ELEMENT_PERMISSION : ANIMATION_PERMISSION)) {
            context.messages().send(player, "command.no-permission");
            return;
        }
        String name = arguments.get("element");
        String action = arguments.getOrDefault("do", "").toUpperCase(Locale.ROOT);
        boolean done = element ? setElement(player, name, Visibility.valueOf(action)).isPresent()
                : animate(player, name, Playback.valueOf(action));
        if (!done) {
            context.messages().send(player, "hud.unknown-element", "element", name);
        }
    }

    public Selection selection(Player player) {
        Viewer viewer = viewer(player);
        if (HIDDEN.equals(viewer.manual)) {
            return new Selection(Optional.empty(), "hidden manually");
        }
        if (viewer.manual != null) {
            return new Selection(Optional.of(viewer.manual), "chosen manually");
        }
        return select(player).map(hud -> new Selection(Optional.of(hud.id()), "first matching condition"))
                .orElseGet(() -> new Selection(Optional.empty(), "no HUD condition matches"));
    }

    /** Queues a popup; returns false when the player's queue is full. */
    public boolean popup(Player player, PopupDefinition popup) {
        Viewer viewer = viewer(player);
        synchronized (viewer.popups) {
            if (viewer.popups.size() >= MAX_QUEUED_POPUPS) {
                return false;
            }
            viewer.popups.addLast(popup);
        }
        return true;
    }

    private Optional<HudDefinition> select(Player player) {
        PlayerWorld world = context.world(player, currencies);
        VariableContext variables = VariableContext.player(player.getUniqueId());
        for (HudDefinition hud : catalog.huds()) {
            if (hud.when() == null) {
                return Optional.of(hud);
            }
            Result<Boolean> matches = context.variables().engine().test(hud.when(), variables,
                    LogicEngine.Limits.DEFAULT, world);
            if (matches.isAccepted() && matches.orThrow()) {
                return Optional.of(hud);
            }
        }
        return Optional.empty();
    }

    private void step() {
        tick += TICK_STEP;
        for (Player player : context.plugin().getServer().getOnlinePlayers()) {
            Viewer viewer = viewer(player);
            stepPopup(player, viewer);
            boolean popupOnActionbar = viewer.popup != null
                    && viewer.popup.surface() == PopupDefinition.Surface.ACTIONBAR;
            if (tick >= viewer.nextRefresh || (!popupOnActionbar && needsActionbarResend(viewer))) {
                refresh(player, viewer);
            }
        }
    }

    private boolean needsActionbarResend(Viewer viewer) {
        return viewer.actionbar != null && tick - viewer.actionbarSentAt >= ACTIONBAR_RESEND_TICKS;
    }

    private void stepPopup(Player player, Viewer viewer) {
        if (viewer.popup != null && tick < viewer.popupEnds) {
            return;
        }
        viewer.popup = null;
        PopupDefinition next;
        synchronized (viewer.popups) {
            next = viewer.popups.pollFirst();
        }
        if (next == null) {
            return;
        }
        viewer.popup = next;
        viewer.popupEnds = tick + Math.max(TICK_STEP, next.millis() / 50);
        PlayerWorld world = context.world(player, currencies);
        Component text = context.text().render(next.text(), player, world, null);
        if (next.surface() == PopupDefinition.Surface.TITLE) {
            Component subtitle = next.subtitle() == null ? Component.empty()
                    : context.text().render(next.subtitle(), player, world, null);
            player.showTitle(Title.title(text, subtitle, Title.Times.times(Duration.ofMillis(150),
                    Duration.ofMillis(next.millis()), Duration.ofMillis(250))));
        } else {
            player.sendActionBar(text);
            viewer.actionbarSentAt = tick;
        }
    }

    private void refresh(Player player, Viewer viewer) {
        Optional<HudDefinition> hud;
        if (HIDDEN.equals(viewer.manual)) {
            hud = Optional.empty();
        } else if (viewer.manual != null) {
            hud = catalog.hud(viewer.manual);
        } else {
            hud = select(player);
        }
        viewer.current = hud.map(HudDefinition::id).orElse(null);
        viewer.nextRefresh = tick + hud.map(HudDefinition::refreshTicks).orElse(20);
        PlayerWorld world = context.world(player, currencies);
        boolean popupOnActionbar = viewer.popup != null && viewer.popup.surface() == PopupDefinition.Surface.ACTIONBAR;
        Component actionbar = hud.map(HudDefinition::actionbar).filter(Objects::nonNull)
                .map(text -> context.text().render(text, player, world, null)).orElse(null);
        if (hud.isPresent() && !hud.get().elements().isEmpty() && context.bedrock().player(player.getUniqueId())) {
            // the shader that places elements does not exist on Bedrock: they are written after the action bar
            Component elements = asText(player, viewer, hud.get(), world).orElse(null);
            if (elements != null) {
                actionbar = actionbar == null ? elements
                        : Component.textOfChildren(actionbar, Component.text("  "), elements);
            }
        }
        if (!popupOnActionbar && actionbar != null
                && (!actionbar.equals(viewer.actionbar) || needsActionbarResend(viewer))) {
            player.sendActionBar(actionbar);
            viewer.actionbarSentAt = tick;
        }
        viewer.actionbar = actionbar;
        updateElements(player, viewer, hud.orElse(null), world);
        updateBar(player, viewer, hud.map(HudDefinition::bossbar).orElse(null), world);
        updateSidebar(player, viewer, hud.orElse(null), world);
    }

    private void updateElements(Player player, Viewer viewer, HudDefinition hud, PlayerWorld world) {
        var pack = context.glyphs().hud().orElse(null);
        Optional<Component> drawn = Optional.empty();
        if (pack != null && hud != null && !hud.elements().isEmpty()
                && !context.glyphs().lacksPack(player.getUniqueId())
                && !context.bedrock().player(player.getUniqueId())) {
            drawn = draw(player, viewer, hud, world, pack);
        }
        if (drawn.isEmpty()) {
            if (viewer.carrier != null) {
                player.hideBossBar(viewer.carrier);
                viewer.carrier = null;
            }
            return;
        }
        if (viewer.carrier == null) {
            viewer.carrier = BossBar.bossBar(drawn.get(), 0f,
                    BossBar.Color.valueOf(pack.carrier().toUpperCase(Locale.ROOT)), BossBar.Overlay.PROGRESS);
            // the carrier has to be the first bar, where the pack expects its text
            if (viewer.bar != null) {
                player.hideBossBar(viewer.bar);
            }
            player.showBossBar(viewer.carrier);
            if (viewer.bar != null) {
                player.showBossBar(viewer.bar);
            }
        } else if (!viewer.carrier.name().equals(drawn.get())) {
            viewer.carrier.name(drawn.get());
        }
    }

    private Optional<Component> draw(Player player, Viewer viewer, HudDefinition hud, PlayerWorld world,
                                     PackCompiler.Hud pack) {
        HudRenderer renderer = new HudRenderer(id -> {
            int[] size = pack.sprites().get(id);
            return size == null ? null : context.glyphs().component(id)
                    .map(glyph -> new HudRenderer.Sprite(glyph, size[1], size[0])).orElse(null);
        }, context.glyphs()::space);
        VariableContext variables = VariableContext.player(player.getUniqueId());
        for (HudElement element : hud.elements()) {
            ElementState state = viewer.elements.get(element.name());
            if (!shows(element, state, variables, world)) {
                continue;
            }
            HudElement.Animation animation = element.animation();
            int frame = 0;
            int sway = 0;
            if (animation != null) {
                long elapsed = elapsed(state, animation);
                boolean playing = state == null || state.playing == null ? animation.play() : state.playing;
                if (playing) {
                    viewer.nextRefresh = Math.min(viewer.nextRefresh, tick + TICK_STEP);
                }
                switch (animation.motion()) {
                    case FRAMES -> frame = (int) (elapsed / animation.period() % element.frames());
                    case BLINK -> {
                        if (elapsed / animation.period() % 2 != 0) {
                            continue;
                        }
                    }
                    case SWAY -> sway = (int) Math.round(animation.distance()
                            * Math.sin(2 * Math.PI * (elapsed % animation.period()) / animation.period()));
                }
            }
            switch (element.kind()) {
                case BAR -> drawBar(renderer, player, hud, element, world, pack.screen(), sway);
                case TEXT -> {
                    int ascent = HudLayout.ascent(element.anchor(), element.y(), 8, pack.screen());
                    HudText.Line line = HudText.line(context.text().render(element.text(), player, world, null),
                            Key.key(PackCompiler.NAMESPACE, HudLayout.textFont(ascent)));
                    renderer.text(line, HudLayout.left(element.anchor(), element.x(), line.width(), pack.screen())
                            + sway);
                }
                case IMAGE -> {
                    String id = HudLayout.glyph(hud.id(), element.name(), Integer.toString(frame));
                    int[] size = pack.sprites().get(id);
                    var glyph = context.glyphs().component(id);
                    if (size != null && glyph.isPresent()) {
                        renderer.image(new HudRenderer.Sprite(glyph.get(), size[1], size[0]),
                                HudLayout.left(element.anchor(), element.x(), size[0], pack.screen()) + sway);
                    }
                }
            }
        }
        return renderer.build();
    }

    private boolean shows(HudElement element, ElementState state, VariableContext variables, PlayerWorld world) {
        if (!(state == null || state.shown == null ? !element.hidden() : state.shown)) {
            return false;
        }
        if (element.when() == null) {
            return true;
        }
        Result<Boolean> shown = context.variables().engine().test(element.when(), variables,
                LogicEngine.Limits.DEFAULT, world);
        return shown.isAccepted() && shown.orThrow();
    }

    /** The visible elements in file order as text; pictures only for a client with the pack characters. */
    private Optional<Component> asText(Player player, Viewer viewer, HudDefinition hud, PlayerWorld world) {
        VariableContext variables = VariableContext.player(player.getUniqueId());
        List<Component> parts = new ArrayList<>();
        for (HudElement element : hud.elements()) {
            if (!shows(element, viewer.elements.get(element.name()), variables, world)) {
                continue;
            }
            switch (element.kind()) {
                case BAR -> {
                    HudElement.Bar bar = element.bar();
                    GameMode mode = player.getGameMode();
                    double value = number(player, bar.value(), world);
                    double max = number(player, bar.max(), world);
                    if ((!bar.creative() && (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR))
                            || (bar.hideFull() && value >= max)) {
                        continue;
                    }
                    parts.add(BedrockHudText.bar(element.name(),
                            (HudRenderer.halves(value, max, bar.segments()) + 1) / 2, bar.segments(), bar.reverse(),
                            TextColor.color(bar.fill() & 0xFFFFFF)));
                }
                case TEXT -> parts.add(context.text().render(element.text(), player, world, null));
                case IMAGE -> {
                    if (!context.bedrock().lacksGlyphs(player.getUniqueId())) {
                        context.glyphs().component(HudLayout.glyph(hud.id(), element.name(), "0"))
                                .ifPresent(glyph -> parts.add(GlyphIndex.untinted(glyph)));
                    }
                }
            }
        }
        return BedrockHudText.line(parts);
    }

    private void drawBar(HudRenderer renderer, Player player, HudDefinition hud, HudElement element,
                         PlayerWorld world, HudLayout.Screen screen, int sway) {
        HudElement.Bar bar = element.bar();
        GameMode mode = player.getGameMode();
        if (!bar.creative() && (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR)) {
            return;
        }
        double value = number(player, bar.value(), world);
        double max = number(player, bar.max(), world);
        if (bar.hideFull() && value >= max) {
            return;
        }
        renderer.bar(bar, HudLayout.glyph(hud.id(), element.name(), ""),
                HudLayout.left(element.anchor(), element.x(), HudArt.width(bar), screen) + sway,
                HudRenderer.halves(value, max, bar.segments()));
    }

    private void updateSidebar(Player player, Viewer viewer, HudDefinition hud, PlayerWorld world) {
        HudDefinition.Sidebar definition = hud == null ? null : hud.sidebar();
        if (definition == null) {
            removeSidebar(viewer);
            return;
        }
        if (viewer.sidebar != null && !hud.id().equals(viewer.sidebarHud)) {
            removeSidebar(viewer);
        }
        Component title = context.text().render(definition.title(), player, world, null);
        if (viewer.sidebar == null) {
            viewer.sidebar = new SidebarView(player, title);
            viewer.sidebarHud = hud.id();
        }
        VariableContext variables = VariableContext.player(player.getUniqueId());
        List<Component> lines = new ArrayList<>();
        for (HudDefinition.Line line : definition.lines()) {
            if (line.when() != null) {
                Result<Boolean> shown = context.variables().engine().test(line.when(), variables,
                        LogicEngine.Limits.DEFAULT, world);
                if (!shown.isAccepted() || !shown.orThrow()) {
                    continue;
                }
            }
            lines.add(context.text().render(line.text(), player, world, null));
        }
        viewer.sidebar.update(title, lines);
    }

    private static void removeSidebar(Viewer viewer) {
        if (viewer.sidebar != null) {
            viewer.sidebar.close();
            viewer.sidebar = null;
            viewer.sidebarHud = null;
        }
    }

    private void updateBar(Player player, Viewer viewer, HudDefinition.Bar definition, PlayerWorld world) {
        if (definition == null) {
            if (viewer.bar != null) {
                player.hideBossBar(viewer.bar);
                viewer.bar = null;
            }
            return;
        }
        Component name = context.text().render(definition.text(), player, world, null);
        float progress = progress(player, definition, world);
        BossBar.Color color = BossBar.Color.valueOf(definition.color().toUpperCase(Locale.ROOT));
        BossBar.Overlay overlay = BossBar.Overlay.valueOf(definition.overlay().toUpperCase(Locale.ROOT));
        if (viewer.bar == null) {
            viewer.bar = BossBar.bossBar(name, progress, color, overlay);
            player.showBossBar(viewer.bar);
            return;
        }
        if (!viewer.bar.name().equals(name)) {
            viewer.bar.name(name);
        }
        if (viewer.bar.progress() != progress) {
            viewer.bar.progress(progress);
        }
        if (viewer.bar.color() != color) {
            viewer.bar.color(color);
        }
        if (viewer.bar.overlay() != overlay) {
            viewer.bar.overlay(overlay);
        }
    }

    private float progress(Player player, HudDefinition.Bar bar, PlayerWorld world) {
        double value = number(player, bar.value(), world);
        double max = number(player, bar.max(), world);
        if (!(max > 0) || !Double.isFinite(value)) {
            return 0f;
        }
        return (float) Math.max(0, Math.min(1, value / max));
    }

    private double number(Player player, Operand operand, PlayerWorld world) {
        Result<VariableValue> value = context.variables().engine().value(operand,
                VariableContext.player(player.getUniqueId()), world);
        return value.isAccepted() && value.orThrow() instanceof VariableValue.NumberValue number ? number.value() : 0;
    }

    private void clear(Player player, Viewer viewer) {
        removeSidebar(viewer);
        if (viewer.carrier != null) {
            player.hideBossBar(viewer.carrier);
        }
        if (viewer.bar != null) {
            player.hideBossBar(viewer.bar);
        }
        if (viewer.popup != null && viewer.popup.surface() == PopupDefinition.Surface.TITLE) {
            player.clearTitle();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Viewer viewer = viewers.remove(event.getPlayer().getUniqueId());
        if (viewer != null) {
            clear(event.getPlayer(), viewer);
        }
    }
}
