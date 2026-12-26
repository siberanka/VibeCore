package com.siberanka.vibecore.editor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

/**
 * The hologram forms: the first slide of a design as stacked lines or as a free canvas, with images, QR codes,
 * heads, faces and items, and the offset, rotation, scale, anchor and billboard of each canvas element.
 */
final class CanvasForms {

    private static final List<Object> SLIDE = List.of("slides", 0);
    private static final List<String> ANCHORS = List.of("center", "top", "bottom", "left", "right", "top-left",
            "top-right", "bottom-left", "bottom-right");
    private static final List<String> BILLBOARDS = List.of("center", "vertical", "horizontal", "fixed");

    private final DraftForms forms;

    CanvasForms(DraftForms forms) {
        this.forms = forms;
    }

    DraftForms.Page page(Player player, String draft, String path, String design) {
        return new Design(player, draft, path, design);
    }

    /** The content of a line or element; text lines are plain strings in a list of lines. */
    private static Map<String, Object> content(Object entry) {
        Map<String, Object> content = new LinkedHashMap<>();
        if (entry instanceof Map<?, ?> map) {
            map.forEach((key, value) -> content.put(String.valueOf(key), value));
        } else {
            content.put("text", String.valueOf(entry));
        }
        return content;
    }

    private static Material icon(Map<?, ?> content) {
        if (content.containsKey("item")) {
            return content.get("item") instanceof Map<?, ?> item
                    ? DraftForms.material(item.get("material"), Material.ITEM_FRAME) : Material.ITEM_FRAME;
        }
        return content.containsKey("image") ? Material.PAINTING : content.containsKey("qr") ? Material.MAP
                : content.containsKey("head") ? Material.PLAYER_HEAD
                : content.containsKey("face") ? Material.LIGHT_BLUE_WOOL
                : content.containsKey("block") ? Material.BRICKS : Material.PAPER;
    }

    private static String describe(Map<?, ?> content) {
        Map<Object, Object> shown = new LinkedHashMap<>(content);
        List.of("offset", "anchor", "rotation", "scale", "billboard", "layer").forEach(shown::remove);
        String text = shown.toString();
        return text.length() > 80 ? text.substring(0, 77) + "..." : text;
    }

    private static List<?> list(String text, String key) throws MenuFile.Refused {
        return YamlEdit.get(text, List.of("slides", 0, key)) instanceof List<?> list ? list : null;
    }

    /** Appends content to the lines, or to the canvas above its highest element. */
    private static String add(String text, Object content) throws MenuFile.Refused {
        List<?> elements = list(text, "elements");
        String key = elements != null ? "elements" : "lines";
        List<Object> all = new ArrayList<>(elements != null ? elements : list(text, "lines"));
        if (elements == null) {
            all.add(content);
        } else {
            Map<String, Object> element = content(content);
            double top = -0.6;
            for (Object entry : elements) {
                if (entry instanceof Map<?, ?> map && map.get("offset") instanceof List<?> offset
                        && offset.size() == 3 && offset.get(1) instanceof Number y) {
                    top = Math.max(top, y.doubleValue());
                }
            }
            element.put("offset", List.of(0, round(Math.min(16, top + 0.6)), 0));
            all.add(element);
        }
        return YamlEdit.set(text, List.of("slides", 0, key), all);
    }

    /** Turns stacked lines into canvas elements at about the same places. */
    static String toCanvas(String text) throws MenuFile.Refused {
        if (!(YamlEdit.get(text, SLIDE) instanceof Map<?, ?> slide) || !(slide.get("lines") instanceof List<?> lines)) {
            return text;
        }
        List<Object> elements = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            Map<String, Object> element = content(lines.get(index));
            element.put("offset", List.of(0, round((lines.size() - 1 - index) * 0.4), 0));
            elements.add(element);
        }
        Map<String, Object> canvas = new LinkedHashMap<>();
        slide.forEach((key, value) -> {
            if (!"lines".equals(key)) {
                canvas.put(String.valueOf(key), value);
            }
        });
        canvas.put("elements", elements);
        return YamlEdit.set(text, SLIDE, canvas);
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private final class Design implements DraftForms.Page {
        private final Player player;
        private final String draft;
        private final String path;
        private final String design;

        private Design(Player player, String draft, String path, String design) {
            this.player = player;
            this.draft = draft;
            this.path = path;
            this.design = design;
        }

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
            return new String[] {"editor.title.hologram", "design", design, "draft", draft};
        }

        private void append(Object content) {
            forms.change(player, this, now -> add(now, content));
        }

        private void appendAndShow(Object content) {
            append(content);
            forms.show(player, this);
        }

