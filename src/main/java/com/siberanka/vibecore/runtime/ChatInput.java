package com.siberanka.vibecore.runtime;

import com.siberanka.vibecore.core.task.TaskTracker;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.core.validation.Result;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** One private chat prompt per viewer, shared by the two interfaces. */
public final class ChatInput implements Listener {
    private static final Pattern LEGACY = Pattern.compile("(?i)[&\u00a7](?:#[a-f0-9]{6}|[0-9a-fk-orx])");
    private static final Pattern TAG = Pattern.compile("<[^<>]*>");
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    private final TaskTracker tasks;
    private final Messages messages;
    private final IntSupplier graceMillis;
    private final GraceWindow answered;
    private final Plugin plugin;
    private boolean legacyGuarded;

    /** Receives the answer to a prompt, on the main thread. */
    @FunctionalInterface
    public interface Answer {
        /**
         * @param movedOn another interface was opened after the answer was sent but before it was handled,
         *                so the one that asked must not be shown again
         */
        void accept(String text, boolean movedOn);
    }

    private static final class Pending {
        private final Object owner;
        private final Player viewer;
        private final Answer answer;
        private final AtomicBoolean captured = new AtomicBoolean();
        /** Set when the asker is gone: its module stopped or its screen closed. */
        private volatile boolean revoked;
        private volatile boolean movedOn;
        private BukkitTask timeout;

        private Pending(Object owner, Player viewer, Answer answer) {
            this.owner = owner;
            this.viewer = viewer;
            this.answer = answer;
        }
    }

    /**
     * The short time after an answer in which further chat from the same player
     * is still taken as part of that answer. Entries are only ever added for
     * online players and are dropped when they expire or the player leaves.
     */
    static final class GraceWindow {
        private final Map<UUID, Long> ends = new ConcurrentHashMap<>();
        private final LongSupplier nanos;

        GraceWindow(LongSupplier nanos) {
            this.nanos = nanos;
        }

        void open(UUID viewer, int millis) {
            if (millis > 0) {
                ends.put(viewer, nanos.getAsLong() + TimeUnit.MILLISECONDS.toNanos(millis));
            }
        }

        boolean holds(UUID viewer) {
            Long end = ends.get(viewer);
            if (end == null) {
                return false;
            }
            if (nanos.getAsLong() - end < 0) {
                return true;
            }
            ends.remove(viewer, end);
            return false;
        }

        void forget(UUID viewer) {
            ends.remove(viewer);
        }
    }

    /**
     * Keeps private messages away from plugins that still use the old chat event. The server fires that event
     * before the current one, so cancelling only the current one would let them read the message first.
     */
    @SuppressWarnings("deprecation")
    static final class LegacyGuard implements Listener {
        private final Predicate<UUID> held;

        LegacyGuard(Predicate<UUID> held) {
            this.held = held;
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void onChat(AsyncPlayerChatEvent event) {
            if (held.test(event.getPlayer().getUniqueId())) {
                event.setCancelled(true);
                event.getRecipients().clear();
            }
        }
    }

    /**
     * Registered only when another plugin listens to the old event: a listener of our own would otherwise
     * switch a server without such plugins to the older chat handling.
     */
    @SuppressWarnings("deprecation")
    private void guardLegacyChat() {
        if (!legacyGuarded && AsyncPlayerChatEvent.getHandlerList().getRegisteredListeners().length > 0) {
            legacyGuarded = true;
            plugin.getServer().getPluginManager().registerEvents(
                    new LegacyGuard(id -> pending.containsKey(id) || answered.holds(id)), plugin);
        }
    }

    public ChatInput(Plugin plugin, TaskTracker tasks, Messages messages, IntSupplier graceMillis) {
        this.plugin = plugin;
        this.tasks = tasks;
        this.messages = messages;
        this.graceMillis = graceMillis;
        this.answered = new GraceWindow(System::nanoTime);
    }

    public void request(Player viewer, Object owner, Component prompt, int seconds, Answer answer) {
        UUID id = viewer.getUniqueId();
        Pending promptState = new Pending(owner, viewer, answer);
        promptState.timeout = tasks.runLater(() -> {
            if (promptState.captured.compareAndSet(false, true) && pending.remove(id, promptState)
                    && viewer.isOnline()) {
                messages.send(viewer, "menu.input-timeout");
            }
        }, seconds * 20L);
        guardLegacyChat();
        Pending previous = pending.put(id, promptState);
        if (previous != null) {
            tasks.cancel(previous.timeout);
        }
        viewer.sendMessage(prompt);
        messages.send(viewer, "menu.input-hint");
    }

