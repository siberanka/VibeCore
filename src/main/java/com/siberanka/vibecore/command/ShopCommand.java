package com.siberanka.vibecore.command;

import com.siberanka.vibecore.VibeCorePlugin;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.menu.MenuArguments;
import com.siberanka.vibecore.menu.MenuDefinition;
import com.siberanka.vibecore.menu.MenuModule;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.shop.ShopDefinition;
import com.siberanka.vibecore.shop.ShopExport;
import com.siberanka.vibecore.shop.ShopLedger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * {@code /vibecore shop} opens the category hub; {@code list}, {@code open <shop> [player]}
 * and {@code export <shop>} manage shops. Opening for another player needs the
 * separate {@code .others} permission, and a shop's own permission is always
 * checked against the viewer, never the sender.
 */
final class ShopCommand {

    static final String OPEN = "vibecore.shop.open";
    static final String OPEN_OTHERS = "vibecore.shop.open.others";
    static final String LIST = "vibecore.shop.list";
    static final String EXPORT = "vibecore.shop.export";
    static final String LOG = "vibecore.shop.log";
    private static final java.time.format.DateTimeFormatter TIME =
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final VibeCorePlugin plugin;
    private final Messages messages;

    ShopCommand(VibeCorePlugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
    }

    private Optional<MenuModule> module() {
        return plugin.modules().running(ModuleId.MENU, MenuModule.class);
    }

