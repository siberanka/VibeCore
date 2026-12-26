package com.siberanka.vibecore.hologram;

import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.core.io.LatestWriter;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.LogicEngine;
import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.siberanka.vibecore.menu.HeadSpec;
import com.siberanka.vibecore.pack.PackSource;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ModuleContext;
import com.siberanka.vibecore.shop.ShopCurrency;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.world.PlayerWorld;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.SequencedSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Holograms. Every viewer gets their own displays, hidden from all
 * other players, so each one sees their own placeholders and only the
 * holograms whose condition they meet. Display entities are never saved with
 * the world: they are created only near viewers in loaded chunks and removed
 * when the viewer leaves the range, quits, or the module stops.
 */
public final class HologramModule implements VibeModule, Listener {

    private static final long STEP_TICKS = 10;
    private static final int[] UNKNOWN_FACE = unknownFace();
    /** Most client interpolation updates sent in one tick; further due displays wait for the next tick. */
    static final int MAX_ANIMATION_UPDATES_PER_TICK = 40;
    /** Most picture frames changed in one tick; the others catch up on a later tick. */
    static final int MAX_FRAME_UPDATES_PER_TICK = 100;
    /** Blocks per font pixel of a text display at scale 1. */
    static final float PIXEL = 0.025f;

    private static int[] unknownFace() {
        String[] rows = {"........", "........", "........", "........", ".##..##.", "........", "..####..", "........"};
        int[] cells = new int[64];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = rows[i / 8].charAt(i % 8) == '#' ? 0xFF3A414D : 0xFF9AA3AE;
        }
        return cells;
    }

    private final ModuleContext context;
    private final Path placementsFile;
    /** Saves run on several workers; the writer keeps an older one from landing last. */
    private final LatestWriter writer;
    private final Map<String, Map<UUID, Shown>> shown = new HashMap<>();
    private final SequencedSet<Part> animatedParts = new LinkedHashSet<>();
    private final SequencedSet<Part> framedParts = new LinkedHashSet<>();
    private SkinSource skins;
    private volatile HologramCatalog catalog;
    /** The currencies the active catalog was validated against. */
    private volatile Map<String, ShopCurrency> currencies = Map.of();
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
        private long startTick;
        private int index;
        private long dueTick;
        private int remaining = -1;
        private boolean finished;

        AnimationState(Animation animation) {
            this.animation = animation;
        }
    }

    /** Where an element sits relative to the hologram, before any animation. */
    record Placement(Vector3f offset, Quaternionf rotation) {
        static final Placement ORIGIN = new Placement(new Vector3f(), new Quaternionf());
    }

    private static final class Part {
        private final Display entity;
        private final AnimationState animation;
        private final float scale;
        private final float spin;
        private final Placement placement;
        /** A player head item shows its back towards the viewer unless it is turned round. */
        private boolean turned;
        private long nextSpinUpdate;
        private List<Component> frames = List.of();
        private HologramDesign.Picture picture;
        private int frame;

        private Part(Display entity, AnimationState animation, float scale, float spin, Placement placement) {
            this.entity = entity;
            this.animation = animation;
            this.scale = scale;
            this.spin = spin;
            this.placement = placement;
        }
    }

    private record Shown(HologramDesign.Slide slide, List<Part> parts) {
        boolean valid() {
            return parts.stream().allMatch(part -> part.entity.isValid());
        }
    }

    private static final long PREVIEW_MILLIS = 30_000;

    /** A design shown to one player only, from the editor. */
    private static final class Preview {
        private final HologramPlacements.Placement at;
        private final HologramDesign design;
        private final int slide;
        private final long started = System.currentTimeMillis();
        private final Runnable done;
        private Shown shown;

        private Preview(HologramPlacements.Placement at, HologramDesign design, int slide, Runnable done) {
            this.at = at;
            this.design = design;
            this.slide = slide;
            this.done = done;
        }
    }

    private final Map<UUID, Preview> previews = new HashMap<>();

    public HologramModule(ModuleContext context) {
        this.context = context;
        this.placementsFile = context.plugin().getDataFolder().toPath().resolve("data").resolve("holograms.txt");
        this.writer = new LatestWriter(placementsFile);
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
        var configured = context.currencies().get();
        Result<HologramCatalog> loaded = HologramCatalog.load(context.plugin().getDataFolder().toPath(),
                context.variables().definitions(), configured.keySet());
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
        currencies = configured;
        placements = stored;
        skins = new SkinSource(context);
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
        if (savePending || writer.behind()) {
            savePending = false;
            try {
                writer.write(writer.stamp(), placements.serialize());
            } catch (IOException failure) {
                context.plugin().getLogger().severe("Could not save holograms: " + failure.getMessage());
            }
        }
        shown.values().forEach(viewers -> viewers.values().forEach(this::remove));
        shown.clear();
        List.copyOf(previews.keySet()).forEach(viewer -> endPreview(viewer, false));
        framedParts.clear();
    }

    @Override
    public List<Problem> validate(Path candidate, Map<Identifier, VariableDefinition> variables) {
        return HologramCatalog.load(candidate, variables, context.currencies().get().keySet()).problems();
    }

    @Override
    public List<Problem> reload() {
        var configured = context.currencies().get();
        Result<HologramCatalog> loaded = HologramCatalog.load(context.plugin().getDataFolder().toPath(),
                context.variables().definitions(), configured.keySet());
        if (!loaded.isAccepted()) {
            return loaded.problems();
        }
        catalog = loaded.orThrow();
        currencies = configured;
        shown.values().forEach(viewers -> viewers.values().forEach(this::remove));
        shown.clear();
        return List.of();
    }

    /**
     * Shows a design a few blocks ahead of one player for half a minute, or until they sneak.
     *
     * @param slide the slide to stay on, or -1 to play them all
     * @param done  called when the player or the time ends it
     */
    public boolean preview(Player viewer, HologramDesign design, int slide, Runnable done) {
        if (context.bedrock().player(viewer.getUniqueId()) || design.slides().size() <= slide) {
            return false;
        }
        endPreview(viewer.getUniqueId(), false);
        Location eye = viewer.getEyeLocation();
        Location at = eye.clone().add(eye.getDirection().setY(0).normalize().multiply(3.5)).add(0, -0.4, 0);
        previews.put(viewer.getUniqueId(), new Preview(new HologramPlacements.Placement("preview", design.id(),
                at.getWorld().getUID(), at.getX(), at.getY(), at.getZ()), design, slide, done));
        step();
        return true;
    }

    private void endPreview(UUID viewer, boolean back) {
        Preview preview = previews.remove(viewer);
        if (preview != null) {
            if (preview.shown != null) {
                remove(preview.shown);
            }
            if (back) {
                context.tasks().runLater(preview.done, 1);
            }
        }
    }

    private void stepPreviews(long now) {
        for (var entry : List.copyOf(previews.entrySet())) {
            Preview preview = entry.getValue();
            Player player = context.plugin().getServer().getPlayer(entry.getKey());
            if (player == null || !player.getWorld().getUID().equals(preview.at.world())
                    || now - preview.started > PREVIEW_MILLIS) {
                endPreview(entry.getKey(), player != null);
                continue;
            }
            var slide = preview.slide < 0 ? preview.design.slideAt(now - preview.started)
                    : preview.design.slides().get(preview.slide);
            boolean textOnly = textOnly(slide);
            if (preview.shown == null || !preview.shown.valid()
                    || preview.shown.slide() != slide && !(textOnly && textOnly(preview.shown.slide()))) {
                if (preview.shown != null) {
                    remove(preview.shown);
                }
                preview.shown = spawn(player.getWorld(), preview.at, preview.design, player, slide, textOnly);
            }
            refreshText(preview.shown, slide, textOnly, player, context.world(player, currencies));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (event.isSneaking()) {
            endPreview(event.getPlayer().getUniqueId(), true);
        }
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
        long stamp = writer.stamp();
        var submitted = context.workers().trySubmit(() -> {
            writer.write(stamp, text);
            return null;
        });
        if (submitted.isEmpty()) {
            try {
                writer.write(stamp, text);
            } catch (IOException failure) {
                context.plugin().getLogger().severe("Could not save holograms: " + failure.getMessage());
            }
        }
    }

    private void remove(Shown display) {
        for (Part part : display.parts()) {
            animatedParts.remove(part);
            framedParts.remove(part);
            part.entity.remove();
        }
    }

    private void despawn(String placement) {
        Map<UUID, Shown> viewers = shown.remove(placement);
        if (viewers != null) {
            viewers.values().forEach(this::remove);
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
                PlayerWorld facts = context.world(player, currencies);
                // display entities are not shown to Bedrock players
                boolean visible = inRange && !context.bedrock().player(player.getUniqueId())
                        && meets(design, player, facts);
                Shown current = viewers.get(player.getUniqueId());
                if (!visible) {
                    if (current != null) {
                        remove(current);
                        viewers.remove(player.getUniqueId());
                    }
                    continue;
                }
                var slide = design.slideAt(now);
                boolean textOnly = textOnly(slide);
                boolean compatible = current != null && current.valid()
                        && (current.slide() == slide || textOnly && textOnly(current.slide()));
                if (!compatible) {
                    if (current != null) {
                        remove(current);
                        viewers.remove(player.getUniqueId());
                    }
                    current = spawn(world, placement, design, player, slide, textOnly);
                    viewers.put(player.getUniqueId(), current);
                }
                refreshText(current, slide, textOnly, player, facts);
            }
            Iterator<Map.Entry<UUID, Shown>> stale = viewers.entrySet().iterator();
            while (stale.hasNext()) {
                Map.Entry<UUID, Shown> entry = stale.next();
                if (context.plugin().getServer().getPlayer(entry.getKey()) == null) {
                    remove(entry.getValue());
                    stale.remove();
                }
            }
        }
        for (String id : List.copyOf(shown.keySet())) {
            if (placements.get(id).isEmpty()) {
                despawn(id);
            }
        }
        stepPreviews(now);
    }

    private boolean meets(HologramDesign design, Player player, PlayerWorld facts) {
        if (design.visible() == null) {
            return true;
        }
        Result<Boolean> result = context.variables().engine().test(design.visible(),
                VariableContext.player(player.getUniqueId()), LogicEngine.Limits.DEFAULT, facts);
        return result.isAccepted() && result.orThrow();
    }

    private static boolean textOnly(HologramDesign.Slide slide) {
        return slide.elements().isEmpty() && slide.lines().stream().allMatch(HologramDesign.Text.class::isInstance);
    }

    /** Sends the due client interpolations, at most {@link #MAX_ANIMATION_UPDATES_PER_TICK} per tick. */
    private void animate() {
        tick++;
        animateFrames(System.currentTimeMillis());
        int budget = MAX_ANIMATION_UPDATES_PER_TICK;
        int remaining = animatedParts.size();
        while (budget > 0 && remaining-- > 0) {
            Part part = animatedParts.removeFirst();
            AnimationState state = part.animation;
            if (!part.entity.isValid() || (part.spin == 0 && state.finished)) {
                continue;
            }
            animatedParts.addLast(part);
            if (part.spin != 0) {
                if (tick < part.nextSpinUpdate) {
                    continue;
                }
                part.entity.setInterpolationDelay(0);
                part.entity.setInterpolationDuration(4);
                long targetTick = tick + 4;
                part.entity.setTransformation(transform(part, sample(state, targetTick), targetTick));
                part.nextSpinUpdate = targetTick;
            } else {
                if (tick < state.dueTick) {
                    continue;
                }
                advance(part, state);
            }
            budget--;
        }
    }

    private void animateFrames(long now) {
        int budget = MAX_FRAME_UPDATES_PER_TICK;
        int remaining = framedParts.size();
        while (budget > 0 && remaining-- > 0) {
            Part part = framedParts.removeFirst();
            if (!part.entity.isValid()) {
                continue;
            }
            framedParts.addLast(part);
            int frame = part.picture.frameAt(now);
            if (frame != part.frame) {
                part.frame = frame;
                ((TextDisplay) part.entity).text(part.frames.get(frame));
                budget--;
            }
        }
    }

    private static Animation.Pose sample(AnimationState state, long targetTick) {
        return state == null ? Animation.Pose.REST : state.animation.sample(
                (targetTick - state.startTick) / (double) Animation.TICKS_PER_SECOND);
    }

    /** Sends the next segment of an animation and schedules the one after it. */
    private void advance(Part part, AnimationState state) {
        Display entity = part.entity;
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
        entity.setTransformation(transform(part, segment.target(), tick));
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
        return transformation(pose, baseScale, Placement.ORIGIN);
    }

    /** An animation moves a canvas as one body: it turns and scales the elements' offsets with it. */
    static Transformation transformation(Animation.Pose pose, float baseScale, Placement placement) {
        Quaternionf turn = new Quaternionf().rotateY((float) Math.toRadians(pose.yaw()))
                .rotateX((float) Math.toRadians(pose.pitch())).rotateZ((float) Math.toRadians(pose.roll()));
        float scale = baseScale * pose.scale();
        Vector3f translation = turn.transform(new Vector3f(placement.offset()).mul(pose.scale()))
                .add(pose.x(), pose.y(), pose.z());
        return new Transformation(translation, turn.mul(placement.rotation(), new Quaternionf()),
                new Vector3f(scale, scale, scale), new Quaternionf());
    }

    /**
     * Where an element's display goes so that its anchor point lies on the offset and stays there while it is
     * rotated.
     *
     * @param width  of the display at its total scale, in blocks
     * @param bottom whether the display's own origin is at its bottom edge (text) or its centre (models)
     */
    static Placement place(HologramDesign.Element element, float scale, float width, float height, boolean bottom) {
        Quaternionf rotation = new Quaternionf().rotateY((float) Math.toRadians(element.yaw()))
                .rotateX((float) Math.toRadians(element.pitch())).rotateZ((float) Math.toRadians(element.roll()));
        Vector3f anchor = new Vector3f(element.anchor().horizontal() * width / 2,
                (element.anchor().vertical() + (bottom ? 1 : 0)) * height / 2, 0);
        Vector3f offset = new Vector3f(element.x(), element.y(), element.z() + element.layer() * 0.01f)
                .mul(scale).sub(rotation.transform(anchor));
        return new Placement(offset, rotation);
    }

    private static Transformation transform(Part part, Animation.Pose pose, long tick) {
        Transformation result = transformation(pose, part.scale, part.placement);
        if (part.turned) {
            result.getRightRotation().rotateY((float) Math.PI);
        }
        if (part.spin != 0) {
            result.getRightRotation().rotateY((float) Math.toRadians(
                    (tick * (double) part.spin / Animation.TICKS_PER_SECOND) % 360));
        }
        if (part.entity instanceof BlockDisplay) {
            Vector3f center = new Vector3f(result.getScale()).mul(-0.5f);
            result.getLeftRotation().transform(center);
            result.getTranslation().add(center);
        }
        return result;
    }

    private static List<HologramDesign.Line> contents(HologramDesign.Slide slide) {
        return slide.elements().isEmpty() ? slide.lines()
                : slide.elements().stream().map(HologramDesign.Element::content).toList();
    }

    private void refreshText(Shown shown, HologramDesign.Slide slide, boolean textOnly,
                             Player viewer, PlayerWorld facts) {
        if (textOnly) {
            Component text = Component.join(JoinConfiguration.newlines(), slide.lines().stream()
                    .map(line -> context.text().render(((HologramDesign.Text) line).value(), viewer, facts, null))
                    .toList());
            updateText((TextDisplay) shown.parts().getFirst().entity, text);
            return;
        }
        List<HologramDesign.Line> contents = contents(slide);
        for (int i = 0; i < contents.size(); i++) {
            Part part = shown.parts().get(i);
            switch (contents.get(i)) {
                case HologramDesign.Text line -> updateText((TextDisplay) part.entity,
                        context.text().render(line.value(), viewer, facts, null));
                case HologramDesign.Face face -> updateText((TextDisplay) part.entity, face(face, viewer));
                case HologramDesign.Picture picture -> {
                    part.frames = frames(picture, viewer);
                    part.frame = picture.frameAt(System.currentTimeMillis());
                    updateText((TextDisplay) part.entity, part.frames.get(part.frame));
                }
                default -> { }
            }
        }
    }

    /** The character of every frame, or the picture's name for a viewer without the pack. */
    private List<Component> frames(HologramDesign.Picture picture, Player viewer) {
        List<Component> frames = new ArrayList<>(picture.glyphs().size());
        for (String glyph : picture.glyphs()) {
            frames.add(context.glyphs().lacksPack(viewer.getUniqueId()) ? Component.text("[" + picture.alt() + "]")
                    : context.glyphs().component(glyph).map(c -> c.color(NamedTextColor.WHITE))
                    .orElseGet(() -> Component.text("[" + picture.alt() + "]")));
        }
        return frames;
    }

    private Component face(HologramDesign.Face face, Player viewer) {
        if (context.glyphs().component(PackSource.PIXEL).isEmpty()
                || context.glyphs().lacksPack(viewer.getUniqueId())) {
            return Component.empty();
        }
        int[] cells = skins.face(face.source(), viewer, face.hat());
        // a viewer without a known skin, or a skin still loading, gets a neutral face so the layout holds
        return PixelArt.rows(cells == null ? UNKNOWN_FACE : cells, 8, context.glyphs());
    }

    private static void updateText(TextDisplay display, Component text) {
        if (!text.equals(display.text())) {
            display.text(text);
        }
    }

    private Shown spawn(World world, HologramPlacements.Placement placement, HologramDesign design,
                        Player viewer, HologramDesign.Slide slide, boolean textOnly) {
        Location location = new Location(world, placement.x(), placement.y(), placement.z());
        List<Part> parts = new ArrayList<>();
        try {
            if (textOnly) {
                spawnPart(parts, location, design, new HologramDesign.Text(""), design.scale(),
                        design.billboard(), Placement.ORIGIN, viewer);
            } else if (!slide.elements().isEmpty()) {
                for (HologramDesign.Element element : slide.elements()) {
                    HologramDesign.Line content = element.content();
                    float scale = design.scale() * element.scale() * scaleOf(content);
                    float width = widthOf(content) * scale;
                    float height = heightOf(content) * scale;
                    Placement at = place(element, design.scale(), width, height, textLike(content));
                    spawnPart(parts, location, design, content, scale, element.billboard(), at, viewer);
                }
            } else {
                float top = 0;
                for (HologramDesign.Line line : slide.lines()) {
                    float scale = design.scale() * scaleOf(line);
                    float height = line instanceof HologramDesign.Text ? scale * 0.3f
                            : textLike(line) ? heightOf(line) * scale : scale;
                    // lines stack downwards; a text display is anchored at its bottom, models at their centre
                    float offset = textLike(line) ? top - height : top - height / 2;
                    top -= height + 0.08f;
                    boolean flat = line instanceof HologramDesign.Item || line instanceof HologramDesign.Block;
                    spawnPart(parts, location.clone().add(0, offset, 0), design, line, scale,
                            flat ? HologramDesign.Billboard.FIXED : design.billboard(), Placement.ORIGIN, viewer);
                }
            }
            for (Part part : parts) {
                viewer.showEntity(context.plugin(), part.entity);
            }
            for (Part part : parts) {
                if (part.animation != null || part.spin != 0) {
                    animatedParts.add(part);
                }
                if (part.frames.size() > 1) {
                    framedParts.add(part);
                }
            }
            return new Shown(slide, List.copyOf(parts));
        } catch (RuntimeException failure) {
            parts.forEach(part -> part.entity.remove());
            throw failure;
        }
    }

    private static float scaleOf(HologramDesign.Line line) {
        return switch (line) {
            case HologramDesign.Item item -> item.scale();
            case HologramDesign.Block block -> block.scale();
            case HologramDesign.Head head -> head.scale();
            case HologramDesign.Picture picture -> picture.scale();
            case HologramDesign.Face face -> face.scale();
            case HologramDesign.Text ignored -> 1;
        };
    }

    private static boolean textLike(HologramDesign.Line line) {
        return line instanceof HologramDesign.Text || line instanceof HologramDesign.Picture
                || line instanceof HologramDesign.Face;
    }

    /** Blocks at scale 1; the width of text is not known to the server, and text has no side anchors. */
    private static float widthOf(HologramDesign.Line line) {
        return switch (line) {
            case HologramDesign.Picture picture -> picture.width() * PIXEL;
            case HologramDesign.Face ignored -> 80 * PIXEL;
            case HologramDesign.Head ignored -> 0.5f;
            case HologramDesign.Text ignored -> 0;
            default -> 1;
        };
    }

    private static float heightOf(HologramDesign.Line line) {
        return switch (line) {
            case HologramDesign.Picture picture -> picture.height() * PIXEL;
            case HologramDesign.Face ignored -> 80 * PIXEL;
            case HologramDesign.Head ignored -> 0.5f;
            case HologramDesign.Text text -> 10 * PIXEL * (text.value().split("<newline>|<br>|\n", -1).length);
            default -> 1;
        };
    }

    private void spawnPart(List<Part> parts, Location location, HologramDesign design, HologramDesign.Line line,
                           float scale, HologramDesign.Billboard billboard, Placement placement, Player viewer) {
        AnimationState animation = null;
        if (design.animation() != null) {
            Animation specification = design.animation();
            Animation.Plan plan = specification.plan();
            long position = plan.repeats() ? Math.floorMod(tick + specification.phaseTicks(), plan.cycleTicks()) : 0;
            animation = new AnimationState(specification);
            animation.startTick = tick - position;
            animation.index = plan.locate(position);
            animation.dueTick = tick + 1;
            animation.remaining = Math.max(1, plan.segments().get(animation.index).endTick() - (int) position);
        }
        AnimationState state = animation;
        Class<? extends Display> type = switch (line) {
            case HologramDesign.Item ignored -> ItemDisplay.class;
            case HologramDesign.Head ignored -> ItemDisplay.class;
            case HologramDesign.Block ignored -> BlockDisplay.class;
            default -> TextDisplay.class;
        };
        location.getWorld().spawn(location, type, entity -> {
            entity.setPersistent(false);
            entity.setVisibleByDefault(false);
            entity.setViewRange((float) (design.viewRange() / 64.0));
            entity.setBillboard(Display.Billboard.valueOf(billboard.name()));
            float spin = 0;
            List<Component> frames = List.of();
            switch (line) {
                case HologramDesign.Item item -> {
                    ItemStack stack = new ItemStack(Material.matchMaterial(item.material()));
                    stack.editMeta(meta -> {
                        if (item.model() != null
                                && context.glyphs().showsModel(item.model().toString(), viewer.getUniqueId())) {
                            meta.setItemModel(item.model());
                        }
                        if (item.customModelData() != null) {
                            meta.setCustomModelData(item.customModelData());
                        }
                    });
                    ((ItemDisplay) entity).setItemStack(stack);
                    ((ItemDisplay) entity).setItemDisplayTransform(
                            ItemDisplay.ItemDisplayTransform.valueOf(item.display()));
                    spin = item.spin();
                }
                case HologramDesign.Head head -> {
                    ((ItemDisplay) entity).setItemStack(headItem(head.source(), viewer));
                    spin = head.spin();
                }
                case HologramDesign.Block block -> ((BlockDisplay) entity).setBlock(Bukkit.createBlockData(block.data()));
                case HologramDesign.Text ignored -> {
                    TextDisplay text = (TextDisplay) entity;
                    text.setShadowed(design.shadow());
                    if (design.background() != null) {
                        text.setDefaultBackground(false);
                        text.setBackgroundColor(Color.fromARGB(design.background()));
                    }
                }
                case HologramDesign.Picture picture -> {
                    TextDisplay text = art((TextDisplay) entity);
                    frames = frames(picture, viewer);
                    text.text(frames.get(picture.frameAt(System.currentTimeMillis())));
                }
                case HologramDesign.Face face -> art((TextDisplay) entity).text(face(face, viewer));
            }
            Part part = new Part(entity, state, scale, spin, placement);
            part.turned = line instanceof HologramDesign.Head;
            if (line instanceof HologramDesign.Picture picture) {
                part.picture = picture;
                part.frames = frames;
                part.frame = picture.frameAt(System.currentTimeMillis());
            }
            parts.add(part);
            entity.setTransformation(transform(part, sample(state, tick), tick));
        });
    }

    /** Pictures keep their own colours: no background, no shadow, full light and never wrapped. */
    private static TextDisplay art(TextDisplay text) {
        text.setDefaultBackground(false);
        text.setBackgroundColor(Color.fromARGB(0));
        text.setBrightness(new Display.Brightness(15, 15));
        text.setLineWidth(10_000);
        return text;
    }

    private ItemStack headItem(String source, Player viewer) {
        ItemStack stack = new ItemStack(Material.PLAYER_HEAD);
        stack.editMeta(SkullMeta.class, meta -> {
            UUID id = HeadSpec.uuid(source);
            if (source.equals(HeadSpec.VIEWER)) {
                meta.setPlayerProfile(viewer.getPlayerProfile());
            } else if (id != null) {
                Player online = Bukkit.getPlayer(id);
                // an offline player keeps the default skin; nothing is looked up
                meta.setPlayerProfile(online != null ? online.getPlayerProfile() : Bukkit.createProfile(id));
            } else {
                PlayerProfile profile = Bukkit.createProfile(
                        UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)), "VibeCore");
                profile.setProperty(new ProfileProperty("textures", source));
                meta.setPlayerProfile(profile);
            }
        });
        return stack;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID viewer = event.getPlayer().getUniqueId();
        history.forget(viewer);
        endPreview(viewer, false);
        for (Map<UUID, Shown> viewers : shown.values()) {
            Shown display = viewers.remove(viewer);
            if (display != null) {
                remove(display);
            }
        }
    }
}
