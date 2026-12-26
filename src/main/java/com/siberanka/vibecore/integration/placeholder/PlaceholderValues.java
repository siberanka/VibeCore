package com.siberanka.vibecore.integration.placeholder;

import com.siberanka.vibecore.badge.BadgeCatalog;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.pack.GlyphIndex;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableScope;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableValue;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Values VibeCore offers to other plugins as {@code %vibecore_<params>%}
 * placeholders. Only reads: nothing here can change a variable. Callers may
 * be on any thread, so every source used here is safe to read concurrently.
 *
 * <ul>
 *   <li>{@code var_<variable>}: the player's value, or the server value of a
 *       persistent-global variable. Session variables belong to one open
 *       screen and are never offered.</li>
 *   <li>{@code glyph_<glyph>}: the character of a built glyph.</li>
 *   <li>{@code badge_<badge>}: the glyph character of a badge.</li>
 *   <li>{@code badgename_<badge>}: the badge's display name.</li>
 * </ul>
 */
public final class PlaceholderValues {

    /** Longest parameter text accepted, to bound parsing work. */
    static final int MAX_PARAMS = 160;

    private final Supplier<VariableStore> store;
    private final GlyphIndex glyphs;
    private final Supplier<Optional<BadgeCatalog>> badges;

    private final Predicate<UUID> plainText;

    public PlaceholderValues(Supplier<VariableStore> store, GlyphIndex glyphs,
                             Supplier<Optional<BadgeCatalog>> badges) {
        this(store, glyphs, badges, player -> false);
    }

    /** @param plainText players whose client cannot draw the pack characters */
    public PlaceholderValues(Supplier<VariableStore> store, GlyphIndex glyphs,
                             Supplier<Optional<BadgeCatalog>> badges, Predicate<UUID> plainText) {
        this.plainText = plainText;
        this.store = store;
        this.glyphs = glyphs;
        this.badges = badges;
    }

    /**
     * @param player the player the placeholder is resolved for, or null when
     *               there is none (only server-wide values resolve then)
     * @return the value, or empty for an unknown placeholder, which lets
     *         PlaceholderAPI leave the text unchanged
     */
    public Optional<String> resolve(UUID player, String params) {
        if (params == null || params.isEmpty() || params.length() > MAX_PARAMS) {
            return Optional.empty();
        }
        int split = params.indexOf('_');
        if (split <= 0 || split == params.length() - 1) {
            return Optional.empty();
        }
        String kind = params.substring(0, split);
        String argument = params.substring(split + 1);
        return switch (kind) {
            case "var" -> variable(player, argument);
            case "glyph" -> glyph(argument).map(text -> plain(player) ? "" : text);
            case "badge" -> badge(argument).flatMap(badge -> glyph(badge.glyph())
                    .map(text -> plain(player) ? "[" + badge.id().path() + "]" : text));
            case "badgename" -> badge(argument).map(BadgeCatalog.Badge::name);
            default -> Optional.empty();
        };
    }

    private Optional<String> variable(UUID player, String argument) {
        VariableStore current = store.get();
        Result<Identifier> id = Identifier.parse("placeholder", argument);
        if (current == null || !id.isAccepted()) {
            return Optional.empty();
        }
        Result<VariableDefinition> definition = current.definition(id.orThrow());
        if (!definition.isAccepted()) {
            return Optional.empty();
        }
        VariableScope scope = definition.orThrow().scope();
        VariableContext context;
        if (scope == VariableScope.SESSION) {
            return Optional.empty();
        } else if (scope.playerBound()) {
            if (player == null) {
                return Optional.empty();
            }
            context = VariableContext.player(player);
        } else {
            context = VariableContext.GLOBAL;
        }
        Result<VariableValue> value = current.get(id.orThrow(), context);
        return value.isAccepted() ? Optional.of(value.orThrow().canonical()) : Optional.empty();
    }

    private boolean plain(UUID player) {
        return player != null && plainText.test(player);
    }

    private Optional<String> glyph(String id) {
        return glyphs.codePoint(id).map(code -> new String(Character.toChars(code)));
    }

    private Optional<BadgeCatalog.Badge> badge(String argument) {
        Result<Identifier> id = Identifier.parse("placeholder", argument);
        if (!id.isAccepted()) {
            return Optional.empty();
        }
        return badges.get().flatMap(catalog -> catalog.badge(id.orThrow()));
    }
}
