package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.cursor.ScreenDefinition.Bounds;
import com.siberanka.vibecore.cursor.ScreenDefinition.Button;
import com.siberanka.vibecore.cursor.ScreenDefinition.Element;
import com.siberanka.vibecore.cursor.ScreenDefinition.Entry;
import com.siberanka.vibecore.cursor.ScreenDefinition.Modal;
import com.siberanka.vibecore.cursor.ScreenDefinition.Progress;
import com.siberanka.vibecore.cursor.ScreenDefinition.ScrollList;
import com.siberanka.vibecore.cursor.ScreenDefinition.Slider;
import com.siberanka.vibecore.cursor.ScreenDefinition.Toggle;
import com.siberanka.vibecore.cursor.ScreenDefinition.Widget;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Operand;
import com.siberanka.vibecore.runtime.ModuleContext;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableValue;
import com.siberanka.vibecore.world.PlayerWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;

/** The fixed panel and all temporary state belonging to one viewer. */
final class CursorSession {
    private static final double LAYER_DEPTH = 0.002;
    private static final Color TRANSPARENT = Color.fromARGB(0);
    private static final Color MODAL_BACKGROUND = Color.fromARGB(0xFF182431);
    private static final Key UNIFORM = Key.key("minecraft", "uniform");
    private static final int BAR_CELLS = 12;
    private final ModuleContext context;
    private final Player viewer;
    private final ScreenDefinition screen;
    private final UUID id = UUID.randomUUID();
    private final World anchorWorld;
    private final ScreenGeometry geometry;
    private final PlayerWorld world;
    private final VariableContext variables;
    private final VariableStore store;
    private final List<Entry> panelEntries;
    private final List<TextDisplay> entities = new ArrayList<>();
    private final Map<String, Label> labels = new HashMap<>();
    private final Map<String, Label> tracks = new HashMap<>();
    private final Map<String, ListView> lists = new HashMap<>();
    private final Map<String, Element> modals = new HashMap<>();
    private Element modal;
    private TextDisplay marker;
    private double markerDepth;
    private ScreenGeometry.Point markerPoint;

    record Hit(Element element, Entry entry) {
    }

    CursorSession(ModuleContext context, Player viewer, ScreenDefinition screen) {
        this.context = context;
        this.viewer = viewer;
        this.screen = screen;
        Location eye = viewer.getEyeLocation();
        anchorWorld = eye.getWorld();
        geometry = new ScreenGeometry(vector(eye), eye.getYaw(), screen.width(), screen.height(), screen.distance());
        world = context.world(viewer);
        variables = VariableContext.session(viewer.getUniqueId(), id);
        store = context.variables().store();
        panelEntries = screen.elements().stream().anyMatch(CursorSession::usesPanelCatalog)
                ? context.panel().catalog(viewer) : List.of();
    }

    private static boolean usesPanelCatalog(Element element) {
        return switch (element.widget()) {
            case ScrollList list -> list.panelCatalog();
            case Modal modal -> modal.elements().stream().anyMatch(CursorSession::usesPanelCatalog);
            default -> false;
        };
    }

    Player viewer() {
        return viewer;
    }

    ScreenDefinition screen() {
        return screen;
    }

    PlayerWorld world() {
        return world;
    }

    VariableContext variables() {
        return variables;
    }

    Component render(String text) {
        return context.text().render(text, viewer, world, id);
    }

    Optional<VariableValue> value(Operand operand) {
        var result = context.variables().engine().value(operand, variables, world);
        return result.isAccepted() ? Optional.of(result.orThrow()) : Optional.empty();
    }

    private static ScreenGeometry.Vec vector(Location location) {
        return new ScreenGeometry.Vec(location.getX(), location.getY(), location.getZ());
    }

    boolean inRange(Location eye, double limitSquared) {
        var movement = vector(eye).minus(geometry.eye());
        return anchorWorld.equals(eye.getWorld()) && movement.dot(movement) <= limitSquared;
    }

    Optional<ScreenGeometry.Point> hit(Location eye) {
        return geometry.hit(vector(eye), ScreenGeometry.direction(eye.getYaw(), eye.getPitch()));
    }

