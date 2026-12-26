package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.hologram.Animation;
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
 * The hologram forms: the slides of a design, each as stacked lines or as a free canvas with images, QR codes,
 * heads, faces and items, the offset, rotation, scale, anchor and billboard of each canvas element, the time of
 * each slide and the animation preset.
 */
final class CanvasForms {

    private static final int MAX_SLIDES = 16;
    private static final List<String> PRESETS = List.of("-", "float", "spin", "pulse", "bounce", "sway");
    private static final List<String> LOOPS = List.of("loop", "once", "ping-pong");
    private static final List<String> ANCHORS = List.of("center", "top", "bottom", "left", "right", "top-left",
            "top-right", "bottom-left", "bottom-right");
    private static final List<String> BILLBOARDS = List.of("center", "vertical", "horizontal", "fixed");

    private final DraftForms forms;

    CanvasForms(DraftForms forms) {
        this.forms = forms;
    }

    DraftForms.Page page(Player player, String draft, String path, String design) {
        return new Design(player, draft, path, design, 0);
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

    private static List<?> list(String text, int slide, String key) throws MenuFile.Refused {
        return YamlEdit.get(text, List.of("slides", slide, key)) instanceof List<?> list ? list : null;
    }

    /** Appends content to the lines, or to the canvas above its highest element. */
    private static String add(String text, int slide, Object content) throws MenuFile.Refused {
        List<?> elements = list(text, slide, "elements");
        String key = elements != null ? "elements" : "lines";
        List<?> present = elements != null ? elements : list(text, slide, "lines");
        if (present == null) {
            throw new MenuFile.Refused("the slide is gone");
        }
        List<Object> all = new ArrayList<>(present);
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
        return YamlEdit.set(text, List.of("slides", slide, key), all);
    }

    /** Turns stacked lines into canvas elements at about the same places. */
    static String toCanvas(String text) throws MenuFile.Refused {
        return toCanvas(text, 0);
    }

    private static String toCanvas(String text, int index0) throws MenuFile.Refused {
        List<Object> at = List.of("slides", index0);
        if (!(YamlEdit.get(text, at) instanceof Map<?, ?> slide) || !(slide.get("lines") instanceof List<?> lines)) {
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
        return YamlEdit.set(text, at, canvas);
    }

    private static List<?> slides(String text) throws MenuFile.Refused {
        if (!(YamlEdit.get(text, List.of("slides")) instanceof List<?> slides) || slides.isEmpty()) {
            throw new MenuFile.Refused("the design has no slides");
        }
        return slides;
    }

    private static double seconds(Object slide) {
        return slide instanceof Map<?, ?> map && map.get("seconds") instanceof Number number ? number.doubleValue() : 5;
    }

    /** Adds a slide after the last one: a copy of slide {@code from}, or one line of text. */
    static String addSlide(String text, int from, String line) throws MenuFile.Refused {
        List<?> slides = slides(text);
        if (slides.size() >= MAX_SLIDES) {
            throw new MenuFile.Refused("a design has at most " + MAX_SLIDES + " slides");
        }
        Map<String, Object> fresh = new LinkedHashMap<>();
        fresh.put("seconds", 5);
        fresh.put("lines", List.of(line));
        Object slide = from >= 0 && from < slides.size() ? slides.get(from) : fresh;
        return YamlEdit.append(text, List.of("slides"), slide);
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private final class Design implements DraftForms.Page {
        private final Player player;
        private final String draft;
        private final String path;
        private final String design;
        private final int slide;

        private Design(Player player, String draft, String path, String design, int slide) {
            this.player = player;
            this.draft = draft;
            this.path = path;
            this.design = design;
            this.slide = slide;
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
            return new String[] {"editor.title.hologram-slide", "design", design, "slide",
                    Integer.toString(slide + 1), "draft", draft};
        }

        private void append(Object content) {
            forms.change(player, this, now -> add(now, slide, content));
        }

        private void appendAndShow(Object content) {
            append(content);
            forms.show(player, this);
        }

        @Override
        public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
            List<?> slides = slides(text);
            if (slide >= slides.size()) {
                throw new MenuFile.Refused("the slide is gone");
            }
            boolean canvas = list(text, slide, "elements") != null;
            List<?> entries = list(text, slide, canvas ? "elements" : "lines");
            if (entries == null) {
                throw new MenuFile.Refused("the slide has no lines or elements");
            }
            slideButtons(form, slides);
            for (int index = 0; index < Math.min(entries.size(), 36); index++) {
                entry(form, entries, index, canvas);
            }
            if (!canvas) {
                forms.button(form, player, 45, Material.ITEM_FRAME, "editor.form.to-canvas", List.of(), click -> {
                    forms.change(player, this, now -> toCanvas(now, slide));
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

        private void slideButtons(DraftForms.Form form, List<?> slides) {
            double seconds = seconds(slides.get(slide));
            forms.button(form, player, 36, Material.BOOKSHELF, "editor.form.slides", List.of(),
                    click -> forms.show(player, new Slides(this)), "number", Integer.toString(slide + 1), "count",
                    Integer.toString(slides.size()));
            forms.button(form, player, 37, Material.CLOCK, "editor.form.adjust", List.of(), click -> {
                double next = round(Math.clamp(seconds + (click == ClickType.RIGHT ? -1 : 1), 0.5, 3600));
                forms.change(player, this, now -> YamlEdit.set(now, List.of("slides", slide, "seconds"), next));
                forms.show(player, this);
            }, "name", "seconds", "value", Double.toString(seconds));
            forms.button(form, player, 38, Material.FIREWORK_ROCKET, "editor.form.animation", List.of(),
                    click -> forms.show(player, new Motion(this)));
            forms.button(form, player, 39, Material.ENDER_EYE, "editor.form.holo-preview", List.of(),
                    click -> forms.previewHologram(player, this, design, -1));
            forms.button(form, player, 40, Material.SPYGLASS, "editor.form.holo-preview-slide", List.of(),
                    click -> forms.previewHologram(player, this, design, slide));
        }

        private void entry(DraftForms.Form form, List<?> entries, int index, boolean canvas) {
            Object entry = entries.get(index);
            Map<String, Object> content = content(entry);
            List<Object> at = List.of("slides", slide, canvas ? "elements" : "lines", index);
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
                List<?> elements = list(now, design.slide, "elements");
                if (elements == null || index >= elements.size()) {
                    throw new MenuFile.Refused("the element is gone");
                }
                List<Object> all = new ArrayList<>(elements);
                Map<String, Object> element = content(all.get(index));
                change.accept(element);
                all.set(index, element);
                return YamlEdit.set(now, List.of("slides", design.slide, "elements"), all);
            });
            forms.show(design.player, this);
        }

        @Override
        public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
            List<?> elements = list(text, design.slide, "elements");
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

    /** The slides of a design in the order they are shown. */
    private final class Slides implements DraftForms.Page {
        private final Design design;

        private Slides(Design design) {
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
            return new String[] {"editor.title.slides", "design", design.design};
        }

        private Design open(int slide) {
            return new Design(design.player, design.draft, design.path, design.design, slide);
        }

        @Override
        public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
            List<?> slides = slides(text);
            for (int slot = 0; slot < Math.min(slides.size(), MAX_SLIDES); slot++) {
                int index = slot;
                Map<?, ?> slide = slides.get(slot) instanceof Map<?, ?> map ? map : Map.of();
                Object content = slide.containsKey("elements") ? slide.get("elements") : slide.get("lines");
                List<String> detail = new ArrayList<>();
                if (content instanceof List<?> list) {
                    list.stream().limit(4).forEach(entry -> detail.add(describe(content(entry))));
                }
                forms.button(form, design.player, slot, Material.FILLED_MAP, "editor.form.slide", detail, click -> {
                    if (click == ClickType.DROP) {
                        if (slides.size() > 1) {
                            forms.change(design.player, this,
                                    now -> YamlEdit.set(now, List.of("slides", index), null));
                        }
                        forms.show(design.player, this);
                    } else if (click == ClickType.RIGHT) {
                        if (index > 0) {
                            forms.change(design.player, this,
                                    now -> YamlEdit.swap(now, List.of("slides"), index, index - 1));
                        }
                        forms.show(design.player, this);
                    } else {
                        forms.show(design.player, open(index));
                    }
                }, "number", Integer.toString(slot + 1), "seconds", Double.toString(seconds(slide)));
            }
            forms.button(form, design.player, 45, Material.ARROW, "hub.back", List.of(),
                    click -> forms.show(design.player, open(Math.min(design.slide, slides.size() - 1))));
            if (slides.size() < MAX_SLIDES) {
                forms.button(form, design.player, 48, Material.LIME_DYE, "editor.form.add-slide", List.of(),
                        click -> {
                            forms.change(design.player, this, now -> addSlide(now, -1, design.design));
                            forms.show(design.player, this);
                        });
                forms.button(form, design.player, 49, Material.SLIME_BLOCK, "editor.form.copy-slide", List.of(),
                        click -> {
                            forms.change(design.player, this, now -> addSlide(now, design.slide, design.design));
                            forms.show(design.player, this);
                        }, "number", Integer.toString(design.slide + 1));
            }
        }
    }

    /** The animation of the whole design: a preset and its parameters. */
    private final class Motion implements DraftForms.Page {
        private final Design design;

        private Motion(Design design) {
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
            return new String[] {"editor.title.animation", "design", design.design};
        }

        private void write(Map<String, Object> animation) {
            forms.change(design.player, this, now -> animation == null && YamlEdit.get(now, List.of("animation")) == null
                    ? now : YamlEdit.set(now, List.of("animation"), animation));
            forms.show(design.player, this);
        }

        @Override
        public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
            Map<String, Object> animation = new LinkedHashMap<>();
            if (YamlEdit.get(text, List.of("animation")) instanceof Map<?, ?> map) {
                map.forEach((key, value) -> animation.put(String.valueOf(key), value));
            }
            forms.button(form, design.player, 45, Material.ARROW, "hub.back", List.of(),
                    click -> forms.show(design.player, design));
            forms.button(form, design.player, 49, Material.ENDER_EYE, "editor.form.holo-preview", List.of(),
                    click -> forms.previewHologram(design.player, this, design.design, -1));
            if (animation.get("keyframes") instanceof List<?> frames) {
                forms.button(form, design.player, 22, Material.REPEATER, "editor.form.keyframes", List.of(), click -> {
                    if (click == ClickType.DROP) {
                        write(null);
                    }
                }, "count", Integer.toString(frames.size()));
                return;
            }
            String preset = animation.get("preset") instanceof String name ? name : "-";
            forms.button(form, design.player, 20, Material.FIREWORK_ROCKET, "editor.form.preset", List.of(), click -> {
                String next = PRESETS.get(Math.floorMod(Math.max(0, PRESETS.indexOf(preset))
                        + (click == ClickType.RIGHT ? -1 : 1), PRESETS.size()));
                if (next.equals("-")) {
                    write(null);
                    return;
                }
                Map<String, Object> fresh = new LinkedHashMap<>(animation);
                // amplitudes mean different things in different presets
                fresh.remove("amplitude");
                fresh.put("preset", next);
                write(fresh);
            }, "value", forms.context.messages().word(
                    forms.context.messages().localeOf(design.player), preset));
            if (preset.equals("-")) {
                return;
            }
            switch (preset) {
                case "float" -> number(form, animation, 22, "amplitude", 0.1, 0.05, 0, 4, Material.SLIME_BALL);
                case "bounce" -> number(form, animation, 22, "amplitude", 0.25, 0.05, 0, 4, Material.SLIME_BALL);
                case "pulse" -> number(form, animation, 22, "amplitude", 0.1, 0.05, 0, 0.9, Material.SLIME_BALL);
                case "sway" -> number(form, animation, 22, "amplitude", 8, 2, 0, 90, Material.SLIME_BALL);
                default -> number(form, animation, 22, "amplitude", 360, 90, -Animation.MAX_ANGLE,
                        Animation.MAX_ANGLE, Material.SLIME_BALL);
            }
            number(form, animation, 23, "period", 2, 0.25, Animation.MIN_PERIOD, Animation.MAX_SECONDS,
                    Material.CLOCK);
            number(form, animation, 24, "phase", 0, 0.25, 0, Animation.MAX_SECONDS, Material.COMPASS);
            String loop = Boolean.FALSE.equals(animation.get("loop")) ? "once"
                    : "ping-pong".equals(animation.get("loop")) ? "ping-pong" : "loop";
            forms.button(form, design.player, 31, Material.LEAD, "editor.form.adjust", List.of(), click -> {
                String next = LOOPS.get(Math.floorMod(LOOPS.indexOf(loop) + (click == ClickType.RIGHT ? -1 : 1),
                        LOOPS.size()));
                Map<String, Object> changed = new LinkedHashMap<>(animation);
                changed.put("loop", next.equals("once") ? (Object) false
                        : next.equals("loop") ? (Object) true : (Object) next);
                write(changed);
            }, "name", "loop", "value", loop);
        }

        private void number(DraftForms.Form form, Map<String, Object> animation, int slot, String key,
                            double fallback, double step, double min, double max, Material icon) {
            double value = animation.get(key) instanceof Number number ? number.doubleValue() : fallback;
            forms.button(form, design.player, slot, icon, "editor.form.adjust", List.of(), click -> {
                double next = round(Math.clamp(value + (click == ClickType.RIGHT ? -step : step), min, max));
                // a spin of nothing is refused by the loader, so it is stepped over
                if (next == 0 && "spin".equals(animation.get("preset"))) {
                    next = click == ClickType.RIGHT ? -step : step;
                }
                Map<String, Object> changed = new LinkedHashMap<>(animation);
                changed.put(key, next);
                write(changed);
            }, "name", key, "value", Double.toString(value));
        }
    }
}
