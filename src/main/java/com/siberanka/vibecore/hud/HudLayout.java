package com.siberanka.vibecore.hud;

import com.siberanka.vibecore.project.Identifier;

/**
 * Where an element goes, shared by the pack (which bakes the height into the
 * font) and the server (which moves sideways with space characters).
 *
 * <p>The elements are the name of a boss bar of their own, so their origin is
 * the middle of the top of the screen. With the shader the height carries the
 * number of the anchor, {@link #BAND} per number, and the client moves the
 * element to that point of its real screen. Without it, the anchor is computed
 * from an assumed screen size.
 */
public final class HudLayout {

    /** GUI pixels between the encoded heights of two anchors; no screen is this tall. */
    public static final int BAND = 10_000;
    /** Where a bitmap with ascent 0 starts when it is the first boss bar name: text line 3, plus 7. */
    private static final int ORIGIN = 10;

    /** How a screen is assumed to look without the shader. */
    public record Screen(boolean shader, int width, int height) {
    }

    private HudLayout() {
    }

    /** Left edge of an element, in pixels from the middle of the screen (with the shader: from the anchor's). */
    public static int left(HudElement.Anchor anchor, int x, int width, Screen screen) {
        int aligned = x - (int) Math.round(anchor.horizontal() * width);
        return screen.shader() ? aligned
                : aligned + (int) Math.floor(anchor.horizontal() * screen.width()) - screen.width() / 2;
    }

    /** The bitmap ascent that puts the top of an element of this height where the settings say. */
    public static int ascent(HudElement.Anchor anchor, int y, int height, Screen screen) {
        int top = y - (int) Math.round(anchor.vertical() * height);
        if (screen.shader()) {
            return ORIGIN - (anchor.ordinal() + 1) * BAND - top;
        }
        int absolute = (int) Math.floor(anchor.vertical() * screen.height()) + top;
        // a bitmap cannot rise above its own height over the line
        return ORIGIN - Math.max(ORIGIN - height, absolute);
    }

    /** The pack id of one picture of an element. */
    public static String glyph(Identifier hud, String element, String variant) {
        return "hud." + hud.toString().replaceAll("[^a-z0-9_]", "_") + "." + element + "." + variant;
    }

    /** The font that writes text at an ascent. */
    public static String textFont(int ascent) {
        return "hud_text_" + (ascent < 0 ? "n" : "p") + Math.abs(ascent);
    }
}
