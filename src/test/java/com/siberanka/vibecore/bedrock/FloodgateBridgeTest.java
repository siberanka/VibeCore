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
        UUID closed;

        public static Api getInstance() {
            return INSTANCE;
        }

        public boolean isFloodgatePlayer(UUID player) {
            return PHONE.equals(player);
        }

        public boolean sendForm(UUID player, Form form) {
            sent = (Built) form;
            return true;
        }

        public boolean closeForm(UUID player) {
            closed = player;
            return true;
        }
    }

    private static final FloodgateBridge.Names STAND_INS = new FloodgateBridge.Names(Api.class.getName(),
            Form.class.getName(), SimpleForm.class.getName(), Builder.class.getName(), Base.class.getName(),
            Response.class.getName());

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
    void refusesToConnectToADifferentShapeAndCountsEveryoneAsJavaWithoutOne() {
        var wrong = new FloodgateBridge.Names(Api.class.getName(), Form.class.getName(), SimpleForm.class.getName(),
                Builder.class.getName(), Base.class.getName(), "missing.Response");
        assertThrows(ClassNotFoundException.class,
                () -> FloodgateBridge.connect(getClass().getClassLoader(), wrong));

        var bedrock = new Bedrock(Logger.getAnonymousLogger());
        assertFalse(bedrock.player(PHONE));
        assertFalse(bedrock.send(PHONE, new FormModel("", "", List.of()), index -> { }, () -> { }));
    }
}
