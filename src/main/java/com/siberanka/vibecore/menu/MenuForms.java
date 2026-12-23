package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.bedrock.FormModel;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Function;

/**
 * Turns what a menu shows into button forms. The forms are a view only: a
 * button leads back to a slot and a click kind, and the click then runs
 * through the same checks as a click in the inventory.
 */
final class MenuForms {
    private MenuForms() {
    }

    /** One thing the viewer can currently see, in slot order. */
    record Entry(int slot, MenuItem item, String name, List<String> lore, List<ClickChannel> clicks) {
    }

    /** A form and, for each of its buttons, the entry behind it. */
    record Page(FormModel form, List<Entry> buttons) {
    }

    static List<ClickChannel> clicks(MenuItem item) {
        return List.copyOf(item.actions().entrySet().stream().filter(entry -> !entry.getValue().isEmpty())
                .map(entry -> entry.getKey())
                .collect(() -> EnumSet.noneOf(ClickChannel.class), EnumSet::add, EnumSet::addAll));
    }

    /** Items with actions become buttons; the rest is shown as text above them. */
    static Page menu(String title, List<Entry> entries) {
        List<Entry> buttons = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        StringBuilder content = new StringBuilder();
        for (Entry entry : entries) {
            if (entry.clicks().isEmpty()) {
                if (!entry.name().isBlank()) {
                    content.append(content.isEmpty() ? "" : "\n").append(entry.name());
                    entry.lore().stream().filter(line -> !line.isBlank())
                            .forEach(line -> content.append('\n').append(line));
                }
            } else if (buttons.size() < FormModel.MAX_BUTTONS) {
                buttons.add(entry);
                labels.add(entry.name() + entry.lore().stream().filter(line -> !line.isBlank()).findFirst()
                        .map(line -> "\n" + line).orElse(""));
            }
        }
        return new Page(new FormModel(title, content.toString(), labels), List.copyOf(buttons));
    }

    /**
     * Bedrock has one kind of click, so an item that reacts to several asks
     * which one is meant. The last button goes back.
     */
    static FormModel clicks(Entry entry, Function<ClickChannel, String> label, String back) {
        List<String> buttons = new ArrayList<>(entry.clicks().stream().map(label).toList());
        buttons.add(back);
        return new FormModel(entry.name(), String.join("\n", entry.lore()), buttons);
    }
}
