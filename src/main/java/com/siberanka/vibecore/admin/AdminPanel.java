package com.siberanka.vibecore.admin;

import com.siberanka.vibecore.VibeCorePlugin;
import com.siberanka.vibecore.command.PackCommand;
import com.siberanka.vibecore.core.config.CoreSettings;
import com.siberanka.vibecore.core.config.CoreState;
import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.ModuleState;
import com.siberanka.vibecore.core.module.ModuleStatus;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.cursor.CursorModule;
import com.siberanka.vibecore.cursor.ScreenDefinition;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Facts;
import com.siberanka.vibecore.menu.MenuDefinition;
import com.siberanka.vibecore.menu.MenuModule;
import com.siberanka.vibecore.project.Identifier;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class AdminPanel {
    private static final Identifier SCREEN = new Identifier("vibecore", "admin");
    private static final String COMMAND = "/vibecore panel";
    private static final List<AdminAction> BUTTONS = List.of(AdminAction.RELOAD, AdminAction.PACK_BUILD,
            AdminAction.PACK_SEND_ALL, AdminAction.DIAGNOSTICS);

    private final VibeCorePlugin plugin;
    private final Messages messages;
    private final CoreStateLoader loader;
    private final PackCommand packs;

    public AdminPanel(VibeCorePlugin plugin, Messages messages, CoreStateLoader loader) {
        this.plugin = plugin;
        this.messages = messages;
        this.loader = loader;
        packs = new PackCommand(plugin, messages);
    }

    private CoreSettings settings() {
        return plugin.state().get().settings();
    }

    private Optional<CursorModule> cursor() {
        return plugin.modules().running(ModuleId.CURSOR, CursorModule.class);
    }

    public void command(CommandSender sender, String[] args) {
        if (!sender.hasPermission(AdminAction.PANEL)) {
            messages.send(sender, "command.no-permission");
        } else if (args.length == 0 || args.length == 1 && args[0].equals("chat")) {
            open(sender, args.length == 0);
        } else if (args.length == 3 && args[0].equals("module")) {
            String action = switch (args[2]) {
                case "on" -> "module-enable";
                case "off" -> "module-disable";
                case "toggle" -> "module-toggle";
                default -> "";
            };
            execute(sender, Map.of("action", action, "module", args[1]), null, fromCommand(sender));
        } else if (args.length == 3 && args[0].equals("setting")
                && List.of("on", "off", "toggle").contains(args[2])) {
            execute(sender, Map.of("action", "setting-toggle", "setting", args[1]), args[2], fromCommand(sender));
        } else if (args.length == 2 && args[0].equals("locale")) {
            execute(sender, Map.of("action", "locale", "value", args[1]), null, fromCommand(sender));
        } else if (args.length == 1 && BUTTONS.stream().anyMatch(action -> action.key().equals(args[0]))) {
            execute(sender, Map.of("action", args[0]), null, fromCommand(sender));
        } else {
            messages.send(sender, "panel.usage");
        }
    }

    public void effect(Player viewer, Map<String, String> args) {
        boolean reopen = cursor().filter(module -> module.isOpen(viewer, SCREEN)).isPresent();
        execute(viewer, args, null, target -> refresh(target, reopen));
    }

    /** The same actions for the admin hub, which redraws itself with {@code applied} once a change is active. */
    public void fromHub(Player viewer, Map<String, String> args, Runnable applied) {
        execute(viewer, args, null, target -> applied.run());
    }

    private Consumer<CommandSender> fromCommand(CommandSender sender) {
        return target -> refresh(target, sender instanceof Player);
    }

    private void execute(CommandSender sender, Map<String, String> args, String settingMode,
                         Consumer<CommandSender> applied) {
        var parsed = AdminAction.parse("admin", args);
        if (!parsed.isAccepted()) {
            messages.send(sender, "panel.usage");
            return;
        }
        var request = parsed.orThrow();
        if (!request.action().allowed(sender::hasPermission)
                || !AdminAction.mayManage(request.value(), sender::hasPermission)) {
            messages.send(sender, "command.no-permission");
            return;
        }
        if (plugin.reloading()) {
            messages.send(sender, "reload.in-progress");
            return;
        }
        switch (request.action()) {
            case MODULE_ENABLE, MODULE_DISABLE, MODULE_TOGGLE -> {
                String key = ModuleId.fromKey(request.value()).orElseThrow().key();
                String mode = switch (request.action()) {
                    case MODULE_ENABLE -> "on";
                    case MODULE_DISABLE -> "off";
                    default -> "toggle";
                };
                change(sender, "modules." + key, boolUpdate(mode), applied);
            }
            case SETTING_TOGGLE -> change(sender, request.value(), boolUpdate(settingMode), applied);
            case LOCALE -> change(sender, "locale", old -> request.value(), applied);
            case RELOAD -> {
                plugin.getLogger().info("Admin panel: " + sender.getName() + " requested reload");
                plugin.reload(sender, loader::load, applied);
            }
            case PACK_BUILD, PACK_SEND_ALL -> {
                plugin.getLogger().info("Admin panel: " + sender.getName() + " requested " + request.action().key());
                packs.execute(sender, request.action() == AdminAction.PACK_BUILD
                        ? new String[]{"build"} : new String[]{"send", "*"});
            }
            case DIAGNOSTICS -> {
                messages.sendLine(sender, "diagnostics.header");
                plugin.diagnostics().snapshot().forEach((key, value) ->
                        messages.sendLine(sender, "diagnostics.entry", "key", key, "value", value));
            }
        }
    }

    private static UnaryOperator<String> boolUpdate(String mode) {
        return old -> switch (mode == null ? "toggle" : mode) {
            case "on" -> "true";
            case "off" -> "false";
            default -> Boolean.toString(!Boolean.parseBoolean(old));
        };
    }

    private void change(CommandSender sender, String key, UnaryOperator<String> update,
                        Consumer<CommandSender> applied) {
        String actor = sender.getName();
        plugin.reload(sender, () -> editConfig(key, update, actor), applied);
    }

    private Result<CoreState> editConfig(String key, UnaryOperator<String> update, String actor) {
        Path file = plugin.getDataFolder().toPath().resolve("config.yml");
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 256 * 1024) {
                return Result.rejected(key, "config-edit", "expected a regular config.yml within the size limit");
            }
            String original = Files.readString(file);
            var edit = ConfigLineEditor.edit(original, List.of(key.split("\\.")), !key.equals("locale"), update);
            var candidate = loader.load(edit.content());
            if (candidate.isAccepted() && !edit.before().equals(edit.after())) {
                if (!original.equals(Files.readString(file))) {
                    return Result.rejected(key, "config-edit", "config.yml changed during validation; retry");
                }
                AtomicFiles.writeString(file, edit.content());
                plugin.getLogger().info("Admin panel: " + actor + " changed " + key + " " + edit.before()
                        + " -> " + edit.after());
            }
            return candidate;
        } catch (IOException failure) {
            return Result.rejected(key, "config-edit", "config.yml could not be updated: "
                    + failure.getClass().getSimpleName());
        } catch (IllegalArgumentException failure) {
            return Result.rejected(key, "config-edit", failure.getMessage());
        }
    }

    private void refresh(CommandSender sender, boolean reopen) {
        if (reopen && sender.hasPermission(AdminAction.PANEL)) {
            open(sender, true);
        }
    }

    private void open(CommandSender sender, boolean preferCursor) {
        if (preferCursor && sender instanceof Player viewer
                && cursor().filter(module -> module.screen(SCREEN).filter(screen -> module.open(viewer, screen))
                        .isPresent()).isPresent()) {
            return;
        }
        String locale = settings().defaultLocale();
        boolean clickable = sender instanceof Player;
        sender.sendMessage(messages.render(locale, "panel.title"));
        for (ModuleId id : ModuleId.values()) {
            Component label = Component.text(id.key() + "  ").append(moduleText(id));
            boolean canToggle = AdminAction.MODULE_TOGGLE.allowed(sender::hasPermission)
                    && AdminAction.mayManage(id.key(), sender::hasPermission);
            Component reason = moduleReason(id);
            if (clickable) {
                sender.sendMessage(control(label, reason, canToggle ? "module " + id.key() + " toggle" : null));
            } else {
                label = label.append(Component.text("  (")).append(reason).append(Component.text(")"));
                sender.sendMessage(label);
            }
        }
        for (String key : AdminAction.SETTINGS) {
            Component label = Component.text(key + "  ").append(settingText(key));
            sender.sendMessage(control(label, Component.text(key),
                    clickable && AdminAction.SETTING_TOGGLE.allowed(sender::hasPermission)
                            ? "setting " + key + " toggle" : null));
        }
        sender.sendMessage(messages.render(locale, "panel.current-locale", "value", locale));
        if (clickable) {
            Component actions = Component.empty();
            for (AdminAction action : BUTTONS) {
                if (action.allowed(sender::hasPermission)) {
                    Component label = messages.render(locale, "panel." + action.key());
                    actions = actions.append(control(label, label, action.key())).appendSpace();
                }
            }
            if (AdminAction.LOCALE.allowed(sender::hasPermission)) {
                for (String value : AdminAction.LOCALES) {
                    Component label = messages.render(locale, "panel." + value);
                    actions = actions.append(control(label, label, "locale " + value)).appendSpace();
                }
            }
            sender.sendMessage(actions);
        }
    }

    /** Console command effects still act as the viewer for the panel command and its aliases. */
    public boolean runAsViewer(String commandRoot, Player viewer, String line) {
        var command = plugin.getServer().getPluginCommand(commandRoot);
        if (command == null || command != plugin.getCommand("vibecore")) {
            return false;
        }
        String[] parts = line.split("\\s+");
        if (parts.length > 1 && parts[1].equalsIgnoreCase("panel")) {
            viewer.performCommand(line);
            return true;
        }
        return false;
    }

    static Component control(Component label, Component hover, String action) {
        Component line = label.hoverEvent(HoverEvent.showText(hover));
        return action == null ? line : line.clickEvent(ClickEvent.runCommand(COMMAND + " " + action));
    }

    public Result<Boolean> fact(Condition.Fact fact) {
        String name = fact.arguments().get("name");
        return switch (fact.type()) {
            case "module" -> Result.accepted(ModuleId.fromKey(name)
                    .filter(id -> plugin.modules().status(id).state() == ModuleState.ENABLED).isPresent());
            case "setting" -> Result.accepted(AdminAction.setting(settings(), name));
            default -> Facts.NONE.test(fact);
        };
    }

    Component moduleText(ModuleId id) {
        return stateText(plugin.modules().status(id).state());
    }

    Component moduleReason(ModuleId id) {
        return reasonText(messages, settings().defaultLocale(), plugin.modules().status(id));
    }

    /** The reason of a module state in one language; reasons without a message are shown as they are. */
    public static Component reasonText(Messages messages, String locale, ModuleStatus status) {
        return status.reasonKey().map(key -> messages.render(locale, key, "detail", status.reasonDetail()))
                .orElseGet(() -> Component.text(status.reason()));
    }

    Component settingText(String key) {
        return stateText(AdminAction.setting(settings(), key) ? ModuleState.ENABLED : ModuleState.DISABLED);
    }

    private Component stateText(ModuleState state) {
        return messages.render(settings().defaultLocale(), "status.state."
                + state.name().toLowerCase(Locale.ROOT).replace('_', '-'));
    }

    Component label(String key) {
        return messages.render(settings().defaultLocale(), "panel." + key);
    }

    Component diagnostics(Player viewer) {
        if (!AdminAction.DIAGNOSTICS.allowed(viewer::hasPermission)) {
            return Component.empty();
        }
        var snapshot = plugin.diagnostics().snapshot();
        return messages.render(settings().defaultLocale(), "panel.summary",
                "revision", snapshot.get("config-revision"),
                "modules", snapshot.get("modules"), "tasks", snapshot.get("scheduled-tasks"));
    }

    public List<ScreenDefinition.Entry> catalog(Player viewer) {
        if (!viewer.hasPermission(AdminAction.PANEL)) {
            return List.of();
        }
        List<ScreenDefinition.Entry> entries = new ArrayList<>();
        if (viewer.hasPermission("vibecore.menu.open")) {
            plugin.modules().running(ModuleId.MENU, MenuModule.class).ifPresent(module -> module.menus().stream()
                    .filter(menu -> module.mayOpen(viewer, menu)).map(MenuDefinition::id).sorted()
                    .map(id -> entry("Menu", id, "panel-open-menu", "menu")).forEach(entries::add));
        }
        if (viewer.hasPermission("vibecore.screen.open")) {
            cursor().ifPresent(module -> module.screens().stream().filter(screen -> !SCREEN.equals(screen.id()))
                    .filter(screen -> module.mayOpen(viewer, screen)).map(ScreenDefinition::id)
                    .sorted()
                    .map(id -> entry("Screen", id, "open-screen", "screen")).forEach(entries::add));
        }
        return List.copyOf(entries);
    }

    private static ScreenDefinition.Entry entry(String label, Identifier id, String effect, String argument) {
        String text = "<gray>" + label + "<newline><white>" + id;
        var button = new ScreenDefinition.Button(text, "<aqua>" + text,
                List.of(new Action.Emit(effect, Map.of(argument, id.toString()))));
        return new ScreenDefinition.Entry(argument + ":" + id, button, null, null);
    }
}
