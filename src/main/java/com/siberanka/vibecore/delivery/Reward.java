package com.siberanka.vibecore.delivery;

import java.util.Objects;

/**
 * One reward of a package. {@code type} is permission, badge, variable-add, variable-set, item, message,
 * sound or open; {@code target} is the permission node, badge, variable, material, text, sound or menu.
 *
 * @param value      what a variable is set to, otherwise null
 * @param amount     the variable increment or the item count
 * @param reversible whether {@code deliver refund} takes it back
 */
public record Reward(String type, String target, String value, double amount, boolean reversible) {

    public Reward {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(target, "target");
    }

    public boolean needsPermissionBackend() {
        return type.equals("permission") || type.equals("badge");
    }
}
