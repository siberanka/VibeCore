package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.pack.Coverage;
import com.siberanka.vibecore.pack.DesignHistory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Drafts in {@code data/editor/drafts/<name>/}: a copy of the design files to
 * edit, and the hash each had when it was copied, which shows what the draft
 * changes and whether the live file moved on in the meantime.
 */
public final class DraftStore {

    public static final int MAX_DRAFTS = 16;
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");

    private final Path data;
    private final Path folder;

    public DraftStore(Path dataFolder) {
        this.data = dataFolder.toAbsolutePath().normalize();
        this.folder = data.resolve("data").resolve("editor").resolve("drafts");
    }

    public static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    /** What one file of a draft does to the live design; {@code content} is null when it is removed. */
    public record Change(String path, byte[] content) {
    }

    public boolean exists(String name) {
        return validName(name) && Files.isRegularFile(folder.resolve(name).resolve("base.txt"), LinkOption.NOFOLLOW_LINKS);
    }

    public List<String> names() throws IOException {
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        try (Stream<Path> list = Files.list(folder)) {
            return list.map(path -> path.getFileName().toString()).filter(this::exists).sorted().toList();
        }
    }

    /** Who made the draft, as given to {@link #create}. */
    public String owner(String name) throws IOException {
        return Files.readString(directory(name).resolve("owner.txt")).strip();
    }

    public Path files(String name) {
        return directory(name).resolve("files");
    }

    public void create(String name, String owner) throws IOException {
        if (!validName(name)) {
            throw new IOException("Invalid draft name");
        }
        if (exists(name)) {
            throw new IOException("The draft exists");
        }
        if (names().size() >= MAX_DRAFTS) {
            throw new IOException("Too many drafts");
        }
        delete(name);
        Map<String, byte[]> live = DesignHistory.current(data, Coverage.DESIGN);
        for (Map.Entry<String, byte[]> file : live.entrySet()) {
            copy(files(name), file.getKey(), file.getValue());
        }
        Files.createDirectories(files(name));
        AtomicFiles.writeString(directory(name).resolve("owner.txt"), owner + "\n");
        // written last: a draft without it does not exist
        writeBase(name, hashes(live));
    }

    public Map<String, byte[]> content(String name) throws IOException {
        return DesignHistory.current(files(name), Coverage.DESIGN);
    }

    public void write(String name, String path, byte[] content) throws IOException {
        if (!Coverage.DESIGN.covers(path)) {
            throw new IOException("Not a design file");
        }
        AtomicFiles.write(AtomicFiles.resolveContained(files(name), path), content);
    }

    /**
     * Writes a file that can be made again, without flushing it to disk: flushing every file of a whole
     * design one by one would stall the server for seconds.
     */
    static void copy(Path root, String path, byte[] content) throws IOException {
        Path target = AtomicFiles.resolveContained(root, path);
        Files.createDirectories(target.getParent());
        Files.write(target, content);
    }

    public List<Change> changes(String name) throws IOException {
        Map<String, String> base = base(name);
        Map<String, byte[]> draft = content(name);
        List<Change> changes = new ArrayList<>();
        TreeSet<String> paths = new TreeSet<>(base.keySet());
        paths.addAll(draft.keySet());
        for (String path : paths) {
            byte[] content = draft.get(path);
            if (!Objects.equals(base.get(path), content == null ? null : hash(content))) {
                changes.add(new Change(path, content));
            }
        }
        return changes;
    }

    /** Changed files whose live version is no longer the one the draft started from. */
    public List<String> conflicts(String name, Map<String, byte[]> live) throws IOException {
        Map<String, String> base = base(name);
        List<String> conflicts = new ArrayList<>();
        for (Change change : changes(name)) {
            byte[] now = live.get(change.path());
            if (!Objects.equals(base.get(change.path()), now == null ? null : hash(now))) {
                conflicts.add(change.path());
            }
        }
        return conflicts;
    }

    /**
     * Moves the draft onto the live files: files it does not change are copied
     * again, and the files it changes now count as changes to today's version.
     */
    public void rebase(String name) throws IOException {
        Map<String, byte[]> live = DesignHistory.current(data, Coverage.DESIGN);
        TreeSet<String> changed = new TreeSet<>();
        changes(name).forEach(change -> changed.add(change.path()));
        Map<String, byte[]> draft = content(name);
        for (String path : draft.keySet()) {
            if (!changed.contains(path) && !live.containsKey(path)) {
                Files.delete(AtomicFiles.resolveContained(files(name), path));
            }
        }
        for (Map.Entry<String, byte[]> file : live.entrySet()) {
            if (!changed.contains(file.getKey())) {
                copy(files(name), file.getKey(), file.getValue());
            }
        }
        writeBase(name, hashes(live));
    }

    public void delete(String name) throws IOException {
        Path directory = directory(name);
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        // the base goes first, so a half-deleted draft no longer exists
        Files.deleteIfExists(directory.resolve("base.txt"));
        deleteTree(directory);
    }

    static void deleteTree(Path directory) throws IOException {
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(directory)) {
            for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }

    private Path directory(String name) {
        if (!validName(name)) {
            throw new IllegalArgumentException("Invalid draft name");
        }
        return folder.resolve(name);
    }

    private Map<String, String> base(String name) throws IOException {
        Optional<String> text = exists(name)
                ? Optional.of(Files.readString(directory(name).resolve("base.txt"))) : Optional.empty();
        Map<String, String> base = new TreeMap<>();
        for (String line : text.orElseThrow(() -> new IOException("No such draft")).split("\n")) {
            int space = line.indexOf(' ');
            if (space > 0 && !line.startsWith("#")) {
                base.put(line.substring(space + 1), line.substring(0, space));
            }
        }
        return base;
    }

    private void writeBase(String name, Map<String, String> hashes) throws IOException {
        StringBuilder text = new StringBuilder("# hash and path of every file the draft started from\n");
        hashes.forEach((path, hash) -> text.append(hash).append(' ').append(path).append('\n'));
        AtomicFiles.write(directory(name).resolve("base.txt"), text.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, String> hashes(Map<String, byte[]> files) {
        Map<String, String> hashes = new TreeMap<>();
        files.forEach((path, content) -> hashes.put(path, hash(content)));
        return hashes;
    }

    static String hash(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
