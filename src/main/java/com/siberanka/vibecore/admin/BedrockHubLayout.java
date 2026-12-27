package com.siberanka.vibecore.admin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Maps a hub page to the parts of a button form, without server types: a
 * button with actions becomes a choice, one without becomes text above, and
 * click hints, which speak of a mouse, are left out.
 */
final class BedrockHubLayout {

    /** One action of a button and the message key of the click it stands for on Java. */
    record Click(String key, HubModel.Action action) {
    }

    record Entry(String label, String detail, List<Click> clicks) {
        /** The name alone, for a form title: the label carries the first description line under it. */
        String name() {
            int end = label.indexOf('\n');
            return end < 0 ? label : label.substring(0, end);
        }
    }

    record Result(String content, List<Entry> entries) {
    }

    private BedrockHubLayout() {
    }

    static List<Click> clicks(HubModel.Button button) {
        List<Click> clicks = new ArrayList<>();
        add(clicks, "left", button.left());
        add(clicks, "right", button.right());
        add(clicks, "shift-left", button.shift());
        add(clicks, "drop", button.drop());
        return clicks;
    }

    private static void add(List<Click> clicks, String key, HubModel.Action action) {
        if (action != null) {
            clicks.add(new Click(key, action));
        }
    }

    private static boolean hint(HubModel.Label line) {
        return line.key() != null && (line.key().startsWith("hub.hint.") || line.key().startsWith("hub.click.")
                || line.key().equals("hub.open") || line.key().equals("hub.module.toggle"));
    }

    static Result of(List<HubModel.Button> buttons, boolean home, Function<HubModel.Label, String> text) {
        List<Entry> entries = new ArrayList<>();
        StringBuilder content = new StringBuilder();
        for (HubModel.Button button : buttons.stream()
                .sorted(java.util.Comparator.comparingInt(HubModel.Button::slot)).toList()) {
            // on the home page the module panes repeat what the tile above them offers
            if (home && button.icon().endsWith("_stained_glass_pane")) {
                continue;
            }
            String name = text.apply(button.name());
            List<Click> clicks = clicks(button);
            List<String> lines = button.lore().stream().filter(line -> !hint(line)).map(text).toList();
            if (clicks.isEmpty()) {
                content.append(content.isEmpty() ? "" : "\n").append(name);
                lines.forEach(line -> content.append("\n  ").append(line));
            } else {
                String label = lines.isEmpty() ? name : name + "\n" + lines.getFirst();
                entries.add(new Entry(label, String.join("\n",
                        button.lore().stream().map(text).toList()), clicks));
            }
        }
        return new Result(content.toString(), List.copyOf(entries));
    }
}
