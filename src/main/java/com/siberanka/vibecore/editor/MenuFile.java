package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.validation.Problem;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;

/**
 * Layout edits to the text of a menu file. Only the lines an edit is about are
 * rewritten, so comments and formatting elsewhere stay. A file the editor
 * cannot change that safely (anchors, {@code items} written on one line) is
 * refused.
 */
public final class MenuFile {

    private static final int MAX_ITEMS = 54;

    /** The file cannot take this edit; the message says why. */
    public static final class Refused extends Exception {
        private static final long serialVersionUID = 1L;

        Refused(String reason) {
            super(reason);
        }
    }

    /** One item as the editor shows it. */
    public record Item(String key, String material, String name, boolean acts) {
    }

    /**
     * @param items     the item in each used slot
     * @param pageSlots slots of the paged region, which the editor leaves alone
     */
    public record Layout(String title, int rows, Map<Integer, Item> items, List<Integer> pageSlots) {
    }

    private MenuFile() {
    }

    public static String create(int rows) {
        return "schema-version: 1\ntitle: \"Menu\"\nrows: " + rows + "\nitems:\n";
    }

    public static Layout layout(String text) throws Refused {
        Map<String, Object> document = document(text);
        int rows = document.get("rows") instanceof Integer value ? value : 3;
        if (rows < 1 || rows > 6) {
            throw new Refused("rows must be 1 to 6");
        }
        Map<Integer, Item> items = new TreeMap<>();
        if (document.get("items") instanceof Map<?, ?> section) {
            for (Map.Entry<?, ?> entry : section.entrySet()) {
                if (!(entry.getValue() instanceof Map<?, ?> item)) {
                    throw new Refused("item " + entry.getKey() + " is not a section");
                }
                Item shown = new Item(String.valueOf(entry.getKey()), String.valueOf(item.get("material")),
                        item.get("name") instanceof String name ? name : null, item.containsKey("actions"));
                for (int slot : slots(item)) {
                    if (slot < 0 || slot >= rows * 9 || items.put(slot, shown) != null) {
                        throw new Refused("item " + entry.getKey() + " has a slot outside the menu or used twice");
                    }
                }
            }
        }
        List<Integer> pageSlots = new ArrayList<>();
        if (document.get("pages") instanceof Map<?, ?> pages) {
            List<Problem> problems = new ArrayList<>();
            pageSlots.addAll(com.siberanka.vibecore.menu.SlotRanges.parse("pages.slots", pages.get("slots"),
                    rows * 9, problems));
        }
        return new Layout(String.valueOf(document.getOrDefault("title", "")), rows, items, List.copyOf(pageSlots));
    }

    /** Moves the item in one slot to another; an item already there takes the old slot. */
    public static String move(String text, int from, int to) throws Refused {
        Layout layout = layout(text);
        Item moving = at(layout, from);
        check(layout, to);
        Item other = layout.items().get(to);
        if (from == to || other != null && other.key().equals(moving.key())) {
            return text;
        }
        String result = replaceSlot(text, moving.key(), from, to);
        return verified(other == null ? result : replaceSlot(result, other.key(), to, from));
    }

    /** Puts a separate copy of the item in one slot into an empty slot. */
    public static String copy(String text, int from, int to) throws Refused {
        Layout layout = layout(text);
        Item source = at(layout, from);
        empty(layout, to);
        Lines lines = new Lines(text);
        NodeTuple tuple = entry(text, source.key());
        int start = tuple.getKeyNode().getStartMark().getLine();
        int end = lines.blockEnd(start);
        List<String> block = new ArrayList<>(lines.lines.subList(start, end));
        String key = freeKey(text, source.key());
        block.set(0, block.get(0).replaceFirst("[\"']?" + java.util.regex.Pattern.quote(source.key()) + "[\"']?", key));
        lines.lines.addAll(end, block);
        String result = lines.text();
        return verified(setSlots(result, key, List.of(to)));
    }

    /** Empties a slot; an item left without slots is removed. */
    public static String delete(String text, int slot) throws Refused {
        Item item = at(layout(text), slot);
        List<Integer> slots = new ArrayList<>(slotsOf(text, item.key()));
        slots.remove(Integer.valueOf(slot));
        if (!slots.isEmpty()) {
            return verified(setSlots(text, item.key(), slots));
        }
        Lines lines = new Lines(text);
        int start = entry(text, item.key()).getKeyNode().getStartMark().getLine();
        lines.lines.subList(start, lines.blockEnd(start)).clear();
        return verified(lines.text());
    }

