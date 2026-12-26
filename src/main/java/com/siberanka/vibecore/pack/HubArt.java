package com.siberanka.vibecore.pack;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The look of {@code /vibecore admin}, drawn by VibeCore and added to every
 * built pack unless {@code hub-theme: none}: two chest backgrounds and one
 * icon family (a coloured tile with a white sign).
 */
public final class HubArt {

    public static final String HOME_BACKGROUND = "vc_hub_home";
    public static final String PAGE_BACKGROUND = "vc_hub";
    private static final String PREFIX = "vc_hub_";

    private static final int BLUE = 0xFF3B82F6;
    private static final int GREEN = 0xFF10B981;
    private static final int AMBER = 0xFFD97706;
    private static final int RED = 0xFFDC2626;
    private static final int GRAY = 0xFF64748B;
    private static final int VIOLET = 0xFF8B5CF6;

    /** An icon: its sign and tile colour. */
    private record Icon(String sign, int color) {
    }

    private static final Map<String, String[]> SIGNS = signs();
    private static final Map<String, Icon> ICONS = icons();

    private HubArt() {
    }

    /**
     * The item model that replaces a vanilla hub item, or null to keep it.
     *
     * @param material the vanilla item of the button, lower case
     * @param key      the message key of its name, or null for a listed id
     */
    public static String model(String material, String key) {
        String own = key == null ? null : switch (key) {
            case "hub.editor.history", "hub.pack.history", "hub.shop.log" -> "history";
            case "hub.info.name" -> "info";
            case "hub.section.bedrock" -> "bedrock";
            case "editor.form.add-qr" -> "qr";
            // a picture is a framed picture; the box belongs to the resource pack
            case "editor.form.image", "editor.form.add-image" -> "item_frame";
            case "editor.form.adjust" -> switch (material) {
                case "redstone" -> "axis_x";
                case "clock" -> "tilt";
                default -> null;
            };
            case "editor.form.element", "editor.form.line" -> material.equals("painting") ? "item_frame" : null;
            default -> null;
        };
        if (own != null) {
            return PREFIX + own;
        }
        return ICONS.containsKey(material) ? PREFIX + material : null;
    }

    /** The source with the hub's pictures added; an item or background of the same name wins. */
    static PackSource add(PackSource source) {
        if (source.hubTheme().equals("none")) {
            return source;
        }
        boolean light = source.hubTheme().equals("light");
        Map<String, PackSource.Item> items = new TreeMap<>(source.items());
        Map<String, Icon> wanted = new LinkedHashMap<>(ICONS);
        wanted.put("history", new Icon("clock", AMBER));
        wanted.put("qr", new Icon("qr", GRAY));
        wanted.put("axis_x", new Icon("x", RED));
        wanted.put("tilt", new Icon("up", AMBER));
        wanted.put("info", new Icon("info", VIOLET));
        wanted.put("bedrock", new Icon("cube", GRAY));
        wanted.forEach((name, icon) -> items.putIfAbsent(PREFIX + name, new PackSource.Item(PREFIX + name,
                AssetImage.of(name, icon(icon)).orThrow())));
        Map<String, PackSource.Background> backgrounds = new TreeMap<>(source.backgrounds());
        GuiPanel.Theme theme = light ? GuiPanel.Theme.LIGHT : GuiPanel.Theme.DARK;
        for (String id : List.of(HOME_BACKGROUND, PAGE_BACKGROUND)) {
            BufferedImage image = background(theme, id.equals(HOME_BACKGROUND));
            backgrounds.putIfAbsent(id, new PackSource.Background(id, AssetImage.of(id, image).orThrow(),
                    image.getHeight(), PackSource.DEFAULT_BACKGROUND_ASCENT, PackSource.DEFAULT_BACKGROUND_OFFSET,
                    theme.dark()));
        }
        return new PackSource(source.glyphs(), items, backgrounds, source.defaultFont(), source.merges(),
                source.keepFirst(), source.slotHighlight(), source.hud(), source.hubTheme());
    }

