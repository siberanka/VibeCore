package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.project.Identifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Rules for the commands a menu declares with {@code open-command}. Pure: no server access. */
public final class OpenCommandNames {

    public static final int MAX_PER_MENU = 8;
    /** Commands of VibeCore itself, which a menu may never take over. */
    public static final Set<String> RESERVED = Set.of("vibecore", "vc");

    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");

    private OpenCommandNames() {
    }

    public static boolean validName(String name) {
        return NAME.matcher(name).matches();
    }

    /**
     * Finds commands that cannot be registered: reserved, declared by two menus,
     * or already taken by something that is not a VibeCore menu command.
     *
     * @param declared menu to its commands
     * @param taken    whether the server already has a foreign command of that name
     */
    public static List<Problem> conflicts(Map<Identifier, List<String>> declared, Predicate<String> taken) {
        return conflicts(declared, taken, id -> "menus/" + id.path() + ".yml");
    }

    /** Like {@link #conflicts(Map, Predicate)} with a custom file label per menu. */
    public static List<Problem> conflicts(Map<Identifier, List<String>> declared, Predicate<String> taken,
                                          java.util.function.Function<Identifier, String> labels) {
        List<Problem> problems = new ArrayList<>();
        Map<String, Identifier> owners = new HashMap<>();
        declared.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            String label = labels.apply(entry.getKey());
            for (String name : entry.getValue()) {
                Identifier previous = owners.putIfAbsent(name, entry.getKey());
                if (RESERVED.contains(name)) {
                    problems.add(new Problem(label, "open-command", "'" + name + "' is a VibeCore command"));
                } else if (previous != null && !previous.equals(entry.getKey())) {
                    problems.add(new Problem(label, "open-command", "'" + name + "' is already the command of menu "
                            + previous));
                } else if (taken.test(name)) {
                    problems.add(new Problem(label, "open-command",
                            "'" + name + "' already exists on this server and is not replaced"));
                }
            }
        });
        return problems;
    }
}
