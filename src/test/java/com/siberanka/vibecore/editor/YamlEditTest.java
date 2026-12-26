package com.siberanka.vibecore.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class YamlEditTest {

    private static final String MENU = """
            # keep me
            schema-version: 1
            items:
              one:
                slot: 0
                material: stone # why stone
                lore:
                  - "a"
                  - "b"
              two: {slot: 1, material: dirt}
            """;

    @Test
    void changesOneValueAndKeepsComments() throws Exception {
        String changed = YamlEdit.set(MENU, List.of("items", "one", "material"), "gold_block");
        assertTrue(changed.contains("material: gold_block # why stone"), changed);
        assertTrue(changed.startsWith("# keep me"));
        assertEquals("gold_block", YamlEdit.get(changed, List.of("items", "one", "material")));
    }

    @Test
    void addsMissingValuesAndSections() throws Exception {
        String named = YamlEdit.set(MENU, List.of("items", "one", "name"), "<green>Hi: \"you\"");
        assertEquals("<green>Hi: \"you\"", YamlEdit.get(named, List.of("items", "one", "name")));
        String acting = YamlEdit.set(named, List.of("items", "one", "actions", "left"),
                List.of(Map.of("emit", Map.of("type", "close"))));
        assertEquals("close", YamlEdit.get(acting, List.of("items", "one", "actions", "left", 0, "emit", "type")));
        String right = YamlEdit.set(acting, List.of("items", "one", "actions", "right"), List.of("x"));
        assertEquals(List.of("x"), YamlEdit.get(right, List.of("items", "one", "actions", "right")));
        assertEquals("close", YamlEdit.get(right, List.of("items", "one", "actions", "left", 0, "emit", "type")));
    }

    @Test
    void changesFlowSections() throws Exception {
        String changed = YamlEdit.set(MENU, List.of("items", "two", "glow"), true);
        assertEquals(true, YamlEdit.get(changed, List.of("items", "two", "glow")));
        String removed = YamlEdit.set(changed, List.of("items", "two", "glow"), null);
        assertEquals(Map.of("slot", 1, "material", "dirt"), YamlEdit.get(removed, List.of("items", "two")));
    }

    @Test
    void editsListsOneEntryPerLine() throws Exception {
        String changed = YamlEdit.set(MENU, List.of("items", "one", "lore"), List.of("x", "y", "z"));
        assertTrue(changed.contains("      - x\n      - y\n      - z\n"), changed);
        String one = YamlEdit.set(changed, List.of("items", "one", "lore", 1), "middle");
        assertEquals(List.of("x", "middle", "z"), YamlEdit.get(one, List.of("items", "one", "lore")));
        String fewer = YamlEdit.set(one, List.of("items", "one", "lore", 2), null);
        assertEquals(List.of("x", "middle"), YamlEdit.get(fewer, List.of("items", "one", "lore")));
        String none = YamlEdit.set(fewer, List.of("items", "one", "lore"), null);
        assertEquals(null, YamlEdit.get(none, List.of("items", "one", "lore")));
        assertTrue(none.contains("two: {slot: 1"), none);
    }

    @Test
    void editsHologramLinesInsideAListEntry() throws Exception {
        String design = "slides:\n  - seconds: 5\n    lines:\n      - \"one\"\n      - item: {material: diamond}\n";
        String changed = YamlEdit.set(design, List.of("slides", 0, "lines", 0), "two");
        assertEquals("two", YamlEdit.get(changed, List.of("slides", 0, "lines", 0)));
        String removed = YamlEdit.set(changed, List.of("slides", 0, "lines", 1), null);
        assertEquals(List.of("two"), YamlEdit.get(removed, List.of("slides", 0, "lines")));
    }

    @Test
    void refusesAnchorsAndBrokenFiles() {
        assertThrows(MenuFile.Refused.class, () -> YamlEdit.set("a: &x 1\nb: *x\n", List.of("a"), 2));
        assertThrows(MenuFile.Refused.class, () -> YamlEdit.set("a: [", List.of("a"), 2));
    }
}
