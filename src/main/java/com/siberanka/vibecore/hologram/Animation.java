package com.siberanka.vibecore.hologram;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * A hologram animation as pure data and math: keyframes, easing, looping,
 * sampling and the plan of client-side interpolation segments.
 *
 * <p>The client interpolates linearly between two transformations, so the
 * server only has to send one transformation per segment. A segment is cut
 * at keyframes, and additionally wherever a rotation exceeds 90 degrees (the
 * client takes the shortest rotation path) or an easing curve is not linear
 * (approximated by a few linear pieces).
 *
 * <p>Poses are absolute, never relative to the previous keyframe. The easing
 * of a keyframe describes how to move from that keyframe to the next one.
 */
public final class Animation {

    public static final int MAX_KEYFRAMES = 64;
    public static final double MIN_PERIOD = 0.25;
    public static final double MAX_SECONDS = 3600;
    public static final float MAX_OFFSET = 16;
    public static final float MIN_SCALE = 0.05f;
    public static final float MAX_SCALE = 8;
    public static final float MAX_ANGLE = 3600;
    /** Largest rotation one segment may cover. */
    static final float MAX_SEGMENT_ANGLE = 90;
    private static final int EASING_PIECES = 4;
    public static final int TICKS_PER_SECOND = 20;

    /** How a movement between two keyframes progresses. */
    public enum Easing {
        LINEAR("linear"), EASE_IN("ease-in"), EASE_OUT("ease-out"), EASE_IN_OUT("ease-in-out"), STEP("step");

        private final String key;

        Easing(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        public static Easing fromKey(String key) {
            for (Easing easing : values()) {
                if (easing.key.equals(key.toLowerCase(Locale.ROOT))) {
                    return easing;
                }
            }
            return null;
        }

        /** Progress of the movement for a linear progress {@code t} in [0, 1]. A step holds until the end. */
        public double apply(double t) {
            double x = Math.max(0, Math.min(1, t));
            return switch (this) {
                case LINEAR -> x;
                case EASE_IN -> x * x;
                case EASE_OUT -> 1 - (1 - x) * (1 - x);
                case EASE_IN_OUT -> x < 0.5 ? 2 * x * x : 1 - Math.pow(-2 * x + 2, 2) / 2;
                case STEP -> x >= 1 ? 1 : 0;
            };
        }

        /** The easing that plays the same movement backwards. */
        public Easing mirror() {
            return switch (this) {
                case EASE_IN -> EASE_OUT;
                case EASE_OUT -> EASE_IN;
                default -> this;
            };
        }
    }

    /** What happens after the last keyframe. */
    public enum Loop {
        NONE, LOOP, PING_PONG
    }

    /** Offset in blocks, scale factor and rotation in degrees. */
    public record Pose(float x, float y, float z, float scale, float yaw, float pitch, float roll) {
        public static final Pose REST = new Pose(0, 0, 0, 1, 0, 0, 0);

        public Pose {
            for (float value : new float[] {x, y, z, scale, yaw, pitch, roll}) {
                if (!Float.isFinite(value)) {
                    throw new IllegalArgumentException("pose values must be finite");
                }
            }
        }

        public static Pose lerp(Pose a, Pose b, double t) {
            float f = (float) t;
            return new Pose(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f, a.z + (b.z - a.z) * f,
                    a.scale + (b.scale - a.scale) * f, a.yaw + (b.yaw - a.yaw) * f,
                    a.pitch + (b.pitch - a.pitch) * f, a.roll + (b.roll - a.roll) * f);
        }

        /** Whether both poses look the same to a viewer: rotations may differ by whole turns. */
        public boolean looksLike(Pose other) {
            return x == other.x && y == other.y && z == other.z && scale == other.scale
                    && (yaw - other.yaw) % 360 == 0 && (pitch - other.pitch) % 360 == 0
                    && (roll - other.roll) % 360 == 0;
        }

        /** Largest rotation change of any axis in degrees. */
        public static float angleDelta(Pose a, Pose b) {
            return Math.max(Math.abs(b.yaw - a.yaw), Math.max(Math.abs(b.pitch - a.pitch), Math.abs(b.roll - a.roll)));
        }
    }

