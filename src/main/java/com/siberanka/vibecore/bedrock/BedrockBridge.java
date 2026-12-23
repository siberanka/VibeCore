package com.siberanka.vibecore.bedrock;

import java.util.UUID;
import java.util.function.IntConsumer;

/** What VibeCore needs from the plugin that connects Bedrock players to this server. */
public interface BedrockBridge {
    boolean isBedrock(UUID player);

    /**
     * Shows a button form. Either callback may run on any thread, and a
     * client may send anything, so the caller checks the answer itself.
     *
     * @return whether the form was handed to the player's client
     */
    boolean send(UUID player, FormModel form, IntConsumer answered, Runnable closed);

    void close(UUID player);
}
