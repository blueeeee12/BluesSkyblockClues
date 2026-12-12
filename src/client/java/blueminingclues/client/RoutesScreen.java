package blueminingclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Pop-up list of saved routes, drawn on top of the settings menu
public class RoutesScreen extends Screen {
    private static final int WIDTH = 360;
    private static final int ROW = 18;

    private record Area(int x, int y, int w, Runnable click) {}

    // point is -1 for the route's own row
    private record Line(Waypoints.Route route, int point) {}

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private final Set<Waypoints.Route> open = new HashSet<>();
    private EditBox name;
    private Waypoints.Route deleting;
    private Waypoints.Route renaming;
    private int scroll = 0;

    public RoutesScreen(Screen parent) {
        super(Component.literal("Saved routes"));
        this.parent = parent;
    }

    private int panelX() {
        return (width - WIDTH) / 2;
    }

    private int visible() {
        return Math.clamp((height - 110) / ROW, 1, 10);
    }

    private int panelHeight() {
        return 98 + visible() * ROW;
    }

    private int panelY() {
        return Math.max(5, (height - panelHeight()) / 2);
    }

    private List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        for (Waypoints.Route route : Waypoints.routes) {
            lines.add(new Line(route, -1));
            if (!open.contains(route)) continue;
            for (int i = 0; i < route.points.size(); i++) lines.add(new Line(route, i));
        }
        return lines;
    }

    @Override
    protected void init() {
        String typed = name == null ? "" : name.getValue();
        name = new EditBox(font, panelX() + 10, panelY() + 26 + visible() * ROW, 180, 16,
                Component.literal("Route name"));
        name.setMaxLength(30);
        name.setHint(Component.literal("Route name"));
        name.setValue(typed);
        addRenderableWidget(name);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // Keep the settings menu visible but dimmed behind the pop-up
        if (parent != null) parent.extractRenderState(graphics, -1, -1, delta);
        graphics.nextStratum();
        graphics.fill(0, 0, width, height, 0x90000000);

        Settings s = Settings.get();
        int x = panelX();
        int y = panelY();
        int text = 0xFF000000 | s.textColor;
        areas.clear();

        graphics.fill(x - 1, y - 1, x + WIDTH + 1, y + panelHeight() + 1, 0xFF000000 | s.accentColor);
        graphics.fill(x, y, x + WIDTH, y + panelHeight(), 0xFF000000 | s.panelColor);
        graphics.text(font, title, x + 10, y + 8, text, false);
        graphics.text(font, "You are in: " + (Stats.area().isEmpty() ? "unknown" : Stats.area()),
                x + 110, y + 8, text, false);
        button(graphics, x + WIDTH - 24, y + 4, 18, "X", false, this::onClose);

        List<Line> lines = lines();
        scroll = Math.clamp(scroll, 0, Math.max(0, lines.size() - visible()));
        for (int i = 0; i < visible() && i + scroll < lines.size(); i++) {
            Line line = lines.get(i + scroll);
            Waypoints.Route route = line.route();
            int rowY = y + 22 + i * ROW;

            if (line.point() >= 0) {
                Waypoints.Point p = route.points.get(line.point());
                boolean next = route.current % route.points.size() == line.point();
                graphics.text(font, (line.point() + 1) + ".  x " + p.x() + "   y " + p.y() + "   z " + p.z()
                        + (next ? "   < next" : ""), x + 34, rowY + 4, next ? 0xFF000000 | s.accentColor : text, false);
                continue;
            }

            boolean expanded = open.contains(route);
            String label = route.name + " (" + route.points.size() + ") - " + Waypoints.islandName(route);
            button(graphics, x + 10, rowY, 15, expanded ? "v" : ">", expanded, () -> {
                if (!open.remove(route)) open.add(route);
            });
            button(graphics, x + 28, rowY, 162, label, Waypoints.routes.indexOf(route) == Waypoints.selected,
                    () -> Waypoints.selected = Waypoints.routes.indexOf(route));
            button(graphics, x + 193, rowY, 32, route.showAll ? "All" : "Seq", route.showAll, () -> {
                route.showAll = !route.showAll;
                Waypoints.save();
            });
            button(graphics, x + 228, rowY, 28, route.show ? "ON" : "OFF", route.show, () -> {
                route.show = !route.show;
                Waypoints.save();
            });
            button(graphics, x + 259, rowY, 48, "Rename", renaming == route, () -> {
                renaming = route;
                name.setValue(route.name);
                setFocused(name);
            });
            button(graphics, x + 310, rowY, 40, deleting == route ? "Sure?" : "Delete", false, () -> {
                if (deleting != route) {
                    deleting = route;
                    return;
                }
                if (renaming == route) stopRenaming();
                Waypoints.delete(route);
            });
        }
        if (Waypoints.routes.isEmpty()) {
            graphics.text(font, "No routes yet", x + 10, y + 28, text, false);
        }

        int bottom = y + 26 + visible() * ROW;
        if (renaming == null) {
            button(graphics, x + 196, bottom + 1, 75, "New route", false, () -> {
                Waypoints.create(name.getValue());
                name.setValue("");
            });
            button(graphics, x + 275, bottom + 1, 75, "Import", false, () -> {
                Waypoints.paste(name.getValue());
                name.setValue("");
            });
        } else {
            button(graphics, x + 196, bottom + 1, 75, "Save name", true, this::saveName);
            button(graphics, x + 275, bottom + 1, 75, "Cancel", false, this::stopRenaming);
        }
        button(graphics, x + 10, bottom + 24, 110, "Add point here", false, Waypoints::add);
        button(graphics, x + 125, bottom + 24, 110, "Remove last", false, Waypoints::removeLast);
        button(graphics, x + 240, bottom + 24, 110, "Copy route", false, Waypoints::copy);
        button(graphics, x + 10, bottom + 46, 167, "Set to this island", false, Waypoints::moveHere);
        button(graphics, x + 183, bottom + 46, 167, "Restart routes", false, Waypoints::restart);

        // Draws the name box
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void saveName() {
        Waypoints.rename(renaming, name.getValue());
        stopRenaming();
    }

    private void stopRenaming() {
        renaming = null;
        name.setValue("");
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, int w, String label,
                        boolean active, Runnable click) {
        Settings s = Settings.get();
        graphics.fill(x, y, x + w, y + 15, active ? 0xFF000000 | s.accentColor : 0xFF33323D);
        graphics.centeredText(font, font.plainSubstrByWidth(label, w - 4), x + w / 2, y + 4,
                0xFF000000 | s.textColor);
        areas.add(new Area(x, y, w, click));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (renaming != null && (event.key() == InputConstants.KEY_RETURN
                || event.key() == InputConstants.KEY_NUMPADENTER)) {
            saveName();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        for (Area area : areas) {
            if (event.x() >= area.x() && event.x() < area.x() + area.w()
                    && event.y() >= area.y() && event.y() < area.y() + 15) {
                area.click().run();
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, lines().size() - visible()));
        return true;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
