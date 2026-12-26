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
import com.siberanka.vibecore.shop.ShopCurrency;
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
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
    private static final Color OUTLINE = Color.fromARGB(0xB0FFFFFF);
    private static final Color SELECTED = Color.fromARGB(0xFFFFD54A);
    /** Border widths in blocks; a filled quad in front would hide the translucent text behind it. */
    private static final double OUTLINE_WIDTH = 0.01;
    private static final double SELECTED_WIDTH = 0.022;
    private static final Color MODAL_BACKGROUND = Color.fromARGB(0xFF182431);
    private static final double TOOLTIP_SCALE = 0.6;
    private static final Color TOOLTIP_BACKGROUND = Color.fromARGB(250, 8, 12, 20);
    static final int BAR_CELLS = 12;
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
    /** Labels that share one text scale: the rows of a list, the tab bar and each {@code fit-group}. */
    private final Map<String, List<Label>> fitGroups = new HashMap<>();
    private Element modal;
    private final List<Label> tabLabels = new ArrayList<>();
    private String activeTab;
    private String hoveredTab;
    /** Full text of a shortened label while it is hovered; spawned on first use. */
    private TextDisplay tooltip;
    private Label tooltipOf;
    private Component tooltipText;
    private TextDisplay marker;
    private double markerDepth;
    private ScreenGeometry.Point markerPoint;

    /** Shown to a Bedrock player as forms: nothing is spawned and the cursor does not apply. */
    private boolean form;

    void useForms() {
        form = true;
        if (!screen.tabs().isEmpty()) {
            stepTab(1);
        }
    }

    boolean form() {
        return form;
    }

    Element openModal() {
        return modal;
    }

    String activeTab() {
        return activeTab;
    }

    List<ScreenDefinition.Tab> allowedTabs() {
        return screen.tabs().stream().filter(this::allowed).toList();
    }

    record Hit(Element element, Entry entry) {
    }

    /** The builder's view of this screen, or null for a screen in use. */
    private final ScreenPreview preview;

    CursorSession(ModuleContext context, Player viewer, ScreenDefinition screen,
                  Map<String, ShopCurrency> currencies) {
        this(context, viewer, screen, currencies, null, null);
    }

    /** @param anchor where an earlier session of the same preview stood, so the panel does not jump */
    CursorSession(ModuleContext context, Player viewer, ScreenDefinition screen,
                  Map<String, ShopCurrency> currencies, ScreenPreview preview, CursorSession anchor) {
        this.preview = preview;
        this.context = context;
        this.viewer = viewer;
        this.screen = screen;
        Location eye = viewer.getEyeLocation();
        anchorWorld = anchor == null ? eye.getWorld() : anchor.anchorWorld;
        geometry = new ScreenGeometry(anchor == null ? vector(eye) : anchor.geometry.eye(),
                anchor == null ? eye.getYaw() : anchor.geometry.yawDegrees(), screen.width(), screen.height(),
                screen.distance());
        if (anchor != null) {
            activeTab = anchor.activeTab;
            hoveredTab = anchor.hoveredTab;
            if (preview != null && !preview.design() && anchor.modal != null) {
                modal = screen.elements().stream().filter(element -> element.widget() instanceof Modal
                        && element.key().equals(anchor.modal.key())).findFirst().orElse(null);
            }
        }
        world = context.world(viewer, currencies);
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

    ScreenPreview preview() {
        return preview;
    }

    boolean designing() {
        return preview != null && preview.design();
    }

    /** The widget under the pointer in design mode, whether or not it can be clicked in use. */
    String widgetAt(ScreenGeometry.Point point) {
        return screen.widgetAt(point, modal, this::onTab).map(Element::key).orElse(null);
    }

    /** Outlines of every widget, the selected one brighter; a modal is open while it or a part is selected. */
    private void spawnOutlines(double depth) {
        String selected = preview.selected();
        for (Element element : screen.elements()) {
            if (element.widget() instanceof Modal group && selected != null && (element.key().equals(selected)
                    || group.elements().stream().anyMatch(child -> child.key().equals(selected)))) {
                modal = element;
            }
        }
        for (Element element : screen.layer(modal)) {
            if (!(element.widget() instanceof Modal)) {
                setOutline(element, element.key().equals(selected), depth);
            }
        }
        if (modal != null) {
            setOutline(modal, modal.key().equals(selected), depth);
        }
    }

    private void setOutline(Element element, boolean selected, double depth) {
        if (!onTab(element)) {
            return;
        }
        Bounds bounds = element.bounds();
        Color color = selected ? SELECTED : OUTLINE;
        double size = selected ? SELECTED_WIDTH : OUTLINE_WIDTH;
        double u = Math.min(bounds.width() / 2, size / screen.width());
        double v = Math.min(bounds.height() / 2, size / screen.height());
        double front = selected ? depth : depth - LAYER_DEPTH / 4;
        for (Bounds edge : List.of(
                new Bounds(bounds.x(), bounds.y(), bounds.width(), v),
                new Bounds(bounds.x(), bounds.y() + bounds.height() - v, bounds.width(), v),
                new Bounds(bounds.x(), bounds.y() + v, u, bounds.height() - 2 * v),
                new Bounds(bounds.x() + bounds.width() - u, bounds.y() + v, u, bounds.height() - 2 * v))) {
            if (edge.width() > 0 && edge.height() > 0) {
                setVisible(background(edge, front, color), true);
            }
        }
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
        double width = 1.0 / screen.tabs().size();
        for (int i = 0; i < screen.tabs().size(); i++) {
            tabLabels.add(spawnLabel(new Bounds(i * width, 0,
                    width, ScreenDefinition.TAB_BAR_HEIGHT), ++layer * LAYER_DEPTH, true));
            share("tabs", tabLabels.get(i));
        }
        markerDepth = (layer + 1) * LAYER_DEPTH;
        if (designing()) {
            if (activeTab == null && !screen.tabs().isEmpty()) {
                activeTab = screen.tabs().getFirst().id();
            }
            spawnOutlines(markerDepth);
            markerDepth += LAYER_DEPTH * 2;
        }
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
                view.rows.get(i).floor = element.minScale() > 0 ? element.minScale() : TextFit.LIST_MIN_SCALE;
                share("list:" + element.key(), view.rows.get(i));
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
                Label label = spawnLabel(bounds, depth, false);
                if (element.minScale() > 0) {
                    label.floor = element.minScale();
                }
                labels.put(element.key(), label);
                if (element.fitGroup() != null) {
                    share("group:" + element.fitGroup(), label);
                }
            }
        }
    }

    private void share(String group, Label label) {
        label.grouped = true;
        fitGroups.computeIfAbsent(group, ignored -> new ArrayList<>()).add(label);
    }

    /** Gives the visible labels of each group the smallest scale any of them needs. */
    private void shareScales() {
        for (List<Label> group : fitGroups.values()) {
            float shared = (float) TextFit.MAX_SCALE;
            for (Label label : group) {
                if (label.shown) {
                    shared = Math.min(shared, Math.min(label.natural, label.reserved));
                }
            }
            for (Label label : group) {
                if (label.shown) {
                    resize(label, shared);
                }
            }
        }
    }

    private Label spawnLabel(Bounds bounds, double depth, boolean fitted) {
        double width = bounds.width() * screen.width();
        double height = bounds.height() * screen.height();
        float scale = (float) Math.min(1, Math.min(width / 0.2, height / 0.28));
        int lineWidth = Math.max(1, (int) Math.ceil(width / (scale * TextFit.PIXEL)));
        var display = spawn(bounds.x() + bounds.width() / 2, bounds.y() + bounds.height() / 2, depth,
                scale, scale, lineWidth, TRANSPARENT, Component.empty(), !fitted);
        var label = new Label(display, Component.empty(), width, height);
        label.bounds = bounds;
        return label;
    }

    private TextDisplay background(Bounds bounds, double depth, Color color) {
        // Measured on the 1.21.4 client, see TextFit: the quad is one pixel larger than a space and off-centre.
        var quad = TextFit.backdrop(bounds.width() * screen.width(), bounds.height() * screen.height());
        TextDisplay display = spawn(bounds.x() + bounds.width() / 2, bounds.y() + bounds.height() / 2, depth,
                quad.scaleX(), quad.scaleY(), 64, color, Component.space(), false);
        Transformation transform = display.getTransformation();
        display.setTransformation(new Transformation(new Vector3f(quad.offsetX(), quad.offsetY(), 0),
                transform.getLeftRotation(), new Vector3f(quad.scaleX(), quad.scaleY(), 1), transform.getRightRotation()));
        return display;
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
        scale(entity, sx, sy, 1);
    }

    /** Text grows upwards from the entity, so the block is moved down by half its height to stay centred. */
    private static void scale(TextDisplay entity, float sx, float sy, int lines) {
        Transformation transform = entity.getTransformation();
        entity.setTransformation(new Transformation(new Vector3f(0, (float) (-TextFit.blockHeight(lines) / 2 * TextFit.PIXEL) * sy, 0),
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
            Element target = modals.get(open);
            if (target != null && onTab(target)) {
                modal = target;
            }
        } else if (modal != null && ("true".equals(close) || modal.key().equals(close))) {
            modal = null;
        }
    }

    Optional<Element> target(ScreenGeometry.Point point, Predicate<Condition> test) {
        if (overTabBar(point)) {
            return Optional.empty();
        }
        return screen.elementAt(point, modal, element -> onTab(element)
                && test.test(element.visible()) && test.test(element.enabled()));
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
            if (onTab(element) && element.key().equals(key) && element.widget() instanceof ScrollList list
                    && test.test(element.visible()) && test.test(element.enabled())) {
                ListView view = lists.get(key);
                int entries = visibleEntries(list, test).size();
                int offset = WidgetMath.offset(view.offset, entries, list.rowsVisible());
                view.offset = WidgetMath.offset(offset + direction, entries, list.rowsVisible());
                return;
            }
        }
    }

    List<Entry> visibleEntries(ScrollList list, Predicate<Condition> test) {
        var entries = list.panelCatalog() && viewer.hasPermission("vibecore.admin.panel")
                ? java.util.stream.Stream.concat(list.entries().stream(), panelEntries.stream())
                : list.entries().stream();
        return entries.filter(entry -> test.test(entry.visible())).toList();
    }

    private List<Entry> viewport(ScrollList list, ListView view, Predicate<Condition> test) {
        return WidgetMath.viewport(visibleEntries(list, test), view.offset, list.rowsVisible());
    }

    boolean active(Element element, Predicate<Condition> test) {
        return screen.layer(modal).contains(element) && onTab(element)
                && test.test(element.visible()) && test.test(element.enabled());
    }

    boolean onTab(Element element) {
        return ScreenDefinition.onTab(element, activeTab) && (element.tab() == null
                || screen.tabs().stream().anyMatch(tab -> tab.id().equals(activeTab) && allowed(tab)));
    }

    private boolean allowed(ScreenDefinition.Tab tab) {
        return preview != null || tab.permission() == null || viewer.hasPermission(tab.permission());
    }

    boolean overTabBar(ScreenGeometry.Point point) {
        return modal == null && ScreenDefinition.tabIndex(point, screen.tabs().size()) >= 0
                && screen.tabs().stream().anyMatch(this::allowed);
    }

    String tabAt(ScreenGeometry.Point point) {
        if (!overTabBar(point)) {
            return null;
        }
        var tab = screen.tabs().get(ScreenDefinition.tabIndex(point, screen.tabs().size()));
        return allowed(tab) ? tab.id() : null;
    }

    void selectTab(String id) {
        if (!Objects.equals(activeTab, id) && screen.tabs().stream().anyMatch(tab -> tab.id().equals(id)
                && allowed(tab))) {
            activeTab = id;
            modal = null;
        }
    }

    void stepTab(int direction) {
        var ids = screen.tabs().stream().filter(this::allowed).map(ScreenDefinition.Tab::id).toList();
        if (!ids.isEmpty()) {
            int index = activeTab == null ? -1 : ids.indexOf(activeTab);
            selectTab(ids.get(index < 0 ? 0 : Math.floorMod(index + direction, ids.size())));
        }
    }

    private void drawTabs(ScreenGeometry.Point point) {
        if (activeTab == null || screen.tabs().stream().noneMatch(tab -> tab.id().equals(activeTab) && allowed(tab))) {
            if (activeTab != null) {
                modal = null;
            }
            activeTab = null;
            stepTab(1);
        }
        String hover = tabAt(point);
        if (!Objects.equals(hover, hoveredTab)) {
            selectTab(hover);
            hoveredTab = hover;
        }
        for (int i = 0; i < tabLabels.size(); i++) {
            var tab = screen.tabs().get(i);
            Label label = tabLabels.get(i);
            boolean visible = modal == null && allowed(tab);
            if (visible) {
                Component title = render((tab.icon().isEmpty() ? "" : tab.icon() + " ") + tab.label());
                boolean selected = tab.id().equals(activeTab);
                if (selected != label.selected) {
                    label.display.setBackgroundColor(selected ? MODAL_BACKGROUND : TRANSPARENT);
                    label.selected = selected;
                }
                fit(label, title);
                reserve(label, title, title);
            }
            show(label, visible);
        }
    }

    void draw(Predicate<Condition> test, ScreenGeometry.Point point) {
        if (!tabLabels.isEmpty()) {
            drawTabs(point);
        }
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
        shareScales();
        showTooltip(hovered == null ? null : hoveredLabel(hovered));
    }

    private Label hoveredLabel(Hit hovered) {
        Element element = hovered.element();
        if (element.widget() instanceof ScrollList) {
            ListView view = lists.get(element.key());
            int row = view.drawn.indexOf(hovered.entry());
            return row < 0 ? null : view.rows.get(row);
        }
        return labels.get(element.key());
    }

    /** Shows the whole text of a shortened label above it, or below when there is no room above. */
    private void showTooltip(Label label) {
        if (label == null || !label.shown || !label.truncated) {
            if (tooltipOf != null) {
                setVisible(tooltip, false);
                tooltipOf = null;
            }
            return;
        }
        if (label == tooltipOf && label.text.equals(tooltipText)) {
            return;
        }
        var fit = TextFit.fit(PlainTextComponentSerializer.plainText().serialize(label.text), bold(label.text),
                screen.width() * 0.96, screen.height() * 0.4, TOOLTIP_SCALE);
        Component shown = fit.shortened() || fit.breakSpace() > 0
                ? Component.text(fit.text()).color(color(label.text)) : label.text;
        double halfWidth = TextFit.widest(fit.lines(), bold(label.text)) * TextFit.PIXEL * fit.scale()
                / screen.width() / 2;
        double height = TextFit.blockHeight(fit.lines().size()) * TextFit.PIXEL * fit.scale() / screen.height();
        Bounds cell = label.bounds;
        double u = Math.clamp(cell.x() + cell.width() / 2, Math.min(halfWidth, 0.5), Math.max(1 - halfWidth, 0.5));
        double above = cell.y() - height / 2 - 0.01;
        double v = above - height / 2 >= 0 ? above : cell.y() + cell.height() + height / 2 + 0.01;
        double depth = markerDepth - LAYER_DEPTH / 2;
        if (tooltip == null) {
            tooltip = spawn(u, v, depth, 1, 1, fit.lineWidth(), TOOLTIP_BACKGROUND, shown, true);
        } else {
            tooltip.teleport(location(u, v, depth));
            tooltip.text(shown);
            tooltip.setLineWidth(fit.lineWidth());
        }
        scale(tooltip, (float) fit.scale(), (float) fit.scale(), fit.lines().size());
        setVisible(tooltip, true);
        tooltipOf = label;
        tooltipText = label.text;
    }

    private void drawElement(Element element, boolean active, Hit hovered, Predicate<Condition> test) {
        boolean shown = active && onTab(element) && (designing() || test.test(element.visible()));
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
                    fit(label, widgetText(element.widget(), focused));
                    if (label.grouped) {
                        reserve(label, widgetText(element.widget(), false), widgetText(element.widget(), true));
                    }
                }
            }
        }
        if (label != null) {
            show(label, shown);
        }
    }

    Component widgetText(Widget widget, boolean focused) {
        return switch (widget) {
            case ScreenDefinition.TextInput input -> render(input.text().replace("{value}",
                    "<var:" + input.variable() + ">"));
            case Button button -> render(focused ? button.hoverText() : button.text());
            case ScreenDefinition.Label label -> render(label.text());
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
            fit(track, bar(fraction, slider, hover));
            if (caption != null) {
                fit(caption, render(template.replace("{percent}", Math.round(fraction * 100) + "%")));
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
            fit(indicator, row(position, NamedTextColor.GRAY));
        }
        for (int i = 0; i < view.rows.size(); i++) {
            Label label = view.rows.get(i);
            if (i < rows.size()) {
                Entry entry = rows.get(i);
                boolean focus = entry == hovered;
                NamedTextColor color = focus ? NamedTextColor.YELLOW
                        : test.test(entry.enabled()) ? NamedTextColor.WHITE : NamedTextColor.GRAY;
                String normal = PlainTextComponentSerializer.plainText().serialize(render(entry.button().text()));
                String hover = PlainTextComponentSerializer.plainText().serialize(render(entry.button().hoverText()));
                fit(label, row(focus ? hover : normal, color));
                reserve(label, row(normal, color), row(hover, color));
            }
            show(label, i < rows.size());
        }
        view.drawn = rows;
    }

    private static Component row(String text, NamedTextColor color) {
        String singleLine = text.codePoints().limit(256).collect(StringBuilder::new,
                (line, cp) -> line.appendCodePoint(cp != '\n' && (Character.isWhitespace(cp) || Character.isISOControl(cp))
                        ? ' ' : cp),
                StringBuilder::append).toString();
        return Component.text(singleLine, color);
    }

    /** Sets a label's text and fits it into the label's rectangle on the client. */
    private static void fit(Label label, Component text) {
        if (text.equals(label.text)) {
            return;
        }
        label.text = text;
        if (label.width <= 0) {
            label.display.text(text);
            return;
        }
        var fit = measure(label, text);
        Component shown = text;
        if (fit.shortened()) {
            shown = Component.text(fit.text()).color(color(text));
        } else if (fit.breakSpace() > 0) {
            // Break at the chosen space and keep the colours of the original text.
            var counter = new java.util.concurrent.atomic.AtomicInteger();
            shown = text.replaceText(config -> config.matchLiteral(" ").replacement((match, builder) ->
                    counter.incrementAndGet() == fit.breakSpace() ? Component.newline() : builder));
        }
        label.display.text(shown);
        label.display.setLineWidth(fit.lineWidth());
        label.truncated = fit.shortened();
        label.lines = fit.lines().size();
        label.natural = (float) fit.scale();
        label.applied = 0;
        if (!label.grouped) {
            resize(label, label.natural);
        }
    }

    /** Keeps a group's scale steady while hovering by also measuring the text a label can switch to. */
    private static void reserve(Label label, Component normal, Component hover) {
        if (!normal.equals(label.normal) || !hover.equals(label.hover)) {
            label.normal = normal;
            label.hover = hover;
            label.reserved = (float) Math.min(measure(label, normal).scale(), measure(label, hover).scale());
        }
    }

    private static TextFit.Result measure(Label label, Component text) {
        return TextFit.fit(PlainTextComponentSerializer.plainText().serialize(text), bold(text),
                label.width, label.height, TextFit.MAX_SCALE, label.floor);
    }

    private static void resize(Label label, float scale) {
        if (scale != label.applied) {
            scale(label.display, scale, scale, label.lines);
            label.applied = scale;
        }
    }

    private static boolean bold(Component component) {
        return component.style().decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE
                || component.children().stream().anyMatch(CursorSession::bold);
    }

    private static TextColor color(Component component) {
        if (component.color() != null) {
            return component.color();
        }
        return component.children().stream().map(CursorSession::color).filter(Objects::nonNull).findFirst().orElse(null);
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
        private final double width;
        private final double height;
        private Component text;
        private boolean shown;
        private boolean selected;
        private boolean grouped;
        private boolean truncated;
        private double floor = TextFit.MIN_SCALE;
        private Bounds bounds;
        private int lines = 1;
        private float natural = (float) TextFit.MAX_SCALE;
        private float reserved = (float) TextFit.MAX_SCALE;
        private float applied;
        private Component normal;
        private Component hover;

        private Label(TextDisplay display, Component text) {
            this(display, text, 0, 0);
        }

        private Label(TextDisplay display, Component text, double width, double height) {
            this.display = display;
            this.text = text;
            this.width = width;
            this.height = height;
        }
    }

    private static final class ListView {
        private final List<Label> rows = new ArrayList<>();
        private int offset;
        private List<Entry> drawn = List.of();
    }
}
