package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.runtime.ModuleContext;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.world.PlayerWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
    private final ModuleContext context;
    private final Player viewer;
    private final ScreenDefinition screen;
    private final UUID id = UUID.randomUUID();
    private final World anchorWorld;
    private final ScreenGeometry geometry;
    private final PlayerWorld world;
    private final VariableContext variables;
    private final VariableStore store;
    private final List<TextDisplay> entities = new ArrayList<>();
    private final Map<ScreenDefinition.Element, Label> labels = new HashMap<>();
    private TextDisplay marker;
    private ScreenGeometry.Point markerPoint;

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
            // A space occupies four font pixels. Vanilla adds a one-pixel margin on each side.
            float sx = (float) (screen.width() / (6 * 0.025));
            float sy = (float) (screen.height() / (11 * 0.025));
            TextDisplay panel = spawn(0.5, 0.5, 0, sx, sy, 64,
                    Color.fromARGB(screen.background()), Component.space(), false);
            viewer.showEntity(context.plugin(), panel);
        }
        int layer = 0;
        for (ScreenDefinition.Element element : screen.elements()) {
            double width = element.width() * screen.width();
            float scale = (float) Math.min(1, Math.min(width / 0.2, element.height() * screen.height() / 0.28));
            int lineWidth = Math.max(1, (int) (width / (scale * 0.025)));
            TextDisplay display = spawn(element.x() + element.width() / 2, element.y() + element.height() / 2,
                    ++layer * LAYER_DEPTH, scale, scale, lineWidth, TRANSPARENT, Component.empty(), true);
            labels.put(element, new Label(display));
        }
        marker = spawn(0.5, 0.5, markerDepth(), 0.5f, 0.5f, 64, TRANSPARENT,
                Component.text("+", NamedTextColor.YELLOW), true);
    }

    private double markerDepth() {
        return (screen.elements().size() + 1) * LAYER_DEPTH;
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
            Transformation transform = entity.getTransformation();
            entity.setTransformation(new Transformation(new Vector3f(0, -0.1125f * sy, 0),
                    transform.getLeftRotation(), new Vector3f(sx, sy, 1), transform.getRightRotation()));
        });
    }

    void draw(List<ScreenDefinition.Element> visible, ScreenDefinition.Element hovered, ScreenGeometry.Point hit) {
        for (ScreenDefinition.Element element : screen.elements()) {
            Label label = labels.get(element);
            boolean shown = visible.contains(element);
            if (shown) {
                Component text = render(element.equals(hovered) ? element.hoverText() : element.text());
                if (!text.equals(label.text)) {
                    label.display.text(text);
                    label.text = text;
                }
            }
            if (shown != label.shown) {
                setVisible(label.display, shown);
                label.shown = shown;
            }
        }
        if (!Objects.equals(hit, markerPoint)) {
            if (hit != null) {
                marker.teleport(location(hit.u(), hit.v(), markerDepth()));
            }
            if ((hit == null) != (markerPoint == null)) {
                setVisible(marker, hit != null);
            }
            markerPoint = hit;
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
        private Component text = Component.empty();
        private boolean shown;

        private Label(TextDisplay display) {
            this.display = display;
        }
    }
}
