package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.cursor.CursorModule;
import com.siberanka.vibecore.cursor.ScreenDefinition;
import com.siberanka.vibecore.cursor.ScreenPreview;
import com.siberanka.vibecore.editor.ScreenDraft.Theme;
import com.siberanka.vibecore.editor.ScreenDraft.Widget;
import com.siberanka.vibecore.variable.VariableType;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

/**
 * The cursor screen builder: chest pages that add, arrange and set up the widgets of a draft screen, and the
 * live view in which widgets are picked and placed with the crosshair and the wheel. Every change goes into the
 * draft; nothing is live until the draft is applied.
 */
final class ScreenForms {

    static final List<String> TEMPLATES = List.of("blank", "panel", "shopfront", "profile", "settings");
    private static final List<Double> GRIDS = List.of(0.01, 0.02, 0.05, 0.1);
    private static final List<String> MODES = List.of("x", "y", "width", "height");
    private static final List<String> COLOURS = List.of("white", "gray", "dark_gray", "black", "red", "dark_red",
            "gold", "yellow", "green", "dark_green", "aqua", "dark_aqua", "blue", "dark_blue", "light_purple",
            "dark_purple");
    private static final List<String> COLOUR_ICONS = List.of("white", "light_gray", "gray", "black", "red",
            "brown", "orange", "yellow", "lime", "green", "light_blue", "cyan", "blue", "blue", "pink", "purple");
    private static final int LISTED = 36;

    private final DraftForms forms;
    private final Supplier<Optional<CursorModule>> cursor;
    private final Map<UUID, Double> grids = new HashMap<>();

    ScreenForms(DraftForms forms, Supplier<Optional<CursorModule>> cursor) {
        this.forms = forms;
        this.cursor = cursor;
    }

    /** The builder of a draft screen, or the template choice when the draft has no screen of that name. */
    void open(Player player, String draft, String name) throws IOException {
        String path = "screens/" + name + ".yml";
        boolean exists = Files.isRegularFile(AtomicFiles.resolveContained(forms.editor.drafts().files(draft), path),
                LinkOption.NOFOLLOW_LINKS);
        Screen screen = new Screen(player, draft, path, name);
        forms.show(player, exists ? screen.new Main(0) : screen.new Create(ScreenDraft.THEMES.getFirst()));
    }

    private String word(Player player, String key, String... arguments) {
        return PlainTextComponentSerializer.plainText().serialize(
                forms.context.messages().render(forms.context.messages().localeOf(player), key, arguments));
    }

    private double grid(Player player) {
        return grids.getOrDefault(player.getUniqueId(), 0.02);
    }

    private static Material icon(String type) {
        return switch (type) {
            case "label" -> Material.PAPER;
            case "button" -> Material.STONE_BUTTON;
            case "toggle" -> Material.LEVER;
            case "slider" -> Material.COMPARATOR;
            case "progress" -> Material.EXPERIENCE_BOTTLE;
            case "list" -> Material.BOOKSHELF;
            case "text-input" -> Material.WRITABLE_BOOK;
            case "image" -> Material.PAINTING;
            default -> Material.GLASS_PANE;
        };
    }

    private static String shorten(Object value) {
        String text = String.valueOf(value);
        return text.length() > 60 ? text.substring(0, 57) + "..." : text;
    }

    /** One draft screen of one player; its pages change the same file. */
    private final class Screen {
        private final Player player;
        private final String draft;
        private final String path;
        private final String name;

        private Screen(Player player, String draft, String path, String name) {
            this.player = player;
            this.draft = draft;
            this.path = path;
            this.name = name;
        }

        private abstract class Sheet implements DraftForms.Page {
            @Override
            public String draft() {
                return draft;
            }

            @Override
            public String path() {
                return path;
            }

            @Override
            public String[] title() {
                return new String[] {"editor.screen.title", "screen", name, "draft", draft};
            }

            void show() {
                forms.show(player, this);
            }

            void button(DraftForms.Form form, int slot, Material icon, String key, List<String> detail,
                        java.util.function.Consumer<ClickType> click, String... arguments) {
                forms.button(form, player, slot, icon, "editor.screen." + key, detail, click, arguments);
            }

            void back(DraftForms.Form form, Sheet to) {
                forms.button(form, player, 45, Material.ARROW, "hub.back", List.of(), click -> to.show());
            }

