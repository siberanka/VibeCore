package com.siberanka.vibecore.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class BedrockHudTextTest {

    @Test
    void barsAndTextShareOneLine() {
        var bar = BedrockHudText.bar("mana", 2, 4, false, NamedTextColor.BLUE);
        var line = BedrockHudText.line(List.of(bar, Component.text("Coins 5"))).orElseThrow();
        assertEquals("mana ||||  Coins 5", PlainTextComponentSerializer.plainText().serialize(line));
        assertEquals("x |||", PlainTextComponentSerializer.plainText()
                .serialize(BedrockHudText.bar("x", 9, 3, true, NamedTextColor.RED)));
        assertTrue(BedrockHudText.line(List.of()).isEmpty());
    }
}