    /** A six row chest: cards for the home page's groups, or a calm grid for the other pages. */
    static BufferedImage background(GuiPanel.Theme theme, boolean home) {
        BufferedImage image = GuiPanel.draw(6, theme);
        fill(image, 7, 17, 162, 108, theme.fill());
        int card = theme.dark() ? 0xFF2A313C : 0xFFB4B4B4;
        card(image, 0, 0, 9, 1, card, VIOLET);
        card(image, 0, 5, 9, 1, card, GRAY);
        if (home) {
            card(image, 1, 1, 4, 2, card, BLUE);
            card(image, 6, 1, 2, 2, card, GREEN);
            card(image, 1, 3, 5, 2, card, AMBER);
        } else {
            for (int row = 1; row < 5; row++) {
                for (int column = 0; column < 9; column++) {
                    fill(image, 8 + column * 18, 18 + row * 18, 16, 16, card);
                }
            }
        }
        return image;
    }

    private static void card(BufferedImage image, int column, int row, int width, int height, int color, int accent) {
        int left = 7 + column * 18;
        int top = 17 + row * 18;
        fill(image, left + 1, top, width * 18 - 2, height * 18, color);
        fill(image, left, top + 1, width * 18, height * 18 - 2, color);
        fill(image, left + 1, top, width * 18 - 2, 1, accent);
    }

    private static void fill(BufferedImage image, int left, int top, int width, int height, int argb) {
        for (int y = top; y < top + height; y++) {
            for (int x = left; x < left + width; x++) {
                image.setRGB(x, y, argb);
            }
        }
    }

