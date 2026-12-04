package com.siberanka.vibecore.cursor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.project.Identifier;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ScreenParserTest {
    private static final Identifier ID = new Identifier("vibecore", "test");

    @Test
    void allowsOverlapAndSelectsTheLastEligibleElement() {
        var screen = ScreenParser.parse(ID, screen(List.of(element("back"), element("middle"), element("front"))))
                .orThrow();
        var point = new ScreenGeometry.Point(0.2, 0.2);
        assertEquals("front", screen.elementAt(point, element -> true).orElseThrow().key());
        assertEquals("middle", screen.elementAt(point, element -> !element.key().equals("front")).orElseThrow().key());
        assertTrue(screen.elementAt(point, element -> false).isEmpty());
        assertTrue(screen.elementAt(new ScreenGeometry.Point(0.8, 0.8), element -> true).isEmpty());
    }

    @Test
    void reportsPanelAndElementBoundsAndMissingFieldsTogether() {
        Map<String, Object> invalid = Map.of("schema-version", 2, "distance", 6, "height", 0.1,
                "elements", List.of(Map.of("key", "bad", "x", 0.9, "y", -0.1, "width", 0.2, "height", 0)));
        var parsed = ScreenParser.parse(ID, invalid);
        assertFalse(parsed.isAccepted());
        Set<String> paths = parsed.problems().stream().map(Problem::path).collect(Collectors.toSet());
        assertTrue(paths.containsAll(Set.of("schema-version", "distance", "width", "height",
                "elements[0].width", "elements[0].y", "elements[0].height", "elements[0].text")), paths.toString());
    }

    @Test
    void rejectsTooManyElementsAndDuplicateKeys() {
        var exactly = IntStream.range(0, ScreenParser.MAX_ELEMENTS).mapToObj(i -> element("item-" + i)).toList();
        assertTrue(ScreenParser.parse(ID, screen(exactly)).isAccepted());
        var oversized = IntStream.rangeClosed(0, ScreenParser.MAX_ELEMENTS)
                .mapToObj(i -> element("item-" + i % ScreenParser.MAX_ELEMENTS)).toList();
        var parsed = ScreenParser.parse(ID, screen(oversized));
        assertEquals(Set.of("duplicate", "size-limit"),
                parsed.problems().stream().map(Problem::code).collect(Collectors.toSet()));
    }

    @Test
    void validatesBothConditionsAndNestedEffects() {
        var broken = new java.util.HashMap<>(element("broken"));
        broken.put("visible", Map.of("unknown", true));
        broken.put("enabled", true);
        broken.put("click", List.of(Map.of("if", Map.of("condition", Map.of("has-permission", "test.use"),
                "then", List.of(Map.of("emit", Map.of("type", "input", "var", "nick", "prompt", "Name")))))));
        var parsed = ScreenParser.parse(ID, screen(List.of(broken)));
        assertFalse(parsed.isAccepted());
        assertTrue(parsed.problems().stream().anyMatch(problem -> problem.path().startsWith("elements[0].visible")));
        assertTrue(parsed.problems().stream().anyMatch(problem -> problem.path().equals("elements[0].enabled")));
        assertTrue(parsed.problems().stream().anyMatch(problem -> problem.code().equals("unknown-effect")));
    }

    private static Map<String, Object> screen(List<?> elements) {
        return Map.of("schema-version", 1, "width", 2, "height", 1, "distance", 2, "elements", elements);
    }

    private static Map<String, Object> element(String key) {
        return Map.of("key", key, "x", 0.1, "y", 0.1, "width", 0.5, "height", 0.5, "text", key);
    }
}
