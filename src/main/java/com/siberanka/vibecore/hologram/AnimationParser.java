package com.siberanka.vibecore.hologram;

import com.siberanka.vibecore.core.validation.Problem;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the {@code animation:} section of a design. Every defect is reported
 * with its path.
 *
 * <pre>
 * animation:
 *   preset: float          # float, spin, pulse, bounce or sway
 *   amplitude: 0.1         # blocks (float, bounce), degrees (spin, sway), scale change (pulse)
 *   period: 3              # seconds, at least 0.25
 *   phase: 0               # seconds, to desynchronise placements
 *   loop: true             # true, false or ping-pong
 *
 * animation:
 *   loop: ping-pong
 *   keyframes:             # at most 64, times strictly increasing; poses are absolute
 *     - {time: 0, y: 0}
 *     - {time: 1.5, y: 0.3, scale: 1.2, yaw: 90, easing: ease-in-out}
 * </pre>
 */
public final class AnimationParser {

    private static final Set<String> ROOT_KEYS = Set.of("preset", "amplitude", "period", "phase", "loop", "keyframes");
    private static final Set<String> FRAME_KEYS = Set.of("time", "x", "y", "z", "scale", "yaw", "pitch", "roll",
            "easing");
    private static final Set<String> PRESETS = Set.of("float", "spin", "pulse", "bounce", "sway");

    private AnimationParser() {
    }

    /** @return the animation, or null after adding problems */
    public static Animation parse(String path, Object raw, List<Problem> problems) {
        if (!(raw instanceof Map<?, ?> rawSection)) {
            problems.add(new Problem(path, "type", "expected an animation section"));
            return null;
        }
        Map<String, Object> section = new LinkedHashMap<>();
        rawSection.forEach((key, value) -> section.put(String.valueOf(key), value));
        int before = problems.size();
        section.keySet().stream().filter(key -> !ROOT_KEYS.contains(key)).forEach(key ->
                problems.add(new Problem(path + "." + key, "unknown-key", "unknown setting")));
        boolean preset = section.get("preset") != null;
        boolean frames = section.get("keyframes") != null;
        if (preset == frames) {
            problems.add(new Problem(path, "animation", "set exactly one of preset or keyframes"));
            return null;
        }
        Double phase = number(path + ".phase", section.get("phase"), 0, Animation.MAX_SECONDS, 0.0, problems);
        Animation.Loop loop = loop(path + ".loop", section.get("loop"), problems);
        Animation animation = null;
        if (preset) {
            animation = preset(path, section, phase == null ? 0 : phase, loop, problems);
        } else if (section.get("amplitude") != null || section.get("period") != null) {
            problems.add(new Problem(path, "animation", "amplitude and period belong to presets"));
        } else {
            animation = keyframes(path, section.get("keyframes"), phase == null ? 0 : phase, loop, problems);
        }
        return problems.size() == before ? animation : null;
    }

    private static Animation.Loop loop(String path, Object raw, List<Problem> problems) {
        if (raw == null) {
            return Animation.Loop.LOOP;
        }
        if (raw instanceof Boolean flag) {
            return flag ? Animation.Loop.LOOP : Animation.Loop.NONE;
        }
        if (raw instanceof String text && text.equalsIgnoreCase("ping-pong")) {
            return Animation.Loop.PING_PONG;
        }
        problems.add(new Problem(path, "format", "use true, false or ping-pong"));
        return Animation.Loop.LOOP;
    }

