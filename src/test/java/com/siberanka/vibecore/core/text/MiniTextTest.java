package com.siberanka.vibecore.core.text;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.siberanka.vibecore.admin.PanelTags;
import com.siberanka.vibecore.core.validation.Problem;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.junit.jupiter.api.Test;

class MiniTextTest {

    @Test
    void aLegacyColourSignIsReportedAndNeverReachesMiniMessage() {
        List<Problem> problems = new ArrayList<>();
        assertDoesNotThrow(() -> PanelTags.validate("title", "\u00a7cShop", problems));
        assertEquals("format", problems.getFirst().code());
        assertDoesNotThrow(() -> MiniMessage.miniMessage().deserialize(MiniText.clean("\u00a7cShop")));
    }
}
