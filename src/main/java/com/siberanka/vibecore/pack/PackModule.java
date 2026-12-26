package com.siberanka.vibecore.pack;

import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.core.config.CoreSettings;
import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.core.task.BoundedWorkers;
import com.siberanka.vibecore.core.task.TaskTracker;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.pack.registry.StableIdRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Builds the Java resource pack from {@code assets/} on a background worker.
 * A failed build leaves the previous pack file, hash and glyph assignments in
 * place; glyph code points are kept in {@code data/glyphs.txt} so they never
 * move between builds.
 */
public final class PackModule implements VibeModule, Listener {

    /** Result of the last successful build. */
    public record Build(String sha1, int bytes, int glyphs, int items, Instant builtAt) {
    }

    private final JavaPlugin plugin;
    private final TaskTracker tasks;
    private final BoundedWorkers workers;
    private final GlyphIndex glyphs;
    private final Path registryFile;
    private final Path packFile;
    private final AtomicBoolean building = new AtomicBoolean();
    private final DesignHistory history;
    private final BedrockPacks bedrockPacks;
    /** Set when files changed while a build or restore ran; only touched on the server thread. */
    private boolean rebuild;
    private volatile StableIdRegistry registry;
    private volatile Build lastBuild;
    private volatile List<Problem> lastProblems = List.of();
    private volatile PackHost host;
    private volatile CoreSettings.PackHost hostSettings;
    private volatile List<Problem> hostProblems = List.of();

    private final Messages messages;
    private final Supplier<CoreSettings.PackDelivery> delivery;
    private final Predicate<UUID> withoutJavaPacks;
    /** Final client answers meaning the pack is not in use. */
    private static final Set<PlayerResourcePackStatusEvent.Status> NOT_LOADED = EnumSet.of(
            PlayerResourcePackStatusEvent.Status.DECLINED, PlayerResourcePackStatusEvent.Status.FAILED_DOWNLOAD,
            PlayerResourcePackStatusEvent.Status.INVALID_URL, PlayerResourcePackStatusEvent.Status.FAILED_RELOAD,
            PlayerResourcePackStatusEvent.Status.DISCARDED);
    private final Map<UUID, PlayerResourcePackStatusEvent.Status> statuses = new ConcurrentHashMap<>();

    public PackModule(JavaPlugin plugin, TaskTracker tasks, BoundedWorkers workers, GlyphIndex glyphs,
                      Messages messages, Supplier<CoreSettings.PackDelivery> delivery,
                      Predicate<UUID> withoutJavaPacks, BedrockPacks bedrockPacks) {
        this.bedrockPacks = bedrockPacks;
        this.withoutJavaPacks = withoutJavaPacks;
        this.messages = messages;
        this.delivery = delivery;
        this.plugin = plugin;
        this.tasks = tasks;
        this.workers = workers;
        this.glyphs = glyphs;
        Path data = plugin.getDataFolder().toPath();
        this.registryFile = data.resolve("data").resolve("glyphs.txt");
        this.packFile = data.resolve("packs").resolve("vibecore-java.zip");
        this.history = new DesignHistory(data);
    }

    @Override
    public ModuleId id() {
        return ModuleId.PACK;
    }

    @Override
    public void start() throws IOException {
        if (Files.isRegularFile(registryFile, LinkOption.NOFOLLOW_LINKS)) {
            Result<StableIdRegistry> loaded = StableIdRegistry.deserialize(
                    Files.readString(registryFile, StandardCharsets.UTF_8));
            if (!loaded.isAccepted()) {
                loaded.problems().forEach(problem -> plugin.getLogger().warning("  " + problem));
                throw new IllegalStateException("data/glyphs.txt is unreadable; refusing to reassign glyphs");
            }
            if (loaded.orThrow().first() < GlyphMigration.FIRST_CODE_POINT) {
                throw new IllegalStateException("data/glyphs.txt still uses characters below U+E200; "
                        + "restart the server to move them");
            }
            registry = loaded.orThrow();
        } else {
            registry = StableIdRegistry.glyphs("glyph:vibecore", GlyphMigration.FIRST_CODE_POINT,
                    GlyphMigration.LAST_CODE_POINT);
        }
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        hostProblems = applyHost();
        hostProblems.forEach(problem -> plugin.getLogger().warning("Pack host: " + problem));
        build(result -> {
            if (!result.isAccepted()) {
                plugin.getLogger().warning("Resource pack not built:");
                result.problems().forEach(problem -> plugin.getLogger().warning("  " + problem));
            }
        });
    }

