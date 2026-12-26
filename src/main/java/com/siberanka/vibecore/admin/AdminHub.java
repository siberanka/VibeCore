package com.siberanka.vibecore.admin;

import com.siberanka.vibecore.VibeCorePlugin;
import com.siberanka.vibecore.badge.BadgeModule;
import com.siberanka.vibecore.bedrock.Bedrock;
import com.siberanka.vibecore.bedrock.FormText;
import com.siberanka.vibecore.pack.BedrockPacks;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.ModuleState;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.cursor.CursorModule;
import com.siberanka.vibecore.cursor.ScreenDefinition;
import com.siberanka.vibecore.editor.EditorModule;
import com.siberanka.vibecore.hologram.HologramModule;
import com.siberanka.vibecore.hologram.HologramPlacements;
import com.siberanka.vibecore.hud.HudModule;
import com.siberanka.vibecore.menu.MenuDefinition;
import com.siberanka.vibecore.menu.MenuModule;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ChatInput;
import com.siberanka.vibecore.variable.VariableScope;
import com.siberanka.vibecore.variable.VariableStore;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * {@code /vibecore admin}: chest menus that manage every module. No item ever
 * moves; every click is cancelled and becomes a command run as the viewer (or
 * an admin panel action), which checks its own permission again.
 */
public final class AdminHub implements Listener {

    private static final int INPUT_SECONDS = 30;

    private static final class Holder implements InventoryHolder {
        private final HubModel.Page page;
        private final List<HubModel.Button> buttons;
        private Inventory inventory;

