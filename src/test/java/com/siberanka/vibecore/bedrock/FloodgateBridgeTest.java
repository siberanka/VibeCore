package com.siberanka.vibecore.bedrock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

/** The reflective bridge against stand-ins with the shape of the Floodgate and form interfaces. */
public class FloodgateBridgeTest {

    private static final UUID PHONE = new UUID(0, 42);

    public interface Form {
    }

    public interface Response {
        int clickedButtonId();
    }

    public interface Base {
        Base title(String title);

        Base validResultHandler(Consumer<Response> handler);

        Base closedOrInvalidResultHandler(Runnable handler);

        Form build();
    }

    public interface Builder extends Base {
        Builder content(String content);

        Builder button(String text);
    }

    public interface ModalBuilder extends Base {
        ModalBuilder content(String content);

        ModalBuilder button1(String text);

        ModalBuilder button2(String text);
    }

    public interface CustomBuilder extends Base {
        CustomBuilder toggle(String text, boolean value);

        CustomBuilder slider(String text, float min, float max, float step, float value);

        CustomBuilder input(String text, String placeholder, String value);
    }

    public interface Answers {
        boolean asToggle(int index);

        float asSlider(int index);

        String asInput(int index);
    }

    public static final class Modal implements Form, ModalBuilder {
        final List<String> parts = new ArrayList<>();
        Consumer<Response> valid;

        @Override
        public Modal title(String text) {
            parts.add(text);
            return this;
        }

        @Override
        public Modal content(String text) {
            parts.add(text);
            return this;
        }

        @Override
        public Modal button1(String text) {
            parts.add(text);
            return this;
        }

        @Override
        public Modal button2(String text) {
            parts.add(text);
            return this;
        }

        @Override
        public Modal validResultHandler(Consumer<Response> handler) {
            valid = handler;
            return this;
        }

        @Override
        public Modal closedOrInvalidResultHandler(Runnable handler) {
            return this;
        }

        @Override
        public Form build() {
            return this;
        }
    }

    public static final class Custom implements Form, CustomBuilder {
        final List<String> fields = new ArrayList<>();
        Consumer<Answers> valid;

        @Override
        public Custom title(String text) {
            return this;
        }

        @Override
        public Custom toggle(String text, boolean value) {
            fields.add("toggle " + text + " " + value);
            return this;
        }

        @Override
        public Custom slider(String text, float min, float max, float step, float value) {
            fields.add("slider " + text + " " + min + " " + max + " " + step + " " + value);
            return this;
        }

        @Override
        public Custom input(String text, String placeholder, String value) {
            fields.add("input " + text);
            return this;
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public Custom validResultHandler(Consumer handler) {
            valid = handler;
            return this;
        }

        @Override
        public Custom closedOrInvalidResultHandler(Runnable handler) {
            return this;
        }

        @Override
        public Form build() {
            return this;
        }
    }

    public interface ModalForm {
        static ModalBuilder builder() {
            return new Modal();
        }
    }

    public interface CustomForm {
        static CustomBuilder builder() {
            return new Custom();
        }
    }

    public static final class Built implements Form, Builder {
        final List<String> buttons = new ArrayList<>();
        String title;
        String content;
        Consumer<Response> valid;
        Runnable closed;

        @Override
        public Built title(String text) {
            title = text;
            return this;
        }

        @Override
        public Built content(String text) {
            content = text;
            return this;
        }

        @Override
        public Built button(String text) {
            buttons.add(text);
            return this;
        }

        @Override
        public Built validResultHandler(Consumer<Response> handler) {
            valid = handler;
            return this;
        }

        @Override
        public Built closedOrInvalidResultHandler(Runnable handler) {
            closed = handler;
            return this;
        }

        @Override
        public Form build() {
            return this;
        }
    }

    public interface SimpleForm {
        static Builder builder() {
            return new Built();
        }
    }

    public static final class Api {
        static final Api INSTANCE = new Api();
        Built sent;
        Form last;
        UUID closed;

        public static Api getInstance() {
            return INSTANCE;
        }

        public boolean isFloodgatePlayer(UUID player) {
            return PHONE.equals(player);
        }