    @Override
    public void stop() {
        HandlerList.unregisterAll(this);
        stopHost();
        statuses.clear();
        glyphs.update(Map.of());
        glyphs.models(Set.of());
    }

    /** Offers the last built pack to a player; the reason is returned when it cannot be offered. */
    public Result<String> offer(Player player) {
        Build build = lastBuild;
        CoreSettings.PackDelivery settings = delivery.get();
        if (withoutJavaPacks.test(player.getUniqueId())) {
            return Result.rejected("pack", "bedrock", "a Java resource pack cannot be offered to a Bedrock player");
        }
        if (build == null) {
            return Result.rejected("pack", "no-build", "no pack has been built");
        }
        String url = deliveryUrl(settings, build);
        if (url.isEmpty()) {
            return Result.rejected("pack", "no-url", "pack.url is not set and the pack host is not running");
        }
        ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(PackDelivery.packId(build.sha1()),
                URI.create(url), build.sha1());
        player.sendResourcePacks(ResourcePackRequest.resourcePackRequest().packs(info).replace(false)
                .required(settings.required()).prompt(messages.render(messages.localeOf(player), "pack.prompt")));
        statuses.remove(player.getUniqueId());
        return Result.accepted(build.sha1());
    }

    /** Number of online players per last reported pack status. */
    public Map<String, Integer> deliveryCounts() {
        Map<String, Integer> counts = new TreeMap<>();
        statuses.values().forEach(status -> counts.merge(status.name().toLowerCase(Locale.ROOT), 1, Integer::sum));
        return counts;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Build joined = lastBuild;
        if (delivery.get().sendOnJoin() && joined != null && !deliveryUrl(delivery.get(), joined).isEmpty()) {
            Player player = event.getPlayer();
            tasks.runLater(() -> {
                if (player.isOnline() && !withoutJavaPacks.test(player.getUniqueId())) {
                    offer(player);
                }
            }, 20);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onStatus(PlayerResourcePackStatusEvent event) {
        Build build = lastBuild;
        if (build == null || !PackDelivery.packId(build.sha1()).equals(event.getID())) {
            return;
        }
        Player player = event.getPlayer();
        statuses.put(player.getUniqueId(), event.getStatus());
        glyphs.packMissing(player.getUniqueId(), NOT_LOADED.contains(event.getStatus()));
        if (event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
            glyphs.packLoaded(player.getUniqueId(), true);
        } else if (NOT_LOADED.contains(event.getStatus())) {
            glyphs.packLoaded(player.getUniqueId(), false);
        }
        if (NOT_LOADED.contains(event.getStatus())) {
            if (delivery.get().kickOnDecline()) {
                player.kick(messages.render(messages.localeOf(player), "pack.kick"));
            } else {
                messages.send(player, "pack.not-loaded");
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        statuses.remove(event.getPlayer().getUniqueId());
        glyphs.packMissing(event.getPlayer().getUniqueId(), false);
        glyphs.packLoaded(event.getPlayer().getUniqueId(), false);
    }

    /** The address clients download from: an explicit pack.url, else the running host's, else empty. */
    private String deliveryUrl(CoreSettings.PackDelivery settings, Build build) {
        if (!settings.url().isEmpty()) {
            return settings.url();
        }
        PackHost running = host;
        if (running != null && settings.host().enabled() && running.servedHash().filter(build.sha1()::equals).isPresent()) {
            return HostAddress.packUrl(settings.host().publicUrl(), build.sha1());
        }
        return "";
    }

    /** State of the embedded host for status output. */
    public record HostStatus(boolean enabled, Optional<InetSocketAddress> listening, Optional<String> servedHash,
                             Optional<PackHost.Stats> stats, String publicUrl, List<Problem> problems) {
    }

    public HostStatus hostStatus() {
        PackHost running = host;
        CoreSettings.PackHost settings = delivery.get().host();
        return new HostStatus(settings.enabled(), Optional.ofNullable(running).map(PackHost::address),
                Optional.ofNullable(running).flatMap(PackHost::servedHash),
                Optional.ofNullable(running).map(PackHost::stats), settings.publicUrl(), hostProblems);
    }

    /**
     * Makes the running host match the configuration: starts, restarts on a
     * changed setting or stops it. A bind failure is reported and leaves the
     * rest of the module working.
     */
    private List<Problem> applyHost() {
        CoreSettings.PackHost wanted = delivery.get().host();
        PackHost running = host;
        if (!wanted.enabled()) {
            stopHost();
            return List.of();
        }
        if (running != null && wanted.equals(hostSettings)) {
            return List.of();
        }
        stopHost();
        try {
            PackHost started = PackHost.start(wanted, System::nanoTime);
            host = started;
            hostSettings = wanted;
            publishToHost();
            plugin.getLogger().info("Pack host listening on " + started.address().getHostString() + ":"
                    + started.address().getPort());
            return List.of();
        } catch (IOException | RuntimeException failure) {
            return List.of(new Problem("pack.host", "bind-failed", "could not listen on " + wanted.bind() + ":"
                    + wanted.port() + " (" + failure.getClass().getSimpleName() + "); the port may be in use"));
        }
    }

    private void stopHost() {
        PackHost running = host;
        host = null;
        hostSettings = null;
        if (running != null) {
            running.stop();
        }
    }

    /** Serves the last build from its file after checking that the file still has the build's hash. */
    private void publishToHost() {
        PackHost running = host;
        Build build = lastBuild;
        if (running == null || build == null) {
            return;
        }
        try {
            byte[] content = Files.readAllBytes(packFile);
            if (HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(content)).equals(build.sha1())) {
                running.serve(build.sha1(), content);
            } else {
                plugin.getLogger().warning("Pack host: packs/vibecore-java.zip does not match the last build; not served");
            }
        } catch (IOException | NoSuchAlgorithmException failure) {
            plugin.getLogger().warning("Pack host: the pack file could not be read (" + failure.getClass().getSimpleName() + ")");
        }
    }

    @Override
    public List<Problem> validate(Path candidate, Map<Identifier, VariableDefinition> variables) {
        return PackSource.load(candidate).problems();
    }

    @Override
    public List<Problem> reload() {
        List<Problem> problems = new ArrayList<>(applyHost());
        hostProblems = List.copyOf(problems);
        Result<PackSource> source = PackSource.load(plugin.getDataFolder().toPath());
        if (!source.isAccepted()) {
            problems.addAll(source.problems());
            return problems;
        }
        rebuild = !build(result -> {
        }) && building.get();
        return problems;
    }


    public Optional<Build> lastBuild() {
        return Optional.ofNullable(lastBuild);
    }

    public List<Problem> lastProblems() {
        return lastProblems;
    }

    public boolean building() {
        return building.get();
    }

    public Path packFile() {
        return packFile;
    }

    /**
     * Builds the pack in the background and reports on the server thread.
     *
     * @return false when a build is already running or the workers are full
     */
    public boolean build(Consumer<Result<Build>> done) {
        if (!building.compareAndSet(false, true)) {
            return false;
        }
        StableIdRegistry working = StableIdRegistry.deserialize(registry.serialize()).orThrow();
        // Geyser is asked on the server thread; the worker only writes there
        Optional<Path> geyserPacks = bedrockPacks.geyser().packDirectory();
        var submitted = workers.trySubmit(() -> compileAndWrite(working, geyserPacks));
        if (submitted.isEmpty()) {
            building.set(false);
            return false;
        }
        submitted.get().whenComplete((outcome, failure) -> tasks.runOnMain(() -> {
            building.set(false);
            Result<Build> result;
            if (failure != null) {
                plugin.getLogger().log(Level.SEVERE, "Resource pack build failed", failure);
                result = Result.rejected("pack", "failure", "unexpected " + failure.getClass().getSimpleName());
            } else {
                result = outcome.result();
            }
            if (result.isAccepted()) {
                registry = working;
                lastBuild = result.orThrow();
                glyphs.update(outcome.pack().glyphs(), outcome.pack().spaces(), outcome.pack().backgrounds());
                glyphs.hud(outcome.pack().hud());
                glyphs.models(outcome.pack().models());
                if (host != null) {
                    host.serve(lastBuild.sha1(), outcome.pack().zip());
                }
                lastProblems = List.of();
            } else {
                lastProblems = result.problems();
            }
            done.accept(result);
            rebuildIfChanged();
        }));
        return true;
    }

    private void rebuildIfChanged() {
        if (rebuild) {
            rebuild = false;
            build(result -> result.problems().forEach(problem -> plugin.getLogger().warning("Pack: " + problem)));
        }
    }

    private record Compiled(Result<Build> result, PackCompiler.Output pack) {
    }

    /** Enlarged copies of drawn badges in packs/badges/, to look at without joining the server. */
    private void writePreviews(PackSource source) throws IOException {
        Path folder = packFile.resolveSibling("badges");
        for (PackSource.Glyph glyph : source.glyphs().values()) {
            if (glyph.id().startsWith("badge_")) {
                AtomicFiles.write(folder.resolve(glyph.id() + ".png"), glyph.image().enlarged(8));
            }
        }
    }

    /** A change to the design files made from the history, on a background worker. */
    public enum Step { UNDO, REDO, REVERT }

    /**
     * Restores design files and reports the restored revision, empty when
     * there was none, on the server thread.
     *
     * @return false when a build is running or the workers are full
     */
    public boolean restore(Step step, int number, Consumer<Result<OptionalInt>> done) {
        if (!building.compareAndSet(false, true)) {
            return false;
        }
        var submitted = workers.trySubmit(() -> switch (step) {
            case UNDO -> history.undo();
            case REDO -> history.redo();
            case REVERT -> history.revert(number);
        });
        if (submitted.isEmpty()) {
            building.set(false);
            return false;
        }
        submitted.get().whenComplete((restored, failure) -> tasks.runOnMain(() -> {
            building.set(false);
            if (failure != null) {
                plugin.getLogger().log(Level.WARNING, "Design history failed", failure);
                done.accept(Result.rejected("history", "failure", "the files could not be restored"));
            } else {
                done.accept(Result.accepted(restored));
            }
            rebuildIfChanged();
        }));
        return true;
    }

    public List<DesignHistory.Revision> revisions() throws IOException {
        return history.revisions();
    }

    /** History is a convenience: a failure to record it never fails a build. */
    private void record(byte[] snapshot) {
        try {
            if (snapshot != null) {
                history.record(snapshot);
            }
        } catch (IOException failure) {
            plugin.getLogger().warning("Design history not recorded: " + failure.getMessage());
        }
    }

    private Compiled compileAndWrite(StableIdRegistry working, Optional<Path> geyserPacks) throws IOException {
        byte[] snapshot = null;
        try {
            snapshot = history.capture();
        } catch (IOException failure) {
            plugin.getLogger().warning("Design history not recorded: " + failure.getMessage());
        }
        Result<PackSource> source = PackSource.load(plugin.getDataFolder().toPath());
        if (!source.isAccepted()) {
            return new Compiled(Result.rejected(source.problems()), null);
        }
        Result<List<PackImports.Imported>> imports = PackImports.read(plugin.getDataFolder().toPath(),
                source.orThrow().merges());
        if (!imports.isAccepted()) {
            return new Compiled(Result.rejected(imports.problems()), null);
        }
        PackSource full = HubArt.add(source.orThrow());
        Result<PackCompiler.Output> output = PackCompiler.compile(full, working, imports.orThrow());
        if (!output.isAccepted()) {
            return new Compiled(Result.rejected(output.problems()), null);
        }
        PackCompiler.Output pack = output.orThrow();
        AtomicFiles.writeString(registryFile, working.serialize());
        AtomicFiles.write(packFile, pack.zip());
        writePreviews(source.orThrow());
        bedrockPacks.build(full, pack.glyphs(), imports.orThrow(), geyserPacks);
        record(snapshot);
        pack.conflicts().stream().limit(20).forEach(conflict ->
                plugin.getLogger().warning("Pack merge conflict, earlier file kept: " + conflict));
        AtomicFiles.writeString(packFile.resolveSibling("vibecore-java.sha1"), pack.sha1() + "\n");
        Build build = new Build(pack.sha1(), pack.zip().length, pack.glyphs().size(),
                source.orThrow().items().size(), Instant.now());
        return new Compiled(Result.accepted(build), pack);
    }
}
