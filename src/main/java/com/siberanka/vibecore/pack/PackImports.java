package com.siberanka.vibecore.pack;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads other Java resource packs from {@code assets/packs/} so that they can
 * be merged into the built pack. Only {@code assets/}, {@code pack.png},
 * {@code pack.mcmeta} and licence files are read, with bounded sizes; nothing
 * is ever written to disk from an archive.
 */
public final class PackImports {

    private static final long MAX_ARCHIVE = 32L * 1024 * 1024;
    private static final long MAX_UNPACKED = 128L * 1024 * 1024;
    private static final int MAX_FILES = 8192;
    private static final int MAX_ENTRIES = 2 * MAX_FILES;
    private static final Pattern ASSET = Pattern.compile("assets/[a-z0-9_.-]+/[a-z0-9_./-]+");
    private static final Pattern LICENCE = Pattern.compile("(?i)(license|licence|notice|credits)[a-z0-9_.-]{0,32}");

    /** One imported pack: its entries by path, and the hash of the archive. */
    public record Imported(String name, String licence, String sha1, Map<String, byte[]> files) {
    }

    private PackImports() {
    }

    public static Result<List<Imported>> read(Path dataFolder, List<PackSource.Merge> wanted) {
        List<Imported> imports = new ArrayList<>();
        List<Problem> problems = new ArrayList<>();
        Path folder = dataFolder.resolve("assets").resolve("packs");
        long unpacked = 0;
        int entries = 0;
        for (PackSource.Merge merge : wanted) {
            String at = "assets/packs/" + merge.file();
            try {
                Path file = AtomicFiles.resolveContained(folder, merge.file());
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > MAX_ARCHIVE) {
                    problems.add(new Problem(at, "missing", "expected a ZIP file of at most "
                            + MAX_ARCHIVE / 1024 / 1024 + " MiB"));
                    continue;
                }
                byte[] archive = Files.readAllBytes(file);
                Map<String, byte[]> files = new TreeMap<>();
                try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
                    for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                        String name = entry.getName();
                        boolean keep = !entry.isDirectory() && wanted(name);
                        byte[] content = null;
                        // entries that are not kept are inflated too, so they count against the same limit
                        if (keep) {
                            content = zip.readNBytes((int) (MAX_UNPACKED - unpacked) + 1);
                            unpacked += content.length;
                        } else {
                            unpacked += drain(zip, MAX_UNPACKED - unpacked);
                        }
                        if (unpacked > MAX_UNPACKED || ++entries > MAX_ENTRIES || files.size() >= MAX_FILES) {
                            return Result.rejected(at, "size-limit", "imported packs unpack to more than "
                                    + MAX_UNPACKED / 1024 / 1024 + " MiB or " + MAX_FILES + " files");
                        }
                        if (keep && files.put(name, content) != null) {
                            problems.add(new Problem(at, "duplicate", "the archive holds " + name + " twice"));
                        }
                    }
                }
                if (files.keySet().stream().noneMatch(name -> name.startsWith("assets/"))) {
                    problems.add(new Problem(at, "format",
                            "no assets/ folder at the top of the archive; is it a Java resource pack?"));
                    continue;
                }
                imports.add(new Imported(merge.file(), merge.licence(), PackCompiler.sha1(archive), files));
            } catch (IOException | IllegalArgumentException unreadable) {
                problems.add(new Problem(at, "unreadable", "the archive could not be read ("
                        + unreadable.getClass().getSimpleName().toLowerCase(Locale.ROOT) + ")"));
            }
        }
        return problems.isEmpty() ? Result.accepted(List.copyOf(imports)) : Result.rejected(problems);
    }

    /** Skips the current entry, reading at most one byte more than {@code budget}. */
    private static long drain(ZipInputStream zip, long budget) throws IOException {
        byte[] buffer = new byte[8192];
        long total = 0;
        for (int read = zip.read(buffer); read >= 0 && total <= budget; read = zip.read(buffer)) {
            total += read;
        }
        return total;
    }

    private static boolean wanted(String name) {
        if (name.equals("pack.png") || name.equals("pack.mcmeta") || LICENCE.matcher(name).matches()) {
            return true;
        }
        return name.length() <= 240 && ASSET.matcher(name).matches() && !name.contains("..")
                && !name.contains("//") && !name.endsWith("/");
    }
}
