package com.siberanka.vibecore.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.bedrock.FormModel;
import com.siberanka.vibecore.bedrock.FormText;
import com.siberanka.vibecore.logic.Action;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.junit.jupiter.api.Test;

class MenuFormsTest {

    private static MenuItem item(String key, ClickChannel... clicks) {
        Map<ClickChannel, List<Action>> actions = new java.util.EnumMap<>(ClickChannel.class);
        for (ClickChannel click : clicks) {
            actions.put(click, List.of(new Action.Emit("close", Map.of())));
        }
        ItemLook look = new ItemLook("stone", 1, null, List.of(), null, null, null, null, null);
        return new MenuItem(key, List.of(0), look, null, List.of(), actions);
    }

    private static MenuForms.Entry entry(int slot, String name, List<String> lore, ClickChannel... clicks) {
        MenuItem item = item("i" + slot, clicks);
        return new MenuForms.Entry(slot, item, name, lore, MenuForms.clicks(item));
    }

    @Test
    void showsClickableItemsAsButtonsAndTheRestAsText() {
        var page = MenuForms.menu("Farm", List.of(
                entry(0, "Balance", List.of("12 coins")),
                entry(1, "Wheat", List.of("", "Buy 4", "Sell 2"), ClickChannel.RIGHT, ClickChannel.LEFT),
                entry(2, "Close", List.of(), ClickChannel.LEFT),
                entry(3, " ", List.of("ignored"))));
        assertEquals("Balance\n12 coins", page.form().content());
        assertEquals(List.of("Wheat\nBuy 4", "Close"), page.form().buttons());
        assertEquals(List.of(1, 2), page.buttons().stream().map(MenuForms.Entry::slot).toList());

        var choice = MenuForms.clicks(page.buttons().getFirst(), ClickChannel::key, "back");
        assertEquals("Wheat", choice.title());
        assertEquals(List.of("left", "right", "back"), choice.buttons());
    }

    @Test
    void keepsAFormWithinItsSizes() {
        List<MenuForms.Entry> many = new ArrayList<>();
        for (int slot = 0; slot < 80; slot++) {
            many.add(entry(slot, "n".repeat(200), List.of(), ClickChannel.LEFT));
        }
        var page = MenuForms.menu("t".repeat(100), many);
        assertEquals(FormModel.MAX_BUTTONS, page.buttons().size());
        assertEquals(FormModel.MAX_BUTTONS, page.form().buttons().size());
        assertEquals(FormModel.MAX_TITLE, page.form().title().length());
        assertEquals(FormModel.MAX_BUTTON, page.form().buttons().getFirst().length());
        var cut = new FormModel("a".repeat(FormModel.MAX_TITLE - 2) + "\ud83d\ude00xx", "", List.of());
        assertTrue(cut.title().codePoints().noneMatch(point -> point >= 0xd800 && point <= 0xdfff));
    }

    @Test
    void writesTextWithoutPackCharactersActionsOrTranslationKeys() {
        Component text = Component.text("Buy ", NamedTextColor.GREEN)
                .append(Component.text("\ue001\ue002").font(Key.key("vibecore", "glyphs")))
                .append(Component.translatable("block.minecraft.oak_log", TextColor.color(0xfefefe)))
                .clickEvent(ClickEvent.runCommand("/op me"));
        String written = FormText.of(text);
        assertEquals("\u00a7aBuy \u00a7fOak Log", written);
        assertEquals("Oak Log", FormText.readable("block.minecraft.oak_log"));
    }

    @Test
    void acceptsOnlyTheLatestFormOfAnOpenSession() {
        var session = new MenuSession(java.util.UUID.randomUUID(), new MenuDefinition(
                new com.siberanka.vibecore.project.Identifier("vibecore", "m"), "t", 1, null, null, List.of(),
                List.of(), List.of()), MenuArguments.NONE, null);
        int first = session.nextForm();
        assertTrue(session.awaits(first));
        int second = session.nextForm();
        assertEquals(false, session.awaits(first));
        assertTrue(session.awaits(second));
        session.close();
        assertEquals(false, session.awaits(second));
    }
}
