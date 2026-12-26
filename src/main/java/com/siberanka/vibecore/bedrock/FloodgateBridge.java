package com.siberanka.vibecore.bedrock;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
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
    record Names(String api, String form, String simpleForm, String builder, String formBuilder, String response,
                 String modalForm, String modalBuilder, String modalResponse, String customForm,
                 String customBuilder, String customResponse) {
        static final Names FLOODGATE = new Names("org.geysermc.floodgate.api.FloodgateApi",
                "org.geysermc.cumulus.form.Form", "org.geysermc.cumulus.form.SimpleForm",
                "org.geysermc.cumulus.form.SimpleForm$Builder", "org.geysermc.cumulus.form.util.FormBuilder",
                "org.geysermc.cumulus.response.SimpleFormResponse", "org.geysermc.cumulus.form.ModalForm",
                "org.geysermc.cumulus.form.ModalForm$Builder", "org.geysermc.cumulus.response.ModalFormResponse",
                "org.geysermc.cumulus.form.CustomForm", "org.geysermc.cumulus.form.CustomForm$Builder",
                "org.geysermc.cumulus.response.CustomFormResponse");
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
    private final Method modalBuilder;
    private final Method modalContent;
    private final Method modalFirst;
    private final Method modalSecond;
    private final Method modalClicked;
    private final Method customBuilder;
    private final Method toggle;
    private final Method slider;
    private final Method input;
    private final Method toggled;
    private final Method slid;
    private final Method typed;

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
        this.modalBuilder = Class.forName(names.modalForm(), true, loader).getMethod("builder");
        Class<?> modalType = Class.forName(names.modalBuilder(), true, loader);
        this.modalContent = modalType.getMethod("content", String.class);
        this.modalFirst = modalType.getMethod("button1", String.class);
        this.modalSecond = modalType.getMethod("button2", String.class);
        this.modalClicked = Class.forName(names.modalResponse(), true, loader).getMethod("clickedButtonId");
        this.customBuilder = Class.forName(names.customForm(), true, loader).getMethod("builder");
        Class<?> customType = Class.forName(names.customBuilder(), true, loader);
        this.toggle = customType.getMethod("toggle", String.class, boolean.class);
        this.slider = customType.getMethod("slider", String.class, float.class, float.class, float.class,
                float.class);
        this.input = customType.getMethod("input", String.class, String.class, String.class);
        Class<?> answers = Class.forName(names.customResponse(), true, loader);
        this.toggled = answers.getMethod("asToggle", int.class);
        this.slid = answers.getMethod("asSlider", int.class);
        this.typed = answers.getMethod("asInput", int.class);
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
        return deliver(player, pending, response -> answered.accept((int) call(clicked, response)), dismissed);
    }

    @Override
    public boolean send(UUID player, ModalModel form, IntConsumer answered, Runnable dismissed) {
        Object pending = call(modalBuilder, null);
        call(title, pending, form.title());
        call(modalContent, pending, form.content());
        call(modalFirst, pending, form.first());
        call(modalSecond, pending, form.second());
        return deliver(player, pending, response -> answered.accept((int) call(modalClicked, response)), dismissed);
    }

    @Override
    public boolean send(UUID player, CustomModel form, Consumer<List<Object>> answered, Runnable dismissed) {
        Object pending = call(customBuilder, null);
        call(title, pending, form.title());
        for (CustomModel.Field field : form.fields()) {
            switch (field) {
                case CustomModel.Toggle item -> call(toggle, pending, item.text(), item.value());
                case CustomModel.Slider item -> call(slider, pending, item.text(), item.min(), item.max(),
                        item.step(), item.value());
                case CustomModel.Input item -> call(input, pending, item.text(), item.placeholder(), item.value());
            }
        }
        return deliver(player, pending, response -> {
            List<Object> values = new ArrayList<>();
            for (int index = 0; index < form.fields().size(); index++) {
                Method reader = switch (form.fields().get(index)) {
                    case CustomModel.Toggle ignored -> toggled;
                    case CustomModel.Slider ignored -> slid;
                    case CustomModel.Input ignored -> typed;
                };
                values.add(call(reader, response, index));
            }
            answered.accept(values);
        }, dismissed);
    }

    private boolean deliver(UUID player, Object pending, Consumer<Object> answer, Runnable dismissed) {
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
