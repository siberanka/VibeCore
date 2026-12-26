package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.io.AtomicFiles;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The {@code web-editor/} folder: the offline editor page the plugin writes, and the {@code inbox/} where a
 * design code, a YAML file or a PNG exported by that page can be dropped. Nothing is served over the network.
 */
public final class WebEditorFiles {

    public static final String FOLDER = "web-editor";
    private static final String PAGE = "index.html";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_.-]{0,79}");
    /** The first line of a YAML file exported by the editor says where it belongs. */
    private static final Pattern PATH_LINE = Pattern.compile("\\A\\uFEFF?# vibecore-path: (\\S+)\\s*\\r?\\n");
    private static final int MAX_LISTED = 20;

    private final Path inbox;
    private final Path page;

    public WebEditorFiles(Path dataFolder) {
        Path folder = dataFolder.toAbsolutePath().normalize().resolve(FOLDER);
        this.inbox = folder.resolve("inbox");
        this.page = folder.resolve(PAGE);
    }

    /** Writes the page when it differs, and makes the inbox. */
    public void install(InputStream bundled) throws IOException {
        Files.createDirectories(inbox);
        if (bundled == null) {
            throw new IOException("The web editor page is missing from the jar");
        }
        byte[] content = bundled.readAllBytes();
        if (!Files.isRegularFile(page, LinkOption.NOFOLLOW_LINKS) || !Arrays.equals(Files.readAllBytes(page), content)) {
            AtomicFiles.write(page, content);
        }
    }

    public List<String> inbox() throws IOException {
        if (!Files.isDirectory(inbox, LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        try (Stream<Path> list = Files.list(inbox)) {
            return list.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .map(path -> path.getFileName().toString())
                    .filter(name -> NAME.matcher(name).matches() && !name.endsWith(".imported"))
                    .sorted().limit(MAX_LISTED).toList();
        }
    }

    /** The design files an inbox file stands for. */
    public Map<String, byte[]> read(String name) throws IOException, DesignCode.Refused {
        if (name == null || !NAME.matcher(name).matches() || !inbox().contains(name)) {
            throw new DesignCode.Refused("there is no such file in web-editor/inbox");
        }
        Path file = AtomicFiles.resolveContained(inbox, name);
        if (Files.size(file) > DesignCode.MAX_UNPACKED) {
            throw new DesignCode.Refused("the file is too large");
        }
        byte[] content;
        try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            content = input.readNBytes(DesignCode.MAX_UNPACKED + 1);
        }
        if (content.length > DesignCode.MAX_UNPACKED) {
            throw new DesignCode.Refused("the file is too large");
        }
        if (name.endsWith(".png")) {
            String path = "assets/images/" + name;
            return Map.of(path, DesignCode.check(path, content));
        }
        String text = new String(content, StandardCharsets.UTF_8);
        if (name.endsWith(".yml")) {
            Matcher first = PATH_LINE.matcher(text);
            if (!first.find()) {
                throw new DesignCode.Refused("the first line must be '# vibecore-path: menus/<name>.yml' or similar");
            }
            Map<String, byte[]> files = new LinkedHashMap<>();
            files.put(first.group(1), DesignCode.check(first.group(1), content));
            return files;
        }
        return DesignCode.decode(text.startsWith("\uFEFF") ? text.substring(1) : text);
    }

    /** Renames an imported file so it is not listed again. */
    public void done(String name) throws IOException {
        Path file = AtomicFiles.resolveContained(inbox, name);
        Files.move(file, file.resolveSibling(name + ".imported"), StandardCopyOption.REPLACE_EXISTING);
    }

    /** Free names for new drafts: web1, web2 and so on. */
    public static String freeDraft(DraftStore drafts) throws IOException {
        List<String> taken = new ArrayList<>(drafts.names());
        for (int i = 1; i <= DraftStore.MAX_DRAFTS + 1; i++) {
            if (!taken.contains("web" + i)) {
                return "web" + i;
            }
        }
        return "web1";
    }
}
