package com.siberanka.vibecore.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import com.siberanka.vibecore.core.task.TaskTracker;
import com.siberanka.vibecore.core.text.MessageCatalog;
import com.siberanka.vibecore.core.text.Messages;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import net.kyori.adventure.text.Component;
import org.bukkit.Server;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.junit.jupiter.api.Test;

class ChatInputTest {
    @Test
    void stripsMarkupBeforeMatchingAndStoringText() {
        var pattern = ChatInput.compilePattern("[A-Za-z]{1,16}");
        assertEquals("Name", ChatInput.validate("<gold>&aN\u00a7ba<glyph:private>me</gold>", 64, pattern).orThrow());
        assertFalse(ChatInput.validate("Name42", 64, pattern).isAccepted());
        assertFalse(ChatInput.validate("<bold>X</bold>", 4, pattern).isAccepted());
        assertTrue(ChatInput.cancelled("CANCEL"));
        assertTrue(ChatInput.cancelled("iptal"));
    }

    /** Holds what is scheduled, so a test decides when the main thread gets to it. */
    private static final class Ticks {
        private final List<Runnable> queued = new ArrayList<>();

        void run() {
            List<Runnable> due = List.copyOf(queued);
            queued.clear();
            due.forEach(Runnable::run);
        }
    }

    private static <T> T fake(Class<T> type, BiFunction<String, Object[], Object> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == arguments[0];
                    default -> answers.apply(method.getName(), arguments);
                }));
    }

    private static ChatInput input(Ticks ticks) {
        BukkitScheduler scheduler = fake(BukkitScheduler.class, (name, arguments) -> {
            Runnable work = (Runnable) arguments[1];
            // only the zero delay tasks: a timeout must not fire just because a tick passed
            if ((long) arguments[2] == 0) {
                ticks.queued.add(work);
            }
            return fake(BukkitTask.class, (call, ignored) -> call.equals("isCancelled") ? false : null);
        });
        Server server = fake(Server.class, (name, arguments) -> scheduler);
        Plugin plugin = fake(Plugin.class, (name, arguments) -> name.equals("isEnabled") ? true : server);
        Map<String, String> texts = Map.of("prefix", "", "menu.input-hint", "h", "menu.input-cancelled", "c",
                "menu.input-received", "r");
        var catalog = MessageCatalog.build(Map.of("en", texts, "tr", texts), Map.of()).orThrow();
        Messages messages = new Messages(() -> catalog, () -> "en");
        return new ChatInput(plugin, new TaskTracker(plugin), messages, () -> 1500);
    }

    private static Player online() {
        UUID id = UUID.randomUUID();
        return fake(Player.class, (name, arguments) -> switch (name) {
            case "getUniqueId" -> id;
            case "isOnline" -> true;
            case "locale" -> Locale.ENGLISH;
            default -> null;
        });
    }

    @Test
    void anAnswerSentBeforeAnotherInterfaceOpensIsNotLost() {
        Ticks ticks = new Ticks();
        ChatInput chat = input(ticks);
        Player player = online();
        List<String> answers = new ArrayList<>();
        chat.request(player, this, Component.empty(), 30, (text, movedOn) -> answers.add(text + " " + movedOn));

        assertTrue(chat.take(player, () -> "Nick"));
        // a command sent after the answer opens a menu before the main thread has handled it
        chat.cancelViewer(player.getUniqueId());
        ticks.run();
        assertEquals(List.of("Nick true"), answers);

        chat.request(player, this, Component.empty(), 30, (text, movedOn) -> answers.add(text + " " + movedOn));
        assertTrue(chat.take(player, () -> "Second"));
        ticks.run();
        assertEquals("Second false", answers.getLast());
    }

    @Test
    void aPromptThatWasNotAnsweredOrWhoseAskerStoppedStaysCancelled() {
        Ticks ticks = new Ticks();
        ChatInput chat = input(ticks);
        Player player = online();
        List<String> answers = new ArrayList<>();
        chat.request(player, this, Component.empty(), 30, (text, movedOn) -> answers.add(text));
        chat.cancelViewer(player.getUniqueId());
        assertFalse(chat.take(player, () -> "public"));

        chat.request(player, this, Component.empty(), 30, (text, movedOn) -> answers.add(text));
        assertTrue(chat.take(player, () -> "Nick"));
        chat.cancel(this);
        ticks.run();
        assertEquals(List.of(), answers);
    }

    @Test
    void holdsChatForAShortWhileAfterAnAnswerOnly() {
        long[] now = {Long.MAX_VALUE - 1_000_000_000L};
        var window = new ChatInput.GraceWindow(() -> now[0]);
        UUID player = UUID.randomUUID();
        assertFalse(window.holds(player));
        window.open(player, 1500);
        assertTrue(window.holds(player));
        assertFalse(window.holds(UUID.randomUUID()));
        now[0] += 1_499_000_000L;
        assertTrue(window.holds(player));
        now[0] += 1_000_000L;
        assertFalse(window.holds(player));
        window.open(player, 0);
        assertFalse(window.holds(player));
        window.open(player, 1500);
        window.forget(player);
        assertFalse(window.holds(player));
    }

    @Test
    @SuppressWarnings("deprecation")
    void privateMessagesAreCancelledForTheOldChatEventToo() {
        UUID prompted = UUID.randomUUID();
        var guard = new ChatInput.LegacyGuard(prompted::equals);
        var held = chat(prompted);
        guard.onChat(held);
        assertTrue(held.isCancelled());
        assertTrue(held.getRecipients().isEmpty());
        var free = chat(UUID.randomUUID());
        guard.onChat(free);
        assertFalse(free.isCancelled());
        assertEquals(1, free.getRecipients().size());
    }

    @SuppressWarnings("deprecation")
    private static AsyncPlayerChatEvent chat(UUID id) {
        Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[] {Player.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "getUniqueId" -> id;
                    case "hashCode" -> id.hashCode();
                    case "equals" -> proxy == arguments[0];
                    default -> null;
                });
        return new AsyncPlayerChatEvent(true, player, "secret", new HashSet<>(Set.of(player)));
    }

    @Test
    void boundsPatternsAndStopsExpensiveMatches() {
        assertThrows(IllegalArgumentException.class, () -> ChatInput.compilePattern("a".repeat(129)));
        var pattern = ChatInput.compilePattern("(a+)+$");
        var result = ChatInput.validate("a".repeat(255) + "!", 256, pattern);
        assertEquals("pattern-budget", result.problems().getFirst().code());
    }
}
