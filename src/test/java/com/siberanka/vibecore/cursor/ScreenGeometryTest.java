package com.siberanka.vibecore.cursor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.cursor.ScreenGeometry.Point;
import com.siberanka.vibecore.cursor.ScreenGeometry.Vec;
import org.junit.jupiter.api.Test;

class ScreenGeometryTest {
    private static final Vec EYE = new Vec(10, 65, -7);
    private static final double EPSILON = 1e-10;

    @Test
    void centerAndEdgesAtDifferentYaws() {
        for (double yaw : new double[] {0, 30, 90, 180, -90, -179}) {
            ScreenGeometry screen = new ScreenGeometry(EYE, yaw, 4, 2, 3);
            assertPoint(0.5, 0.5, screen.hit(EYE, ScreenGeometry.direction(yaw, 0)).orElseThrow());
            assertPoint(0, 0, screen.hit(EYE, screen.at(0, 0, 0).minus(EYE)).orElseThrow());
            assertPoint(1, 1, screen.hit(EYE, screen.at(1, 1, 0).minus(EYE)).orElseThrow());
        }
    }

    @Test
    void minecraftYawAndPitchOrientThePanel() {
        ScreenGeometry screen = new ScreenGeometry(EYE, 0, 4, 4, 2);
        assertTrue(screen.at(1, 0.5, 0).x() < EYE.x());
        assertPoint(0.5, 0, screen.hit(EYE, ScreenGeometry.direction(0, -45)).orElseThrow());
        assertPoint(0.5, 1, screen.hit(EYE, ScreenGeometry.direction(0, 45)).orElseThrow());
        assertPoint(1, 0.5, screen.hit(EYE, ScreenGeometry.direction(45, 0)).orElseThrow());
    }

    @Test
    void rejectsOutsideBehindAndParallelRays() {
        ScreenGeometry screen = new ScreenGeometry(EYE, 0, 4, 2, 3);
        assertTrue(screen.hit(EYE, screen.at(1.001, 0.5, 0).minus(EYE)).isEmpty());
        assertTrue(screen.hit(EYE, ScreenGeometry.direction(180, 0)).isEmpty());
        assertTrue(screen.hit(EYE, ScreenGeometry.direction(90, 0)).isEmpty());
        assertTrue(screen.hit(EYE.plus(new Vec(0, 0, 4)), new Vec(0, 0, 1)).isEmpty());
    }

    private static void assertPoint(double u, double v, Point hit) {
        assertEquals(u, hit.u(), EPSILON);
        assertEquals(v, hit.v(), EPSILON);
    }
}
