package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Operand;
import com.siberanka.vibecore.project.Identifier;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** A fixed panel with normalized coordinates and back-to-front element order. */
public record ScreenDefinition(Identifier id, double width, double height, double distance, Integer background,
                               String permission, String sneakHint, List<Element> elements) {

    public record Bounds(double x, double y, double width, double height) {
        public boolean contains(ScreenGeometry.Point point) {
            return point.u() >= x && point.u() <= x + width && point.v() >= y && point.v() <= y + height;
        }

        Bounds within(Bounds parent) {
            return new Bounds(parent.x + x * parent.width, parent.y + y * parent.height,
                    width * parent.width, height * parent.height);
        }
    }

    public record Element(String key, Bounds bounds, Condition visible, Condition enabled, Widget widget) {
    }

    public sealed interface Widget permits Button, Toggle, Slider, Progress, ScrollList, Modal {
    }

    public record Button(String text, String hoverText, List<Action> click) implements Widget {
        public Button {
            click = List.copyOf(click);
        }
    }

    public record Toggle(Identifier variable, String textOn, String textOff, String hoverOn, String hoverOff,
                         List<Action> onChange, Condition.Fact state) implements Widget {
        public Toggle(Identifier variable, String textOn, String textOff, String hoverOn, String hoverOff,
                      List<Action> onChange) {
            this(variable, textOn, textOff, hoverOn, hoverOff, onChange, null);
        }

        public Toggle {
            onChange = List.copyOf(onChange);
        }
    }

    public record Slider(Identifier variable, WidgetMath.Range range, double step, String text, String hoverText,
                         List<Action> onChange) implements Widget {
        public Slider {
            onChange = List.copyOf(onChange);
        }

        boolean hasCaption() {
            return !text.isEmpty() || !hoverText.isEmpty();
        }
    }

    public record Progress(Operand value, WidgetMath.Range range, String text) implements Widget {
    }

    public record ScrollList(int rowsVisible, double rowHeight, List<Entry> entries, boolean panelCatalog) implements Widget {
        public ScrollList(int rowsVisible, double rowHeight, List<Entry> entries) {
            this(rowsVisible, rowHeight, entries, false);
        }

        public ScrollList {
            entries = List.copyOf(entries);
        }
    }

    public record Entry(String key, Button button, Condition visible, Condition enabled) {
    }

    public record Modal(boolean dismissOutside, List<Element> elements) implements Widget {
        public Modal {
            elements = List.copyOf(elements);
        }
    }

    public ScreenDefinition {
        elements = List.copyOf(elements);
    }

    /** Active hit layer. Modal children already have panel-relative bounds. */
    List<Element> layer(Element modal) {
        return modal == null ? elements : ((Modal) modal.widget()).elements();
    }

    static boolean dismissesAt(Element modal, ScreenGeometry.Point point) {
        return modal != null && ((Modal) modal.widget()).dismissOutside()
                && (point == null || !modal.bounds().contains(point));
    }

    public Optional<Element> elementAt(ScreenGeometry.Point point, Predicate<Element> eligible) {
        return elementAt(point, null, eligible);
    }

    Optional<Element> elementAt(ScreenGeometry.Point point, Element modal, Predicate<Element> eligible) {
        if (modal != null && !modal.bounds().contains(point)) {
            return Optional.empty();
        }
        List<Element> layer = layer(modal);
        for (int index = layer.size() - 1; index >= 0; index--) {
            Element element = layer.get(index);
            if (!(element.widget() instanceof Modal || element.widget() instanceof Progress)
                    && element.bounds().contains(point) && eligible.test(element)) {
                return Optional.of(element);
            }
        }
        return Optional.empty();
    }
}
