package com.siberanka.vibecore.cursor;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Pure text metrics and fitting for text displays, measured against the 1.21.4 client.
 *
 * <p>One font pixel is {@link #PIXEL} blocks at scale 1. Advances are the default font's advance widths for ASCII
 * (glyph width plus one pixel of spacing), and the Turkish letters use their real ones; other characters use a
 * wider safe value so fitted text never wraps or spills.
 */
public final class TextFit {
    /** Blocks per font pixel at scale 1 (a text display draws 40 pixels per block). */
    public static final double PIXEL = 0.025;
    /** Height of one text line in font pixels. */
    public static final int LINE_HEIGHT = 9;
    /** Advance of a space in font pixels. */
    public static final int SPACE_ADVANCE = 4;
    /**
     * Measured on the real client: the background of a text display spans the text width plus one pixel and the
     * text height plus one pixel, and it is not centred on the text but extends that extra pixel to the
     * text's right (seen from the front) and below it.
     */
    public static final int BACKGROUND_EXTRA = 1;
    /** Width in font pixels of the background of a single space. */
    public static final int BACKDROP_WIDTH = SPACE_ADVANCE + BACKGROUND_EXTRA;
    /** Height in font pixels of the background of a single line. */
    public static final int BACKDROP_HEIGHT = LINE_HEIGHT + BACKGROUND_EXTRA;
    /** Smallest scale at which text is still comfortably readable. */
    public static final double MIN_SCALE = 0.4;
    /** Default floor of scroll list rows: longer rows are shortened and shown in full on hover. */
    public static final double LIST_MIN_SCALE = 0.5;
    public static final double MAX_SCALE = 1.0;
    /** Safety margin on estimated widths, in font pixels per line. */
    private static final int SLACK = 2;
    /** A one-line text that would need a smaller scale than this is split over two lines when that helps. */
    private static final double TWO_LINE_BELOW = 0.5;
    private static final int NON_ASCII = 9;
    private static final int WIDE = 17;
    private static final String ACCENTED = "çğöşüÇĞÖŞÜ";
    private static final String ELLIPSIS = "...";
    // Advances for 32..126: space ! " # $ % & ' ( ) * + , - . / 0-9 : ; < = > ? @ A-Z [ \ ] ^ _ ` a-z { | } ~
    private static final int[] ADVANCE = new int[95];

    static {
        java.util.Arrays.fill(ADVANCE, 6);
        set(" ", 4);
        set("!.,:;|i", 2);
        set("'`l", 3);
        set("I[]t", 4);
        set("\"()*<>fk{}", 5);
        set("@~", 7);
    }

    private TextFit() {
    }

    private static void set(String chars, int advance) {
        for (char c : chars.toCharArray()) {
            ADVANCE[c - 32] = advance;
        }
    }

    /** Advance of one code point in font pixels, including the extra pixel of bold text. */
    public static int advance(int codePoint, boolean bold) {
        int base;
        if (codePoint >= 32 && codePoint < 127) {
            base = ADVANCE[codePoint - 32];
        } else if (ACCENTED.indexOf(codePoint) >= 0) {
            // Same advance as the base letter in the default font's accented sheet (Turkish letters).
            base = 6;
        } else if (codePoint == 'İ') {
            base = 4;
        } else if (codePoint == 'ı') {
            base = 2;
        } else if (codePoint >= 0x2E80) {
            base = WIDE;
        } else {
            base = NON_ASCII;
        }
        return base + (bold ? 1 : 0);
    }

    /** Estimated width of one line in font pixels, never below the real width. */
    public static int width(String line, boolean bold) {
        return line.codePoints().map(cp -> advance(cp, bold)).sum() + SLACK;
    }

    public static int widest(List<String> lines, boolean bold) {
        return lines.stream().mapToInt(line -> width(line, bold)).max().orElse(0);
    }

    public record Result(List<String> lines, float scale, int lineWidth, boolean shortened, int breakSpace) {
        public String text() {
            return String.join("\n", lines);
        }
    }

    /** Height in font pixels of a block of lines: the client spaces lines one pixel apart. */
    static int blockHeight(int lines) {
        return lines * (LINE_HEIGHT + 1) - 1;
    }

    /**
     * Fits text into a rectangle of {@code cellWidth} x {@code cellHeight} blocks. The scale shrinks until the
     * widest line and all lines fit, but never below {@link #MIN_SCALE}; below that the text is shortened with an
     * ellipsis. The returned line width is chosen so the client only breaks lines where the text has newlines.
     */
    public static Result fit(String text, boolean bold, double cellWidth, double cellHeight, double maxScale) {
        return fit(text, bold, cellWidth, cellHeight, maxScale, MIN_SCALE);
    }

    /**
     * As {@link #fit(String, boolean, double, double, double)} with a higher floor. The floor gives way to the cell
     * height, so a low cell still shows one whole line.
     */
    public static Result fit(String text, boolean bold, double cellWidth, double cellHeight, double maxScale,
                             double minScale) {
        double floor = Math.max(MIN_SCALE, Math.min(minScale, cellHeight / (LINE_HEIGHT * PIXEL)));
        List<String> lines = new ArrayList<>(List.of(text.split("\n", -1)));
        if (lines.size() > 1 && lines.getLast().isEmpty()) {
            lines.removeLast();
        }
        double max = Math.min(MAX_SCALE, maxScale);
        double scale = Math.min(max, Math.min(cellWidth / (Math.max(1, widest(lines, bold)) * PIXEL),
                cellHeight / (blockHeight(lines.size()) * PIXEL)));
        int breakSpace = -1;
        if (lines.size() == 1 && scale < Math.max(TWO_LINE_BELOW, floor)) {
            String line = lines.getFirst();
            List<String> best = null;
            int bestWidth = Integer.MAX_VALUE;
            int spaces = 0;
            for (int i = 0; i < line.length(); i++) {
                if (line.charAt(i) != ' ') {
                    continue;
                }
                spaces++;
                String head = line.substring(0, i).stripTrailing();
                String tail = line.substring(i + 1).stripLeading();
                int w = Math.max(width(head, bold), width(tail, bold));
                if (!head.isEmpty() && !tail.isEmpty() && w < bestWidth) {
                    bestWidth = w;
                    best = List.of(head, tail);
                    breakSpace = spaces;
                }
            }
            double two = best == null ? 0 : Math.min(max, Math.min(cellWidth / (bestWidth * PIXEL),
                    cellHeight / (blockHeight(2) * PIXEL)));
            if (best != null && two > scale * 1.15) {
                lines = new ArrayList<>(best);
                scale = two;
            } else {
                breakSpace = -1;
            }
        }
        boolean shortened = false;
        if (scale < floor) {
            scale = floor;
            int rows = Math.max(1, (int) Math.floor((cellHeight / (PIXEL * scale) + 1) / (LINE_HEIGHT + 1) + 1e-9));
            if (lines.size() > rows) {
                lines = new ArrayList<>(lines.subList(0, rows));
                lines.set(rows - 1, lines.get(rows - 1) + ELLIPSIS);
                shortened = true;
            }
            int limit = (int) Math.floor(cellWidth / (scale * PIXEL));
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                if (width(line, bold) > limit) {
                    lines.set(i, truncate(line, bold, limit));
                    shortened = true;
                }
            }
        }
        int lineWidth = (int) Math.ceil(Math.max(cellWidth / (scale * PIXEL), widest(lines, bold))) + SLACK;
        return new Result(List.copyOf(lines), (float) scale, lineWidth, shortened, shortened ? -1 : breakSpace);
    }

    /** Namespaced ids and paths, which differ at their end more often than at their start. */
    private static final Pattern ID_LIKE = Pattern.compile("\\S*[:/]\\S+");

    /** Shortens an id from the middle, keeping its last segment; other text loses its end. */
    private static String truncate(String line, boolean bold, int limit) {
        if (ID_LIKE.matcher(line).matches()) {
            return truncateMiddle(line, bold, limit);
        }
        int budget = limit - width(ELLIPSIS, bold);
        StringBuilder out = new StringBuilder();
        int used = SLACK;
        for (int cp : line.codePoints().toArray()) {
            int next = advance(cp, bold);
            if (used + next > budget) {
                break;
            }
            out.appendCodePoint(cp);
            used += next;
        }
        return out.toString().stripTrailing() + ELLIPSIS;
    }

    private static String truncateMiddle(String line, boolean bold, int limit) {
        int budget = limit - width(ELLIPSIS, bold) - SLACK;
        int[] points = line.codePoints().toArray();
        int segment = Math.max(line.lastIndexOf('/'), line.lastIndexOf(':'));
        int start = line.codePointCount(0, Math.max(0, segment));
        int wanted = 0;
        for (int i = start; i < points.length; i++) {
            wanted += advance(points[i], bold);
        }
        // the last segment with its separator; if that leaves hardly any start, share the room instead
        int room = segment >= 0 && wanted <= budget * 4 / 5 ? wanted : budget * 3 / 5;
        int tail = points.length;
        int tailWidth = 0;
        while (tail > 0 && tailWidth + advance(points[tail - 1], bold) <= room) {
            tailWidth += advance(points[--tail], bold);
        }
        int head = 0;
        int headWidth = 0;
        while (head < tail && headWidth + advance(points[head], bold) <= budget - tailWidth) {
            headWidth += advance(points[head], bold);
            head++;
        }
        return new String(points, 0, head) + ELLIPSIS + new String(points, tail, points.length - tail);
    }

    /** Scale and offsets that make a background quad cover exactly a rectangle centred on the entity. */
    public record Backdrop(float scaleX, float scaleY, float offsetX, float offsetY) {
    }

    /**
     * Backdrop for a rectangle of the given size in blocks. Offsets are in entity-local blocks: the quad's own
     * centre sits half a pixel right of and half a pixel above its anchor, so it is moved back by that much.
     */
    public static Backdrop backdrop(double widthBlocks, double heightBlocks) {
        float sx = (float) (widthBlocks / (BACKDROP_WIDTH * PIXEL));
        float sy = (float) (heightBlocks / (BACKDROP_HEIGHT * PIXEL));
        float half = (float) (BACKGROUND_EXTRA * PIXEL / 2);
        return new Backdrop(sx, sy, -half * sx, -(0.1125f + half) * sy);
    }
}
