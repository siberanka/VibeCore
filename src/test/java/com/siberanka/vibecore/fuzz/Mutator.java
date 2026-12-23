package com.siberanka.vibecore.fuzz;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Deterministic random damage for parser inputs. The seed is fixed, so a
 * failure repeats. Set {@code -Dvibecore.fuzz.rounds} to run longer.
 */
public final class Mutator {

    private static final String[] TOKENS = {"<", ">", "{", "}", "[", "]", ":", " ", "\n", "  ", "- ", "\"", "'",
            "&a", "*a", "<<: ", "!!", "|", "#", "%", "\\", "/", "..", "=", "_", ",", "?", "§", "\u0000", "\u202e",
            "é", "😀", "-1", "0", "1", "999999999999999999999", "1e999", "NaN", "null", "true", "{arg1}",
            "{lang:shop.", "{price:", "{quota:", "<var:", "<click:run_command:/op x>", "player", "var", "emit",
            "type", "slot", "==: "};

    private final Random random;

    public Mutator(long seed) {
        random = new Random(seed);
    }

    public static int rounds(int normal) {
        return Integer.getInteger("vibecore.fuzz.rounds", normal);
    }

    public int below(int bound) {
        return random.nextInt(bound);
    }

    private String token() {
        return TOKENS[random.nextInt(TOKENS.length)];
    }

    /** A short string made of syntax fragments. */
    public String noise() {
        StringBuilder text = new StringBuilder();
        for (int index = random.nextInt(24); index > 0; index--) {
            text.append(random.nextInt(8) == 0 ? String.valueOf((char) random.nextInt(0x2500)) : token());
        }
        return text.toString();
    }

    /** The text with a few pieces removed, repeated or replaced. */
    public String text(String base) {
        StringBuilder text = new StringBuilder(base);
        for (int change = 1 + random.nextInt(6); change > 0; change--) {
            int at = random.nextInt(text.length() + 1);
            int end = Math.min(text.length(), at + random.nextInt(32));
            switch (random.nextInt(4)) {
                case 0 -> text.delete(at, end);
                case 1 -> text.insert(at, token());
                case 2 -> text.insert(at, text.substring(at, end));
                default -> text.replace(at, end, noise());
            }
        }
        return text.toString();
    }

    public byte[] bytes(byte[] base) {
        byte[] bytes = base.clone();
        if (random.nextInt(5) == 0) {
            return Arrays.copyOf(bytes, random.nextInt(bytes.length + 1));
        }
        for (int change = 1 + random.nextInt(8); change > 0 && bytes.length > 0; change--) {
            bytes[random.nextInt(bytes.length)] = (byte) (random.nextBoolean() ? random.nextInt(256) : 0xFF);
        }
        return bytes;
    }

    private Object scalar() {
        return switch (random.nextInt(9)) {
            case 0 -> null;
            case 1 -> random.nextBoolean();
            case 2 -> random.nextInt(10) - 3;
            case 3 -> Integer.MAX_VALUE;
            case 4 -> Long.MIN_VALUE;
            case 5 -> random.nextBoolean() ? Double.NaN : Double.POSITIVE_INFINITY;
            case 6 -> "x".repeat(random.nextInt(5000));
            default -> noise();
        };
    }

    /** A parsed document with some values replaced by other types and some entries added or dropped. */
    public Object tree(Object node) {
        if (random.nextInt(40) == 0) {
            return switch (random.nextInt(4)) {
                case 0 -> List.of();
                case 1 -> {
                    Map<String, Object> other = new LinkedHashMap<>();
                    other.put(noise(), scalar());
                    yield other;
                }
                case 2 -> new ArrayList<>(Arrays.asList(node, scalar()));
                default -> scalar();
            };
        }
        if (node instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, value) -> {
                if (random.nextInt(30) != 0) {
                    copy.put(String.valueOf(key), tree(value));
                }
            });
            if (random.nextInt(30) == 0) {
                copy.put(noise(), scalar());
            }
            return copy;
        }
        if (node instanceof List<?> list) {
            List<Object> copy = new ArrayList<>();
            list.forEach(value -> copy.add(tree(value)));
            if (random.nextInt(30) == 0) {
                copy.add(scalar());
            }
            return copy;
        }
        return node;
    }
}
