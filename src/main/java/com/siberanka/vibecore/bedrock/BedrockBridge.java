package com.siberanka.vibecore.bedrock;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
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

    /** Shows a two button form; the answer is 0 for the first button and 1 for the second. */
    boolean send(UUID player, ModalModel form, IntConsumer answered, Runnable closed);

    /** Shows a form of fields; the answers are in field order and are not yet checked. */
    boolean send(UUID player, CustomModel form, Consumer<List<Object>> answered, Runnable closed);

    void close(UUID player);
}
