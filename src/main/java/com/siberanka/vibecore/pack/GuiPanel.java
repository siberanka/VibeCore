package com.siberanka.vibecore.pack;

import java.awt.image.BufferedImage;

/**
 * Draws an inventory background for a chest screen of a given number of rows,
 * with a frame around every slot, so a custom look needs no image file.
 */
public final class GuiPanel {

    public static final int WIDTH = 176;
    static final int LABEL_PLATE = 0xFF8B93A1;

    /** Panel colours as ARGB. */
    public record Theme(int fill, int border, int slot, int slotShade) {
        public static final Theme DARK = new Theme(0xFF1E232B, 0xFF5B6675, 0xFF12151A, 0xFF07090C);
        public static final Theme LIGHT = new Theme(0xFFC6C6C6, 0xFF373737, 0xFF8B8B8B, 0xFF555555);

        /** Whether the client's dark grey text would be hard to read on the fill. */
        public boolean dark() {
            return 299 * (fill >> 16 & 0xFF) + 587 * (fill >> 8 & 0xFF) + 114 * (fill & 0xFF) < 128_000;
        }
    }

    private GuiPanel() {
    }

    /** Height of a chest screen with {@code rows} rows, including the player inventory. */
    public static int height(int rows) {
        return 114 + rows * 18;
    }

    public static BufferedImage draw(int rows, Theme theme) {
        int height = height(rows);
        BufferedImage image = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int edge = Math.min(Math.min(x, WIDTH - 1 - x), Math.min(y, height - 1 - y));
                boolean corner = Math.min(x, WIDTH - 1 - x) + Math.min(y, height - 1 - y) < 3;
                if (!corner) {
                    image.setRGB(x, y, edge < 2 ? theme.border() : theme.fill());
                }
            }
        }
        for (int row = 0; row < rows; row++) {
            slots(image, 17 + row * 18, theme);
        }
        for (int row = 0; row < 3; row++) {
            slots(image, rows * 18 + 31 + row * 18, theme);
        }
        slots(image, rows * 18 + 89, theme);
        if (theme.dark()) {
            // the client writes "Inventory" here in dark grey, which no server can change: give it a light plate
            for (int y = rows * 18 + 19; y < rows * 18 + 30; y++) {
                for (int x = 7; x < 7 + 9 * 18; x++) {
                    image.setRGB(x, y, LABEL_PLATE);
                }
            }
        }
        return image;
    }

    private static void slots(BufferedImage image, int top, Theme theme) {
        for (int column = 0; column < 9; column++) {
            int left = 7 + column * 18;
            for (int y = 0; y < 18; y++) {
                for (int x = 0; x < 18; x++) {
                    boolean shaded = x == 0 || y == 0;
                    boolean lit = x == 17 || y == 17;
                    image.setRGB(left + x, top + y, shaded ? theme.slotShade() : lit ? theme.border() : theme.slot());
                }
            }
        }
    }
}