    public void cancel(Object owner) {
        pending.forEach((id, prompt) -> {
            if (prompt.owner == owner && pending.remove(id, prompt)) {
                prompt.revoked = true;
                dropped(prompt);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        cancelViewer(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        cancelViewer(event.getPlayer().getUniqueId());
        answered.forget(event.getPlayer().getUniqueId());
    }

    /**
     * Ends the viewer's prompt because something else took its place. An answer that has already been sent
     * is kept: chat arrives on its own thread, so it can be waiting for the main thread when a command sent
     * after it opens another interface.
     */
    public void cancelViewer(UUID viewer) {
        Pending prompt = pending.get(viewer);
        if (prompt == null) {
            return;
        }
        if (!prompt.captured.compareAndSet(false, true)) {
            prompt.movedOn = true;
        } else if (pending.remove(viewer, prompt)) {
            dropped(prompt);
        }
    }

    /** Tells the player, so their next message is not typed in the belief that it is still private. */
    private void dropped(Pending prompt) {
        tasks.cancel(prompt.timeout);
        if (prompt.viewer.isOnline()) {
            messages.send(prompt.viewer, "menu.input-cancelled");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player viewer = event.getPlayer();
        if (take(viewer, () -> PlainTextComponentSerializer.plainText().serialize(event.message()))) {
            event.setCancelled(true);
            event.viewers().clear();
        }
    }

    /**
     * Takes a chat message as, or as part of, an answer. Every message sent while the prompt is open, or just
     * after its answer, stays private; only the first one answers it.
     *
     * @return whether the message must not be shown
     */
    boolean take(Player viewer, Supplier<String> message) {
        UUID id = viewer.getUniqueId();
        Pending prompt = pending.get(id);
        if (prompt == null && !answered.holds(id)) {
            return false;
        }
        if (prompt == null || !prompt.captured.compareAndSet(false, true)) {
            messages.send(viewer, "menu.input-received");
            return true;
        }
        // opened here, on the chat thread, so no message can slip out before the answer is handled
        answered.open(id, graceMillis.getAsInt());
        String text = message.get();
        tasks.runOnMain(() -> {
            tasks.cancel(prompt.timeout);
            pending.remove(id, prompt);
            if (!prompt.revoked && viewer.isOnline()) {
                prompt.answer.accept(text, prompt.movedOn);
            }
        });
        return true;
    }

    public static boolean cancelled(String text) {
        return text.equalsIgnoreCase("cancel") || text.equalsIgnoreCase("iptal");
    }

    public static Pattern compilePattern(String raw) {
        if (raw.length() > 128) {
            throw new IllegalArgumentException("pattern must not exceed 128 characters");
        }
        return Pattern.compile(raw);
    }

    public static Result<String> validate(String raw, int maxLength, Pattern pattern) {
        if (raw.length() > maxLength) {
            return Result.rejected("input", "length", "longer than " + maxLength + " characters");
        }
        String plain = raw;
        String previous;
        do {
            previous = plain;
            plain = MiniMessage.miniMessage().stripTags(plain);
            plain = TAG.matcher(plain).replaceAll("");
            plain = LEGACY.matcher(plain).replaceAll("");
        } while (plain.length() < previous.length());
        try {
            if (pattern != null && !pattern.matcher(new BoundedText(plain)).matches()) {
                return Result.rejected("input", "pattern", "does not match the required format");
            }
        } catch (MatchLimit | StackOverflowError exhausted) {
            return Result.rejected("input", "pattern-budget", "the pattern took too many steps");
        }
        return Result.accepted(plain);
    }

    private static final class MatchLimit extends RuntimeException {
        private MatchLimit() {
            super(null, null, false, false);
        }
    }

    /** Shares a character access budget with every subsequence created by the regex engine. */
    private record BoundedText(String text, int[] remaining) implements CharSequence {
        private BoundedText(String text) {
            this(text, new int[] {20_000});
        }

        @Override
        public int length() {
            return text.length();
        }

        @Override
        public char charAt(int index) {
            if (--remaining[0] < 0) {
                throw new MatchLimit();
            }
            return text.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new BoundedText(text.substring(start, end), remaining);
        }

        @Override
        public String toString() {
            return text;
        }
    }
}
