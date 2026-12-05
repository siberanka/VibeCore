package com.siberanka.vibecore.admin;

import java.io.StringReader;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import org.yaml.snakeyaml.DumperOptions.FlowStyle;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;

/** Uses YAML indentation and source marks to replace exactly one plain scalar. */
public final class ConfigLineEditor {

    private ConfigLineEditor() {
    }

    public record Edit(String content, String before, String after) {
    }

    public static Edit edit(String source, List<String> path, boolean bool, UnaryOperator<String> update) {
        if (path.isEmpty()) {
            throw new IllegalArgumentException("Empty config path");
        }
        Node node;
        try {
            node = new Yaml().compose(new StringReader(source));
        } catch (YAMLException failure) {
            throw new IllegalArgumentException("Invalid YAML", failure);
        }
        for (String key : path) {
            if (!(node instanceof MappingNode mapping) || mapping.getFlowStyle() != FlowStyle.BLOCK
                    || !Tag.MAP.equals(node.getTag()) || node.getAnchor() != null) {
                throw new IllegalArgumentException("Expected a plain block mapping for " + key);
            }
            List<Node> values = mapping.getValue().stream()
                    .filter(entry -> entry.getKeyNode() instanceof ScalarNode scalar && key.equals(scalar.getValue()))
                    .map(entry -> entry.getValueNode()).toList();
            if (values.size() != 1 || mapping.getValue().stream().anyMatch(entry ->
                    Tag.MERGE.equals(entry.getKeyNode().getTag()))) {
                throw new IllegalArgumentException("Missing or ambiguous key " + key);
            }
            node = values.getFirst();
        }
        List<String> accepted = bool ? List.of("true", "false") : AdminAction.LOCALES;
        if (!(node instanceof ScalarNode scalar) || !scalar.isPlain() || node.getAnchor() != null
                || !(bool ? Tag.BOOL : Tag.STR).equals(node.getTag()) || !accepted.contains(scalar.getValue())) {
            throw new IllegalArgumentException("Unsupported value at " + String.join(".", path));
        }
        int start = source.offsetByCodePoints(0, node.getStartMark().getIndex());
        int end = source.offsetByCodePoints(0, node.getEndMark().getIndex());
        String before = scalar.getValue();
        int lineStart = source.lastIndexOf('\n', start - 1) + 1;
        if (!source.substring(start, end).equals(before) || !source.substring(lineStart, start)
                .matches(" *" + Pattern.quote(path.getLast()) + " *: +")) {
            throw new IllegalArgumentException("Expected a plain single-line assignment");
        }
        String after = update.apply(before);
        if (!accepted.contains(after)) {
            throw new IllegalArgumentException("Unsupported replacement");
        }
        return new Edit(source.substring(0, start) + after + source.substring(end), before, after);
    }
}