    void spawn() {
        if (screen.background() != null) {
            setVisible(background(new Bounds(0, 0, 1, 1), 0, Color.fromARGB(screen.background())), true);
        }
        int layer = 0;
        for (Element element : screen.elements()) {
            if (!(element.widget() instanceof Modal)) {
                spawnElement(element, ++layer * LAYER_DEPTH);
            }
        }
        for (Element element : screen.elements()) {
            if (element.widget() instanceof Modal group) {
                modals.put(element.key(), element);
                labels.put(element.key(), new Label(background(element.bounds(), ++layer * LAYER_DEPTH,
                        MODAL_BACKGROUND), Component.space()));
                for (Element child : group.elements()) {
                    spawnElement(child, ++layer * LAYER_DEPTH);
                }
            }
        }
        markerDepth = (layer + 1) * LAYER_DEPTH;
        marker = spawn(0.5, 0.5, markerDepth, 0.5f, 0.5f, 64, TRANSPARENT,
                Component.text("+", NamedTextColor.YELLOW), true);
    }

    private void spawnElement(Element element, double depth) {
        Bounds bounds = element.bounds();
        if (element.widget() instanceof ScrollList list) {
            ListView view = new ListView();
            lists.put(element.key(), view);
            for (int i = 0; i < list.rowsVisible(); i++) {
                view.rows.add(spawnLabel(WidgetMath.rowBounds(bounds, list, i), depth, true));
            }
            Bounds indicator = new Bounds(bounds.x() + bounds.width() * 0.83, bounds.y(),
                    bounds.width() * 0.17, bounds.height());
            labels.put(element.key(), spawnLabel(indicator, depth, true));
        } else {
            boolean withCaption = switch (element.widget()) {
                case Slider slider -> slider.hasCaption();
                case Progress progress -> !progress.text().isEmpty();
                default -> false;
            };
            if (element.widget() instanceof Slider || element.widget() instanceof Progress) {
                double height = withCaption ? bounds.height() / 2 : bounds.height();
                float sx = (float) (bounds.width() * screen.width() / (BAR_CELLS * 6 * 0.025));
                float sy = (float) Math.min(1, height * screen.height() / 0.28);
                var track = spawn(bounds.x() + bounds.width() / 2, bounds.y() + height / 2, depth,
                        sx, sy, BAR_CELLS * 6, TRANSPARENT, Component.empty(), false);
                tracks.put(element.key(), new Label(track, Component.empty()));
                if (withCaption) {
                    var caption = new Bounds(bounds.x(), bounds.y() + height, bounds.width(), height);
                    labels.put(element.key(), spawnLabel(caption, depth, false));
                }
            } else {
                labels.put(element.key(), spawnLabel(bounds, depth, false));
            }
        }
    }

    private Label spawnLabel(Bounds bounds, double depth, boolean fitted) {
        double width = bounds.width() * screen.width();
        double height = bounds.height() * screen.height();
        float scale = (float) Math.min(1, Math.min(width / 0.2, height / 0.28));
        int lineWidth = fitted ? Integer.MAX_VALUE : Math.max(1, (int) (width / (scale * 0.025)));
        var display = spawn(bounds.x() + bounds.width() / 2, bounds.y() + bounds.height() / 2, depth,
                scale, scale, lineWidth, TRANSPARENT, Component.empty(), !fitted);
        return new Label(display, Component.empty(), scale, fitted ? width : 0);
    }

    private TextDisplay background(Bounds bounds, double depth, Color color) {
        // A space occupies four font pixels. Vanilla adds a one-pixel margin on each side.
        float sx = (float) (bounds.width() * screen.width() / (6 * 0.025));
        float sy = (float) (bounds.height() * screen.height() / (11 * 0.025));
        return spawn(bounds.x() + bounds.width() / 2, bounds.y() + bounds.height() / 2, depth,
                sx, sy, 64, color, Component.space(), false);
    }

    private Location location(double u, double v, double depth) {
        ScreenGeometry.Vec point = geometry.at(u, v, depth);
        return new Location(anchorWorld, point.x(), point.y(), point.z(), (float) (geometry.yawDegrees() + 180), 0);
    }

    private TextDisplay spawn(double u, double v, double depth, float sx, float sy, int lineWidth,
                              Color background, Component text, boolean shadow) {
        return anchorWorld.spawn(location(u, v, depth), TextDisplay.class, entity -> {
            entities.add(entity);
            entity.setPersistent(false);
            entity.setVisibleByDefault(false);
            entity.setBillboard(Display.Billboard.FIXED);
            entity.setDefaultBackground(false);
            entity.setBackgroundColor(background);
            entity.setShadowed(shadow);
            entity.setLineWidth(lineWidth);
            entity.text(text);
            scale(entity, sx, sy);
        });
    }

    private static void scale(TextDisplay entity, float sx, float sy) {
        Transformation transform = entity.getTransformation();
        entity.setTransformation(new Transformation(new Vector3f(0, -0.1125f * sy, 0),
                transform.getLeftRotation(), new Vector3f(sx, sy, 1), transform.getRightRotation()));
    }