            /** Saves a change when the screen stays usable; refused changes are said and left out. */
            void change(DraftForms.Change change) {
                forms.change(player, this, now -> {
                    String next = change.apply(now);
                    if (ScreenDraft.parse(name, now).isAccepted()) {
                        List<Problem> problems = ScreenDraft.problems(name, next);
                        if (!problems.isEmpty()) {
                            throw new MenuFile.Refused(problems.getFirst().toString());
                        }
                    }
                    return next;
                });
            }

            void ask(String prompt, java.util.function.Consumer<String> answer) {
                forms.ask(player, this, "editor.screen." + prompt, answer);
            }

            void askNumber(String prompt, java.util.function.Consumer<Double> answer) {
                ask(prompt, text -> {
                    if (text.matches("-?[0-9]{1,6}(\\.[0-9]{1,4})?")) {
                        answer.accept(Double.parseDouble(text));
                    } else {
                        forms.context.messages().send(player, "editor.form.invalid");
                    }
                });
            }
        }

        /** Template and theme of a new screen. */
        private final class Create extends Sheet {
            private final Theme theme;

            private Create(Theme theme) {
                this.theme = theme;
            }

            @Override
            public void draw(DraftForms.Form form, String text) {
                button(form, 4, Material.PAINTING, "new-help", List.of(), null, "screen", name);
                for (int index = 0; index < ScreenDraft.THEMES.size(); index++) {
                    Theme choice = ScreenDraft.THEMES.get(index);
                    boolean chosen = choice.equals(theme);
                    button(form, 10 + index, Material.matchMaterial(chosen ? choice.icon().replace("concrete",
                                    "glazed_terracotta") : choice.icon()), chosen ? "theme-chosen" : "theme",
                            List.of(), click -> new Create(choice).show(), "theme",
                            word(player, "editor.screen.theme-" + choice.id()));
                }
                for (int index = 0; index < TEMPLATES.size(); index++) {
                    String template = TEMPLATES.get(index);
                    button(form, 29 + index, Material.MAP, "template-" + template, List.of(),
                            click -> create(template));
                }
            }

            private void create(String template) {
                try (InputStream stream = forms.context.plugin()
                        .getResource("templates/screens/" + template + ".yml")) {
                    if (stream == null) {
                        throw new IOException("missing template " + template);
                    }
                    Map<String, String> words = new LinkedHashMap<>();
                    for (String key : List.of("body", "confirm", "close", "shop", "offer", "up", "down", "details",
                            "buy", "back", "profile", "health", "food", "settings", "option", "on", "off", "amount",
                            "nickname")) {
                        words.put(key, word(player, "editor.screen.words." + key));
                    }
                    words.put("title", name.replace('-', ' ').replace('_', ' '));
                    String text = ScreenDraft.template(new String(stream.readAllBytes(), StandardCharsets.UTF_8),
                            theme, words, forms.context.variables().definitions());
                    List<Problem> problems = ScreenDraft.problems(name, text);
                    if (!problems.isEmpty()) {
                        throw new MenuFile.Refused(problems.getFirst().toString());
                    }
                    forms.editor.drafts().write(draft, path, text.getBytes(StandardCharsets.UTF_8));
                    forms.editor.note(player.getName() + "(" + player.getUniqueId() + ")",
                            "new screen " + draft + " " + path + " from " + template);
                    new Main(0).show();
                } catch (MenuFile.Refused refused) {
                    forms.context.messages().send(player, "editor.menu-refused", "reason", forms.context.messages().reason(
                            forms.context.messages().localeOf(player), refused.getMessage()));
                } catch (IOException failure) {
                    forms.context.plugin().getLogger().warning("A screen template could not be used: "
                            + failure.getMessage());
                    forms.context.messages().send(player, "editor.failed");
                }
            }
        }

        /** The widgets of the screen and everything about the screen as a whole. */
        private final class Main extends Sheet {
            private final int page;

            private Main(int page) {
                this.page = page;
            }

