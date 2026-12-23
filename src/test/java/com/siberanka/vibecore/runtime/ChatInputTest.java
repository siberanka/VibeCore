package com.siberanka.vibecore.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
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
    void holdsChatForAShortWhileAfterAnAnswerOnly() {
        long[] now = {Long.MAX_VALUE - 1_000_000_000L};
        var window = new ChatInput.GraceWindow(() -> now[0]);
        UUID player = UUID.randomUUID();
        assertFalse(window.holds(player));
        window.open(player, 1500);
        assertTrue(window.holds(player));
        assertFalse(window.holds(UUID.randomUUID()));
        now[0] += 1_499_000_000L;
        assertTrue(window.holds(player));
        now[0] += 1_000_000L;
        assertFalse(window.holds(player));
        window.open(player, 0);
        assertFalse(window.holds(player));
        window.open(player, 1500);
        window.forget(player);
        assertFalse(window.holds(player));
    }

    @Test
    void boundsPatternsAndStopsExpensiveMatches() {
        assertThrows(IllegalArgumentException.class, () -> ChatInput.compilePattern("a".repeat(129)));
        var pattern = ChatInput.compilePattern("(a+)+$");
        var result = ChatInput.validate("a".repeat(255) + "!", 256, pattern);
        assertEquals("pattern-budget", result.problems().getFirst().code());
    }
}
