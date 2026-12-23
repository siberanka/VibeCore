package com.siberanka.vibecore.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ChatInputTest {
    @Test
    void stripsMarkupBeforeMatchingAndStoringText() {
        var pattern = ChatInput.compilePattern("[A-Za-z]{1,16}");
        assertEquals("Name", ChatInput.validate("<gold>&aN\u00a7ba<glyph:private>me</gold>", 64, pattern).orThrow());
        assertFalse(ChatInput.validate("Name42", 64, pattern).isAccepted());
        assertFalse(ChatInput.validate("<bold>X</bold>", 4, pattern).isAccepted());
        assertTrue(ChatInput.cancelled("CANCEL"));
        assertTrue(ChatInput.cancelled("iptal"));
    }

    @Test
    void boundsPatternsAndStopsExpensiveMatches() {
        assertThrows(IllegalArgumentException.class, () -> ChatInput.compilePattern("a".repeat(129)));
        var pattern = ChatInput.compilePattern("(a+)+$");
        var result = ChatInput.validate("a".repeat(255) + "!", 256, pattern);
        assertEquals("pattern-budget", result.problems().getFirst().code());
    }
}
