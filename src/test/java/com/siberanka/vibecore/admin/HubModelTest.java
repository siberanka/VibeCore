package com.siberanka.vibecore.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.admin.HubModel.Action;
import com.siberanka.vibecore.admin.HubModel.Button;
import com.siberanka.vibecore.admin.HubModel.Page;
import com.siberanka.vibecore.admin.HubModel.Section;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class HubModelTest {

    private static final Predicate<String> ALL = node -> true;

    private static HubModel.Data data(int count) {
        return new HubModel.Data() {
            @Override
            public List<HubModel.Module> modules() {
                return List.of("menu", "cursor", "hud", "hologram", "badge", "pack", "editor", "bedrock").stream()
                        .map(key -> new HubModel.Module(key, "enabled", true)).toList();
            }

            @Override
            public boolean running(String module) {
                return true;
            }

            @Override
            public List<String> ids(String kind) {
                return IntStream.range(0, count).mapToObj(number -> "vibecore:" + kind + number).toList();
            }

            @Override
            public List<HubModel.Entry> placements() {
                return IntStream.range(0, count).mapToObj(number -> new HubModel.Entry("h" + number, "x")).toList();
            }

            @Override
            public boolean setting(String key) {
                return false;
            }

            @Override
            public String locale() {
                return "en";
            }
        };
    }

    @Test
    void nothingWithoutThePanelRight() {
        for (Section section : Section.values()) {
            assertTrue(HubModel.build(new Page(section, "x", 0, Page.HOME), data(1),
                    node -> !node.equals(AdminAction.PANEL)).isEmpty(), section.toString());
        }
    }

    @Test
    void sectionsAreGatedPerModule() {
        Set<String> only = Set.of(AdminAction.PANEL, "vibecore.menu.list");
        List<Button> home = HubModel.build(Page.HOME, data(1), only::contains);
        assertEquals(1, home.stream().filter(button -> button.left() instanceof Action.Open).count());
        assertTrue(home.stream().noneMatch(button -> button.left() instanceof Action.Panel),
                "no module can be switched");
        assertTrue(HubModel.build(Page.HOME.open(Section.PACK, ""), data(1), only::contains).isEmpty());
        List<Button> menus = HubModel.build(Page.HOME.open(Section.MENUS, ""), data(1), only::contains);
        Button entry = menus.getFirst();
        assertNull(entry.right(), "opening for others needs its own right");
        assertNull(entry.shift(), "editing needs the editor rights");
    }

    @Test
    void theEditorModuleNeedsItsAdministrator() {
        List<Button> home = HubModel.build(Page.HOME, data(0), node -> !node.equals("vibecore.editor.admin"));
        List<Action> toggles = home.stream().map(Button::left).filter(Action.Panel.class::isInstance).toList();
        assertTrue(toggles.stream().noneMatch(action -> action.toString().contains("module=editor")));
        assertTrue(toggles.stream().anyMatch(action -> action.toString().contains("module=menu")));
    }

    @Test
    void theHomePageShowsStatesHintsAndVersions() {
        List<Button> home = HubModel.build(Page.HOME, data(1), ALL);
        assertEquals("nether_star", at(home, 4).icon());
        assertEquals("hub.info.name", at(home, 4).name().key());
        Button tile = at(home, 10);
        assertTrue(tile.lore().getFirst().key().startsWith("hub.desc."), "a tile starts with its description");
        assertTrue(tile.lore().stream().anyMatch(line -> "hub.hint.shift-switch".equals(line.key())));
        assertEquals("lime_stained_glass_pane", at(home, 19).icon());
        assertEquals(tile.shift(), at(home, 19).left(), "the tile and its pane switch the same module");
        Set<String> viewer = Set.of(AdminAction.PANEL, "vibecore.menu.list");
        List<Button> limited = HubModel.build(Page.HOME, data(1), viewer::contains);
        assertNull(at(limited, 19).left());
        assertTrue(at(limited, 10).lore().stream().noneMatch(line -> "hub.hint.shift-switch".equals(line.key())));
        Button entry = at(HubModel.build(Page.HOME.open(Section.MENUS, ""), data(1), ALL), 0);
        assertEquals("hub.desc.entry-menu", entry.lore().getFirst().key());
    }

    @Test
    void longListsArePaged() {
        Page menus = Page.HOME.open(Section.MENUS, "");
        List<Button> first = HubModel.build(menus, data(100), ALL);
        assertNotNull(at(first, 50));
        assertNull(find(first, 48));
        Action.Open next = (Action.Open) at(first, 50).left();
        List<Button> last = HubModel.build(((Action.Open) at(HubModel.build(next.page(), data(100), ALL), 50)
                .left()).page(), data(100), ALL);
        assertNull(find(last, 50));
        assertEquals("vibecore:menus90", at(last, 0).name().arguments().getFirst());
        // a page that no longer exists shows the last one
        List<Button> shrunk = HubModel.build(next.page(), data(3), ALL);
        assertEquals("vibecore:menus0", at(shrunk, 0).name().arguments().getFirst());
    }

    @Test
    void everyClickIsAVibeCoreCommandOrAPanelAction() {
        List<Page> pages = new ArrayList<>();
        for (Section section : Section.values()) {
            pages.add(new Page(section, section == Section.DRAFT || section == Section.DRAFT_MENUS
                    ? "summer" : "vibecore x {player}", 0, Page.HOME));
        }
        Set<String> keys = new HashSet<>();
        for (Page page : pages) {
            Set<Integer> slots = new HashSet<>();
            for (Button button : HubModel.build(page, data(3), ALL)) {
                assertTrue(slots.add(button.slot()), page.section() + " slot " + button.slot());
                assertTrue(button.slot() >= 0 && button.slot() < HubModel.SIZE);
                collect(keys, button.name());
                button.lore().forEach(line -> collect(keys, line));
                for (Action action : new Action[] {button.left(), button.right(), button.shift(), button.drop()}) {
                    String command = switch (action) {
                        case Action.Run run -> run.command();
                        case Action.Leave leave -> leave.command();
                        case Action.Ask ask -> ask.command();
                        case null, default -> null;
                    };
                    assertTrue(command == null || command.startsWith("vibecore "), command);
                    if (action instanceof Action.Ask ask) {
                        keys.add(ask.prompt());
                    }
                }
            }
            keys.add("hub.title." + page.section().name().toLowerCase(Locale.ROOT));
        }
        for (String state : List.of("enabled", "disabled", "not-implemented", "unsupported", "failed")) {
            keys.add("hub.module.state-" + state);
        }
        for (String locale : List.of("en", "tr")) {
            var file = YamlConfiguration.loadConfiguration(new InputStreamReader(
                    HubModelTest.class.getResourceAsStream("/lang/" + locale + ".yml"), StandardCharsets.UTF_8));
            keys.forEach(key -> assertTrue(file.isString(key), locale + " lacks " + key));
        }
    }

    @Test
    void destructiveClicksAskFirst() {
        Button placement = at(HubModel.build(Page.HOME.open(Section.PLACEMENTS, ""), data(1), ALL), 0);
        assertFalse(placement.left().toString().contains("remove"));
        Page confirm = ((Action.Open) placement.drop()).page();
        assertEquals(Section.CONFIRM, confirm.section());
        assertEquals("vibecore hologram remove h0", ((Action.Run) at(HubModel.build(confirm, data(1), ALL), 20)
                .left()).command());
    }

    private static void collect(Set<String> keys, HubModel.Label label) {
        if (label.key() != null) {
            keys.add(label.key());
        }
    }

    private static Button find(List<Button> buttons, int slot) {
        return buttons.stream().filter(button -> button.slot() == slot).findFirst().orElse(null);
    }

    private static Button at(List<Button> buttons, int slot) {
        Button button = find(buttons, slot);
        assertNotNull(button, "slot " + slot);
        return button;
    }
}
