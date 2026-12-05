package com.siberanka.vibecore.hologram;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.LogicEngine;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ModuleContext;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.world.PlayerWorld;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Text holograms. Every viewer gets their own text display, hidden from all
 * other players, so each one sees their own placeholders and only the
 * holograms whose condition they meet. Display entities are never saved with
 * the world: they are created only near viewers in loaded chunks and removed
 * when the viewer leaves the range, quits, or the module stops.
 */
public final class HologramModule implements VibeModule, Listener {

    private static final long STEP_TICKS = 10;
    /** Most client interpolation updates sent in one tick; further due displays wait for the next tick. */
    static final int MAX_ANIMATION_UPDATES_PER_TICK = 40;

    private final ModuleContext context;
    private final Path placementsFile;
    private final Map<String, Map<UUID, Shown>> shown = new HashMap<>();
    private volatile HologramCatalog catalog;
    private HologramPlacements placements;
    private BukkitTask task;
    private BukkitTask animator;
    private final PlacementHistory history = new PlacementHistory();
    private boolean savePending;
    private HologramWand wand;
    private long tick;

    /** Where a display is in its animation: the next segment to send and the tick it is due. */
    private static final class AnimationState {
        private final Animation animation;
        private final float baseScale;
        private int index;
        private long dueTick;
        private int remaining = -1;
        private boolean finished;

        AnimationState(Animation animation, float baseScale) {
            this.animation = animation;
            this.baseScale = baseScale;
        }
    }

    /** A display shown to one viewer, the text it currently has and its animation state, if any. */
    private record Shown(TextDisplay entity, Component text, AnimationState animation) {
    }

    public HologramModule(ModuleContext context) {
        this.context = context;
        this.placementsFile = context.plugin().getDataFolder().toPath().resolve("data").resolve("holograms.txt");
    }

    @Override
    public ModuleId id() {
        return ModuleId.HOLOGRAM;
    }

    @Override
    public Optional<String> unsupportedReason() {
        return context.variables().running() ? Optional.empty() : Optional.of("variables are not loaded");
    }

    @Override
    public void start() throws IOException {
        Result<HologramCatalog> loaded = HologramCatalog.load(context.plugin().getDataFolder().toPath(),
                context.variables().definitions());
        if (!loaded.isAccepted()) {
            loaded.problems().forEach(problem -> context.plugin().getLogger().warning("  " + problem));
            throw new IllegalStateException("hologram files are invalid");
        }
        HologramPlacements stored = new HologramPlacements();
        if (Files.isRegularFile(placementsFile, LinkOption.NOFOLLOW_LINKS)) {
            Result<HologramPlacements> read = HologramPlacements.deserialize(
                    Files.readString(placementsFile, StandardCharsets.UTF_8));
            if (!read.isAccepted()) {
                read.problems().forEach(problem -> context.plugin().getLogger().warning("  " + problem));
                throw new IllegalStateException("data/holograms.txt is unreadable; refusing to overwrite it");
            }
            stored = read.orThrow();
        }
        catalog = loaded.orThrow();
        placements = stored;
        context.plugin().getServer().getPluginManager().registerEvents(this, context.plugin());
        wand = new HologramWand(this, context);
        context.plugin().getServer().getPluginManager().registerEvents(wand, context.plugin());
        task = context.tasks().runTimer(this::step, STEP_TICKS, STEP_TICKS);
        animator = context.tasks().runTimer(this::animate, 1, 1);
    }

    @Override
    public void stop() {
        if (task != null) {
            context.tasks().cancel(task);
            task = null;
        }
        if (animator != null) {
            context.tasks().cancel(animator);
            animator = null;
        }
        HandlerList.unregisterAll(this);
        if (wand != null) {
            HandlerList.unregisterAll(wand);
            wand = null;
        }
        if (savePending) {
            savePending = false;
            try {
                AtomicFiles.writeString(placementsFile, placements.serialize());
            } catch (IOException failure) {
                context.plugin().getLogger().severe("Could not save holograms: " + failure.getMessage());
            }
        }
        shown.values().forEach(viewers -> viewers.values().forEach(display -> display.entity().remove()));
        shown.clear();
    }

