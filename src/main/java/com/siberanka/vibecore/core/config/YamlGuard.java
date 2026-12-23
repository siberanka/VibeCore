package com.siberanka.vibecore.core.config;

import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * Checks a YAML document before the server's loader sees it. That loader
 * allows any number of aliases and follows each of them again, so a short file
 * could stand for billions of values, or for a document that contains itself.
 * Here every distinct value is visited once, which keeps the check cheap.
 */
final class YamlGuard {

    static final long MAX_VALUES = 200_000;
    static final int MAX_DEPTH = 64;
    private static final int MAX_ALIASES = 1_000;

    private final IdentityHashMap<Object, Long> sizes = new IdentityHashMap<>();
    private final IdentityHashMap<Object, Boolean> open = new IdentityHashMap<>();

    private YamlGuard() {
    }

    private static final class Refused extends RuntimeException {
        private Refused(String reason) {
            super(reason, null, false, false);
        }
    }

    /** Why the document must not be loaded, or empty when it is fine or only has a syntax error. */
    static Optional<String> refusal(String text) {
        LoaderOptions options = new LoaderOptions();
        options.setMaxAliasesForCollections(MAX_ALIASES);
        options.setNestingDepthLimit(MAX_DEPTH);
        options.setAllowRecursiveKeys(false);
        try {
            new YamlGuard().size(new Yaml(new SafeConstructor(options)).load(text), 0);
            return Optional.empty();
        } catch (Refused refused) {
            return Optional.of(refused.getMessage());
        } catch (YAMLException invalid) {
            return Optional.of("invalid or unsupported YAML");
        } catch (StackOverflowError tooDeep) {
            return Optional.of("nested too deeply");
        }
    }

    private long size(Object value, int depth) {
        if (!(value instanceof Map<?, ?>) && !(value instanceof Collection<?>)) {
            return 1;
        }
        if (depth >= MAX_DEPTH) {
            throw new Refused("nested deeper than " + MAX_DEPTH);
        }
        Long known = sizes.get(value);
        if (known != null) {
            return known;
        }
        if (open.put(value, true) != null) {
            throw new Refused("an alias refers to a value that contains it");
        }
        long total = 1;
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if ("==".equals(entry.getKey())) {
                    throw new Refused("serialised objects ('==') are not accepted");
                }
                total = add(total, size(entry.getKey(), depth + 1));
                total = add(total, size(entry.getValue(), depth + 1));
            }
        } else {
            for (Object element : (Collection<?>) value) {
                total = add(total, size(element, depth + 1));
            }
        }
        open.remove(value);
        sizes.put(value, total);
        return total;
    }

    private static long add(long total, long more) {
        long sum = total + more;
        if (sum > MAX_VALUES) {
            throw new Refused("more than " + MAX_VALUES + " values after expanding aliases");
        }
        return sum;
    }
}
