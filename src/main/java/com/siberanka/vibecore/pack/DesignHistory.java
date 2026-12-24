package com.siberanka.vibecore.pack;

import com.siberanka.vibecore.core.io.AtomicFiles;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.function.UnaryOperator;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Numbered revisions of a set of design files, which allow undo, redo and
 * going back to any kept revision. The pack history ({@code data/history/})
 * covers badge files, {@code assets/pack.yml} and the images; the editor keeps
 * a wider one. Each revision remembers what it covered, so restoring it never
 * touches files it did not cover. Merged packs and generated files are never
 * part of a history.
 */
public final class DesignHistory {

    static final int MAX_REVISIONS = 50;
    private static final long MAX_REVISION_BYTES = 16L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 64L * 1024 * 1024;
    private static final int MAX_FILES = 1024;

    /** One stored revision; {@code current} marks the one the files were last recorded or restored as. */
    public record Revision(int number, Instant time, long bytes, boolean current) {
    }

    /** Entry of a revision that names what it covers; revisions without one cover {@link Coverage#PACK}. */
    private static final String COVERAGE_ENTRY = ".coverage";

    private final Path data;
    private final Path folder;
    private final Coverage coverage;

    /** The history of the pack design in {@code data/history/}. */
    public DesignHistory(Path dataFolder) {
        this(dataFolder, "data/history", Coverage.PACK);
    }

    public DesignHistory(Path dataFolder, String folder, Coverage coverage) {
        this.data = dataFolder.toAbsolutePath().normalize();
        this.folder = data.resolve(folder);
        this.coverage = coverage;
    }

    public Coverage coverage() {
        return coverage;
    }

    /** The covered files as they are now, by path relative to the data folder. */
    public synchronized Map<String, byte[]> files() throws IOException {
        return current(data, coverage);
    }

    /** A stored revision: its files and what it covers. */
    private record Stored(Coverage coverage, Map<String, byte[]> files) {
    }

    /** The design files as they are now, as one deterministic archive. */
    public synchronized byte[] capture() throws IOException {
        return archive(coverage, current(data, coverage));
    }

