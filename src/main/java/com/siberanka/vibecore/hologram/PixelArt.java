package com.siberanka.vibecore.hologram;

import com.siberanka.vibecore.pack.GlyphIndex;
import com.siberanka.vibecore.pack.PackSource;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/** Pixel art from coloured pixel characters, 10 font pixels per cell, for text displays and item lore. */
public final class PixelArt {

    private PixelArt() {
    }

    /** One component with a line break between rows; needs the pack's pixel character. */
    public static Component rows(int[] cells, int width, GlyphIndex glyphs) {
        TextComponent.Builder out = Component.text();
        for (int y = 0; y < cells.length / width; y++) {
            if (y > 0) {
                out.append(Component.newline());
            }
            out.append(row(cells, width, y, glyphs));
        }
        return out.build();
    }

    /** One row; a cell less than half opaque is left empty. */
    public static Component row(int[] cells, int width, int y, GlyphIndex glyphs) {
        Component pixel = glyphs.component(PackSource.PIXEL).orElse(Component.text("#"));
        Component joint = glyphs.space(-1);
        Component gap = glyphs.space(10);
        TextComponent.Builder out = Component.text().decoration(TextDecoration.ITALIC, false);
        for (int x = 0; x < width; x++) {
            int color = cells[y * width + x];
            out.append(color >>> 24 < 128 ? gap
                    : Component.textOfChildren(pixel.color(TextColor.color(color & 0xFFFFFF)), joint));
        }
        return out.build();
    }
}
