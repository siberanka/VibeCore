package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HubArtTest {

    private static PackSource source(String theme) {
        return new PackSource(Map.of(), Map.of(), Map.of(), false, List.of(), false, null, null, theme);
    }

    @Test
    void theHubPicturesAreAddedUnlessSwitchedOff() {
        PackSource themed = HubArt.add(source("dark"));
        assertNotNull(themed.backgrounds().get(HubArt.HOME_BACKGROUND));
        assertTrue(themed.backgrounds().get(HubArt.PAGE_BACKGROUND).dark());
        assertTrue(!HubArt.add(source("light")).backgrounds().get(HubArt.PAGE_BACKGROUND).dark());
        PackSource none = HubArt.add(source("none"));
        assertTrue(none.items().isEmpty() && none.backgrounds().isEmpty());
    }

    @Test
    void everyModelHasItsItem() {
        Map<String, PackSource.Item> items = HubArt.add(source("dark")).items();
        for (String material : List.of("chest", "emerald", "clock", "compass", "end_crystal", "name_tag", "painting",
                "writable_book", "repeater", "ender_pearl", "comparator", "redstone", "spyglass", "book", "arrow",
                "barrier", "lime_stained_glass_pane", "gray_stained_glass_pane", "red_stained_glass_pane",
                "crafting_table", "oak_door")) {
            String model = HubArt.model(material, null);
            if (material.endsWith("glass_pane") || material.equals("chest")) {
                assertNotNull(model, material);
            }
            if (model != null) {
                assertTrue(items.containsKey(model), model);
            }
        }
        assertEquals("vc_hub_history", HubArt.model("book", "hub.pack.history"));
        assertEquals("vc_hub_info", HubArt.model("nether_star", "hub.info.name"));
        assertNull(HubArt.model("player_head", null));
        assertEquals("vc_hub_item_frame", HubArt.model("painting", "editor.form.add-image"));
        assertEquals("vc_hub_item_frame", HubArt.model("ender_pearl", "editor.form.image"));
        assertEquals("vc_hub_painting", HubArt.model("painting", "hub.section.pack"));
        for (String control : List.of("slime_ball", "lapis_lazuli", "recovery_compass", "lead", "ender_eye",
                "blue_dye", "iron_bars", "ink_sac", "brush", "filled_map", "bricks", "light_blue_wool")) {
            assertTrue(items.containsKey(HubArt.model(control, "editor.form.adjust")), control);
        }
        assertEquals("vc_hub_axis_x", HubArt.model("redstone", "editor.form.adjust"));
        assertEquals("vc_hub_redstone", HubArt.model("redstone", "hub.reload"));
    }

    @Test
    void everyKeyOverrideHasItsItem() {
        Map<String, PackSource.Item> items = HubArt.add(source("dark")).items();
        for (String key : List.of("hub.editor.history", "hub.pack.history", "hub.shop.log", "hub.info.name",
                "hub.section.bedrock", "editor.form.add-qr", "editor.form.image",
                "editor.form.add-image")) {
            assertTrue(items.containsKey(HubArt.model("stone", key)), key);
        }
        assertTrue(items.containsKey(HubArt.model("redstone", "editor.form.adjust")));
        assertTrue(items.containsKey(HubArt.model("clock", "editor.form.adjust")));
    }

    @Test
    void theBackgroundIsAChest() {
        for (boolean home : new boolean[] {true, false}) {
            BufferedImage image = HubArt.background(GuiPanel.Theme.DARK, home);
            assertEquals(176, image.getWidth());
            assertEquals(222, image.getHeight());
        }
    }
}
