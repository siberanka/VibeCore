package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.cursor.ScreenDefinition.Bounds;
import com.siberanka.vibecore.cursor.ScreenDefinition.Entry;
import com.siberanka.vibecore.cursor.ScreenDefinition.ScrollList;
import java.util.List;
import java.util.OptionalInt;

/** Pure slider, hotbar and viewport calculations. */
public final class WidgetMath {
    private static final double ROW_WIDTH = 0.82;

    private WidgetMath() {
    }

    public record Range(double min, double max) {
        public double fraction(double value) {
            return (Math.clamp(value, min, max) - min) / (max - min);
        }

        public double at(double fraction, double step) {
            double span = max - min;
            double offset = Math.clamp(fraction, 0, 1) * span;
            double lower = Math.floor(offset / step) * step;
            double upper = Math.min(span, lower + step);
            return Math.clamp(min + (offset - lower < upper - offset ? lower : upper), min, max);
        }

        public double nudge(double value, double step, int direction) {
            double span = max - min;
            double offset = Math.clamp(value, min, max) - min;
            double snapped = at(offset / span, step) - min;
            // The endpoint is a stop even when the final interval is shorter than step.
            double index = snapped >= span
                    ? Math.ceil(Math.nextDown(span / step)) : Math.rint(snapped / step);
            return Math.clamp(min + Math.clamp(index + direction, 0, 1001) * step, min, max);
        }
    }

    /**
     * Turns a click position along a slider (0 to 1 of its width) into a fraction of its range. The track is drawn
     * as {@code cells} equal cells with the knob on one of them; the whole first and last cell select the minimum
     * and maximum, and a click on any cell leaves the knob on that cell.
     */
    static double sliderFraction(double position, int cells) {
        double edge = 1.0 / cells;
        return Math.clamp((position - edge) / (1 - 2 * edge), 0, 1);
    }

    static int wheelDirection(int previous, int next) {
        return Integer.signum(Math.floorMod(next - previous + 4, 9) - 4);
    }

    static int offset(int requested, int size, int rows) {
        return Math.clamp(requested, 0, Math.max(0, size - rows));
    }

    static List<Entry> viewport(List<Entry> visible, int offset, int rows) {
        int start = offset(offset, visible.size(), rows);
        return visible.subList(start, Math.min(visible.size(), start + rows));
    }

    static Bounds rowBounds(Bounds list, ScrollList widget, int row) {
        return new Bounds(list.x(), list.y() + widget.rowHeight() * row, list.width() * ROW_WIDTH,
                widget.rowHeight());
    }

    static OptionalInt rowAt(Bounds list, ScrollList widget, ScreenGeometry.Point point, int shown) {
        if (!list.contains(point) || point.u() >= list.x() + list.width() * ROW_WIDTH) {
            return OptionalInt.empty();
        }
        for (int row = 0; row < shown; row++) {
            Bounds bounds = rowBounds(list, widget, row);
            if (point.v() < bounds.y() + bounds.height()) {
                return OptionalInt.of(row);
            }
        }
        return OptionalInt.empty();
    }
}
