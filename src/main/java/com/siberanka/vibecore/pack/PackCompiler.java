package com.siberanka.vibecore.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.hud.HudLayout;
import com.siberanka.vibecore.pack.registry.StableIdRegistry;
import com.siberanka.vibecore.project.Identifier;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds the Java Edition resource pack. The output is deterministic: the
 * same source and registry always produce byte-identical ZIP files, with
 * entries in a fixed order and a fixed timestamp, so the pack hash only
 * changes when the content does.
 *
 * <p>Everything lives in the {@code vibecore} namespace. Glyphs form the
 * separate font {@code vibecore:glyphs}, so no vanilla or third-party font is
 * replaced.
 */
public final class PackCompiler {

    /** Resource pack format of Java Edition 1.21.4, the API baseline. */
    public static final int PACK_FORMAT = 46;
    public static final String NAMESPACE = Identifier.DEFAULT_NAMESPACE;
    public static final String FONT = NAMESPACE + ":glyphs";

    private static final LocalDateTime FIXED_TIME = LocalDateTime.of(1980, 1, 1, 0, 0);
    private static final Pattern ITEM_DEFINITION = Pattern.compile("assets/([^/]+)/items/(.+)\\.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Widest horizontal shift one {@code <space:n>} character provides; larger shifts combine several. */
    public static final int MAX_SPACE_STEP = 512;

    /** A background's character, the pixels it advances the text and where it is drawn. */
    public record Backdrop(int codePoint, int advance, int offsetX, boolean dark) {
    }

    /** A built pack and the code points it assigned; {@code spaces} maps a shift in pixels to its character. */
    public record Output(byte[] zip, String sha1, Map<String, Integer> glyphs, Map<Integer, Integer> spaces,
                         Map<String, Backdrop> backgrounds, List<String> conflicts, Hud hud, Set<String> models) {
        public Output {
            conflicts = List.copyOf(conflicts);
            models = Set.copyOf(models);
            zip = zip.clone();
            glyphs = Map.copyOf(glyphs);
            spaces = Map.copyOf(spaces);
            backgrounds = Map.copyOf(backgrounds);
        }

        @Override
        public byte[] zip() {
            return zip.clone();
        }
    }

    /**
     * What the server needs to draw elements the way this pack expects.
     *
     * @param carrier boss bar colour that the pack makes invisible
     * @param sprites width and advance of every element picture
     */
    public record Hud(HudLayout.Screen screen, String carrier, Map<String, int[]> sprites) {
    }

    private PackCompiler() {
    }

    /** Builds the pack; glyph code points are allocated in {@code registry}, which keeps them stable. */
    public static Result<Output> compile(PackSource source, StableIdRegistry registry) {
        return compile(source, registry, List.of());
    }

    /** Builds the pack and merges {@code imports} below VibeCore's own files. */
    public static Result<Output> compile(PackSource source, StableIdRegistry registry,
                                         List<PackImports.Imported> imports) {
        List<Problem> problems = new ArrayList<>();
        Set<Integer> foreign = PackMerge.foreignCodes(imports, problems);
        if (!problems.isEmpty()) {
            return Result.rejected(problems);
        }
        // keeps new glyphs away from characters another pack already uses; a clash with ours is reported below
        foreign.stream().filter(code -> registry.owner(code).isEmpty()).forEach(registry::reserve);
        // fixed characters are claimed first, so no other glyph takes them
        for (PackSource.Glyph glyph : source.glyphs().values()) {
            if (glyph.codepoint() == null) {
                continue;
            }
            Identifier id = new Identifier(NAMESPACE, "glyph/" + glyph.id());
            if (registry.lookup(id).filter(glyph.codepoint()::equals).isPresent()) {
                continue;
            }
            registry.release(id);
            Result<Integer> claimed = registry.claim(id, glyph.codepoint());
            if (!claimed.isAccepted()) {
                String why = registry.owner(glyph.codepoint())
                        .map(owner -> "it is already the character of " + owner)
                        .orElseGet(() -> claimed.problems().getFirst().detail());
                return Result.rejected("glyph." + glyph.id() + ".codepoint", "conflict",
                        String.format("U+%04X is taken: %s; choose another code point or remove the line",
                                glyph.codepoint(), why));
            }
        }
        Map<String, Integer> codes = new TreeMap<>();
        for (PackSource.Glyph glyph : source.glyphs().values()) {
            Result<Integer> code = registry.allocate(new Identifier(NAMESPACE, "glyph/" + glyph.id()));
            if (!code.isAccepted()) {
                return Result.rejected(code.problems());
            }
            codes.put(glyph.id(), code.orThrow());
        }
        // spaces and the invisible item come with backgrounds only, so a pack without any is built as before
        boolean screens = !source.backgrounds().isEmpty();
        boolean spaced = screens || source.hud().elements() || source.glyphs().containsKey(PackSource.PIXEL);
        Map<String, Backdrop> backdrops = new TreeMap<>();
        for (PackSource.Background background : source.backgrounds().values()) {
            Result<Integer> code = registry.allocate(new Identifier(NAMESPACE, "background/" + background.id()));
            if (!code.isAccepted()) {
                return Result.rejected(code.problems());
            }
            // the client's bitmap font advance: visible width scaled to the display height, plus one pixel
            float scale = (float) background.height() / background.image().height();
            int advance = (int) (0.5 + background.image().visibleWidth() * scale) + 1;
            backdrops.put(background.id(), new Backdrop(code.orThrow(), advance, background.offsetX(),
                    background.dark()));
        }
        Map<Integer, Integer> spaces = new TreeMap<>();
        if (spaced) {
            for (int step = 1; step <= MAX_SPACE_STEP; step *= 2) {
                for (int shift : new int[] {-step, step}) {
                    Result<Integer> code = registry.allocate(new Identifier(NAMESPACE,
                            "space/" + (shift < 0 ? "n" : "p") + step));
                    if (!code.isAccepted()) {
                        return Result.rejected(code.problems());
                    }
                    spaces.put(shift, code.orThrow());
                }
            }
        }

        Map<String, byte[]> files = new TreeMap<>();
        JsonObject pack = new JsonObject();
        JsonObject meta = new JsonObject();
        meta.addProperty("pack_format", PACK_FORMAT);
        meta.addProperty("description", "VibeCore resources");
        pack.add("pack", meta);
        files.put("pack.mcmeta", json(pack));

        if (spaced || !source.glyphs().isEmpty()) {
            JsonArray providers = new JsonArray();
            for (PackSource.Glyph glyph : source.glyphs().values()) {
                providers.add(bitmap("font/" + glyph.id() + ".png", glyph.ascent(), glyph.height(),
                        codes.get(glyph.id())));
                files.put("assets/" + NAMESPACE + "/textures/font/" + glyph.id() + ".png", glyph.image().bytes());
            }
            for (PackSource.Background background : source.backgrounds().values()) {
                String file = "font/background/" + background.id() + ".png";
                providers.add(bitmap(file, background.ascent(), background.height(),
                        backdrops.get(background.id()).codePoint()));
                files.put("assets/" + NAMESPACE + "/textures/" + file, background.image().bytes());
            }
            if (spaced) {
                JsonObject advances = new JsonObject();
                spaces.forEach((shift, code) -> advances.addProperty(new String(Character.toChars(code)), shift));
                JsonObject space = new JsonObject();
                space.addProperty("type", "space");
                space.add("advances", advances);
                providers.add(space);
            }
            JsonObject font = new JsonObject();
            font.add("providers", providers);
            byte[] definition = json(font);
            files.put("assets/" + NAMESPACE + "/font/glyphs.json", definition);
            if (source.defaultFont()) {
                // packs append providers to the default font, so plain characters work in other plugins' text
                files.put("assets/minecraft/font/default.json", definition);
            }
        }
        if (screens) {
            JsonObject invisible = new JsonObject();
            JsonObject empty = new JsonObject();
            empty.addProperty("type", "minecraft:empty");
            invisible.add("model", empty);
            files.put("assets/" + NAMESPACE + "/items/" + PackSource.INVISIBLE_ITEM + ".json", json(invisible));
        }

        for (PackSource.Item item : source.items().values()) {
            JsonObject definition = new JsonObject();
            JsonObject model = new JsonObject();
            model.addProperty("type", "minecraft:model");
            model.addProperty("model", NAMESPACE + ":item/" + item.id());
            definition.add("model", model);
            files.put("assets/" + NAMESPACE + "/items/" + item.id() + ".json", json(definition));

            JsonObject itemModel = new JsonObject();
            itemModel.addProperty("parent", "minecraft:item/generated");
            JsonObject textures = new JsonObject();
            textures.addProperty("layer0", NAMESPACE + ":item/" + item.id());
            itemModel.add("textures", textures);
            files.put("assets/" + NAMESPACE + "/models/item/" + item.id() + ".json", json(itemModel));
            files.put("assets/" + NAMESPACE + "/textures/item/" + item.id() + ".png", item.texture().bytes());
        }

        if (source.slotHighlight() != null) {
            sprite(files, "slot_highlight_back", source.slotHighlight().back());
            sprite(files, "slot_highlight_front", source.slotHighlight().front());
        }
        source.hud().write(files);
        Map<String, int[]> sprites = new TreeMap<>();
        source.hud().glyphs().forEach((id, glyph) -> sprites.put(id, PackHud.metrics(glyph)));
        List<String> conflicts = new ArrayList<>(PackMerge.merge(files, imports, problems));
        java.util.stream.Stream.concat(codes.values().stream(),
                        java.util.stream.Stream.concat(spaces.values().stream(),
                                backdrops.values().stream().map(Backdrop::codePoint)))
                .filter(foreign::contains).sorted().forEach(code -> conflicts.add(
                        String.format("U+%04X is used by VibeCore and by an imported pack", code)));
        if (!source.keepFirst()) {
            conflicts.stream().limit(20).forEach(conflict ->
                    problems.add(new Problem("assets/pack.yml: merge", "conflict", conflict)));
        }
        if (!problems.isEmpty()) {
            return Result.rejected(problems);
        }
        files.put("vibecore-mapping.txt", mapping(source, codes, imports, conflicts));
        byte[] zip = zip(files);
        Hud hud = source.hud().elements()
                ? new Hud(source.hud().screen(), source.hud().carrier(), sprites) : null;
        return Result.accepted(new Output(zip, sha1(zip), codes, spaces, backdrops, conflicts, hud,
                itemModels(files.keySet())));
    }

    /** The item models only this pack provides, as {@code namespace:path}. */
    private static Set<String> itemModels(Set<String> files) {
        return files.stream().map(ITEM_DEFINITION::matcher).filter(Matcher::matches)
                .filter(match -> !match.group(1).equals("minecraft"))
                .map(match -> match.group(1) + ":" + match.group(2))
                .collect(Collectors.toSet());
    }

    /** An inventory sprite with the vanilla nine-slice scaling. */
    private static void sprite(Map<String, byte[]> files, String name, AssetImage image) {
        String path = "assets/minecraft/textures/gui/sprites/container/" + name + ".png";
        files.put(path, image.bytes());
        JsonObject scaling = new JsonObject();
        scaling.addProperty("type", "nine_slice");
        scaling.addProperty("width", 24);
        scaling.addProperty("height", 24);
        scaling.addProperty("border", 4);
        JsonObject gui = new JsonObject();
        gui.add("scaling", scaling);
        JsonObject meta = new JsonObject();
        meta.add("gui", gui);
        files.put(path + ".mcmeta", json(meta));
    }

    private static JsonObject bitmap(String file, int ascent, int height, int code) {
        JsonObject provider = new JsonObject();
        provider.addProperty("type", "bitmap");
        provider.addProperty("file", NAMESPACE + ":" + file);
        provider.addProperty("ascent", ascent);
        provider.addProperty("height", height);
        JsonArray chars = new JsonArray();
        chars.add(new String(Character.toChars(code)));
        provider.add("chars", chars);
        return provider;
    }

    /** Human-readable list of every glyph and item in the pack. */
    private static byte[] mapping(PackSource source, Map<String, Integer> codes,
                                  List<PackImports.Imported> imports, List<String> conflicts) {
        StringBuilder text = new StringBuilder("VibeCore pack mapping\n\nGlyphs (font ").append(FONT).append(")\n");
        codes.forEach((id, code) -> text.append(String.format("  %-32s U+%04X  <glyph:%s>%n", id, code, id)));
        text.append("\nItem models\n");
        source.items().keySet().forEach(id ->
                text.append(String.format("  %-32s model: %s:%s%n", id, NAMESPACE, id)));
        if (!source.backgrounds().isEmpty()) {
            text.append("\nBackgrounds (menu and shop files: background: <id>)\n");
            source.backgrounds().keySet().forEach(id -> text.append("  ").append(id).append('\n'));
        }
        if (source.glyphs().values().stream().anyMatch(glyph -> !glyph.source().isEmpty())) {
            text.append("\nArtwork sources\n");
            new TreeMap<>(source.glyphs()).values().stream().filter(glyph -> !glyph.source().isEmpty()).forEach(glyph ->
                    text.append(String.format("  %-32s %s%n", glyph.id(), glyph.source().replaceAll("\\R", " "))));
        }
        if (!imports.isEmpty()) {
            text.append("\nMerged packs, in priority order after VibeCore\n");
            for (PackImports.Imported pack : imports) {
                text.append("  ").append(pack.name()).append("  sha1 ").append(pack.sha1()).append("  licence: ")
                        .append(pack.licence().isEmpty() ? "not stated" : pack.licence().replaceAll("\\R", " "))
                        .append('\n');
            }
            conflicts.forEach(conflict -> text.append("  conflict, earlier file kept: ").append(conflict).append('\n'));
        }
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] json(JsonObject object) {
        return (GSON.toJson(object) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] zip(Map<String, byte[]> files) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            zip.setLevel(9);
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                ZipEntry entry = new ZipEntry(file.getKey());
                entry.setTimeLocal(FIXED_TIME);
                zip.putNextEntry(entry);
                zip.write(file.getValue());
                zip.closeEntry();
            }
        } catch (IOException impossible) {
            throw new IllegalStateException(impossible);
        }
        return buffer.toByteArray();
    }

    static String sha1(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
