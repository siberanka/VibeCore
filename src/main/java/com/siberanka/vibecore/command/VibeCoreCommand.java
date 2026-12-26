package com.siberanka.vibecore.command;

import com.siberanka.vibecore.VibeCorePlugin;
import com.siberanka.vibecore.admin.AdminPanel;
import com.siberanka.vibecore.core.module.ModuleStatus;
import com.siberanka.vibecore.core.text.Messages;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/**
 * Root {@code /vibecore} command. Help and tab completion list only the
 * subcommands the sender is permitted to run, and every subcommand checks its
 * own permission again on execution.
 */
public final class VibeCoreCommand implements TabExecutor {

    private enum Subcommand {
        ADMIN("admin", "vibecore.admin.panel"),
        PANEL("panel", "vibecore.admin.panel"),
        HELP("help", "vibecore.command.help"),
        STATUS("status", "vibecore.admin.status"),
        DIAGNOSTICS("diagnostics", "vibecore.admin.diagnostics"),
        RELOAD("reload", "vibecore.admin.reload"),
        MENU("menu", "vibecore.menu.open"),
        SHOP("shop", ShopCommand.OPEN),
        SCREEN("screen", ScreenCommand.OPEN),
        PACK("pack", "vibecore.pack.status"),
        HUD("hud", "vibecore.hud"),
        POPUP("popup", "vibecore.popup"),
        HOLOGRAM("hologram", "vibecore.hologram"),
        BADGE("badge", "vibecore.badge"),
        EDITOR("editor", EditorCommand.USE),
        VAR("var", VariableCommand.PERMISSION),
        DELIVER("deliver", "vibecore.deliver");

        private final String label;
        private final String permission;

        Subcommand(String label, String permission) {
            this.label = label;
            this.permission = permission;
        }

        boolean allowed(CommandSender sender) {
            return this == SCREEN ? ScreenCommand.mayUse(sender) : sender.hasPermission(permission);
        }

        static Subcommand find(String label) {
            for (Subcommand subcommand : values()) {
                if (subcommand.label.equals(label)) {
                    return subcommand;
                }
            }
            return null;
        }
    }

    private final VibeCorePlugin plugin;
    private final Messages messages;
    private final MenuCommand menus;
    private final ShopCommand shops;
    private final ScreenCommand screens;
    private final PackCommand packs;
    private final HudCommand huds;
    private final HologramCommand holograms;
    private final BadgeCommand badges;
    private final EditorCommand editor;
    private final VariableCommand variables;

    private final DeliverCommand deliver;