    /** 16x16: a rounded tile, lit from above, with a 10x10 white sign and its shadow. */
    private static BufferedImage icon(Icon icon) {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int corner = Math.min(x, 15 - x) + Math.min(y, 15 - y);
                if (corner >= 2) {
                    boolean edge = x == 0 || y == 0 || x == 15 || y == 15 || corner == 2;
                    image.setRGB(x, y, scale(icon.color(), edge ? 0.55 : y < 5 ? 1.12 : y > 11 ? 0.85 : 1));
                }
            }
        }
        String[] sign = SIGNS.get(icon.sign());
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 10; x++) {
                if (sign[y].charAt(x) == '#') {
                    image.setRGB(x + 4, y + 4, scale(icon.color(), 0.45));
                }
            }
        }
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 10; x++) {
                if (sign[y].charAt(x) == '#') {
                    image.setRGB(x + 3, y + 3, 0xFFFFFFFF);
                }
            }
        }
        return image;
    }

    private static int scale(int argb, double factor) {
        int red = (int) Math.min(255, (argb >> 16 & 255) * factor);
        int green = (int) Math.min(255, (argb >> 8 & 255) * factor);
        int blue = (int) Math.min(255, (argb & 255) * factor);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static Map<String, Icon> icons() {
        Map<String, Icon> icons = new LinkedHashMap<>();
        put(icons, "window", BLUE, "chest");
        put(icons, "coin", BLUE, "emerald", "ender_chest");
        put(icons, "bars", BLUE, "clock");
        put(icons, "pointer", BLUE, "compass");
        put(icons, "crystal", GREEN, "end_crystal");
        put(icons, "star", GREEN, "name_tag");
        put(icons, "box", AMBER, "painting");
        put(icons, "pencil", AMBER, "writable_book", "anvil");
        put(icons, "braces", AMBER, "repeater");
        put(icons, "gear", AMBER, "comparator", "crafting_table");
        put(icons, "cube", GRAY, "ender_pearl");
        put(icons, "reload", AMBER, "redstone");
        put(icons, "search", BLUE, "spyglass");
        put(icons, "list", GRAY, "book", "paper", "map");
        put(icons, "back", GRAY, "arrow", "spectral_arrow");
        put(icons, "next", GRAY, "tipped_arrow");
        put(icons, "cross", RED, "barrier", "lava_bucket", "red_concrete",
                "red_stained_glass_pane");
        put(icons, "check", GREEN, "lime_concrete", "lime_dye", "lime_stained_glass_pane");
        put(icons, "dash", GRAY, "gray_dye", "cobweb", "gray_stained_glass_pane");
        put(icons, "frame", BLUE, "item_frame");
        put(icons, "pin", GREEN, "armor_stand");
        put(icons, "wand", VIOLET, "blaze_rod");
        put(icons, "undo", AMBER, "feather");
        put(icons, "swap", AMBER, "lever");
        put(icons, "pause", AMBER, "yellow_concrete");
        put(icons, "up", GREEN, "hopper", "beacon");
        put(icons, "flag", GREEN, "lime_banner");
        put(icons, "flag", GRAY, "white_banner");
        put(icons, "text", VIOLET, "oak_sign");
        put(icons, "glow", AMBER, "glowstone_dust");
        put(icons, "dash", GRAY, "gunpowder");
        put(icons, "prompt", VIOLET, "command_block");
        put(icons, "door", GRAY, "oak_door");
        put(icons, "bolt", RED, "redstone_torch");
        put(icons, "y", GREEN, "slime_ball");
        put(icons, "z", BLUE, "lapis_lazuli");
        put(icons, "swap", AMBER, "recovery_compass");
        put(icons, "pin", VIOLET, "lead");
        put(icons, "eye", GREEN, "ender_eye", "filled_map");
        put(icons, "drop", BLUE, "blue_dye");
        put(icons, "frame", GRAY, "iron_bars");
        put(icons, "text", VIOLET, "ink_sac");
        put(icons, "pencil", VIOLET, "brush");
        put(icons, "bricks", AMBER, "bricks");
        put(icons, "face", BLUE, "light_blue_wool");
        return icons;
    }

    private static void put(Map<String, Icon> icons, String sign, int color, String... materials) {
        for (String material : materials) {
            icons.put(material, new Icon(sign, color));
        }
    }

    private static Map<String, String[]> signs() {
        Map<String, String[]> signs = new LinkedHashMap<>();
        sign(signs, "window", "##########|##########|#........#|#.##..##.#|#.##..##.#|#........#|#.##..##.#|#.##..##.#|#........#|##########");
        sign(signs, "coin", "...####...|..#....#..|.#..##..#.|#..#..#..#|#..#.....#|#..#.....#|#..#..#..#|.#..##..#.|..#....#..|...####...");
        sign(signs, "bars", "..........|.##....##.|####..####|##########|.########.|..######..|...####...|....##....|..........|##########");
        sign(signs, "pointer", "#.........|##........|###.......|####......|#####.....|######....|#######...|####......|#..##.....|....##....");
        sign(signs, "crystal", "....##....|...####...|..##..##..|.##....##.|##......##|###....###|.###..###.|..######..|...####...|....##....");
        sign(signs, "star", "....##....|....##....|...####...|##########|.########.|..######..|..######..|.###..###.|.##....##.|#........#");
        sign(signs, "box", "...####...|.########.|##########|#..####..#|##..##..##|####..####|#########.|#########.|.#######..|...###....");
        sign(signs, "pencil", ".......##.|......####|.....####.|....####..|...####...|..####....|.####.....|####......|###.......|#.........");
        sign(signs, "braces", "..##..##..|.##....##.|.##....##.|.##....##.|##......##|##......##|.##....##.|.##....##.|.##....##.|..##..##..");
        sign(signs, "gear", "....##....|.#.####.#.|.########.|..##..##..|###....###|###....###|..##..##..|.########.|.#.####.#.|....##....");
        sign(signs, "cube", "....##....|..##..##..|##......##|#.##..##.#|#...##...#|#...##...#|#...##...#|##..##..##|..#.##.#..|....##....");
        sign(signs, "reload", "...####.#.|..##..###.|.##...###.|##..#####.|##........|##......##|##......##|.##....##.|..##..##..|...####...");
        sign(signs, "search", "..####....|.##..##...|##....##..|##....##..|##....##..|.##..##...|..#####...|.....###..|......###.|.......##.");
        sign(signs, "list", "..........|##.#######|##.#######|..........|##.#######|##.#######|..........|##.#######|##.#######|..........");
        sign(signs, "back", "..........|....##....|...##.....|..##......|.#########|##########|..##......|...##.....|....##....|..........");
        sign(signs, "next", "..........|....##....|.....##...|......##..|#########.|##########|......##..|.....##...|....##....|..........");
        sign(signs, "cross", "##......##|###....###|.###..###.|..######..|...####...|...####...|..######..|.###..###.|###....###|##......##");
        sign(signs, "check", "..........|.........#|........##|.......###|##....###.|###..###..|.######...|..####....|...##.....|..........");
        sign(signs, "dash", "..........|..........|..........|..........|##########|##########|..........|..........|..........|..........");
        sign(signs, "frame", "##########|##########|##......##|##...##.##|##...##.##|##.#....##|##.###..##|##.#######|##########|##########");
        sign(signs, "pin", "...####...|..######..|.###..###.|.##....##.|.###..###.|..######..|...####...|....##....|....##....|..........");
        sign(signs, "wand", "#.....#...|.....###..|......#...|..#..##...|....###...|...###....|..###.....|.###......|###.......|##........");
        sign(signs, "undo", "...#......|..##......|.########.|#########.|.##....###|..#.....##|........##|.......###|..#######.|..######..");
        sign(signs, "swap", ".......#..|.......##.|#########.|##########|.......#..|..#.......|##########|.#########|.##.......|..#.......");
        sign(signs, "pause", "..........|.##....##.|.##....##.|.##....##.|.##....##.|.##....##.|.##....##.|.##....##.|.##....##.|..........");
        sign(signs, "up", "....##....|...####...|..######..|.########.|....##....|....##....|....##....|....##....|..........|##########");
        sign(signs, "flag", "##........|########..|##########|##########|########..|##........|##........|##........|##........|##........");
        sign(signs, "text", "##########|##########|....##....|....##....|....##....|....##....|....##....|....##....|....##....|...####...");
        sign(signs, "glow", "....##....|.#..##..#.|..#....#..|...####...|##.####.##|##.####.##|...####...|..#....#..|.#..##..#.|....##....");
        sign(signs, "prompt", "..........|##........|.##.......|..##......|...##.....|..##......|.##.......|##..######|....######|..........");
        sign(signs, "door", "..######..|..#....#..|..#....#..|..#....#..|..#..#.#..|..#....#..|..#....#..|..#....#..|..#....#..|##########");
        sign(signs, "bolt", ".....###..|....###...|...###....|..###.....|.########.|....###...|...###....|..###.....|..##......|..#.......");
        sign(signs, "info", "....##....|....##....|..........|...###....|....##....|....##....|....##....|....##....|...####...|..........");
        sign(signs, "clock", "...####...|.##....##.|#...##...#|#...##...#|#...##...#|#...####.#|#........#|#........#|.##....##.|...####...");
        sign(signs, "qr", "###...####|#.#...#..#|###.#.####|....#.....|..###.##..|.#..#..#.#|.....#....|###...#.#.|#.#.#..#..|###..#..##");
        sign(signs, "x", "##......##|###....###|.###..###.|..######..|...####...|...####...|..######..|.###..###.|###....###|##......##");
        sign(signs, "y", "##......##|###....###|.###..###.|..######..|...####...|....##....|....##....|....##....|....##....|....##....");
        sign(signs, "z", "##########|##########|.......###|......###.|.....###..|...###....|..###.....|.###......|##########|##########");
        sign(signs, "eye", "..........|..........|..######..|.##....##.|##..##..##|##..##..##|.##....##.|..######..|..........|..........");
        sign(signs, "drop", "....##....|....##....|...####...|..######..|.########.|##########|##########|##########|.########.|..######..");
        sign(signs, "bricks", "##########|....#.....|....#.....|##########|.#......#.|.#......#.|##########|....#.....|....#.....|##########");
        sign(signs, "face", "..........|.########.|.#......#.|.#.#..#.#.|.#......#.|.#......#.|.#.####.#.|.#......#.|.########.|..........");
        return signs;
    }

    private static void sign(Map<String, String[]> signs, String name, String rows) {
        signs.put(name, rows.split("\\|"));
    }
}
