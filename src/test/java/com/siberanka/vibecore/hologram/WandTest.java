package com.siberanka.vibecore.hologram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.project.Identifier;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WandTest {

    private static final UUID WORLD = UUID.randomUUID();
    private static final UUID PLAYER = UUID.randomUUID();
    private static final Identifier DESIGN = new Identifier("vibecore", "example");

    private static HologramPlacements.Placement at(String id, double y) {
        return new HologramPlacements.Placement(id, DESIGN, WORLD, 1, y, 2);
    }

    @Test
    void surfacePointsSitAboveBelowAndBesideTheClickedFace() {
        assertEquals(new WandMath.Point(10.5, 65.5, 20.5), WandMath.surface(10, 64, 20, 0, 1, 0));
        assertEquals(new WandMath.Point(10.5, 63.5, 20.5), WandMath.surface(10, 64, 20, 0, -1, 0));
        WandMath.Point east = WandMath.surface(10, 64, 20, 1, 0, 0);
        assertEquals(11.05, east.x(), 1e-9);
        assertEquals(64.5, east.y(), 1e-9);
        assertEquals(20.5, east.z(), 1e-9);
        WandMath.Point north = WandMath.surface(-3, 5, -3, 0, 0, -1);
        assertEquals(-2.5, north.x(), 1e-9);
        assertEquals(-3.05, north.z(), 1e-9);
    }

    @Test
    void scrollDirectionIgnoresJumps() {
        assertEquals(1, WandMath.scrollDirection(4, 3));
        assertEquals(-1, WandMath.scrollDirection(4, 5));
        assertEquals(1, WandMath.scrollDirection(0, 8), "wraps from the first slot to the last");
        assertEquals(-1, WandMath.scrollDirection(8, 0));
        assertEquals(0, WandMath.scrollDirection(2, 6), "a number key jump is not a scroll");
        assertEquals(0, WandMath.scrollDirection(3, 3));
    }

    @Test
    void nudgeMovesInExactTenths() {
        double y = 64;
        for (int index = 0; index < 30; index++) {
            y = WandMath.nudge(y, 1);
        }
        assertEquals(67.0, y, 0);
        assertEquals(66.9, WandMath.nudge(y, -1), 0);
        assertEquals(64.15, WandMath.nudge(64.05, 1), 0);
    }

    @Test
    void cycleWrapsAndRangeIsEightBlocks() {
        assertEquals(1, WandMath.next(0, 3));
        assertEquals(0, WandMath.next(2, 3));
        assertEquals(0, WandMath.next(0, 0));
        assertTrue(WandMath.withinRange(64));
        assertFalse(WandMath.withinRange(64.01));
    }

    @Test
    void historyKeepsTheLastTenNewestFirst() {
        PlacementHistory history = new PlacementHistory();
        for (int index = 1; index <= 12; index++) {
            history.record(PLAYER, new PlacementHistory.Change.Placed(at("h" + index, 1)), index * 100_000L);
        }
        assertEquals(10, history.size(PLAYER));
        assertEquals("h12", ((PlacementHistory.Change.Placed) history.pop(PLAYER).orElseThrow()).placement().id());
        for (int index = 0; index < 9; index++) {
            assertTrue(history.pop(PLAYER).isPresent());
        }
        assertTrue(history.pop(PLAYER).isEmpty(), "h1 and h2 fell off the end");
        assertTrue(history.pop(UUID.randomUUID()).isEmpty());
    }

    @Test
    void scrollingOnePlacementCountsAsOneChangeButOtherChangesDoNot() {
        PlacementHistory history = new PlacementHistory();
        history.record(PLAYER, new PlacementHistory.Change.Placed(at("h1", 1)), 0);
        history.record(PLAYER, new PlacementHistory.Change.Moved(at("h1", 1), at("h1", 1.1)), 1000);
        history.record(PLAYER, new PlacementHistory.Change.Moved(at("h1", 1.1), at("h1", 1.2)), 1500);
        history.record(PLAYER, new PlacementHistory.Change.Moved(at("h1", 1.2), at("h1", 1.3)), 2000);
        assertEquals(2, history.size(PLAYER));
        PlacementHistory.Change.Moved moved = (PlacementHistory.Change.Moved) history.pop(PLAYER).orElseThrow();
        assertEquals(1, moved.before().y(), 0, "undo goes back to where the scroll began");
        assertEquals(1.3, moved.after().y(), 0);

        history.record(PLAYER, new PlacementHistory.Change.Moved(at("h1", 1), at("h1", 2)), 10_000);
        history.record(PLAYER, new PlacementHistory.Change.Moved(at("h1", 2), at("h1", 3)), 10_000 + PlacementHistory.COALESCE_MILLIS + 1);
        history.record(PLAYER, new PlacementHistory.Change.Moved(at("h2", 1), at("h2", 2)), 10_000 + PlacementHistory.COALESCE_MILLIS + 2);
        assertEquals(4, history.size(PLAYER), "a pause or another placement starts a new change");
        history.forget(PLAYER);
        assertEquals(0, history.size(PLAYER));
    }

    @Test
    void restoredPlacementsKeepTheirIdAndIdsAreNeverReused() {
        HologramPlacements placements = new HologramPlacements();
        HologramPlacements.Placement first = placements.add(DESIGN, WORLD, 0, 0, 0).orThrow();
        placements.add(DESIGN, WORLD, 1, 1, 1).orThrow();
        assertTrue(placements.remove(first.id()));
        assertTrue(placements.restore(first).isAccepted());
        assertEquals(first, placements.get("h1").orElseThrow());
        assertFalse(placements.restore(first).isAccepted(), "the id is taken");
        assertEquals("h3", placements.add(DESIGN, WORLD, 2, 2, 2).orThrow().id());

        HologramPlacements fresh = new HologramPlacements();
        assertTrue(fresh.restore(at("h9", 1)).isAccepted());
        assertEquals("h10", fresh.add(DESIGN, WORLD, 0, 0, 0).orThrow().id(), "a restored id moves the counter on");
    }
}
