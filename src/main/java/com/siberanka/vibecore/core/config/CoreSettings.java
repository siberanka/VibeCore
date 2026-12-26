package com.siberanka.vibecore.core.config;

import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.shop.ShopCurrency;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/** Immutable, validated core configuration. */
public record CoreSettings(
        int configVersion,
        String defaultLocale,
        Set<ModuleId> enabledModules,
        WorkerSettings workers,
        Set<String> allowedCommands,
        PackDelivery packDelivery,
        ShopSettings shop,
        int inputGraceMillis,
        boolean editorCommandEffects,
        BedrockSettings bedrock) {

    public static final int CURRENT_VERSION = 1;
    public static final int DEFAULT_INPUT_GRACE_MILLIS = 1500;

    public CoreSettings {
        Objects.requireNonNull(defaultLocale, "defaultLocale");
        Objects.requireNonNull(workers, "workers");
        enabledModules = enabledModules.isEmpty()
                ? Set.of() : Set.copyOf(EnumSet.copyOf(enabledModules));
        allowedCommands = Set.copyOf(allowedCommands);
        Objects.requireNonNull(shop, "shop");
        Objects.requireNonNull(bedrock, "bedrock");
    }

    public CoreSettings(int configVersion, String defaultLocale, Set<ModuleId> enabledModules,
                        WorkerSettings workers, Set<String> allowedCommands, PackDelivery packDelivery,
                        ShopSettings shop, int inputGraceMillis, boolean editorCommandEffects) {
        this(configVersion, defaultLocale, enabledModules, workers, allowedCommands, packDelivery, shop,
                inputGraceMillis, editorCommandEffects, BedrockSettings.DEFAULT);
    }

    /**
     * The Bedrock resource pack.
     *
     * @param copyToGeyser place the built pack in the folders of a Geyser plugin on this server
     * @param packApplied  auto, always or never: whether Bedrock players have the pack
     * @param itemBases    Java materials every pack item is mapped on for Geyser, besides those seen in files
     */
    public record BedrockSettings(boolean copyToGeyser, String packApplied, java.util.List<String> itemBases) {
        public static final BedrockSettings DEFAULT = new BedrockSettings(false, "auto", java.util.List.of("paper"));

        public BedrockSettings {
            itemBases = java.util.List.copyOf(itemBases);
        }
    }

    /**
     * How the built pack reaches players.
     *
     * @param url        HTTPS address that serves exactly the built packs/vibecore-java.zip, or empty
     * @param sendOnJoin offer the pack when a player joins
     * @param required   ask the client to treat the pack as required
     * @param kickOnDecline remove players who decline or cannot load the pack
     * @param host       optional embedded HTTP host that serves the built pack
     */
    public record PackDelivery(String url, boolean sendOnJoin, boolean required, boolean kickOnDecline,
                               PackHost host) {
        public static final PackDelivery OFF = new PackDelivery("", false, false, false, PackHost.OFF);

        public PackDelivery(String url, boolean sendOnJoin, boolean required, boolean kickOnDecline) {
            this(url, sendOnJoin, required, kickOnDecline, PackHost.OFF);
        }
    }

    /**
     * Embedded resource pack host.
     *
     * @param enabled           start the host
     * @param bind              local address to listen on
     * @param port              local port, 1024 to 65535
     * @param publicUrl         external base URL players reach, without path (empty while disabled)
     * @param requestsPerMinute requests allowed per client address and minute
     * @param maxConcurrent     requests served at the same time
     * @param timeoutSeconds    longest time one request may take
     */
    public record PackHost(boolean enabled, String bind, int port, String publicUrl, int requestsPerMinute,
                           int maxConcurrent, int timeoutSeconds) {
        public static final PackHost OFF = new PackHost(false, "0.0.0.0", 8163, "", 30, 8, 120);
    }

    /**
     * Shop settings.
     *
     * @param timezone zone whose midnight starts a new day or week for shop limits, or null for the server's system zone
     */
    public record ShopSettings(java.time.ZoneId timezone,
                               java.util.Map<String, ShopCurrency> currencies) {
        public ShopSettings {
            currencies = java.util.Map.copyOf(currencies);
        }

        public ShopSettings(java.time.ZoneId timezone) {
            this(timezone, java.util.Map.of());
        }

        public static final ShopSettings DEFAULT = new ShopSettings(null);

        public java.time.ZoneId zone() {
            return timezone != null ? timezone : java.time.ZoneId.systemDefault();
        }
    }

    /** Bounds for the background worker pool used by file, media and pack work. */
    public record WorkerSettings(int threads, int queueCapacity) {
    }
}