    public VibeCoreCommand(VibeCorePlugin plugin, Messages messages) {
        this.deliver = new DeliverCommand(plugin, messages);
        this.plugin = plugin;
        this.messages = messages;
        this.menus = new MenuCommand(plugin, messages);
        this.shops = new ShopCommand(plugin, messages);
        this.screens = new ScreenCommand(plugin, messages);
        this.packs = new PackCommand(plugin, messages);
        this.huds = new HudCommand(plugin, messages);
        this.holograms = new HologramCommand(plugin, messages);
        this.badges = new BadgeCommand(plugin, messages);
        this.editor = new EditorCommand(plugin, messages);
        this.variables = new VariableCommand(plugin, messages);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Subcommand subcommand = args.length == 0 ? Subcommand.HELP
                : Subcommand.find(args[0].toLowerCase(Locale.ROOT));
        if (subcommand == null) {
            messages.send(sender, "command.unknown");
            return true;
        }
        if (!subcommand.allowed(sender)) {
            messages.send(sender, "command.no-permission");
            return true;
        }
        switch (subcommand) {
            case ADMIN -> {
                if (sender instanceof Player player) {
                    plugin.hub().open(player);
                } else {
                    plugin.panel().command(sender, new String[0]);
                }
            }
            case PANEL -> plugin.panel().command(sender, Arrays.copyOfRange(args, 1, args.length));
            case HELP -> help(sender);
            case STATUS -> status(sender);
            case DIAGNOSTICS -> diagnostics(sender);
            case RELOAD -> plugin.reload(sender);
            case MENU -> menus.execute(sender, Arrays.copyOfRange(args, 1, args.length));
            case SHOP -> shops.execute(sender, Arrays.copyOfRange(args, 1, args.length));
            case SCREEN -> screens.execute(sender, Arrays.copyOfRange(args, 1, args.length));
            case PACK -> packs.execute(sender, Arrays.copyOfRange(args, 1, args.length));
            case HUD -> huds.hud(sender, Arrays.copyOfRange(args, 1, args.length));
            case POPUP -> huds.popup(sender, Arrays.copyOfRange(args, 1, args.length));
            case HOLOGRAM -> holograms.execute(sender, Arrays.copyOfRange(args, 1, args.length));
            case BADGE -> badges.execute(sender, Arrays.copyOfRange(args, 1, args.length));
            case EDITOR -> editor.execute(sender, Arrays.copyOfRange(args, 1, args.length));
            case VAR -> variables.execute(sender, Arrays.copyOfRange(args, 1, args.length));
            case DELIVER -> deliver.execute(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        return true;
    }

    private void help(CommandSender sender) {
        messages.sendLine(sender, "help.header");
        String locale = messages.localeOf(sender);
        for (Subcommand subcommand : Subcommand.values()) {
            if (subcommand.allowed(sender)) {
                String description = plugin.catalog().template(locale, "help." + subcommand.label);
                messages.sendLine(sender, "help.entry", "command", subcommand.label, "description", description);
            }
        }
    }

    private void status(CommandSender sender) {
        messages.sendLine(sender, "status.header",
                "version", plugin.getPluginMeta().getVersion(),
                "revision", Long.toString(plugin.state().revision().revision()));
        String locale = messages.localeOf(sender);
        for (ModuleStatus status : plugin.modules().statuses()) {
            String stateKey = "status.state." + status.state().name().toLowerCase(Locale.ROOT).replace('_', '-');
            Component line = messages.render(locale, "status.module",
                    TagResolver.resolver(Placeholder.component("state", messages.render(locale, stateKey)),
                            Placeholder.component("reason", AdminPanel.reasonText(messages, locale, status))),
                    "module", status.id().key());
            if (status.experimental()) {
                line = line.append(messages.render(locale, "status.experimental"));
            }
            sender.sendMessage(line);
        }
    }

    private void diagnostics(CommandSender sender) {
        messages.sendLine(sender, "diagnostics.header");
        for (Map.Entry<String, String> entry : plugin.diagnostics().snapshot().entrySet()) {
            messages.sendLine(sender, "diagnostics.entry", "key", entry.getKey(), "value", entry.getValue());
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 1 && args[0].equalsIgnoreCase("screen") && Subcommand.SCREEN.allowed(sender)) {
            return screens.complete(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("menu") && sender.hasPermission(Subcommand.MENU.permission)) {
            return menus.complete(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("shop") && sender.hasPermission(Subcommand.SHOP.permission)) {
            return shops.complete(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("pack") && sender.hasPermission(Subcommand.PACK.permission)) {
            return packs.complete(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("hud") && sender.hasPermission(Subcommand.HUD.permission)) {
            return huds.completeHud(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("popup") && sender.hasPermission(Subcommand.POPUP.permission)) {
            return huds.completePopup(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("badge") && sender.hasPermission(Subcommand.BADGE.permission)) {
            return badges.complete(Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("hologram")
                && sender.hasPermission(Subcommand.HOLOGRAM.permission)) {
            return holograms.complete(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("editor") && Subcommand.EDITOR.allowed(sender)) {
            return editor.complete(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("var") && Subcommand.VAR.allowed(sender)) {
            return variables.complete(Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length != 1) {
            return List.of();
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (Subcommand subcommand : Subcommand.values()) {
            if (subcommand.label.startsWith(typed) && subcommand.allowed(sender)) {
                matches.add(subcommand.label);
            }
        }
        return matches;
    }
}