        public boolean sendForm(UUID player, Form form) {
            if (form instanceof Built built) {
                sent = built;
            }
            last = form;
            return true;
        }

        public boolean closeForm(UUID player) {
            closed = player;
            return true;
        }
    }

    private static final FloodgateBridge.Names STAND_INS = new FloodgateBridge.Names(Api.class.getName(),
            Form.class.getName(), SimpleForm.class.getName(), Builder.class.getName(), Base.class.getName(),
            Response.class.getName(), ModalForm.class.getName(), ModalBuilder.class.getName(),
            Response.class.getName(), CustomForm.class.getName(), CustomBuilder.class.getName(),
            Answers.class.getName());

    @Test
    void asksForPlayersAndCarriesAFormAndItsAnswers() throws Exception {
        var bridge = FloodgateBridge.connect(getClass().getClassLoader(), STAND_INS);
        assertTrue(bridge.isBedrock(PHONE));
        assertFalse(bridge.isBedrock(UUID.randomUUID()));

        List<Object> seen = new ArrayList<>();
        assertTrue(bridge.send(PHONE, new FormModel("Shop", "Pick one", List.of("Buy", "Sell")),
                seen::add, () -> seen.add("closed")));
        Built form = Api.INSTANCE.sent;
        assertEquals("Shop", form.title);
        assertEquals("Pick one", form.content);
        assertEquals(List.of("Buy", "Sell"), form.buttons);
        form.valid.accept(() -> 1);
        form.closed.run();
        assertEquals(List.of(1, "closed"), seen);
        bridge.close(PHONE);
        assertEquals(PHONE, Api.INSTANCE.closed);
    }

    @Test
    @SuppressWarnings("unchecked")
    void carriesModalAndCustomForms() throws Exception {
        var bridge = FloodgateBridge.connect(getClass().getClassLoader(), STAND_INS);
        List<Object> seen = new ArrayList<>();
        assertTrue(bridge.send(PHONE, new ModalModel("Sure?", "/reset", "Yes", "No"), seen::add, () -> { }));
        Modal modal = (Modal) Api.INSTANCE.last;
        assertEquals(List.of("Sure?", "/reset", "Yes", "No"), modal.parts);
        modal.valid.accept(() -> 1);

        assertTrue(bridge.send(PHONE, new CustomModel("Set", List.of(new CustomModel.Toggle("On", true),
                new CustomModel.Slider("Volume", 0, 10, 1, 5), new CustomModel.Input("Name", "", ""))),
                (Consumer<List<Object>>) seen::add, () -> { }));
        Custom custom = (Custom) Api.INSTANCE.last;
        assertEquals(List.of("toggle On true", "slider Volume 0.0 10.0 1.0 5.0", "input Name"), custom.fields);
        ((Consumer<Answers>) (Consumer<?>) custom.valid).accept(new Answers() {
            @Override
            public boolean asToggle(int index) {
                return index == 0;
            }

            @Override
            public float asSlider(int index) {
                return index;
            }

            @Override
            public String asInput(int index) {
                return "typed " + index;
            }
        });
        assertEquals(List.of(1, List.of(true, 1.0f, "typed 2")), seen);
    }

    @Test
    void refusesToConnectToADifferentShapeAndCountsEveryoneAsJavaWithoutOne() {
        var wrong = new FloodgateBridge.Names(Api.class.getName(), Form.class.getName(), SimpleForm.class.getName(),
                Builder.class.getName(), Base.class.getName(), "missing.Response", ModalForm.class.getName(),
                ModalBuilder.class.getName(), Response.class.getName(), CustomForm.class.getName(),
                CustomBuilder.class.getName(), Answers.class.getName());
        assertThrows(ClassNotFoundException.class,
                () -> FloodgateBridge.connect(getClass().getClassLoader(), wrong));

        var bedrock = new Bedrock(Logger.getAnonymousLogger());
        assertFalse(bedrock.player(PHONE));
        assertFalse(bedrock.send(PHONE, new FormModel("", "", List.of()), index -> { }, () -> { }));
    }
}
