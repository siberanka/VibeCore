package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.badge.BadgeArt;
import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.hologram.PixelArt;
import com.siberanka.vibecore.pack.AnimatedImage;
import com.siberanka.vibecore.pack.AssetImage;
import com.siberanka.vibecore.pack.PackSource;
import com.siberanka.vibecore.pack.PixelColor;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

/**
 * Creating a badge in game: text, colours, layers and a small icon painter. The preview item shows the badge
 * as it would be drawn from the draft, one coloured cell per pixel in its tooltip.
 */
final class BadgeForms {

    private static final List<String> PRESETS = List.of("amethyst", "dark", "diamond", "emerald", "gold", "iron",
            "ruby");
    private static final List<String> LAYERS = List.of("frame", "highlight", "shadow", "text");
    private static final int PREVIEW_COLUMNS = 64;
    /** The painter's icon size. */
    static final int WIDTH = 9;
    static final int HEIGHT = 5;
    private static final List<Integer> PALETTE = List.of(0xFFFFFFFF, 0xFF101418, 0xFFE5484D, 0xFFFFC53D,
            0xFF46D160, 0xFF3BC9F5, 0xFFB57BFF);
    private static final List<Material> SWATCHES = List.of(Material.WHITE_CONCRETE, Material.BLACK_CONCRETE,
            Material.RED_CONCRETE, Material.YELLOW_CONCRETE, Material.LIME_CONCRETE,
            Material.LIGHT_BLUE_CONCRETE, Material.PURPLE_CONCRETE);

    private final DraftForms forms;

    BadgeForms(DraftForms forms) {
        this.forms = forms;
    }

    DraftForms.Page page(Player player, String draft, String path, String badge) {
        return new Badge(player, draft, path, badge);
    }

    private static Map<String, Object> copy(Object value) {
        Map<String, Object> copy = new LinkedHashMap<>();
        if (value instanceof Map<?, ?> map) {
            map.forEach((key, entry) -> copy.put(String.valueOf(key), entry));
        }
        return copy;
    }

    /**
     * Adds a layer, first turning the fixed drawing order of the style into the same picture as a list, so no
     * part disappears.
     */
    static List<Object> layers(Map<?, ?> style, String added) {
        List<Object> layers = new ArrayList<>();
        if (style.get("layers") instanceof List<?> existing) {
            layers.addAll(existing);
        } else {
            layers.add(Map.of("type", "frame"));
            if (!Boolean.FALSE.equals(style.get("highlight"))) {
                layers.add(Map.of("type", "highlight"));
            }
            if (style.get("text") instanceof String text && !text.isEmpty()) {
                if (!"none".equals(style.get("shadow"))) {
                    layers.add(Map.of("type", "shadow"));
                }
                layers.add(Map.of("type", "text"));
            }
            if (style.get("icon") instanceof String icon) {
                layers.add(Map.of("type", "icon", "image", icon));
            }
        }
        if (added != null) {
            layers.add(Map.of("type", added));
        }
        return layers;
    }

    private Path images(String draft) {
        return forms.editor.drafts().files(draft).resolve("assets").resolve("images");
    }

    private final class Badge implements DraftForms.Page {
        private final Player player;
        private final String draft;
        private final String path;
        private final String badge;

        private Badge(Player player, String draft, String path, String badge) {
            this.player = player;
            this.draft = draft;
            this.path = path;
            this.badge = badge;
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
            return new String[] {"editor.title.badge", "badge", badge, "draft", draft};
        }

        private void set(Object value, Object... steps) {
            forms.change(player, this, text -> YamlEdit.set(text, List.of(steps), value));
        }

        /** Changes one key of the style; null removes it. */
        private void style(String key, Object value) {
            set(value, "style", key);
        }

        private void styleAndShow(String key, Object value) {
            style(key, value);
            forms.show(player, this);
        }