    public record Keyframe(double time, Pose pose, Easing easing) {
        public Keyframe {
            Objects.requireNonNull(pose, "pose");
            Objects.requireNonNull(easing, "easing");
            if (!Double.isFinite(time) || time < 0) {
                throw new IllegalArgumentException("time must be finite and not negative");
            }
        }
    }

    /**
     * One client interpolation. At {@code startTick} of the cycle the
     * transformation is set to {@code target} with an interpolation of
     * {@code interpolationTicks} (0 snaps); the next segment starts after {@code ticks}.
     */
    public record Segment(int startTick, int interpolationTicks, int ticks, Pose target) {
        public int endTick() {
            return startTick + ticks;
        }
    }

    /** Segments of one cycle; {@code repeats} is false for an animation that plays once and holds. */
    public record Plan(List<Segment> segments, int cycleTicks, boolean repeats, Pose start) {
        public Plan {
            segments = List.copyOf(segments);
        }

        /** Index of the segment running at a tick of the cycle; the last segment once the end was passed. */
        public int locate(long tick) {
            long position = repeats ? Math.floorMod(tick, cycleTicks) : Math.max(0, Math.min(tick, cycleTicks));
            for (int index = 0; index < segments.size(); index++) {
                if (segments.get(index).endTick() > position) {
                    return index;
                }
            }
            return segments.size() - 1;
        }
    }

    private final List<Keyframe> keyframes;
    private final Loop loop;
    private final double phase;
    private final List<Keyframe> timeline;
    private final double cycleSeconds;
    private final Plan plan;

    /**
     * @param keyframes strictly increasing times, the first at time 0, at most {@link #MAX_KEYFRAMES}
     * @param phase     seconds the animation is ahead of the shared clock
     */
    public Animation(List<Keyframe> keyframes, Loop loop, double phase) {
        Objects.requireNonNull(loop, "loop");
        if (keyframes.size() < 2 || keyframes.size() > MAX_KEYFRAMES || keyframes.getFirst().time() != 0) {
            throw new IllegalArgumentException("an animation needs 2 to " + MAX_KEYFRAMES + " keyframes starting at 0");
        }
        for (int index = 1; index < keyframes.size(); index++) {
            if (!(keyframes.get(index).time() > keyframes.get(index - 1).time())) {
                throw new IllegalArgumentException("keyframe times must strictly increase");
            }
        }
        if (keyframes.getLast().time() > MAX_SECONDS || !Double.isFinite(phase) || phase < 0) {
            throw new IllegalArgumentException("duration or phase out of range");
        }
        this.keyframes = List.copyOf(keyframes);
        this.loop = loop;
        this.phase = phase;
        this.timeline = expand(this.keyframes, loop);
        this.cycleSeconds = timeline.getLast().time();
        this.plan = buildPlan();
    }

    public List<Keyframe> keyframes() {
        return keyframes;
    }

    public Loop loop() {
        return loop;
    }

    public double phaseSeconds() {
        return phase;
    }

    /** Length of the animation in seconds, excluding the way back of a ping-pong. */
    public double duration() {
        return keyframes.getLast().time();
    }

    public double cycleSeconds() {
        return cycleSeconds;
    }

    public Plan plan() {
        return plan;
    }

    /** The number of ticks the animation runs ahead of the shared clock. */
    public int phaseTicks() {
        return (int) Math.round(phase * TICKS_PER_SECOND);
    }

    /** For a ping-pong the timeline continues backwards to the first pose, with mirrored easings. */
    private static List<Keyframe> expand(List<Keyframe> keyframes, Loop loop) {
        if (loop != Loop.PING_PONG) {
            return keyframes;
        }
        int last = keyframes.size() - 1;
        double total = keyframes.get(last).time();
        List<Keyframe> all = new ArrayList<>(keyframes.subList(0, last));
        all.add(new Keyframe(total, keyframes.get(last).pose(), keyframes.get(last - 1).easing().mirror()));
        for (int index = last - 1; index >= 0; index--) {
            Easing leaving = index == 0 ? Easing.LINEAR : keyframes.get(index - 1).easing().mirror();
            all.add(new Keyframe(total + (total - keyframes.get(index).time()), keyframes.get(index).pose(), leaving));
        }
        return all;
    }

