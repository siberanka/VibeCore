package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.project.Identifier;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The commands currently registered for menus. A reload replaces the set in
 * one step on the server thread: unchanged commands stay, removed ones are
 * unregistered, new ones registered, and players get a refreshed command tree.
 */
final class OpenCommands {

    private final JavaPlugin plugin;
    private final MenuOpenCommand.Handler handler;
    private final Map<String, MenuOpenCommand> registered = new HashMap<>();

    OpenCommands(JavaPlugin plugin, MenuOpenCommand.Handler handler) {
        this.plugin = plugin;
        this.handler = handler;
    }

    /** True when the server has a command of that name that VibeCore does not own. */
    boolean foreign(String name) {
        Command existing = plugin.getServer().getCommandMap().getCommand(name);
        return existing != null && !(existing instanceof MenuOpenCommand);
    }

    void replace(Map<String, Identifier> wanted) {
        CommandMap map = plugin.getServer().getCommandMap();
        boolean changed = false;
        for (var entry : Map.copyOf(registered).entrySet()) {
            if (!entry.getValue().menu().equals(wanted.get(entry.getKey()))) {
                remove(map, entry.getValue());
                registered.remove(entry.getKey());
                changed = true;
            }
        }
        for (var entry : wanted.entrySet()) {
            if (!registered.containsKey(entry.getKey())) {
                MenuOpenCommand command = new MenuOpenCommand(entry.getKey(), entry.getValue(), handler);
                map.register(entry.getKey(), plugin.getName().toLowerCase(java.util.Locale.ROOT), command);
                registered.put(entry.getKey(), command);
                changed = true;
            }
        }
        if (changed) {
            refreshPlayers();
        }
    }

    void clear() {
        replace(Map.of());
    }

    private static void remove(CommandMap map, MenuOpenCommand command) {
        command.unregister(map);
        map.getKnownCommands().values().removeIf(known -> known == command);
    }

    private void refreshPlayers() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            player.updateCommands();
        }
    }
}
