package com.siberanka.vibecore.pack;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.pack.registry.StableIdRegistry;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Moves the glyph characters of an existing install to
 * {@link #FIRST_CODE_POINT} and above, because Bedrock uses the pages below it
 * for its own symbols. Ids and tombstones are kept. The characters are also
 * replaced where VibeCore itself stored them: its YAML files, text variables
 * and the design history.
 *
 * <p>The new registry is written last. Until then the old one is in place, so
 * an interrupted run is simply done again: the same registry gives the same
 * new characters, and text that was already updated contains no old ones.
 */
public final class GlyphMigration {
    public static final int FIRST_CODE_POINT = 0xE200;
    public static final int LAST_CODE_POINT = 0xF8FF;

    private static final int PRIVATE_USE = 0xE000;
    private static final long MAX_FILE_BYTES = 4L * 1024 * 1024;
    private static final Pattern ESCAPE = Pattern.compile("(\\\\u|\\\\U0000)([0-9A-Fa-f]{4})");
    private static final Pattern PINNED = Pattern.compile(
            "(codepoint[ \\t]{0,8}:[ \\t]{0,8}[\"']?[Uu]\\+)([0-9A-Fa-f]{4})");

    /** How files are replaced; tests interrupt it. */
    interface Writer {
        void write(Path target, byte[] content) throws IOException;
    }

    /**
     * @param characters glyphs that got a new character
     * @param files      other files in which characters were replaced
     */
    public record Summary(int characters, int files) {
    }

    private GlyphMigration() {
    }

    /**
     * @return what was changed, or empty when there is nothing to move
     * @throws IOException when a file could not be read or written; the old registry then stays in place
     */
    public static Optional<Summary> run(Path dataFolder) throws IOException {
        return run(dataFolder, AtomicFiles::write);
    }

    static Optional<Summary> run(Path dataFolder, Writer writer) throws IOException {
        Path root = dataFolder.toAbsolutePath().normalize();
        Path data = root.resolve("data");
        Path registryFile = data.resolve("glyphs.txt");
        if (!Files.isRegularFile(registryFile, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        byte[] old = Files.readAllBytes(registryFile);
        Result<StableIdRegistry> loaded = StableIdRegistry.deserialize(new String(old, StandardCharsets.UTF_8));
        // an unreadable registry is left to the pack module, which reports it and changes nothing
        if (!loaded.isAccepted() || loaded.orThrow().first() >= FIRST_CODE_POINT) {
            return Optional.empty();
        }
        // every character found in the files is replaced, so only ones from the private use area may move
        if (loaded.orThrow().first() < PRIVATE_USE) {
            throw new IOException("data/glyphs.txt hands out ordinary characters, which VibeCore never wrote");
        }
        Path backups = data.resolve("backup-e200");
        StableIdRegistry.Raised raised = loaded.orThrow()
                .raised(FIRST_CODE_POINT, LAST_CODE_POINT, pinned(root, backups)).orThrow();
        Map<Integer, Integer> moved = raised.moved();
        keep(data.resolve("glyphs.txt.before-e200"), old, writer);

        int files = 0;
        for (Path file : ownYaml(root)) {
            String text = text(file);
            if (text == null) {
                continue;
            }
            String changed = remap(text, moved);
            if (!changed.equals(text)) {
                replace(root, backups, file, changed, writer);
                files++;
            }
        }
        Path variables = data.resolve("variables.txt");
        if (Files.isRegularFile(variables, LinkOption.NOFOLLOW_LINKS)) {
            String text = text(variables);
            String changed = text == null ? null : remapVariables(text, moved);
            if (changed != null && !changed.equals(text)) {
                replace(root, backups, variables, changed, writer);
                files++;
            }
        }
        files += new DesignHistory(root).rewrite(text -> remap(text, moved), backups.resolve("history"), writer);

        StringBuilder mapping = new StringBuilder("# old character, new character, id\n");
        moved.forEach((from, to) -> mapping.append(String.format("U+%04X U+%04X %s%n", from, to,
                raised.registry().owner(to).map(Object::toString).orElse("released or only pinned in a file"))));
        writer.write(data.resolve("glyph-migration-e200.txt"), mapping.toString().getBytes(StandardCharsets.UTF_8));
        writer.write(registryFile, raised.registry().serialize().getBytes(StandardCharsets.UTF_8));
        return Optional.of(new Summary(moved.size(), files));
    }

    /** Replaces moved characters, however they are written: as themselves, escaped, or as a fixed code point. */
    static String remap(String text, Map<Integer, Integer> moved) {
        StringBuilder direct = new StringBuilder(text.length());
        text.codePoints().forEach(point -> direct.appendCodePoint(moved.getOrDefault(point, point)));
        return hex(PINNED, hex(ESCAPE, direct.toString(), moved), moved);
    }

    private static String hex(Pattern pattern, String text, Map<Integer, Integer> moved) {
        return pattern.matcher(text).replaceAll(found -> {
            Integer to = moved.get(Integer.parseInt(found.group(2), 16));
            return Matcher.quoteReplacement(to == null ? found.group() : found.group(1) + String.format("%04X", to));
        });
    }

    /** Text variables are stored as Base64, so their characters are replaced inside it. */
    static String remapVariables(String text, Map<Integer, Integer> moved) {
        String[] lines = text.split("\n", -1);
        for (int index = 0; index < lines.length; index++) {
            String[] parts = lines[index].split(" ");
            if (parts.length != 5 || !parts[3].equals("text") || parts[4].equals("=")) {
                continue;
            }
            try {
                String value = new String(Base64.getDecoder().decode(parts[4]), StandardCharsets.UTF_8);
                String changed = remap(value, moved);
                if (!changed.equals(value)) {
                    parts[4] = Base64.getEncoder().withoutPadding()
                            .encodeToString(changed.getBytes(StandardCharsets.UTF_8));
                    lines[index] = String.join(" ", parts);
                }
            } catch (IllegalArgumentException malformed) {
                // left as it is; the variable store reports the file
            }
        }
        return String.join("\n", lines);
    }

    /**
     * The characters that pack and badge files fix with {@code codepoint}, built or not. They are read as
     * they were before any run changed them, so that a repeated run plans the same moves.
     */
    private static Set<Integer> pinned(Path root, Path backups) throws IOException {
        Set<Integer> found = new TreeSet<>();
        for (Path file : ownYaml(root)) {
            Path relative = root.relativize(file);
            if (!relative.equals(Path.of("assets", "pack.yml")) && !relative.startsWith("badges")) {
                continue;
            }
            Path original = backups.resolve(relative.toString());
            String text = text(Files.isRegularFile(original, LinkOption.NOFOLLOW_LINKS) ? original : file);
            if (text == null) {
                continue;
            }
            Matcher pin = PINNED.matcher(text);
            while (pin.find()) {
                int value = Integer.parseInt(pin.group(2), 16);
                if (value >= PRIVATE_USE && value <= LAST_CODE_POINT) {
                    found.add(value);
                }
            }
        }
        return found;
    }

    /** The YAML files of this install; imported and generated packs are not touched. */
    private static List<Path> ownYaml(Path root) throws IOException {
        List<Path> found = new ArrayList<>();
        for (String name : List.of("config.yml", "variables.yml", "assets/pack.yml")) {
            Path file = root.resolve(name);
            if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                found.add(file);
            }
        }
        for (String folder : List.of("menus", "shops", "screens", "huds", "popups", "holograms", "badges", "lang")) {
            Path start = root.resolve(folder);
            if (Files.isDirectory(start, LinkOption.NOFOLLOW_LINKS)) {
                try (Stream<Path> walk = Files.walk(start, 6)) {
                    walk.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                            .filter(path -> path.getFileName().toString().endsWith(".yml"))
                            .sorted().forEach(found::add);
                }
            }
        }
        return found;
    }

    /** The file as text, or null when it is too large or not UTF-8, which VibeCore would not load either. */
    private static String text(Path file) throws IOException {
        if (Files.size(file) > MAX_FILE_BYTES) {
            return null;
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .decode(ByteBuffer.wrap(Files.readAllBytes(file))).toString();
        } catch (CharacterCodingException binary) {
            return null;
        }
    }

    private static void replace(Path root, Path backups, Path file, String content, Writer writer)
            throws IOException {
        keep(backups.resolve(root.relativize(file).toString()), Files.readAllBytes(file), writer);
        writer.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    /** Writes a backup once: a second run must not overwrite it with already changed content. */
    static void keep(Path backup, byte[] content, Writer writer) throws IOException {
        if (!Files.exists(backup, LinkOption.NOFOLLOW_LINKS)) {
            writer.write(backup, content);
        }
    }
}