    boolean dismissOutside(ScreenGeometry.Point point) {
        if (ScreenDefinition.dismissesAt(modal, point)) {
            modal = null;
            return true;
        }
        return false;
    }

    void modal(String open, String close) {
        if (open != null) {
            modal = modals.get(open);
        } else if (modal != null && ("true".equals(close) || modal.key().equals(close))) {
            modal = null;
        }
    }

    Optional<Element> target(ScreenGeometry.Point point, Predicate<Condition> test) {
        return screen.elementAt(point, modal, element -> test.test(element.visible()) && test.test(element.enabled()));
    }

    Hit rowTarget(Element element, ScreenGeometry.Point point, Predicate<Condition> test, boolean requireDrawn) {
        if (!(element.widget() instanceof ScrollList list)) {
            return new Hit(element, null);
        }
        ListView view = lists.get(element.key());
        List<Entry> rows = viewport(list, view, test);
        var index = WidgetMath.rowAt(element.bounds(), list, point, rows.size());
        if (index.isEmpty()) {
            return new Hit(element, null);
        }
        int slot = index.getAsInt();
        Entry entry = rows.get(slot);
        if (!test.test(entry.enabled()) || (requireDrawn
                && (slot >= view.drawn.size() || view.drawn.get(slot) != entry))) {
            return new Hit(element, null);
        }
        return new Hit(element, entry);
    }

    void scroll(String key, int direction, Predicate<Condition> test) {
        for (Element element : screen.layer(modal)) {
            if (element.key().equals(key) && element.widget() instanceof ScrollList list
                    && test.test(element.visible()) && test.test(element.enabled())) {
                ListView view = lists.get(key);
                int entries = visibleEntries(list, test).size();
                int offset = WidgetMath.offset(view.offset, entries, list.rowsVisible());
                view.offset = WidgetMath.offset(offset + direction, entries, list.rowsVisible());
                return;
            }
        }
    }

    private List<Entry> visibleEntries(ScrollList list, Predicate<Condition> test) {
        var entries = list.panelCatalog() && viewer.hasPermission("vibecore.admin.panel")
                ? java.util.stream.Stream.concat(list.entries().stream(), panelEntries.stream())
                : list.entries().stream();
        return entries.filter(entry -> test.test(entry.visible())).toList();
    }

    private List<Entry> viewport(ScrollList list, ListView view, Predicate<Condition> test) {
        return WidgetMath.viewport(visibleEntries(list, test), view.offset, list.rowsVisible());
    }

    void draw(Predicate<Condition> test, ScreenGeometry.Point point) {
        Hit hovered = point == null ? null : target(point, test)
                .map(element -> rowTarget(element, point, test, false)).orElse(null);
        for (Element element : screen.elements()) {
            if (element.widget() instanceof Modal group) {
                show(labels.get(element.key()), element == modal);
                for (Element child : group.elements()) {
                    drawElement(child, element == modal, hovered, test);
                }
            } else {
                drawElement(element, true, hovered, test);
            }
        }
        if (!Objects.equals(point, markerPoint)) {
            if (point != null) {
                marker.teleport(location(point.u(), point.v(), markerDepth));
            }
            if ((point == null) != (markerPoint == null)) {
                setVisible(marker, point != null);
            }
            markerPoint = point;
        }
    }

    private void drawElement(Element element, boolean active, Hit hovered, Predicate<Condition> test) {
        boolean shown = active && test.test(element.visible());
        boolean focused = hovered != null && hovered.element() == element;
        Label label = labels.get(element.key());
        switch (element.widget()) {
            case ScrollList list -> drawList(element, list, label, shown, focused ? hovered.entry() : null, test);
            case Slider slider -> drawBar(element, label, shown, new Operand.Variable(slider.variable()),
                    slider.range(), focused ? slider.hoverText() : slider.text(), true, focused);
            case Progress progress -> drawBar(element, label, shown, progress.value(), progress.range(),
                    progress.text(), false, false);
            default -> {
                if (shown) {
                    update(label, widgetText(element.widget(), focused));
                }
            }
        }
        if (label != null) {
            show(label, shown);
        }
    }

    private Component widgetText(Widget widget, boolean focused) {
        return switch (widget) {
            case Button button -> render(focused ? button.hoverText() : button.text());
            case Toggle toggle -> {
                boolean on = toggle.state() != null ? world.test(toggle.state()).orThrow()
                        : value(new Operand.Variable(toggle.variable()))
                        .filter(VariableValue.BooleanValue.class::isInstance)
                        .map(VariableValue.BooleanValue.class::cast).map(VariableValue.BooleanValue::value).orElse(false);
                yield render(on ? (focused ? toggle.hoverOn() : toggle.textOn())
                        : (focused ? toggle.hoverOff() : toggle.textOff()));
            }
            default -> throw new IllegalStateException("Widget has a separate renderer");
        };
    }

