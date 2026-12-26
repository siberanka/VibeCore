package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.validation.Problem;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * The design code of the offline web editor: {@code VC1:<size>:<base64>}, the gzip of a small container of
 * design files. {@code size} is the exact size of the unpacked container. A code is untrusted input: every
 * limit is checked before anything is allocated or parsed, only known folders and file types are accepted,
 * and nothing is signed, so a code never carries any right by itself.
 *
 * <pre>
 * VCFILES 1
 * menus/shop.yml 123
 * (123 bytes)
 * </pre>
 */
public final class DesignCode {

    public static final String PREFIX = "VC1:";
    /** Longest code text, in characters. */
    public static final int MAX_CODE = 256 * 1024;
    /** Largest unpacked container. */
    public static final int MAX_UNPACKED = 1024 * 1024;
    public static final int MAX_FILES = 32;
    private static final int MAX_YAML = 256 * 1024;
    private static final int MAX_PNG = 512 * 1024;
    private static final int MAX_PNG_SIZE = 1024;
    private static final int MAX_DEPTH = 16;
    private static final int MAX_KEYS = 4000;
    private static final String HEADER = "VCFILES 1";
    private static final String SEGMENT = "[a-z0-9_-]{1,48}";
    private static final Pattern YAML_PATH = Pattern.compile(
            "(menus|shops|screens|holograms|huds|popups|badges)/(" + SEGMENT + "/){0,3}" + SEGMENT + "\\.yml");
    private static final Pattern IMAGE_PATH = Pattern.compile("assets/images/(" + SEGMENT + "/){0,2}"
            + SEGMENT + "\\.png");
    private static final String PACK = "assets/pack.yml";
    private static final Pattern CODE = Pattern.compile("VC1:([0-9]{1,8}):([A-Za-z0-9+/]+={0,2})");

    /** Why a code or file was refused; the message is a short plain reason. */
    public static final class Refused extends Exception {
        public Refused(String reason) {
            super(reason, null, false, false);
        }
    }

    private DesignCode() {
    }

    public static boolean allowedPath(String path) {
        return path != null && path.length() <= 160
                && (YAML_PATH.matcher(path).matches() || IMAGE_PATH.matcher(path).matches() || path.equals(PACK));
    }

    /** Unpacks a code into path to content, checking every file. */
    public static Map<String, byte[]> decode(String code) throws Refused {
        if (code == null || code.length() > MAX_CODE) {
            throw new Refused("the code is longer than " + MAX_CODE + " characters");
        }
        String text = code.replaceAll("[ \\t\\r\\n]", "");
        Matcher parts = CODE.matcher(text);
        if (!parts.matches()) {
            throw new Refused(text.startsWith("VC") && !text.startsWith(PREFIX)
                    ? "this design code version is not supported" : "this is not a design code");
        }
        int size = Integer.parseInt(parts.group(1));
        if (size < 1 || size > MAX_UNPACKED) {
            throw new Refused("the declared size is outside 1 to " + MAX_UNPACKED + " bytes");
        }
        byte[] packed;
        try {
            packed = Base64.getDecoder().decode(parts.group(2));
        } catch (IllegalArgumentException invalid) {
            throw new Refused("the code is damaged (base64)");
        }
        byte[] data;
        try (GZIPInputStream input = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            // never reads more than one byte past the declared size
            data = input.readNBytes(size + 1);
        } catch (IOException damaged) {
            throw new Refused("the code is damaged (compression)");
        }
        if (data.length != size) {
            throw new Refused("the unpacked size does not match the declared size");
        }
        Map<String, byte[]> files = new LinkedHashMap<>();
        int position = 0;
        String first = line(data, position);
        if (first == null || !first.equals(HEADER)) {
            throw new Refused("unknown content");
        }
        position += first.length() + 1;
        while (position < data.length) {
            String header = line(data, position);
            int space = header == null ? -1 : header.lastIndexOf(' ');
            if (space < 0 || !header.substring(space + 1).matches("[0-9]{1,7}")) {
                throw new Refused("damaged file entry");
            }
            String path = header.substring(0, space);
            int length = Integer.parseInt(header.substring(space + 1));
            position += header.length() + 1;
            if (!allowedPath(path)) {
                throw new Refused("a file of this kind or name cannot be imported: " + printable(path));
            }
            if (files.size() >= MAX_FILES) {
                throw new Refused("more than " + MAX_FILES + " files");
            }
            if (length > data.length - position - 1 || data[position + length] != '\n') {
                throw new Refused("damaged file entry");
            }
            byte[] content = new byte[length];
            System.arraycopy(data, position, content, 0, length);
            position += length + 1;
            if (files.put(path, check(path, content)) != null) {
                throw new Refused("a file is listed twice: " + path);
            }
        }
        if (files.isEmpty()) {
            throw new Refused("the code holds no file");
        }
        return Collections.unmodifiableMap(files);
    }