    private static byte[] archive(Coverage coverage, Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            Map<String, byte[]> entries = new TreeMap<>(files);
            // the pack coverage is left unwritten, which keeps revisions identical to those stored before
            if (!coverage.equals(Coverage.PACK)) {
                entries.put(COVERAGE_ENTRY, coverage.text().getBytes(StandardCharsets.UTF_8));
            }
            for (Map.Entry<String, byte[]> file : entries.entrySet()) {
                ZipEntry entry = new ZipEntry(file.getKey());
                entry.setTimeLocal(LocalDateTime.of(1980, 1, 1, 0, 0));
                zip.putNextEntry(entry);
                zip.write(file.getValue());
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }

    /**
     * Stores {@code snapshot} as the newest revision unless it equals the
     * current one. Revisions that had been undone are dropped.
     *
     * @return the new revision's number, or empty when nothing changed
     */
    public synchronized OptionalInt record(byte[] snapshot) throws IOException {
        if (snapshot.length > MAX_REVISION_BYTES) {
            throw new IOException("the design is larger than " + MAX_REVISION_BYTES / 1024 / 1024 + " MiB");
        }
        TreeMap<Integer, Path> stored = stored();
        int cursor = cursor(stored);
        if (cursor > 0 && Arrays.equals(Files.readAllBytes(stored.get(cursor)), snapshot)) {
            return OptionalInt.empty();
        }
        for (Path undone : List.copyOf(stored.tailMap(cursor, false).values())) {
            Files.delete(undone);
        }
        stored.tailMap(cursor, false).clear();
        int number = cursor + 1;
        AtomicFiles.write(file(number), snapshot);
        stored.put(number, file(number));
        setCursor(number);
        long total = 0;
        for (Path revision : stored.values()) {
            total += Files.size(revision);
        }
        while (stored.size() > MAX_REVISIONS || (total > MAX_TOTAL_BYTES && stored.size() > 1)) {
            Path oldest = stored.pollFirstEntry().getValue();
            total -= Files.size(oldest);
            Files.delete(oldest);
        }
        return OptionalInt.of(number);
    }

    /** Stored revisions, newest first. */
    public synchronized List<Revision> revisions() throws IOException {
        TreeMap<Integer, Path> stored = stored();
        int cursor = cursor(stored);
        List<Revision> revisions = new ArrayList<>();
        for (var entry : stored.descendingMap().entrySet()) {
            revisions.add(new Revision(entry.getKey(), Files.getLastModifiedTime(entry.getValue()).toInstant(),
                    Files.size(entry.getValue()), entry.getKey() == cursor));
        }
        return revisions;
    }

    /** Restores the revision before the current one; unrecorded edits are recorded first, so none are lost. */
    public synchronized OptionalInt undo() throws IOException {
        record(capture());
        TreeMap<Integer, Path> stored = stored();
        Integer previous = stored.lowerKey(cursor(stored));
        return previous == null ? OptionalInt.empty() : restore(stored, previous);
    }

    /** Restores the revision after the current one; impossible once the files were edited again. */
    public synchronized OptionalInt redo() throws IOException {
        record(capture());
        TreeMap<Integer, Path> stored = stored();
        Integer next = stored.higherKey(cursor(stored));
        return next == null ? OptionalInt.empty() : restore(stored, next);
    }

    /** Restores any kept revision; unrecorded edits are recorded first. */
    public synchronized OptionalInt revert(int number) throws IOException {
        if (!stored().containsKey(number)) {
            return OptionalInt.empty();
        }
        byte[] wanted = Files.readAllBytes(file(number));
        byte[] now = capture();
        TreeMap<Integer, Path> stored = stored();
        int cursor = cursor(stored);
        // after an undo the files equal the current revision, and recording nothing keeps the redo entries
        if (cursor == 0 || !Arrays.equals(Files.readAllBytes(stored.get(cursor)), now)) {
            record(now);
            stored = stored();
        }
        if (!stored.containsKey(number)) {
            AtomicFiles.write(file(number), wanted);
            stored.put(number, file(number));
        }
        return restore(stored, number);
    }

    private OptionalInt restore(TreeMap<Integer, Path> stored, int number) throws IOException {
        Stored revision = read(stored, number);
        // only what the revision covered can be missing from it on purpose
        for (String name : current(data, coverage).keySet()) {
            if (revision.coverage().covers(name) && !revision.files().containsKey(name)) {
                Files.delete(AtomicFiles.resolveContained(data, name));
            }
        }
        for (Map.Entry<String, byte[]> file : revision.files().entrySet()) {
            AtomicFiles.write(AtomicFiles.resolveContained(data, file.getKey()), file.getValue());
        }
        setCursor(number);
        return OptionalInt.of(number);
    }

    private Stored read(TreeMap<Integer, Path> stored, int number) throws IOException {
        Map<String, byte[]> files = new TreeMap<>();
        Coverage covered = Coverage.PACK;
        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(Files.readAllBytes(stored.get(number))))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                byte[] content = zip.readNBytes((int) MAX_REVISION_BYTES + 1);
                if (content.length > MAX_REVISION_BYTES || files.size() >= MAX_FILES) {
                    throw new IOException("revision " + number + " is damaged");
                }
                if (entry.getName().equals(COVERAGE_ENTRY)) {
                    covered = Coverage.parse(new String(content, StandardCharsets.UTF_8));
                } else {
                    files.put(entry.getName(), content);
                }
            }
        }
        // a name outside both this history and the revision's coverage must never be written
        for (String name : files.keySet()) {
            if (!coverage.covers(name) || !covered.covers(name)) {
                throw new IOException("revision " + number + " is damaged");
            }
        }
        return new Stored(covered, files);
    }

    /**
     * Applies a change to the text files inside every kept revision, so that restoring one does not bring
     * back what the change removed. A revision is copied to {@code backups} before it is replaced.
     *
     * @return the number of revisions that changed
     */
    synchronized int rewrite(UnaryOperator<String> change, Path backups, GlyphMigration.Writer writer)
            throws IOException {
        TreeMap<Integer, Path> stored = stored();
        int changed = 0;
        for (var revision : stored.entrySet()) {
            Stored kept = read(stored, revision.getKey());
            Map<String, byte[]> files = kept.files();
            boolean differs = false;
            for (var file : files.entrySet()) {
                if (file.getKey().endsWith(".yml")) {
                    String text = new String(file.getValue(), StandardCharsets.UTF_8);
                    String next = change.apply(text);
                    if (!next.equals(text)) {
                        file.setValue(next.getBytes(StandardCharsets.UTF_8));
                        differs = true;
                    }
                }
            }
            if (differs) {
                Path path = revision.getValue();
                FileTime time = Files.getLastModifiedTime(path);
                GlyphMigration.keep(backups.resolve(path.getFileName().toString()), Files.readAllBytes(path), writer);
                writer.write(path, archive(kept.coverage(), files));
                Files.setLastModifiedTime(path, time);
                changed++;
            }
        }
        return changed;
    }

    /** The covered files below {@code root} as they are now, by path relative to it. */
    public static Map<String, byte[]> current(Path root, Coverage coverage) throws IOException {
        Map<String, byte[]> files = new TreeMap<>();
        long total = 0;
        for (String top : coverage.roots()) {
            Path start = root.resolve(top);
            if (!Files.exists(start, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(start)) {
                continue;
            }
            List<Path> found;
            try (Stream<Path> walk = Files.walk(start, 6)) {
                found = walk.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)).toList();
            }
            for (Path path : found) {
                String name = root.relativize(path).toString().replace('\\', '/');
                if (!coverage.covers(name)) {
                    continue;
                }
                total += Files.size(path);
                if (files.size() >= MAX_FILES || total > MAX_REVISION_BYTES) {
                    throw new IOException("the design has too many or too large files to keep a history");
                }
                files.put(name, Files.readAllBytes(path));
            }
        }
        return files;
    }

    private TreeMap<Integer, Path> stored() throws IOException {
        TreeMap<Integer, Path> stored = new TreeMap<>();
        if (Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) {
            try (Stream<Path> list = Files.list(folder)) {
                list.filter(path -> path.getFileName().toString().matches("[0-9]{1,8}\\.zip"))
                        .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                        .forEach(path -> stored.put(Integer.parseInt(
                                path.getFileName().toString().replace(".zip", "")), path));
            }
        }
        return stored;
    }

    private Path file(int number) {
        return folder.resolve(number + ".zip");
    }

    /** The current revision's number; the newest when unknown, 0 when there is none. */
    private int cursor(TreeMap<Integer, Path> stored) throws IOException {
        if (stored.isEmpty()) {
            return 0;
        }
        Path file = folder.resolve("current");
        if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.size(file) < 16) {
            String text = Files.readString(file).trim();
            if (text.matches("[0-9]{1,8}") && stored.containsKey(Integer.parseInt(text))) {
                return Integer.parseInt(text);
            }
        }
        return stored.lastKey();
    }

    private void setCursor(int number) throws IOException {
        AtomicFiles.writeString(folder.resolve("current"), number + "\n");
    }
}