    private void drawBar(Element element, Label caption, boolean shown, Operand operand, WidgetMath.Range range,
                         String template, boolean slider, boolean hover) {
        Label track = tracks.get(element.key());
        if (shown) {
            var resolved = value(operand).orElse(null);
            double fraction = resolved instanceof VariableValue.NumberValue number
                    ? range.fraction(number.value()) : 0;
            update(track, bar(fraction, slider, hover));
            if (caption != null) {
                update(caption, render(template.replace("{percent}", Math.round(fraction * 100) + "%")));
            }
        }
        show(track, shown);
    }

    private static Component bar(double fraction, boolean slider, boolean hover) {
        int position = (int) Math.round(fraction * (slider ? BAR_CELLS - 1 : BAR_CELLS));
        return slider
                ? Component.text("=".repeat(position), NamedTextColor.DARK_AQUA)
                    .append(Component.text("=", hover ? NamedTextColor.YELLOW : NamedTextColor.WHITE))
                    .append(Component.text("=".repeat(BAR_CELLS - position - 1), NamedTextColor.DARK_GRAY))
                : Component.text("=".repeat(position), NamedTextColor.GREEN)
                    .append(Component.text("=".repeat(BAR_CELLS - position), NamedTextColor.DARK_GRAY));
    }

    private void drawList(Element element, ScrollList list, Label indicator, boolean shown, Entry hovered,
                          Predicate<Condition> test) {
        ListView view = lists.get(element.key());
        List<Entry> rows = List.of();
        if (shown) {
            List<Entry> visible = visibleEntries(list, test);
            view.offset = WidgetMath.offset(view.offset, visible.size(), list.rowsVisible());
            rows = WidgetMath.viewport(visible, view.offset, list.rowsVisible());
            String position = visible.isEmpty() ? "0/0" : (view.offset + 1) + "/" + visible.size();
            fitted(indicator, position, NamedTextColor.GRAY);
        }
        for (int i = 0; i < view.rows.size(); i++) {
            Label label = view.rows.get(i);
            if (i < rows.size()) {
                Entry entry = rows.get(i);
                boolean focus = entry == hovered;
                String text = PlainTextComponentSerializer.plainText().serialize(
                        render(focus ? entry.button().hoverText() : entry.button().text()));
                fitted(label, text, focus ? NamedTextColor.YELLOW
                        : test.test(entry.enabled()) ? NamedTextColor.WHITE : NamedTextColor.GRAY);
            }
            show(label, i < rows.size());
        }
        view.drawn = rows;
    }

    private void fitted(Label label, String text, NamedTextColor color) {
        String singleLine = text.codePoints().limit(64).collect(StringBuilder::new,
                (line, cp) -> line.appendCodePoint(Character.isWhitespace(cp) || Character.isISOControl(cp) ? ' ' : cp),
                StringBuilder::append).toString();
        Component next = Component.text(singleLine, color).font(UNIFORM);
        if (!next.equals(label.text)) {
            // Uniform font, flat text, and conservative advances leave room inside the row.
            int pixels = singleLine.codePoints().map(cp -> cp < 128 ? 10 : 32).sum() + 2;
            float fitted = (float) Math.min(label.scale, label.width / (pixels * 0.025));
            scale(label.display, fitted, fitted);
            update(label, next);
        }
    }

    private static void update(Label label, Component text) {
        if (!text.equals(label.text)) {
            label.display.text(text);
            label.text = text;
        }
    }

    private void show(Label label, boolean shown) {
        if (shown != label.shown) {
            setVisible(label.display, shown);
            label.shown = shown;
        }
    }

    private void setVisible(TextDisplay entity, boolean shown) {
        if (shown) {
            viewer.showEntity(context.plugin(), entity);
        } else {
            viewer.hideEntity(context.plugin(), entity);
        }
    }

    void close() {
        try {
            entities.forEach(TextDisplay::remove);
        } finally {
            store.closeSession(id);
        }
    }

    private static final class Label {
        private final TextDisplay display;
        private final float scale;
        private final double width;
        private Component text;
        private boolean shown;

        private Label(TextDisplay display, Component text) {
            this(display, text, 1, 0);
        }

        private Label(TextDisplay display, Component text, float scale, double width) {
            this.display = display;
            this.text = text;
            this.scale = scale;
            this.width = width;
        }
    }

    private static final class ListView {
        private final List<Label> rows = new ArrayList<>();
        private int offset;
        private List<Entry> drawn = List.of();
    }
}