        @Override
        public void draw(DraftForms.Form form, String text) throws MenuFile.Refused {
            Map<String, Object> style = copy(YamlEdit.get(text, List.of("style")));
            if (style.isEmpty()) {
                throw new MenuFile.Refused("this badge uses a pack glyph; it has no style to edit");
            }
            preview(form, style);
            Object name = YamlEdit.get(text, List.of("name"));
            forms.button(form, player, 10, Material.NAME_TAG, "editor.form.badge-name",
                    List.of(String.valueOf(name)), click -> forms.ask(player, this, "editor.form.name-prompt",
                            answer -> set(answer, "name")));
            typed(form, 11, Material.OAK_SIGN, "text", style);
            String preset = style.get("preset") instanceof String value ? value : "dark";
            forms.button(form, player, 12, Material.PAINTING, "editor.form.adjust", List.of(), click ->
                            styleAndShow("preset", PRESETS.get(Math.floorMod(PRESETS.indexOf(preset)
                                    + (click == ClickType.RIGHT ? -1 : 1), PRESETS.size()))),
                    "name", "preset", "value", preset);
            colours(form, 13, Material.BLUE_DYE, "background", style);
            colours(form, 14, Material.IRON_BARS, "border", style);
            colours(form, 15, Material.INK_SAC, "text-color", style);
            colours(form, 16, Material.GRAY_DYE, "shadow", style);
            boolean across = "horizontal".equals(style.get("gradient"));
            forms.button(form, player, 19, Material.COMPASS, "editor.form.adjust", List.of(),
                    click -> styleAndShow("gradient", across ? "vertical" : "horizontal"), "name", "gradient",
                    "value", across ? "horizontal" : "vertical");
            flag(form, 20, "highlight", style);
            flag(form, 21, "rounded", style);
            number(form, 22, "hue", style, 0, 15, -180, 180);
            number(form, 23, "width", style, 0, 4, 0, 128);
            forms.button(form, player, 25, Material.BRUSH, "editor.form.paint", List.of(),
                    click -> forms.show(player, new Painter(this)));
            List<?> layers = style.get("layers") instanceof List<?> list ? list : List.of();
            for (int index = 0; index < Math.min(layers.size(), 16); index++) {
                layer(form, layers, index);
            }
            for (int index = 0; index < LAYERS.size(); index++) {
                String type = LAYERS.get(index);
                forms.button(form, player, 46 + index, Material.PAPER, "editor.form.add-layer", List.of(), click -> {
                    forms.change(player, this, now -> YamlEdit.set(now, List.of("style", "layers"),
                            layers(copy(YamlEdit.get(now, List.of("style"))), type)));
                    forms.show(player, this);
                }, "type", type);
            }
            forms.button(form, player, 53, Material.BOOK, "editor.form.badge-help", List.of(), null);
        }

        private void typed(DraftForms.Form form, int slot, Material icon, String key, Map<String, Object> style) {
            forms.button(form, player, slot, icon, "editor.form.adjust", List.of(),
                    click -> forms.ask(player, this, "editor.form.badge-text-prompt", answer -> style(key, answer)),
                    "name", key, "value", String.valueOf(style.getOrDefault(key, "-")));
        }

        /** A colour, two colours separated by a comma, none, or - for the preset's colour. */
        private void colours(DraftForms.Form form, int slot, Material icon, String key, Map<String, Object> style) {
            forms.button(form, player, slot, icon, "editor.form.adjust", List.of(), click -> forms.ask(player, this,
                    "editor.form.colour-prompt", answer -> {
                        String[] parts = answer.replace(" ", "").split(",");
                        boolean pair = key.equals("background") || key.equals("text-color");
                        boolean valid = answer.equals("-") || parts.length <= (pair ? 2 : 1)
                                && java.util.Arrays.stream(parts).allMatch(part -> part.equals("none")
                                || PixelColor.parse(part).isPresent());
                        if (!valid) {
                            forms.context.messages().send(player, "editor.form.invalid");
                            return;
                        }
                        style(key, answer.equals("-") ? null
                                : parts.length == 1 ? parts[0] : List.of(parts[0], parts[1]));
                    }), "name", key, "value", String.valueOf(style.getOrDefault(key, "-")));
        }

