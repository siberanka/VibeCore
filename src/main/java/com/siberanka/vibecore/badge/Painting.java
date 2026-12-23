package com.siberanka.vibecore.badge;

import com.siberanka.vibecore.pack.PixelColor;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The drawing tools of a {@code painting} layer, written as a list of
 * operations that run in order on a transparent canvas of the badge's size.
 * Every operation is a map with one tool key and its options:
 *
 * <pre>
 * - {pencil: [[1, 1], [4, 1], [4, 4]], color: "#ffffff", brush: 1, pixel-perfect: true}
 * - {erase: [[2, 2]], brush: 2}
 * - {line: [0, 0, 8, 8], color: "#000000"}
 * - {rect: [1, 1, 6, 4], color: "#ff0000", filled: true}
 * - {ellipse: [0, 0, 9, 9], color: "#00ff00"}
 * - {fill: [3, 3], color: "at:1,1"}          # "at:x,y" picks a colour (eyedropper)
 * - {shade: [[1, 1]], amount: -0.3}          # or shade: selection
 * - {select: {rect: [0, 0, 8, 8]}}           # or {polygon: [...]} (lasso), {wand: [x, y]}, none
 * - {move: [2, 0]}                           # moves the selection, or everything
 * - {mirror: horizontal}                     # vertical, both or none
 * </pre>
 *
 * <p>A selection limits the pixels that later operations may change. The colour
 * {@code none} erases.
 */
final class Painting {

    static final int MAX_OPERATIONS = 256;
    private static final int MAX_POINTS = 512;
    private static final int MAX_BRUSH = 8;
    private static final int LIMIT = 512;
    /** Pixel steps one painting may take; a large badge needs far fewer, and badges are drawn on reload. */
    private static final long MAX_WORK = 8_000_000;
    private static final Set<String> TOOLS = Set.of("pencil", "erase", "line", "rect", "ellipse", "fill", "shade",
            "select", "move", "mirror");

    /** A rejected operation; the message names the operation and what is wrong. */
    static final class Invalid extends RuntimeException {
        Invalid(String message) {
            super(message, null, false, false);
        }
    }

    private record Point(int x, int y) {
    }

    private final BufferedImage canvas;
    private final BufferedImage below;
    private final int width;
    private final int height;
    private boolean[] selection;
    private boolean mirrorX;
    private boolean mirrorY;
    private long work;

    private Painting(BufferedImage below) {
        this.below = below;
        this.width = below.getWidth();
        this.height = below.getHeight();
        this.canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    }

    /** Runs the operations; {@code below} is what earlier layers drew, for the eyedropper. */
    static BufferedImage paint(List<?> operations, BufferedImage below) {
        if (operations.size() > MAX_OPERATIONS) {
            throw new Invalid("more than " + MAX_OPERATIONS + " operations");
        }
        Painting painting = new Painting(below);
        for (int index = 0; index < operations.size(); index++) {
            try {
                if (!(operations.get(index) instanceof Map<?, ?> operation)) {
                    throw new Invalid("expected an operation such as {line: [0, 0, 4, 4]}");
                }
                painting.run(operation);
            } catch (Invalid invalid) {
                throw new Invalid("operation " + (index + 1) + ": " + invalid.getMessage());
            }
        }
        return painting.canvas;
    }

