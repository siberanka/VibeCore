package com.siberanka.vibecore.cursor;

import java.util.Optional;

/**
 * A flat screen floating in front of the player, fixed where it was opened.
 *
 * <p>The screen faces the player horizontally at {@code distance} blocks from
 * the eyes. Points on it use normalized coordinates: {@code u} from 0 (left)
 * to 1 (right) and {@code v} from 0 (top) to 1 (bottom), so layouts do not
 * depend on the screen size. The cursor is where the look ray meets the
 * screen; nothing about the client's resolution, GUI scale or field of view is
 * assumed.
 */
public record ScreenGeometry(Vec eye, double yawDegrees, double width, double height, double distance) {

    /** Minimal immutable 3D vector. */
    public record Vec(double x, double y, double z) {
        public Vec plus(Vec other) {
            return new Vec(x + other.x, y + other.y, z + other.z);
        }

        public Vec minus(Vec other) {
            return new Vec(x - other.x, y - other.y, z - other.z);
        }

        public Vec times(double factor) {
            return new Vec(x * factor, y * factor, z * factor);
        }

        public double dot(Vec other) {
            return x * other.x + y * other.y + z * other.z;
        }
    }

    /** A point on the screen in normalized coordinates. */
    public record Point(double u, double v) {
        public boolean inside() {
            return u >= 0 && u <= 1 && v >= 0 && v <= 1;
        }
    }

    public static final Vec UP = new Vec(0, 1, 0);

    /** Horizontal direction the player faced when the screen opened. */
    public Vec forward() {
        double yaw = Math.toRadians(yawDegrees);
        return new Vec(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** The player's right-hand direction. */
    public Vec right() {
        double yaw = Math.toRadians(yawDegrees);
        return new Vec(-Math.cos(yaw), 0, -Math.sin(yaw));
    }

    /** Screen normal, pointing back towards the player. */
    public Vec normal() {
        return forward().times(-1);
    }

    public Vec center() {
        return eye.plus(forward().times(distance));
    }

    public Vec topLeft() {
        return center().minus(right().times(width / 2)).plus(UP.times(height / 2));
    }

    /** World position of a normalized point, lifted {@code offset} blocks towards the player. */
    public Vec at(double u, double v, double offset) {
        return topLeft().plus(right().times(u * width)).minus(UP.times(v * height)).plus(normal().times(offset));
    }

    /** Direction of a look given in Minecraft yaw and pitch degrees. */
    public static Vec direction(double yawDegrees, double pitchDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        double pitch = Math.toRadians(pitchDegrees);
        return new Vec(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
    }

    /**
     * Where a look ray from {@code origin} meets the screen, or empty when the
     * player looks away from it or past its edges.
     */
    public Optional<Point> hit(Vec origin, Vec direction) {
        Vec normal = normal();
        double facing = direction.dot(normal);
        if (facing > -1e-6) {
            return Optional.empty();
        }
        double t = center().minus(origin).dot(normal) / facing;
        if (t <= 0) {
            return Optional.empty();
        }
        Vec point = origin.plus(direction.times(t));
        Vec relative = point.minus(topLeft());
        Point onScreen = new Point(relative.dot(right()) / width, -relative.dot(UP) / height);
        double epsilon = 1e-9;
        if (!(onScreen.u() >= -epsilon && onScreen.u() <= 1 + epsilon
                && onScreen.v() >= -epsilon && onScreen.v() <= 1 + epsilon)) {
            return Optional.empty();
        }
        return Optional.of(new Point(Math.clamp(onScreen.u(), 0, 1), Math.clamp(onScreen.v(), 0, 1)));
    }
}