    void execute(CommandSender sender, String[] args) {
        Optional<MenuModule> module = module();
        if (module.isEmpty()) {
            messages.send(sender, "menu.disabled");
            return;
        }
        String action = args.length == 0 ? "hub" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "hub" -> openWithPage(sender, module.get(), null, args, 1);
            case "open" -> {
                if (args.length < 2 || args.length > 4) {
                    messages.send(sender, "shopcmd.usage");
                } else {
                    openWithPage(sender, module.get(), args[1].toLowerCase(Locale.ROOT), args, 2);
                }
            }
            case "log" -> log(sender, module.get(), args);
            case "list" -> list(sender, module.get());
            case "export" -> export(sender, module.get(), args);
            default -> messages.send(sender, "shopcmd.usage");
        }
    }

    private Optional<ShopDefinition> find(MenuModule module, String name) {
        Result<Identifier> id = Identifier.parse("shop", name);
        return id.isAccepted() ? module.shop(id.orThrow()) : Optional.empty();
    }

    /** Reads the optional player and {@code page:N} words from {@code from} on, in either order. */
    private void openWithPage(CommandSender sender, MenuModule module, String shopName, String[] args, int from) {
        String player = null;
        int page = 0;
        boolean paged = false;
        for (int index = from; index < args.length; index++) {
            if (!paged && args[index].matches("page:[1-9][0-9]{0,2}")) {
                page = Integer.parseInt(args[index].substring(5)) - 1;
                paged = true;
            } else if (player == null) {
                player = args[index];
            } else {
                messages.send(sender, "shopcmd.usage");
                return;
            }
        }
        open(sender, module, shopName, player, page);
    }

    private void log(CommandSender sender, MenuModule module, String[] args) {
        if (!sender.hasPermission(LOG)) {
            messages.send(sender, "command.no-permission");
            return;
        }
        String player = null;
        String limitWord = null;
        if (args.length == 2) {
            if (args[1].matches("[0-9]{1,6}")) {
                limitWord = args[1];
            } else {
                player = args[1];
            }
        } else if (args.length == 3) {
            player = args[1];
            limitWord = args[2];
        } else if (args.length > 3) {
            messages.send(sender, "shopcmd.usage");
            return;
        }
        int limit = 10;
        if (limitWord != null) {
            if (!limitWord.matches("[0-9]{1,6}") || Integer.parseInt(limitWord) < 1
                    || Integer.parseInt(limitWord) > ShopLedger.MAX_LIMIT) {
                messages.send(sender, "shopcmd.log-limit", "max", Integer.toString(ShopLedger.MAX_LIMIT));
                return;
            }
            limit = Integer.parseInt(limitWord);
        }
        List<ShopLedger.Trade> trades = module.ledger().recent(player, limit);
        if (trades.isEmpty()) {
            messages.send(sender, "shopcmd.log-empty");
            return;
        }
        messages.send(sender, "shopcmd.log-header", "count", Integer.toString(trades.size()));
        for (ShopLedger.Trade trade : trades) {
            messages.sendLine(sender, "shopcmd.log-entry",
                    "time", TIME.format(trade.time().atZone(module.shopZone())),
                    "player", trade.name(), "kind", trade.kind(), "amount", Long.toString(trade.amount()),
                    "material", trade.material(), "price", module.formatAmount(trade.price(), trade.currency(), messages.localeOf(sender)),
                    "shop", trade.shop(), "entry", trade.entry());
        }
    }

    private void open(CommandSender sender, MenuModule module, String shopName, String playerName, int page) {
        MenuDefinition menu;
        if (shopName == null || shopName.equals("hub")) {
            menu = module.hubMenu().orElse(null);
            if (menu == null) {
                messages.send(sender, "shopcmd.no-hub");
                return;
            }
        } else {
            Optional<ShopDefinition> shop = find(module, shopName);
            menu = shop.flatMap(module::shopMenu).orElse(null);
            if (menu == null) {
                messages.send(sender, "shopcmd.unknown", "shop", shopName);
                return;
            }
        }
        Player viewer;
        if (playerName != null) {
            if (!sender.hasPermission(OPEN_OTHERS)) {
                messages.send(sender, "command.no-permission");
                return;
            }
            viewer = plugin.getServer().getPlayerExact(playerName);
            if (viewer == null) {
                messages.send(sender, "menu.player-missing");
                return;
            }
        } else if (sender instanceof Player self) {
            viewer = self;
        } else {
            messages.send(sender, "menu.console-target");
            return;
        }
        module.openFor(sender, viewer, menu, MenuArguments.NONE, page);
    }

    private void list(CommandSender sender, MenuModule module) {
        if (!sender.hasPermission(LIST)) {
            messages.send(sender, "command.no-permission");
            return;
        }
        List<ShopDefinition> shops = module.shops().stream().sorted((a, b) -> a.id().compareTo(b.id())).toList();
        messages.send(sender, "shopcmd.list-header", "count", Integer.toString(shops.size()));
        for (ShopDefinition shop : shops) {
            messages.sendLine(sender, "shopcmd.list-entry", "shop", shop.id().path(),
                    "entries", Integer.toString(shop.entries().size()),
                    "hub", shop.category() != null ? "hub" : "-");
        }
    }

    private void export(CommandSender sender, MenuModule module, String[] args) {
        if (!sender.hasPermission(EXPORT)) {
            messages.send(sender, "command.no-permission");
            return;
        }
        if (args.length != 2) {
            messages.send(sender, "shopcmd.usage");
            return;
        }
        Optional<ShopDefinition> shop = find(module, args[1].toLowerCase(Locale.ROOT));
        if (shop.isEmpty()) {
            messages.send(sender, "shopcmd.unknown", "shop", args[1]);
            return;
        }
        Map<String, String> files = ShopExport.render(shop.get());
        Result<List<String>> written = ShopExport.write(plugin.getDataFolder().toPath().resolve("menus"), files);
        if (written.isAccepted()) {
            messages.send(sender, "shopcmd.exported", "count", Integer.toString(written.orThrow().size()),
                    "file", "menus/" + written.orThrow().getFirst());
        } else {
            String reason = written.problems().getFirst().path() + " " + written.problems().getFirst().detail();
            messages.send(sender, "shopcmd.export-failed", "reason", reason);
        }
    }

    List<String> complete(CommandSender sender, String[] args) {
        List<String> matches = new ArrayList<>();
        Optional<MenuModule> module = module();
        if (module.isEmpty()) {
            return matches;
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            for (String action : List.of("open", "list", "log", "export", "hub")) {
                boolean allowed = switch (action) {
                    case "list" -> sender.hasPermission(LIST);
                    case "log" -> sender.hasPermission(LOG);
                    case "export" -> sender.hasPermission(EXPORT);
                    default -> true;
                };
                if (allowed && action.startsWith(typed)) {
                    matches.add(action);
                }
            }
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("open") || args[0].equalsIgnoreCase("export"))) {
            boolean export = args[0].equalsIgnoreCase("export");
            if (!export || sender.hasPermission(EXPORT)) {
                for (ShopDefinition shop : module.get().shops()) {
                    boolean visible = export || shop.permission() == null || sender.hasPermission(shop.permission())
                            || sender.hasPermission(OPEN_OTHERS);
                    if (visible && shop.id().path().startsWith(typed)) {
                        matches.add(shop.id().path());
                    }
                }
            }
        } else if ((args.length == 3 || args.length == 4) && args[0].equalsIgnoreCase("open")
                && sender.hasPermission(OPEN_OTHERS)
                || (args.length == 2 && args[0].equalsIgnoreCase("log") && sender.hasPermission(LOG))) {
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                if (player.getName().toLowerCase(Locale.ROOT).startsWith(typed)
                        && (!(sender instanceof Player self) || self.canSee(player))) {
                    matches.add(player.getName());
                }
            }
        }
        matches.sort(String::compareTo);
        return matches;
    }
}
