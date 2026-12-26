package com.siberanka.vibecore.hud;

import java.util.List;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

/**
 * HUD elements as one line of plain text, for a client that cannot run the
 * pack's shader. Bars become a row of coloured marks after the element name.
 */
public final class BedrockHudText {
    private static final String MARK = "|";

    private BedrockHudText() {
    }

    /**
     * @param filled cells filled, from 0 to {@code segments}
     */
    public static Component bar(String name, int filled, int segments, boolean reverse, TextColor fill) {
        int full = Math.max(0, Math.min(segments, filled));
        Component on = Component.text(MARK.repeat(full), fill);
        Component off = Component.text(MARK.repeat(segments - full), NamedTextColor.DARK_GRAY);
        return Component.textOfChildren(Component.text(name + " ", NamedTextColor.GRAY), reverse ? off : on,
                reverse ? on : off);
    }

    /** The parts side by side; empty when there are none. */
    public static Optional<Component> line(List<Component> parts) {
        return parts.isEmpty() ? Optional.empty()
                : Optional.of(Component.join(JoinConfiguration.separator(Component.text("  ")), parts));
    }
}
