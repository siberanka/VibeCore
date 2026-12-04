package com.siberanka.vibecore.command;

import com.siberanka.vibecore.VibeCorePlugin;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.cursor.CursorModule;
import com.siberanka.vibecore.cursor.ScreenDefinition;
import com.siberanka.vibecore.project.Identifier;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

final class ScreenCommand {
    static final String OPEN = "vibecore.screen.open";
    private static final String OPEN_OTHERS = "vibecore.screen.open.others";
    private static final String CLOSE_OTHERS = "vibecore.screen.close.others";
    private static final String LIST = "vibecore.screen.list";

    private final VibeCorePlugin plugin;
    private final Messages messages;

    ScreenCommand(VibeCorePlugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
    }

    static boolean mayUse(CommandSender sender) {
        return sender.hasPermission(OPEN) || sender.hasPermission(CLOSE_OTHERS) || sender.hasPermission(LIST);
    }

    private Optional<CursorModule> module() {
        return plugin.modules().running(ModuleId.CURSOR, CursorModule.class);
    }

    void execute(CommandSender sender, String[] args) {
        var running = module();
        if (running.isEmpty()) {
            messages.send(sender, "screen.disabled");
            return;
        }
        CursorModule module = running.get();
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "open" -> open(sender, module, args);
            case "close" -> close(sender, module, args);
            case "list" -> list(sender, module, args);
            default -> messages.send(sender, "screen.usage");
        }
    }

    private boolean permit(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        messages.send(sender, "command.no-permission");
        return false;
    }

    private Player target(CommandSender sender, String[] args, int index, String othersPermission) {
        if (args.length > index) {
            if (!permit(sender, othersPermission)) {
                return null;
            }
            Player target = plugin.getServer().getPlayerExact(args[index]);
            if (target == null) {
                messages.send(sender, "screen.player-missing");
            }
            return target;
        }
        if (sender instanceof Player player) {
            return player;
        }
        messages.send(sender, "screen.console-target");
        return null;
    }

    private void open(CommandSender sender, CursorModule module, String[] args) {
        if (!permit(sender, OPEN)) {
            return;
        }
        if (args.length < 2 || args.length > 3) {
            messages.send(sender, "screen.usage");
            return;
        }
        Player viewer = target(sender, args, 2, OPEN_OTHERS);
        if (viewer == null) {
            return;
        }
        var id = Identifier.parse("screen", args[1].toLowerCase(Locale.ROOT));
        var screen = id.isAccepted() ? module.screen(id.orThrow()) : Optional.<ScreenDefinition>empty();
        if (screen.isEmpty()) {
            messages.send(sender, "screen.unknown", "screen", args[1]);
        } else if (!module.open(viewer, screen.get())) {
            messages.send(sender, "screen.denied", "player", viewer.getName());
        } else if (!viewer.equals(sender)) {
            messages.send(sender, "screen.opened-for", "screen", screen.get().id().toString(),
                    "player", viewer.getName());
        }
    }

    private void close(CommandSender sender, CursorModule module, String[] args) {
        if (args.length > 2) {
            messages.send(sender, "screen.usage");
            return;
        }
        Player viewer = target(sender, args, 1, CLOSE_OTHERS);
        if (viewer != null) {
            if (!module.close(viewer)) {
                messages.send(sender, "screen.not-open", "player", viewer.getName());
            } else if (!viewer.equals(sender)) {
                messages.send(sender, "screen.closed-for", "player", viewer.getName());
            }
        }
    }

    private void list(CommandSender sender, CursorModule module, String[] args) {
        if (!permit(sender, LIST)) {
            return;
        }
        if (args.length != 1) {
            messages.send(sender, "screen.usage");
            return;
        }
        messages.send(sender, "screen.list-header", "count", Integer.toString(module.screens().size()));
        module.screens().stream().map(ScreenDefinition::id).sorted().forEach(id ->
                messages.sendLine(sender, "screen.list-entry", "screen", id.toString()));
    }

    List<String> complete(CommandSender sender, String[] args) {
        var running = module();
        if (running.isEmpty()) {
            return List.of();
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        boolean open = sender.hasPermission(OPEN);
        boolean openOthers = open && sender.hasPermission(OPEN_OTHERS);
        boolean closeOthers = sender.hasPermission(CLOSE_OTHERS);
        if (args.length == 1) {
            return List.of("open", "close", "list").stream().filter(action -> switch (action) {
                case "open" -> open && (sender instanceof Player || openOthers);
                case "close" -> sender instanceof Player || closeOthers;
                case "list" -> sender.hasPermission(LIST);
                default -> false;
            }).filter(action -> action.startsWith(typed)).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("open") && open) {
            CursorModule module = running.get();
            return module.screens().stream()
                    .filter(screen -> openOthers || sender instanceof Player player && module.mayOpen(player, screen))
                    .map(ScreenDefinition::id)
                    .map(id -> id.namespace().equals(Identifier.DEFAULT_NAMESPACE) ? id.path() : id.toString())
                    .filter(name -> name.startsWith(typed)).sorted().toList();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("open") && openOthers
                || args.length == 2 && args[0].equalsIgnoreCase("close") && closeOthers) {
            return plugin.getServer().getOnlinePlayers().stream()
                    .filter(player -> !(sender instanceof Player viewer) || viewer.canSee(player))
                    .map(Player::getName).filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed))
                    .sorted().toList();
        }
        return List.of();
    }
}
