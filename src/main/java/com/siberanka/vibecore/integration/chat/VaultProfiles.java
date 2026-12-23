package com.siberanka.vibecore.integration.chat;

import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.permission.Permission;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Reads the Vault chat and permission services. Loaded only when Vault is installed. */
final class VaultProfiles {

    private VaultProfiles() {
    }

    static ChatProfiles.Profile read(Player player) {
        RegisteredServiceProvider<Chat> chat = player.getServer().getServicesManager().getRegistration(Chat.class);
        RegisteredServiceProvider<Permission> permission =
                player.getServer().getServicesManager().getRegistration(Permission.class);
        String prefix = "";
        String suffix = "";
        if (chat != null && chat.getProvider().isEnabled()) {
            prefix = chat.getProvider().getPlayerPrefix(player);
            suffix = chat.getProvider().getPlayerSuffix(player);
        }
        String group = "";
        if (permission != null && permission.getProvider().isEnabled() && permission.getProvider().hasGroupSupport()) {
            group = permission.getProvider().getPrimaryGroup(player);
        }
        return new ChatProfiles.Profile(prefix, suffix, group);
    }
}
