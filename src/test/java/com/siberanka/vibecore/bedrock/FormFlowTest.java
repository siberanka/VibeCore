package com.siberanka.vibecore.bedrock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class FormFlowTest {

    private static final class Fake implements BedrockBridge {
        final List<IntConsumer> answers = new ArrayList<>();
        boolean deliver = true;

        @Override
        public boolean isBedrock(UUID player) {
            return true;
        }

        @Override
        public boolean send(UUID player, FormModel form, IntConsumer answered, Runnable closed) {
            answers.add(answered);
            return deliver;
        }

        @Override
        public boolean send(UUID player, ModalModel form, IntConsumer answered, Runnable closed) {
            answers.add(answered);
            return deliver;
        }

        @Override
        public boolean send(UUID player, CustomModel form, Consumer<List<Object>> answered, Runnable closed) {
            return deliver;
        }

        @Override
        public void close(UUID player) {
        }
    }

    private final UUID player = new UUID(0, 1);
    private final Fake bridge = new Fake();
    private final AtomicLong clock = new AtomicLong();
    private final List<Object> seen = new ArrayList<>();
    private final Bedrock bedrock = new Bedrock(Logger.getAnonymousLogger());
    private final FormFlow flow = new FormFlow(bedrock, Runnable::run, clock::get);
    private final FormModel form = new FormModel("", "", List.of("a"));

    private boolean send() {
        bedrock.connect(bridge);
        return flow.buttons(player, form, seen::add, () -> seen.add("expired"), () -> seen.add("closed"));
    }

    @Test
    void onlyTheFirstAnswerToTheLatestFormCounts() {
        assertTrue(send());
        assertTrue(send());
        bridge.answers.get(0).accept(0);
        bridge.answers.get(1).accept(0);
        bridge.answers.get(1).accept(0);
        assertEquals(List.of(0), seen);
        assertEquals(2, bedrock.formsSent(player));
    }

    @Test
    void lateImpossibleAndForgottenAnswersRunNothing() {
        send();
        clock.set(FormFlow.LIFETIME_NANOS + 1);
        bridge.answers.get(0).accept(0);
        assertEquals(List.of("expired"), seen);

        seen.clear();
        flow.modal(player, new ModalModel("", "", "a", "b"), seen::add, () -> seen.add("expired"), () -> { });
        bridge.answers.get(1).accept(7);
        assertEquals(List.of("expired"), seen);

        seen.clear();
        send();
        flow.forget(player);
        bridge.answers.get(2).accept(0);
        assertEquals(List.of(), seen);

        bridge.deliver = false;
        assertFalse(send());
    }

    @Test
    void aBedrockPlayerHasCharactersOnlyWhileThePackIsApplied() {
        assertFalse(bedrock.lacksGlyphs(player));
        bedrock.connect(bridge);
        assertTrue(bedrock.lacksGlyphs(player));
        bedrock.packApplied(() -> true);
        assertFalse(bedrock.lacksGlyphs(player));
    }
}
