package com.siberanka.vibecore.command;

import com.siberanka.vibecore.VibeCorePlugin;
import com.siberanka.vibecore.core.text.Messages;
import java.util.Arrays;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;

/**
 * {@code /vibecore deliver <txid> <player> <package>} and {@code deliver refund <txid>}: console and RCON
 * senders only, so a player (also through {@code /execute}) or a command block cannot grant a purchase.
 */
final class DeliverCommand {

    private final VibeCorePlugin plugin;
    private final Messages messages;

    DeliverCommand(VibeCorePlugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
    }

    static boolean console(CommandSender sender) {
        return sender instanceof ConsoleCommandSender || sender instanceof RemoteConsoleCommandSender;
    }

    void execute(CommandSender sender, String[] args) {
        if (!console(sender)) {
            messages.send(sender, "delivery.console-only");
            return;
        }
        String[] reply;
        if (args.length == 2 && args[0].equals("refund")) {
            reply = plugin.deliveries().refund(args[1]);
        } else if (args.length == 3) {
            reply = plugin.deliveries().deliver(args[0], args[1], args[2]);
        } else {
            reply = new String[] {"delivery.usage"};
        }
        messages.send(sender, reply[0], Arrays.copyOfRange(reply, 1, reply.length));
    }
}