    /** The pose at a time since the animation started, honouring the loop mode. */
    public Pose sample(double seconds) {
        double t = loop == Loop.NONE ? Math.max(0, Math.min(seconds, cycleSeconds)) : mod(seconds, cycleSeconds);
        for (int index = 0; index < timeline.size() - 1; index++) {
            Keyframe a = timeline.get(index);
            Keyframe b = timeline.get(index + 1);
            if (t < b.time() || index == timeline.size() - 2) {
                double progress = (t - a.time()) / (b.time() - a.time());
                return Pose.lerp(a.pose(), b.pose(), a.easing().apply(progress));
            }
        }
        return timeline.getLast().pose();
    }

    private static double mod(double value, double modulus) {
        double result = value % modulus;
        return result < 0 ? result + modulus : result;
    }

    /**
     * The server sends at most one transformation per tick, so a snap lasts one tick. That tick is taken from
     * the neighbouring movement; otherwise every cycle would be longer than planned and drift from the clock.
     */
    private static void giveSnapsATick(List<Segment> segments, boolean repeats) {
        for (int index = 0; index < segments.size(); index++) {
            Segment snap = segments.get(index);
            boolean last = index == segments.size() - 1;
            if (snap.ticks() != 0 || last && !repeats) {
                continue;
            }
            if (!last && segments.get(index + 1).ticks() >= 2) {
                Segment next = segments.get(index + 1);
                segments.set(index, new Segment(snap.startTick(), 0, 1, snap.target()));
                segments.set(index + 1, new Segment(next.startTick() + 1,
                        Math.max(0, next.interpolationTicks() - 1), next.ticks() - 1, next.target()));
            } else if (index > 0 && segments.get(index - 1).ticks() >= 2) {
                Segment before = segments.get(index - 1);
                segments.set(index - 1, new Segment(before.startTick(),
                        Math.min(before.interpolationTicks(), before.ticks() - 1), before.ticks() - 1,
                        before.target()));
                segments.set(index, new Segment(snap.startTick() - 1, 0, 1, snap.target()));
            }
        }
    }

    private Plan buildPlan() {
        List<Segment> segments = new ArrayList<>();
        int cycleTicks = Math.max(1, (int) Math.round(cycleSeconds * TICKS_PER_SECOND));
        boolean snapNext = false;
        for (int index = 0; index < timeline.size() - 1; index++) {
            Keyframe a = timeline.get(index);
            Keyframe b = timeline.get(index + 1);
            int from = (int) Math.round(a.time() * TICKS_PER_SECOND);
            int to = Math.min(cycleTicks, (int) Math.round(b.time() * TICKS_PER_SECOND));
            int span = Math.max(0, to - from);
            if (a.easing() == Easing.STEP) {
                segments.add(new Segment(from, 0, span, a.pose()));
                snapNext = true;
                continue;
            }
            if (snapNext) {
                segments.add(new Segment(from, 0, 0, a.pose()));
                snapNext = false;
            }
            int pieces = (int) Math.ceil(Pose.angleDelta(a.pose(), b.pose()) / MAX_SEGMENT_ANGLE);
            pieces = Math.max(pieces, a.easing() == Easing.LINEAR ? 1 : EASING_PIECES);
            pieces = Math.max(1, Math.min(pieces, Math.max(1, span)));
            for (int piece = 1; piece <= pieces; piece++) {
                int start = from + Math.round((float) span * (piece - 1) / pieces);
                int end = from + Math.round((float) span * piece / pieces);
                Pose target = Pose.lerp(a.pose(), b.pose(), a.easing().apply((double) piece / pieces));
                segments.add(new Segment(start, end - start, end - start, target));
            }
        }
        if (snapNext) {
            segments.add(new Segment(cycleTicks, 0, 0, timeline.getLast().pose()));
        }
        boolean repeats = loop != Loop.NONE;
        Pose first = timeline.getFirst().pose();
        if (repeats && !first.looksLike(timeline.getLast().pose())) {
            segments.addFirst(new Segment(0, 0, 0, first));
        }
        giveSnapsATick(segments, repeats);
        return new Plan(segments, cycleTicks, repeats, first);
    }
}
