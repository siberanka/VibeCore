package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.cursor.ScreenDefinition.Button;
import com.siberanka.vibecore.cursor.ScreenDefinition.Element;
import com.siberanka.vibecore.cursor.ScreenDefinition.Entry;
import com.siberanka.vibecore.cursor.ScreenDefinition.Label;
import com.siberanka.vibecore.cursor.ScreenDefinition.Modal;
import com.siberanka.vibecore.cursor.ScreenDefinition.Progress;
import com.siberanka.vibecore.cursor.ScreenDefinition.ScrollList;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns the current layer of a cursor screen into the parts of a button form:
 * text above, and one choice for everything that can be used. It knows no
 * server types; what is shown and how it reads comes from {@link View}.
 */
final class BedrockScreenLayout {

    interface View {
        /** Visible to the viewer and on the open tab. */
        boolean shown(Element element);

        boolean enabled(Element element);

        /** The widget as text, in the colours codes a form shows. */
        String text(Element element);

        List<Entry> rows(Element list);

        boolean enabled(Entry row);

        String text(Entry row);
    }

    sealed interface Choice {
    }

    record Tab(String id) implements Choice {
    }

    record Use(Element element) implements Choice {
    }

    record Row(Element list, Entry entry) implements Choice {
    }

    /** Leaves the open panel. */
    record Back() implements Choice {
    }

    /**
     * @param labels one per choice
     * @param two    the open panel is a question with two buttons, shown as a modal form
     */
    record Result(String content, List<Choice> choices, List<String> labels, boolean two) {
    }

    private BedrockScreenLayout() {
    }

    /**
     * @param layer  the elements of the screen or of the open panel
     * @param tabs   the tabs the viewer may open, with their rendered titles
     * @param active the open tab, or null
     * @param back   the label of the back choice; null when no panel can be left
     */
    static Result of(List<Element> layer, List<String[]> tabs, String active, View view, String back,
                     boolean panel) {
        List<Choice> choices = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        StringBuilder content = new StringBuilder();
        if (!panel) {
            for (String[] tab : tabs) {
                choices.add(new Tab(tab[0]));
                labels.add(tab[0].equals(active) ? "> " + tab[1] + " <" : tab[1]);
            }
        }
        for (Element element : layer) {
            if (element.widget() instanceof Modal || !view.shown(element)) {
                continue;
            }
            if (element.widget() instanceof ScrollList) {
                for (Entry row : view.rows(element)) {
                    if (view.enabled(element) && view.enabled(row)) {
                        choices.add(new Row(element, row));
                        labels.add(view.text(row));
                    } else {
                        line(content, view.text(row));
                    }
                }
                continue;
            }
            String text = view.text(element);
            boolean usable = !(element.widget() instanceof Progress || element.widget() instanceof Label)
                    && view.enabled(element)
                    && !(element.widget() instanceof Button button && button.click().isEmpty());
            if (usable) {
                choices.add(new Use(element));
                labels.add(text);
            } else {
                line(content, text);
            }
        }
        boolean two = panel && choices.size() == 2 && choices.stream().allMatch(choice -> !(choice instanceof Tab));
        if (back != null && !two) {
            choices.add(new Back());
            labels.add(back);
        }
        return new Result(content.toString(), List.copyOf(choices), List.copyOf(labels), two);
    }

    private static void line(StringBuilder content, String text) {
        if (!text.isBlank()) {
            content.append(content.isEmpty() ? "" : "\n").append(text);
        }
    }
}