            @Override
            public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
                List<Widget> widgets = ScreenDraft.widgets(text);
                int pages = Math.max(1, (widgets.size() + LISTED - 1) / LISTED);
                int shown = Math.min(page, pages - 1);
                for (int slot = 0; slot < LISTED && shown * LISTED + slot < widgets.size(); slot++) {
                    Widget widget = widgets.get(shown * LISTED + slot);
                    String words = widget.text(widget.fields().containsKey("text") ? "text" : "text-on");
                    button(form, slot, icon(widget.type()), widget.parent() == null ? "widget" : "part",
                            words.isEmpty() ? List.of() : List.of(shorten(words)), click -> {
                                if (click == ClickType.DROP) {
                                    change(now -> ScreenDraft.remove(now, widget.key()));
                                    show();
                                } else if (click == ClickType.RIGHT) {
                                    live(widget.key(), true);
                                } else {
                                    new WidgetSheet(widget.key()).show();
                                }
                            }, "key", widget.key(), "type", word(player, "editor.screen.type-" + widget.type()));
                }
                if (shown > 0) {
                    forms.button(form, player, 39, Material.SPECTRAL_ARROW, "hub.previous", List.of(),
                            click -> new Main(shown - 1).show());
                }
                if (shown < pages - 1) {
                    forms.button(form, player, 41, Material.TIPPED_ARROW, "hub.next", List.of(),
                            click -> new Main(shown + 1).show());
                }
                button(form, 45, Material.ANVIL, "add", List.of(), click -> new Add(null).show());
                button(form, 46, Material.SPYGLASS, "design", List.of(), click -> live(null, true));
                button(form, 47, Material.ENDER_EYE, "try", List.of(), click -> live(null, false));
                button(form, 48, Material.NAME_TAG, "tabs", List.of(), click -> new Tabs().show());
                button(form, 49, Material.COMPARATOR, "settings", List.of(), click -> new Settings().show());
                gridButton(form, 50, this);
                button(form, 51, Material.BOOK, "help", List.of(), null);
            }
        }

        private void gridButton(DraftForms.Form form, int slot, Sheet sheet) {
            double grid = grid(player);
            sheet.button(form, slot, Material.IRON_BARS, "grid", List.of(), click -> {
                int at = Math.max(0, GRIDS.indexOf(grid));
                grids.put(player.getUniqueId(),
                        GRIDS.get(Math.floorMod(at + (click == ClickType.RIGHT ? -1 : 1), GRIDS.size())));
                sheet.show();
            }, "value", Double.toString(grid));
        }

        private final class Add extends Sheet {
            private final String parent;

            private Add(String parent) {
                this.parent = parent;
            }

            @Override
            public void draw(DraftForms.Form form, String text) {
                int slot = 19;
                for (String type : ScreenDraft.TYPES) {
                    if (parent != null && type.equals("modal")) {
                        continue;
                    }
                    button(form, slot, icon(type), "add-" + type, List.of(), click -> {
                        if (type.equals("image")) {
                            new Pictures(parent, null).show();
                        } else {
                            add(type, parent, word(player, "editor.screen.type-" + type));
                        }
                    });
                    slot += slot % 9 == 7 ? 3 : 1;
                }
                back(form, parent == null ? new Main(0) : new WidgetSheet(parent));
            }

            private void add(String type, String parent, String words) {
                String[] key = {null};
                change(now -> {
                    ScreenDraft.Words said = new ScreenDraft.Words(words,
                            word(player, "editor.screen.words.on"), word(player, "editor.screen.words.off"),
                            word(player, "editor.screen.words.close"));
                    ScreenDraft.Added added = ScreenDraft.add(now, type, parent, said,
                            forms.context.variables().definitions());
                    key[0] = added.key();
                    if (!type.equals("modal")) {
                        return added.text();
                    }
                    // a modal nobody can open would be useless
                    ScreenDraft.Added opener = ScreenDraft.add(added.text(), "button", null, words,
                            forms.context.variables().definitions());
                    return ScreenDraft.set(opener.text(), opener.key(), "click",
                            List.of(DraftForms.emit("modal", "open", added.key())));
                });
                if (key[0] != null && forms.has(this, key[0])) {
                    new WidgetSheet(key[0]).show();
                } else {
                    show();
                }
            }
        }

        /** The pack pictures a label can show. */
        private final class Pictures extends Sheet {
            private final String parent;
            private final String key;

            private Pictures(String parent, String key) {
                this.parent = parent;
                this.key = key;
            }

            @Override
            public void draw(DraftForms.Form form, String text) {
                int slot = 0;
                for (String glyph : forms.context.glyphs().ids()) {
                    if (slot >= 45) {
                        break;
                    }
                    button(form, slot++, Material.PAINTING, "picture", List.of(), click -> {
                        String tag = "<glyph:" + glyph + ">";
                        if (key == null) {
                            new Add(parent).add("image", parent, tag);
                        } else {
                            change(now -> ScreenDraft.set(now, key, "text", tag));
                            new WidgetSheet(key).show();
                        }
                    }, "picture", glyph);
                }
                back(form, key == null ? new Add(parent) : new WidgetSheet(key));
                button(form, 49, Material.BOOK, "picture-help", List.of(), null);
            }
        }

