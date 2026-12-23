package com.siberanka.vibecore.admin;

import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.validation.Problem;
import java.util.List;
import java.util.function.BiFunction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;

/** Shared vocabulary for panel state in MiniMessage and conditions. */
public final class PanelTags {
    private static final List<String> TAGS = List.of("module", "module-reason", "setting", "panel-label");
    private static final List<String> LABELS = List.of("title", "modules", "catalog", "pack-settings",
            "join", "required", "host", "reload", "pack-build", "pack-send-all", "diagnostics", "close", "en", "tr");

    private PanelTags() {
    }

    public static boolean known(String type, String value) {
        return switch (type) {
            case "module", "module-reason" -> ModuleId.fromKey(value).isPresent();
            case "setting" -> AdminAction.SETTINGS.contains(value);
            case "panel-label" -> LABELS.contains(value);
            default -> false;
        };
    }

    private static TagResolver resolver(BiFunction<String, String, Component> render) {
        TagResolver.Builder builder = TagResolver.builder();
        for (String tag : TAGS) {
            builder.tag(tag, (args, ignored) -> {
                String name = args.hasNext() ? args.pop().value() : "";
                return Tag.selfClosingInserting(render.apply(tag, args.hasNext() ? "" : name));
            });
        }
        return builder.build();
    }

    public static void validate(String path, String text, List<Problem> problems) {
        if (text.indexOf('\u00a7') >= 0) {
            problems.add(new Problem(path, "format", "use MiniMessage tags instead of the legacy colour sign"));
            return;
        }
        MiniMessage.miniMessage().deserialize(text, resolver((tag, value) -> {
            if (!known(tag, value)) {
                Problem problem = new Problem(path, "unknown-value", "invalid argument for <" + tag + ">");
                if (!problems.contains(problem)) {
                    problems.add(problem);
                }
            }
            return Component.empty();
        }));
    }

    public static TagResolver render(AdminPanel panel, Player viewer) {
        return TagResolver.builder().resolver(resolver((tag, value) -> {
            if (!known(tag, value)) {
                return Component.empty();
            }
            return switch (tag) {
                case "module" -> panel.moduleText(ModuleId.fromKey(value).orElseThrow());
                case "module-reason" -> panel.moduleReason(ModuleId.fromKey(value).orElseThrow());
                case "setting" -> panel.settingText(value);
                default -> panel.label(value);
            };
        })).tag("panel-diagnostics", (args, ignored) -> Tag.selfClosingInserting(panel.diagnostics(viewer))).build();
    }
}
