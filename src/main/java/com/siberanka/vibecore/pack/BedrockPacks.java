package com.siberanka.vibecore.pack;

import com.siberanka.vibecore.bedrock.GeyserProbe;
import com.siberanka.vibecore.core.config.CoreSettings;
import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.io.AtomicFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Writes the Bedrock pack to {@code packs/bedrock/} with every pack build,
 * copies it to a Geyser plugin on this server when the configuration says so,
 * and tells whether Bedrock players have it.
 */
public final class BedrockPacks {

    public static final String MAPPINGS_FILE = "vibecore-geyser-mappings.json";
    private static final String COPIED_MAPPINGS = "vibecore-items.json";
    private static final long CHECK_NANOS = 5_000_000_000L;

    /** The last built pack; {@code copied} says whether it was placed in Geyser's folders. */
    public record Build(String sha1, int bytes, int glyphs, int items, UUID uuid, String version, boolean copied,
                        Instant builtAt) {
    }

    private final Path data;
    private final Path folder;
    private final Logger logger;
    private final Supplier<CoreSettings.BedrockSettings> settings;
    private final GeyserProbe geyser;
    private volatile Build last;
    private volatile String problem;
    private volatile boolean applied;
    private volatile long checkedAt;

    public BedrockPacks(Path dataFolder, Logger logger, Supplier<CoreSettings.BedrockSettings> settings,
                        GeyserProbe geyser) {
        this.data = dataFolder;
        this.folder = dataFolder.resolve("packs").resolve("bedrock");
        this.logger = logger;
        this.settings = settings;
        this.geyser = geyser;
    }

    public Optional<Build> lastBuild() {
        return Optional.ofNullable(last);
    }

    /** Why the last Bedrock build failed, if it did. */
    public Optional<String> problem() {
        return Optional.ofNullable(problem);
    }

    public Path folder() {
        return folder;
    }

    public GeyserProbe geyser() {
        return geyser;
    }

    public boolean copiesToGeyser() {
        return settings.get().copyToGeyser();
    }

    /**
     * Whether Bedrock players receive the current pack: {@code bedrock.pack-applied}, or with {@code auto}
     * whether Geyser on this server has loaded exactly this pack.
     */
    public boolean applied() {
        String mode = settings.get().packApplied();
        if (!mode.equals("auto")) {
            return mode.equals("always");
        }
        long now = System.nanoTime();
        if (checkedAt == 0 || now - checkedAt > CHECK_NANOS) {
            Build build = last;
            applied = build != null
                    && geyser.loadedVersion(build.uuid()).filter(build.version()::equals).isPresent();
            checkedAt = now;
        }
        return applied;
    }

    /**
     * Builds and writes the pack on the calling (worker) thread. A failure is reported and leaves the
     * previous file; it never fails the Java build.
     *
     * @param geyserPacks Geyser's pack folder, looked up on the server thread
     */
    void build(PackSource source, Map<String, Integer> codes, List<PackImports.Imported> imports,
               Optional<Path> geyserPacks) {
        try {
            BedrockPackCompiler.Output output = BedrockPackCompiler.compile(source, codes, uses(source), imports,
                    serverId());
            Path pack = folder.resolve(BedrockPackCompiler.PACK_FILE);
            boolean changed = !same(pack, output.pack());
            AtomicFiles.write(pack, output.pack());
            AtomicFiles.write(folder.resolve(MAPPINGS_FILE), output.mappings());
            AtomicFiles.writeString(folder.resolve("INSTALL.txt"), instructions());
            boolean copied = false;
            if (settings.get().copyToGeyser() && geyserPacks.isPresent()) {
                copied = copy(geyserPacks.get(), output);
            }
            last = new Build(output.sha1(), output.pack().length, output.glyphs(), output.items(), output.uuid(),
                    output.version(), copied, Instant.now());
            checkedAt = 0;
            problem = null;
            if (changed) {
                logger.info("Bedrock pack written to packs/bedrock/" + BedrockPackCompiler.PACK_FILE
                        + (copied ? " and copied to Geyser; restart the server so Geyser loads it."
                        : "; see packs/bedrock/INSTALL.txt."));
            }
        } catch (IOException | RuntimeException failure) {
            problem = failure.getClass().getSimpleName();
            logger.log(java.util.logging.Level.WARNING, "The Bedrock pack was not built", failure);
        }
    }