    @Override
    public List<Problem> reload() {
        Result<HologramCatalog> loaded = HologramCatalog.load(context.plugin().getDataFolder().toPath(),
                context.variables().definitions());
        if (!loaded.isAccepted()) {
            return loaded.problems();
        }
        catalog = loaded.orThrow();
        shown.values().forEach(viewers -> viewers.values().forEach(display -> display.entity().remove()));
        shown.clear();
        return List.of();
    }

    public HologramCatalog catalog() {
        return catalog;
    }

    public HologramPlacements placements() {
        return placements;
    }

    /** The wand tool, or null while the module is stopped. */
    public HologramWand wand() {
        return wand;
    }

    /** Places a design at a location and saves the placements. */
    public Result<HologramPlacements.Placement> place(Identifier design, Location location) {
        return place(design, location, null);
    }

    /** @param actor the player whose undo history records the change, or null */
    public Result<HologramPlacements.Placement> place(Identifier design, Location location, UUID actor) {
        if (catalog.design(design).isEmpty()) {
            return Result.rejected("design", "unknown-design", "no such design");
        }
        Result<HologramPlacements.Placement> added = placements.add(design, location.getWorld().getUID(),
                location.getX(), location.getY(), location.getZ());
        if (added.isAccepted()) {
            record(actor, new PlacementHistory.Change.Placed(added.orThrow()));
            save();
        }
        return added;
    }

    public boolean remove(String id) {
        return remove(id, null);
    }

    public boolean remove(String id, UUID actor) {
        Optional<HologramPlacements.Placement> before = placements.get(id);
        boolean removed = placements.remove(id);
        if (removed) {
            before.ifPresent(placement -> record(actor, new PlacementHistory.Change.Removed(placement)));
            despawn(id.toLowerCase(Locale.ROOT));
            save();
        }
        return removed;
    }

    public Optional<HologramPlacements.Placement> move(String id, Location location) {
        return move(id, location, null);
    }

    public Optional<HologramPlacements.Placement> move(String id, Location location, UUID actor) {
        return relocate(id, location.getWorld().getUID(), location.getX(), location.getY(), location.getZ(), actor,
                false);
    }

    /** Moves a placement up or down by one wand step; the save is deferred so scrolling stays cheap. */
    public Optional<HologramPlacements.Placement> nudge(String id, int direction, UUID actor) {
        return placements.get(id).flatMap(old -> relocate(id, old.world(), old.x(),
                WandMath.nudge(old.y(), direction), old.z(), actor, true));
    }

    private Optional<HologramPlacements.Placement> relocate(String id, UUID world, double x, double y, double z,
                                                            UUID actor, boolean deferSave) {
        Optional<HologramPlacements.Placement> before = placements.get(id);
        Optional<HologramPlacements.Placement> moved = placements.move(id, world, x, y, z);
        moved.ifPresent(placement -> {
            before.ifPresent(old -> record(actor, new PlacementHistory.Change.Moved(old, placement)));
            despawn(placement.id());
            if (deferSave) {
                saveSoon();
            } else {
                save();
            }
        });
        return moved;
    }

    private void record(UUID actor, PlacementHistory.Change change) {
        if (actor != null) {
            history.record(actor, change, System.currentTimeMillis());
        }
    }

