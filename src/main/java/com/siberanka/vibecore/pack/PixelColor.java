package com.siberanka.vibecore.pack;

import java.util.OptionalInt;
import java.util.regex.Pattern;

/** {@code #RRGGBB} or {@code #RRGGBBAA} colours of generated pictures. */
public final class PixelColor {

    private static final Pattern HEX = Pattern.compile("#([0-9a-fA-F]{6})([0-9a-fA-F]{2})?");

    private PixelColor() {
    }

    /** The colour as ARGB, or empty when the text is not a colour. */
    public static OptionalInt parse(String text) {
        var match = text == null ? null : HEX.matcher(text);
        if (match == null || !match.matches()) {
            return OptionalInt.empty();
        }
        int alpha = match.group(2) == null ? 0xFF : Integer.parseInt(match.group(2), 16);
        return OptionalInt.of(alpha << 24 | Integer.parseInt(match.group(1), 16));
    }

    /** A colour between two ARGB colours; {@code position} runs from 0 (first) to 1 (second). */
    public static int mix(int first, int second, double position) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int from = first >>> shift & 0xFF;
            int to = second >>> shift & 0xFF;
            result |= (int) Math.round(from + (to - from) * position) << shift;
        }
        return result;
    }
}
