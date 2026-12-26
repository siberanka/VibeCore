package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.bedrock.CustomModel;
import com.siberanka.vibecore.bedrock.FormFlow;
import com.siberanka.vibecore.bedrock.FormModel;
import com.siberanka.vibecore.bedrock.FormText;
import com.siberanka.vibecore.bedrock.ModalModel;
import com.siberanka.vibecore.cursor.BedrockScreenLayout.Choice;
import com.siberanka.vibecore.cursor.ScreenDefinition.Element;
import com.siberanka.vibecore.cursor.ScreenDefinition.Entry;
import com.siberanka.vibecore.cursor.ScreenDefinition.Slider;
import com.siberanka.vibecore.cursor.ScreenDefinition.TextInput;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Operand;
import com.siberanka.vibecore.runtime.ModuleContext;
import com.siberanka.vibecore.variable.VariableValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/**
 * A cursor screen for a Bedrock player, as forms. Forms are a view only: a
 * choice leads to the same action chain as a cursor click, after the same
 * permission and condition checks.
 */
final class BedrockScreens {

    /** What the module does for a chosen widget. */
    interface Actions {
        boolean current(CursorSession session);

        boolean usable(CursorSession session);

        boolean test(CursorSession session, Condition condition);

        void use(CursorSession session, Element element, Entry row);

        void slide(CursorSession session, Slider slider, double value);

        void typed(CursorSession session, TextInput input, String text);

        void close(Player viewer);

        /** Ends the session without closing whatever form the player sees now. */
        void leave(CursorSession session);
    }

    private final ModuleContext context;
    private final Actions actions;
    private final FormFlow forms;

    BedrockScreens(ModuleContext context, Actions actions) {
        this.context = context;
        this.actions = actions;
        this.forms = new FormFlow(context.bedrock(), context.tasks()::runOnMain, System::nanoTime);
    }

    void forget(UUID player) {
        forms.forget(player);
    }

    void present(CursorSession session) {
        if (!actions.current(session) || !actions.usable(session)) {
            return;
        }
        Player viewer = session.viewer();
        Predicate<Condition> test = condition -> actions.test(session, condition);
        Element modal = session.openModal();
        String back = modal != null && ((ScreenDefinition.Modal) modal.widget()).dismissOutside()
                ? context.messages().template(viewer, "bedrock.back") : null;
        List<String[]> tabs = new ArrayList<>();
        for (ScreenDefinition.Tab tab : session.allowedTabs()) {
            tabs.add(new String[] {tab.id(), text(session,
                    session.render((tab.icon().isEmpty() ? "" : tab.icon() + " ") + tab.label()))});
        }
        var layout = BedrockScreenLayout.of(session.screen().layer(modal), tabs, session.activeTab(),
                view(session, test), back, modal != null);
        String title = FormText.readable(session.screen().id().path());
        UUID id = viewer.getUniqueId();
        boolean sent;
        if (layout.two()) {
            sent = forms.modal(id, new ModalModel(title, layout.content(), layout.labels().get(0),
                    layout.labels().get(1)), index -> chosen(session, layout.choices().get(index)),
                    () -> expired(session), () -> dismissed(session));
        } else {
            sent = forms.buttons(id, new FormModel(title, layout.content(), layout.labels()),
                    index -> {
                        if (index < Math.min(layout.choices().size(), FormModel.MAX_BUTTONS)) {
                            chosen(session, layout.choices().get(index));
                        } else {
                            actions.close(viewer);
                        }
                    }, () -> expired(session), () -> dismissed(session));
        }
        if (!sent) {
            context.messages().send(viewer, "bedrock.form-failed");
            actions.close(viewer);
        }
    }

    private void expired(CursorSession session) {
        if (actions.current(session)) {
            context.messages().send(session.viewer(), "bedrock.form-expired");
            actions.close(session.viewer());
        }
    }

    private void dismissed(CursorSession session) {
        if (actions.current(session)) {
            actions.close(session.viewer());
        }
    }

    private void chosen(CursorSession session, Choice choice) {
        if (!actions.current(session) || !actions.usable(session)) {
            return;
        }
        Predicate<Condition> test = condition -> actions.test(session, condition);
        long sent = context.bedrock().formsSent(session.viewer().getUniqueId());
        switch (choice) {
            case BedrockScreenLayout.Tab tab -> session.selectTab(tab.id());
            case BedrockScreenLayout.Back ignored -> session.modal(null, "true");
            case BedrockScreenLayout.Row row -> {
                if (session.active(row.list(), test) && test.test(row.entry().enabled())
                        && test.test(row.entry().visible())) {
                    actions.use(session, row.list(), row.entry());
                }
            }
            case BedrockScreenLayout.Use use -> {
                Element element = use.element();
                if (session.active(element, test)) {
                    switch (element.widget()) {
                        case Slider slider -> {
                            slider(session, element, slider);
                            return;
                        }
                        case TextInput input -> {
                            input(session, element, input);
                            return;
                        }
                        default -> actions.use(session, element, null);
                    }
                }
            }
        }
        again(session, sent);
    }

