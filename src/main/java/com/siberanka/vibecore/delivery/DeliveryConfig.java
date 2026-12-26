package com.siberanka.vibecore.delivery;

import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.project.Identifier;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * The packages of {@code stores.yml}. The file is not one of the editor's design files, so neither a draft
 * nor a design code can change what a purchase gives.
 */
public record DeliveryConfig(Map<String, List<Reward>> packages) {

    public static final String FILE = "stores.yml";
    public static final Pattern PACKAGE = Pattern.compile("[a-z0-9_-]{1,48}");
    private static final Pattern PERMISSION = Pattern.compile("[a-z0-9_.-]{1,128}");
    private static final int MAX_PACKAGES = 256;
    private static final int MAX_REWARDS = 32;
    private static final List<String> KINDS =
            List.of("permission", "badge", "variable", "item", "message", "sound", "open");

    public DeliveryConfig {
        packages = Map.copyOf(packages);
    }

    public static DeliveryConfig empty() {
        return new DeliveryConfig(Map.of());
    }

    public static Result<DeliveryConfig> load(Path dataFolder, Predicate<String> materialExists) {
        Path file = dataFolder.resolve(FILE);
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            return Result.accepted(empty());
        }
        List<Problem> problems = new ArrayList<>();
        Map<String, Object> document = CoreStateLoader.readYaml(file, FILE, problems);
        return document == null ? Result.rejected(problems) : parse(document, materialExists);
    }

    static Result<DeliveryConfig> parse(Map<String, ?> document, Predicate<String> materialExists) {
        List<Problem> problems = new ArrayList<>();
        MapReader root = MapReader.root(document);
        root.rejectUnknownKeys(Set.of("schema-version", "packages"));
        root.integer("schema-version", 1, 1, 1);
        problems.addAll(root.problems());
        Map<String, List<Reward>> packages = new TreeMap<>();
        Object raw = document.get("packages");
        if (raw != null && !(raw instanceof Map<?, ?> map && map.size() <= MAX_PACKAGES)) {
            problems.add(new Problem("packages", "type", "expected at most " + MAX_PACKAGES + " named packages"));
        } else if (raw instanceof Map<?, ?> map) {
            map.forEach((key, value) -> {
                String name = String.valueOf(key);
                String path = "packages." + name;
                if (!PACKAGE.matcher(name).matches()) {
                    problems.add(new Problem(path, "format", "expected [a-z0-9_-]{1,48}"));
                } else if (!(value instanceof Map<?, ?> fields && fields.size() == 1
                        && fields.get("rewards") instanceof List<?> list && !list.isEmpty()
                        && list.size() <= MAX_REWARDS)) {
                    problems.add(new Problem(path, "format", "expected rewards: a list of 1 to " + MAX_REWARDS));
                } else {
                    List<Reward> rewards = new ArrayList<>();
                    for (int i = 0; i < list.size(); i++) {
                        Reward reward = reward(path + ".rewards[" + i + "]", list.get(i), materialExists, problems);
                        if (reward != null) {
                            rewards.add(reward);
                        }
                    }
                    packages.put(name, List.copyOf(rewards));
                }
            });
        }
        return problems.isEmpty() ? Result.accepted(new DeliveryConfig(packages)) : Result.rejected(problems);
    }

    private static Reward reward(String path, Object raw, Predicate<String> materialExists,
                                 List<Problem> problems) {
        if (!(raw instanceof Map<?, ?> map)) {
            problems.add(new Problem(path, "type", "expected a reward such as {item: diamond}"));
            return null;
        }
        List<String> kinds = KINDS.stream().filter(map::containsKey).toList();
        if (kinds.size() != 1) {
            problems.add(new Problem(path, "type", "a reward names exactly one of " + KINDS));
            return null;
        }
        String kind = kinds.getFirst();
        Set<String> allowed = switch (kind) {
            case "permission", "badge" -> Set.of(kind, "reversible");
            case "variable" -> Set.of(kind, "add", "set", "reversible");
            case "item" -> Set.of(kind, "amount");
            default -> Set.of(kind);
        };
        for (Object key : map.keySet()) {
            if (!allowed.contains(String.valueOf(key))) {
                problems.add(new Problem(path + "." + key, "unknown-key", "unknown setting of " + kind));
                return null;
            }
        }
        String target = String.valueOf(map.get(kind));
        Object flag = map.get("reversible");
        if (flag != null && !(flag instanceof Boolean)) {
            problems.add(new Problem(path + ".reversible", "type", "expected true or false"));
            return null;
        }
        boolean reversible = Boolean.TRUE.equals(flag);
        String value = null;
        double amount = 0;
        String invalid = null;
        switch (kind) {
            case "permission" -> invalid = PERMISSION.matcher(target).matches() ? null : "a permission node";
            case "badge", "open" -> {
                var id = Identifier.parse(path, target);
                invalid = id.isAccepted() ? null : "an id such as vip or vibecore:vip";
                target = id.isAccepted() ? id.orThrow().toString() : target;
            }
            case "variable" -> {
                var id = Identifier.parse(path, target);
                target = id.isAccepted() ? id.orThrow().toString() : target;
                Object add = map.get("add");
                Object set = map.get("set");
                if (!id.isAccepted() || (add == null) == (set == null)) {
                    invalid = "a variable with exactly one of add or set";
                } else if (add != null) {
                    if (add instanceof Number number && Double.isFinite(number.doubleValue())
                            && number.doubleValue() != 0) {
                        amount = number.doubleValue();
                    } else {
                        invalid = "a number to add";
                    }
                } else {
                    value = String.valueOf(set);
                    invalid = value.length() <= 256 ? null : "a shorter value";
                }
            }
            case "item" -> {
                Object count = map.containsKey("amount") ? map.get("amount") : 1;
                if (!materialExists.test(target)) {
                    invalid = "an item material";
                } else if (!(count instanceof Integer number && number >= 1 && number <= 2304)) {
                    invalid = "an amount from 1 to 2304";
                } else {
                    amount = number;
                }
            }
            default -> invalid = target.isBlank() || target.length() > 512 ? "text of at most 512 characters" : null;
        }
        if (invalid != null) {
            problems.add(new Problem(path + "." + kind, "format", "expected " + invalid));
            return null;
        }
        String type = kind.equals("variable") ? (value == null ? "variable-add" : "variable-set") : kind;
        return new Reward(type, target, value, amount, reversible);
    }
}
