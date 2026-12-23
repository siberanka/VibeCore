package com.siberanka.vibecore.bedrock;

import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The view other modules have of Bedrock players. While the bedrock module is
 * not running every player counts as a Java player.
 */
public final class Bedrock {
    private final Logger logger;
    private volatile BedrockBridge bridge;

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
        BedrockBridge current = bridge;
        if (current == null) {
            return false;
        }
        try {
            return current.send(player, form, answered, closed);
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