        private final class WidgetSheet extends Sheet {
            private final String key;

            private WidgetSheet(String key) {
                this.key = key;
            }

            private void set(String field, Object value) {
                change(now -> ScreenDraft.set(now, key, field, value));
            }

            private void words(DraftForms.Form form, Widget widget, int slot, String field) {
                button(form, slot, Material.WRITABLE_BOOK, "edit-" + field, List.of(shorten(widget.text(field))),
                        click -> ask("text-prompt", answer -> set(field, answer)));
            }

            private void number(DraftForms.Form form, Widget widget, int slot, String field) {
                button(form, slot, Material.REPEATER, "number", List.of(),
                        click -> askNumber("number-prompt", value -> set(field, value == Math.rint(value)
                                ? (Object) value.longValue() : (Object) value)),
                        "name", field, "value", widget.text(field));
            }

            @Override
            public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
                Widget widget = ScreenDraft.widget(text, key);
                String type = widget.type();
                form.inventory.setItem(4, DraftForms.icon(icon(type), DraftForms.plain(Component.text(key)),
                        List.of(DraftForms.plain(Component.text("x " + widget.number("x") + "  y "
                                + widget.number("y") + "  " + widget.number("width") + " x "
                                + widget.number("height"))))));
                switch (type) {
                    case "toggle" -> {
                        words(form, widget, 10, "text-on");
                        words(form, widget, 11, "text-off");
                        variable(form, widget, VariableType.BOOLEAN, false);
                        action(form, widget, "on-change");
                    }
                    case "modal" -> {
                        boolean outside = Boolean.TRUE.equals(widget.fields().get("dismiss-outside"));
                        button(form, 10, outside ? Material.LIME_DYE : Material.GRAY_DYE,
                                outside ? "dismiss-on" : "dismiss-off", List.of(), click -> {
                                    set("dismiss-outside", !outside);
                                    show();
                                });
                        button(form, 16, Material.ANVIL, "add-inside", List.of(), click -> new Add(key).show());
                    }
                    case "list" -> {
                        button(form, 10, Material.WRITABLE_BOOK, "entries", List.of(),
                                click -> new Entries(key).show());
                        number(form, widget, 11, "rows-visible");
                    }
                    default -> words(form, widget, 10, "text");
                }
                switch (type) {
                    case "button" -> {
                        words(form, widget, 11, "hover-text");
                        action(form, widget, "click");
                    }
                    case "label" -> button(form, 16, Material.PAINTING, "add-image", List.of(),
                            click -> new Pictures(widget.parent(), key).show());
                    case "slider" -> {
                        variable(form, widget, VariableType.NUMBER, false);
                        action(form, widget, "on-change");
                        number(form, widget, 19, "min");
                        number(form, widget, 20, "max");
                        number(form, widget, 21, "step");
                    }
                    case "progress" -> {
                        number(form, widget, 19, "min");
                        number(form, widget, 20, "max");
                    }
                    case "text-input" -> {
                        words(form, widget, 11, "prompt");
                        variable(form, widget, VariableType.TEXT, true);
                    }
                    default -> {
                    }
                }
                if (!type.equals("modal") && !type.equals("list")) {
                    button(form, 12, Material.ORANGE_DYE, "colour", List.of(), click -> new Colours(key).show());
                }
                List<Map<String, Object>> tabs = ScreenDraft.tabs(text);
                if (!tabs.isEmpty() && widget.parent() == null) {
                    List<String> ids = new ArrayList<>();
                    ids.add("-");
                    tabs.forEach(tab -> ids.add(String.valueOf(tab.get("id"))));
                    String current = widget.fields().get("tab") == null ? "-" : widget.text("tab");
                    button(form, 15, Material.NAME_TAG, "tab", List.of(), click -> {
                        String next = ids.get(Math.floorMod(Math.max(0, ids.indexOf(current))
                                + (click == ClickType.RIGHT ? -1 : 1), ids.size()));
                        set("tab", next.equals("-") ? null : next);
                        show();
                    }, "value", current);
                }
                adjust(form, widget, 28, "x", Material.REDSTONE);
                adjust(form, widget, 29, "y", Material.SLIME_BALL);
                adjust(form, widget, 30, "width", Material.COMPASS);
                adjust(form, widget, 31, "height", Material.CLOCK);
                gridButton(form, 32, this);
                button(form, 37, Material.PISTON, "forward", List.of(), click -> {
                    change(now -> ScreenDraft.order(now, key, 1));
                    show();
                });
                button(form, 38, Material.STICKY_PISTON, "backward", List.of(), click -> {
                    change(now -> ScreenDraft.order(now, key, -1));
                    show();
                });
                button(form, 39, Material.SLIME_BLOCK, "duplicate", List.of(), click -> {
                    change(now -> {
                        Result<String> copied = ScreenDraft.duplicate(now, key, grid(player));
                        return copied.orThrow();
                    });
                    new Main(0).show();
                });
                button(form, 40, Material.LAVA_BUCKET, "delete", List.of(), click -> {
                    change(now -> ScreenDraft.remove(now, key));
                    new Main(0).show();
                });
                back(form, new Main(0));
                button(form, 46, Material.SPYGLASS, "design", List.of(), click -> live(key, true));
            }