        private void flag(DraftForms.Form form, int slot, String key, Map<String, Object> style) {
            boolean on = !Boolean.FALSE.equals(style.get(key));
            forms.button(form, player, slot, on ? Material.LIME_DYE : Material.GUNPOWDER, "editor.form.adjust",
                    List.of(), click -> styleAndShow(key, !on), "name", key, "value", on ? "on" : "off");
        }

        private void number(DraftForms.Form form, int slot, String key, Map<String, Object> style, int fallback,
                            int step, int min, int max) {
            int value = style.get(key) instanceof Integer number ? number : fallback;
            forms.button(form, player, slot, Material.REPEATER, "editor.form.adjust", List.of(), click -> {
                int next = Math.clamp(value + (click == ClickType.RIGHT ? -step : step), min, max);
                styleAndShow(key, next == fallback ? null : next);
            }, "name", key, "value", Integer.toString(value));
        }

        private void layer(DraftForms.Form form, List<?> layers, int index) {
            Map<String, Object> layer = copy(layers.get(index));
            boolean visible = !Boolean.FALSE.equals(layer.get("visible"));
            double opacity = layer.get("opacity") instanceof Number number ? number.doubleValue() : 1;
            forms.button(form, player, 27 + index, visible ? Material.FILLED_MAP : Material.MAP, "editor.form.layer",
                    List.of(), click -> {
                        List<Object> all = new ArrayList<>(layers);
                        if (click == ClickType.DROP) {
                            if (all.size() == 1) {
                                return;
                            }
                            all.remove(index);
                        } else {
                            if (click == ClickType.LEFT) {
                                layer.put("visible", !visible);
                            } else {
                                layer.put("opacity", opacity <= 0.25 ? 1.0 : opacity - 0.25);
                            }
                            all.set(index, layer);
                        }
                        styleAndShow("layers", all);
                    }, "type", String.valueOf(layer.get("type")), "value",
                    (visible ? "" : forms.context.messages().word(
                    forms.context.messages().localeOf(player), "hidden") + ", ") + Math.round(opacity * 100) + "%");
        }

        private void preview(DraftForms.Form form, Map<String, Object> style) {
            var drawn = BadgeArt.preview(style, images(draft));
            List<Component> lore = new ArrayList<>();
            if (forms.context.glyphs().lacksPack(player.getUniqueId())
                    || forms.context.glyphs().characters(PackSource.HALF_TOP).isEmpty()) {
                // the pixel preview is written in pack characters, which this client would draw as boxes
                lore.add(DraftForms.plain(forms.context.messages().render(
                        forms.context.messages().localeOf(player), "editor.form.preview-needs-pack")));
            } else if (!drawn.isAccepted()) {
                drawn.problems().stream().limit(6).forEach(problem -> lore.add(DraftForms.plain(
                        Component.text(problem.path() + ": " + problem.detail(), NamedTextColor.RED))));
            } else {
                BufferedImage image = drawn.orThrow();
                int step = (image.getWidth() + PREVIEW_COLUMNS - 1) / PREVIEW_COLUMNS;
                int columns = (image.getWidth() + step - 1) / step;
                int rows = (image.getHeight() + step - 1) / step;
                int[] cells = new int[columns * rows];
                for (int y = 0; y < rows; y++) {
                    for (int x = 0; x < columns; x++) {
                        cells[y * columns + x] = image.getRGB(x * step, y * step);
                    }
                }
                for (int y = 0; y < rows; y += 2) {
                    lore.add(PixelArt.halfRows(cells, columns, y, forms.context.glyphs()));
                }
            }
            form.inventory.setItem(4, DraftForms.icon(Material.SPYGLASS, DraftForms.plain(
                    forms.context.messages().render(forms.context.messages().localeOf(player),
                            "editor.form.preview")), lore));
        }
    }

