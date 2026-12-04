package com.siberanka.vibecore.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.project.Identifier;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class MenuArgumentsTest {

    private static String render(String template, MenuArguments arguments) {
        Component component = MiniMessage.miniMessage().deserialize(MenuArguments.rewrite(template), arguments.resolver());
        assertNull(component.clickEvent());
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    private static MenuArguments of(String... words) {
        return MenuArguments.sanitize(List.of(words)).orThrow();
    }

    @Test
    void acceptsPlainWords() {
        MenuArguments arguments = of("weapons", "İstanbul", "x_1");
        assertEquals("weapons İstanbul x_1", arguments.joined());
        assertEquals("", arguments.arg(4));
        assertTrue(MenuArguments.sanitize(List.of()).isAccepted());
    }

    @Test
    void rejectsUnsafeOrOversizedWords() {
        assertFalse(MenuArguments.sanitize(List.of("a".repeat(65))).isAccepted());
        assertTrue(MenuArguments.sanitize(List.of("a".repeat(64))).isAccepted());
        assertFalse(MenuArguments.sanitize(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")).isAccepted());
        assertTrue(MenuArguments.sanitize(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9")).isAccepted());
        for (String bad : new String[] {"a\nb", "a\u0000b", "a\u001bb", "\u00a7cred", "zero\u200bwidth", "rtl\u202eoverride",
                ""}) {
            assertFalse(MenuArguments.sanitize(List.of(bad)).isAccepted(), bad);
        }
    }

    @Test
    void placeholdersAreSubstitutedAsPlainText() {
        MenuArguments arguments = of("one", "two");
        assertEquals("Shop one/two [] one two", render("Shop {arg1}/{arg2} [{arg3}] {args}", arguments));
        assertEquals("none: []", render("none: [{arg1}]", MenuArguments.NONE));
        assertEquals("{arg0} {arg10} {ARG1} {args", render("{arg0} {arg10} {ARG1} {args", arguments));
    }

    @Test
    void tagsInArgumentsAreNeverInterpreted() {
        MenuArguments arguments = of("<click:run_command:/op", "x>", "<red>hi</red>", "</gold>");
        String text = render("<gold>{args}</gold>", arguments);
        assertEquals("<click:run_command:/op x> <red>hi</red> </gold>", text);
        assertEquals("<red>hi</red>", render("{arg3}", arguments));
    }

    @Test
    void argumentsNeverReachCommandTemplates() {
        Result<CommandTemplate> template = CommandTemplate.parse("run", "give <player> diamond {arg1}");
        assertFalse(template.isAccepted());
        assertEquals("placeholder", template.problems().getFirst().code());
        assertFalse(CommandTemplate.parse("run", "say {args}").isAccepted());
    }

    @Test
    void openCommandNamesFollowTheFormat() {
        assertTrue(OpenCommandNames.validName("shop"));
        assertTrue(OpenCommandNames.validName("a_b-9"));
        assertTrue(OpenCommandNames.validName("a".repeat(32)));
        assertFalse(OpenCommandNames.validName("a".repeat(33)));
        for (String bad : new String[] {"", "Shop", "/shop", "sh op", "shop:x", "mağaza", "a.b"}) {
            assertFalse(OpenCommandNames.validName(bad), bad);
        }
    }

    @Test
    void detectsCollisions() {
        Identifier shop = new Identifier("vibecore", "shop");
        Identifier bank = new Identifier("vibecore", "bank");
        Map<Identifier, List<String>> declared = Map.of(shop, List.of("shop", "market", "vc"),
                bank, List.of("bank", "market", "give"));
        List<Problem> problems = OpenCommandNames.conflicts(declared, "give"::equals);
        assertEquals(3, problems.size(), problems.toString());
        assertEquals(Set.of("menus/shop.yml", "menus/bank.yml"),
                Set.copyOf(problems.stream().map(Problem::path).toList()));
        assertTrue(problems.stream().anyMatch(problem -> problem.detail().contains("VibeCore command")));
        assertTrue(problems.stream().anyMatch(problem -> problem.detail().contains("already the command of menu")));
        assertTrue(problems.stream().anyMatch(problem -> problem.detail().contains("already exists on this server")));
        assertTrue(OpenCommandNames.conflicts(Map.of(shop, List.of("shop")), name -> false).isEmpty());
    }
}
