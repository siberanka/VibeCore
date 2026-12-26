package com.siberanka.vibecore.editor;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;

/**
 * Sets or removes one value in the text of a YAML file, rewriting only the lines that value occupies, so comments
 * elsewhere stay. The result is read again and compared with the intended document; anything else is refused.
 * Files with anchors are refused.
 */
public final class YamlEdit {

    private YamlEdit() {
    }

    /**
     * @param path  mapping keys ({@link String}) and list positions ({@link Integer})
     * @param value the new value, or null to remove the entry
     */
    public static String set(String text, List<Object> path, Object value) throws MenuFile.Refused {
        Node root;
        Object document;
        try {
            root = new Yaml().compose(new StringReader(text));
            document = load(text);
        } catch (YAMLException invalid) {
            throw new MenuFile.Refused("the file is not valid YAML");
        }
        if (!(root instanceof MappingNode) || path.isEmpty()) {
            throw new MenuFile.Refused("the file cannot be changed this way");
        }
        refuseAnchors(root);
        Object expected = apply(document, path, value);
        MenuFile.Lines lines = new MenuFile.Lines(text);
        rewrite(lines, root, expected, document, path, value);
        String result = lines.text();
        try {
            if (!Objects.equals(load(result), expected)) {
                throw new MenuFile.Refused("this part of the file is written in a way the editor cannot change");
            }
        } catch (YAMLException broken) {
            throw new MenuFile.Refused("this part of the file is written in a way the editor cannot change");
        }
        return result;
    }

    /**
     * Adds an entry at the end of a list, in block style, leaving the lines of the other entries as they are.
     * A missing or one-line list is written out as a block list.
     */
    public static String append(String text, List<Object> path, Object value) throws MenuFile.Refused {
        List<Object> all = new ArrayList<>(get(text, path) instanceof List<?> list ? list : List.of());
        all.add(value);
        Node node = node(text, path);
        if (node == null) {
            text = set(text, path, List.of());
            node = node(text, path);
        }
        if (!(node instanceof SequenceNode sequence)) {
            throw new MenuFile.Refused(path.getLast() + " is not a list");
        }
        MenuFile.Lines lines = new MenuFile.Lines(text);
        if (sequence.getFlowStyle() != DumperOptions.FlowStyle.FLOW && !sequence.getValue().isEmpty()) {
            int column = sequence.getStartMark().getColumn();
            lines.lines().addAll(endLine(node) + 1, block(List.of(value), column));
        } else {
            // the list starts on its own line below the key
            int line = node.getStartMark().getLine();
            String before = lines.lines().get(line).substring(0, lines.lines().get(line)
                    .offsetByCodePoints(0, node.getStartMark().getColumn()));
            int column = before.length() - before.stripLeading().length() + 2;
            replace(lines, node, "\n" + String.join("\n", block(all, column)));
            lines.lines().set(line, lines.lines().get(line).stripTrailing());
        }
        return checked(lines.text(), apply(load(text), path, all));
    }

    /** Swaps two entries of a list; the comments around them stay where they are. */
    public static String swap(String text, List<Object> path, int first, int second) throws MenuFile.Refused {
        if (!(get(text, path) instanceof List<?> list) || first < 0 || second < 0 || first >= list.size()
                || second >= list.size()) {
            throw new MenuFile.Refused("there is no entry at that position");
        }
        List<Object> swapped = new ArrayList<>(list);
        java.util.Collections.swap(swapped, first, second);
        if (first == second) {
            return text;
        }
        Node node = node(text, path);
        if (node instanceof SequenceNode sequence && sequence.getFlowStyle() != DumperOptions.FlowStyle.FLOW) {
            MenuFile.Lines lines = new MenuFile.Lines(text);
            int low = Math.min(first, second);
            int high = Math.max(first, second);
            int[] a = range(lines, sequence.getValue().get(low));
            int[] b = range(lines, sequence.getValue().get(high));
            if (a != null && b != null) {
                List<String> upper = new ArrayList<>(lines.lines().subList(a[0], a[1]));
                List<String> lower = new ArrayList<>(lines.lines().subList(b[0], b[1]));
                lines.lines().subList(b[0], b[1]).clear();
                lines.lines().addAll(b[0], upper);
                lines.lines().subList(a[0], a[1]).clear();
                lines.lines().addAll(a[0], lower);
                return checked(lines.text(), apply(load(text), path, swapped));
            }
        }
        return set(text, path, swapped);
    }

