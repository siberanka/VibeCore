package com.siberanka.vibecore.bedrock;

import java.util.Locale;
import java.util.function.IntPredicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * Rendered text as a Bedrock form shows it: colour codes only, without the
 * characters of the Java resource pack and without actions.
 */
public final class FormText {
    private FormText() {
    }

    public static String of(Component component) {
        return of(component, point -> false);
    }

    /** As {@link #of(Component)}, keeping the pack characters the reader's client can draw. */
    public static String of(Component component, IntPredicate drawable) {
        String text = LegacyComponentSerializer.legacySection().serialize(named(component));
        StringBuilder kept = new StringBuilder(text.length());
        text.codePoints().filter(point -> Character.getType(point) != Character.PRIVATE_USE || drawable.test(point))
                .forEach(kept::appendCodePoint);
        return kept.toString();
    }

    /** Translation keys would be shown as they are, so they are replaced by a readable name. */
    private static Component named(Component component) {
        Component base = component instanceof TranslatableComponent translated
                ? Component.text(readable(translated.key())).style(translated.style()) : component;
        return base.children(component.children().stream().map(FormText::named).toList());
    }

    /** {@code block.minecraft.oak_log} becomes {@code Oak Log}. */
    public static String readable(String key) {
        StringBuilder name = new StringBuilder();
        for (String word : key.substring(key.lastIndexOf('.') + 1).split("_")) {
            if (!word.isEmpty()) {
                name.append(name.isEmpty() ? "" : " ")
                        .append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
            }
        }
        return name.toString();
    }

    static String cut(String text, int length) {
        if (text.length() <= length) {
            return text;
        }
        int end = length - 1;
        if (Character.isHighSurrogate(text.charAt(end - 1)) || text.charAt(end - 1) == '\u00a7') {
            end--;
        }
        return text.substring(0, end) + "\u2026";
    }
}
