package com.siberanka.vibecore.admin;

import com.siberanka.vibecore.pack.GlyphIndex;
import com.siberanka.vibecore.pack.HubArt;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Dresses the admin chests with the pack's background and icons, only for a
 * player whose client said it loaded the pack. Everyone else, and everyone
 * while the pack is off or {@code hub-theme: none}, sees plain vanilla items.
 */
public final class HubTheme {

    private final GlyphIndex glyphs;
    private final Predicate<UUID> bedrock;

    public HubTheme(GlyphIndex glyphs, Predicate<UUID> bedrock) {
        this.glyphs = glyphs;
        this.bedrock = bedrock;
    }

    public boolean themed(UUID viewer) {
        return glyphs.hasLoadedPack(viewer) && !bedrock.test(viewer)
                && glyphs.background(HubArt.PAGE_BACKGROUND, viewer).isPresent();
    }

    /** The title with the hub's background in front; only for a themed viewer. */
    public Component title(UUID viewer, Component title, boolean home) {
        return glyphs.behind(home ? HubArt.HOME_BACKGROUND : HubArt.PAGE_BACKGROUND, viewer, title);
    }

    /**
     * Gives a button its pack icon; a button without one keeps its vanilla look.
     *
     * @param material the vanilla item, lower case
     * @param key      the message key of the name, or null
     */
    public void dress(ItemStack stack, String material, String key) {
        String model = HubArt.model(material, key);
        if (model != null) {
            ItemMeta meta = stack.getItemMeta();
            meta.setItemModel(new NamespacedKey("vibecore", model));
            stack.setItemMeta(meta);
        }
    }
}
