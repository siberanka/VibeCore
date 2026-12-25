package com.siberanka.vibecore.hologram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.project.Identifier;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AnimationTest {

    private static final double EPSILON = 1e-4;

    private static Animation.Pose y(float value) {
        return new Animation.Pose(0, value, 0, 1, 0, 0, 0);
    }

    private static Animation two(Animation.Easing easing, Animation.Loop loop) {
        return new Animation(List.of(new Animation.Keyframe(0, y(0), easing), new Animation.Keyframe(2, y(4), easing)),
                loop, 0);
    }

    // ---- easing

    @Test
    void easingCurvesHitTheEndsAndStayMonotonic() {
        for (Animation.Easing easing : Animation.Easing.values()) {
            assertEquals(0, easing.apply(0), EPSILON, easing.key());
            assertEquals(1, easing.apply(1), EPSILON, easing.key());
            assertEquals(easing.apply(0), easing.apply(-3), EPSILON, "clamped below");
            assertEquals(1, easing.apply(7), EPSILON, "clamped above");
            double previous = 0;
            for (double t = 0; t <= 1; t += 0.05) {
                assertTrue(easing.apply(t) >= previous - EPSILON, easing.key() + " at " + t);
                previous = easing.apply(t);
            }
        }
        assertEquals(0.25, Animation.Easing.EASE_IN.apply(0.5), EPSILON);
        assertEquals(0.75, Animation.Easing.EASE_OUT.apply(0.5), EPSILON);
        assertEquals(0.5, Animation.Easing.EASE_IN_OUT.apply(0.5), EPSILON);
        assertEquals(0, Animation.Easing.STEP.apply(0.99), EPSILON, "a step holds until the end");
        assertEquals(Animation.Easing.EASE_OUT, Animation.Easing.EASE_IN.mirror());
        assertEquals(Animation.Easing.STEP, Animation.Easing.STEP.mirror());
        assertEquals(Animation.Easing.EASE_IN_OUT, Animation.Easing.fromKey("EASE-IN-OUT"));
        assertNull(Animation.Easing.fromKey("bouncy"));
    }

    // ---- sampling

    @Test
    void samplingInterpolatesLoopsAndHolds() {
        Animation once = two(Animation.Easing.LINEAR, Animation.Loop.NONE);
        assertEquals(2, once.sample(1).y(), EPSILON);
        assertEquals(4, once.sample(99).y(), EPSILON, "holds the last pose");
        assertEquals(0, once.sample(-5).y(), EPSILON);

        Animation loop = two(Animation.Easing.LINEAR, Animation.Loop.LOOP);
        assertEquals(1, loop.sample(2.5).y(), EPSILON, "wraps around");
        assertEquals(2, loop.cycleSeconds(), EPSILON);

        Animation pingPong = two(Animation.Easing.LINEAR, Animation.Loop.PING_PONG);
        assertEquals(4, pingPong.cycleSeconds(), EPSILON);
        assertEquals(4, pingPong.sample(2).y(), EPSILON);
        assertEquals(3, pingPong.sample(2.5).y(), EPSILON, "on its way back");
        assertEquals(0, pingPong.sample(4).y(), EPSILON);
        assertEquals(1, pingPong.sample(4.5).y(), EPSILON);
    }

    @Test
    void pingPongMirrorsEasing() {
        Animation pong = two(Animation.Easing.EASE_IN, Animation.Loop.PING_PONG);
        // forward ease-in is slow at the start; backwards the same curve is slow near the first pose
        assertEquals(1.0, pong.sample(1).y(), EPSILON);
        assertEquals(1.0, pong.sample(3).y(), EPSILON, "the way back retraces the same path");
        assertEquals(0.25, pong.sample(0.5).y(), EPSILON);
        assertEquals(0.25, pong.sample(3.5).y(), EPSILON);
    }

    @Test
    void stepHoldsThenSnaps() {
        Animation step = new Animation(List.of(new Animation.Keyframe(0, y(0), Animation.Easing.STEP),
                new Animation.Keyframe(1, y(2), Animation.Easing.LINEAR),
                new Animation.Keyframe(2, y(4), Animation.Easing.LINEAR)), Animation.Loop.NONE, 0);
        assertEquals(0, step.sample(0.99).y(), EPSILON);
        assertEquals(2, step.sample(1).y(), EPSILON);
        assertEquals(3, step.sample(1.5).y(), EPSILON);
    }

    // ---- planning

    @Test
    void planCoversTheCycleWithoutGapsAndEndsOnTheLastPose() {
        for (Animation.Loop loop : Animation.Loop.values()) {
            for (Animation.Easing easing : Animation.Easing.values()) {
                Animation animation = two(easing, loop);
                Animation.Plan plan = animation.plan();
                int expected = 0;
                for (Animation.Segment segment : plan.segments()) {
                    if (segment.ticks() == 0 && segment.startTick() == 0 && segment.interpolationTicks() == 0
                            && expected == 0) {
                        continue;
                    }
                    assertEquals(expected, segment.startTick(), loop + " " + easing);
                    expected = segment.endTick();
                }
                assertEquals(plan.cycleTicks(), expected, loop + " " + easing);
                assertEquals(loop != Animation.Loop.NONE, plan.repeats());
                double expectedEnd = loop == Animation.Loop.PING_PONG ? 0 : 4;
                assertEquals(expectedEnd, plan.segments().getLast().target().y(), EPSILON, loop + " " + easing);
            }
        }
    }

    @Test
    void linearMovementIsOneSegmentAndEasedMovementIsCutIntoPieces() {
        assertEquals(1, two(Animation.Easing.LINEAR, Animation.Loop.NONE).plan().segments().size());
        assertEquals(40, two(Animation.Easing.LINEAR, Animation.Loop.NONE).plan().cycleTicks());
        assertEquals(4, two(Animation.Easing.EASE_IN_OUT, Animation.Loop.NONE).plan().segments().size());
        assertEquals(2, two(Animation.Easing.STEP, Animation.Loop.NONE).plan().segments().size(),
                "hold, then snap to the last pose");
    }

    @Test
    void largeRotationsAreCutSoTheClientDoesNotTakeTheShortWay() {
        Animation spin = AnimationParser.presetAnimation("spin", 360, 2, 0, Animation.Loop.LOOP);
        List<Animation.Segment> segments = spin.plan().segments();
        assertEquals(4, segments.size(), "four pieces; a whole turn needs no snap back");
        float previous = 0;
        for (Animation.Segment segment : segments) {
            assertTrue(Math.abs(segment.target().yaw() - previous) <= Animation.MAX_SEGMENT_ANGLE + 0.01);
            previous = segment.target().yaw();
        }
        assertEquals(360, previous, 0.01);
        assertEquals(40, spin.plan().cycleTicks());
    }

    @Test
    void segmentsNeverExceedTheTickBudgetOfTheShortestAllowedPeriod() {
        Animation fast = AnimationParser.presetAnimation("spin", 360, Animation.MIN_PERIOD, 0, Animation.Loop.LOOP);
        assertEquals(5, fast.plan().cycleTicks());
        assertTrue(fast.plan().segments().size() <= 5, "never more than one update per tick");
        for (String preset : List.of("float", "bounce", "pulse", "sway", "spin")) {
            Animation animation = AnimationParser.presetAnimation(preset, 1, 2, 0, Animation.Loop.LOOP);
            assertTrue(animation.plan().segments().size() <= 16, preset);
        }
    }

    @Test
    void locateFindsTheRunningSegmentAndWraps() {
        Animation.Plan plan = two(Animation.Easing.EASE_IN_OUT, Animation.Loop.LOOP).plan();
        assertEquals(0, plan.locate(0), "the snap takes the first tick");
        assertEquals(1, plan.locate(1));
        assertEquals(2, plan.locate(10));
        assertEquals(4, plan.locate(39));
        assertEquals(0, plan.locate(40), "the cycle repeats");
        assertEquals(2, plan.locate(50));
        Animation.Plan once = two(Animation.Easing.EASE_IN_OUT, Animation.Loop.NONE).plan();
        assertEquals(3, once.locate(500), "holds the last segment");
    }

    @Test
    void loopWithMismatchedEndsSnapsBackToTheFirstPose() {
        Animation.Plan plan = two(Animation.Easing.LINEAR, Animation.Loop.LOOP).plan();
        assertEquals(2, plan.segments().size());
        assertEquals(0, plan.segments().getFirst().interpolationTicks());
        assertEquals(0, plan.segments().getFirst().target().y(), EPSILON);
    }

    @Test
    void constructorEnforcesInvariants() {
        Animation.Keyframe zero = new Animation.Keyframe(0, y(0), Animation.Easing.LINEAR);
        Animation.Keyframe one = new Animation.Keyframe(1, y(1), Animation.Easing.LINEAR);
        assertThrows(IllegalArgumentException.class, () -> new Animation(List.of(zero), Animation.Loop.LOOP, 0));
        assertThrows(IllegalArgumentException.class, () -> new Animation(List.of(one, zero), Animation.Loop.LOOP, 0));
        assertThrows(IllegalArgumentException.class, () -> new Animation(List.of(zero, zero), Animation.Loop.LOOP, 0));
        assertThrows(IllegalArgumentException.class, () -> new Animation(List.of(one, one), Animation.Loop.LOOP, 0));
        assertThrows(IllegalArgumentException.class, () -> new Animation.Keyframe(Double.NaN, y(0), Animation.Easing.LINEAR));
        assertThrows(IllegalArgumentException.class, () -> new Animation.Pose(Float.POSITIVE_INFINITY, 0, 0, 1, 0, 0, 0));
        List<Animation.Keyframe> many = new ArrayList<>();
        for (int index = 0; index <= Animation.MAX_KEYFRAMES; index++) {
            many.add(new Animation.Keyframe(index, y(index), Animation.Easing.LINEAR));
        }
        assertThrows(IllegalArgumentException.class, () -> new Animation(many, Animation.Loop.NONE, 0));
        assertNotNull(new Animation(many.subList(0, Animation.MAX_KEYFRAMES), Animation.Loop.NONE, 0));
    }

    // ---- parsing

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            map.put((String) pairs[index], pairs[index + 1]);
        }
        return map;
    }

    private static List<String> problems(Object raw) {
        List<Problem> problems = new ArrayList<>();
        Animation animation = AnimationParser.parse("animation", raw, problems);
        assertEquals(problems.isEmpty(), animation != null);
        return problems.stream().map(Problem::path).toList();
    }

    @Test
    void parsesEveryPreset() {
        for (String preset : List.of("float", "spin", "pulse", "bounce", "sway")) {
            List<Problem> problems = new ArrayList<>();
            Animation animation = AnimationParser.parse("a", map("preset", preset), problems);
            assertNotNull(animation, preset + problems);
            assertEquals(Animation.Loop.LOOP, animation.loop());
            assertEquals(2, animation.duration() > 1 ? 2 : 0, preset);
        }
        List<Problem> problems = new ArrayList<>();
        Animation floating = AnimationParser.parse("a", map("preset", "float", "amplitude", 0.5, "period", 4,
                "phase", 1, "loop", "ping-pong"), problems);
        assertEquals(Animation.Loop.PING_PONG, floating.loop());
        assertEquals(4, floating.duration(), EPSILON);
        assertEquals(20, floating.phaseTicks());
        assertEquals(0.5, floating.sample(1).y(), EPSILON, "a quarter period up");
        assertEquals(-0.5, floating.sample(3).y(), EPSILON, "three quarters down");
    }

    @Test
    void presetValuesAreValidated() {
        assertTrue(problems(map("preset", "wiggle")).contains("animation.preset"));
        assertTrue(problems(map("preset", "float", "period", 0.1)).contains("animation.period"));
        assertTrue(problems(map("preset", "float", "period", Double.NaN)).contains("animation.period"));
        assertTrue(problems(map("preset", "float", "amplitude", -1)).contains("animation.amplitude"));
        assertTrue(problems(map("preset", "pulse", "amplitude", 5)).contains("animation.amplitude"));
        assertTrue(problems(map("preset", "spin", "amplitude", 0)).contains("animation.amplitude"));
        assertTrue(problems(map("preset", "float", "phase", -1)).contains("animation.phase"));
        assertTrue(problems(map("preset", "float", "loop", "sideways")).contains("animation.loop"));
        assertTrue(problems(map("preset", "float", "extra", 1)).contains("animation.extra"));
        assertTrue(problems(map()).contains("animation"), "needs a preset or keyframes");
        assertTrue(problems(map("preset", "float", "keyframes", List.of())).contains("animation"));
        assertTrue(problems("float").contains("animation"));
        assertTrue(problems(map("keyframes", List.of(map("time", 1)), "period", 2)).contains("animation"));
    }

    @Test
    void parsesKeyframesAndAddsTheRestPoseAtZero() {
        List<Problem> problems = new ArrayList<>();
        Animation animation = AnimationParser.parse("a", map("loop", false, "keyframes", List.of(
                map("time", 1, "y", 1, "easing", "ease-out"),
                map("time", 2.5, "y", 0, "scale", 2, "yaw", 90, "x", 1, "z", -1, "pitch", 5, "roll", 6))), problems);
        assertTrue(problems.isEmpty(), problems.toString());
        assertEquals(3, animation.keyframes().size());
        assertEquals(0, animation.keyframes().getFirst().time());
        assertEquals(Animation.Pose.REST, animation.keyframes().getFirst().pose());
        assertEquals(Animation.Loop.NONE, animation.loop());
        assertEquals(new Animation.Pose(1, 0, -1, 2, 90, 5, 6), animation.keyframes().getLast().pose());
    }

    @Test
    void keyframeProblemsAreAllReportedWithPaths() {
        List<String> paths = problems(map("keyframes", List.of(
                map("time", 0, "y", 99),
                map("time", 0, "scale", 100),
                map("time", -1),
                map("y", 1),
                map("time", 5, "yaw", Double.NaN, "easing", "wobble", "bogus", 1),
                "text")));
        for (String expected : List.of("animation.keyframes[0].y", "animation.keyframes[1].scale",
                "animation.keyframes[1].time", "animation.keyframes[2].time", "animation.keyframes[3].time",
                "animation.keyframes[4].yaw", "animation.keyframes[4].easing", "animation.keyframes[4].bogus",
                "animation.keyframes[5]")) {
            assertTrue(paths.contains(expected), expected + " in " + paths);
        }
    }

    @Test
    void keyframeCountAndDurationAreBounded() {
        List<Object> many = new ArrayList<>();
        for (int index = 0; index < 65; index++) {
            many.add(map("time", index));
        }
        assertTrue(problems(map("keyframes", many)).contains("animation.keyframes"));
        assertTrue(problems(map("keyframes", List.of())).contains("animation.keyframes"));
        assertTrue(problems(map("keyframes", List.of(map("time", 0)))).contains("animation.keyframes"),
                "a single keyframe at 0 has no duration");
        assertTrue(problems(map("keyframes", List.of(map("time", 4000)))).contains("animation.keyframes[0].time"));
        List<Object> sixtyFour = new ArrayList<>();
        for (int index = 0; index < 64; index++) {
            sixtyFour.add(map("time", index));
        }
        assertTrue(problems(map("keyframes", sixtyFour)).isEmpty());
    }

    @Test
    void designsCarryTheirAnimationAndBundledExamplesLoad(@TempDir Path folder) throws IOException {
        for (String name : List.of("holograms/animated.yml", "holograms/keyframes.yml")) {
            Path target = folder.resolve(name);
            Files.createDirectories(target.getParent());
            try (InputStream stream = getClass().getClassLoader().getResourceAsStream(name)) {
                Files.write(target, stream.readAllBytes());
            }
        }
        Result<HologramCatalog> loaded = HologramCatalog.load(folder, Map.of());
        assertTrue(loaded.isAccepted(), loaded.problems().toString());
        HologramDesign animated = loaded.orThrow().design(new Identifier("vibecore", "animated")).orElseThrow();
        assertEquals(3, animated.animation().duration(), EPSILON);
        HologramDesign keyframes = loaded.orThrow().design(new Identifier("vibecore", "keyframes")).orElseThrow();
        assertEquals(Animation.Loop.PING_PONG, keyframes.animation().loop());

        Files.writeString(folder.resolve("holograms/bad.yml"), """
                schema-version: 1
                animation: {preset: float, period: 0.1}
                slides:
                  - lines: ["x"]
                """);
        Result<HologramCatalog> invalid = HologramCatalog.load(folder, Map.of());
        assertFalse(invalid.isAccepted());
        assertEquals("holograms/bad.yml: animation.period", invalid.problems().getFirst().path());
    }

    @Test
    void aFullTurnLoopsWithoutASnap() {
        Animation turn = AnimationParser.presetAnimation("spin", 360, 2, 0, Animation.Loop.LOOP);
        assertTrue(turn.plan().segments().stream().allMatch(segment -> segment.interpolationTicks() > 0));
        assertEquals(40, turn.plan().segments().stream().mapToInt(Animation.Segment::ticks).sum());
    }

    @Test
    void snapsKeepTheCycleLength() {
        for (Animation.Easing easing : Animation.Easing.values()) {
            for (Animation.Loop loop : new Animation.Loop[] {Animation.Loop.LOOP, Animation.Loop.PING_PONG}) {
                Animation.Plan plan = two(easing, loop).plan();
                // one update per tick at most: a segment without a tick would make the cycle longer
                assertTrue(plan.segments().stream().allMatch(segment -> segment.ticks() > 0), easing + " " + loop);
                assertEquals(plan.cycleTicks(),
                        plan.segments().stream().mapToInt(Animation.Segment::ticks).sum(), easing + " " + loop);
            }
        }
    }
}
