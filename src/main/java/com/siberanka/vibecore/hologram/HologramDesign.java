package com.siberanka.vibecore.hologram;

import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.project.Identifier;
import java.util.List;
import java.util.Objects;

/**
 * What a hologram shows, independent of where it is placed. One design can
 * be placed many times; changing the design changes every placement.
 */
public record HologramDesign(Identifier id, List<Slide> slides, Billboard billboard, double viewRange,
                             float scale, boolean shadow, Integer background, Condition visible,
                             Animation animation) {

    public HologramDesign(Identifier id, List<Slide> slides, Billboard billboard, double viewRange, float scale,
                          boolean shadow, Integer background, Condition visible) {
        this(id, slides, billboard, viewRange, scale, shadow, background, visible, null);
    }

    public sealed interface Line permits Text, Item, Block, Head, Picture, Face {}

    public record Text(String value) implements Line {}

    /** @param display how the item model is posed, an item display transform such as GUI or FIXED */
    public record Item(String material, Integer customModelData, org.bukkit.NamespacedKey model,
                       float scale, float spin, String display) implements Line {
        public Item(String material, Integer customModelData, org.bukkit.NamespacedKey model, float scale,
                    float spin) {
            this(material, customModelData, model, scale, spin, "NONE");
        }
    }

    public record Block(String data, float scale) implements Line {}

    /** A player head item: {@code viewer}, a player UUID or a texture value. */
    public record Head(String source, float scale, float spin) implements Line {}

    /**
     * A picture of the pack: an image or a QR code, one character per frame.
     *
     * @param glyphs glyph ids, one per frame
     * @param millis how long each frame is shown
     * @param width  font pixels; {@code height} likewise
     * @param alt    shown to a viewer without the pack
     */
    public record Picture(List<String> glyphs, List<Integer> millis, int width, int height, float scale,
                          String alt) implements Line {
        public Picture {
            glyphs = List.copyOf(glyphs);
            millis = List.copyOf(millis);
        }

        public long cycleMillis() {
            return millis.stream().mapToLong(Integer::longValue).sum();
        }

        /** The frame shown at {@code now} milliseconds of an endless cycle, so all viewers see the same one. */
        public int frameAt(long now) {
            long position = Math.floorMod(now, cycleMillis());
            for (int frame = 0; frame < millis.size(); frame++) {
                if (position < millis.get(frame)) {
                    return frame;
                }
                position -= millis.get(frame);
            }
            return millis.size() - 1;
        }
    }

    /**
     * The 8x8 face of a skin, drawn as coloured cells.
     *
     * @param source {@code viewer}, a player UUID, a texture value or {@code file:<skin.png>}
     * @param hat    also the outer layer of the skin
     */
    public record Face(String source, boolean hat, float scale) implements Line {}

    /** Which point of an element sits on its offset and is the centre of its rotation. */
    public enum Anchor {
        CENTER(0, 0), TOP(0, 1), BOTTOM(0, -1), LEFT(-1, 0), RIGHT(1, 0),
        TOP_LEFT(-1, 1), TOP_RIGHT(1, 1), BOTTOM_LEFT(-1, -1), BOTTOM_RIGHT(1, -1);

        private final int horizontal;
        private final int vertical;

        Anchor(int horizontal, int vertical) {
            this.horizontal = horizontal;
            this.vertical = vertical;
        }

        /** -1 left, 0 middle, 1 right. */
        public int horizontal() {
            return horizontal;
        }

        /** -1 bottom, 0 middle, 1 top. */
        public int vertical() {
            return vertical;
        }
    }

    /**
     * One element of a canvas.
     *
     * @param x     offset from the hologram in blocks: right, up and towards the viewer
     * @param yaw   degrees, applied around the anchor
     * @param layer draws an element this many small steps in front
     */
    public record Element(Line content, float x, float y, float z, Anchor anchor, float yaw, float pitch,
                          float roll, float scale, Billboard billboard, int layer) {}

    /** One page, shown for {@code millis} before the next: stacked lines, or a canvas of elements. */
    public record Slide(List<Line> lines, List<Element> elements, long millis) {
        public Slide {
            lines = List.copyOf(lines);
            elements = List.copyOf(elements);
        }

        public Slide(List<Line> lines, long millis) {
            this(lines, List.of(), millis);
        }
    }

    /** How the hologram turns towards the viewer. */
    public enum Billboard {
        CENTER, VERTICAL, HORIZONTAL, FIXED
    }

    public HologramDesign {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(billboard, "billboard");
        slides = List.copyOf(slides);
        if (slides.isEmpty()) {
            throw new IllegalArgumentException("a design needs at least one slide");
        }
    }

    public long cycleMillis() {
        return slides.stream().mapToLong(Slide::millis).sum();
    }

    /** The slide shown at {@code millis} into the endless cycle. */
    public Slide slideAt(long millis) {
        long cycle = cycleMillis();
        long position = cycle == 0 ? 0 : Math.floorMod(millis, cycle);
        for (Slide slide : slides) {
            if (position < slide.millis()) {
                return slide;
            }
            position -= slide.millis();
        }
        return slides.getLast();
    }
}