    /**
     * Reverts the newest of the player's last {@value PlacementHistory#MAX} changes.
     *
     * @return the reverted change, or empty when there is nothing to undo
     */
    public Optional<PlacementHistory.Change> undo(UUID actor) {
        while (true) {
            Optional<PlacementHistory.Change> popped = history.pop(actor);
            if (popped.isEmpty()) {
                return popped;
            }
            boolean applied = switch (popped.get()) {
                case PlacementHistory.Change.Placed placed -> remove(placed.placement().id(), null);
                case PlacementHistory.Change.Moved moved -> relocate(moved.before().id(), moved.before().world(),
                        moved.before().x(), moved.before().y(), moved.before().z(), null, false).isPresent();
                case PlacementHistory.Change.Removed removed -> {
                    Result<HologramPlacements.Placement> restored = placements.restore(removed.placement());
                    if (restored.isAccepted()) {
                        save();
                    }
                    yield restored.isAccepted();
                }
            };
            if (applied) {
                return popped;
            }
            // the placement was changed by someone else since; try the next older change
        }
    }

    public void forget(UUID actor) {
        history.forget(actor);
    }

    private void saveSoon() {
        if (!savePending) {
            savePending = true;
            context.tasks().runLater(() -> {
                if (savePending) {
                    savePending = false;
                    save();
                }
            }, 20);
        }
    }

    private void save() {
        String text = placements.serialize();
        var submitted = context.workers().trySubmit(() -> {
            AtomicFiles.writeString(placementsFile, text);
            return null;
        });
        if (submitted.isEmpty()) {
            try {
                AtomicFiles.writeString(placementsFile, text);
            } catch (IOException failure) {
                context.plugin().getLogger().severe("Could not save holograms: " + failure.getMessage());
            }
        }
    }

    private void despawn(String placement) {
        Map<UUID, Shown> viewers = shown.remove(placement);
        if (viewers != null) {
            viewers.values().forEach(display -> display.entity().remove());
        }
    }

    private void step() {
        long now = System.currentTimeMillis();
        List<Player> online = new ArrayList<>(context.plugin().getServer().getOnlinePlayers());
        for (HologramPlacements.Placement placement : placements.all()) {
            HologramDesign design = catalog.design(placement.design()).orElse(null);
            World world = context.plugin().getServer().getWorld(placement.world());
            if (design == null || world == null
                    || !world.isChunkLoaded((int) Math.floor(placement.x()) >> 4, (int) Math.floor(placement.z()) >> 4)) {
                despawn(placement.id());
                continue;
            }
            Map<UUID, Shown> viewers = shown.computeIfAbsent(placement.id(), id -> new HashMap<>());
            double range = design.viewRange() * design.viewRange();
            for (Player player : online) {
                Location at = player.getLocation();
                boolean inRange = player.getWorld().equals(world)
                        && placement.distanceSquared(at.getX(), at.getY(), at.getZ()) <= range;
                PlayerWorld facts = context.world(player);
                boolean visible = inRange && meets(design, player, facts);
                Shown current = viewers.get(player.getUniqueId());
                if (!visible) {
                    if (current != null) {
                        current.entity().remove();
                        viewers.remove(player.getUniqueId());
                    }
                    continue;
                }
                Component text = Component.join(JoinConfiguration.newlines(), design.slideAt(now).lines().stream()
                        .map(line -> context.text().render(line, player, facts, null)).toList());
                if (current == null || !current.entity().isValid()) {
                    viewers.put(player.getUniqueId(), spawn(world, placement, design, player, text));
                } else if (!current.text().equals(text)) {
                    current.entity().text(text);
                    viewers.put(player.getUniqueId(), new Shown(current.entity(), text, current.animation()));
                }
            }
            Iterator<Map.Entry<UUID, Shown>> stale = viewers.entrySet().iterator();
            while (stale.hasNext()) {
                Map.Entry<UUID, Shown> entry = stale.next();
                if (context.plugin().getServer().getPlayer(entry.getKey()) == null) {
                    entry.getValue().entity().remove();
                    stale.remove();
                }
            }
        }
        for (String id : List.copyOf(shown.keySet())) {
            if (placements.get(id).isEmpty()) {
                despawn(id);
            }
        }
    }

    private boolean meets(HologramDesign design, Player player, PlayerWorld facts) {
        if (design.visible() == null) {
            return true;
        }
        Result<Boolean> result = context.variables().engine().test(design.visible(),
                VariableContext.player(player.getUniqueId()), LogicEngine.Limits.DEFAULT, facts);
        return result.isAccepted() && result.orThrow();
    }

