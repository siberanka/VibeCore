package com.siberanka.vibecore.cursor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.cursor.ScreenDefinition.Bounds;
import com.siberanka.vibecore.cursor.ScreenDefinition.Button;
import com.siberanka.vibecore.cursor.ScreenDefinition.Entry;
import com.siberanka.vibecore.cursor.ScreenDefinition.ScrollList;
import com.siberanka.vibecore.cursor.ScreenGeometry.Point;
import com.siberanka.vibecore.project.Identifier;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WidgetMathTest {
    @Test
    void slidesToNearestStopIncludingPartialEndpoint() {
        var range = new WidgetMath.Range(-2, 8);
        assertEquals(-2, range.at(-1, 3));
        assertEquals(1, range.at(0.16, 3));
        assertEquals(4, range.at(0.45, 3));
        assertEquals(7, range.at(0.92, 3));
        assertEquals(8, range.at(1.1, 3));
        assertEquals(8, range.nudge(7, 3, 1));
        assertEquals(7, range.nudge(8, 3, -1));
        assertEquals(8, range.nudge(8, 3, 1));
        assertEquals(-2, range.nudge(-2, 3, -1));
        assertEquals(0.5, range.fraction(3));
        assertEquals(1, range.fraction(80));
    }

    @Test
    void scrollDirectionUsesShortestCircularDisplacement() {
        assertEquals(1, WidgetMath.wheelDirection(8, 0));
        assertEquals(-1, WidgetMath.wheelDirection(0, 8));
        assertEquals(1, WidgetMath.wheelDirection(4, 5));
        assertEquals(-1, WidgetMath.wheelDirection(4, 2));
        assertEquals(1, WidgetMath.wheelDirection(7, 2));
        assertEquals(0, WidgetMath.wheelDirection(5, 5));
    }

    @Test
    void viewportClampsAndHitTestClipsRowsAndIndicator() {
        List<Entry> entries = List.of(entry("a"), entry("b"), entry("c"), entry("d"));
        var list = new ScrollList(2, 0.125, entries);
        var bounds = new Bounds(0.125, 0.25, 0.5, 0.375);
        assertEquals(entries.subList(0, 2), WidgetMath.viewport(entries, -1, 2));
        assertEquals(entries.subList(2, 4), WidgetMath.viewport(entries, 20, 2));
        assertEquals(List.of(), WidgetMath.viewport(List.of(), 20, 2));
        var shown = WidgetMath.viewport(entries, 1, 2);
        assertEquals("b", shown.get(WidgetMath.rowAt(bounds, list, new Point(0.25, 0.25), 2).orElseThrow()).key());
        assertEquals("c", shown.get(WidgetMath.rowAt(bounds, list, new Point(0.25, 0.375), 2).orElseThrow()).key());
        assertTrue(WidgetMath.rowAt(bounds, list, new Point(0.25, 0.375), 1).isEmpty());
        assertTrue(WidgetMath.rowAt(bounds, list, new Point(0.25, 0.50), 2).isEmpty());
        assertTrue(WidgetMath.rowAt(bounds, list, new Point(0.60, 0.30), 2).isEmpty());
        assertTrue(WidgetMath.rowAt(bounds, list, new Point(0.25, 0.20), 2).isEmpty());
    }

    @Test
    void routesOnlyToActiveModalAndSkipsDisplayOnlyElements() {
        var full = Map.of("x", 0, "y", 0, "width", 1, "height", 1);
        var screen = ScreenParser.parse(new Identifier("vibecore", "test"), Map.of(
                "schema-version", 1, "width", 2, "height", 2, "distance", 2, "elements", List.of(
                        with(full, Map.of("key", "base", "text", "base")),
                        with(full, Map.of("key", "meter", "type", "progress", "min", 0, "max", 1, "value", 0)),
                        Map.of("key", "popup", "type", "modal", "x", 0.25, "y", 0.25, "width", 0.5, "height", 0.5,
                                "dismiss-outside", true, "elements", List.of(
                                        with(full, Map.of("key", "inside", "text", "inside"))))))).orThrow();
        var modal = screen.elements().getLast();
        var center = new Point(0.5, 0.5);
        var outside = new Point(0.2, 0.5);
        assertEquals("base", screen.elementAt(center, element -> true).orElseThrow().key());
        assertEquals("inside", screen.elementAt(center, modal, element -> true).orElseThrow().key());
        assertTrue(screen.elementAt(center, modal, element -> false).isEmpty());
        assertTrue(screen.elementAt(outside, modal, element -> true).isEmpty());
        assertTrue(ScreenDefinition.dismissesAt(modal, outside));
        assertTrue(ScreenDefinition.dismissesAt(modal, null));
        assertFalse(ScreenDefinition.dismissesAt(modal, center));
        assertFalse(ScreenDefinition.dismissesAt(null, outside));
    }

    private static Map<String, Object> with(Map<String, ?> bounds, Map<String, ?> fields) {
        var result = new java.util.HashMap<String, Object>(bounds);
        result.putAll(fields);
        return result;
    }

    @Test
    void theWholeEndCellsOfASliderSelectItsEnds() {
        var range = new WidgetMath.Range(0, 20);
        for (double position : new double[] {11.0 / 12, 0.95, 0.975, 0.985, 1}) {
            assertEquals(20, range.at(WidgetMath.sliderFraction(position, 12), 1), "position " + position);
            assertEquals(0, range.at(WidgetMath.sliderFraction(1 - position, 12), 1), "position " + (1 - position));
        }
        assertEquals(10, range.at(WidgetMath.sliderFraction(0.5, 12), 1));
        assertEquals(19, range.at(WidgetMath.sliderFraction(0.875, 12), 1));
    }

    @Test
    void clickingASliderCellLeavesTheKnobOnThatCell() {
        for (int cell = 0; cell < 12; cell++) {
            assertEquals(cell, Math.round(WidgetMath.sliderFraction((cell + 0.5) / 12, 12) * 11), "cell " + cell);
        }
    }

    private static Entry entry(String key) {
        return new Entry(key, new Button(key, key, List.of()), null, null);
    }
}
