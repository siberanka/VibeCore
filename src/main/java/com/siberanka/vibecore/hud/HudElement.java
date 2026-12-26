package com.siberanka.vibecore.hud;

import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Operand;
import java.util.Locale;

/**
 * One freely placed part of a HUD: a bar, a line of text or a picture, pinned
 * to a point of the screen. {@code x} and {@code y} are GUI pixels from the
 * anchor, positive to the right and downwards; the element lines up with the
 * anchor, so a right anchored element ends at it and a bottom one sits on it.
 *
 * @param when      shown only while this holds; may be null
 * @param hidden    starts hidden until a command or menu effect shows it
 * @param bar       set for {@link Kind#BAR}
 * @param text      set for {@link Kind#TEXT}
 * @param image     file name below {@code assets/images/}, set for {@link Kind#IMAGE}
 * @param frames    pictures stacked in the image, one below the other
 * @param height    height of one picture on screen, or 0 for its own
 * @param animation may be null
 */
public record HudElement(String name, Kind kind, Anchor anchor, int x, int y, Condition when, boolean hidden,
                         Bar bar, String text, String image, int frames, int height, Animation animation) {

    public static final int MAX_ELEMENTS = 24;
    public static final int MAX_OFFSET = 400;

    public enum Kind { BAR, TEXT, IMAGE }

    /** The nine points of the screen; the order gives the number the shader reads. */
    public enum Anchor {
        TOP_LEFT, TOP, TOP_RIGHT, LEFT, CENTER, RIGHT, BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT;

        public String key() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }

        /** 0 at the left edge, 0.5 in the middle, 1 at the right edge. */
        public double horizontal() {
            return ordinal() % 3 * 0.5;
        }

        public double vertical() {
            return ordinal() / 3 * 0.5;
        }

        public static Anchor of(String key) {
            for (Anchor anchor : values()) {
                if (anchor.key().equals(key)) {
                    return anchor;
                }
            }
            return null;
        }
    }

    public enum Source { HEALTH, FOOD, ARMOR, AIR, XP, CUSTOM }

    public enum Style { ICONS, SEGMENTS, SMOOTH }

    /**
     * @param value     amount shown, divided by {@code max}
     * @param reverse   fills from the right
     * @param hideFull  left out while full, as the vanilla air bubbles are
     * @param creative  also shown in creative and spectator mode
     */
    public record Bar(Source source, Operand value, Operand max, Style style, int segments, int fill, int empty,
                      int border, boolean reverse, boolean hideFull, boolean creative) {
    }

    public enum Motion { FRAMES, BLINK, SWAY }

    /**
     * @param period   ticks per picture, per blink half or per sway cycle
     * @param distance pixels of a sway
     * @param play     whether it runs before anyone pauses or starts it
     */
    public record Animation(Motion motion, int period, int distance, boolean play) {
    }
}