        @Override
        public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
            boolean canvas = list(text, "elements") != null;
            List<?> entries = list(text, canvas ? "elements" : "lines");
            if (entries == null) {
                throw new MenuFile.Refused("the design has no lines or elements in its first slide");
            }
            for (int index = 0; index < Math.min(entries.size(), 36); index++) {
                entry(form, entries, index, canvas);
            }
            if (!canvas) {
                forms.button(form, player, 45, Material.ITEM_FRAME, "editor.form.to-canvas", List.of(), click -> {
                    forms.change(player, this, CanvasForms::toCanvas);
                    forms.show(player, this);
                });
            }
            forms.button(form, player, 46, Material.PAINTING, "editor.form.add-image", List.of(),
                    click -> forms.show(player, new Images(this)));
            forms.button(form, player, 47, Material.MAP, "editor.form.add-qr", List.of(),
                    click -> forms.ask(player, this, "editor.form.qr-prompt",
                            answer -> append(Map.of("qr", Map.of("text", answer)))));
            forms.button(form, player, 48, Material.PLAYER_HEAD, "editor.form.add-head", List.of(),
                    click -> appendAndShow(Map.of("head", Map.of("skin", "viewer"))));
            forms.button(form, player, 49, Material.LIME_DYE, "editor.form.add-line", List.of(),
                    click -> forms.ask(player, this, "editor.form.line-prompt", this::append));
            forms.button(form, player, 50, Material.LIGHT_BLUE_WOOL, "editor.form.add-face", List.of(),
                    click -> appendAndShow(Map.of("face", Map.of("skin", "viewer"))));
            forms.button(form, player, 53, Material.BOOK, "editor.form.canvas-help", List.of(), null);
            form.picked = chosen -> appendAndShow(Map.of("item", Map.of("material", chosen.getKey().getKey())));
        }

        private void entry(DraftForms.Form form, List<?> entries, int index, boolean canvas) {
            Object entry = entries.get(index);
            Map<String, Object> content = content(entry);
            List<Object> at = List.of("slides", 0, canvas ? "elements" : "lines", index);
            forms.button(form, player, index, icon(content), canvas ? "editor.form.element" : "editor.form.line",
                    List.of(describe(content)), click -> {
                        if (click == ClickType.DROP) {
                            if (entries.size() > 1) {
                                forms.change(player, this, now -> {
                                    List<Object> left = new ArrayList<>((List<?>) YamlEdit.get(now,
                                            at.subList(0, 3)));
                                    left.remove(index);
                                    return YamlEdit.set(now, at.subList(0, 3), left);
                                });
                            }
                            forms.show(player, this);
                        } else if (canvas) {
                            forms.show(player, new Element(this, index));
                        } else if (entry instanceof String) {
                            forms.ask(player, this, "editor.form.line-prompt",
                                    answer -> forms.change(player, this, now -> YamlEdit.set(now, at, answer)));
                        }
                    }, "number", Integer.toString(index + 1));
        }
    }

    /** The PNG and GIF files of the images folder, live and in the draft. */
    private final class Images implements DraftForms.Page {
        private final Design design;

        private Images(Design design) {
            this.design = design;
        }

        @Override
        public String draft() {
            return design.draft;
        }

        @Override
        public String path() {
            return design.path;
        }

        @Override
        public String[] title() {
            return new String[] {"editor.title.images", "draft", design.draft};
        }

        @Override
        public void draw(DraftForms.Form form, String text) {
            TreeSet<String> names = new TreeSet<>();
            collect(names, forms.context.plugin().getDataFolder().toPath());
            collect(names, forms.editor.drafts().files(design.draft));
            int slot = 0;
            for (String name : names) {
                if (slot >= 45) {
                    break;
                }
                forms.button(form, design.player, slot++, name.endsWith(".gif") ? Material.ENDER_PEARL
                                : Material.PAINTING, "editor.form.image", List.of(), click -> {
                            design.append(Map.of("image", Map.of("file", name)));
                            forms.show(design.player, design);
                        }, "file", name);
            }
            forms.button(form, design.player, 45, Material.ARROW, "hub.back", List.of(),
                    click -> forms.show(design.player, design));
            forms.button(form, design.player, 49, Material.BOOK, "editor.form.image-help", List.of(), null);
        }

        private void collect(TreeSet<String> names, Path root) {
            Path images = root.resolve("assets").resolve("images");
            if (!Files.isDirectory(images, LinkOption.NOFOLLOW_LINKS)) {
                return;
            }
            try (var files = Files.list(images)) {
                files.filter(file -> Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                        .map(file -> file.getFileName().toString())
                        .filter(name -> name.matches("[A-Za-z0-9_.-]{1,64}\\.(png|gif)"))
                        .limit(512).forEach(names::add);
            } catch (IOException failure) {
                forms.context.plugin().getLogger().warning("Images could not be listed: "
                        + failure.getClass().getSimpleName());
            }
        }
    }

    /** Placement of one canvas element. */
    private final class Element implements DraftForms.Page {
        private final Design design;
        private final int index;

        private Element(Design design, int index) {
            this.design = design;
            this.index = index;
        }

        @Override
        public String draft() {
            return design.draft;
        }

        @Override
        public String path() {
            return design.path;
        }

        @Override
        public String[] title() {
            return new String[] {"editor.title.element", "number", Integer.toString(index + 1), "design",
                    design.design};
        }

        /** Rewrites the element; the whole list is written, so any YAML style of the element works. */
        private void update(java.util.function.Consumer<Map<String, Object>> change) {
            forms.change(design.player, this, now -> {
                List<?> elements = list(now, "elements");
                if (elements == null || index >= elements.size()) {
                    throw new MenuFile.Refused("the element is gone");
                }
                List<Object> all = new ArrayList<>(elements);
                Map<String, Object> element = content(all.get(index));
                change.accept(element);
                all.set(index, element);
                return YamlEdit.set(now, List.of("slides", 0, "elements"), all);
            });
            forms.show(design.player, this);
        }

        @Override
        public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
            List<?> elements = list(text, "elements");
            if (elements == null || index >= elements.size()) {
                throw new MenuFile.Refused("the element is gone");
            }
            Map<String, Object> element = content(elements.get(index));
            form.inventory.setItem(4, DraftForms.icon(icon(element),
                    DraftForms.plain(net.kyori.adventure.text.Component.text(describe(element))), List.of()));
            vector(form, element, "offset", 0, 10, 0.25, 16, Material.REDSTONE, "x");
            vector(form, element, "offset", 1, 11, 0.25, 16, Material.SLIME_BALL, "y");
            vector(form, element, "offset", 2, 12, 0.25, 16, Material.LAPIS_LAZULI, "z");
            vector(form, element, "rotation", 0, 19, 15, 360, Material.COMPASS, "yaw");
            vector(form, element, "rotation", 1, 20, 15, 360, Material.CLOCK, "pitch");
            vector(form, element, "rotation", 2, 21, 15, 360, Material.RECOVERY_COMPASS, "roll");
            number(form, element, "scale", 14, 1, 0.25, 0.25, 8, Material.SPYGLASS);
            number(form, element, "layer", 15, 0, 1, 0, 32, Material.PAPER);
            cycle(form, element, "anchor", 23, "center", ANCHORS, Material.LEAD);
            cycle(form, element, "billboard", 24, "center", BILLBOARDS, Material.ENDER_EYE);
            forms.button(form, design.player, 45, Material.ARROW, "hub.back", List.of(),
                    click -> forms.show(design.player, design));
        }

        private void vector(DraftForms.Form form, Map<String, Object> element, String key, int axis, int slot,
                            double step, double limit, Material icon, String name) {
            double[] values = new double[3];
            if (element.get(key) instanceof List<?> list && list.size() == 3) {
                for (int i = 0; i < 3; i++) {
                    values[i] = list.get(i) instanceof Number number ? number.doubleValue() : 0;
                }
            }
            forms.button(form, design.player, slot, icon, "editor.form.adjust", List.of(), click -> update(map -> {
                double[] changed = values.clone();
                changed[axis] = round(Math.clamp(changed[axis] + (click == ClickType.RIGHT ? -step : step),
                        -limit, limit));
                map.put(key, List.of(changed[0], changed[1], changed[2]));
            }), "name", name, "value", Double.toString(values[axis]));
        }

        private void number(DraftForms.Form form, Map<String, Object> element, String key, int slot,
                            double fallback, double step, double min, double max, Material icon) {
            double value = element.get(key) instanceof Number number ? number.doubleValue() : fallback;
            forms.button(form, design.player, slot, icon, "editor.form.adjust", List.of(), click -> update(map -> {
                double next = round(Math.clamp(value + (click == ClickType.RIGHT ? -step : step), min, max));
                map.put(key, step >= 1 ? (Object) (int) next : (Object) next);
            }), "name", key, "value", step >= 1 ? Integer.toString((int) value) : Double.toString(value));
        }

        private void cycle(DraftForms.Form form, Map<String, Object> element, String key, int slot, String fallback,
                           List<String> values, Material icon) {
            String value = element.get(key) instanceof String text ? text : fallback;
            int at = Math.max(0, values.indexOf(value));
            forms.button(form, design.player, slot, icon, "editor.form.adjust", List.of(), click -> update(map ->
                    map.put(key, values.get(Math.floorMod(at + (click == ClickType.RIGHT ? -1 : 1), values.size())))),
                    "name", key, "value", value);
        }
    }
}
