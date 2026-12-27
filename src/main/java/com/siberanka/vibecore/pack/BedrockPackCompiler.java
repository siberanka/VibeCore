package com.siberanka.vibecore.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Builds the Bedrock resource pack and the Geyser custom item mappings from
 * the same sources as the Java pack. The same input gives the same bytes: ids
 * derive from the server's pack id and the version from the content.
 *
 * <p>Characters live in font pages {@code font/glyph_E2.png} to
 * {@code glyph_F8.png}, a 16 by 16 grid in which the low byte of the code
 * point picks the cell.
 */
public final class BedrockPackCompiler {

    public static final String PACK_FILE = "vibecore-bedrock.mcpack";
    public static final int MIN_CELL = 16;
    public static final int MAX_CELL = 64;
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,64}");
    private static final Pattern LANG = Pattern.compile("assets/[a-z0-9_.-]+/lang/(en_us|tr_tr)\\.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** A built pack; {@code version} is {@code major.minor.patch}, {@code mappings} the Geyser file. */
    public record Output(byte[] pack, String sha1, UUID uuid, String version, byte[] mappings,
                         int glyphs, int items) {
    }

    private BedrockPackCompiler() {
    }

    /**
     * @param codes   the character of each glyph, as the Java build assigned it
     * @param uses    for each item model id, the Java materials it appears on
     * @param imports merged Java packs, whose English and Turkish translations are carried over
     */
    public static Output compile(PackSource source, Map<String, Integer> codes, Map<String, Set<String>> uses,
                                 List<PackImports.Imported> imports, UUID server) {
        Map<String, byte[]> files = new TreeMap<>();
        int glyphs = pages(source, codes, files);

        Map<String, String> english = new TreeMap<>();
        Map<String, String> turkish = new TreeMap<>();
        english.put("pack.name", "VibeCore resources");
        english.put("pack.description", "Characters and item textures of this server");
        turkish.put("pack.name", "VibeCore kaynaklar\u0131");
        turkish.put("pack.description", "Bu sunucunun karakterleri ve e\u015fya dokular\u0131");
        translations(imports, english, turkish);

        JsonObject textureData = new JsonObject();
        TreeMap<String, JsonArray> mappings = new TreeMap<>();
        int items = 0;
        for (PackSource.Item item : source.items().values()) {
            // the admin hub is a Java screen; Bedrock players get it as a form
            if (item.id().startsWith("vc_hub_")) {
                continue;
            }
            items++;
            String icon = "vibecore." + item.id();
            String path = "textures/items/vibecore/" + item.id();
            files.put(path + ".png", firstFrame(item.texture()));
            JsonObject texture = new JsonObject();
            texture.addProperty("textures", path);
            textureData.add(icon, texture);
            for (String material : new TreeSet<>(uses.getOrDefault(item.id(), Set.of()))) {
                if (!NAME.matcher(material).matches()) {
                    continue;
                }
                String identifier = "vibecore:" + item.id() + "." + material;
                JsonObject definition = new JsonObject();
                // no "type" or "creative_category": Geyser upper-cases such values with the JVM's locale and, on a
                // Turkish one, rejects any that has an "i"; the defaults are the single item definition wanted here
                definition.addProperty("model", PackCompiler.NAMESPACE + ":" + item.id());
                definition.addProperty("bedrock_identifier", identifier);
                definition.addProperty("display_name", readable(item.id()));
                JsonObject options = new JsonObject();
                options.addProperty("icon", icon);
                definition.add("bedrock_options", options);
                mappings.computeIfAbsent("minecraft:" + material, key -> new JsonArray()).add(definition);
                english.put("item." + identifier + ".name", readable(item.id()));
                turkish.put("item." + identifier + ".name", readable(item.id()));
            }
        }
        if (items > 0) {
            JsonObject atlas = new JsonObject();
            atlas.addProperty("resource_pack_name", "vibecore");
            atlas.addProperty("texture_name", "atlas.items");
            atlas.add("texture_data", textureData);
            files.put("textures/item_texture.json", json(atlas));
        }
        JsonArray languages = new JsonArray();
        languages.add("en_US");
        languages.add("tr_TR");
        files.put("texts/languages.json", (GSON.toJson(languages) + "\n").getBytes(StandardCharsets.UTF_8));
        files.put("texts/en_US.lang", lang(english));
        files.put("texts/tr_TR.lang", lang(turkish));

        UUID header = derived(server, "header");
        int[] version = version(files);
        files.put("manifest.json", manifest(header, derived(server, "resources"), version));

        JsonObject byItem = new JsonObject();
        mappings.forEach(byItem::add);
        JsonObject document = new JsonObject();
        document.addProperty("format_version", 2);
        document.add("items", byItem);

        byte[] pack = PackCompiler.zip(files);
        return new Output(pack, PackCompiler.sha1(pack), header,
                version[0] + "." + version[1] + "." + version[2], json(document), glyphs, items);
    }

    /** Writes one picture per font page in use and returns how many characters they hold. */
    private static int pages(PackSource source, Map<String, Integer> codes, Map<String, byte[]> files) {
        TreeMap<Integer, TreeMap<Integer, BufferedImage>> pages = new TreeMap<>();
        for (PackSource.Glyph glyph : source.glyphs().values()) {
            Integer code = codes.get(glyph.id());
            if (code == null || code < GlyphMigration.FIRST_CODE_POINT || code > GlyphMigration.LAST_CODE_POINT) {
                continue;
            }
            pages.computeIfAbsent(code >> 8, page -> new TreeMap<>()).put(code & 0xFF, glyph.image().decode());
        }
        int count = 0;
        for (var page : pages.entrySet()) {
            int largest = page.getValue().values().stream()
                    .mapToInt(image -> Math.max(image.getWidth(), image.getHeight())).max().orElse(1);
            int cell = cell(largest);
            BufferedImage sheet = new BufferedImage(cell * 16, cell * 16, BufferedImage.TYPE_INT_ARGB);
            page.getValue().forEach((slot, image) -> draw(sheet, image, (slot & 0xF) * cell, (slot >> 4) * cell,
                    cell));
            count += page.getValue().size();
            files.put(String.format(Locale.ROOT, "font/glyph_%02X.png", page.getKey()), png(sheet));
        }
        return count;
    }

    /** The cell edge of a page whose largest picture is {@code largest} pixels. */
    static int cell(int largest) {
        int cell = MIN_CELL;
        while (cell < largest && cell < MAX_CELL) {
            cell *= 2;
        }
        return cell;
    }

    /**
     * Scales a picture to fill its cell, by a whole factor when it grows, and places it at the left edge,
     * vertically centred. Bedrock measures a character by its visible width.
     */
    private static void draw(BufferedImage sheet, BufferedImage image, int left, int top, int cell) {
        int larger = Math.max(image.getWidth(), image.getHeight());
        double scale = larger <= cell ? cell / larger : (double) cell / larger;
        int width = Math.max(1, (int) (image.getWidth() * scale));
        int height = Math.max(1, (int) (image.getHeight() * scale));
        int down = (cell - height) / 2;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                sheet.setRGB(left + x, top + down + y, image.getRGB(x * image.getWidth() / width,
                        y * image.getHeight() / height));
            }
        }
    }

    /** Item textures are square on Bedrock; an animation strip keeps its first picture. */
    private static byte[] firstFrame(AssetImage image) {
        if (image.height() <= image.width()) {
            return image.bytes();
        }
        return png(image.decode().getSubimage(0, 0, image.width(), image.width()));
    }

    private static byte[] png(BufferedImage image) {
        return AssetImage.encode(image);
    }

    private static void translations(List<PackImports.Imported> imports, Map<String, String> english,
                                     Map<String, String> turkish) {
        for (PackImports.Imported imported : imports) {
            new TreeMap<>(imported.files()).forEach((path, bytes) -> {
                var match = LANG.matcher(path);
                if (!match.matches()) {
                    return;
                }
                Map<String, String> target = match.group(1).equals("en_us") ? english : turkish;
                try {
                    JsonElement root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
                    if (root.isJsonObject()) {
                        root.getAsJsonObject().entrySet().forEach(entry -> {
                            if (entry.getValue().isJsonPrimitive() && entry.getKey().matches("[A-Za-z0-9_.:-]+")) {
                                target.putIfAbsent(entry.getKey(), entry.getValue().getAsString());
                            }
                        });
                    }
                } catch (RuntimeException malformed) {
                    // a damaged language file of a merged pack is left out
                }
            });
        }
    }

    private static byte[] lang(Map<String, String> entries) {
        StringBuilder text = new StringBuilder();
        entries.forEach((key, value) -> text.append(key).append('=').append(value.replaceAll("\\R", " ")).append('\n'));
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String readable(String id) {
        StringBuilder name = new StringBuilder();
        for (String word : id.split("_")) {
            if (!word.isEmpty()) {
                name.append(name.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0)))
                        .append(word.substring(1));
            }
        }
        return name.toString();
    }

    private static UUID derived(UUID server, String part) {
        return UUID.nameUUIDFromBytes((server + ":" + part).getBytes(StandardCharsets.UTF_8));
    }

    /** Clients keep a pack by id and version, so the version follows the content. */
    private static int[] version(Map<String, byte[]> files) {
        StringBuilder listing = new StringBuilder();
        files.forEach((path, bytes) -> listing.append(path).append(' ').append(PackCompiler.sha1(bytes)).append('\n'));
        String hash = PackCompiler.sha1(listing.toString().getBytes(StandardCharsets.UTF_8));
        return new int[] {1, Integer.parseInt(hash.substring(0, 4), 16), Integer.parseInt(hash.substring(4, 8), 16)};
    }

    private static byte[] manifest(UUID header, UUID module, int[] version) {
        JsonArray numbers = new JsonArray();
        for (int number : version) {
            numbers.add(number);
        }
        JsonArray engine = new JsonArray();
        engine.add(1);
        engine.add(21);
        engine.add(0);
        JsonObject head = new JsonObject();
        head.addProperty("name", "pack.name");
        head.addProperty("description", "pack.description");
        head.addProperty("uuid", header.toString());
        head.add("version", numbers);
        head.add("min_engine_version", engine);
        JsonObject resources = new JsonObject();
        resources.addProperty("type", "resources");
        resources.addProperty("uuid", module.toString());
        resources.add("version", numbers.deepCopy());
        JsonArray modules = new JsonArray();
        modules.add(resources);
        JsonObject document = new JsonObject();
        document.addProperty("format_version", 2);
        document.add("header", head);
        document.add("modules", modules);
        return json(document);
    }

    private static byte[] json(JsonObject object) {
        return (GSON.toJson(object) + "\n").getBytes(StandardCharsets.UTF_8);
    }
}
