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
