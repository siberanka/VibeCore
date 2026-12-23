package com.siberanka.vibecore.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.siberanka.vibecore.core.validation.Problem;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Merges imported packs below VibeCore's own files. Font files are combined by
 * appending their provider lists in priority order, so no font is replaced.
 * Any other path, or a character two packs define in one font, is a conflict;
 * the earlier pack is the one that would win.
 */
final class PackMerge {

    private static final Pattern FONT = Pattern.compile("assets/[a-z0-9_.-]+/font/[a-z0-9_./-]+\\.json");
    private static final Set<String> OUR_FONTS = Set.of("assets/vibecore/font/glyphs.json",
            "assets/minecraft/font/default.json");
    /** Far above any real font or metadata file; the parsed tree takes many times the file size. */
    private static final int MAX_JSON_BYTES = 4 * 1024 * 1024;
    private static final int MAX_JSON_DEPTH = 32;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private PackMerge() {
    }

    /** Private use characters that imported packs define in the fonts VibeCore also writes to. */
    static Set<Integer> foreignCodes(List<PackImports.Imported> imports, List<Problem> problems) {
        Set<Integer> codes = new TreeSet<>();
        for (PackImports.Imported pack : imports) {
            pack.files().forEach((path, content) -> {
                if (OUR_FONTS.contains(path)) {
                    JsonArray providers = providers(pack.name(), path, content, problems);
                    if (providers != null) {
                        characters(providers).stream().filter(code -> code >= 0xE000 && code <= 0xF8FF)
                                .forEach(codes::add);
                    }
                }
            });
        }
        return codes;
    }

    /** Adds the imported files to {@code files}; returns the conflicts found, in order. */
    static List<String> merge(Map<String, byte[]> files, List<PackImports.Imported> imports,
                              List<Problem> problems) {
        List<String> conflicts = new ArrayList<>();
        for (PackImports.Imported pack : imports) {
            for (Map.Entry<String, byte[]> entry : pack.files().entrySet()) {
                String path = entry.getKey();
                byte[] content = entry.getValue();
                if (path.equals("pack.mcmeta")) {
                    metadata(pack.name(), content, problems);
                } else if (!path.startsWith("assets/") && !path.equals("pack.png")) {
                    files.put("licenses/" + pack.name().replace(".zip", "") + "/" + path, content);
                } else if (!files.containsKey(path)) {
                    files.put(path, content);
                } else if (FONT.matcher(path).matches()) {
                    font(files, pack.name(), path, content, conflicts, problems);
                } else if (!Arrays.equals(files.get(path), content)) {
                    conflicts.add(pack.name() + ": " + path + " differs from an earlier pack");
                }
            }
        }
        return conflicts;
    }

    private static void font(Map<String, byte[]> files, String pack, String path, byte[] content,
                             List<String> conflicts, List<Problem> problems) {
        JsonArray kept = providers(pack, path, files.get(path), problems);
        JsonArray added = providers(pack, path, content, problems);
        if (kept == null || added == null) {
            return;
        }
        Set<Integer> shared = new TreeSet<>(characters(added));
        shared.retainAll(characters(kept));
        // the zero-width filler of bitmap grids is not a character anyone defines
        shared.remove(0);
        if (!shared.isEmpty()) {
            conflicts.add(pack + ": " + path + " defines " + shared.size() + " characters again, such as "
                    + String.format("U+%04X", shared.iterator().next()));
        }
        Set<JsonElement> present = new HashSet<>();
        kept.forEach(present::add);
        added.forEach(provider -> {
            if (present.add(provider)) {
                kept.add(provider);
            }
        });
        JsonObject font = new JsonObject();
        font.add("providers", kept);
        files.put(path, (GSON.toJson(font) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    private static JsonArray providers(String pack, String path, byte[] content, List<Problem> problems) {
        try {
            JsonElement providers = parse(content).getAsJsonObject().get("providers");
            return providers.getAsJsonArray();
        } catch (RuntimeException invalid) {
            problems.add(new Problem("assets/packs/" + pack + ": " + path, "format", "not a font definition"));
            return null;
        }
    }

    /** Parses JSON of bounded size and nesting; anything else is refused as not valid. */
    private static JsonElement parse(byte[] content) {
        if (content.length > MAX_JSON_BYTES) {
            throw new IllegalArgumentException("too large");
        }
        String text = new String(content, StandardCharsets.UTF_8);
        checkDepth(text);
        return JsonParser.parseString(text);
    }

    /** Walks the tokens without recursion, with the tokenizer the parser uses. */
    private static void checkDepth(String text) {
        try (JsonReader reader = new JsonReader(new StringReader(text))) {
            reader.setStrictness(Strictness.LENIENT);
            int depth = 0;
            do {
                JsonToken token = reader.peek();
                switch (token) {
                    case BEGIN_ARRAY -> {
                        reader.beginArray();
                        depth++;
                    }
                    case BEGIN_OBJECT -> {
                        reader.beginObject();
                        depth++;
                    }
                    case END_ARRAY -> {
                        reader.endArray();
                        depth--;
                    }
                    case END_OBJECT -> {
                        reader.endObject();
                        depth--;
                    }
                    case NAME -> reader.nextName();
                    case END_DOCUMENT -> throw new IllegalArgumentException("unfinished");
                    default -> reader.skipValue();
                }
                if (depth > MAX_JSON_DEPTH) {
                    throw new IllegalArgumentException("nested too deeply");
                }
            } while (depth > 0);
        } catch (IOException invalid) {
            throw new IllegalArgumentException("not valid JSON", invalid);
        }
    }

    private static Set<Integer> characters(JsonArray providers) {
        Set<Integer> codes = new HashSet<>();
        for (JsonElement element : providers) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject provider = element.getAsJsonObject();
            if (provider.get("chars") instanceof JsonArray rows) {
                rows.forEach(row -> {
                    if (row.isJsonPrimitive()) {
                        row.getAsString().codePoints().forEach(codes::add);
                    }
                });
            }
            if (provider.get("advances") instanceof JsonObject advances) {
                advances.keySet().forEach(key -> key.codePoints().forEach(codes::add));
            }
        }
        return codes;
    }

    /** VibeCore writes the pack metadata, so sections that change how a pack loads cannot be merged. */
    private static void metadata(String pack, byte[] content, List<Problem> problems) {
        try {
            JsonObject meta = parse(content).getAsJsonObject();
            for (String section : List.of("overlays", "filter")) {
                if (meta.has(section)) {
                    problems.add(new Problem("assets/packs/" + pack + ": pack.mcmeta", "unsupported",
                            "packs with a '" + section + "' section cannot be merged"));
                }
            }
        } catch (RuntimeException invalid) {
            problems.add(new Problem("assets/packs/" + pack + ": pack.mcmeta", "format", "not valid JSON"));
        }
    }
}