    /** Sends the due client interpolations, at most {@link #MAX_ANIMATION_UPDATES_PER_TICK} per tick. */
    private void animate() {
        tick++;
        int budget = MAX_ANIMATION_UPDATES_PER_TICK;
        for (Map<UUID, Shown> viewers : shown.values()) {
            for (Shown display : viewers.values()) {
                AnimationState state = display.animation();
                if (state == null || state.finished || tick < state.dueTick || !display.entity().isValid()) {
                    continue;
                }
                if (budget <= 0) {
                    return;
                }
                advance(display.entity(), state);
                budget--;
            }
        }
    }

    /** Sends the next segment of an animation and schedules the one after it. */
    private void advance(TextDisplay entity, AnimationState state) {
        Animation.Plan plan = state.animation.plan();
        Animation.Segment segment = plan.segments().get(state.index);
        int ticks = segment.ticks();
        int interpolation = segment.interpolationTicks();
        if (state.remaining >= 0) {
            ticks = Math.min(ticks, state.remaining);
            interpolation = Math.min(interpolation, state.remaining);
            state.remaining = -1;
        }
        entity.setInterpolationDelay(0);
        entity.setInterpolationDuration(interpolation);
        entity.setTransformation(transformation(segment.target(), state.baseScale));
        long next = state.dueTick + Math.max(1, ticks);
        state.dueTick = tick - state.dueTick > 20 ? tick + Math.max(1, ticks) : next;
        state.index++;
        if (state.index >= plan.segments().size()) {
            if (plan.repeats()) {
                state.index = 0;
            } else {
                state.finished = true;
            }
        }
    }

    static Transformation transformation(Animation.Pose pose, float baseScale) {
        Quaternionf rotation = new Quaternionf().rotateY((float) Math.toRadians(pose.yaw()))
                .rotateX((float) Math.toRadians(pose.pitch())).rotateZ((float) Math.toRadians(pose.roll()));
        float scale = baseScale * pose.scale();
        return new Transformation(new Vector3f(pose.x(), pose.y(), pose.z()), rotation,
                new Vector3f(scale, scale, scale), new Quaternionf());
    }

    private Shown spawn(World world, HologramPlacements.Placement placement, HologramDesign design,
                        Player viewer, Component text) {
        AnimationState state = null;
        Animation.Pose initial = Animation.Pose.REST;
        if (design.animation() != null) {
            Animation animation = design.animation();
            Animation.Plan plan = animation.plan();
            long position = plan.repeats() ? Math.floorMod(tick + animation.phaseTicks(), plan.cycleTicks()) : 0;
            state = new AnimationState(animation, design.scale());
            state.index = plan.locate(position);
            state.dueTick = tick + 1;
            state.remaining = Math.max(1, plan.segments().get(state.index).endTick() - (int) position);
            initial = animation.sample(position / (double) Animation.TICKS_PER_SECOND);
        }
        Animation.Pose startPose = initial;
        Location location = new Location(world, placement.x(), placement.y(), placement.z());
        TextDisplay display = world.spawn(location, TextDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setVisibleByDefault(false);
            entity.text(text);
            entity.setBillboard(Display.Billboard.valueOf(design.billboard().name()));
            entity.setShadowed(design.shadow());
            if (design.background() != null) {
                entity.setDefaultBackground(false);
                entity.setBackgroundColor(Color.fromARGB(design.background()));
            }
            entity.setTransformation(transformation(startPose, design.scale()));
            entity.setViewRange((float) (design.viewRange() / 64.0));
        });
        viewer.showEntity(context.plugin(), display);
        return new Shown(display, text, state);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID viewer = event.getPlayer().getUniqueId();
        history.forget(viewer);
        for (Map<UUID, Shown> viewers : shown.values()) {
            Shown display = viewers.remove(viewer);
            if (display != null) {
                display.entity().remove();
            }
        }
    }
}
