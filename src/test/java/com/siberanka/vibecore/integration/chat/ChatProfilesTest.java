package com.siberanka.vibecore.integration.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.logic.Facts;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ChatProfilesTest {

    @Test
    void colourCodesAreRemovedForPlainValues() {
        assertEquals("[VIP] Steve", ChatProfiles.plain("&6[&lVIP&r&6] §fSteve"));
        assertEquals("Admin", ChatProfiles.plain("&#ff0000Admin"));
        assertEquals("Admin", ChatProfiles.plain("§x§f§f§0§0§0§0Admin"));
        assertEquals("A & B", ChatProfiles.plain("A & B"));
    }

    @Test
    void theNewDataNamesAreKnownToConditions() {
        assertTrue(Facts.DATA.keySet().containsAll(Set.of("balance", "group", "prefix", "suffix")));
    }
}
