package com.siberanka.vibecore.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

class HudElementTest {

    private final List<Problem> problems = new ArrayList<>();

    private List<HudElement> parse(Map<String, Object> elements) {
        return HudElementParser.parse(elements, problems, new HashSet<>(), new HashSet<>());
    }

    @Test
    void readsDefaultsOfEachBarSource() {
        List<HudElement> elements = parse(Map.of("air", Map.of("type", "bar", "source", "air", "anchor", "bottom")));
        assertTrue(problems.isEmpty(), problems::toString);
        HudElement.Bar bar = elements.getFirst().bar();
        assertTrue(bar.hideFull());
        assertEquals(10, bar.segments());
        assertNotNull(bar.value());
    }

    @Test
    void keepsFileOrderAndReportsMistakes() {
        Map<String, Object> elements = new LinkedHashMap<>();
        elements.put("b", Map.of("type", "text", "text", "hi"));
        elements.put("a", Map.of("type", "text", "text", "ho", "anchor", "middle"));
        elements.put("c", Map.of("type", "bar", "source", "custom"));
        elements.put("Bad", Map.of("type", "text", "text", "x"));
        elements.put("d", Map.of("type", "text", "text", "x", "colour", "red"));
        assertEquals(List.of("b"), parse(elements).stream().map(HudElement::name).toList());
        assertEquals(4, problems.size(), problems::toString);
    }

    @Test
    void framesNeedPictures() {
        parse(Map.of("a", Map.of("type", "image", "image", "a.png", "animation", Map.of("type", "frames"))));
        assertEquals("elements.a.animation.type", problems.getFirst().path());
    }

    @Test
    void halvesShowAnyRemainder() {
        assertEquals(20, HudRenderer.halves(20, 20, 10));
        assertEquals(1, HudRenderer.halves(0.1, 20, 10));
        assertEquals(0, HudRenderer.halves(0, 20, 10));
        assertEquals(20, HudRenderer.halves(40, 20, 10));
        assertEquals(0, HudRenderer.halves(5, 0, 10));
    }

    @Test
    void shaderModeEncodesTheAnchorInTheHeight() {
        HudLayout.Screen shader = new HudLayout.Screen(true, 480, 270);
        for (HudElement.Anchor anchor : HudElement.Anchor.values()) {
            int ascent = HudLayout.ascent(anchor, 0, 10, shader);
            // the client draws the glyph top at 10 - ascent; the shader takes the number back off
            int encoded = 10 - ascent;
            assertEquals(anchor.ordinal() + 1, Math.floorDiv(encoded + 5000, HudLayout.BAND));
            assertEquals((int) -Math.round(anchor.vertical() * 10),
                    encoded - (anchor.ordinal() + 1) * HudLayout.BAND);
        }
        assertEquals(-100, HudLayout.left(HudElement.Anchor.BOTTOM_RIGHT, -10, 90, shader));
        assertEquals(-45, HudLayout.left(HudElement.Anchor.TOP, 0, 90, shader));
    }

    @Test
    void fixedModeUsesTheAssumedScreenAndNeverRisesAboveTheBitmap() {
        HudLayout.Screen fixed = new HudLayout.Screen(false, 480, 270);
        assertEquals(10 - 250, HudLayout.ascent(HudElement.Anchor.BOTTOM, -10, 10, fixed));
        assertEquals(9, HudLayout.ascent(HudElement.Anchor.TOP_LEFT, 0, 9, fixed));
        assertEquals(-240 + 5, HudLayout.left(HudElement.Anchor.TOP_LEFT, 5, 20, fixed));
    }

    @Test
    void textKeepsStyleAndCountsTurkishAndBold() {
        Component rendered = Component.text("Aı ", NamedTextColor.RED)
                .append(Component.text("i€").decorate(TextDecoration.BOLD));
        HudText.Line line = HudText.line(rendered, Key.key("vibecore", "hud_text_n1"));
        // A 6, dotless i 2, space 4, bold i 3, bold ? 7
        assertEquals(22, line.width());
        Component bold = line.component().children().get(1);
        assertEquals("i?", ((net.kyori.adventure.text.TextComponent) bold).content());
        assertEquals(NamedTextColor.RED, bold.color());
        assertEquals("hud_text_n1", bold.font().value());
    }

    @Test
    void aBarReturnsToWhereItStarted() {
        List<Integer> moved = new ArrayList<>();
        HudRenderer renderer = new HudRenderer(
                id -> new HudRenderer.Sprite(Component.text(id.substring(id.length() - 4)), 10, 9),
                pixels -> {
                    moved.add(pixels);
                    return Component.empty();
                });
        HudElement.Bar bar = parse(Map.of("a", Map.of("type", "bar", "source", "food", "reverse", true)))
                .getFirst().bar();
        renderer.bar(bar, "hud.x.a.", -30, 3);
        assertTrue(renderer.build().isPresent());
        // ten glyphs of advance 10 plus every movement add up to nothing
        assertEquals(0, 10 * 10 + moved.stream().mapToInt(Integer::intValue).sum());
    }
}