    private boolean copy(Path packs, BedrockPackCompiler.Output output) {
        try {
            Path target = packs.resolve(BedrockPackCompiler.PACK_FILE);
            if (!same(target, output.pack())) {
                AtomicFiles.write(target, output.pack());
            }
            Path mappings = packs.resolveSibling("custom_mappings").resolve(COPIED_MAPPINGS);
            if (!same(mappings, output.mappings())) {
                AtomicFiles.write(mappings, output.mappings());
            }
            return true;
        } catch (IOException failure) {
            logger.warning("The Bedrock pack could not be copied to Geyser: " + failure.getClass().getSimpleName());
            return false;
        }
    }

    private static boolean same(Path file, byte[] content) throws IOException {
        return Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.size(file) == content.length
                && java.util.Arrays.equals(Files.readAllBytes(file), content);
    }

    /** A random id made once per server, so the pack keeps its identity across rebuilds. */
    private UUID serverId() throws IOException {
        Path file = data.resolve("data").resolve("bedrock-pack-id.txt");
        if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            try {
                return UUID.fromString(Files.readString(file, StandardCharsets.UTF_8).trim());
            } catch (IllegalArgumentException damaged) {
                logger.warning("data/bedrock-pack-id.txt is unreadable; a new Bedrock pack id is made");
            }
        }
        UUID id = UUID.randomUUID();
        AtomicFiles.writeString(file, id + "\n");
        return id;
    }

    /**
     * The Java materials each item model is used on: the configured ones, plus every {@code material} (or shop
     * category {@code icon}) written next to a {@code model} in the menu and shop files.
     */
    Map<String, Set<String>> uses(PackSource source) throws IOException {
        Map<String, Set<String>> uses = new TreeMap<>();
        source.items().keySet().forEach(id ->
                uses.put(id, new TreeSet<>(settings.get().itemBases())));
        for (String name : List.of("menus", "shops")) {
            Path directory = data.resolve(name);
            if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            List<Path> files = new ArrayList<>();
            try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory, "*.yml")) {
                entries.forEach(files::add);
            }
            for (Path file : files) {
                Map<String, Object> document = CoreStateLoader.readYaml(file, name, new ArrayList<>());
                if (document != null) {
                    collect(document, uses);
                }
            }
        }
        return uses;
    }

    private static void collect(Object node, Map<String, Set<String>> uses) {
        if (node instanceof Map<?, ?> map) {
            if (map.get("model") instanceof String model && model.startsWith(PackCompiler.NAMESPACE + ":")) {
                Set<String> materials = uses.get(model.substring(PackCompiler.NAMESPACE.length() + 1));
                Object material = map.get("material") != null ? map.get("material") : map.get("icon");
                if (materials != null && material instanceof String text) {
                    String key = text.toLowerCase(Locale.ROOT);
                    materials.add(key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : key);
                }
            }
            map.values().forEach(value -> collect(value, uses));
        } else if (node instanceof List<?> list) {
            list.forEach(value -> collect(value, uses));
        }
    }

    private static String instructions() {
        return """
                Bedrock resource pack of this server (needs Geyser).

                1. Copy vibecore-bedrock.mcpack into Geyser's "packs" folder
                   (plugins/Geyser-Spigot/packs, plugins/Geyser-Velocity/packs or the packs folder
                   next to a standalone Geyser).
                2. Copy vibecore-geyser-mappings.json into Geyser's "custom_mappings" folder.
                3. In Geyser's config.yml keep gameplay.enable-custom-content: true.
                4. Restart Geyser.

                With Geyser on this server, "bedrock.copy-to-geyser: true" in VibeCore's config.yml does
                steps 1 and 2 after every build. With Geyser elsewhere, also set
                "bedrock.pack-applied: always" so that Bedrock players get the pack characters.
                """;
    }
}
