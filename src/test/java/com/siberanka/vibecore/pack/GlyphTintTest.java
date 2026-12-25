package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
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
    void aColourWrittenByTheAuthorStillTints() {
        Component red = Component.text("", NamedTextColor.RED).append(coin());
        assertNull(GlyphIndex.untinted(red).children().get(0).color());
        assertEquals(NamedTextColor.RED, GlyphIndex.untinted(coin().color(NamedTextColor.RED)).color());
    }
}
