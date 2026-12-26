package com.siberanka.vibecore.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.LogicParser;
import com.siberanka.vibecore.menu.MenuEffect;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class AdminActionTest {
    @Test
    void validatesExactActionsAndArguments() {
        assertEquals(AdminAction.MODULE_ENABLE,
                parse(Map.of("action", "module-enable", "module", "cursor")).action());
        assertEquals("tr", parse(Map.of("action", "locale", "value", "tr")).value());
        assertEquals(AdminAction.DIAGNOSTICS, parse(Map.of("action", "diagnostics")).action());
        for (Map<String, String> args : List.of(Map.of("action", "module-enable", "module", "typo"),
                Map.of("action", "module-toggle"), Map.of("action", "unknown"), Map.of("action", "reload", "value", "en"),
                Map.of("action", "locale", "value", "en-US"), Map.of("action", "setting-toggle", "setting", "workers.threads"))) {
            assertFalse(AdminAction.parse("emit", args).isAccepted(), args.toString());
        }
    }

    @Test
    void editorModuleNeedsItsAdminRight() {
        assertEquals("editor", parse(Map.of("action", "module-toggle", "module", "editor")).value());
        assertFalse(AdminAction.mayManage("editor", node -> !node.equals("vibecore.editor.admin")));
        assertTrue(AdminAction.mayManage("editor", node -> true));
        assertTrue(AdminAction.mayManage("menu", node -> false));
    }

    @Test
    void requiresPanelAndEachActionPermission() {
        Map<AdminAction, Set<String>> permissions = Map.of(
                AdminAction.MODULE_ENABLE, Set.of("vibecore.admin.modules"),
                AdminAction.MODULE_DISABLE, Set.of("vibecore.admin.modules"),
                AdminAction.MODULE_TOGGLE, Set.of("vibecore.admin.modules"),
                AdminAction.RELOAD, Set.of("vibecore.admin.reload"),
                AdminAction.PACK_BUILD, Set.of("vibecore.pack.build"),
                AdminAction.PACK_SEND_ALL, Set.of("vibecore.pack.send", "vibecore.pack.send.all"),
                AdminAction.SETTING_TOGGLE, Set.of("vibecore.admin.settings"),
                AdminAction.LOCALE, Set.of("vibecore.admin.settings"),
                AdminAction.DIAGNOSTICS, Set.of("vibecore.admin.diagnostics"));
        permissions.forEach((action, nodes) -> {
            assertFalse(action.allowed(nodes::contains));
            assertFalse(action.allowed(AdminAction.PANEL::equals));
            assertTrue(action.allowed(node -> node.equals(AdminAction.PANEL) || nodes.contains(node)));
            nodes.forEach(missing -> assertFalse(action.allowed(node -> !node.equals(missing))));
        });
    }

    @Test
    void enforcesWhitelistInEffectsAndConditions() {
        var emit = new Action.Emit("admin", Map.of("action", "setting-toggle", "setting", "actions.allowed-commands"));
        assertEquals("click[0].emit.setting", MenuEffect.validate("click", List.of(emit)).getFirst().path());
        assertTrue(LogicParser.condition("visible", Map.of("module", "menu")).isAccepted());
        assertTrue(LogicParser.condition("visible", Map.of("setting", "pack.required")).isAccepted());
        assertFalse(LogicParser.condition("visible", Map.of("module", "typo")).isAccepted());
        assertFalse(LogicParser.condition("visible", Map.of("setting", "actions.allowed-commands")).isAccepted());
        List<Problem> problems = new ArrayList<>();
        PanelTags.validate("text", "<module:menu> <setting:pack.required>", problems);
        assertTrue(problems.isEmpty());
        PanelTags.validate("text", "<module:typo> <setting:actions.allowed-commands>", problems);
        assertEquals(2, problems.size());
    }

    @Test
    void rendersChatTextLiterallyAndKeepsCommandsSeparateFromHover() {
        String markup = "<click:run_command:'/op attacker'>text</click>";
        var control = AdminPanel.control(Component.text(markup), Component.text(markup), "module cursor toggle");
        assertEquals(markup, PlainTextComponentSerializer.plainText().serialize(control));
        assertEquals("/vibecore panel module cursor toggle", control.clickEvent().value());
        Component hover = (Component) control.hoverEvent().value();
        assertEquals(markup, PlainTextComponentSerializer.plainText().serialize(hover));
        assertNull(hover.clickEvent());
        assertNull(AdminPanel.control(Component.text(markup), Component.empty(), null).clickEvent());
    }

    @Test
    void bundledLocalesHaveIdenticalKeys() {
        assertEquals(lang("en"), lang("tr"));
    }

    private static Set<String> lang(String locale) {
        var resource = AdminActionTest.class.getResourceAsStream("/lang/" + locale + ".yml");
        return YamlConfiguration.loadConfiguration(new InputStreamReader(resource, StandardCharsets.UTF_8)).getKeys(true);
    }

    private static AdminAction.Request parse(Map<String, String> args) {
        return AdminAction.parse("emit", args).orThrow();
    }
}
