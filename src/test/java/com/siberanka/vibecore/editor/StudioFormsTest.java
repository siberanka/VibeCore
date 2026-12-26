package com.siberanka.vibecore.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StudioFormsTest {

    @Test
    void addingALayerFirstKeepsWhatTheStyleDrew() throws Exception {
        List<Object> layers = BadgeForms.layers(Map.of("text", "VIP", "icon", "star.png"), "highlight");
        assertEquals(List.of("frame", "highlight", "shadow", "text", "icon", "highlight"),
                layers.stream().map(layer -> (String) ((Map<?, ?>) layer).get("type")).toList());
        assertEquals(List.of(Map.of("type", "frame")),
                BadgeForms.layers(Map.of("highlight", false), null));
    }

    @Test
    void linesBecomeAStackedCanvas() throws Exception {
        String text = "schema-version: 1\nslides:\n  - seconds: 3\n    lines:\n      - \"one\"\n"
                + "      - {qr: {text: two}}\n";
        String changed = CanvasForms.toCanvas(text);
        List<?> elements = (List<?>) YamlEdit.get(changed, List.of("slides", 0, "elements"));
        assertEquals(2, elements.size());
        assertEquals("one", ((Map<?, ?>) elements.get(0)).get("text"));
        assertEquals(List.of(0, 0.4, 0), ((Map<?, ?>) elements.get(0)).get("offset"));
        assertEquals(3, YamlEdit.get(changed, List.of("slides", 0, "seconds")));
        assertEquals(null, YamlEdit.get(changed, List.of("slides", 0, "lines")));
    }
}
