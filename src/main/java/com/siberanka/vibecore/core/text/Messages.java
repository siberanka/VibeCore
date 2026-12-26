package com.siberanka.vibecore.core.text;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Renders catalog templates with MiniMessage. Arguments are inserted as
 * unparsed literal text, so player-controlled values can never become
 * formatting, click or command tags.
 */
public final class Messages {

    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private final Supplier<MessageCatalog> catalog;
    private final Supplier<String> defaultLocale;

    public Messages(Supplier<MessageCatalog> catalog, Supplier<String> defaultLocale) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.defaultLocale = Objects.requireNonNull(defaultLocale, "defaultLocale");
    }

    public String localeOf(CommandSender sender) {
        if (sender instanceof Player player) {
            Locale locale = player.locale();
            return MessageCatalog.resolveLocale(locale.toLanguageTag(), defaultLocale.get());
        }
        return MessageCatalog.resolveLocale(null, defaultLocale.get());
    }

    /**
     * A property or value name of the editor forms in a language, or the name itself when there is no word
     * for it.
     */
    public String word(String locale, String name) {
        String key = "editor.word." + name;
        return catalog.get().has(key) ? catalog.get().template(locale, key) : name;
    }

    /** Why a change to a draft was refused, in a language; a reason with no translation is returned as it is. */
    public String reason(String locale, String reason) {
        String key = reasonKey(reason);
        return catalog.get().has(key) ? catalog.get().template(locale, key) : reason;
    }

    static String reasonKey(String reason) {
        return "editor.refused." + String.join("-", reason.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"));
    }

    /** Renders a message; {@code arguments} alternate placeholder names and values. */
    public Component render(String locale, String key, String... arguments) {
        return render(locale, key, TagResolver.empty(), arguments);
    }

    /**
     * Renders a message with additional component placeholders, for values
     * that are themselves rendered from trusted templates.
     */
    public Component render(String locale, String key, TagResolver components, String... arguments) {
        if (arguments.length % 2 != 0) {
            throw new IllegalArgumentException("Arguments must be name/value pairs");
        }
        TagResolver.Builder resolver = TagResolver.builder().resolver(components);
        for (int index = 0; index < arguments.length; index += 2) {
            resolver.resolver(Placeholder.unparsed(arguments[index],
                    Objects.requireNonNullElse(arguments[index + 1], "")));
        }
        return miniMessage.deserialize(MiniText.clean(catalog.get().template(locale, key)), resolver.build());
    }

    /** The raw template of a message in the sender's language. */
    public String template(CommandSender sender, String key) {
        return catalog.get().template(localeOf(sender), key);
    }

    /** Sends a prefixed message, for standalone notifications. */
    public void send(CommandSender sender, String key, String... arguments) {
        String locale = localeOf(sender);
        Audience audience = sender;
        audience.sendMessage(render(locale, "prefix").append(render(locale, key, arguments)));
    }

    /** Sends a message without the prefix, for lines of a multi-line listing. */
    public void sendLine(CommandSender sender, String key, String... arguments) {
        Audience audience = sender;
        audience.sendMessage(render(localeOf(sender), key, arguments));
    }
}
