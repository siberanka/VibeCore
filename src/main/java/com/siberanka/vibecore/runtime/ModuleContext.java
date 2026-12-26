package com.siberanka.vibecore.runtime;

import com.siberanka.vibecore.admin.AdminPanel;
import com.siberanka.vibecore.shop.ShopCurrency;
import com.siberanka.vibecore.core.task.BoundedWorkers;
import com.siberanka.vibecore.core.task.TaskTracker;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.pack.GlyphIndex;
import com.siberanka.vibecore.world.PlayerWorld;
import java.nio.file.Path;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Services shared by the display modules. */
public record ModuleContext(JavaPlugin plugin, TaskTracker tasks, BoundedWorkers workers, Messages messages,
                            VariableService variables, ViewerText text, GlyphIndex glyphs,
                            AdminPanel panel, ChatInput chatInput,
                            java.util.function.Supplier<java.util.Map<String, ShopCurrency>> currencies,
                            com.siberanka.vibecore.bedrock.Bedrock bedrock,
                            java.util.function.Supplier<java.util.Optional<com.siberanka.vibecore.hud.HudModule>> hud,
                            com.siberanka.vibecore.admin.HubTheme theme) {

    /** The viewer's money, items, permissions and built-in data for logic chains. */
    public PlayerWorld world(Player viewer, java.util.Map<String, ShopCurrency> currencies) {
        Path ledger = plugin.getDataFolder().toPath().resolve("data").resolve("transactions.log");
        return new PlayerWorld(viewer, messages, plugin.getLogger(), ledger, panel::fact, currencies, variables.store());
    }
}
