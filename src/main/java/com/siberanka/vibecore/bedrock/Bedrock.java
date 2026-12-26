package com.siberanka.vibecore.bedrock;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The view other modules have of Bedrock players. While the bedrock module is
 * not running every player counts as a Java player.
 */
public final class Bedrock {
    private final Logger logger;
    private volatile BedrockBridge bridge;
    private volatile BooleanSupplier applied = () -> false;
    private final Map<UUID, Long> sent = new ConcurrentHashMap<>();

    public Bedrock(Logger logger) {
        this.logger = logger;
    }

    void connect(BedrockBridge connected) {
        bridge = connected;
    }

    /** Whether this player is connected through the Bedrock bridge. */
    public boolean player(UUID player) {
        BedrockBridge current = bridge;
        if (current == null) {
            return false;
        }
        try {
            return current.isBedrock(player);
        } catch (RuntimeException | LinkageError failure) {
            logger.log(Level.WARNING, "Floodgate could not be asked about a player", failure);
            return false;
        }
    }

    public boolean send(UUID player, FormModel form, IntConsumer answered, Runnable closed) {
        return ask(player, current -> current.send(player, form, answered, closed));
    }

    public boolean send(UUID player, ModalModel form, IntConsumer answered, Runnable closed) {
        return ask(player, current -> current.send(player, form, answered, closed));
    }

    public boolean send(UUID player, CustomModel form, Consumer<List<Object>> answered, Runnable closed) {
        return ask(player, current -> current.send(player, form, answered, closed));
    }

    /**
     * How many forms have been sent to this player. An interface that would show itself again after an
     * action compares this, so it does not cover a form the action opened.
     */
    public long formsSent(UUID player) {
        return sent.getOrDefault(player, 0L);
    }

    /** Told whether the Bedrock resource pack reaches Bedrock players, so its characters can be drawn. */
    public void packApplied(BooleanSupplier applied) {
        this.applied = applied;
    }

    /** A Bedrock player whose client has no VibeCore characters and must get plain text. */
    public boolean lacksGlyphs(UUID player) {
        return player(player) && !applied.getAsBoolean();
    }

    private boolean ask(UUID player, Predicate<BedrockBridge> call) {
        BedrockBridge current = bridge;
        if (current == null) {
            return false;
        }
        sent.merge(player, 1L, Long::sum);
        try {
            return call.test(current);
        } catch (RuntimeException | LinkageError failure) {
            logger.log(Level.WARNING, "A Bedrock form could not be sent", failure);
            return false;
        }
    }

    public void close(UUID player) {
        BedrockBridge current = bridge;
        if (current == null) {
            return;
        }
        try {
            current.close(player);
        } catch (RuntimeException | LinkageError failure) {
            logger.log(Level.WARNING, "A Bedrock form could not be closed", failure);
        }
    }
}