    /** Effects such as opening another screen run on the next tick and replace or end this session. */
    private void again(CursorSession session, long sent) {
        context.tasks().runLater(() -> {
            if (!actions.current(session)) {
                return;
            }
            if (context.bedrock().formsSent(session.viewer().getUniqueId()) != sent) {
                // the action opened a menu or the hub as a form: end the screen and leave that form open
                actions.leave(session);
            } else {
                present(session);
            }
        }, 2);
    }

    private void slider(CursorSession session, Element element, Slider slider) {
        Player viewer = session.viewer();
        double value = session.value(new Operand.Variable(slider.variable()))
                .filter(VariableValue.NumberValue.class::isInstance)
                .map(number -> ((VariableValue.NumberValue) number).value()).orElse(slider.range().min());
        var range = slider.range();
        var field = new CustomModel.Slider(label(session, element), (float) range.min(), (float) range.max(),
                (float) slider.step(), (float) Math.max(range.min(), Math.min(range.max(), value)));
        custom(session, element, field, answer -> {
            if (answer instanceof Float chosen && Float.isFinite(chosen)) {
                actions.slide(session, slider, range.at((chosen - range.min()) / (range.max() - range.min()),
                        slider.step()));
            }
        }, viewer);
    }

    private void input(CursorSession session, Element element, TextInput input) {
        Player viewer = session.viewer();
        var field = new CustomModel.Input(text(session, session.render(input.prompt())), "", "");
        custom(session, element, field, answer -> {
            if (answer instanceof String typed) {
                actions.typed(session, input, typed);
            }
        }, viewer);
    }

    private void custom(CursorSession session, Element element, CustomModel.Field field,
                        java.util.function.Consumer<Object> answered, Player viewer) {
        boolean sent = forms.custom(viewer.getUniqueId(),
                new CustomModel(FormText.readable(session.screen().id().path()), List.of(field)), values -> {
                    if (actions.current(session) && actions.usable(session)
                            && session.active(element, condition -> actions.test(session, condition))) {
                        long before = context.bedrock().formsSent(viewer.getUniqueId());
                        answered.accept(values.getFirst());
                        again(session, before);
                    }
                }, () -> expired(session), () -> {
                    if (actions.current(session)) {
                        present(session);
                    }
                });
        if (!sent) {
            context.messages().send(viewer, "bedrock.form-failed");
            actions.close(viewer);
        }
    }

    private String text(CursorSession session, Component component) {
        return FormText.of(component, point -> !context.bedrock().lacksGlyphs(session.viewer().getUniqueId())
                && context.glyphs().isGlyph(point));
    }

    /** A widget as one line of text. */
    private String label(CursorSession session, Element element) {
        return switch (element.widget()) {
            case Slider slider -> {
                var value = session.value(new Operand.Variable(slider.variable()))
                        .map(VariableValue::canonical).orElse("?");
                String caption = slider.text().isEmpty() ? FormText.readable(element.key())
                        : text(session, session.render(slider.text().replace("{percent}",
                                percent(session, new Operand.Variable(slider.variable()), slider.range()))));
                yield caption + ": " + value;
            }
            case ScreenDefinition.Progress progress -> {
                String percent = percent(session, progress.value(), progress.range());
                yield progress.text().isEmpty() ? FormText.readable(element.key()) + ": " + percent
                        : text(session, session.render(progress.text().replace("{percent}", percent)));
            }
            default -> text(session, session.widgetText(element.widget(), false));
        };
    }

    private static String percent(CursorSession session, Operand operand, WidgetMath.Range range) {
        double fraction = session.value(operand).orElse(null) instanceof VariableValue.NumberValue number
                ? range.fraction(number.value()) : 0;
        return String.format(Locale.ROOT, "%d%%", Math.round(fraction * 100));
    }

    private BedrockScreenLayout.View view(CursorSession session, Predicate<Condition> test) {
        return new BedrockScreenLayout.View() {
            @Override
            public boolean shown(Element element) {
                return session.onTab(element) && test.test(element.visible());
            }

            @Override
            public boolean enabled(Element element) {
                return test.test(element.enabled());
            }

            @Override
            public String text(Element element) {
                return label(session, element);
            }

            @Override
            public List<Entry> rows(Element list) {
                return session.visibleEntries((ScreenDefinition.ScrollList) list.widget(), test);
            }

            @Override
            public boolean enabled(Entry row) {
                return test.test(row.enabled());
            }

            @Override
            public String text(Entry row) {
                return BedrockScreens.this.text(session, session.render(row.button().text()));
            }
        };
    }
}
