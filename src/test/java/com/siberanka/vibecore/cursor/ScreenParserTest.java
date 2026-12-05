package com.siberanka.vibecore.cursor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableDefinition;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ScreenParserTest {
    private static final Identifier ID = new Identifier("vibecore", "test");

    @Test
    void validatesBundledAdminScreen() {
        var resource = ScreenParserTest.class.getResourceAsStream("/screens/admin.yml");
        var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                new java.io.InputStreamReader(resource, java.nio.charset.StandardCharsets.UTF_8));
        var parsed = ScreenParser.parse(ID, com.siberanka.vibecore.core.config.CoreStateLoader.toMap(yaml));
        assertTrue(parsed.isAccepted(), () -> parsed.problems().toString());
    }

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

    @Test
    void validatesWidgetTypesBindingsRangesAndEffectTargetsWithPaths() {
        var flag = VariableDefinition.read(Map.of("key", "flag", "type", "boolean", "scope", "session")).orThrow();
        var refs = new ScreenParser.References(Map.of(flag.key(), flag), Set.of(), key -> true, Set.of());
        var invalid = ScreenParser.parse(ID, screen(List.of(
                widget("unknown", "bogus", Map.of()),
                widget("toggle", "toggle", Map.of("text-on", "On", "text-off", "Off")),
                widget("slider", "slider", Map.of("var", "flag", "min", 0, "max", 10, "step", 0.001,
                        "on-change", List.of(Map.of("emit", Map.of("type", "modal", "open", "missing"))))),
                widget("progress", "progress", Map.of("min", 2, "max", 1, "value", Map.of("data", "name"))),
                widget("list", "list", Map.of("rows-visible", 3, "row-height", 0.2, "entries", List.of(
                        Map.of("key", "slider", "text", "Duplicate", "click", List.of(
                                Map.of("emit", Map.of("type", "scroll", "list", "progress", "by", 2))))))),
                widget("modal", "modal", Map.of("elements", List.of(
                        widget("child", "slider", Map.of("min", 0, "max", 1, "step", Double.NaN, "var", "missing")),
                        widget("nested", "modal", Map.of("elements", List.of()))))))), refs);
        Set<String> findings = invalid.problems().stream().map(problem -> problem.path() + ":" + problem.code())
                .collect(Collectors.toSet());
        assertTrue(findings.containsAll(Set.of(
                "elements[0].type:unknown-type",
                "elements[1].var:missing",
                "elements[2].var:type",
                "elements[2].step:range",
                "elements[2].on-change[0].emit.open:unknown-modal",
                "elements[3].value.data:type",
                "elements[3].max:range",
                "elements[4].row-height:bounds",
                "elements[4].entries[0].key:duplicate",
                "elements[4].entries[0].click[0].emit.list:unknown-list",
                "elements[4].entries[0].click[0].emit.by:range",
                "elements[5].elements[0].step:type",
                "elements[5].elements[0].var:unknown-variable",
                "elements[5].elements[1].type:depth-limit")), findings.toString());
    }

    @Test
    void rejectsTooManyEntriesAndTooManyDisplays() {
        var entries = IntStream.rangeClosed(0, 200)
                .mapToObj(i -> Map.of("key", "entry-" + i, "text", "Row")).toList();
        var lists = IntStream.range(0, 12).mapToObj(i -> widget("list-" + i, "list",
                Map.of("rows-visible", 10, "row-height", 0.05, "entries", i == 0 ? entries : List.of()))).toList();
        var rejected = ScreenParser.parse(ID, screen(lists));
        assertEquals(Set.of("size-limit", "display-limit"),
                rejected.problems().stream().map(Problem::code).collect(Collectors.toSet()));
    }

    private static Map<String, Object> widget(String key, String type, Map<String, ?> settings) {
        var fields = new HashMap<>(element(key));
        fields.remove("text");
        fields.put("type", type);
        fields.putAll(settings);
        return fields;
    }

    private static Map<String, Object> screen(List<?> elements) {
        return Map.of("schema-version", 1, "width", 2, "height", 1, "distance", 2, "elements", elements);
    }

    private static Map<String, Object> element(String key) {
        return Map.of("key", key, "x", 0.1, "y", 0.1, "width", 0.5, "height", 0.5, "text", key);
    }
}