    /** Adds an item of a material to an empty slot. */
    public static String place(String text, int slot, String material) throws Refused {
        Layout layout = layout(text);
        empty(layout, slot);
        if (!material.matches("[a-z0-9_]{1,64}")) {
            throw new Refused("not a material");
        }
        MappingNode root = root(text);
        NodeTuple items = find(root, "items");
        Lines lines = new Lines(text);
        int at;
        String indent = "  ";
        if (items == null) {
            lines.trimEnd();
            lines.lines.add("items:");
            at = lines.lines.size();
        } else if (items.getValueNode() instanceof MappingNode mapping && !mapping.getValue().isEmpty()) {
            block(mapping);
            Node first = mapping.getValue().getFirst().getKeyNode();
            indent = " ".repeat(first.getStartMark().getColumn());
            at = lines.blockEnd(items.getKeyNode().getStartMark().getLine());
        } else {
            int line = items.getKeyNode().getStartMark().getLine();
            if (items.getValueNode().getEndMark().getLine() != line
                    && items.getValueNode() instanceof MappingNode) {
                throw new Refused("items is written in a way the editor cannot extend");
            }
            lines.lines.set(line, "items:");
            at = line + 1;
        }
        String key = freeKey(text, material.length() > 28 ? material.substring(0, 28) : material);
        lines.lines.addAll(at, List.of(indent + key + ":", indent + indent + "slot: " + slot,
                indent + indent + "material: " + material));
        return verified(lines.text());
    }

    public static String rows(String text, int rows) throws Refused {
        if (rows < 1 || rows > 6) {
            throw new Refused("rows must be 1 to 6");
        }
        Layout layout = layout(text);
        if (layout.items().keySet().stream().anyMatch(slot -> slot >= rows * 9)
                || layout.pageSlots().stream().anyMatch(slot -> slot >= rows * 9)) {
            throw new Refused("items would fall outside " + rows + " rows; move them first");
        }
        return verified(scalar(text, "rows", Integer.toString(rows)));
    }

    public static String title(String text, String title) throws Refused {
        if (title.isBlank() || title.length() > 512 || title.chars().anyMatch(Character::isISOControl)) {
            throw new Refused("a title is 1 to 512 characters on one line");
        }
        return verified(scalar(text, "title", "\"" + title.replace("\\", "\\\\").replace("\"", "\\\"") + "\""));
    }

    private static String scalar(String text, String key, String value) throws Refused {
        NodeTuple tuple = find(root(text), key);
        Lines lines = new Lines(text);
        if (tuple == null) {
            lines.lines.add(0, key + ": " + value);
            return lines.text();
        }
        Node node = tuple.getValueNode();
        if (!(node instanceof ScalarNode) || node.getStartMark().getLine() != node.getEndMark().getLine()
                || node.getAnchor() != null) {
            throw new Refused(key + " is written in a way the editor cannot change");
        }
        lines.replace(node.getStartMark().getLine(), node.getStartMark().getColumn(),
                node.getEndMark().getLine(), node.getEndMark().getColumn(), value);
        return lines.text();
    }

    private static Item at(Layout layout, int slot) throws Refused {
        Item item = layout.items().get(slot);
        if (item == null) {
            throw new Refused("the slot is empty");
        }
        return item;
    }

    private static void check(Layout layout, int slot) throws Refused {
        if (slot < 0 || slot >= layout.rows() * 9 || layout.pageSlots().contains(slot)) {
            throw new Refused("that slot belongs to the paged area or is outside the menu");
        }
    }

    private static void empty(Layout layout, int slot) throws Refused {
        check(layout, slot);
        if (layout.items().containsKey(slot)) {
            throw new Refused("the slot is taken");
        }
    }

    private static List<Integer> slots(Map<?, ?> item) {
        List<Integer> slots = new ArrayList<>();
        if (item.get("slot") instanceof Integer slot) {
            slots.add(slot);
        }
        if (item.get("slots") instanceof List<?> list) {
            list.forEach(value -> {
                if (value instanceof Integer slot) {
                    slots.add(slot);
                }
            });
        }
        return slots;
    }

    private static List<Integer> slotsOf(String text, String key) throws Refused {
        return document(text).get("items") instanceof Map<?, ?> items && items.get(key) instanceof Map<?, ?> item
                ? slots(item) : List.of();
    }

    private static String replaceSlot(String text, String key, int from, int to) throws Refused {
        List<Integer> slots = new ArrayList<>(slotsOf(text, key));
        slots.set(slots.indexOf(from), to);
        return setSlots(text, key, slots);
    }

