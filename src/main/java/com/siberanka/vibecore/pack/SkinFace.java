package com.siberanka.vibecore.pack;

import java.awt.image.BufferedImage;

/** The 8x8 face of a player skin. */
public final class SkinFace {

    private SkinFace() {
    }

    /**
     * @param hat lays the outer head layer over the face
     * @return 64 ARGB cells row by row, or null when the picture is not a skin (64x64 or the old 64x32)
     */
    public static int[] cells(BufferedImage skin, boolean hat) {
        if (skin.getWidth() != 64 || skin.getHeight() != 64 && skin.getHeight() != 32) {
            return null;
        }
        int[] cells = new int[64];
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                // the base layer of the head is always drawn opaque by the client
                int color = skin.getRGB(8 + x, 8 + y) | 0xFF000000;
                int outer = skin.getRGB(40 + x, 8 + y);
                if (hat && outer >>> 24 >= 128) {
                    color = outer | 0xFF000000;
                }
                cells[y * 8 + x] = color;
            }
        }
        return cells;
    }
}
