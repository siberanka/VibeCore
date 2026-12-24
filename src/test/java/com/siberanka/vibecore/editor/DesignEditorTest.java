package com.siberanka.vibecore.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.pack.DesignHistory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DesignEditorTest {

    private static final String MENU = """
            schema-version: 1
            title: Shop
            items:
              pay:
                slot: 1
                material: stone
                actions:
                  left:
                    - emit: {type: command, as: console, run: "give <player> stone"}
              plain:
                slot: 2
                material: dirt
            """;

    @TempDir
    Path data;

    private final List<Problem> refusedByReload = new ArrayList<>();
    private boolean commands;
    private DesignEditor editor;

    @BeforeEach
    void setUp() throws IOException {
        write("menus/shop.yml", MENU);
        editor = new DesignEditor(data, folder -> {
            try {
                Path menu = folder.resolve("menus/shop.yml");
                return Files.exists(menu) && Files.readString(menu).contains("broken")
                        ? List.of(new Problem("menus/shop.yml", "syntax", "broken")) : List.of();
            } catch (IOException failure) {
                return List.of(new Problem("menus", "unreadable", "x"));
            }
        }, () -> {
            List<Problem> problems = List.copyOf(refusedByReload);
            refusedByReload.clear();
            return problems;
        }, () -> commands);
        editor.drafts().create("work", "console");
    }

    private void write(String name, String text) throws IOException {
        Path file = data.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private void draft(String name, String text) throws IOException {
        editor.drafts().write("work", name, text.getBytes(StandardCharsets.UTF_8));
    }

    private String live() throws IOException {
        return Files.readString(data.resolve("menus/shop.yml"));
    }

    @Test
    void anInvalidDraftChangesNothing() throws IOException {
        draft("menus/shop.yml", MENU + "broken\n");

        assertEquals(DesignEditor.Status.INVALID, editor.apply("work", "", "t").status());
        assertEquals(MENU, live());
        assertTrue(editor.drafts().exists("work"));
    }

    @Test
    void applyWritesRecordsAndCanBeUndone() throws IOException {
        draft("menus/shop.yml", MENU.replace("title: Shop", "title: Market"));
        draft("menus/new.yml", "schema-version: 1\ntitle: New\n");

        assertEquals(DesignEditor.Status.APPLIED, editor.apply("work", "", "t").status());
        assertTrue(live().contains("Market"));
        assertFalse(editor.drafts().exists("work"));

        assertEquals(DesignEditor.Status.APPLIED, editor.restore(DesignHistory::undo, "t", "undo").status());
        assertEquals(MENU, live());
        assertTrue(Files.notExists(data.resolve("menus/new.yml")));
    }

    @Test
    void aReloadThatRefusesPutsThePreviousFilesBack() throws IOException {
        draft("menus/shop.yml", MENU.replace("title: Shop", "title: Market"));
        refusedByReload.add(new Problem("menus/shop.yml", "x", "refused"));

        assertEquals(DesignEditor.Status.ROLLED_BACK, editor.apply("work", "", "t").status());
        assertEquals(MENU, live());
        assertTrue(editor.drafts().exists("work"));
    }

    @Test
    void aFileEditedByHandMeanwhileIsAConflictUntilRebased() throws IOException {
        draft("menus/shop.yml", MENU.replace("title: Shop", "title: Draft"));
        write("menus/shop.yml", MENU.replace("title: Shop", "title: Hand"));

        DesignEditor.Outcome outcome = editor.apply("work", "", "t");
        assertEquals(DesignEditor.Status.CONFLICT, outcome.status());
        assertEquals(List.of("menus/shop.yml"), outcome.details());
        assertTrue(live().contains("Hand"));

        editor.drafts().rebase("work");
        assertEquals(DesignEditor.Status.APPLIED, editor.apply("work", "", "t").status());
        assertTrue(live().contains("Draft"));
    }

    @Test
    void commandEffectsCannotBeAddedCopiedOrLoosened() throws IOException {
        for (String edited : List.of(
                MENU.replace("give <player> stone", "give <player> diamond"),
                MENU.replace("material: dirt\n", "material: dirt\n    actions:\n      left:\n"
                        + "        - emit: {type: command, as: console, run: \"give <player> stone\"}\n"),
                MENU.replace("title: Shop", "title: Shop\nopen-command: [free]"),
                MENU + MENU.substring(MENU.indexOf("  pay:"), MENU.indexOf("  plain:"))
                        .replace("pay:", "again:").replace("slot: 1", "slot: 3"))) {
            draft("menus/shop.yml", edited);
            assertEquals(DesignEditor.Status.COMMANDS, editor.apply("work", "", "t").status(), edited);
            assertEquals(MENU, live());
        }
    }

    @Test
    void theSampleIsARealMenuWithACommandEffect() {
        var document = com.siberanka.vibecore.core.config.CoreStateLoader.parseYaml(MENU, "m", new ArrayList<>());
        var parsed = com.siberanka.vibecore.menu.MenuParser.parse(
                com.siberanka.vibecore.project.Identifier.parse("m", "m").orThrow(), document, name -> true);
        assertTrue(parsed.isAccepted(), () -> parsed.problems().toString());
        assertEquals(List.of("m"), CommandGuard.added(java.util.Map.of(),
                java.util.Map.of("m.yml", MENU.getBytes(StandardCharsets.UTF_8))).stream().map(p -> "m").toList());
    }

    @Test
    void movingOrRemovingACommandItemIsAllowed() throws IOException {
        draft("menus/shop.yml", MENU.replace("slot: 1", "slot: 7").replace("material: stone", "material: gold_ingot"));
        assertEquals(DesignEditor.Status.APPLIED, editor.apply("work", "", "t").status());
    }

    @Test
    void sensitiveChangesNeedTheTokenOfThatExactContent() throws IOException {
        commands = true;
        draft("menus/shop.yml", MENU.replace("give <player> stone", "give <player> diamond"));
        DesignEditor.Outcome first = editor.apply("work", "", "t");
        assertEquals(DesignEditor.Status.CONFIRM, first.status());

        draft("menus/shop.yml", MENU.replace("give <player> stone", "give <player> emerald"));
        DesignEditor.Outcome second = editor.apply("work", first.token(), "t");
        assertEquals(DesignEditor.Status.CONFIRM, second.status());
        assertEquals(DesignEditor.Status.APPLIED, editor.apply("work", second.token(), "t").status());
    }

    @Test
    void anUnfinishedApplyIsRolledBackAtStartUp() throws IOException {
        Path journal = data.resolve("data/editor/journal");
        Files.createDirectories(journal.resolve("files/menus"));
        Files.writeString(journal.resolve("files/menus/shop.yml"), MENU);
        Files.writeString(journal.resolve("manifest"), "1 menus/shop.yml\n0 menus/half.yml\n");
        write("menus/shop.yml", "half written");
        write("menus/half.yml", "new");

        assertEquals(2, DesignEditor.recover(data));
        assertEquals(MENU, live());
        assertTrue(Files.notExists(data.resolve("menus/half.yml")));
    }

    @Test
    void draftNamesCannotLeaveTheDraftFolder() {
        assertFalse(DraftStore.validName("../x"));
        assertFalse(editor.drafts().exists("../../config"));
    }
}
