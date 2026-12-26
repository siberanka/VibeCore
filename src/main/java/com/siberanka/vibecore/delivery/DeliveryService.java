package com.siberanka.vibecore.delivery;

import com.siberanka.vibecore.VibeCorePlugin;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.delivery.DeliveryRecord.State;
import com.siberanka.vibecore.menu.MenuModule;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableType;
import com.siberanka.vibecore.variable.VariableValue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Store purchases delivered by {@code /vibecore deliver} from the console. A purchase is written to the journal
 * before anything is given, so it is given at most once; players who are away receive it when they join.
 * No network listener, no secret and no payment data are involved. Main thread only.
 */
public final class DeliveryService implements Listener {

    private static final long RETRY_TICKS = 20L * 30;
    private static final long JOIN_DELAY_TICKS = 40L;

    private final VibeCorePlugin plugin;
    private final Messages messages;
    private DeliveryConfig config = DeliveryConfig.empty();
    private DeliveryBook book;

    public DeliveryService(VibeCorePlugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
    }

    public void start() {
        try {
            book = DeliveryBook.open(plugin.getDataFolder().toPath().resolve("data").resolve("deliveries.jsonl"),
                    System::currentTimeMillis);
        } catch (IOException failure) {
            plugin.getLogger().log(Level.SEVERE, "The delivery journal cannot be read; store deliveries are off "
                    + "until it is repaired", failure);
            return;
        }
        reload();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::retry, RETRY_TICKS, RETRY_TICKS);
    }

    /** Reads {@code stores.yml} again; a file with problems leaves the previous packages. */
    public List<Problem> reload() {
        Result<DeliveryConfig> loaded = DeliveryConfig.load(plugin.getDataFolder().toPath(), name -> {
            Material material = Material.matchMaterial(name);
            return material != null && material.isItem() && !material.isAir();
        });
        if (!loaded.isAccepted()) {
            loaded.problems().forEach(problem -> plugin.getLogger().warning("  stores.yml: " + problem));
            return loaded.problems();
        }
        config = loaded.orThrow();
        if (book != null && plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, this::retry);
        }
        return List.of();
    }

    public boolean available() {
        return book != null;
    }

    public List<DeliveryRecord> recent(int limit) {
        return book == null ? List.of() : book.recent(limit);
    }

    /** @return the message key and its arguments for the console */
    public String[] deliver(String tx, String player, String pkg) {
        if (book == null) {
            plugin.getLogger().severe("Delivery lost unless repeated: deliver " + tx + " " + player + " " + pkg);
            return new String[] {"delivery.unavailable"};
        }
        if (!DeliveryBook.TX.matcher(tx).matches() || !DeliveryBook.PLAYER.matcher(player).matches()
                || !DeliveryConfig.PACKAGE.matcher(pkg).matches()) {
            return new String[] {"delivery.invalid"};
        }
        try {
            DeliveryBook.Answer answer = book.request(tx, pkg, player, uuidOf(player),
                    config.packages().getOrDefault(pkg, List.of()));
            if (answer != DeliveryBook.Answer.QUEUED) {
                return new String[] {"delivery." + answer.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'),
                        "tx", tx, "package", pkg};
            }
            log("queued", tx, pkg, player);
            if (!config.packages().containsKey(pkg)) {
                plugin.getLogger().warning("Delivery " + tx + " waits: stores.yml has no package " + pkg);
            }
            DeliveryRecord record = attempt(book.find(tx, pkg).orElseThrow());
            return new String[] {record.state() == State.DELIVERED ? "delivery.done" : "delivery.queued",
                    "tx", tx, "package", pkg, "note", record.note()};
        } catch (IOException failure) {
            plugin.getLogger().log(Level.SEVERE, "Delivery could not be recorded, nothing was given: " + tx, failure);
            return new String[] {"delivery.unavailable"};
        }
    }

    public String[] refund(String tx) {
        if (book == null) {
            return new String[] {"delivery.unavailable"};
        }
        if (!DeliveryBook.TX.matcher(tx).matches()) {
            return new String[] {"delivery.invalid"};
        }
        try {
            List<DeliveryRecord> changed = book.refund(tx);
            changed.forEach(record -> log(record.state().name().toLowerCase(java.util.Locale.ROOT), tx,
                    record.pkg(), record.player()));
            changed.stream().filter(record -> record.state() == State.REFUND_QUEUED).forEach(this::attemptQuietly);
            return new String[] {"delivery.refund", "tx", tx, "count", Integer.toString(changed.size())};
        } catch (IOException failure) {
            plugin.getLogger().log(Level.SEVERE, "Refund could not be recorded: " + tx, failure);
            return new String[] {"delivery.unavailable"};
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                book.waiting().stream().filter(record -> record.forPlayer(id, player.getName()))
                        .forEach(this::attemptQuietly);
            }
        }, JOIN_DELAY_TICKS);
    }

    private void retry() {
        book.waiting().forEach(this::attemptQuietly);
    }

    private void attemptQuietly(DeliveryRecord record) {
        try {
            // an earlier attempt of the same loop may already have changed it
            DeliveryRecord now = book.find(record.tx(), record.pkg()).orElse(record);
            if (now.state() == State.QUEUED || now.state() == State.REFUND_QUEUED) {
                attempt(now);
            }
        } catch (IOException | RuntimeException failure) {
            plugin.getLogger().log(Level.SEVERE, "Delivery failed: " + record.tx() + " " + record.pkg(), failure);
        }
    }

    private Player online(DeliveryRecord record) {
        return record.uuid() != null ? Bukkit.getPlayer(record.uuid()) : Bukkit.getPlayerExact(record.player());
    }

    /** Gives (or takes back) when everything needed is there; otherwise the record stays with a reason. */
    private DeliveryRecord attempt(DeliveryRecord record) throws IOException {
        Player player = online(record);
        if (player == null || !player.isOnline()) {
            return wait(record, "offline");
        }
        if (record.state() == State.REFUND_QUEUED) {
            return takeBack(player, record);
        }
        List<Reward> rewards = record.rewards().isEmpty()
                ? config.packages().getOrDefault(record.pkg(), List.of()) : record.rewards();
        if (rewards.isEmpty()) {
            return wait(record, "unknown-package");
        }
        Optional<Permissions.Backend> permissions = Permissions.find(Bukkit.getServer());
        if (permissions.isEmpty() && rewards.stream().anyMatch(Reward::needsPermissionBackend)) {
            return wait(record, "no-permission-plugin");
        }
        if (rewards.stream().anyMatch(reward -> reward.type().startsWith("variable") && !usable(reward))) {
            return wait(record, "variable");
        }
        if (!fits(player, rewards)) {
            player.sendMessage(messages.render(messages.localeOf(player), "delivery.full"));
            return wait(record, "inventory-full");
        }
        DeliveryRecord started = new DeliveryRecord(record.tx(), record.pkg(), State.DELIVERING, record.player(),
                player.getUniqueId(), System.currentTimeMillis(), rewards, List.of(), "");
        // on disk before the first reward: a crash from here on never gives it again
        book.write(started);
        List<Reward> applied = new ArrayList<>();
        int failed = 0;
        for (Reward reward : rewards) {
            try {
                Reward back = give(player, reward, permissions);
                if (back != null && reward.reversible()) {
                    applied.add(back);
                }
            } catch (RuntimeException failure) {
                failed++;
                plugin.getLogger().log(Level.SEVERE, "Reward " + reward.type() + " " + reward.target()
                        + " of delivery " + record.tx() + " failed", failure);
            }
        }
        plugin.variables().saveSoon();
        DeliveryRecord done = started.with(State.DELIVERED, applied, failed == 0 ? "" : failed + " failed",
                System.currentTimeMillis());
        book.write(done);
        log("delivered" + (failed == 0 ? "" : " failed=" + failed), record.tx(), record.pkg(), player.getName());
        player.sendMessage(messages.render(messages.localeOf(player), "delivery.received"));
        return done;
    }

    private DeliveryRecord wait(DeliveryRecord record, String reason) throws IOException {
        if (record.note().equals(reason)) {
            return record;
        }
        DeliveryRecord waiting = record.with(record.state(), record.applied(), reason, record.time());
        book.write(waiting);
        return waiting;
    }

    private DeliveryRecord takeBack(Player player, DeliveryRecord record) throws IOException {
        Optional<Permissions.Backend> permissions = Permissions.find(Bukkit.getServer());
        if (permissions.isEmpty() && record.applied().stream().anyMatch(Reward::needsPermissionBackend)) {
            return wait(record, "no-permission-plugin");
        }
        DeliveryRecord done = record.with(State.REFUNDED, List.of(), "", System.currentTimeMillis());
        // recorded first, like a delivery: taken back at most once
        book.write(done);
        int failed = 0;
        for (Reward reward : record.applied()) {
            try {
                switch (reward.type()) {
                    case "permission" -> permissions.orElseThrow().remove(player, reward.target());
                    case "badge" -> permissions.orElseThrow().remove(player, badgeNode(reward.target()));
                    case "variable-add" -> change(player, reward.target(), store ->
                            store.add(id(reward.target()), context(store, player, reward.target()), -reward.amount()));
                    case "variable-set" -> change(player, reward.target(), store -> {
                        VariableDefinition definition = store.definition(id(reward.target())).orThrow();
                        return store.set(id(reward.target()), context(store, player, reward.target()),
                                parse(definition.type(), reward.value()));
                    });
                    default -> {
                    }
                }
            } catch (RuntimeException failure) {
                failed++;
                plugin.getLogger().log(Level.SEVERE, "Refund of " + reward.type() + " " + reward.target() + " for "
                        + record.tx() + " failed", failure);
            }
        }
        plugin.variables().saveSoon();
        log("refunded" + (failed == 0 ? "" : " failed=" + failed), record.tx(), record.pkg(), player.getName());
        return done;
    }

    /** Gives one reward; returns what a refund has to undo, or null. */
    private Reward give(Player player, Reward reward, Optional<Permissions.Backend> permissions) {
        switch (reward.type()) {
            case "permission" -> {
                return permissions.orElseThrow().add(player, reward.target()) ? reward : null;
            }
            case "badge" -> {
                return permissions.orElseThrow().add(player, badgeNode(reward.target())) ? reward : null;
            }
            case "variable-add" -> {
                change(player, reward.target(), store -> store.add(id(reward.target()),
                        context(store, player, reward.target()), reward.amount()));
                return reward;
            }
            case "variable-set" -> {
                VariableStore store = plugin.variables().store();
                String before = store.get(id(reward.target()), context(store, player, reward.target()))
                        .orThrow().canonical();
                VariableType type = store.definition(id(reward.target())).orThrow().type();
                change(player, reward.target(), current -> current.set(id(reward.target()),
                        context(current, player, reward.target()), parse(type, reward.value())));
                // the refund restores what was there before
                return new Reward(reward.type(), reward.target(), before, 0, true);
            }
            case "item" -> player.getInventory()
                    .addItem(new ItemStack(Material.matchMaterial(reward.target()), (int) reward.amount()))
                    .values().forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
            case "message" -> player.sendMessage(MiniMessage.miniMessage().deserialize(reward.target(),
                    Placeholder.component("player", Component.text(player.getName()))));
            case "sound" -> player.playSound(Sound.sound(Key.key(reward.target()), Sound.Source.MASTER, 1, 1));
            case "open" -> plugin.modules().running(ModuleId.MENU, MenuModule.class)
                    .ifPresent(menus -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                            "vibecore menu open " + reward.target() + " " + player.getName()));
            default -> throw new IllegalStateException("unknown reward " + reward.type());
        }
        return null;
    }

    private interface Change {
        Result<VariableValue> apply(VariableStore store);
    }

    private void change(Player player, String variable, Change change) {
        Result<VariableValue> result = change.apply(plugin.variables().store());
        if (!result.isAccepted()) {
            throw new IllegalStateException("variable " + variable + " of " + player.getName() + ": "
                    + result.problems());
        }
    }

    /** Whether the variable is declared, kept across restarts and fits the reward. */
    private boolean usable(Reward reward) {
        VariableStore store = plugin.variables().store();
        if (store == null) {
            return false;
        }
        Result<VariableDefinition> definition = store.definition(id(reward.target()));
        if (!definition.isAccepted() || !definition.orThrow().scope().persistent()) {
            return false;
        }
        VariableType type = definition.orThrow().type();
        return reward.type().equals("variable-add") ? type == VariableType.NUMBER : parse(type, reward.value()) != null;
    }

    private static VariableValue parse(VariableType type, String text) {
        try {
            return switch (type) {
                case NUMBER -> VariableValue.number(Double.parseDouble(text));
                case BOOLEAN -> text.equals("true") || text.equals("false")
                        ? VariableValue.bool(text.equals("true")) : null;
                case TEXT -> VariableValue.text(text);
            };
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private static Identifier id(String text) {
        return Identifier.parse("reward", text).orThrow();
    }

    private static VariableContext context(VariableStore store, Player player, String variable) {
        return store.definition(id(variable)).orThrow().scope().playerBound()
                ? VariableContext.player(player.getUniqueId()) : VariableContext.GLOBAL;
    }

    /** Badges are pictures; owning one is this permission node, for conditions and other plugins. */
    static String badgeNode(String badge) {
        return "vibecore.badge.owned.%s".formatted(badge.replace(':', '.').replace('/', '.'));
    }

    private static boolean fits(Player player, List<Reward> rewards) {
        int needed = 0;
        for (Reward reward : rewards) {
            if (reward.type().equals("item")) {
                Material material = Material.matchMaterial(reward.target());
                if (material == null) {
                    return false;
                }
                needed += (int) Math.ceil(reward.amount() / material.getMaxStackSize());
            }
        }
        long free = java.util.Arrays.stream(player.getInventory().getStorageContents())
                .filter(stack -> stack == null || stack.getType().isAir()).count();
        // a package larger than an inventory is given to an empty one and the rest dropped at the feet
        return needed <= free || free >= 36;
    }

    private static UUID uuidOf(String player) {
        if (player.length() == 36) {
            return UUID.fromString(player);
        }
        Player online = Bukkit.getPlayerExact(player);
        if (online != null) {
            return online.getUniqueId();
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(player);
        return cached == null ? null : cached.getUniqueId();
    }

    private void log(String what, String tx, String pkg, String player) {
        Path file = plugin.getDataFolder().toPath().resolve("data").resolve("transactions.log");
        String line = Instant.now() + " delivery " + what + " tx=" + tx + " package=" + pkg + " player="
                + player + "\n";
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException failure) {
            plugin.getLogger().log(Level.WARNING, "Could not write the transaction log: " + line.strip(), failure);
        }
    }
}
