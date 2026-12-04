package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.core.validation.Result;
import java.util.List;
import java.util.regex.Pattern;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

/**
 * Words typed after a menu command, for one menu session. They are available
 * to menu text as {@code {arg1}} to {@code {arg9}} and {@code {args}} and are
 * always inserted as plain text, so a value can never add formatting, click or
 * hover tags. They are never inserted into command templates: no typed,
 * syntax-safe mechanism exists for free text there.
 */
public record MenuArguments(List<String> values) {

    public static final int MAX_COUNT = 9;
    public static final int MAX_LENGTH = 64;
    public static final MenuArguments NONE = new MenuArguments(List.of());

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(arg[1-9]|args)\\}");

    public MenuArguments {
        values = List.copyOf(values);
    }

    /** Accepts at most nine words of at most 64 characters without control, formatting or section characters. */
    public static Result<MenuArguments> sanitize(List<String> raw) {
        if (raw.size() > MAX_COUNT) {
            return Result.rejected("args", "count", "at most " + MAX_COUNT + " arguments are accepted");
        }
        for (String value : raw) {
            if (value.isEmpty() || value.length() > MAX_LENGTH) {
                return Result.rejected("args", "length", "each argument must be 1 to " + MAX_LENGTH + " characters");
            }
            boolean unsafe = value.codePoints().anyMatch(point -> Character.isISOControl(point) || point == '§'
                    || Character.getType(point) == Character.FORMAT);
            if (unsafe) {
                return Result.rejected("args", "characters", "arguments must not contain control or formatting characters");
            }
        }
        return Result.accepted(new MenuArguments(raw));
    }

    /** All words joined by single spaces. */
    public String joined() {
        return String.join(" ", values);
    }

    /** The word for a 1-based position, or empty text when it was not given. */
    public String arg(int position) {
        return position >= 1 && position <= values.size() ? values.get(position - 1) : "";
    }

    /** Turns owner-written {@code {argN}} and {@code {args}} into MiniMessage placeholder tags. */
    public static String rewrite(String template) {
        return template.indexOf('{') < 0 ? template : PLACEHOLDER.matcher(template).replaceAll("<$1>");
    }

    /** Resolver that inserts every argument as unparsed text; missing arguments become empty text. */
    public TagResolver resolver() {
        TagResolver.Builder builder = TagResolver.builder();
        for (int position = 1; position <= MAX_COUNT; position++) {
            builder.resolver(Placeholder.unparsed("arg" + position, arg(position)));
        }
        builder.resolver(Placeholder.unparsed("args", joined()));
        return builder.build();
    }
}
