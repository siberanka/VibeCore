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

    /**
     * One row; a cell less than half opaque is left empty. The font is set once and cells of one colour share a
     * component, which keeps the text small on the wire.
     */
    public static Component row(int[] cells, int width, int y, GlyphIndex glyphs) {
        String pixel = glyphs.characters(PackSource.PIXEL).orElse("#") + glyphs.shift(-1);
        String gap = glyphs.shift(10);
        TextComponent.Builder out = Component.text().font(GlyphIndex.FONT)
                .decoration(TextDecoration.ITALIC, false);
        for (int x = 0; x < width; ) {
            int color = cells[y * width + x];
            boolean empty = color >>> 24 < 128;
            StringBuilder run = new StringBuilder();
            for (; x < width && (empty ? cells[y * width + x] >>> 24 < 128
                    : cells[y * width + x] == color); x++) {
                run.append(empty ? gap : pixel);
            }
            out.append(empty ? Component.text(run.toString())
                    : Component.text(run.toString(), TextColor.color(color & 0xFFFFFF)));
        }
        return out.build();
    }

    /**
     * Two rows of 5 font pixel cells in one line of item lore, {@code y} and the one below it. Lore lines are
     * 10 pixels apart, so half-size cells keep a preview small enough for a tooltip.
     */
    public static Component halfRows(int[] cells, int width, int y, GlyphIndex glyphs) {
        String top = glyphs.characters(PackSource.HALF_TOP).orElse("\u2580");
        String bottom = glyphs.characters(PackSource.HALF_BOTTOM).orElse("\u2584");
        String back = glyphs.shift(-6);
        String joint = glyphs.shift(-1);
        TextComponent.Builder out = Component.text().font(GlyphIndex.FONT)
                .decoration(TextDecoration.ITALIC, false);
        for (int x = 0; x < width; x++) {
            int upper = cells[y * width + x];
            int lower = (y + 1) * width + x < cells.length ? cells[(y + 1) * width + x] : 0;
            out.append(half(upper, top, glyphs));
            out.append(Component.text(back));
            out.append(half(lower, bottom, glyphs));
            out.append(Component.text(joint));
        }
        return out.build();
    }

    private static Component half(int color, String square, GlyphIndex glyphs) {
        return color >>> 24 < 128 ? Component.text(glyphs.shift(6))
                : Component.text(square, TextColor.color(color & 0xFFFFFF));
    }
}
