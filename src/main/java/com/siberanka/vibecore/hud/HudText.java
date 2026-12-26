package com.siberanka.vibecore.hud;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/**
 * Text of an element, written in a copy of the vanilla font at its own height.
 * The copy holds printable ASCII and the Turkish letters; anything else
 * becomes {@code ?}. Widths are those of the vanilla pictures, so the server
 * can align the line and move back to where it started.
 */
public final class HudText {

    /** Advance of the characters from {@code !} to {@code ~}. */
    private static final String ASCII = "24666624446262666666666662256567666666664666666"
            + "66666666666464663666665662653666666646666664247";
    private static final String EXTRA = "ÇÖÜçöüĞğİıŞş";
    private static final int[] EXTRA_ADVANCE = {6, 6, 6, 6, 6, 6, 6, 6, 4, 2, 6, 6};
    public static final int MAX_CHARACTERS = 128;

    /** A line ready to send and the pixels it advances. */
    public record Line(Component component, int width) {
    }

    private HudText() {
    }

    public static int advance(int character) {
        if (character == ' ') {
            return 4;
        }
        if (character > ' ' && character < 127) {
            return ASCII.charAt(character - '!') - '0';
        }
        int extra = EXTRA.indexOf(character);
        return extra < 0 ? 0 : EXTRA_ADVANCE[extra];
    }

    /** Keeps the colours and decorations of a rendered component and drops everything else. */
    public static Line line(Component rendered, Key font) {
        List<Component> runs = new ArrayList<>();
        int[] width = {0, 0};
        walk(rendered, Style.empty(), font, runs, width);
        return new Line(Component.textOfChildren(runs.toArray(Component[]::new)), width[0]);
    }

    /** The vanilla drop shadow, which the line around the elements switches off for pictures. */
    private static ShadowColor shadow(TextColor color) {
        TextColor base = color == null ? NamedTextColor.WHITE : color;
        return ShadowColor.shadowColor(base.red() / 4, base.green() / 4, base.blue() / 4, 255);
    }

    private static void walk(Component component, Style inherited, Key font, List<Component> runs, int[] width) {
        Style style = inherited.merge(component.style());
        if (component instanceof TextComponent text && !text.content().isEmpty()) {
            boolean bold = style.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE;
            StringBuilder kept = new StringBuilder();
            text.content().codePoints().forEach(character -> {
                if (width[1] >= MAX_CHARACTERS) {
                    return;
                }
                int usable = advance(character) > 0 ? character : '?';
                kept.appendCodePoint(usable);
                width[0] += advance(usable) + (bold ? 1 : 0);
                width[1]++;
            });
            runs.add(Component.text(kept.toString()).style(
                    Style.style().color(style.color()).decorations(style.decorations()).font(font)
                            .shadowColor(shadow(style.color())).build()));
        }
        component.children().forEach(child -> walk(child, style, font, runs, width));
    }
}
