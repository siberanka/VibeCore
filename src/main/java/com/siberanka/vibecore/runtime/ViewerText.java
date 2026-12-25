package com.siberanka.vibecore.runtime;

import com.siberanka.vibecore.admin.PanelTags;
import com.siberanka.vibecore.admin.AdminPanel;
import com.siberanka.vibecore.core.text.MiniText;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.integration.chat.ChatProfiles;
import com.siberanka.vibecore.integration.placeholder.PlaceholderApi;
import com.siberanka.vibecore.pack.GlyphIndex;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableValue;
import com.siberanka.vibecore.world.PlayerWorld;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;

/**
 * Renders owner-written MiniMessage text for one viewer. Besides formatting
 * it resolves {@code <player>}, {@code <var:key>}, {@code <data:name>},
 * {@code <papi:identifier>}, {@code <glyph:id>}, {@code <space:pixels>} and the chat plugin's
 * {@code <prefix>} and {@code <suffix>}. Every inserted value is
 * plain text, so values can never add click, hover or other tags.
 */
public final class ViewerText {

    private static final LegacyComponentSerializer CHAT_TEXT = LegacyComponentSerializer.builder()
            .character('&').hexColors().useUnusualXRepeatedCharacterHexFormat().build();
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private final VariableService variables;
    private final GlyphIndex glyphs;
    private final PlaceholderApi placeholders;
    private final AdminPanel panel;

    private final Predicate<UUID> withoutFont;

    /**
     * @param withoutFont viewers whose client cannot draw the pack's characters at all
     */
    public ViewerText(VariableService variables, GlyphIndex glyphs, PlaceholderApi placeholders, AdminPanel panel,
                      Predicate<UUID> withoutFont) {
        this.withoutFont = withoutFont;
        this.variables = variables;
        this.glyphs = glyphs;
        this.placeholders = placeholders;
        this.panel = panel;
    }

    private static String joined(ArgumentQueue arguments) {
        StringBuilder text = new StringBuilder();
        while (arguments.hasNext()) {
            text.append(text.isEmpty() ? "" : ":").append(arguments.pop().value());
        }
        return text.toString();
    }

    /** Colour codes as chat plugins write them; legacy text cannot carry click or hover actions. */
    static Component legacy(String text) {
        return CHAT_TEXT.deserialize(text.replace('\u00a7', '&'));
    }

    /**
     * @param session the open screen session whose session variables are visible, or null
     */
    public Component render(String template, Player viewer, PlayerWorld world, UUID session) {
        return render(template, viewer, world, session, TagResolver.empty());
    }

    /**
     * Like {@link #render(String, Player, PlayerWorld, UUID)} with extra resolvers, for example menu arguments.
     */
    public Component render(String template, Player viewer, PlayerWorld world, UUID session, TagResolver extra) {
        VariableContext context = VariableContext.session(viewer.getUniqueId(), session);
        TagResolver variable = TagResolver.resolver("var", (arguments, ignored) -> {
            Result<Identifier> id = Identifier.parse("var", joined(arguments));
            Result<VariableValue> value = id.isAccepted() ? variables.store().get(id.orThrow(), context)
                    : Result.rejected(id.problems());
            return Tag.inserting(Component.text(value.isAccepted() ? value.orThrow().canonical() : "?"));
        });
        TagResolver data = TagResolver.resolver("data", (arguments, ignored) -> {
            Result<VariableValue> value = world.data(joined(arguments));
            return Tag.inserting(Component.text(value.isAccepted() ? value.orThrow().canonical() : "?"));
        });
        TagResolver papi = TagResolver.resolver("papi", (arguments, ignored) -> Tag.inserting(
                LegacyComponentSerializer.legacySection().deserialize(
                        placeholders.expand(viewer, joined(arguments)).orElse(""))));
        TagResolver glyph = TagResolver.resolver("glyph", (arguments, ignored) -> Tag.selfClosingInserting(
                withoutFont.test(viewer.getUniqueId()) ? Component.empty()
                        : glyphs.component(joined(arguments)).orElse(Component.empty())));
        TagResolver space = TagResolver.resolver("space", (arguments, ignored) -> {
            String pixels = joined(arguments);
            return Tag.selfClosingInserting(pixels.matches("-?[0-9]{1,4}") && !withoutFont.test(viewer.getUniqueId())
                    ? glyphs.space(Integer.parseInt(pixels)) : Component.empty());
        });
        TagResolver prefix = TagResolver.resolver("prefix", (arguments, ignored) -> Tag.selfClosingInserting(
                legacy(ChatProfiles.of(viewer).prefix())));
        TagResolver suffix = TagResolver.resolver("suffix", (arguments, ignored) -> Tag.selfClosingInserting(
                legacy(ChatProfiles.of(viewer).suffix())));
        return GlyphIndex.untinted(miniMessage.deserialize(MiniText.clean(template), variable, data, papi, glyph,
                space, prefix, suffix, Placeholder.unparsed("player", viewer.getName()),
                PanelTags.render(panel, viewer), extra));
    }
}
