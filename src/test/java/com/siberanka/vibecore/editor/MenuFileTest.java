package com.siberanka.vibecore.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.menu.MenuParser;
import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.project.Identifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MenuFileTest {

    private static final String MENU = """
            # kept comment
            schema-version: 1
            title: "Shop"   # also kept
            rows: 2

            items:
              # about the gem
              gem:
                slot: 0 # first
                material: emerald
                name: "Gem"
              wall:
                slots:
                  - 1
                  - 2
                material: stone

            on-open:
              - emit: {type: sound, sound: ui.button.click}
            """;

    /** Every result must still be a menu the plugin accepts. */
    private static MenuFile.Layout accepted(String text) throws MenuFile.Refused {
        var parsed = MenuParser.parse(Identifier.parse("m", "m").orThrow(),
                CoreStateLoader.parseYaml(text, "m", new ArrayList<>()), Set.of("emerald", "stone", "dirt")::contains);
        assertTrue(parsed.isAccepted(), () -> parsed.problems() + "\n" + text);
        return MenuFile.layout(text);
    }

    private static List<String> slots(String text) throws MenuFile.Refused {
        return accepted(text).items().entrySet().stream().map(e -> e.getKey() + "=" + e.getValue().key()).toList();
    }

    @Test
    void movingKeepsCommentsAndChangesOnlyTheSlot() throws MenuFile.Refused {
        String moved = MenuFile.move(MENU, 0, 9);

        assertEquals(MENU.replace("slot: 0 # first", "slot: 9 # first"), moved);
        accepted(moved);
    }

    @Test
    void movingOntoAnItemSwapsAndListsStayLists() throws MenuFile.Refused {
        assertEquals(List.of("0=wall", "1=gem", "2=wall"), slots(MenuFile.move(MENU, 0, 1)));
        assertEquals(List.of("0=gem", "2=wall", "5=wall"), slots(MenuFile.move(MENU, 1, 5)));
    }

    @Test
    void copyDeleteAndPlace() throws MenuFile.Refused {
        String copied = MenuFile.copy(MENU, 0, 4);
        assertEquals(List.of("0=gem", "1=wall", "2=wall", "4=gem_2"), slots(copied));

        String deleted = MenuFile.delete(copied, 1);
        assertEquals(List.of("0=gem", "2=wall", "4=gem_2"), slots(deleted));
        deleted = MenuFile.delete(deleted, 0);
        assertEquals(List.of("2=wall", "4=gem_2"), slots(deleted));
        assertTrue(deleted.contains("# kept comment") && deleted.contains("on-open:"));

        String placed = MenuFile.place(deleted, 0, "dirt");
        assertEquals(List.of("0=dirt", "2=wall", "4=gem_2"), slots(placed));
    }

    @Test
    void anEmptyMenuCanBeFilledAndEmptiedAgain() throws MenuFile.Refused {
        String menu = MenuFile.create(1);
        String placed = MenuFile.place(menu, 3, "stone");
        assertEquals(List.of("3=stone"), slots(placed));
        assertEquals(List.of(), slots(MenuFile.delete(placed, 3)));
        assertEquals(List.of("0=dirt"), slots(MenuFile.place("schema-version: 1\ntitle: x\nitems: {}\n", 0, "dirt")));
        assertEquals(List.of("0=dirt"), slots(MenuFile.place("schema-version: 1\ntitle: x\n", 0, "dirt")));
    }

    @Test
    void titleAndRows() throws MenuFile.Refused {
        String titled = MenuFile.title(MENU, "<red>\"Big\" \\ sale");
        assertEquals("<red>\"Big\" \\ sale", accepted(titled).title());
        assertTrue(titled.contains("# also kept"));
        assertEquals(6, accepted(MenuFile.rows(MENU, 6)).rows());
        assertThrows(MenuFile.Refused.class, () -> MenuFile.rows(MenuFile.move(MENU, 0, 17), 1));
    }

    @Test
    void whatCannotBeEditedSafelyIsRefused() {
        assertThrows(MenuFile.Refused.class,
                () -> MenuFile.delete("schema-version: 1\ntitle: x\nitems: {a: {slot: 0, material: stone}}\n", 0));
        assertThrows(MenuFile.Refused.class, () -> MenuFile.move("schema-version: 1\ntitle: x\nitems:\n"
                + "  a: &x {slot: 0, material: stone}\n", 0, 1));
        assertThrows(MenuFile.Refused.class, () -> MenuFile.move(MENU, 7, 8));
        assertThrows(MenuFile.Refused.class, () -> MenuFile.place(MENU, 0, "dirt"));
    }

    @Test
    void oneLineItemsAndWindowsLineEndingsSurvive() throws MenuFile.Refused {
        String menu = "schema-version: 1\r\ntitle: x\r\nitems:\r\n  a: {slot: 0, material: stone}\r\n";
        assertEquals("schema-version: 1\r\ntitle: x\r\nitems:\r\n  a: {slot: 5, material: stone}\r\n",
                MenuFile.move(menu, 0, 5));
    }
}
