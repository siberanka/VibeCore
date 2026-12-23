package com.siberanka.vibecore.integration.chat;

import java.util.regex.Pattern;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * A player's prefix, suffix and primary group, as reported by whichever
 * permission or chat plugin registered with Vault. Looked up on every use,
 * read only, and empty without Vault or a provider. VibeCore never changes a
 * permission or a group.
 */
public final class ChatProfiles {

    public static final int MAX_LENGTH = 256;
    private static final Pattern CODES = Pattern.compile("(?i)[&§](x([&§][0-9a-f]){6}|#[0-9a-f]{6}|[0-9a-fk-orx])");

    /** Values as the provider wrote them; colour codes are kept. */
    public record Profile(String prefix, String suffix, String group) {
        public static final Profile NONE = new Profile("", "", "");
    }

    private ChatProfiles() {
    }

    public static Profile of(Player player) {
        Plugin vault = player.getServer().getPluginManager().getPlugin("Vault");
        if (vault == null || !vault.isEnabled()) {
            return Profile.NONE;
        }
        try {
            Profile profile = VaultProfiles.read(player);
            return new Profile(bounded(profile.prefix()), bounded(profile.suffix()), bounded(profile.group()));
        } catch (RuntimeException | LinkageError broken) {
            // a faulty or outdated provider must not break menus or HUDs
            return Profile.NONE;
        }
    }

    /** The text without legacy colour codes. */
    public static String plain(String text) {
        return CODES.matcher(text).replaceAll("");
    }

    private static String bounded(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text;
    }
}
