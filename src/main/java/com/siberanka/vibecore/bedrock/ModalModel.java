package com.siberanka.vibecore.bedrock;

/** A form with exactly two buttons, free of server and Bedrock types. */
public record ModalModel(String title, String content, String first, String second) {
    public ModalModel {
        title = FormText.cut(title, FormModel.MAX_TITLE);
        content = FormText.cut(content, FormModel.MAX_CONTENT);
        first = FormText.cut(first, FormModel.MAX_BUTTON);
        second = FormText.cut(second, FormModel.MAX_BUTTON);
    }
}