    /** Rewrites the {@code slot} or {@code slots} entry of one item. */
    private static String setSlots(String text, String key, List<Integer> slots) throws Refused {
        if (!(entry(text, key).getValueNode() instanceof MappingNode item)) {
            throw new Refused("item " + key + " is not a section");
        }
        NodeTuple tuple = find(item, "slot");
        if (tuple == null) {
            tuple = find(item, "slots");
        }
        if (tuple == null) {
            throw new Refused("item " + key + " has no slot of its own");
        }
        Node value = tuple.getValueNode();
        // the end mark of a block list lies after it, so its last entry gives the end
        Node last = value instanceof SequenceNode list && !list.getValue().isEmpty()
                && list.getFlowStyle() == org.yaml.snakeyaml.DumperOptions.FlowStyle.BLOCK
                ? list.getValue().getLast() : value;
        String written = slots.size() == 1 ? "slot: " + slots.getFirst() : "slots: " + slots;
        Lines lines = new Lines(text);
        lines.replace(tuple.getKeyNode().getStartMark().getLine(), tuple.getKeyNode().getStartMark().getColumn(),
                last.getEndMark().getLine(), last.getEndMark().getColumn(), written);
        return lines.text();
    }

    private static String freeKey(String text, String wanted) throws Refused {
        Map<String, Object> items = new LinkedHashMap<>();
        if (document(text).get("items") instanceof Map<?, ?> section) {
            section.forEach((key, value) -> items.put(String.valueOf(key), value));
        }
        if (items.size() >= MAX_ITEMS) {
            throw new Refused("a menu holds at most " + MAX_ITEMS + " items");
        }
        String base = wanted.length() > 28 ? wanted.substring(0, 28) : wanted;
        String key = base;
        // YAML reads some bare words as true, false or null
        for (int number = 2; items.containsKey(key) || key.matches("y|n|yes|no|on|off|true|false|null|[0-9_-]*");
                number++) {
            key = base + "_" + number;
        }
        return key;
    }

    /** Refuses a result that no longer reads as a menu layout. */
    private static String verified(String text) throws Refused {
        layout(text);
        return text;
    }

    private static Map<String, Object> document(String text) throws Refused {
        List<Problem> problems = new ArrayList<>();
        Map<String, Object> document = CoreStateLoader.parseYaml(text, "menu", problems);
        if (document == null) {
            throw new Refused("the file is not valid YAML");
        }
        return document;
    }

    private static MappingNode root(String text) throws Refused {
        try {
            if (new Yaml().compose(new StringReader(text)) instanceof MappingNode root) {
                return root;
            }
        } catch (YAMLException invalid) {
            throw new Refused("the file is not valid YAML");
        }
        throw new Refused("the file is not a menu");
    }

    private static NodeTuple find(MappingNode mapping, String key) {
        return mapping.getValue().stream()
                .filter(tuple -> tuple.getKeyNode() instanceof ScalarNode scalar && scalar.getValue().equals(key))
                .findFirst().orElse(null);
    }

    private static NodeTuple entry(String text, String key) throws Refused {
        NodeTuple items = find(root(text), "items");
        if (items == null || !(items.getValueNode() instanceof MappingNode mapping)) {
            throw new Refused("there are no items");
        }
        block(mapping);
        NodeTuple entry = find(mapping, key);
        if (entry == null || entry.getValueNode().getAnchor() != null) {
            throw new Refused("item " + key + " is shared through an anchor");
        }
        return entry;
    }

    private static void block(MappingNode items) throws Refused {
        if (items.getFlowStyle() == org.yaml.snakeyaml.DumperOptions.FlowStyle.FLOW || items.getAnchor() != null) {
            throw new Refused("items is written on one line or uses an anchor");
        }
    }

    /** The text as lines, keeping its line endings. */
    static final class Lines {

        private final List<String> lines;
        private final String end;

        Lines(String text) {
            end = text.contains("\r\n") ? "\r\n" : "\n";
            lines = new ArrayList<>(text.lines().toList());
        }

        List<String> lines() {
            return lines;
        }

        String text() {
            return String.join(end, lines) + end;
        }

        /** The line after the block that starts on {@code start}: everything indented deeper belongs to it. */
        int blockEnd(int start) {
            int indent = indent(lines.get(start));
            int after = start + 1;
            for (int line = start + 1; line < lines.size(); line++) {
                if (lines.get(line).isBlank()) {
                    continue;
                }
                if (indent(lines.get(line)) <= indent) {
                    break;
                }
                after = line + 1;
            }
            return after;
        }

        void trimEnd() {
            while (!lines.isEmpty() && lines.getLast().isBlank()) {
                lines.removeLast();
            }
        }

        /** Replaces a span given by lines and code point columns. */
        void replace(int fromLine, int fromColumn, int toLine, int toColumn, String value) {
            String first = lines.get(fromLine);
            String last = lines.get(toLine);
            String joined = first.substring(0, first.offsetByCodePoints(0, fromColumn)) + value
                    + last.substring(last.offsetByCodePoints(0, toColumn));
            lines.subList(fromLine, toLine + 1).clear();
            lines.add(fromLine, joined);
        }

        private static int indent(String line) {
            int indent = 0;
            while (indent < line.length() && line.charAt(indent) == ' ') {
                indent++;
            }
            return indent;
        }
    }
}