        private Holder(HubModel.Page page, List<HubModel.Button> buttons) {
            this.page = page;
            this.buttons = buttons;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final VibeCorePlugin plugin;
    private final Messages messages;
    private final ChatInput chatInput;
    private final HubTheme theme;
    private final Bedrock bedrock;
    private final BedrockHubForms forms;
    private final BedrockPacks bedrockPacks;
    /** The page a Bedrock player saw last, to redraw it after an action. */
    private final Map<UUID, HubModel.Page> formPages = new HashMap<>();

    public AdminHub(VibeCorePlugin plugin, Messages messages, ChatInput chatInput, HubTheme theme,
                    Bedrock bedrock, BedrockPacks bedrockPacks) {
        this.bedrock = bedrock;
        this.bedrockPacks = bedrockPacks;
        this.forms = new BedrockHubForms(plugin, bedrock, messages);
        this.plugin = plugin;
        this.messages = messages;
        this.chatInput = chatInput;
        this.theme = theme;
    }

    public void open(Player viewer) {
        show(viewer, HubModel.Page.HOME);
    }

    /** Closes every open hub, for disable. */
    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Holder) {
                player.closeInventory();
            }
        }
    }

    private void show(Player viewer, HubModel.Page page) {
        List<HubModel.Button> buttons = HubModel.build(page, data(viewer), viewer::hasPermission);
        if (buttons.isEmpty()) {
            viewer.closeInventory();
            messages.send(viewer, "command.no-permission");
            return;
        }
        if (bedrock.player(viewer.getUniqueId())) {
            formPages.put(viewer.getUniqueId(), page);
            viewer.closeInventory();
            forms.show(viewer, page, buttons, (from, action) -> {
                if (viewer.isOnline()) {
                    act(viewer, from, action);
                }
            });
            return;
        }
        String locale = messages.localeOf(viewer);
        Holder holder = new Holder(page, buttons);
        boolean themed = theme.themed(viewer.getUniqueId());
        Component title = messages.render(locale, "hub.title." + page.section().name().toLowerCase(Locale.ROOT),
                "name", page.argument());
        holder.inventory = Bukkit.createInventory(holder, HubModel.SIZE, themed
                ? theme.title(viewer.getUniqueId(), title, page.section() == HubModel.Section.HOME) : title);
        buttons.forEach(button -> {
            ItemStack stack = item(locale, button);
            if (themed) {
                theme.dress(stack, button.icon(), button.name().key());
            }
            holder.inventory.setItem(button.slot(), stack);
        });
        viewer.openInventory(holder.inventory);
    }

    /** Redraws the page the viewer still looks at; does nothing when something else is open. */
    private void redraw(Player viewer) {
        if (viewer.isOnline() && bedrock.player(viewer.getUniqueId())) {
            HubModel.Page last = formPages.get(viewer.getUniqueId());
            if (last != null) {
                show(viewer, last);
            }
        } else if (viewer.isOnline()
                && viewer.getOpenInventory().getTopInventory().getHolder() instanceof Holder holder) {
            show(viewer, holder.page);
        }
    }

    private ItemStack item(String locale, HubModel.Button button) {
        Material material = Material.matchMaterial(button.icon());
        ItemStack stack = new ItemStack(material == null ? Material.BARRIER : material);
        ItemMeta meta = stack.getItemMeta();
        if (meta instanceof SkullMeta skull && button.name().key() == null) {
            Player head = Bukkit.getPlayerExact(button.name().arguments().getFirst());
            if (head != null) {
                skull.setOwningPlayer(head);
            }
        }
        meta.displayName(text(locale, button.name()));
        meta.lore(button.lore().stream().map(line -> text(locale, line)).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    /** Ids and names are shown literally, so nothing in them is read as formatting. */
    private Component text(String locale, HubModel.Label label) {
        Component text = label.key() == null ? Component.text(label.arguments().getFirst())
                : messages.render(locale, label.key(), label.arguments().toArray(String[]::new));
        return text.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        HubModel.Button button = holder.buttons.stream().filter(candidate -> candidate.slot() == slot)
                .findFirst().orElse(null);
        if (button == null) {
            return;
        }
        ClickType click = event.getClick();
        HubModel.Action action = switch (click) {
            case LEFT -> button.left();
            case RIGHT -> button.right();
            case SHIFT_LEFT -> button.shift();
            case DROP -> button.drop();
            default -> null;
        };
        if (action != null) {
            Player viewer = (Player) event.getWhoClicked();
            // inventories cannot be changed from inside their own click event
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (viewer.isOnline() && viewer.getOpenInventory().getTopInventory() == holder.inventory) {
                    act(viewer, holder.page, action);
                }
            });
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        formPages.remove(event.getPlayer().getUniqueId());
        forms.forget(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    private void act(Player viewer, HubModel.Page page, HubModel.Action action) {
        if (!viewer.hasPermission(AdminAction.PANEL)) {
            viewer.closeInventory();
            messages.send(viewer, "command.no-permission");
            return;
        }
        switch (action) {
            case HubModel.Action.Open open -> show(viewer, open.page());
            case HubModel.Action.Run run -> {
                long forms = bedrock.formsSent(viewer.getUniqueId());
                run(viewer, run.command());
                if (bedrock.formsSent(viewer.getUniqueId()) != forms) {
                    // the command opened a form of its own, which the hub must not cover
                    return;
                }
                // a chosen player or a confirmed question goes back to where it was asked
                if (page.section() == HubModel.Section.PLAYERS || page.section() == HubModel.Section.CONFIRM) {
                    show(viewer, page.back());
                } else {
                    redraw(viewer);
                }
            }
            case HubModel.Action.Leave leave -> {
                viewer.closeInventory();
                run(viewer, leave.command());
            }
            case HubModel.Action.Ask ask -> ask(viewer, page, ask);
            case HubModel.Action.Panel panel -> plugin.panel().fromHub(viewer, panel.arguments(), () -> redraw(viewer));
            case HubModel.Action.Close ignored -> viewer.closeInventory();
        }
    }

    private static void run(Player viewer, String command) {
        viewer.performCommand(command);
    }

    private void ask(Player viewer, HubModel.Page page, HubModel.Action.Ask ask) {
        viewer.closeInventory();
        if (bedrock.player(viewer.getUniqueId())) {
            String prompt = FormText.of(messages.render(messages.localeOf(viewer), ask.prompt()));
            forms.ask(viewer, prompt, prompt, answer -> {
                if (!Pattern.matches(ask.pattern(), answer)) {
                    messages.send(viewer, "hub.invalid-name");
                } else if (viewer.hasPermission(AdminAction.PANEL)) {
                    run(viewer, ask.command().replace("{input}", answer));
                }
                if (ask.stay() && viewer.hasPermission(AdminAction.PANEL)) {
                    show(viewer, page);
                }
            }, () -> show(viewer, page));
            return;
        }
        chatInput.request(viewer, this, messages.render(messages.localeOf(viewer), ask.prompt()), INPUT_SECONDS,
                (answer, movedOn) -> {
                    if (ChatInput.cancelled(answer)) {
                        messages.send(viewer, "menu.input-cancelled");
                    } else if (!Pattern.matches(ask.pattern(), answer)) {
                        messages.send(viewer, "hub.invalid-name");
                    } else if (viewer.hasPermission(AdminAction.PANEL)) {
                        run(viewer, ask.command().replace("{input}", answer));
                    }
                    if (ask.stay() && !movedOn && viewer.hasPermission(AdminAction.PANEL)) {
                        show(viewer, page);
                    }
                });
    }

    private HubModel.Data data(Player viewer) {
        return new HubModel.Data() {
            @Override
            public List<HubModel.Module> modules() {
                List<HubModel.Module> modules = new ArrayList<>();
                for (ModuleId id : ModuleId.values()) {
                    ModuleState state = plugin.modules().status(id).state();
                    modules.add(new HubModel.Module(id.key(), state.name().toLowerCase(Locale.ROOT).replace('_', '-'),
                            state == ModuleState.ENABLED));
                }
                return modules;
            }

            @Override
            public boolean running(String module) {
                return ModuleId.fromKey(module)
                        .filter(id -> plugin.modules().status(id).state() == ModuleState.ENABLED).isPresent();
            }

            @Override
            public List<String> ids(String kind) {
                return AdminHub.this.ids(kind, viewer);
            }

            @Override
            public List<HubModel.Entry> placements() {
                return plugin.modules().running(ModuleId.HOLOGRAM, HologramModule.class)
                        .map(module -> module.placements().all().stream()
                                .map(AdminHub.this::entry).toList()).orElse(List.of());
            }

            @Override
            public List<HubModel.Delivery> deliveries() {
                var time = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                        .withZone(java.time.ZoneId.systemDefault());
                return plugin.deliveries().recent(180).stream().map(record -> new HubModel.Delivery(record.tx(),
                        record.pkg(), record.state().name().toLowerCase(Locale.ROOT).replace('_', '-'),
                        record.player(), time.format(java.time.Instant.ofEpochMilli(record.time())),
                        record.note())).toList();
            }

            @Override
            public HubModel.BedrockStatus bedrockStatus() {
                var build = bedrockPacks.lastBuild();
                var geyser = bedrockPacks.geyser();
                return new HubModel.BedrockStatus(Bukkit.getPluginManager().isPluginEnabled("floodgate"),
                        geyser.present(), build.map(BedrockPacks.Build::glyphs).orElse(-1),
                        build.map(BedrockPacks.Build::items).orElse(0),
                        build.map(BedrockPacks.Build::bytes).orElse(0),
                        build.map(BedrockPacks.Build::version).orElse(""),
                        bedrockPacks.applied(), bedrockPacks.copiesToGeyser(),
                        bedrockPacks.problem().orElse(""));
            }

            @Override
            public boolean setting(String key) {
                return AdminAction.setting(plugin.state().get().settings(), key);
            }

            @Override
            public String version() {
                return plugin.getPluginMeta().getVersion();
            }

            @Override
            public String server() {
                return Bukkit.getName() + " " + Bukkit.getMinecraftVersion();
            }

            @Override
            public String locale() {
                return plugin.state().get().settings().defaultLocale();
            }
        };
    }

    private HubModel.Entry entry(HologramPlacements.Placement placement) {
        World world = Bukkit.getWorld(placement.world());
        return new HubModel.Entry(placement.id(), String.format(Locale.ROOT, "%s @ %s %.1f %.1f %.1f",
                placement.design(), world == null ? "?" : world.getName(), placement.x(), placement.y(),
                placement.z()));
    }

    private List<String> ids(String kind, Player viewer) {
        var modules = plugin.modules();
        return switch (kind) {
            case "menus" -> modules.running(ModuleId.MENU, MenuModule.class)
                    .map(module -> sorted(module.menus().stream().map(MenuDefinition::id).toList())
                            .stream().filter(id -> !id.contains(":shops/")).toList()).orElse(List.of());
            case "shops" -> modules.running(ModuleId.MENU, MenuModule.class)
                    .map(module -> module.shops().stream().map(shop -> shop.id().path()).sorted().toList())
                    .orElse(List.of());
            case "huds" -> modules.running(ModuleId.HUD, HudModule.class)
                    .map(module -> sorted(module.catalog().huds().stream().map(hud -> hud.id()).toList()))
                    .orElse(List.of());
            case "elements" -> modules.running(ModuleId.HUD, HudModule.class)
                    .map(module -> List.copyOf(module.elementNames(false))).orElse(List.of());
            case "popups" -> modules.running(ModuleId.HUD, HudModule.class)
                    .map(module -> sorted(module.catalog().popups().keySet())).orElse(List.of());
            case "designs" -> modules.running(ModuleId.HOLOGRAM, HologramModule.class)
                    .map(module -> module.catalog().designs().keySet().stream().map(Identifier::path).sorted().toList())
                    .orElse(List.of());
            case "badges" -> modules.running(ModuleId.BADGE, BadgeModule.class)
                    .map(module -> sorted(module.catalog().badges().keySet())).orElse(List.of());
            case "screens" -> modules.running(ModuleId.CURSOR, CursorModule.class)
                    .map(module -> sorted(module.screens().stream().map(ScreenDefinition::id).toList()))
                    .orElse(List.of());
            case "drafts" -> modules.running(ModuleId.EDITOR, EditorModule.class).map(module -> {
                try {
                    return module.editor().drafts().names();
                } catch (IOException failure) {
                    plugin.getLogger().log(Level.WARNING, "Drafts could not be listed", failure);
                    return List.<String>of();
                }
            }).orElse(List.of());
            case "variables" -> plugin.variables().definitions().values().stream()
                    .filter(definition -> definition.scope() != VariableScope.SESSION
                            && !VariableStore.isGenerated(definition.key()))
                    .map(definition -> definition.key().toString()).sorted().toList();
            case "players" -> Bukkit.getOnlinePlayers().stream().filter(viewer::canSee).map(Player::getName)
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
            default -> throw new IllegalArgumentException(kind);
        };
    }

    private static List<String> sorted(Collection<Identifier> ids) {
        return ids.stream().map(Identifier::toString).sorted().toList();
    }
}