            private void adjust(DraftForms.Form form, Widget widget, int slot, String field, Material icon) {
                forms.button(form, player, slot, icon, "editor.form.adjust", List.of(), click -> {
                    change(now -> ScreenDraft.nudge(now, key, field, click == ClickType.RIGHT ? -1 : 1,
                            grid(player)));
                    show();
                }, "name", field, "value", Double.toString(widget.number(field)));
            }

            private void variable(DraftForms.Form form, Widget widget, VariableType type, boolean playerBound) {
                List<String> keys = forms.context.variables().definitions().values().stream()
                        .filter(definition -> definition.type() == type
                                && (!playerBound || definition.scope().playerBound()))
                        .map(definition -> definition.key().toString()).sorted().toList();
                String current = widget.text("var");
                button(form, 13, Material.REDSTONE_TORCH, "variable", List.of(), click -> {
                    if (keys.isEmpty()) {
                        return;
                    }
                    int at = keys.indexOf(current.contains(":") ? current : "vibecore:" + current);
                    String next = keys.get(Math.floorMod(at + (click == ClickType.RIGHT ? -1 : 1), keys.size()));
                    change(now -> {
                        String changed = ScreenDraft.set(now, key, "var", next);
                        String words = widget.text("text").replace("<var:" + current + ">", "<var:" + next + ">");
                        return words.equals(widget.text("text")) ? changed
                                : ScreenDraft.set(changed, key, "text", words);
                    });
                    show();
                }, "value", current);
            }