    private static Double number(String path, Object raw, double min, double max, Double fallback,
                                 List<Problem> problems) {
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())) {
            problems.add(new Problem(path, "type", "expected a finite number"));
            return null;
        }
        if (number.doubleValue() < min || number.doubleValue() > max) {
            problems.add(new Problem(path, "range", "must be between " + min + " and " + max));
            return null;
        }
        return number.doubleValue();
    }

    private static Animation preset(String path, Map<String, Object> section, double phase, Animation.Loop loop,
                                    List<Problem> problems) {
        if (!(section.get("preset") instanceof String name) || !PRESETS.contains(name)) {
            problems.add(new Problem(path + ".preset", "format", "use float, spin, pulse, bounce or sway"));
            return null;
        }
        double[] range = switch (name) {
            case "float", "bounce" -> new double[] {0, 4, name.equals("float") ? 0.1 : 0.25};
            case "pulse" -> new double[] {0, 0.9, 0.1};
            case "sway" -> new double[] {0, 90, 8};
            default -> new double[] {-Animation.MAX_ANGLE, Animation.MAX_ANGLE, 360};
        };
        Double amplitude = number(path + ".amplitude", section.get("amplitude"), range[0], range[1], range[2], problems);
        Double period = number(path + ".period", section.get("period"), Animation.MIN_PERIOD, Animation.MAX_SECONDS,
                2.0, problems);
        if (amplitude == null || period == null) {
            return null;
        }
        if (name.equals("spin") && amplitude == 0) {
            problems.add(new Problem(path + ".amplitude", "range", "a spin needs a non-zero angle"));
            return null;
        }
        return presetAnimation(name, amplitude, period, phase, loop);
    }

    /** Builds a preset; values must already be validated. */
    public static Animation presetAnimation(String name, double amplitude, double period, double phase,
                                            Animation.Loop loop) {
        float a = (float) amplitude;
        List<Animation.Keyframe> frames = new ArrayList<>();
        double quarter = period / 4;
        switch (name) {
            case "float", "sway" -> {
                boolean sway = name.equals("sway");
                float[] values = {0, a, 0, -a, 0};
                Animation.Easing[] easing = {Animation.Easing.EASE_OUT, Animation.Easing.EASE_IN,
                        Animation.Easing.EASE_OUT, Animation.Easing.EASE_IN, Animation.Easing.LINEAR};
                for (int index = 0; index < values.length; index++) {
                    frames.add(new Animation.Keyframe(quarter * index, sway
                            ? new Animation.Pose(0, 0, 0, 1, 0, 0, values[index])
                            : new Animation.Pose(0, values[index], 0, 1, 0, 0, 0), easing[index]));
                }
            }
            case "bounce" -> {
                frames.add(new Animation.Keyframe(0, Animation.Pose.REST, Animation.Easing.EASE_OUT));
                frames.add(new Animation.Keyframe(period / 2, new Animation.Pose(0, a, 0, 1, 0, 0, 0),
                        Animation.Easing.EASE_IN));
                frames.add(new Animation.Keyframe(period, Animation.Pose.REST, Animation.Easing.LINEAR));
            }
            case "pulse" -> {
                frames.add(new Animation.Keyframe(0, Animation.Pose.REST, Animation.Easing.EASE_IN_OUT));
                frames.add(new Animation.Keyframe(period / 2, new Animation.Pose(0, 0, 0, 1 + a, 0, 0, 0),
                        Animation.Easing.EASE_IN_OUT));
                frames.add(new Animation.Keyframe(period, Animation.Pose.REST, Animation.Easing.LINEAR));
            }
            default -> {
                frames.add(new Animation.Keyframe(0, Animation.Pose.REST, Animation.Easing.LINEAR));
                frames.add(new Animation.Keyframe(period, new Animation.Pose(0, 0, 0, 1, a, 0, 0),
                        Animation.Easing.LINEAR));
            }
        }
        return new Animation(frames, loop, phase);
    }

    private static Animation keyframes(String path, Object raw, double phase, Animation.Loop loop,
                                       List<Problem> problems) {
        if (!(raw instanceof List<?> list) || list.isEmpty() || list.size() > Animation.MAX_KEYFRAMES) {
            problems.add(new Problem(path + ".keyframes", "type",
                    "expected 1 to " + Animation.MAX_KEYFRAMES + " keyframes"));
            return null;
        }
        int before = problems.size();
        List<Animation.Keyframe> frames = new ArrayList<>();
        double previous = -1;
        for (int index = 0; index < list.size(); index++) {
            String at = path + ".keyframes[" + index + "]";
            if (!(list.get(index) instanceof Map<?, ?> rawFrame)) {
                problems.add(new Problem(at, "type", "expected a keyframe section"));
                continue;
            }
            Map<String, Object> frame = new LinkedHashMap<>();
            rawFrame.forEach((key, value) -> frame.put(String.valueOf(key), value));
            frame.keySet().stream().filter(key -> !FRAME_KEYS.contains(key)).forEach(key ->
                    problems.add(new Problem(at + "." + key, "unknown-key", "unknown setting")));
            Double time = frame.get("time") == null ? null
                    : number(at + ".time", frame.get("time"), 0, Animation.MAX_SECONDS, null, problems);
            if (frame.get("time") == null) {
                problems.add(new Problem(at + ".time", "missing", "a keyframe needs a time in seconds"));
            }
            Double x = number(at + ".x", frame.get("x"), -Animation.MAX_OFFSET, Animation.MAX_OFFSET, 0.0, problems);
            Double y = number(at + ".y", frame.get("y"), -Animation.MAX_OFFSET, Animation.MAX_OFFSET, 0.0, problems);
            Double z = number(at + ".z", frame.get("z"), -Animation.MAX_OFFSET, Animation.MAX_OFFSET, 0.0, problems);
            Double scale = number(at + ".scale", frame.get("scale"), Animation.MIN_SCALE, Animation.MAX_SCALE, 1.0,
                    problems);
            Double yaw = number(at + ".yaw", frame.get("yaw"), -Animation.MAX_ANGLE, Animation.MAX_ANGLE, 0.0, problems);
            Double pitch = number(at + ".pitch", frame.get("pitch"), -Animation.MAX_ANGLE, Animation.MAX_ANGLE, 0.0,
                    problems);
            Double roll = number(at + ".roll", frame.get("roll"), -Animation.MAX_ANGLE, Animation.MAX_ANGLE, 0.0,
                    problems);
            Animation.Easing easing = Animation.Easing.LINEAR;
            if (frame.get("easing") != null) {
                easing = frame.get("easing") instanceof String key ? Animation.Easing.fromKey(key) : null;
                if (easing == null) {
                    problems.add(new Problem(at + ".easing", "format",
                            "use linear, ease-in, ease-out, ease-in-out or step"));
                    easing = Animation.Easing.LINEAR;
                }
            }
            if (time != null) {
                if (time <= previous) {
                    problems.add(new Problem(at + ".time", "order", "times must strictly increase"));
                }
                previous = time;
            }
            if (time != null && x != null && y != null && z != null && scale != null && yaw != null && pitch != null
                    && roll != null) {
                frames.add(new Animation.Keyframe(time, new Animation.Pose(x.floatValue(), y.floatValue(),
                        z.floatValue(), scale.floatValue(), yaw.floatValue(), pitch.floatValue(), roll.floatValue()),
                        easing));
            }
        }
        if (problems.size() != before) {
            return null;
        }
        if (frames.getFirst().time() > 0) {
            frames.addFirst(new Animation.Keyframe(0, Animation.Pose.REST, Animation.Easing.LINEAR));
        }
        if (frames.size() < 2 || frames.size() > Animation.MAX_KEYFRAMES) {
            problems.add(new Problem(path + ".keyframes", "type", "the animation needs a duration above zero and at most "
                    + Animation.MAX_KEYFRAMES + " keyframes"));
            return null;
        }
        return new Animation(frames, loop, phase);
    }
}
