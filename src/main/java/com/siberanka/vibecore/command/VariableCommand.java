package com.siberanka.vibecore.command;

import com.siberanka.vibecore.VibeCorePlugin;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableScope;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableValue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * {@code /vibecore var}: reads and changes declared variables, so other plugins and administrators can drive
 * menus, HUDs and screens. Session variables and the hidden counters of shops are not reachable.
 */
public final class VariableCommand {

    public static final String PERMISSION = "vibecore.variables";

    private static final List<String> ACTIONS = List.of("list", "get", "set", "add", "toggle", "reset");

    private final VibeCorePlugin plugin;
    private final Messages messages;

    VariableCommand(VibeCorePlugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
    }

    void execute(CommandSender sender, String[] args) {
        if (!plugin.variables().running()) {
            messages.send(sender, "variable.unavailable");
            return;
        }
        String action = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        if (action.equals("list")) {
            messages.send(sender, "variable.list", "list", String.join(", ", names()));
            return;
        }
        boolean writes = action.equals("set") || action.equals("add");
        if (!ACTIONS.contains(action) || args.length < (writes ? 4 : 2) || !writes && args.length > 3) {
            messages.send(sender, "variable.usage");
            return;
        }
        VariableStore store = plugin.variables().store();
        Result<Identifier> id = Identifier.parse("variable", args[1].toLowerCase(Locale.ROOT));
        Result<VariableDefinition> found = id.isAccepted() ? store.definition(id.orThrow())
                : Result.rejected(id.problems());
        if (!found.isAccepted() || !reachable(found.orThrow())) {
            messages.send(sender, "variable.unknown", "variable", args[1]);
            return;
        }
        VariableDefinition definition = found.orThrow();
        VariableContext context = VariableContext.GLOBAL;
        String target = "-";
        if (definition.scope().playerBound()) {
            String word = args.length > 2 ? args[2] : "-";
            Player player = word.equals("-") ? sender instanceof Player self ? self : null
                    : plugin.getServer().getPlayerExact(word);
            if (player == null) {
                messages.send(sender, word.equals("-") ? "menu.console-target" : "menu.player-missing");
                return;
            }
            context = VariableContext.player(player.getUniqueId());
            target = player.getName();
        }
        Identifier key = definition.key();
        Result<VariableValue> result = switch (action) {
            case "get" -> store.get(key, context);
            case "toggle" -> store.toggle(key, context);
            case "reset" -> store.reset(key, context);
            default -> {
                Result<VariableValue> value = definition.parse(String.join(" ", Arrays.copyOfRange(args, 3,
                        args.length)));
                if (!value.isAccepted()) {
                    yield value;
                }
                yield action.equals("set") ? store.set(key, context, value.orThrow())
                        : value.orThrow() instanceof VariableValue.NumberValue number
                        ? store.add(key, context, number.value())
                        : Result.rejected(key.toString(), "type", "only numbers can be added to");
            }
        };
        if (!result.isAccepted()) {
            messages.send(sender, "variable.refused", "reason", result.problems().getFirst().detail());
            return;
        }
        if (!action.equals("get")) {
            plugin.variables().saveSoon();
            plugin.getLogger().info(sender.getName() + " changed variable " + key + " of " + target);
        }
        messages.send(sender, "variable.value", "variable", key.toString(), "player", target,
                "value", result.orThrow().canonical());
    }

    private static boolean reachable(VariableDefinition definition) {
        return definition.scope() != VariableScope.SESSION && !VariableStore.isGenerated(definition.key());
    }

    private List<String> names() {
        return plugin.variables().definitions().values().stream().filter(VariableCommand::reachable)
                .map(definition -> definition.key().toString()).sorted().toList();
    }

    List<String> complete(String[] args) {
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        if (args.length == 1) {
            ACTIONS.stream().filter(action -> action.startsWith(typed)).forEach(matches::add);
        } else if (args.length == 2 && plugin.variables().running()) {
            names().stream().filter(name -> name.startsWith(typed)).forEach(matches::add);
        } else if (args.length == 3) {
            plugin.getServer().getOnlinePlayers().stream().map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed)).forEach(matches::add);
        }
        return matches;
    }
}
