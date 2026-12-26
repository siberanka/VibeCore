package com.siberanka.vibecore.delivery;

import java.util.Optional;
import net.milkbowl.vault.permission.Permission;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Permission rewards through Vault, or through the console command of LuckPerms when Vault offers none. */
final class Permissions {

    interface Backend {
        /** False when the player already had the node, so a refund leaves it. */
        boolean add(Player player, String node);

        void remove(Player player, String node);
    }

    private Permissions() {
    }

    static Optional<Backend> find(Server server) {
        if (server.getPluginManager().isPluginEnabled("Vault")) {
            try {
                Optional<Backend> vault = Vault.find(server);
                if (vault.isPresent()) {
                    return vault;
                }
            } catch (LinkageError incompatible) {
                server.getLogger().warning("Vault's permission service could not be used");
            }
        }
        if (server.getPluginManager().isPluginEnabled("LuckPerms")) {
            return Optional.of(new Backend() {
                @Override
                public boolean add(Player player, String node) {
                    boolean had = player.isPermissionSet(node) && player.hasPermission(node);
                    command(player, "set " + node + " true");
                    return !had;
                }

                @Override
                public void remove(Player player, String node) {
                    command(player, "unset " + node);
                }

                private void command(Player player, String change) {
                    // the node is validated and the player is named by id, so nothing here is free text
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                            "lp user " + player.getUniqueId() + " permission " + change);
                }
            });
        }
        return Optional.empty();
    }

    /** Loaded only when Vault is installed. */
    private static final class Vault {
        static Optional<Backend> find(Server server) {
            RegisteredServiceProvider<Permission> registration =
                    server.getServicesManager().getRegistration(Permission.class);
            if (registration == null || !registration.getProvider().isEnabled()
                    || registration.getProvider().getName().equalsIgnoreCase("SuperPerms")) {
                return Optional.empty();
            }
            Permission permission = registration.getProvider();
            return Optional.of(new Backend() {
                @Override
                public boolean add(Player player, String node) {
                    if (permission.playerHas(null, player, node)) {
                        return false;
                    }
                    if (!permission.playerAdd(null, player, node)) {
                        throw new IllegalStateException("the permission plugin refused " + node);
                    }
                    return true;
                }

                @Override
                public void remove(Player player, String node) {
                    permission.playerRemove(null, player, node);
                }
            });
        }
    }
}
