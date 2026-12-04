package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.project.Identifier;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A cursor screen: a panel of {@code width} by {@code height} blocks at
 * {@code distance} blocks in front of the player, with elements placed in
 * normalized coordinates. Later elements are drawn above earlier ones and
 * win the hit test.
 */
public record ScreenDefinition(Identifier id, double width, double height, double distance, Integer background,
                               String permission, String sneakHint, List<Element> elements) {

    /** A rectangle with text and an optional click chain. */
    public record Element(String key, double x, double y, double width, double height, String text,
                          String hoverText, Condition visible, Condition enabled, List<Action> click) {
        public Element {
            Objects.requireNonNull(key, "key");
            click = List.copyOf(click);
        }

        public boolean contains(ScreenGeometry.Point point) {
            return point.u() >= x && point.u() <= x + width && point.v() >= y && point.v() <= y + height;
        }
    }

    public ScreenDefinition {
        Objects.requireNonNull(id, "id");
        elements = List.copyOf(elements);
    }

    /** The topmost element under a point among those accepted by {@code shown}. */
    public Optional<Element> elementAt(ScreenGeometry.Point point, java.util.function.Predicate<Element> shown) {
        for (int index = elements.size() - 1; index >= 0; index--) {
            Element element = elements.get(index);
            if (element.contains(point) && shown.test(element)) {
                return Optional.of(element);
            }
        }
        return Optional.empty();
    }
}