    /** Checks one file and returns the bytes to store; images are redrawn, so extra data is dropped. */
    public static byte[] check(String path, byte[] content) throws Refused {
        if (!allowedPath(path)) {
            throw new Refused("a file of this kind or name cannot be imported: " + printable(path));
        }
        return path.endsWith(".png") ? image(path, content) : yaml(path, content);
    }

    private static byte[] yaml(String path, byte[] content) throws Refused {
        if (content.length > MAX_YAML) {
            throw new Refused(path + " is larger than " + MAX_YAML + " bytes");
        }
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(content)).toString();
        } catch (CharacterCodingException invalid) {
            throw new Refused(path + " is not UTF-8 text");
        }
        List<Problem> problems = new ArrayList<>();
        Map<String, Object> document = CoreStateLoader.parseYaml(text, path, problems);
        if (document == null) {
            throw new Refused(path + " is not valid YAML");
        }
        measure(path, document, 0, new int[1]);
        return content;
    }

    private static void measure(String path, Object value, int depth, int[] keys) throws Refused {
        if (depth > MAX_DEPTH) {
            throw new Refused(path + " is nested too deeply");
        }
        Iterable<?> children;
        if (value instanceof Map<?, ?> map) {
            keys[0] += map.size();
            children = map.values();
        } else if (value instanceof List<?> list) {
            keys[0] += list.size();
            children = list;
        } else {
            return;
        }
        if (keys[0] > MAX_KEYS) {
            throw new Refused(path + " has more than " + MAX_KEYS + " entries");
        }
        for (Object child : children) {
            measure(path, child, depth + 1, keys);
        }
    }

    private static byte[] image(String path, byte[] content) throws Refused {
        if (content.length > MAX_PNG || content.length < 24 || content[0] != (byte) 0x89 || content[1] != 'P') {
            throw new Refused(path + " is not a PNG of at most " + MAX_PNG + " bytes");
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new Refused(path + " is not a readable PNG");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                // the size comes from the header, before any pixel is decoded
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_PNG_SIZE || height > MAX_PNG_SIZE) {
                    throw new Refused(path + " is larger than " + MAX_PNG_SIZE + " pixels");
                }
                BufferedImage decoded = reader.read(0);
                BufferedImage copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
                copy.getGraphics().drawImage(decoded, 0, 0, null);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(copy, "png", out);
                return out.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException damaged) {
            throw new Refused(path + " is not a readable PNG");
        }
    }

    /** Packs files into a code; used by tests and as the reference for the web editor. */
    public static String encode(Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        data.write((HEADER + "\n").getBytes(StandardCharsets.UTF_8));
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            data.write((file.getKey() + " " + file.getValue().length + "\n").getBytes(StandardCharsets.UTF_8));
            data.write(file.getValue());
            data.write('\n');
        }
        return pack(data.toByteArray());
    }

    static String pack(byte[] container) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(packed)) {
            gzip.write(container);
        }
        return PREFIX + container.length + ":" + Base64.getEncoder().encodeToString(packed.toByteArray());
    }

    private static String line(byte[] data, int from) {
        for (int i = from; i < data.length && i - from <= 200; i++) {
            if (data[i] == '\n') {
                return new String(data, from, i - from, StandardCharsets.ISO_8859_1);
            }
        }
        return null;
    }

    private static String printable(String text) {
        String clean = text.replaceAll("[^A-Za-z0-9_./-]", "?");
        return clean.length() > 60 ? clean.substring(0, 60) : clean;
    }
}
