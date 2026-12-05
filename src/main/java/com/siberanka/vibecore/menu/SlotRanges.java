package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.core.validation.Problem;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads slot lists written as ranges and numbers: {@code "10-16,19-25,31"} or
 * a list such as {@code [10, "12-14"]}. Slots keep the order in which they are
 * written, must lie inside the inventory and may not repeat.
 */
public final class SlotRanges {

    private static final Pattern TOKEN = Pattern.compile("([0-9]{1,3})(?:-([0-9]{1,3}))?");

    private SlotRanges() {
    }

    /**
     * @param size number of slots of the inventory
     * @return the slots, or an empty list after adding problems
     */
    public static List<Integer> parse(String path, Object raw, int size, List<Problem> problems) {
        List<String> tokens = new ArrayList<>();
        if (raw instanceof String text) {
            for (String part : text.split(",", -1)) {
                tokens.add(part.trim());
            }
        } else if (raw instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Integer || entry instanceof String) {
                    tokens.add(String.valueOf(entry).trim());
                } else {
                    problems.add(new Problem(path, "type", "expected slot numbers or ranges such as 10-16"));
                    return List.of();
                }
            }
        } else {
            problems.add(new Problem(path, "type", "expected slot ranges such as \"10-16,19-25\""));
            return List.of();
        }
        if (tokens.isEmpty()) {
            problems.add(new Problem(path, "type", "expected at least one slot"));
            return List.of();
        }
        List<Integer> slots = new ArrayList<>();
        for (String token : tokens) {
            Matcher matcher = TOKEN.matcher(token);
            if (!matcher.matches()) {
                problems.add(new Problem(path, "format", "'" + token + "' is not a slot or a range such as 10-16"));
                return List.of();
            }
            int from = Integer.parseInt(matcher.group(1));
            int to = matcher.group(2) == null ? from : Integer.parseInt(matcher.group(2));
            if (from > to || to >= size) {
                problems.add(new Problem(path, "range", "'" + token + "' must be ascending and within 0 to " + (size - 1)));
                return List.of();
            }
            for (int slot = from; slot <= to; slot++) {
                if (slots.contains(slot)) {
                    problems.add(new Problem(path, "duplicate", "slot " + slot + " is listed twice"));
                    return List.of();
                }
                slots.add(slot);
            }
        }
        return slots;
    }
}