    /** The lines of a block list entry that starts with its own dash, as from and to (exclusive). */
    private static int[] range(MenuFile.Lines lines, Node entry) {
        int line = entry.getStartMark().getLine();
        String before = lines.lines().get(line).substring(0, lines.lines().get(line)
                .offsetByCodePoints(0, entry.getStartMark().getColumn()));
        return before.strip().equals("-") ? new int[] {line, endLine(entry) + 1} : null;
    }

    private static Node node(String text, List<Object> path) throws MenuFile.Refused {
        try {
            Node node = new Yaml().compose(new StringReader(text));
            for (Object step : path) {
                if (node instanceof MappingNode mapping) {
                    node = mapping.getValue().stream().filter(entry -> entry.getKeyNode() instanceof ScalarNode key
                            && key.getValue().equals(String.valueOf(step))).map(NodeTuple::getValueNode)
                            .findFirst().orElse(null);
                } else if (node instanceof SequenceNode sequence && step instanceof Integer index
                        && index >= 0 && index < sequence.getValue().size()) {
                    node = sequence.getValue().get(index);
                } else {
                    return null;
                }
            }
            return node;
        } catch (YAMLException invalid) {
            throw new MenuFile.Refused("the file is not valid YAML");
        }
    }

    private static List<String> block(List<?> entries, int column) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setWidth(Integer.MAX_VALUE);
        options.setSplitLines(false);
        options.setAllowUnicode(true);
        String indent = " ".repeat(column);
        return new Yaml(options).dump(entries).stripTrailing().lines().map(line -> indent + line).toList();
    }

    private static String checked(String result, Object expected) throws MenuFile.Refused {
        try {
            if (Objects.equals(load(result), expected)) {
                return result;
            }
        } catch (YAMLException broken) {
            // refused below
        }
        throw new MenuFile.Refused("this part of the file is written in a way the editor cannot change");
    }

    /** The value at a path of the file, or null. */
    public static Object get(String text, List<Object> path) throws MenuFile.Refused {
        try {
            Object value = load(text);
            for (Object step : path) {
                value = child(value, step);
            }
            return value;
        } catch (YAMLException invalid) {
            throw new MenuFile.Refused("the file is not valid YAML");
        }
    }

    private static Object load(String text) {
        return new Yaml(new SafeConstructor(new LoaderOptions())).load(text);
    }

    private static Object child(Object value, Object step) {
        if (value instanceof Map<?, ?> map) {
            return map.get(step);
        }
        return value instanceof List<?> list && step instanceof Integer index && index >= 0 && index < list.size()
                ? list.get(index) : null;
    }

    /** A copy of {@code document} with the change made. */
    private static Object apply(Object document, List<Object> path, Object value) throws MenuFile.Refused {
        Object step = path.getFirst();
        boolean last = path.size() == 1;
        if (step instanceof Integer index) {
            if (!(document instanceof List<?> list) || index < 0 || index >= list.size()) {
                throw new MenuFile.Refused("there is no entry at that position");
            }
            List<Object> copy = new ArrayList<>(list);
            if (last && value == null) {
                copy.remove((int) index);
            } else {
                copy.set(index, last ? value : apply(copy.get(index), path.subList(1, path.size()), value));
            }
            return copy;
        }
        if (document != null && !(document instanceof Map<?, ?>)) {
            throw new MenuFile.Refused(step + " is not inside a section");
        }
        Map<Object, Object> copy = new LinkedHashMap<>();
        if (document instanceof Map<?, ?> map) {
            copy.putAll(map);
        }
        if (last && value == null) {
            copy.remove(step);
        } else {
            copy.put(step, last ? value : apply(copy.get(step), path.subList(1, path.size()), value));
        }
        return copy;
    }

    private static void rewrite(MenuFile.Lines lines, Node node, Object expected, Object old, List<Object> path,
                                Object value) throws MenuFile.Refused {
        Object step = path.getFirst();
        boolean last = path.size() == 1;
        NodeTuple tuple = null;
        Node next = null;
        if (node instanceof MappingNode mapping) {
            tuple = mapping.getValue().stream().filter(entry -> entry.getKeyNode() instanceof ScalarNode key
                    && key.getValue().equals(String.valueOf(step))).findFirst().orElse(null);
            next = tuple == null ? null : tuple.getValueNode();
        } else if (node instanceof SequenceNode sequence && step instanceof Integer index) {
            next = sequence.getValue().get(index);
        }
        boolean flow = node instanceof MappingNode mapping && mapping.getFlowStyle() == DumperOptions.FlowStyle.FLOW
                || node instanceof SequenceNode sequence && sequence.getFlowStyle() == DumperOptions.FlowStyle.FLOW;
        if (!last && next != null && (next instanceof MappingNode || next instanceof SequenceNode)) {
            rewrite(lines, next, child(expected, step), child(old, step), path.subList(1, path.size()), value);
            return;
        }
        if (next != null && !(last && value == null)) {
            replace(lines, next, render(child(expected, step), next));
            return;
        }
        if (flow) {
            replace(lines, node, flow(expected));
            return;
        }
        if (next == null) {
            if (value == null) {
                return;
            }
            insert(lines, node, String.valueOf(step), child(expected, step));
            return;
        }
        // removing an entry of a block collection: whole lines, which must hold nothing else
        Node first = tuple != null ? tuple.getKeyNode() : next;
        int line = first.getStartMark().getLine();
        String before = lines.lines().get(line).substring(0, lines.lines().get(line)
                .offsetByCodePoints(0, first.getStartMark().getColumn())).strip();
        boolean only = node instanceof MappingNode mapping ? mapping.getValue().size() == 1
                : ((SequenceNode) node).getValue().size() == 1;
        if (only) {
            replace(lines, node, flow(expected));
        } else if (before.equals(node instanceof SequenceNode ? "-" : "")) {
            lines.lines().subList(line, endLine(next) + 1).clear();
        } else {
            throw new MenuFile.Refused("the first entry of a list item cannot be removed");
        }
    }

    private static void insert(MenuFile.Lines lines, Node node, String key, Object value) throws MenuFile.Refused {
        if (!(node instanceof MappingNode mapping) || mapping.getValue().isEmpty()) {
            throw new MenuFile.Refused("there is no section to add to");
        }
        int column = mapping.getValue().getFirst().getKeyNode().getStartMark().getColumn();
        lines.lines().add(endLine(node) + 1, " ".repeat(column) + flow(key) + ": " + flow(value));
    }

    private static void replace(MenuFile.Lines lines, Node node, String written) {
        Node end = last(node);
        int toLine = end.getEndMark().getLine();
        int toColumn = end.getEndMark().getColumn();
        // a block scalar ends at the start of the line after it
        if (toColumn == 0 && toLine > node.getStartMark().getLine()) {
            toLine--;
            toColumn = lines.lines().get(toLine).codePointCount(0, lines.lines().get(toLine).length());
        }
        lines.replace(node.getStartMark().getLine(), node.getStartMark().getColumn(), toLine, toColumn, written);
        // the replacement of a block list is written as several lines
        int at = node.getStartMark().getLine();
        List<String> split = List.of(lines.lines().get(at).split("\n", -1));
        lines.lines().remove(at);
        lines.lines().addAll(at, split);
    }

    private static Node last(Node node) {
        if (node instanceof MappingNode mapping && mapping.getFlowStyle() != DumperOptions.FlowStyle.FLOW
                && !mapping.getValue().isEmpty()) {
            return last(mapping.getValue().getLast().getValueNode());
        }
        if (node instanceof SequenceNode sequence && sequence.getFlowStyle() != DumperOptions.FlowStyle.FLOW
                && !sequence.getValue().isEmpty()) {
            return last(sequence.getValue().getLast());
        }
        return node;
    }

    private static int endLine(Node node) {
        Node end = last(node);
        int line = end.getEndMark().getLine();
        return end.getEndMark().getColumn() == 0 && line > node.getStartMark().getLine() ? line - 1 : line;
    }

    /** A block list stays one entry per line; everything else is written on one line. */
    private static String render(Object value, Node old) {
        if (old instanceof SequenceNode sequence && sequence.getFlowStyle() != DumperOptions.FlowStyle.FLOW
                && value instanceof List<?> list && !list.isEmpty()) {
            String indent = " ".repeat(old.getStartMark().getColumn());
            return String.join("\n" + indent, list.stream().map(entry -> "- " + flow(entry)).toList());
        }
        return flow(value);
    }

    private static String flow(Object value) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.FLOW);
        options.setWidth(Integer.MAX_VALUE);
        options.setSplitLines(false);
        options.setAllowUnicode(true);
        String written = new Yaml(options).dump(value).strip();
        return written.endsWith("\n...") ? written.substring(0, written.length() - 4) : written;
    }

    private static void refuseAnchors(Node node) throws MenuFile.Refused {
        if (node.getAnchor() != null) {
            throw new MenuFile.Refused("the file uses YAML anchors");
        }
        if (node instanceof MappingNode mapping) {
            for (NodeTuple tuple : mapping.getValue()) {
                refuseAnchors(tuple.getKeyNode());
                refuseAnchors(tuple.getValueNode());
            }
        } else if (node instanceof SequenceNode sequence) {
            for (Node entry : sequence.getValue()) {
                refuseAnchors(entry);
            }
        }
    }
}
