package com.siberanka.vibecore.bedrock;

import java.util.List;

/**
 * A button form, free of server and Bedrock types. Text is cut to sizes a
 * form can carry.
 */
public record FormModel(String title, String content, List<String> buttons) {
    public static final int MAX_TITLE = 64;
    public static final int MAX_CONTENT = 2048;
    public static final int MAX_BUTTON = 128;
    public static final int MAX_BUTTONS = 64;

    public FormModel {
        title = FormText.cut(title, MAX_TITLE);
        content = FormText.cut(content, MAX_CONTENT);
        buttons = buttons.stream().limit(MAX_BUTTONS).map(button -> FormText.cut(button, MAX_BUTTON)).toList();
    }
}
