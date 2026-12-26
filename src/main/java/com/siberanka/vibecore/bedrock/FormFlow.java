package com.siberanka.vibecore.bedrock;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;

/**
 * Sends forms so that only the first answer to a player's latest form counts,
 * only for a limited time, and only on the server thread. One instance per
 * interface.
 */
public final class FormFlow {
    public static final long LIFETIME_NANOS = 5L * 60 * 1_000_000_000L;

    private final Bedrock bedrock;
    private final Consumer<Runnable> main;
    private final LongSupplier nanos;
    private final Map<UUID, Long> latest = new ConcurrentHashMap<>();
    private final AtomicLong numbers = new AtomicLong();

    public FormFlow(Bedrock bedrock, Consumer<Runnable> main, LongSupplier nanos) {
        this.bedrock = bedrock;
        this.main = main;
        this.nanos = nanos;
    }

    /** Forgets the player's outstanding form, so a late answer does nothing. */
    public void forget(UUID player) {
        latest.remove(player);
    }

    /**
     * @param expired run instead of {@code answered} for an answer that came too late
     * @param closed  run when the player dismissed the form
     * @return whether the form was handed to the client
     */
    public boolean buttons(UUID player, FormModel form, IntConsumer answered, Runnable expired, Runnable closed) {
        Ticket ticket = ticket(player);
        return sent(player, ticket, bedrock.send(player, form,
                index -> ticket.run(() -> answered.accept(index), index >= 0, expired),
                () -> ticket.run(closed, true, closed)));
    }

    public boolean modal(UUID player, ModalModel form, IntConsumer answered, Runnable expired, Runnable closed) {
        Ticket ticket = ticket(player);
        return sent(player, ticket, bedrock.send(player, form,
                index -> ticket.run(() -> answered.accept(index), index == 0 || index == 1, expired),
                () -> ticket.run(closed, true, closed)));
    }

    public boolean custom(UUID player, CustomModel form, Consumer<List<Object>> answered, Runnable expired,
                          Runnable closed) {
        Ticket ticket = ticket(player);
        return sent(player, ticket, bedrock.send(player, form,
                values -> ticket.run(() -> answered.accept(values), values.size() == form.fields().size(), expired),
                () -> ticket.run(closed, true, closed)));
    }

    private Ticket ticket(UUID player) {
        long number = numbers.incrementAndGet();
        latest.put(player, number);
        return new Ticket(player, number, nanos.getAsLong());
    }

    private boolean sent(UUID player, Ticket ticket, boolean handed) {
        if (!handed) {
            latest.remove(player, ticket.number());
        }
        return handed;
    }

    private final class Ticket {
        private final UUID player;
        private final long number;
        private final long sentAt;

        private Ticket(UUID player, long number, long sentAt) {
            this.player = player;
            this.number = number;
            this.sentAt = sentAt;
        }

        private long number() {
            return number;
        }

        private void run(Runnable action, boolean plausible, Runnable otherwise) {
            main.accept(() -> {
                if (latest.remove(player, number)) {
                    (plausible && nanos.getAsLong() - sentAt <= LIFETIME_NANOS ? action : otherwise).run();
                }
            });
        }
    }
}
