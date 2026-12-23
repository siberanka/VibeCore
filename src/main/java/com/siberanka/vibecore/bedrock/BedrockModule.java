package com.siberanka.vibecore.bedrock;

import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.core.validation.Problem;
import java.util.List;
import java.util.Optional;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Connects to Floodgate, when it is installed. Floodgate stays optional: it is
 * only looked up by name while this module starts.
 */
public final class BedrockModule implements VibeModule {
    private static final String FLOODGATE = "floodgate";
    private final JavaPlugin plugin;
    private final Bedrock bedrock;

    public BedrockModule(JavaPlugin plugin, Bedrock bedrock) {
        this.plugin = plugin;
        this.bedrock = bedrock;
    }

    @Override
    public ModuleId id() {
        return ModuleId.BEDROCK;
    }

    @Override
    public boolean experimental() {
        return true;
    }

    @Override
    public Optional<String> unsupportedReason() {
        return plugin.getServer().getPluginManager().isPluginEnabled(FLOODGATE)
                ? Optional.empty() : Optional.of("Floodgate is not installed on this server");
    }

    @Override
    public void start() throws ReflectiveOperationException {
        Plugin floodgate = plugin.getServer().getPluginManager().getPlugin(FLOODGATE);
        bedrock.connect(FloodgateBridge.connect(floodgate.getClass().getClassLoader(),
                FloodgateBridge.Names.FLOODGATE));
    }

    @Override
    public void stop() {
        bedrock.connect(null);
    }

    @Override
    public List<Problem> reload() {
        return List.of();
    }
}
