package com.siberanka.vibecore.admin;

import com.siberanka.vibecore.bedrock.Bedrock;
import com.siberanka.vibecore.bedrock.CustomModel;
import com.siberanka.vibecore.bedrock.FormFlow;
import com.siberanka.vibecore.bedrock.FormModel;
import com.siberanka.vibecore.bedrock.FormText;
import com.siberanka.vibecore.bedrock.ModalModel;
import com.siberanka.vibecore.core.text.Messages;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * The admin hub as forms for a Bedrock player. It shows what
 * {@link HubModel} builds for the chest and hands a chosen action back to the
 * hub, which checks the permission again.
 */
final class BedrockHubForms {

    private final Messages messages;
    private final FormFlow forms;

    BedrockHubForms(Plugin plugin, Bedrock bedrock, Messages messages) {
        this.messages = messages;
        this.forms = new FormFlow(bedrock, work -> plugin.getServer().getScheduler().runTask(plugin, work),
                System::nanoTime);
    }

    void forget(UUID player) {
        forms.forget(player);
    }

    /** @param act runs the chosen action of {@code page} */
    void show(Player viewer, HubModel.Page page, List<HubModel.Button> buttons,
              BiConsumer<HubModel.Page, HubModel.Action> act) {
        String locale = messages.localeOf(viewer);
        String title = FormText.of(messages.render(locale,
                "hub.title." + page.section().name().toLowerCase(Locale.ROOT), "name", page.argument()));
        java.util.function.Function<HubModel.Label, String> text = label -> label.key() == null
                ? label.arguments().getFirst()
                : FormText.of(messages.render(locale, label.key(), label.arguments().toArray(String[]::new)));
        UUID id = viewer.getUniqueId();
        boolean sent;
        if (page.section() == HubModel.Section.CONFIRM) {
            HubModel.Button yes = buttons.stream().filter(button -> button.slot() == 20).findFirst().orElseThrow();
            HubModel.Button no = buttons.stream().filter(button -> button.slot() == 24).findFirst().orElseThrow();
            sent = forms.modal(id, new ModalModel(title, "/" + page.argument(), text.apply(yes.name()),
                            text.apply(no.name())),
                    index -> act.accept(page, (index == 0 ? yes : no).left()), () -> expired(viewer), () -> { });
        } else {
            var layout = BedrockHubLayout.of(buttons, page.section() == HubModel.Section.HOME, text);
            List<String> labels = layout.entries().stream().map(BedrockHubLayout.Entry::label).toList();
            sent = forms.buttons(id, new FormModel(title, layout.content(), labels), index -> {
                if (index < Math.min(layout.entries().size(), FormModel.MAX_BUTTONS)) {
                    chosen(viewer, page, buttons, layout.entries().get(index), act);
                }
            }, () -> expired(viewer), () -> { });
        }
        if (!sent) {
            messages.send(viewer, "bedrock.form-failed");
        }
    }

    /** Bedrock has one kind of click, so a button with several actions asks which is meant. */
    private void chosen(Player viewer, HubModel.Page page, List<HubModel.Button> buttons,
                        BedrockHubLayout.Entry entry, BiConsumer<HubModel.Page, HubModel.Action> act) {
        if (entry.clicks().size() == 1) {
            act.accept(page, entry.clicks().getFirst().action());
            return;
        }
        List<String> labels = new ArrayList<>(entry.clicks().stream()
                .map(click -> messages.template(viewer, "bedrock.click." + click.key())).toList());
        labels.add(messages.template(viewer, "bedrock.back"));
        forms.buttons(viewer.getUniqueId(), new FormModel(entry.label(), entry.detail(), labels), index -> {
            if (index < entry.clicks().size()) {
                act.accept(page, entry.clicks().get(index).action());
            } else {
                show(viewer, page, buttons, act);
            }
        }, () -> expired(viewer), () -> { });
    }

    /** One line of input, asked in a form instead of chat. */
    void ask(Player viewer, String title, String prompt, java.util.function.Consumer<String> answered,
             Runnable dismissed) {
        forms.custom(viewer.getUniqueId(), new CustomModel(title,
                        List.of(new CustomModel.Input(prompt, "", ""))),
                values -> {
                    if (values.getFirst() instanceof String text) {
                        answered.accept(text);
                    }
                }, () -> expired(viewer), dismissed);
    }

    private void expired(Player viewer) {
        if (viewer.isOnline()) {
            messages.send(viewer, "bedrock.form-expired");
        }
    }
}
