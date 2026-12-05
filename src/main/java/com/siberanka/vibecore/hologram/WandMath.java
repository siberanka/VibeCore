package com.siberanka.vibecore.hologram;

/** Geometry and selection rules of the hologram wand, free of server types so they can be tested. */
public final class WandMath {

    /** Distance in blocks within which a left click selects a placement. */
    public static final double SELECT_RANGE = 8;
    /** Height change of one scroll step in blocks. */
    public static final double NUDGE = 0.1;

    private WandMath() {
    }

    public record Point(double x, double y, double z) {
    }

    /**
     * Where a hologram goes when a block face is clicked: half a block above
     * the top face, half a block below the bottom face, and against a side face
     * at the height of the block's centre, just outside the surface.
     *
     * @param nx face normal, one of -1, 0 or 1 on exactly one axis
     */
    public static Point surface(int blockX, int blockY, int blockZ, int nx, int ny, int nz) {
        double cx = blockX + 0.5;
        double cy = blockY + 0.5;
        double cz = blockZ + 0.5;
        if (ny != 0) {
            return new Point(cx, cy + ny * 1.0, cz);
        }
        return new Point(cx + nx * 0.55, cy, cz + nz * 0.55);
    }

    /**
     * Direction of a hotbar change: 1 for scrolling up (to the previous slot),
     * -1 for scrolling down (to the next slot), 0 for any other jump.
     */
    public static int scrollDirection(int previousSlot, int nextSlot) {
        int delta = Math.floorMod(nextSlot - previousSlot, 9);
        return delta == 8 ? 1 : delta == 1 ? -1 : 0;
    }

    /** A height moved by one step, free of floating point noise. */
    public static double nudge(double y, int direction) {
        return Math.round((y + Integer.signum(direction) * NUDGE) * 1000.0) / 1000.0;
    }

    /** The index after {@code index} in a list of {@code size} entries, wrapping around. */
    public static int next(int index, int size) {
        return size <= 0 ? 0 : (index + 1) % size;
    }

    public static boolean withinRange(double distanceSquared) {
        return distanceSquared <= SELECT_RANGE * SELECT_RANGE;
    }
}