    private void run(Map<?, ?> operation) {
        List<String> tools = operation.keySet().stream().map(String::valueOf).filter(TOOLS::contains).toList();
        if (tools.size() != 1) {
            throw new Invalid("needs exactly one tool of " + TOOLS.stream().sorted().toList());
        }
        String tool = tools.getFirst();
        Set<String> options = switch (tool) {
            case "pencil" -> Set.of("color", "brush", "pixel-perfect");
            case "erase" -> Set.of("brush", "pixel-perfect");
            case "line" -> Set.of("color", "brush");
            case "rect", "ellipse" -> Set.of("color", "brush", "filled");
            case "fill" -> Set.of("color");
            case "shade" -> Set.of("amount", "brush");
            default -> Set.<String>of();
        };
        for (Object key : operation.keySet()) {
            if (!tool.equals(key) && !options.contains(String.valueOf(key))) {
                throw new Invalid("'" + key + "' is not an option of " + tool);
            }
        }
        Object value = operation.get(tool);
        int brush = number(operation.get("brush"), 1, 1, MAX_BRUSH, "brush");
        switch (tool) {
            case "pencil", "erase" -> {
                int color = tool.equals("erase") ? 0 : color(operation.get("color"));
                List<Point> path = new ArrayList<>();
                List<Point> corners = points(value);
                for (int index = 0; index < corners.size(); index++) {
                    Point from = corners.get(Math.max(0, index - 1));
                    List<Point> segment = line(from, corners.get(index));
                    spend(segment.size());
                    for (Point point : segment) {
                        if (path.isEmpty() || !path.getLast().equals(point)) {
                            path.add(point);
                        }
                    }
                }
                if (flag(operation.get("pixel-perfect"), "pixel-perfect") && brush == 1) {
                    path = pixelPerfect(path);
                }
                stamp(path, brush, (x, y) -> put(x, y, color));
            }
            case "line" -> {
                int[] v = numbers(value, 4, "line");
                int color = color(operation.get("color"));
                stamp(line(new Point(v[0], v[1]), new Point(v[2], v[3])), brush, (x, y) -> put(x, y, color));
            }
            case "rect", "ellipse" -> {
                int[] v = numbers(value, 4, tool);
                if (v[2] < 1 || v[3] < 1) {
                    throw new Invalid(tool + " needs a width and height of at least 1");
                }
                int color = color(operation.get("color"));
                boolean filled = flag(operation.get("filled"), "filled");
                List<Point> shape = tool.equals("rect") ? rectangle(v, filled) : ellipse(v, filled);
                stamp(shape, filled ? 1 : brush, (x, y) -> put(x, y, color));
            }
            case "fill" -> {
                int[] v = numbers(value, 2, "fill");
                int color = color(operation.get("color"));
                for (Point point : region(new Point(v[0], v[1]))) {
                    put(point.x(), point.y(), color);
                }
            }
            case "shade" -> {
                if (!(operation.get("amount") instanceof Number amount) || Math.abs(amount.doubleValue()) > 1) {
                    throw new Invalid("shade needs an amount from -1 (darker) to 1 (lighter)");
                }
                List<Point> target = new ArrayList<>();
                if ("selection".equals(value)) {
                    for (int y = 0; y < height; y++) {
                        for (int x = 0; x < width; x++) {
                            target.add(new Point(x, y));
                        }
                    }
                } else {
                    stamp(points(value), brush, (x, y) -> target.add(new Point(x, y)));
                }
                // a pixel is shaded once per operation even when brush strokes overlap
                target.stream().distinct().filter(point -> selected(point.x(), point.y())).forEach(point ->
                        canvas.setRGB(point.x(), point.y(),
                                shaded(canvas.getRGB(point.x(), point.y()), amount.doubleValue())));
            }
            case "select" -> select(value);
            case "move" -> {
                int[] v = numbers(value, 2, "move");
                move(v[0], v[1]);
            }
            case "mirror" -> {
                String mode = String.valueOf(value);
                if (!Set.of("horizontal", "vertical", "both", "none").contains(mode)) {
                    throw new Invalid("mirror is horizontal, vertical, both or none");
                }
                mirrorX = mode.equals("horizontal") || mode.equals("both");
                mirrorY = mode.equals("vertical") || mode.equals("both");
            }
            default -> throw new IllegalStateException(tool);
        }
    }

    private static int shaded(int color, double amount) {
        if (color >>> 24 == 0) {
            return color;
        }
        int target = amount < 0 ? 0x000000 : 0xFFFFFF;
        return PixelColor.mix(color, color & 0xFF000000 | target, Math.abs(amount));
    }

    private boolean selected(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height && (selection == null || selection[y * width + x]);
    }

    private void put(int x, int y, int color) {
        if (selected(x, y)) {
            canvas.setRGB(x, y, color);
        }
    }

    /** Applies the brush and the mirror mode to every point. */
    private void stamp(List<Point> points, int brush, BiConsumer<Integer, Integer> pixel) {
        spend((long) points.size() * brush * brush);
        int offset = (brush - 1) / 2;
        for (Point point : points) {
            for (int dy = 0; dy < brush; dy++) {
                for (int dx = 0; dx < brush; dx++) {
                    int x = point.x() - offset + dx;
                    int y = point.y() - offset + dy;
                    if (x < 0 || y < 0 || x >= width || y >= height) {
                        continue;
                    }
                    pixel.accept(x, y);
                    if (mirrorX) {
                        pixel.accept(width - 1 - x, y);
                    }
                    if (mirrorY) {
                        pixel.accept(x, height - 1 - y);
                    }
                    if (mirrorX && mirrorY) {
                        pixel.accept(width - 1 - x, height - 1 - y);
                    }
                }
            }
        }
    }

