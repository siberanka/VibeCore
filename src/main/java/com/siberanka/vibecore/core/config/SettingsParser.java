package com.siberanka.vibecore.core.config;

import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.shop.ShopCurrency;
import com.siberanka.vibecore.core.text.MessageCatalog;
import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.menu.CommandTemplate;
import com.siberanka.vibecore.pack.HostAddress;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Validates a complete configuration candidate. The parser has no side
 * effects; activation happens only after an accepted result.
 */
public final class SettingsParser {

    private static final Set<String> ROOT_KEYS = Set.of("config-version", "locale", "modules", "workers", "actions", "pack", "shop",
            "chat-input", "editor", "bedrock");
    private static final Set<String> WORKER_KEYS = Set.of("threads", "queue-capacity");

    private SettingsParser() {
    }

private static CoreSettings.PackHost packHost(MapReader host) {
    host.rejectUnknownKeys(Set.of("enabled", "bind", "port", "public-url", "requests-per-minute",
            "max-concurrent", "request-timeout-seconds"));
    CoreSettings.PackHost defaults = CoreSettings.PackHost.OFF;
    boolean enabled = host.bool("enabled", false);
    String bind = host.text("bind", defaults.bind(), 64).trim();
    if (!HostAddress.validBind(bind)) {
        host.report("bind", "format", "must be an IP address such as 0.0.0.0 or 127.0.0.1");
        bind = defaults.bind();
    }
    int port = host.integer("port", defaults.port(), 1024, 65535);
    String publicUrl = host.text("public-url", "", HostAddress.MAX_URL).trim();
    if (!publicUrl.isEmpty()) {
        Result<String> base = HostAddress.publicBase(publicUrl);
        if (base.isAccepted()) {
            publicUrl = base.orThrow();
        } else {
            base.problems().forEach(problem -> host.report("public-url", problem.code(), problem.detail()));
            publicUrl = "";
        }
    } else if (enabled) {
        host.report("public-url", "missing", "is required while the host is enabled, for example http://play.example.com:8163");
    }
    int rate = host.integer("requests-per-minute", defaults.requestsPerMinute(), 1, 6000);
    int concurrent = host.integer("max-concurrent", defaults.maxConcurrent(), 1, 64);
    int timeout = host.integer("request-timeout-seconds", defaults.timeoutSeconds(), 5, 3600);
    return new CoreSettings.PackHost(enabled, bind, port, publicUrl, rate, concurrent, timeout);
}

public static Result<CoreSettings> parse(Map<String, ?> document) {
        MapReader root = MapReader.root(document);
        root.rejectUnknownKeys(ROOT_KEYS);

        if (!root.has("config-version")) {
            root.report("config-version", "missing", "is required");
        }
        int version = root.integer("config-version", CoreSettings.CURRENT_VERSION, 1, Integer.MAX_VALUE);
        if (version > CoreSettings.CURRENT_VERSION) {
            root.report("config-version", "future-version",
                    "was written by a newer VibeCore (" + version + " > " + CoreSettings.CURRENT_VERSION + ")");
        }

        String locale = root.text("locale", MessageCatalog.FALLBACK_LOCALE, 16);
        if (!MessageCatalog.SUPPORTED_LOCALES.contains(locale)) {
            root.report("locale", "unsupported", "must be one of " + MessageCatalog.SUPPORTED_LOCALES);
            locale = MessageCatalog.FALLBACK_LOCALE;
        }

        MapReader modules = root.section("modules");
        modules.rejectUnknownKeys(Arrays.stream(ModuleId.values()).map(ModuleId::key)
                .collect(Collectors.toUnmodifiableSet()));
        EnumSet<ModuleId> enabled = EnumSet.noneOf(ModuleId.class);
        for (ModuleId id : ModuleId.values()) {
            if (modules.bool(id.key(), false)) {
                enabled.add(id);
            }
        }

        MapReader workers = root.section("workers");
        workers.rejectUnknownKeys(WORKER_KEYS);
        int threads = workers.integer("threads", 2, 1, 16);
        int queue = workers.integer("queue-capacity", 64, 1, 4096);

        MapReader actions = root.section("actions");
        actions.rejectUnknownKeys(Set.of("allowed-commands"));
        Set<String> allowedCommands = new TreeSet<>();
        Object rawCommands = document.get("actions") instanceof Map<?, ?> section ? section.get("allowed-commands") : null;
        if (rawCommands instanceof List<?> list) {
            for (Object entry : list) {
                String command = entry instanceof String text ? text.toLowerCase(Locale.ROOT) : null;
                if (command == null || !command.matches("[a-z0-9_.-]+(:[a-z0-9_.-]+)?") || command.length() > 64) {
                    actions.report("allowed-commands", "format", "entries must be command names such as give or eco");
                } else if (CommandTemplate.isForbidden(command)) {
                    actions.report("allowed-commands", "forbidden", "'" + command + "' can never run from a menu");
                } else {
                    allowedCommands.add(command);
                }
            }
        } else if (rawCommands != null) {
            actions.report("allowed-commands", "type", "expected a list of command names");
        }

        MapReader pack = root.section("pack");
        pack.rejectUnknownKeys(Set.of("url", "send-on-join", "required", "on-decline", "host"));
        String url = pack.text("url", "", 512).trim();
        if (!url.isEmpty() && !url.matches("https://\\S+")) {
            pack.report("url", "format", "must be an https:// address without spaces");
        }
        String onDecline = pack.text("on-decline", "keep", 16);
        if (!Set.of("keep", "kick").contains(onDecline)) {
            pack.report("on-decline", "format", "must be keep or kick");
        }
        CoreSettings.PackDelivery delivery = new CoreSettings.PackDelivery(url,
                pack.bool("send-on-join", false), pack.bool("required", false), onDecline.equals("kick"),
                packHost(pack.section("host")));

        MapReader shop = root.section("shop");
        shop.rejectUnknownKeys(Set.of("timezone", "currencies"));
        var currencies = ShopCurrency.parse(shop.section("currencies"));
        java.time.ZoneId zone = null;
        String timezone = shop.text("timezone", "system", 64).trim();
        if (!timezone.equalsIgnoreCase("system")) {
            try {
                zone = java.time.ZoneId.of(timezone);
            } catch (java.time.DateTimeException invalid) {
                shop.report("timezone", "format", "must be system or a zone such as Europe/Istanbul or UTC+03:00");
            }
        }

        MapReader chatInput = root.section("chat-input");
        chatInput.rejectUnknownKeys(Set.of("grace-millis"));
        int graceMillis = chatInput.integer("grace-millis", CoreSettings.DEFAULT_INPUT_GRACE_MILLIS, 0, 10_000);

        MapReader editor = root.section("editor");
        editor.rejectUnknownKeys(Set.of("allow-command-effects"));
        boolean commandEffects = editor.bool("allow-command-effects", false);

        MapReader bedrock = root.section("bedrock");
        bedrock.rejectUnknownKeys(Set.of("copy-to-geyser", "pack-applied", "item-bases"));
        boolean copyToGeyser = bedrock.bool("copy-to-geyser", false);
        String packApplied = bedrock.text("pack-applied", "auto", 16);
        if (!Set.of("auto", "always", "never").contains(packApplied)) {
            bedrock.report("pack-applied", "format", "must be auto, always or never");
        }
        List<String> itemBases = new java.util.ArrayList<>(CoreSettings.BedrockSettings.DEFAULT.itemBases());
        Object rawBases = document.get("bedrock") instanceof Map<?, ?> section ? section.get("item-bases") : null;
        if (rawBases instanceof List<?> list && list.size() <= 64 && list.stream()
                .allMatch(entry -> entry instanceof String text && text.matches("[a-z0-9_]{1,64}"))) {
            itemBases = list.stream().map(String.class::cast).toList();
        } else if (rawBases != null) {
            bedrock.report("item-bases", "format", "expected up to 64 material names such as paper");
        }

        if (root.hasProblems()) {
            return Result.rejected(root.problems());
        }
        return Result.accepted(new CoreSettings(version, locale, enabled,
                new CoreSettings.WorkerSettings(threads, queue), allowedCommands, delivery,
                new CoreSettings.ShopSettings(zone, currencies), graceMillis, commandEffects,
                new CoreSettings.BedrockSettings(copyToGeyser, packApplied, itemBases)));
    }
}
