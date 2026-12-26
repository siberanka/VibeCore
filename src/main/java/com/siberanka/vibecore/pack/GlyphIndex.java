package com.siberanka.vibecore.pack;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/**
 * Glyphs of the most recently built pack, shared with modules that render
 * text. A glyph renders in its own font, so it never replaces a character of
 * the default font.
 */
public final class GlyphIndex {

    public static final Key FONT = Key.key(PackCompiler.NAMESPACE, "glyphs");
    private volatile Map<String, Integer> glyphs = Map.of();
    private volatile Map<Integer, Integer> spaces = Map.of();
    private volatile Map<String, PackCompiler.Backdrop> backgrounds = Map.of();
    private final Set<UUID> withoutPack = ConcurrentHashMap.newKeySet();

    private volatile PackCompiler.Hud hud;

    /** How the built pack draws HUD elements; empty while it holds none. */
    public Optional<PackCompiler.Hud> hud() {
        return Optional.ofNullable(hud);
    }

    public void hud(PackCompiler.Hud hud) {
        this.hud = hud;
    }

    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();
    private volatile Set<String> models = Set.of();

    /** Records the item models that only the built pack provides. */
    public void models(Set<String> models) {
        this.models = Set.copyOf(models);
    }

    /**
     * Whether an item may carry this model for a viewer: a client that declined the pack would draw a
     * model of the pack as a missing-texture cube, so it keeps the vanilla look of the material.
     */
    public boolean showsModel(String model, UUID viewer) {
        return !models.contains(model) || !withoutPack.contains(viewer);
    }

    /** Records whether a player's client reported the pack VibeCore offered as loaded. */
    public void packLoaded(UUID player, boolean has) {
        if (has) {
            loaded.add(player);
        } else {
            loaded.remove(player);
        }
    }

    /** True only on the client's own word; unknown counts as not loaded. */
    public boolean hasLoadedPack(UUID player) {
        return loaded.contains(player);
    }

    public void update(Map<String, Integer> glyphs) {
        update(glyphs, Map.of(), Map.of());
    }

    public void update(Map<String, Integer> glyphs, Map<Integer, Integer> spaces,
                       Map<String, PackCompiler.Backdrop> backgrounds) {
        this.glyphs = Map.copyOf(glyphs);
        this.spaces = Map.copyOf(spaces);
        this.backgrounds = Map.copyOf(backgrounds);
    }

    /**
     * An inventory title with its background in front. On a dark background a title without a colour of its own
     * is written white instead of the client's dark grey.
     */
    public Component behind(String id, UUID viewer, Component title) {
        return background(id, viewer).map(background -> (Component) Component.textOfChildren(background,
                backgrounds.get(id) != null && backgrounds.get(id).dark()
                        ? title.colorIfAbsent(NamedTextColor.WHITE) : title)).orElse(title);
    }

    /** Records whether a player's client is known to lack the pack, so backgrounds are not drawn for them. */
    public void packMissing(UUID player, boolean missing) {
        if (missing) {
            withoutPack.add(player);
        } else {
            withoutPack.remove(player);
        }
    }

    /** Whether the player's client is known to lack the pack. */
    public boolean lacksPack(UUID player) {
        return withoutPack.contains(player);
    }

    /** The ids of the built glyphs, sorted. */
    public java.util.List<String> ids() {
        return glyphs.keySet().stream().sorted().toList();
    }

    /** Whether this is the character of a built glyph, not a space or a background. */
    public boolean isGlyph(int codePoint) {
        return glyphs.containsValue(codePoint);
    }

    public int size() {
        return glyphs.size();
    }

    /** The code point of a built glyph. */
    public Optional<Integer> codePoint(String id) {
        return Optional.ofNullable(glyphs.get(id));
    }

    /**
     * The client multiplies a picture by the text colour, and menu titles (dark grey) and item lore (purple)
     * have one even when the author chose none. Colours glyphs white where no colour was written around them.
     */
    public static Component untinted(Component text) {
        if (text.color() != null) {
            return text;
        }
        if (FONT.equals(text.font())) {
            return text.color(NamedTextColor.WHITE);
        }
        return text.children().isEmpty() ? text
                : text.children(text.children().stream().map(GlyphIndex::untinted).toList());
    }

    public Optional<Component> component(String id) {
        Integer code = glyphs.get(id);
        return code == null ? Optional.empty() : Optional.of(font(new String(Character.toChars(code))));
    }

    /** The character of a built glyph, to be written in {@link #FONT}. */
    public Optional<String> characters(String id) {
        return codePoint(id).map(Character::toString);
    }

    /** The space characters that move what follows by {@code pixels}, for {@link #FONT}; may be empty. */
    public String shift(int pixels) {
        return spaceCharacters(pixels);
    }

    /** Text that moves what follows by {@code pixels}; empty when the pack has no space characters yet. */
    public Component space(int pixels) {
        String characters = spaceCharacters(pixels);
        return characters.isEmpty() ? Component.empty() : font(characters);
    }

    /**
     * A background to put in front of an inventory title. It is drawn and then the position moves back, so
     * the title that follows stays where it was.
     *
     * @return empty when the pack has no such background or the viewer is known not to have the pack
     */
    public Optional<Component> background(String id, UUID viewer) {
        PackCompiler.Backdrop backdrop = backgrounds.get(id);
        if (backdrop == null || withoutPack.contains(viewer)) {
            return Optional.empty();
        }
        String characters = spaceCharacters(backdrop.offsetX())
                + new String(Character.toChars(backdrop.codePoint()))
                + spaceCharacters(-(backdrop.offsetX() + backdrop.advance()));
        // white, so the title colour of the screen does not tint the picture
        return Optional.of(font(characters).color(NamedTextColor.WHITE));
    }

    private String spaceCharacters(int pixels) {
        StringBuilder characters = new StringBuilder();
        int left = Math.max(-4 * PackCompiler.MAX_SPACE_STEP, Math.min(4 * PackCompiler.MAX_SPACE_STEP, pixels));
        for (int step = PackCompiler.MAX_SPACE_STEP; step > 0 && left != 0; step /= 2) {
            while (Math.abs(left) >= step) {
                Integer code = spaces.get(left < 0 ? -step : step);
                if (code == null) {
                    return "";
                }
                characters.appendCodePoint(code);
                left += left < 0 ? step : -step;
            }
        }
        return characters.toString();
    }

    private static Component font(String characters) {
        return Component.text(characters).font(FONT);
    }
}
