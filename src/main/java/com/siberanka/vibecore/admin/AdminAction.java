package com.siberanka.vibecore.admin;

import com.siberanka.vibecore.core.config.CoreSettings;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.validation.Result;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

public enum AdminAction {
    MODULE_ENABLE("module", "vibecore.admin.modules"),
    MODULE_DISABLE("module", "vibecore.admin.modules"),
    MODULE_TOGGLE("module", "vibecore.admin.modules"),
    RELOAD("", "vibecore.admin.reload"),
    PACK_BUILD("", "vibecore.pack.build"),
    PACK_SEND_ALL("", "vibecore.pack.send", "vibecore.pack.send.all"),
    SETTING_TOGGLE("setting", "vibecore.admin.settings"),
    LOCALE("value", "vibecore.admin.settings"),
    DIAGNOSTICS("", "vibecore.admin.diagnostics");

    public static final String PANEL = "vibecore.admin.panel";
    public static final List<String> SETTINGS = List.of("pack.send-on-join", "pack.required", "pack.host.enabled");
    public static final List<String> LOCALES = List.of("en", "tr");

    private final String argument;
    private final List<String> permissions;

    AdminAction(String argument, String... permissions) {
        this.argument = argument;
        this.permissions = List.of(permissions);
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public boolean allowed(Predicate<String> has) {
        return has.test(PANEL) && permissions.stream().allMatch(has);
    }

    public static boolean manageable(ModuleId module) {
        return module != ModuleId.EDITOR && module != ModuleId.BEDROCK;
    }

    public static boolean setting(CoreSettings settings, String key) {
        var pack = settings.packDelivery();
        return switch (key) {
            case "pack.send-on-join" -> pack.sendOnJoin();
            case "pack.required" -> pack.required();
            case "pack.host.enabled" -> pack.host().enabled();
            default -> throw new IllegalArgumentException("Unknown setting");
        };
    }

    public record Request(AdminAction action, String value) {
    }

    public static Result<Request> parse(String path, Map<String, String> args) {
        String key = args.get("action");
        AdminAction action = Arrays.stream(values()).filter(candidate -> candidate.key().equals(key))
                .findFirst().orElse(null);
        if (action == null) {
            return Result.rejected(path + ".action", "unknown-action", "expected a supported admin action");
        }
        if (args.keySet().stream().anyMatch(field -> !field.equals("action") && !field.equals(action.argument))) {
            return Result.rejected(path, "unknown-key", "unexpected admin argument");
        }
        String value = args.getOrDefault(action.argument, "");
        boolean valid = switch (action) {
            case MODULE_ENABLE, MODULE_DISABLE, MODULE_TOGGLE -> ModuleId.fromKey(value)
                    .filter(AdminAction::manageable).isPresent();
            case SETTING_TOGGLE -> SETTINGS.contains(value);
            case LOCALE -> LOCALES.contains(value);
            default -> value.isEmpty();
        };
        return valid ? Result.accepted(new Request(action, value))
                : Result.rejected(path + "." + action.argument, "unknown-value", "expected a supported admin value");
    }
}
