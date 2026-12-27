package com.siberanka.vibecore.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class BedrockHubLayoutTest {

    private static final HubModel.Data DATA = new HubModel.Data() {
        @Override
        public List<HubModel.Module> modules() {
            return List.of(new HubModel.Module("pack", "enabled", true),
                    new HubModel.Module("bedrock", "enabled", true));
        }

        @Override
        public boolean running(String module) {
            return true;
        }

        @Override
        public List<String> ids(String kind) {
            return List.of();
        }

        @Override
        public List<HubModel.Entry> placements() {
            return List.of();
        }

        @Override
        public boolean setting(String key) {
            return false;
        }

        @Override
        public String locale() {
            return "en";
        }

        @Override
        public HubModel.BedrockStatus bedrockStatus() {
            return new HubModel.BedrockStatus(true, false, 12, 2, 4096, "1.2.3", false, false, "");
        }
    };

    private static String text(HubModel.Label label) {
        return label.key() == null ? label.arguments().getFirst() : label.key();
    }

    private static HubModel.Page bedrockPage() {
        return HubModel.Page.HOME.open(HubModel.Section.BEDROCK, "");
    }

    @Test
    void theHomeTileOpensTheBedrockPageWhichRebuildsOnlyWithPermission() {
        Predicate<String> all = permission -> true;
        var home = HubModel.build(HubModel.Page.HOME, DATA, all);
        var tile = home.stream().filter(button -> button.slot() == 30).findFirst().orElseThrow();
        assertEquals(new HubModel.Action.Open(bedrockPage()), tile.left());

        var page = HubModel.build(bedrockPage(), DATA, all);
        assertTrue(page.stream().anyMatch(button -> button.slot() == 31));
        assertTrue(page.stream().flatMap(button -> button.lore().stream())
                .anyMatch(line -> "hub.bedrock.geyser-off".equals(line.key())));
        Predicate<String> noBuild = permission -> !permission.equals("vibecore.pack.build");
        assertTrue(HubModel.build(bedrockPage(), DATA, noBuild).stream().noneMatch(button -> button.slot() == 31));
        assertTrue(HubModel.build(bedrockPage(), DATA, permission -> permission.equals(AdminAction.PANEL)).isEmpty());
    }

    @Test
    void buttonsWithActionsBecomeChoicesAndHintsAreLeftOut() {
        var home = HubModel.build(HubModel.Page.HOME, DATA, permission -> true);
        var layout = BedrockHubLayout.of(home, true, BedrockHubLayoutTest::text);
        assertTrue(layout.entries().stream().noneMatch(entry -> entry.label().startsWith("hub.module.name")));
        assertTrue(layout.entries().stream().noneMatch(entry -> entry.label().contains("hub.hint")));
        var tile = layout.entries().stream().filter(entry -> entry.label().startsWith("hub.section.bedrock"))
                .findFirst().orElseThrow();
        assertEquals(List.of("left", "shift-left"), tile.clicks().stream().map(BedrockHubLayout.Click::key).toList());
        assertTrue(tile.label().contains("\n"));
        assertEquals("hub.section.bedrock", tile.name().substring(0, "hub.section.bedrock".length()));
        assertTrue(!tile.name().contains("\n"));
        var page = BedrockHubLayout.of(HubModel.build(bedrockPage(), DATA, permission -> true), false,
                BedrockHubLayoutTest::text);
        assertTrue(page.content().contains("hub.bedrock.pack"));
        assertTrue(page.entries().stream().anyMatch(entry -> entry.label().equals("hub.bedrock.rebuild")));
    }
}
