package com.siberanka.vibecore.hud;

import java.awt.image.BufferedImage;

/** The pictures of bars and crosshairs, drawn by VibeCore from a few pixel patterns. */
public final class HudArt {

    /** Cell variants of a bar, in this order. */
    public static final String[] CELLS = {"full", "half", "empty"};

    // '#' outline, 'x' the part that shows the value
    private static final String[] HEART = {
        ".........", ".##...##.", "#xx#.#xx#", "#xxx#xxx#", "#xxxxxxx#", ".#xxxxx#.", "..#xxx#..",
        "...#x#...", "....#...."};
    private static final String[] DRUMSTICK = {
        "....####.", "...#xxxx#", "..#xxxxx#", "..#xxxxx#", "..#xxxx#.", "...####..", "..##.....",
        "##.#.....", ".##......"};
    private static final String[] SHIELD = {
        "#########", "#xxxxxxx#", "#xxxxxxx#", "#xxxxxxx#", "#xxxxxxx#", ".#xxxxx#.", "..#xxx#..",
        "...#x#...", "....#...."};
    private static final String[] BUBBLE = {
        "..#####..", ".#xxxxx#.", "#x..xxxx#", "#x.xxxxx#", "#xxxxxxx#", "#xxxxxxx#", "#xxxxxxx#",
        ".#xxxxx#.", "..#####.."};
    private static final String[] ORB = {
        "....#....", "...#x#...", "..#xxx#..", ".#xxxxx#.", "#xxxxxxx#", ".#xxxxx#.", "..#xxx#..",
        "...#x#...", "....#...."};

    private HudArt() {
    }

    /** Pixels from the start of one cell to the start of the next. */
    public static int step(HudElement.Style style) {
        return style == HudElement.Style.SMOOTH ? 2 : 8;
    }

    public static int cellWidth(HudElement.Style style) {
        return switch (style) {
            case ICONS -> 9;
            case SEGMENTS -> 7;
            case SMOOTH -> 2;
        };
    }

    public static int cellHeight(HudElement.Style style) {
        return style == HudElement.Style.ICONS ? 9 : 5;
    }

    /** Width of a whole bar in pixels. */
    public static int width(HudElement.Bar bar) {
        return (bar.segments() - 1) * step(bar.style()) + cellWidth(bar.style());
    }

    /** One cell; a half one is filled on the side the bar fills from. */
    public static BufferedImage cell(HudElement.Bar bar, String variant) {
        int width = cellWidth(bar.style());
        int height = cellHeight(bar.style());
        String[] shape = bar.style() == HudElement.Style.ICONS ? shape(bar.source()) : null;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean outline;
                if (shape != null) {
                    char pixel = shape[y].charAt(x);
                    if (pixel == '.') {
                        continue;
                    }
                    outline = pixel == '#';
                } else {
                    outline = y == 0 || y == height - 1
                            || bar.style() == HudElement.Style.SEGMENTS && (x == 0 || x == width - 1);
                }
                int half = bar.reverse() ? width / 2 : (width + 1) / 2;
                boolean filled = variant.equals("full")
                        || variant.equals("half") && (bar.reverse() ? x >= half : x < half);
                image.setRGB(x, y, outline ? bar.border() : filled ? shade(bar.fill(), y, height) : bar.empty());
            }
        }
        return image;
    }

    private static String[] shape(HudElement.Source source) {
        return switch (source) {
            case HEALTH -> HEART;
            case FOOD -> DRUMSTICK;
            case ARMOR -> SHIELD;
            case AIR -> BUBBLE;
            case XP, CUSTOM -> ORB;
        };
    }

    /** A little light from above, so a flat colour does not look like a block. */
    private static int shade(int argb, int y, int height) {
        double factor = y < height / 3.0 ? 1.15 : y > height * 2 / 3.0 ? 0.8 : 1;
        int red = (int) Math.min(255, (argb >> 16 & 255) * factor);
        int green = (int) Math.min(255, (argb >> 8 & 255) * factor);
        int blue = (int) Math.min(255, (argb & 255) * factor);
        return argb & 0xff000000 | red << 16 | green << 8 | blue;
    }

    /** A 15x15 crosshair: dot, cross or circle. The client inverts it against the world. */
    public static BufferedImage crosshair(String style) {
        BufferedImage image = new BufferedImage(15, 15, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 15; y++) {
            for (int x = 0; x < 15; x++) {
                int dx = x - 7;
                int dy = y - 7;
                double distance = Math.sqrt(dx * dx + dy * dy);
                boolean set = switch (style) {
                    case "dot" -> Math.abs(dx) <= 1 && Math.abs(dy) <= 1;
                    case "cross" -> (dx == 0 || dy == 0) && distance >= 2 && distance <= 5;
                    case "circle" -> distance >= 4.5 && distance < 5.5 || dx == 0 && dy == 0;
                    default -> false;
                };
                if (set) {
                    image.setRGB(x, y, 0xffffffff);
                }
            }
        }
        return image;
    }
}
