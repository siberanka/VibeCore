package com.siberanka.vibecore.badge;

import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.project.Identifier;
import java.util.Map;
import java.nio.file.Path;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.pack.PackSource;
import com.siberanka.vibecore.runtime.ModuleContext;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;

/**
 * Rank badges: named glyphs of the resource pack, listed and previewed with
 * every form needed to use them elsewhere. Badges never grant permissions.
 */
public final class BadgeModule implements VibeModule {

    private final ModuleContext context;
    private volatile BadgeCatalog catalog;

    public BadgeModule(ModuleContext context) {
        this.context = context;
    }

    @Override
    public ModuleId id() {
        return ModuleId.BADGE;
    }

    private Result<BadgeCatalog> load() {
        Result<PackSource> source = PackSource.load(context.plugin().getDataFolder().toPath());
        if (!source.isAccepted()) {
            return Result.rejected(source.problems());
        }
        Set<String> glyphs = source.orThrow().glyphs().keySet();
        return BadgeCatalog.load(context.plugin().getDataFolder().toPath(), glyphs);
    }

    @Override
    public void start() {
        Result<BadgeCatalog> loaded = load();
        if (!loaded.isAccepted()) {
            loaded.problems().forEach(problem -> context.plugin().getLogger().warning("  " + problem));
            throw new IllegalStateException("badge files are invalid");
        }
        catalog = loaded.orThrow();
    }

    @Override
    public void stop() {
    }

    @Override
    public List<Problem> validate(Path candidate, Map<Identifier, VariableDefinition> variables) {
        Result<PackSource> source = PackSource.load(candidate);
        return source.isAccepted()
                ? BadgeCatalog.load(candidate, source.orThrow().glyphs().keySet()).problems() : source.problems();
    }

    @Override
    public List<Problem> reload() {
        Result<BadgeCatalog> loaded = load();
        if (!loaded.isAccepted()) {
            return loaded.problems();
        }
        catalog = loaded.orThrow();
        return List.of();
    }

    public BadgeCatalog catalog() {
        return catalog;
    }

    /** The badge picture, or empty when its glyph is not in the built pack yet. */
    public Optional<Component> picture(BadgeCatalog.Badge badge) {
        return context.glyphs().component(badge.glyph());
    }

    /**
     * What one reader sees for a badge: its picture, or its id when the client cannot draw the pack's
     * characters.
     *
     * @param viewer the reading player, or null for the console
     */
    public Component shown(BadgeCatalog.Badge badge, UUID viewer) {
        if (viewer != null && (context.bedrock().lacksGlyphs(viewer) || context.glyphs().lacksPack(viewer))) {
            return Component.text("[" + badge.id().path() + "]");
        }
        return picture(badge).orElse(Component.text("?"));
    }

    /**
     * Click-to-copy forms of a badge: the character itself, its Java escape,
     * its code point and the MiniMessage tag.
     */
    public Optional<Component> copyForms(BadgeCatalog.Badge badge, UUID viewer, Component hint) {
        return context.glyphs().codePoint(badge.glyph()).map(code -> {
            String character = new String(Character.toChars(code));
            String escape = String.format(Locale.ROOT, "\\u%04X", code);
            String point = String.format(Locale.ROOT, "U+%04X", code);
            String tag = "<glyph:" + badge.glyph() + ">";
            return Component.join(JoinConfiguration.separator(Component.text("  ")),
                    copy(character, shown(badge, viewer), hint),
                    copy(escape, Component.text(escape), hint), copy(point, Component.text(point), hint),
                    copy(tag, Component.text(tag), hint));
        });
    }

    private static Component copy(String value, Component label, Component hint) {
        return label.color(NamedTextColor.WHITE)
                .clickEvent(ClickEvent.copyToClipboard(value))
                .hoverEvent(HoverEvent.showText(hint));
    }
}