            private void action(DraftForms.Form form, Widget widget, String field) {
                Object chain = widget.fields().get(field);
                boolean none = !(chain instanceof List<?> list) || list.isEmpty();
                button(form, 14, none ? Material.LEVER : Material.REDSTONE_TORCH, "action",
                        List.of(none ? "-" : shorten(chain)), click -> new Actions(this, value -> set(field, value))
                                .show());
            }
        }

        /** Replaces one action chain with a single common action. */
        private final class Actions extends Sheet {
            private final Sheet from;
            private final java.util.function.Consumer<Object> chosen;

            private Actions(Sheet from, java.util.function.Consumer<Object> chosen) {
                this.from = from;
                this.chosen = chosen;
            }

            private void choose(Object chain) {
                chosen.accept(chain);
                from.show();
            }

            private void asked(DraftForms.Form form, int slot, Material icon, String key, String prompt,
                               java.util.function.Function<String, Object> chain) {
                // the answer returns to the page the action belongs to
                forms.button(form, player, slot, icon, key, List.of(), click -> forms.ask(player, from,
                        "editor.screen." + prompt, answer -> chosen.accept(List.of(chain.apply(answer)))));
            }

            @Override
            public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
                asked(form, 10, Material.PAPER, "editor.form.do-message", "message-prompt",
                        answer -> DraftForms.emit("message", "text", answer));
                asked(form, 11, Material.CHEST, "editor.form.do-open", "menu-prompt",
                        answer -> DraftForms.emit("open", "menu", answer));
                forms.button(form, player, 12, Material.OAK_DOOR, "editor.screen.do-close", List.of(),
                        click -> choose(List.of(DraftForms.emit("close"))));
                asked(form, 13, Material.NOTE_BLOCK, "editor.screen.do-sound", "sound-prompt",
                        answer -> DraftForms.emit("sound", "sound", answer));
                int slot = 19;
                for (Widget widget : ScreenDraft.widgets(text)) {
                    if (widget.type().equals("modal") && slot < 26) {
                        button(form, slot++, Material.GLASS_PANE, "do-modal", List.of(),
                                click -> choose(List.of(DraftForms.emit("modal", "open", widget.key()))),
                                "window", widget.key());
                    }
                }
                button(form, slot, Material.BARRIER, "do-modal-close", List.of(),
                        click -> choose(List.of(DraftForms.emit("modal", "close", "true"))));
                slot = 28;
                for (Map<String, Object> tab : ScreenDraft.tabs(text)) {
                    String id = String.valueOf(tab.get("id"));
                    if (slot < 35) {
                        button(form, slot++, Material.NAME_TAG, "do-tab", List.of(),
                                click -> choose(List.of(DraftForms.emit("tab", "id", id))),
                                "tab", String.valueOf(tab.get("label")));
                    }
                }
                if (player.hasPermission("vibecore.editor.admin") && forms.editor.commandsAllowed()) {
                    asked(form, 16, Material.COMMAND_BLOCK, "editor.form.do-command", "command-prompt",
                            answer -> DraftForms.emit("command", "as", "console", "run",
                                    answer.startsWith("/") ? answer.substring(1) : answer));
                }
                forms.button(form, player, 40, Material.BARRIER, "editor.form.do-nothing", List.of(),
                        click -> choose(List.of()));
                back(form, from);
            }
        }

        private final class Entries extends Sheet {
            private final String key;

            private Entries(String key) {
                this.key = key;
            }

            private List<Object> entries(String text) throws MenuFile.Refused {
                return ScreenDraft.widget(text, key).fields().get("entries") instanceof List<?> list
                        ? new ArrayList<>(list) : new ArrayList<>();
            }

            private void update(int index, java.util.function.Consumer<Map<Object, Object>> with) {
                change(now -> {
                    List<Object> all = entries(now);
                    if (index >= all.size() || !(all.get(index) instanceof Map<?, ?> entry)) {
                        throw new MenuFile.Refused("the entry is gone");
                    }
                    Map<Object, Object> copy = new LinkedHashMap<>(entry);
                    with.accept(copy);
                    all.set(index, copy);
                    return ScreenDraft.set(now, key, "entries", all);
                });
            }

            @Override
            public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
                List<Object> all = entries(text);
                for (int slot = 0; slot < Math.min(LISTED, all.size()); slot++) {
                    int index = slot;
                    Map<?, ?> entry = all.get(slot) instanceof Map<?, ?> map ? map : Map.of();
                    button(form, slot, Material.PAPER, "entry", List.of(shorten(entry.get("text")),
                            entry.get("click") == null ? "-" : shorten(entry.get("click"))), click -> {
                        if (click == ClickType.DROP) {
                            change(now -> {
                                List<Object> left = entries(now);
                                left.remove(index);
                                return ScreenDraft.set(now, key, "entries", left);
                            });
                            show();
                        } else if (click == ClickType.RIGHT) {
                            new Actions(this, chain -> update(index, copy -> copy.put("click", chain))).show();
                        } else {
                            ask("text-prompt", answer -> update(index, copy -> {
                                copy.put("text", answer);
                                copy.remove("hover-text");
                            }));
                        }
                    }, "number", Integer.toString(slot + 1));
                }
                back(form, new WidgetSheet(key));
                button(form, 49, Material.LIME_DYE, "add-entry", List.of(), click -> ask("text-prompt",
                        answer -> change(now -> {
                            List<Object> more = entries(now);
                            Map<String, Object> entry = new LinkedHashMap<>();
                            entry.put("key", ScreenDraft.freeKey(now, key + ".row-" + (more.size() + 1)));
                            entry.put("text", answer);
                            more.add(entry);
                            return ScreenDraft.set(now, key, "entries", more);
                        })));
            }
        }

        private final class Colours extends Sheet {
            private final String key;

            private Colours(String key) {
                this.key = key;
            }

            private void apply(String colour) {
                change(now -> {
                    Widget widget = ScreenDraft.widget(now, key);
                    for (String field : ScreenDraft.TEXT_FIELDS) {
                        if (widget.fields().get(field) instanceof String words) {
                            now = ScreenDraft.set(now, key, field, ScreenDraft.colour(words, colour));
                        }
                    }
                    return now;
                });
            }

            @Override
            public void draw(DraftForms.Form form, String text) {
                for (int index = 0; index < COLOURS.size(); index++) {
                    String colour = COLOURS.get(index);
                    button(form, 10 + index + index / 7 * 2,
                            Material.matchMaterial(COLOUR_ICONS.get(index) + "_wool"), "colour-pick",
                            List.of(), click -> {
                                apply(colour);
                                new WidgetSheet(key).show();
                            }, "colour", forms.context.messages().word(
                                    forms.context.messages().localeOf(player), colour));
                }
                button(form, 40, Material.ORANGE_DYE, "colour-hex", List.of(), click -> ask("colour-prompt",
                        answer -> {
                            if (answer.matches("#[0-9a-fA-F]{6}")) {
                                apply(answer);
                            } else {
                                forms.context.messages().send(player, "editor.form.invalid");
                            }
                        }));
                back(form, new WidgetSheet(key));
            }
        }

        private final class Tabs extends Sheet {
            @Override
            public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
                List<Map<String, Object>> tabs = ScreenDraft.tabs(text);
                for (int slot = 0; slot < tabs.size(); slot++) {
                    int index = slot;
                    button(form, slot, Material.NAME_TAG, "tab-item",
                            List.of(String.valueOf(tabs.get(slot).get("id"))), click -> {
                                if (click == ClickType.DROP) {
                                    change(now -> ScreenDraft.removeTab(now, index));
                                    show();
                                } else if (click == ClickType.RIGHT) {
                                    change(now -> YamlEdit.swap(now, List.of("tabs"), index,
                                            (index + 1) % tabs.size()));
                                    show();
                                } else {
                                    ask("tab-prompt", answer -> change(now -> YamlEdit.set(now,
                                            List.of("tabs", index, "label"), answer)));
                                }
                            }, "tab", String.valueOf(tabs.get(slot).get("label")));
                }
                back(form, new Main(0));
                if (tabs.size() < 12) {
                    button(form, 49, Material.LIME_DYE, "add-tab", List.of(), click -> ask("tab-prompt",
                            answer -> change(now -> ScreenDraft.addTab(now, answer))));
                }
            }
        }

        private final class Settings extends Sheet {
            private void size(DraftForms.Form form, String text, int slot, String field, double min, double max,
                              Material icon) throws MenuFile.Refused {
                double value = YamlEdit.get(text, List.of(field)) instanceof Number number ? number.doubleValue() : 0;
                forms.button(form, player, slot, icon, "editor.form.adjust", List.of(), click -> {
                    double next = ScreenDraft.round(Math.clamp(value + (click == ClickType.RIGHT ? -0.1 : 0.1), min,
                            max));
                    change(now -> YamlEdit.set(now, List.of(field), next));
                    show();
                }, "name", field, "value", Double.toString(value));
            }

            @Override
            public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
                size(form, text, 10, "width", 0.5, 6, Material.COMPASS);
                size(form, text, 11, "height", 0.5, 6, Material.CLOCK);
                size(form, text, 12, "distance", 1, 5, Material.SPYGLASS);
                for (int index = 0; index < ScreenDraft.THEMES.size(); index++) {
                    Theme theme = ScreenDraft.THEMES.get(index);
                    button(form, 19 + index, Material.matchMaterial(theme.icon()), "theme", List.of(), click -> {
                        change(now -> ScreenDraft.theme(now, theme));
                        show();
                    }, "theme", word(player, "editor.screen.theme-" + theme.id()));
                }
                Object background = YamlEdit.get(text, List.of("background"));
                button(form, 28, Material.ORANGE_DYE, "background", List.of(String.valueOf(background)),
                        click -> ask("background-prompt", answer -> change(now -> YamlEdit.set(now,
                                List.of("background"), answer.equals("-") ? null : answer))));
                Object permission = YamlEdit.get(text, List.of("permission"));
                button(form, 29, Material.TRIPWIRE_HOOK, "permission",
                        List.of(permission == null ? "-" : permission.toString()),
                        click -> ask("permission-prompt", answer -> change(now -> answer.equals("-")
                                && permission == null ? now : YamlEdit.set(now, List.of("permission"),
                                answer.equals("-") ? null : answer))));
                back(form, new Main(0));
            }
        }

        private void live(String selected, boolean design) {
            Optional<CursorModule> module = cursor.get();
            if (module.isEmpty()) {
                forms.context.messages().send(player, "editor.screen.no-cursor");
                return;
            }
            Live live = new Live(selected, design);
            if (live.screen() == null) {
                return;
            }
            player.closeInventory();
            if (module.get().preview(player, live)) {
                forms.context.messages().send(player, design ? "editor.screen.design-help"
                        : "editor.screen.try-help");
            }
        }

        /** The screen in front of the player while it is designed or tried out. */
        private final class Live implements ScreenPreview {
            private final boolean design;
            private String selected;
            private int mode;
            private ScreenDefinition last;
            private final Sheet sheet = new Main(0);

            private Live(String selected, boolean design) {
                this.selected = selected;
                this.design = design;
            }

            @Override
            public ScreenDefinition screen() {
                try {
                    Result<ScreenDefinition> parsed = ScreenDraft.parse(name, forms.read(sheet));
                    if (parsed.isAccepted()) {
                        last = parsed.orThrow();
                    } else if (last == null) {
                        forms.context.messages().send(player, "editor.menu-refused", "reason",
                                parsed.problems().getFirst().toString());
                    }
                } catch (IOException failure) {
                    forms.context.plugin().getLogger().warning("A draft screen could not be read: "
                            + failure.getMessage());
                }
                return last;
            }

            @Override
            public boolean design() {
                return design;
            }

            @Override
            public String selected() {
                return selected;
            }

            private Widget current(String text) throws MenuFile.Refused {
                return selected == null ? null : ScreenDraft.widgets(text).stream()
                        .filter(widget -> widget.key().equals(selected)).findFirst().orElse(null);
            }

            private boolean allowed() {
                if (forms.permitted(player, draft)) {
                    return true;
                }
                cursor.get().ifPresent(module -> module.close(player));
                return false;
            }

            @Override
            public void click(String key, double u, double v) {
                if (!allowed()) {
                    return;
                }
                try {
                    Widget widget = current(forms.read(sheet));
                    // the empty part of its own modal counts as empty panel for a part of that modal
                    boolean empty = key == null || widget != null && key.equals(widget.parent());
                    if (!empty) {
                        selected = key.equals(selected) ? null : key;
                    } else if (widget != null) {
                        sheet.change(now -> ScreenDraft.place(now, widget.key(), u, v, grid(player)));
                    }
                } catch (MenuFile.Refused | IOException failure) {
                    forms.context.messages().send(player, "editor.failed");
                }
            }

            @Override
            public void wheel(int direction) {
                if (selected == null || !allowed()) {
                    return;
                }
                String what = MODES.get(mode);
                // wheel up moves right or up and makes bigger
                int steps = what.equals("y") ? direction : -direction;
                sheet.change(now -> ScreenDraft.nudge(now, selected, what, steps, grid(player)));
            }

            @Override
            public void nextMode() {
                mode = (mode + 1) % MODES.size();
            }

            @Override
            public Component status() {
                String locale = forms.context.messages().localeOf(player);
                if (!design) {
                    return forms.context.messages().render(locale, "editor.screen.status-try");
                }
                if (selected == null) {
                    return forms.context.messages().render(locale, "editor.screen.status-pick");
                }
                String at = "";
                try {
                    Widget widget = current(forms.read(sheet));
                    if (widget != null) {
                        at = widget.number("x") + " " + widget.number("y") + " / " + widget.number("width") + " x "
                                + widget.number("height");
                    }
                } catch (MenuFile.Refused | IOException failure) {
                    at = "?";
                }
                return forms.context.messages().render(locale, "editor.screen.status", "key", selected, "mode",
                        word(player, "editor.screen.mode-" + MODES.get(mode)), "at", at);
            }

            @Override
            public void effect(String kind, String value) {
                forms.context.messages().send(player, "editor.screen.would", "effect",
                        word(player, "editor.screen.effect-" + kind, "value", shorten(value)));
            }

            @Override
            public void left() {
                if (!player.isOnline() || !forms.permitted(player, draft)) {
                    return;
                }
                try {
                    Widget widget = current(forms.read(sheet));
                    forms.show(player, widget == null ? new Main(0) : new WidgetSheet(widget.key()));
                } catch (MenuFile.Refused | IOException failure) {
                    forms.context.messages().send(player, "editor.failed");
                }
            }
        }
    }
}
