package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

class GlyphTintTest {

    private final GlyphIndex glyphs = new GlyphIndex();

    private Component coin() {
        glyphs.update(Map.of("coin", 0xE200));
        return glyphs.component("coin").orElseThrow();
    }

    @Test
    void aGlyphWithoutAColourIsWhiteSoTitlesAndLoreDoNotTintIt() {
        Component title = GlyphIndex.untinted(Component.textOfChildren(coin(), Component.text(" Shop")));
        assertEquals(NamedTextColor.WHITE, title.children().get(0).color());
        assertNull(title.children().get(1).color(), "ordinary text keeps the colour of the screen");
        assertEquals(NamedTextColor.WHITE, GlyphIndex.untinted(coin()).color());
    }

    @Test
    void aTitleOnADarkBackgroundIsReadableUnlessTheAuthorChoseAColour() {
        glyphs.update(Map.of(), Map.of(), Map.of("night", new PackCompiler.Backdrop(0xE300, 177, -8, true),
                "day", new PackCompiler.Backdrop(0xE301, 177, -8, false)));
        UUID viewer = new UUID(1, 2);
        assertEquals(NamedTextColor.WHITE,
                glyphs.behind("night", viewer, Component.text("Shop")).children().get(1).color());
        assertNull(glyphs.behind("day", viewer, Component.text("Shop")).children().get(1).color());
        assertEquals(NamedTextColor.RED, glyphs.behind("night", viewer, Component.text("Shop", NamedTextColor.RED))
                .children().get(1).color());
    }

    @Test
    void darkPanelsPutALightPlateUnderTheInventoryLabel() {
        int labelRow = 3 * 18 + 24;
        assertEquals(GuiPanel.LABEL_PLATE, GuiPanel.draw(3, GuiPanel.Theme.DARK).getRGB(60, labelRow));
        assertEquals(GuiPanel.Theme.LIGHT.fill(), GuiPanel.draw(3, GuiPanel.Theme.LIGHT).getRGB(60, labelRow));
    }

    @Test
    void aColourWrittenByTheAuthorStillTints() {
        Component red = Component.text("", NamedTextColor.RED).append(coin());
        assertNull(GlyphIndex.untinted(red).children().get(0).color());
        assertEquals(NamedTextColor.RED, GlyphIndex.untinted(coin().color(NamedTextColor.RED)).color());
    }
}