    /** A {@value #WIDTH}x{@value #HEIGHT} pixel icon painted by clicking, saved as a picture of the draft. */
    private final class Painter implements DraftForms.Page {
        private final Badge badge;
        private int colour = 2;

        private Painter(Badge badge) {
            this.badge = badge;
        }

        @Override
        public String draft() {
            return badge.draft;
        }

        @Override
        public String path() {
            return badge.path;
        }

        @Override
        public String[] title() {
            return new String[] {"editor.title.badge-icon", "badge", badge.badge};
        }

        private void glint(DraftForms.Form form, int slot) {
            var item = form.inventory.getItem(slot);
            item.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
            form.inventory.setItem(slot, item);
        }

        private String file() {
            return "icon_" + badge.badge + ".png";
        }

        private BufferedImage icon() {
            BufferedImage icon = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
            var loaded = AnimatedImage.load(images(badge.draft), file(), "icon");
            if (!loaded.isAccepted()) {
                loaded = AnimatedImage.load(forms.context.plugin().getDataFolder().toPath().resolve("assets")
                        .resolve("images"), file(), "icon");
            }
            if (loaded.isAccepted()) {
                BufferedImage stored = loaded.orThrow().frames().getFirst();
                for (int y = 0; y < Math.min(HEIGHT, stored.getHeight()); y++) {
                    for (int x = 0; x < Math.min(WIDTH, stored.getWidth()); x++) {
                        icon.setRGB(x, y, stored.getRGB(x, y));
                    }
                }
            }
            return icon;
        }

        private void paint(int x, int y, int argb) {
            BufferedImage icon = icon();
            icon.setRGB(x, y, argb);
            try {
                forms.editor.drafts().write(badge.draft, "assets/images/" + file(),
                        AssetImage.of("icon", icon).orThrow().bytes());
            } catch (IOException failure) {
                forms.context.messages().send(badge.player, "editor.failed");
                return;
            }
            forms.change(badge.player, this, text -> {
                Map<String, Object> style = copy(YamlEdit.get(text, List.of("style")));
                if (!(style.get("layers") instanceof List<?> list)) {
                    return file().equals(style.get("icon")) ? text
                            : YamlEdit.set(text, List.of("style", "icon"), file());
                }
                boolean present = list.stream().anyMatch(layer -> layer instanceof Map<?, ?> map
                        && file().equals(map.get("image")));
                if (present) {
                    return text;
                }
                List<Object> all = new ArrayList<>(list);
                all.add(Map.of("type", "icon", "image", file()));
                return YamlEdit.set(text, List.of("style", "layers"), all);
            });
        }

        @Override
        public void draw(DraftForms.Form form, String text) {
            BufferedImage icon = icon();
            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    int argb = icon.getRGB(x, y);
                    int swatch = PALETTE.indexOf(argb);
                    Material material = argb >>> 24 == 0 ? Material.LIGHT_GRAY_STAINED_GLASS_PANE
                            : swatch < 0 ? Material.GRAY_CONCRETE : SWATCHES.get(swatch);
                    int cellX = x;
                    int cellY = y;
                    forms.button(form, badge.player, y * 9 + x, material, "editor.form.pixel", List.of(), click -> {
                        paint(cellX, cellY, click == ClickType.LEFT ? PALETTE.get(colour) : 0);
                        forms.show(badge.player, this);
                    });
                }
            }
            for (int index = 0; index < PALETTE.size(); index++) {
                int chosen = index;
                forms.button(form, badge.player, 45 + index, SWATCHES.get(index),
                        index == colour ? "editor.form.colour-chosen" : "editor.form.colour-pick", List.of(),
                        click -> {
                            colour = chosen;
                            forms.show(badge.player, this);
                        });
                if (index == colour) {
                    glint(form, 45 + index);
                }
            }
            forms.button(form, badge.player, 53, Material.ARROW, "hub.back", List.of(),
                    click -> forms.show(badge.player, badge));
        }
    }
}
