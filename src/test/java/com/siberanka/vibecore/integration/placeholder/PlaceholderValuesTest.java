package com.siberanka.vibecore.integration.placeholder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.badge.BadgeCatalog;
import com.siberanka.vibecore.pack.GlyphIndex;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableValue;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlaceholderValuesTest {

    private static final UUID PLAYER = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();
    private VariableStore store;
    private GlyphIndex glyphs;
    private PlaceholderValues values;

    private static VariableDefinition define(String key, String type, String scope) {
        return VariableDefinition.read(Map.of("key", key, "type", type, "scope", scope)).orThrow();
    }

    private static Identifier key(String path) {
        return new Identifier("vibecore", path);
    }

    @BeforeEach
    void setUp() {
        store = VariableStore.create(List.of(
                define("coins", "number", "persistent-player"),
                define("vip", "boolean", "online-player"),
                define("motd", "text", "persistent-global"),
                define("draft", "text", "session")), 16).orThrow();
        glyphs = new GlyphIndex();
        glyphs.update(Map.of("crown", 0xE000));
        BadgeCatalog badges = new BadgeCatalog(Map.of(key("vip"),
                new BadgeCatalog.Badge(key("vip"), "crown", "VIP", "Supporter")));
        values = new PlaceholderValues(() -> store, glyphs, () -> Optional.of(badges));
    }

    @Test
    void playerVariablesResolveForThatPlayerOnly() {
        store.set(key("coins"), VariableContext.player(PLAYER), VariableValue.number(42)).orThrow();
        assertEquals(Optional.of("42"), values.resolve(PLAYER, "var_coins"));
        assertEquals(Optional.of("42"), values.resolve(PLAYER, "var_vibecore:coins"));
        assertEquals(Optional.of("0"), values.resolve(OTHER, "var_coins"));
        assertEquals(Optional.of("false"), values.resolve(PLAYER, "var_vip"));
        assertEquals(Optional.empty(), values.resolve(null, "var_coins"));
    }

    @Test
    void globalVariablesResolveWithoutPlayer() {
        store.set(key("motd"), VariableContext.GLOBAL, VariableValue.text("Hello")).orThrow();
        assertEquals(Optional.of("Hello"), values.resolve(null, "var_motd"));
        assertEquals(Optional.of("Hello"), values.resolve(PLAYER, "var_motd"));
    }

    @Test
    void sessionVariablesAreNeverOffered() {
        assertEquals(Optional.empty(), values.resolve(PLAYER, "var_draft"));
    }

    @Test
    void glyphsAndBadges() {
        String crown = new String(Character.toChars(0xE000));
        assertEquals(Optional.of(crown), values.resolve(PLAYER, "glyph_crown"));
        assertEquals(Optional.of(crown), values.resolve(null, "badge_vip"));
        assertEquals(Optional.of("VIP"), values.resolve(null, "badgename_vip"));
        assertEquals(Optional.empty(), values.resolve(null, "badge_missing"));
        assertEquals(Optional.empty(), values.resolve(null, "glyph_missing"));
    }

    @Test
    void malformedOrUnknownParamsAreIgnored() {
        for (String params : new String[] {null, "", "var", "var_", "_coins", "nope_coins", "var_../../x",
                "var_COINS", "var_unknown", "var_" + "a".repeat(PlaceholderValues.MAX_PARAMS)}) {
            assertTrue(values.resolve(PLAYER, params).isEmpty(), String.valueOf(params));
        }
    }

    @Test
    void stoppedStoreAndDisabledBadgesResolveNothing() {
        PlaceholderValues stopped = new PlaceholderValues(() -> null, glyphs, Optional::empty);
        assertTrue(stopped.resolve(PLAYER, "var_coins").isEmpty());
        assertTrue(stopped.resolve(PLAYER, "badge_vip").isEmpty());
    }
}
