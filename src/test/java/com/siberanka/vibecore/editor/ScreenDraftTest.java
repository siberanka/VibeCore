package com.siberanka.vibecore.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.cursor.ScreenDefinition;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ScreenDraftTest {

    private static final Map<Identifier, VariableDefinition> VARIABLES = new HashMap<>();
    private static final Map<String, String> WORDS = new LinkedHashMap<>();

    @BeforeAll
    static void load() {
        VariableFile.load(Path.of("src/main/resources/variables.yml")).orThrow()
                .forEach(definition -> VARIABLES.put(definition.key(), definition));
        for (String word : List.of("title", "body", "confirm", "close", "shop", "offer", "up", "down", "details",
                "buy", "back", "profile", "health", "food", "settings", "option", "on", "off", "amount",
                "nickname")) {
            WORDS.put(word, word + " \"x\"");
        }
    }

    private static String template(String name, Map<Identifier, VariableDefinition> variables) throws Exception {
        try (var stream = ScreenDraftTest.class.getResourceAsStream("/templates/screens/" + name + ".yml")) {
            return ScreenDraft.template(new String(stream.readAllBytes(), StandardCharsets.UTF_8),
                    ScreenDraft.THEMES.get(1), WORDS, variables);
        }
    }

    private static ScreenDefinition parsed(String text) {
        var result = ScreenDraft.parse("test", text);
        assertTrue(result.isAccepted(), () -> result.problems() + "\n" + text);
        return result.orThrow();
    }

    @Test
    void everyTemplateIsAValidScreenWithAndWithoutVariables() throws Exception {
        for (String name : ScreenForms.TEMPLATES) {
            String text = template(name, VARIABLES);
            assertFalse(text.contains("{title}") || text.contains("$"), text);
            parsed(text);
            parsed(template(name, Map.of()));
        }
        assertEquals(3, parsed(template("settings", Map.of())).elements().size()
                + 1, "only the title and close stay without variables");
    }

    @Test
    void addsEveryTypeWithoutOverlapAndKeepsComments() throws Exception {
        String text = template("blank", VARIABLES);
        for (String type : ScreenDraft.TYPES) {
            text = ScreenDraft.add(text, type, null, type.equals("image") ? "<glyph:star>" : "Words", VARIABLES)
                    .text();
            parsed(text);
        }
        assertTrue(text.startsWith("# Built in game"), text);
        assertEquals(1 + ScreenDraft.TYPES.size() + 1, ScreenDraft.widgets(text).size(), "the modal has a part");
        var label = ScreenDraft.widget(text, "label");
        var button = ScreenDraft.widget(text, "button");
        assertTrue(label.number("y") + label.number("height") <= button.number("y")
                || button.number("x") >= label.number("x") + label.number("width")
                || label.number("x") >= button.number("x") + button.number("width"), "added widgets do not overlap");
    }

    @Test
    void aWidgetThatNeedsAnUndeclaredVariableIsRefused() throws Exception {
        String text = template("blank", VARIABLES);
        assertThrows(MenuFile.Refused.class, () -> ScreenDraft.add(text, "toggle", null, "x", Map.of()));
    }

    @Test
    void movesResizesAndStaysInside() throws Exception {
        String text = ScreenDraft.add(template("blank", VARIABLES), "list", null, "Row", VARIABLES).text();
        text = ScreenDraft.bounds(text, "list", 0.95, 0.99, 0.5, 0.5);
        var list = ScreenDraft.widget(text, "list");
        assertEquals(0.5, list.number("x"));
        assertEquals(0.5, list.number("y"));
        assertEquals(0.1666, list.number("row-height"));
        text = ScreenDraft.nudge(text, "list", "x", -5, 0.02);
        assertEquals(0.4, ScreenDraft.widget(text, "list").number("x"));
        text = ScreenDraft.place(text, "list", 0.501, 0.499, 0.05);
        assertEquals(0.25, ScreenDraft.widget(text, "list").number("x"));
        assertEquals(0.25, ScreenDraft.widget(text, "list").number("y"));
        parsed(text);
    }

    @Test
    void modalPartsUseTheirOwnCoordinates() throws Exception {
        String text = ScreenDraft.add(template("blank", VARIABLES), "modal", null, "Back", VARIABLES).text();
        var modal = ScreenDraft.widget(text, "modal");
        double u = modal.number("x") + modal.number("width") / 2;
        double v = modal.number("y") + modal.number("height") / 2;
        text = ScreenDraft.place(text, "modal.close", u, v, 0.01);
        var part = ScreenDraft.widget(text, "modal.close");
        assertEquals(0.2, part.number("x"), 0.011);
        assertEquals(0.4, part.number("y"), 0.011);
        text = ScreenDraft.add(text, "label", "modal", "Inside", VARIABLES).text();
        assertEquals("modal", ScreenDraft.widget(text, "label").parent());
        parsed(text);
    }

    @Test
    void ordersDuplicatesAndRemoves() throws Exception {
        String text = template("panel", VARIABLES);
        text = ScreenDraft.order(text, "confirm", -1);
        assertEquals("confirm", ScreenDraft.widgets(text).get(1).key());
        assertEquals("message", ScreenDraft.widgets(text).get(2).key());
        String copied = ScreenDraft.duplicate(text, "confirm", 0.05).orThrow();
        assertEquals(ScreenDraft.widget(text, "confirm").number("x") + 0.05,
                ScreenDraft.widget(copied, "confirm-2").number("x"), 1e-9);
        parsed(copied);
        String shop = ScreenDraft.duplicate(template("shopfront", VARIABLES), "details", 0.02).orThrow();
        parsed(shop);
        for (ScreenDraft.Widget widget : ScreenDraft.widgets(text).reversed()) {
            text = ScreenDraft.remove(text, widget.key());
        }
        assertEquals(List.of(), parsed(text).elements());
        parsed(ScreenDraft.add(text, "button", null, "Again", VARIABLES).text());
    }

    @Test
    void tabsMakeRoomAndRemovingOneCleansUp() throws Exception {
        String text = ScreenDraft.addTab(template("panel", VARIABLES), "First");
        assertTrue(ScreenDraft.widget(text, "title").number("y") >= 0.15);
        parsed(text);
        text = ScreenDraft.addTab(text, "Second");
        text = ScreenDraft.set(text, "message", "tab", "tab-2");
        text = ScreenDraft.set(text, "confirm", "click", List.of(DraftForms.emit("tab", "id", "tab-2")));
        parsed(text);
        text = ScreenDraft.removeTab(text, 1);
        assertNull(ScreenDraft.widget(text, "message").fields().get("tab"));
        assertEquals(1, parsed(text).tabs().size());
        text = ScreenDraft.removeTab(text, 0);
        assertEquals(List.of(), parsed(text).tabs());
    }

    @Test
    void recoloursTextAndTheme() throws Exception {
        assertEquals("<red>Hi <bold>you", ScreenDraft.colour("<green>Hi <bold>you", "red"));
        assertEquals("<#00ff00><bold>Hi", ScreenDraft.colour("<gradient:#112233:#445566><bold>Hi", "#00ff00"));
        String text = ScreenDraft.theme(template("panel", VARIABLES), ScreenDraft.THEMES.get(3));
        assertNotNull(parsed(text));
        assertTrue(text.contains("#fca5a5") && text.contains("#EE2A1215"), text);
    }

    @Test
    void slidesAreAddedCopiedAndSwapped() throws Exception {
        String design = "schema-version: 1\n# first\nslides:\n  - seconds: 2\n    lines:\n      - \"a\"\n";
        String two = CanvasForms.addSlide(design, -1, "b");
        assertTrue(two.indexOf("seconds: 5") < two.lastIndexOf("lines:"), two);
        String three = CanvasForms.addSlide(two, 0, "b");
        assertEquals(3, ((List<?>) YamlEdit.get(three, List.of("slides"))).size());
        String swapped = YamlEdit.swap(three, List.of("slides"), 0, 1);
        assertEquals(List.of("b"), YamlEdit.get(swapped, List.of("slides", 0, "lines")));
        assertEquals(List.of("a"), YamlEdit.get(swapped, List.of("slides", 1, "lines")));
        assertTrue(swapped.contains("# first"), swapped);
    }
}
