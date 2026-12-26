package com.siberanka.vibecore.delivery;

import java.util.List;
import java.util.UUID;

/**
 * The latest state of one package of one transaction.
 *
 * @param player  the name or UUID text the store sent
 * @param uuid    the player's id once known, or null
 * @param time    when this state was written, in epoch milliseconds
 * @param rewards the package as it was when queued (or given), or empty while the package is unknown
 * @param applied what a refund may take back: the reversible rewards that were really given
 * @param note    a short reason, such as why it waits
 */
public record DeliveryRecord(String tx, String pkg, State state, String player, UUID uuid, long time,
                             List<Reward> rewards, List<Reward> applied, String note) {

    /**
     * QUEUED waits for the player or a precondition. DELIVERING was written before the first reward; finding it
     * at start-up means the server stopped in between, and it becomes INTERRUPTED: never given again.
     */
    public enum State {
        QUEUED, DELIVERING, DELIVERED, INTERRUPTED, CANCELLED, REFUND_QUEUED, REFUNDED
    }

    public DeliveryRecord {
        rewards = rewards == null ? List.of() : List.copyOf(rewards);
        applied = applied == null ? List.of() : List.copyOf(applied);
        note = note == null ? "" : note;
    }

    public DeliveryRecord with(State next, List<Reward> given, String reason, long at) {
        return new DeliveryRecord(tx, pkg, next, player, uuid, at, rewards, given, reason);
    }

    public boolean forPlayer(UUID id, String name) {
        return uuid != null ? uuid.equals(id) : player.equalsIgnoreCase(name);
    }
}
