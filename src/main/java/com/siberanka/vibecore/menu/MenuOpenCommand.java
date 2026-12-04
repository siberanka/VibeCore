package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.project.Identifier;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

/** A server command declared by a menu's {@code open-command}; it only opens that menu. */
final class MenuOpenCommand extends Command {

    /** Receives the sender, the menu and the typed words. */
    interface Handler {
        void run(CommandSender sender, Identifier menu, List<String> words);
    }

    static final String PERMISSION = "vibecore.menu.open";

    private final Identifier menu;
    private final Handler handler;

    MenuOpenCommand(String name, Identifier menu, Handler handler) {
        super(name, "Opens the " + menu + " menu", "/" + name + " [arguments]", List.of());
        this.menu = Objects.requireNonNull(menu, "menu");
        this.handler = Objects.requireNonNull(handler, "handler");
        setPermission(PERMISSION);
    }

    Identifier menu() {
        return menu;
    }

    @Override
    public boolean execute(CommandSender sender, String commandLabel, String[] args) {
        if (!testPermission(sender)) {
            return true;
        }
        handler.run(sender, menu, List.of(args));
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        return List.of();
    }

    @Override
    public String toString() {
        return "MenuOpenCommand[" + getName().toLowerCase(Locale.ROOT) + " -> " + menu + "]";
    }
}
