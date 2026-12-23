package com.siberanka.vibecore.bedrock;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Floodgate and its form library through reflection, so VibeCore neither
 * ships nor compiles against them. Every method is looked up once, on the
 * public interfaces, when the bridge is connected.
 */
final class FloodgateBridge implements BedrockBridge {

    /** The class names used; tests supply their own stand-ins. */
    record Names(String api, String form, String simpleForm, String builder, String formBuilder, String response) {
        static final Names FLOODGATE = new Names("org.geysermc.floodgate.api.FloodgateApi",
                "org.geysermc.cumulus.form.Form", "org.geysermc.cumulus.form.SimpleForm",
                "org.geysermc.cumulus.form.SimpleForm$Builder", "org.geysermc.cumulus.form.util.FormBuilder",
                "org.geysermc.cumulus.response.SimpleFormResponse");
    }

    private final Object api;
    private final Method isPlayer;
    private final Method sendForm;
    private final Method closeForm;
    private final Method builder;
    private final Method title;
    private final Method content;
    private final Method button;
    private final Method valid;
    private final Method closed;
    private final Method build;
    private final Method clicked;

    private FloodgateBridge(ClassLoader loader, Names names) throws ReflectiveOperationException {
        Class<?> apiType = Class.forName(names.api(), true, loader);
        Class<?> formType = Class.forName(names.form(), true, loader);
        Class<?> simpleType = Class.forName(names.simpleForm(), true, loader);
        Class<?> builderType = Class.forName(names.builder(), true, loader);
        Class<?> baseType = Class.forName(names.formBuilder(), true, loader);
        this.api = apiType.getMethod("getInstance").invoke(null);
        if (api == null) {
            throw new IllegalStateException("Floodgate has no API instance");
        }
        this.isPlayer = apiType.getMethod("isFloodgatePlayer", UUID.class);
        this.sendForm = apiType.getMethod("sendForm", UUID.class, formType);
        this.closeForm = apiType.getMethod("closeForm", UUID.class);
        this.builder = simpleType.getMethod("builder");
        this.title = baseType.getMethod("title", String.class);
        this.content = builderType.getMethod("content", String.class);
        this.button = builderType.getMethod("button", String.class);
        this.valid = baseType.getMethod("validResultHandler", Consumer.class);
        this.closed = baseType.getMethod("closedOrInvalidResultHandler", Runnable.class);
        this.build = baseType.getMethod("build");
        this.clicked = Class.forName(names.response(), true, loader).getMethod("clickedButtonId");
    }

    static FloodgateBridge connect(ClassLoader loader, Names names) throws ReflectiveOperationException {
        return new FloodgateBridge(loader, names);
    }

    @Override
    public boolean isBedrock(UUID player) {
        return (boolean) call(isPlayer, api, player);
    }

    @Override
    public boolean send(UUID player, FormModel form, IntConsumer answered, Runnable dismissed) {
        Object pending = call(builder, null);
        call(title, pending, form.title());
        call(content, pending, form.content());
        form.buttons().forEach(text -> call(button, pending, text));
        Consumer<Object> answer = response -> answered.accept((int) call(clicked, response));
        call(valid, pending, answer);
        call(closed, pending, dismissed);
        return (boolean) call(sendForm, api, player, call(build, pending));
    }

    @Override
    public void close(UUID player) {
        call(closeForm, api, player);
    }

    private static Object call(Method method, Object target, Object... arguments) {
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException failure) {
            throw new IllegalStateException("Floodgate " + method.getName() + " failed", failure.getCause());
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Floodgate " + method.getName() + " is not accessible", failure);
        }
    }
}
