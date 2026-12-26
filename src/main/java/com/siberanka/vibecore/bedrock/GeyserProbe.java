package com.siberanka.vibecore.bedrock;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * What a Geyser plugin on this server can tell about resource packs, looked
 * up by name so Geyser stays optional. Everything returns empty when Geyser is
 * not here or looks different than expected.
 */
public final class GeyserProbe {
    private static final String API = "org.geysermc.geyser.api.GeyserApi";
    private static final String REGISTRIES = "org.geysermc.geyser.registry.Registries";

    private final Supplier<ClassLoader> geyser;

    /** @param geyser the class loader of the enabled Geyser plugin, or null when there is none */
    public GeyserProbe(Supplier<ClassLoader> geyser) {
        this.geyser = geyser;
    }

    public boolean present() {
        return geyser.get() != null;
    }

    /** Geyser's {@code packs} folder. */
    public Optional<Path> packDirectory() {
        ClassLoader loader = geyser.get();
        if (loader == null) {
            return Optional.empty();
        }
        try {
            Class<?> type = Class.forName(API, true, loader);
            Object api = type.getMethod("api").invoke(null);
            return Optional.ofNullable(api == null ? null : (Path) type.getMethod("packDirectory").invoke(api));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return Optional.empty();
        }
    }

    /** The version of the pack with this id that Geyser loaded and offers to clients. */
    public Optional<String> loadedVersion(UUID pack) {
        ClassLoader loader = geyser.get();
        if (loader == null) {
            return Optional.empty();
        }
        try {
            Object registry = Class.forName(REGISTRIES, true, loader).getField("RESOURCE_PACKS").get(null);
            Object packs = registry.getClass().getMethod("get").invoke(registry);
            Object holder = packs instanceof Map<?, ?> map ? map.get(pack) : null;
            if (holder == null) {
                return Optional.empty();
            }
            Object version = holder.getClass().getMethod("version").invoke(holder);
            Class<?> type = Class.forName("org.geysermc.geyser.api.pack.ResourcePackManifest$Version", true, loader);
            return Optional.of(type.getMethod("major").invoke(version) + "." + type.getMethod("minor").invoke(version)
                    + "." + type.getMethod("patch").invoke(version));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return Optional.empty();
        }
    }
}
