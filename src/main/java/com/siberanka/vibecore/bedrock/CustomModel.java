package com.siberanka.vibecore.bedrock;

import java.util.List;

/**
 * A form of input fields, free of server and Bedrock types. Each field gives
 * one answer: a {@link Boolean}, a {@link Float} or a {@link String}.
 */
public record CustomModel(String title, List<Field> fields) {
    public static final int MAX_FIELDS = 16;
    public static final int MAX_INPUT = 256;

    public sealed interface Field {
    }

    public record Toggle(String text, boolean value) implements Field {
        public Toggle {
            text = FormText.cut(text, FormModel.MAX_BUTTON);
        }
    }

    public record Slider(String text, float min, float max, float step, float value) implements Field {
        public Slider {
            text = FormText.cut(text, FormModel.MAX_BUTTON);
        }
    }

    public record Input(String text, String placeholder, String value) implements Field {
        public Input {
            text = FormText.cut(text, FormModel.MAX_BUTTON);
            placeholder = FormText.cut(placeholder, FormModel.MAX_BUTTON);
            value = FormText.cut(value, MAX_INPUT);
        }
    }

    public CustomModel {
        title = FormText.cut(title, FormModel.MAX_TITLE);
        fields = fields.stream().limit(MAX_FIELDS).toList();
    }
}
