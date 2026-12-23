package com.siberanka.vibecore.command;

import com.siberanka.vibecore.VibeCorePlugin;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.pack.PackModule;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** {@code /vibecore pack status|build|send|history|undo|redo|revert}. */
public final class PackCommand {

    static final String STATUS = "vibecore.pack.status";
    static final String BUILD = "vibecore.pack.build";
    static final String SEND = "vibecore.pack.send";
    static final String SEND_ALL = "vibecore.pack.send.all";
    static final String HISTORY = "vibecore.pack.history";
    private static final int REVISIONS_SHOWN = 10;
    private static final int PROBLEMS_SHOWN = 8;

    private final VibeCorePlugin plugin;
    private final Messages messages;

    public PackCommand(VibeCorePlugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
    }

    public void execute(CommandSender sender, String[] args) {
        Optional<PackModule> module = plugin.modules().running(ModuleId.PACK, PackModule.class);
        if (module.isEmpty()) {
            messages.send(sender, "pack.disabled");
            return;
        }
        String action = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "status" -> status(sender, module.get());
            case "build" -> build(sender, module.get());
            case "send" -> send(sender, module.get(), args);
            case "history", "undo", "redo", "revert" -> history(sender, module.get(), action, args);
            default -> messages.send(sender, "pack.usage");
        }
    }

    private void status(CommandSender sender, PackModule module) {
        if (module.building()) {
            messages.send(sender, "pack.building");
        }
        module.lastBuild().ifPresentOrElse(build -> messages.send(sender, "pack.status",
                        "hash", build.sha1(), "size", Integer.toString(build.bytes()),
                        "glyphs", Integer.toString(build.glyphs()), "items", Integer.toString(build.items()),
                        "time", build.builtAt().toString()),
                () -> messages.send(sender, "pack.none"));
        problems(sender, module.lastProblems());
PackModule.HostStatus host = module.hostStatus();
if (host.enabled()) {
    if (host.listening().isPresent()) {
        var stats = host.stats().orElseThrow();
        messages.send(sender, "pack.host-status",
                "address", host.listening().get().getHostString() + ":" + host.listening().get().getPort(),
                "url", host.publicUrl(), "hash", host.servedHash().orElse("-"),
                "requests", Long.toString(stats.requests()), "served", Long.toString(stats.served()),
                "notfound", Long.toString(stats.notFound() + stats.methodNotAllowed()),
                "throttled", Long.toString(stats.throttled() + stats.busy()));
    } else {
        messages.send(sender, "pack.host-down");
    }
    problems(sender, host.problems());
}
Map<String, Integer> counts = module.deliveryCounts();
        if (!counts.isEmpty()) {
            messages.send(sender, "pack.delivery", "counts", counts.toString());
        }
    }

    private void send(CommandSender sender, PackModule module, String[] args) {
        if (!sender.hasPermission(SEND)) {
            messages.send(sender, "command.no-permission");
            return;
        }
        List<Player> targets;
        if (args.length > 1 && args[1].equals("*")) {
            if (!sender.hasPermission(SEND_ALL)) {
                messages.send(sender, "command.no-permission");
                return;
            }
            targets = List.copyOf(plugin.getServer().getOnlinePlayers());
        } else if (args.length > 1) {
            Player player = plugin.getServer().getPlayerExact(args[1]);
            if (player == null) {
                messages.send(sender, "menu.player-missing");
                return;
            }
            targets = List.of(player);
        } else if (sender instanceof Player player) {
            targets = List.of(player);
        } else {
            messages.send(sender, "menu.console-target");
            return;
        }
        int offered = 0;
        for (Player target : targets) {
            var result = module.offer(target);
            if (!result.isAccepted()) {
                // one Bedrock player must not keep the rest of a "send to all" from getting the pack
                if (targets.size() > 1 && result.problems().getFirst().code().equals("bedrock")) {
                    continue;
                }
                messages.send(sender, "pack." + result.problems().getFirst().code());
                return;
            }
            offered++;
        }
        messages.send(sender, "pack.offered", "count", Integer.toString(offered));
    }

    private void history(CommandSender sender, PackModule module, String action, String[] args) {
        if (!sender.hasPermission(HISTORY)) {
            messages.send(sender, "command.no-permission");
            return;
        }
        if (action.equals("history")) {
            try {
                var revisions = module.revisions();
                messages.send(sender, "pack.history", "count", Integer.toString(revisions.size()));
                revisions.stream().limit(REVISIONS_SHOWN).forEach(revision -> messages.send(sender,
                        revision.current() ? "pack.history-current" : "pack.history-entry",
                        "number", Integer.toString(revision.number()), "time", revision.time().toString(),
                        "size", Long.toString(revision.bytes())));
            } catch (java.io.IOException failure) {
                messages.send(sender, "pack.history-failed");
            }
            return;
        }
        int number = 0;
        if (action.equals("revert")) {
            if (args.length != 2 || !args[1].matches("[0-9]{1,8}")) {
                messages.send(sender, "pack.usage");
                return;
            }
            number = Integer.parseInt(args[1]);
        }
        UUID requester = sender instanceof Player player ? player.getUniqueId() : null;
        boolean started = module.restore(PackModule.Step.valueOf(action.toUpperCase(Locale.ROOT)), number, result -> {
            CommandSender target = requester == null ? sender : plugin.getServer().getPlayer(requester);
            if (!result.isAccepted()) {
                if (target != null) {
                    messages.send(target, "pack.history-failed");
                }
                return;
            }
            if (result.orThrow().isEmpty()) {
                if (target != null) {
                    messages.send(target, "pack.history-none");
                }
                return;
            }
            CommandSender reporter = target == null ? plugin.getServer().getConsoleSender() : target;
            messages.send(reporter, "pack.restored", "number", Integer.toString(result.orThrow().getAsInt()));
            // the restored files take effect like hand edits: through a validated reload
            plugin.reload(reporter);
        });
        if (!started) {
            messages.send(sender, "command.busy");
        }
    }

    private void build(CommandSender sender, PackModule module) {
        if (!sender.hasPermission(BUILD)) {
            messages.send(sender, "command.no-permission");
            return;
        }
        UUID requester = sender instanceof Player player ? player.getUniqueId() : null;
        boolean started = module.build(result -> {
            CommandSender target = requester == null ? sender : plugin.getServer().getPlayer(requester);
            if (target == null) {
                return;
            }
            if (result.isAccepted()) {
                var build = result.orThrow();
                messages.send(target, "pack.built", "hash", build.sha1(), "size", Integer.toString(build.bytes()),
                        "glyphs", Integer.toString(build.glyphs()), "items", Integer.toString(build.items()));
            } else {
                messages.send(target, "pack.rejected", "count", Integer.toString(result.problems().size()));
                problems(target, result.problems());
            }
        });
        messages.send(sender, started ? "pack.building" : "command.busy");
    }

    private void problems(CommandSender sender, List<Problem> problems) {
        problems.stream().limit(PROBLEMS_SHOWN).forEach(problem ->
                messages.sendLine(sender, "reload.problem", "problem", problem.toString()));
    }

    List<String> complete(CommandSender sender, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        return List.of("build", "history", "redo", "revert", "send", "status", "undo").stream()
                .filter(action -> action.startsWith(args[0].toLowerCase(Locale.ROOT)))
                .filter(action -> !action.equals("build") || sender.hasPermission(BUILD))
                .filter(action -> !action.equals("send") || sender.hasPermission(SEND))
                .filter(action -> !List.of("history", "undo", "redo", "revert").contains(action)
                        || sender.hasPermission(HISTORY))
                .toList();
    }
}
