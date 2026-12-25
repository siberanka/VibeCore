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

    private static final String OTHER = """
            schema-version: 1
            title: Other
            items:
              look:
                slot: 0
                material: stone
            """;

    @TempDir
    Path data;

    private final List<Problem> refusedByReload = new ArrayList<>();
    private boolean commands;
    private DesignEditor editor;

    @BeforeEach
    void setUp() throws IOException {
        write("menus/shop.yml", MENU);
        write("menus/other.yml", OTHER);
        write("variables.yml", "variables: []\n");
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
        commands = true;
        draft("menus/shop.yml", MENU + "broken\n");

        assertEquals(DesignEditor.Status.INVALID, editor.apply("work", "", "t", true).status());
        assertEquals(MENU, live());
        assertTrue(editor.drafts().exists("work"));
    }

    @Test
    void applyWritesRecordsAndCanBeUndone() throws IOException {
        commands = true;
        draft("menus/shop.yml", MENU.replace("title: Shop", "title: Market"));
        draft("menus/new.yml", "schema-version: 1\ntitle: New\n");

        assertEquals(DesignEditor.Status.APPLIED, editor.apply("work", "", "t", true).status());
        assertTrue(live().contains("Market"));
        assertFalse(editor.drafts().exists("work"));

        assertEquals(DesignEditor.Status.APPLIED, editor.restore(DesignHistory::undo, "t", "undo", true).status());
        assertEquals(MENU, live());
        assertTrue(Files.notExists(data.resolve("menus/new.yml")));
    }

    @Test
    void aReloadThatRefusesPutsThePreviousFilesBack() throws IOException {
        commands = true;
        draft("menus/shop.yml", MENU.replace("title: Shop", "title: Market"));
        refusedByReload.add(new Problem("menus/shop.yml", "x", "refused"));

        assertEquals(DesignEditor.Status.ROLLED_BACK, editor.apply("work", "", "t", true).status());
        assertEquals(MENU, live());
        assertTrue(editor.drafts().exists("work"));
    }

    @Test
    void aFileEditedByHandMeanwhileIsAConflictUntilRebased() throws IOException {
        commands = true;
        draft("menus/shop.yml", MENU.replace("title: Shop", "title: Draft"));
        write("menus/shop.yml", MENU.replace("title: Shop", "title: Hand"));

        DesignEditor.Outcome outcome = editor.apply("work", "", "t", true);
        assertEquals(DesignEditor.Status.CONFLICT, outcome.status());
        assertEquals(List.of("menus/shop.yml"), outcome.details());
        assertTrue(live().contains("Hand"));

        editor.drafts().rebase("work");
        assertEquals(DesignEditor.Status.APPLIED, editor.apply("work", "", "t", true).status());
        assertTrue(live().contains("Draft"));
    }

    private DesignEditor.Status attempt(String path, String content, boolean admin) throws IOException {
        editor.drafts().delete("work");
        editor.drafts().create("work", "console");
        draft(path, content);
        DesignEditor.Outcome outcome = editor.apply("work", "", "t", admin);
        if (outcome.status() == DesignEditor.Status.CONFIRM) {
            outcome = editor.apply("work", outcome.token(), "t", admin);
        }
        return outcome.status();
    }

    /** Every way to change what a command does or who gets to it. */
    private List<String[]> reachingEdits() {
        String chain = "    actions:\n      left:\n        - set: {var: example/open, value: true}\n";
        return List.of(
                new String[] {"menus/shop.yml", MENU.replace("give <player> stone", "give <player> diamond")},
                new String[] {"menus/shop.yml", MENU.replace("title: Shop", "title: Shop\nopen-command: [free]")},
                new String[] {"menus/shop.yml", MENU.replace("slot: 1", "slot: 7")},
                new String[] {"variables.yml", "variables: [] # changed\n"},
                new String[] {"menus/other.yml", OTHER + chain},
                new String[] {"menus/other.yml", OTHER.replace("title: Other", "title: Other\npermission: a.b")},
                new String[] {"menus/other.yml",
                        OTHER + "on-open:\n  - emit: {type: open, menu: shop}\n"},
                new String[] {"menus/new.yml", OTHER.replace("title: Other", "title: New\nopen-command: [n]")},
                new String[] {"shops/new.yml", "schema-version: 1\n"},
                new String[] {"screens/new.yml", "schema-version: 1\n"});
    }

    @Test
    void changesThatBearOnCommandsNeedTheSettingAndTheAdminPermission() throws IOException {
        for (String[] edit : reachingEdits()) {
            commands = false;
            assertEquals(DesignEditor.Status.COMMANDS, attempt(edit[0], edit[1], true), edit[1]);
            commands = true;
            assertEquals(DesignEditor.Status.ADMIN, attempt(edit[0], edit[1], false), edit[1]);
        }
        assertEquals(MENU, live());
        assertEquals(DesignEditor.Status.APPLIED, attempt("menus/other.yml", OTHER + "rows: 4\n", false));
        assertEquals(DesignEditor.Status.APPLIED, attempt("variables.yml", "variables: [] # admin\n", true));
    }

    @Test
    void looksAndLayoutOfMenusWithoutCommandsStayFree() throws IOException {
        for (String[] edit : List.of(
                new String[] {"menus/other.yml", OTHER.replace("slot: 0", "slot: 5").replace("stone", "dirt")},
                new String[] {"menus/new.yml", OTHER},
                new String[] {"badges/a.yml", "schema-version: 1\n"})) {
            assertEquals(DesignEditor.Status.APPLIED, attempt(edit[0], edit[1], false), edit[0]);
        }
    }

    @Test
    void undoingACommandChangeNeedsTheSameRights() throws IOException {
        commands = true;
        assertEquals(DesignEditor.Status.APPLIED,
                attempt("menus/shop.yml", MENU.replace("give <player> stone", "give <player> dirt"), true));
        String applied = live();

        assertEquals(DesignEditor.Status.ADMIN, editor.restore(DesignHistory::undo, "t", "undo", false).status());
        assertEquals(applied, live());
        assertEquals(DesignEditor.Status.APPLIED, editor.restore(DesignHistory::undo, "t", "undo", true).status());
        assertEquals(MENU, live());
    }

    @Test
    void theSampleIsARealMenuWithACommandEffect() {
        var document = com.siberanka.vibecore.core.config.CoreStateLoader.parseYaml(MENU, "m", new ArrayList<>());
        var parsed = com.siberanka.vibecore.menu.MenuParser.parse(
                com.siberanka.vibecore.project.Identifier.parse("m", "m").orThrow(), document, name -> true);
        assertTrue(parsed.isAccepted(), () -> parsed.problems().toString());
        assertEquals(List.of("menus/m.yml"), CommandGuard.affected(java.util.Map.of(),
                java.util.Map.of("menus/m.yml", MENU.getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void sensitiveChangesNeedTheTokenOfThatExactContent() throws IOException {
        commands = true;
        draft("menus/shop.yml", MENU.replace("give <player> stone", "give <player> diamond"));
        DesignEditor.Outcome first = editor.apply("work", "", "t", true);
        assertEquals(DesignEditor.Status.CONFIRM, first.status());

        draft("menus/shop.yml", MENU.replace("give <player> stone", "give <player> emerald"));
        DesignEditor.Outcome second = editor.apply("work", first.token(), "t", true);
        assertEquals(DesignEditor.Status.CONFIRM, second.status());
        assertEquals(DesignEditor.Status.APPLIED, editor.apply("work", second.token(), "t", true).status());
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
