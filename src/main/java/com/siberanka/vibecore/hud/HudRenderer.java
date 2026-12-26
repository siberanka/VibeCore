package com.siberanka.vibecore.hud;

import java.util.List;
import java.util.function.IntFunction;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;

/**
 * Turns elements into one line that advances nothing, so every element starts
 * from the middle of the screen whatever comes before it.
 */
public final class HudRenderer {

    /** A picture of the built pack: its character and the pixels it advances. */
    public record Sprite(Component component, int advance, int width) {
    }

    private final Function<String, Sprite> sprites;
    private final IntFunction<Component> space;
    private final net.kyori.adventure.text.TextComponent.Builder line = Component.text()
            .color(NamedTextColor.WHITE).shadowColor(ShadowColor.none());
    private boolean empty = true;

    public HudRenderer(Function<String, Sprite> sprites, IntFunction<Component> space) {
        this.sprites = sprites;
        this.space = space;
    }

    /** Halves of cells that are filled; anything above nothing shows at least one. */
    public static int halves(double value, double max, int segments) {
        if (!(max > 0) || !Double.isFinite(value) || value <= 0) {
            return 0;
        }
        return (int) Math.max(1, Math.min(segments * 2L, Math.round(value / max * segments * 2)));
    }

    /**
     * @param prefix glyph id of the element's cells without the variant
     */
    public void bar(HudElement.Bar bar, String prefix, int left, int halves) {
        List<Sprite> cells = java.util.Arrays.stream(HudArt.CELLS).map(cell -> sprites.apply(prefix + cell)).toList();
        if (cells.contains(null)) {
            return;
        }
        int step = HudArt.step(bar.style());
        move(left);
        int cursor = left;
        for (int position = 0; position < bar.segments(); position++) {
            int cell = bar.reverse() ? bar.segments() - 1 - position : position;
            Sprite sprite = cells.get(halves >= cell * 2 + 2 ? 0 : halves == cell * 2 + 1 ? 1 : 2);
            move(left + position * step - cursor);
            add(sprite.component());
            cursor = left + position * step + sprite.advance();
        }
        move(-cursor);
    }

    public void image(Sprite sprite, int left) {
        move(left);
        add(sprite.component());
        move(-(left + sprite.advance()));
    }

    public void text(HudText.Line text, int left) {
        move(left);
        add(text.component());
        move(-(left + text.width()));
    }

    private void move(int pixels) {
        if (pixels != 0) {
            line.append(space.apply(pixels));
        }
    }

    private void add(Component component) {
        line.append(component);
        empty = false;
    }

    /** Empty when nothing was drawn. */
    public java.util.Optional<Component> build() {
        return empty ? java.util.Optional.empty() : java.util.Optional.of(line.build());
    }
}
