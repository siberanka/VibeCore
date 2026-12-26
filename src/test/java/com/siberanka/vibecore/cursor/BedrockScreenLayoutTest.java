package com.siberanka.vibecore.cursor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.cursor.ScreenDefinition.Bounds;
import com.siberanka.vibecore.cursor.ScreenDefinition.Button;
import com.siberanka.vibecore.cursor.ScreenDefinition.Element;
import com.siberanka.vibecore.cursor.ScreenDefinition.Entry;
import com.siberanka.vibecore.cursor.ScreenDefinition.Progress;
import com.siberanka.vibecore.cursor.ScreenDefinition.ScrollList;
import com.siberanka.vibecore.logic.Action;
import java.util.List;
import org.junit.jupiter.api.Test;

class BedrockScreenLayoutTest {

    private static final Action ANY = new Action.Emit("close", java.util.Map.of());

    private static Element button(String key, boolean clicks) {
        return new Element(key, new Bounds(0, 0, 1, 1), null, null,
                new Button(key, key, clicks ? List.of(ANY) : List.of()));
    }

    private static final BedrockScreenLayout.View VIEW = new BedrockScreenLayout.View() {
        @Override
        public boolean shown(Element element) {
            return !element.key().equals("hidden");
        }

        @Override
        public boolean enabled(Element element) {
            return !element.key().equals("off");
        }

        @Override
        public String text(Element element) {
            return element.key();
        }

        @Override
        public List<Entry> rows(Element list) {
            return ((ScrollList) list.widget()).entries();
        }

        @Override
        public boolean enabled(Entry row) {
            return true;
        }

        @Override
        public String text(Entry row) {
            return row.key();
        }
    };

    @Test
    void usableWidgetsBecomeChoicesAndTheRestText() {
        var list = new Element("list", new Bounds(0, 0, 1, 1), null, null, new ScrollList(2, 0.1,
                List.of(new Entry("row", new Button("row", "row", List.of(ANY)), null, null))));
        var bar = new Element("bar", new Bounds(0, 0, 1, 1), null, null, new Progress(null, null, "bar"));
        var result = BedrockScreenLayout.of(List.of(button("title", false), button("go", true), button("off", true),
                        button("hidden", true), list, bar),
                List.of(new String[] {"a", "First"}, new String[] {"b", "Second"}), "b", VIEW, null, false);
        assertEquals("title\noff\nbar", result.content());
        assertEquals(List.of("First", "> Second <", "go", "row"), result.labels());
        assertEquals(4, result.choices().size());
        assertFalse(result.two());
    }

    @Test
    void labelsAreTextAndDoNotBreakAModal() {
        var label = new Element("note", new Bounds(0, 0, 1, 1), null, null, new ScreenDefinition.Label("note"));
        var screen = BedrockScreenLayout.of(List.of(label, button("go", true)), List.of(), null, VIEW, null, false);
        assertEquals("note", screen.content());
        assertEquals(List.of("go"), screen.labels());
        var modal = BedrockScreenLayout.of(List.of(label, button("yes", true), button("no", true)), List.of(), null,
                VIEW, "Back", true);
        assertTrue(modal.two());
        assertEquals("note", modal.content());
    }

    @Test
    void aPanelWithTwoButtonsIsAModalAndOthersCanBeLeft() {
        var two = BedrockScreenLayout.of(List.of(button("yes", true), button("no", true)), List.of(), null, VIEW,
                "Back", true);
        assertTrue(two.two());
        assertEquals(List.of("yes", "no"), two.labels());
        var one = BedrockScreenLayout.of(List.of(button("yes", true)), List.<String[]>of(new String[] {"a", "A"}), "a", VIEW,
                "Back", true);
        assertFalse(one.two());
        assertEquals(List.of("yes", "Back"), one.labels());
    }
}
