package com.siberanka.vibecore.cursor;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class TextFitTest {
    @Test
    void asciiAdvancesMatchTheDefaultFont() {
        assertEquals(4, TextFit.advance(' ', false));
        assertEquals(2, TextFit.advance('i', false));
        assertEquals(3, TextFit.advance('l', false));
        assertEquals(6, TextFit.advance('a', false));
        assertEquals(6, TextFit.advance('M', false));
        assertEquals(7, TextFit.advance('a', true));
    }

    @Test
    void turkishLettersUseTheirRealAdvancesAndOthersSafeOnes() {
        for (char c : "çğöşüÇĞÖŞÜ".toCharArray()) {
            assertEquals(6, TextFit.advance(c, false), String.valueOf(c));
        }
        assertEquals(4, TextFit.advance('İ', false));
        assertEquals(2, TextFit.advance('ı', false));
        assertEquals(9, TextFit.advance('ж', false));
        assertEquals(17, TextFit.advance('漢', false));
    }

    @Test
    void backdropMetricsAreMeasuredOnTheClient() {
        assertEquals(5, TextFit.BACKDROP_WIDTH);
        assertEquals(10, TextFit.BACKDROP_HEIGHT);
        var b = TextFit.backdrop(3.6, 2.4);
        assertEquals(3.6, b.scaleX() * TextFit.BACKDROP_WIDTH * TextFit.PIXEL, 1e-6);
        assertEquals(2.4, b.scaleY() * TextFit.BACKDROP_HEIGHT * TextFit.PIXEL, 1e-6);
        assertTrue(b.offsetX() < 0);
    }

    @Test
    void shortTextKeepsFullScale() {
        var r = TextFit.fit("Close", false, 2.0, 0.5, 1);
        assertEquals(1f, r.scale());
        assertFalse(r.shortened());
    }

    @Test
    void longTextShrinksToTheCell() {
        var r = TextFit.fit("Send pack to all players", false, 1.0, 0.5, 1);
        assertTrue(r.scale() < 1f && r.scale() >= TextFit.MIN_SCALE);
        double used = TextFit.widest(r.lines(), false) * TextFit.PIXEL * r.scale();
        assertTrue(used <= 1.0, "used " + used);
        assertTrue(r.lineWidth() >= TextFit.widest(r.lines(), false), "no unintended wrapping");
    }

    @Test
    void twoLinesFitTheHeight() {
        var r = TextFit.fit("Bedrock\nnot implemented", false, 1.0, 0.255, 1);
        assertTrue(2 * TextFit.LINE_HEIGHT * TextFit.PIXEL * r.scale() <= 0.255 + 1e-9);
        assertEquals(2, r.lines().size());
    }

    @Test
    void hopelessTextEndsWithAnEllipsisAtTheMinimumScale() {
        var r = TextFit.fit("disabledinconfigurationbytheadministrator", false, 0.8, 0.3, 1);
        assertEquals(TextFit.MIN_SCALE, r.scale(), 1e-6);
        assertTrue(r.shortened());
        assertTrue(r.text().endsWith("..."));
        assertTrue(TextFit.width(r.text(), false) * TextFit.PIXEL * r.scale() <= 0.8);
    }

    @Test
    void turkishTextIsFittedConservatively() {
        var r = TextFit.fit("Paketi herkese gönder", false, 1.0, 0.3, 1);
        assertTrue(TextFit.widest(r.lines(), false) * TextFit.PIXEL * r.scale() <= 1.0 + 1e-6);
    }

    @Test
    void boldIsWider() {
        assertTrue(TextFit.width("Control", true) > TextFit.width("Control", false));
    }

    @Test
    void longSingleLineBreaksAtTheBestSpace() {
        var r = TextFit.fit("Send pack to all players now", false, 1.0, 0.45, 1);
        assertEquals(2, r.lines().size());
        assertTrue(r.breakSpace() > 0);
        var one = TextFit.fit("Send pack to all players now", false, 1.0, 0.1, 1);
        assertEquals(1, one.lines().size(), "no room for a second line");
        assertTrue(r.scale() > one.scale());
    }

    @Test
    void explicitNewlinesAreKept() {
        var r = TextFit.fit("Name\nstate text", false, 1.0, 0.5, 1);
        assertEquals(java.util.List.of("Name", "state text"), r.lines());
        assertEquals(-1, r.breakSpace());
    }

    @Test
    void aHigherFloorShortensInsteadOfShrinking() {
        String id = "vibecore:shops/example/diamonds";
        var shrunk = TextFit.fit(id, false, 1.58, 0.3, TextFit.MAX_SCALE);
        var floored = TextFit.fit(id, false, 1.58, 0.3, TextFit.MAX_SCALE, TextFit.LIST_MIN_SCALE);
        assertTrue(shrunk.scale() < TextFit.LIST_MIN_SCALE);
        assertEquals(TextFit.LIST_MIN_SCALE, floored.scale(), 1e-6);
        assertTrue(floored.shortened());
        assertTrue(floored.text().endsWith("/diamonds"), floored.text());
        assertTrue(floored.text().startsWith("vibecore:"), floored.text());
        assertTrue(TextFit.width(floored.text(), false) * TextFit.PIXEL * floored.scale() <= 1.58);
    }

    @Test
    void theFloorLeavesShortTextAlone() {
        var fit = TextFit.fit("Menu", false, 1.58, 0.3, TextFit.MAX_SCALE, TextFit.LIST_MIN_SCALE);
        assertEquals("Menu", fit.text());
        assertTrue(fit.scale() >= TextFit.LIST_MIN_SCALE);
    }

    @Test
    void theFloorKeepsBothLinesOfARowThatIsHighEnough() {
        var fit = TextFit.fit("Menu\nvibecore:shops/example/diamonds", false, 1.58, 0.297, TextFit.MAX_SCALE,
                TextFit.LIST_MIN_SCALE);
        assertEquals(2, fit.lines().size());
        assertEquals("Menu", fit.lines().getFirst());
        assertTrue(fit.lines().get(1).endsWith("/diamonds"), fit.text());
    }

    @Test
    void theFloorYieldsToALowCell() {
        var fit = TextFit.fit("Menu", false, 2, 0.1, TextFit.MAX_SCALE, TextFit.LIST_MIN_SCALE);
        assertEquals("Menu", fit.text());
        assertTrue(fit.scale() < TextFit.LIST_MIN_SCALE);
    }

    @Test
    void idsThatShareAStartStayDifferentAfterShortening() {
        var first = TextFit.fit("vibecore:shops/example", false, 0.9, 0.2, TextFit.MAX_SCALE, 0.5);
        var second = TextFit.fit("vibecore:shops/example/diamond", false, 0.9, 0.2, TextFit.MAX_SCALE, 0.5);
        assertTrue(first.text().contains("..."), first.text());
        assertTrue(second.text().endsWith("/diamond"), second.text());
        assertNotEquals(first.text(), second.text());
        for (var fit : List.of(first, second)) {
            assertTrue(TextFit.width(fit.text(), false) * TextFit.PIXEL * fit.scale() <= 0.9, fit.text());
        }
    }

    @Test
    void anIdWithoutRoomForItsLastSegmentKeepsBothEnds() {
        String text = TextFit.fit("vibecore:averyveryveryveryverylongname", false, 0.6, 0.2, TextFit.MAX_SCALE, 0.5).text();
        assertTrue(text.startsWith("vi"), text);
        assertTrue(text.endsWith("ame"), text);
        assertTrue(TextFit.width(text, false) * TextFit.PIXEL * 0.5 <= 0.6, text);
    }

    @Test
    void sentencesStillLoseTheirEnd() {
        var fit = TextFit.fit("Level: ninety-nine-thousand-and-more", false, 0.5, 0.14, TextFit.MAX_SCALE, 0.5);
        assertTrue(fit.text().endsWith("..."), fit.text());
    }
}