    private void select(Object value) {
        if ("none".equals(value)) {
            selection = null;
            return;
        }
        if (!(value instanceof Map<?, ?> map) || map.size() != 1) {
            throw new Invalid("select takes none, {rect: [x, y, w, h]}, {polygon: [[x, y], ...]} or {wand: [x, y]}");
        }
        boolean[] mask = new boolean[width * height];
        Object shape = map.values().iterator().next();
        switch (String.valueOf(map.keySet().iterator().next())) {
            case "rect" -> {
                int[] v = numbers(shape, 4, "rect");
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        mask[y * width + x] = x >= v[0] && y >= v[1] && x < v[0] + v[2] && y < v[1] + v[3];
                    }
                }
            }
            case "polygon" -> {
                List<Point> corners = points(shape);
                Set<Point> outline = new HashSet<>();
                for (int index = 0; index < corners.size(); index++) {
                    List<Point> edge = line(corners.get(index), corners.get((index + 1) % corners.size()));
                    spend(edge.size());
                    outline.addAll(edge);
                }
                spend((long) width * height * corners.size());
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        mask[y * width + x] = outline.contains(new Point(x, y)) || inside(corners, x, y);
                    }
                }
            }
            case "wand" -> {
                int[] v = numbers(shape, 2, "wand");
                selection = null;
                for (Point point : region(new Point(v[0], v[1]))) {
                    mask[point.y() * width + point.x()] = true;
                }
            }
            default -> throw new Invalid("select by rect, polygon or wand");
        }
        selection = mask;
    }

    private void spend(long steps) {
        work += steps;
        if (work > MAX_WORK) {
            throw new Invalid("the painting takes too much work; use fewer or shorter operations");
        }
    }

    /** Even-odd test of a pixel's centre; the outline is added to the lasso by the caller. */
    private static boolean inside(List<Point> corners, int x, int y) {
        boolean inside = false;
        for (int index = 0; index < corners.size(); index++) {
            Point a = corners.get(index);
            Point b = corners.get((index + 1) % corners.size());
            if (a.y() > y != b.y() > y
                    && x < (double) (b.x() - a.x()) * (y - a.y()) / (b.y() - a.y()) + a.x()) {
                inside = !inside;
            }
        }
        return inside;
    }

    /** The selected, connected pixels with the same colour as the start, four ways. */
    private List<Point> region(Point start) {
        List<Point> found = new ArrayList<>();
        if (!selected(start.x(), start.y())) {
            return found;
        }
        int color = canvas.getRGB(start.x(), start.y());
        boolean[] seen = new boolean[width * height];
        ArrayDeque<Point> open = new ArrayDeque<>();
        open.add(start);
        seen[start.y() * width + start.x()] = true;
        while (!open.isEmpty()) {
            Point point = open.poll();
            found.add(point);
            for (Point next : new Point[] {new Point(point.x() + 1, point.y()), new Point(point.x() - 1, point.y()),
                    new Point(point.x(), point.y() + 1), new Point(point.x(), point.y() - 1)}) {
                if (selected(next.x(), next.y()) && !seen[next.y() * width + next.x()]
                        && canvas.getRGB(next.x(), next.y()) == color) {
                    seen[next.y() * width + next.x()] = true;
                    open.add(next);
                }
            }
        }
        return found;
    }

    private void move(int dx, int dy) {
        boolean[] mask = selection;
        int[] pixels = canvas.getRGB(0, 0, width, height, null, 0, width);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (mask == null || mask[y * width + x]) {
                    canvas.setRGB(x, y, 0);
                }
            }
        }
        boolean[] moved = mask == null ? null : new boolean[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int toX = x + dx;
                int toY = y + dy;
                if ((mask != null && !mask[y * width + x]) || toX < 0 || toY < 0 || toX >= width || toY >= height) {
                    continue;
                }
                if (moved != null) {
                    moved[toY * width + toX] = true;
                }
                if (pixels[y * width + x] >>> 24 != 0) {
                    canvas.setRGB(toX, toY, pixels[y * width + x]);
                }
            }
        }
        selection = moved;
    }

    private static List<Point> line(Point from, Point to) {
        List<Point> points = new ArrayList<>();
        int dx = Math.abs(to.x() - from.x());
        int dy = -Math.abs(to.y() - from.y());
        int stepX = from.x() < to.x() ? 1 : -1;
        int stepY = from.y() < to.y() ? 1 : -1;
        int error = dx + dy;
        int x = from.x();
        int y = from.y();
        while (true) {
            points.add(new Point(x, y));
            if (x == to.x() && y == to.y()) {
                return points;
            }
            int twice = 2 * error;
            if (twice >= dy) {
                error += dy;
                x += stepX;
            }
            if (twice <= dx) {
                error += dx;
                y += stepY;
            }
        }
    }

    /** Drops the corner pixel of every L-shaped step of a one-pixel stroke. */
    private static List<Point> pixelPerfect(List<Point> path) {
        List<Point> result = new ArrayList<>();
        for (int index = 0; index < path.size(); index++) {
            Point point = path.get(index);
            if (!result.isEmpty() && index + 1 < path.size()) {
                Point before = result.getLast();
                Point after = path.get(index + 1);
                boolean corner = (before.x() == point.x() || before.y() == point.y())
                        && (after.x() == point.x() || after.y() == point.y())
                        && before.x() != after.x() && before.y() != after.y();
                if (corner) {
                    continue;
                }
            }
            result.add(point);
        }
        return result;
    }

    private static List<Point> rectangle(int[] v, boolean filled) {
        List<Point> points = new ArrayList<>();
        for (int y = v[1]; y < v[1] + Math.min(v[3], LIMIT); y++) {
            for (int x = v[0]; x < v[0] + Math.min(v[2], LIMIT); x++) {
                if (filled || x == v[0] || y == v[1] || x == v[0] + v[2] - 1 || y == v[1] + v[3] - 1) {
                    points.add(new Point(x, y));
                }
            }
        }
        return points;
    }

    private List<Point> ellipse(int[] v, boolean filled) {
        List<Point> points = new ArrayList<>();
        double radiusX = v[2] / 2.0;
        double radiusY = v[3] / 2.0;
        for (int y = Math.max(0, v[1]); y < Math.min(height, v[1] + v[3]); y++) {
            for (int x = Math.max(0, v[0]); x < Math.min(width, v[0] + v[2]); x++) {
                if (inEllipse(x - v[0], y - v[1], radiusX, radiusY) && (filled
                        || !inEllipse(x - v[0] - 1, y - v[1], radiusX, radiusY)
                        || !inEllipse(x - v[0] + 1, y - v[1], radiusX, radiusY)
                        || !inEllipse(x - v[0], y - v[1] - 1, radiusX, radiusY)
                        || !inEllipse(x - v[0], y - v[1] + 1, radiusX, radiusY))) {
                    points.add(new Point(x, y));
                }
            }
        }
        return points;
    }

    private static boolean inEllipse(int x, int y, double radiusX, double radiusY) {
        double across = (x + 0.5 - radiusX) / radiusX;
        double down = (y + 0.5 - radiusY) / radiusY;
        return across * across + down * down <= 1;
    }

    private int color(Object raw) {
        if ("none".equals(raw)) {
            return 0;
        }
        String text = raw instanceof String value ? value : null;
        if (text != null && text.startsWith("at:")) {
            String[] parts = text.substring(3).split(",", -1);
            if (parts.length == 2 && parts[0].trim().matches("[0-9]{1,3}") && parts[1].trim().matches("[0-9]{1,3}")) {
                int x = Integer.parseInt(parts[0].trim());
                int y = Integer.parseInt(parts[1].trim());
                if (x < width && y < height) {
                    return canvas.getRGB(x, y) >>> 24 != 0 ? canvas.getRGB(x, y) : below.getRGB(x, y);
                }
            }
            throw new Invalid("at:x,y must name a pixel of the badge");
        }
        var parsed = PixelColor.parse(text);
        if (parsed.isEmpty()) {
            throw new Invalid("needs a color such as \"#ffcc00\", \"at:x,y\" or none");
        }
        return parsed.getAsInt();
    }

    private static boolean flag(Object raw, String name) {
        if (raw == null) {
            return false;
        }
        if (raw instanceof Boolean value) {
            return value;
        }
        throw new Invalid(name + " is true or false");
    }

    private static int number(Object raw, int fallback, int min, int max, String name) {
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof Integer value && value >= min && value <= max) {
            return value;
        }
        throw new Invalid(name + " is a whole number from " + min + " to " + max);
    }

    private static int[] numbers(Object raw, int count, String name) {
        if (raw instanceof List<?> list && list.size() == count) {
            int[] values = new int[count];
            for (int index = 0; index < count; index++) {
                values[index] = number(list.get(index), 0, -LIMIT, LIMIT, name);
                if (list.get(index) == null) {
                    throw new Invalid(name + " takes " + count + " whole numbers");
                }
            }
            return values;
        }
        throw new Invalid(name + " takes " + count + " whole numbers");
    }

    private static List<Point> points(Object raw) {
        if (raw instanceof List<?> list && !list.isEmpty() && list.size() <= MAX_POINTS) {
            return list.stream().map(entry -> {
                int[] pair = numbers(entry, 2, "a point");
                return new Point(pair[0], pair[1]);
            }).toList();
        }
        throw new Invalid("expected 1 to " + MAX_POINTS + " points such as [[1, 2], [3, 4]]");
    }
}
