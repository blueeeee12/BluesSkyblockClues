package bluesskyblockclues.client;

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
    private static final int ROW = 21;

    private record Area(int x, int y, int w, int h, Runnable click) {}

    // point is -1 for the route's own row
    private record Line(Waypoints.Route route, int point) {}

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private final Set<Waypoints.Route> open = new HashSet<>();
    private EditBox name;
    private Waypoints.Route deleting;
    private Waypoints.Route renaming;
    // The point being dragged to a new place, or null
    private Line dragging;
    private int scroll = 0;
    private int mouseX;
    private int mouseY;

    public RoutesScreen(Screen parent) {
        super(Component.literal("Saved routes"));
        this.parent = parent;
    }

    private int panelX() {
        return (width - WIDTH) / 2;
    }

    private int visible() {
        return Math.clamp((height - 124) / ROW, 1, 10);
    }

    private int panelHeight() {
        return 112 + visible() * ROW;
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
        name = new EditBox(font, panelX() + 16, panelY() + 40 + visible() * ROW, 174, 12,
                Component.literal("Route name"));
        name.setBordered(false);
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

        this.mouseX = mouseX;
        this.mouseY = mouseY;
        Settings s = Settings.get();
        int x = panelX();
        int y = panelY();
        int text = 0xFF000000 | s.textColor;
        int faded = 0x99000000 | s.textColor;
        areas.clear();

        Ui.panel(graphics, x, y, WIDTH, panelHeight(), title.getString());
        String where = Stats.area().isEmpty() ? "Unknown area" : Stats.area();
        int chip = font.width(where) + 12;
        Ui.box(graphics, x + WIDTH - 34 - chip, y + 6, chip, 14, 0x30000000 | s.accentColor);
        graphics.text(font, where, x + WIDTH - 28 - chip, y + 9, text, false);
        button(graphics, x + WIDTH - 24, y + 6, 16, 14, "x", Ui.PLAIN, this::onClose);

        List<Line> lines = lines();
        scroll = Math.clamp(scroll, 0, Math.max(0, lines.size() - visible()));
        for (int i = 0; i < visible() && i + scroll < lines.size(); i++) {
            Line line = lines.get(i + scroll);
            Waypoints.Route route = line.route();
            int rowY = y + Ui.HEADER + 3 + i * ROW;

            if (line.point() >= 0) {
                Waypoints.Point p = route.points.get(line.point());
                boolean next = route.current % route.points.size() == line.point();
                // A guide line down the side, with a dot for each point
                graphics.fill(x + 24, rowY - 2, x + 25, rowY + ROW - 2, 0x50000000 | s.accentColor);
                Ui.box(graphics, x + 21, rowY + 6, 7, 7,
                        0xFF000000 | (next ? s.accentColor : Colors.rgb("menuOff")));
                graphics.text(font, "#" + (line.point() + 1), x + 36, rowY + 6, faded, false);
                graphics.text(font, p.x() + ", " + p.y() + ", " + p.z(), x + 62, rowY + 6, next ? text : faded, false);
                if (next) graphics.text(font, "next", x + 190, rowY + 6, 0xFF000000 | s.accentColor, false);
                int index = line.point();
                button(graphics, x + 300, rowY + 2, 22, 15, "\u25B2", Ui.PLAIN,
                        () -> Waypoints.move(route, index, index - 1));
                button(graphics, x + 326, rowY + 2, 22, 15, "\u25BC", Ui.PLAIN,
                        () -> Waypoints.move(route, index, index + 1));
                // The rest of the row picks the point up
                areas.add(new Area(x + 8, rowY, 288, ROW - 2, () -> dragging = line));
                if (dragging != null && dragging.route() == route) {
                    if (dragging.point() == index) {
                        graphics.outline(x + 30, rowY + 1, 265, ROW - 4, 0xFF000000 | s.accentColor);
                    } else if (Ui.over(mouseX, mouseY, x + 8, rowY, WIDTH - 16, ROW)) {
                        // Where it will land
                        int edge = dragging.point() < index ? rowY + ROW - 3 : rowY - 1;
                        graphics.fill(x + 30, edge, x + 295, edge + 2, 0xFF000000 | s.accentColor);
                    }
                }
                continue;
            }

            boolean expanded = open.contains(route);
            boolean selected = Waypoints.routes.indexOf(route) == Waypoints.selected;
            Runnable select = () -> Waypoints.selected = Waypoints.routes.indexOf(route);
            Ui.card(graphics, x + 8, rowY, WIDTH - 16, ROW - 2,
                    selected || Ui.over(mouseX, mouseY, x + 8, rowY, WIDTH - 16, ROW - 2));
            if (selected) Ui.box(graphics, x + 8, rowY + 2, 3, ROW - 6, 0xFF000000 | s.accentColor);
            button(graphics, x + 14, rowY + 2, 14, 15, expanded ? "-" : "+", Ui.PLAIN, () -> {
                if (!open.remove(route)) open.add(route);
            });
            String label = font.plainSubstrByWidth(route.name, 100);
            graphics.text(font, label, x + 34, rowY + 6, text, false);
            String details = route.points.size() + " - " + Waypoints.islandName(route);
            graphics.text(font, font.plainSubstrByWidth(details, 182 - 40 - font.width(label)),
                    x + 40 + font.width(label), rowY + 6, faded, false);
            areas.add(new Area(x + 32, rowY, 154, ROW - 2, select));

            button(graphics, x + 190, rowY + 2, 30, 15, route.showAll ? "All" : "Seq", Ui.PLAIN, () -> {
                route.showAll = !route.showAll;
                Waypoints.save();
            });
            button(graphics, x + 223, rowY + 2, 28, 15, route.show ? "ON" : "OFF", route.show ? Ui.ON : Ui.PLAIN, () -> {
                route.show = !route.show;
                Waypoints.save();
            });
            button(graphics, x + 254, rowY + 2, 48, 15, "Rename", renaming == route ? Ui.ON : Ui.PLAIN, () -> {
                renaming = route;
                name.setValue(route.name);
                setFocused(name);
            });
            button(graphics, x + 305, rowY + 2, 43, 15, deleting == route ? "Sure?" : "Delete",
                    deleting == route ? Ui.DANGER : Ui.PLAIN, () -> {
                        if (deleting != route) {
                            deleting = route;
                            return;
                        }
                        if (renaming == route) stopRenaming();
                        Waypoints.delete(route);
                    });
        }
        if (Waypoints.routes.isEmpty()) {
            graphics.centeredText(font, "No routes yet. Name one below and press New route.",
                    x + WIDTH / 2, y + Ui.HEADER + 16, faded);
        }

        int bottom = y + 34 + visible() * ROW;
        graphics.fill(x + 8, bottom - 3, x + WIDTH - 8, bottom - 2, 0x40000000 | s.accentColor);
        Ui.field(graphics, x + 10, bottom + 2, 182, 18, name.isFocused());
        if (renaming == null) {
            button(graphics, x + 196, bottom + 2, 75, 18, "New route", Ui.ON, () -> {
                Waypoints.create(name.getValue());
                name.setValue("");
            });
            button(graphics, x + 275, bottom + 2, 75, 18, "Import", Ui.PLAIN, () -> {
                Waypoints.paste(name.getValue());
                name.setValue("");
            });
        } else {
            button(graphics, x + 196, bottom + 2, 75, 18, "Save name", Ui.ON, this::saveName);
            button(graphics, x + 275, bottom + 2, 75, 18, "Cancel", Ui.PLAIN, this::stopRenaming);
        }
        button(graphics, x + 10, bottom + 26, 110, 18, "Add point here", Ui.PLAIN, Waypoints::add);
        button(graphics, x + 125, bottom + 26, 110, 18, "Remove last", Ui.PLAIN, Waypoints::removeLast);
        button(graphics, x + 240, bottom + 26, 110, 18, "Copy route", Ui.PLAIN, Waypoints::copy);
        button(graphics, x + 10, bottom + 48, 110, 18, "Copy Waypointer", Ui.PLAIN, Waypoints::copyWaypointer);
        button(graphics, x + 125, bottom + 48, 110, 18, "Set to this island", Ui.PLAIN, Waypoints::moveHere);
        button(graphics, x + 240, bottom + 48, 110, 18, "Restart routes", Ui.PLAIN, Waypoints::restart);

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

    private void button(GuiGraphicsExtractor graphics, int x, int y, int w, int h, String label,
                        int style, Runnable click) {
        Ui.button(graphics, x, y, w, h, label, style, mouseX, mouseY);
        areas.add(new Area(x, y, w, h, click));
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
                    && event.y() >= area.y() && event.y() < area.y() + area.h()) {
                area.click().run();
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging == null) return super.mouseReleased(event);
        int row = (int) Math.floor((event.y() - panelY() - Ui.HEADER - 3) / ROW);
        List<Line> lines = lines();
        if (row >= 0 && row < visible() && row + scroll < lines.size()) {
            Line target = lines.get(row + scroll);
            if (target.route() == dragging.route() && target.point() >= 0) {
                Waypoints.move(dragging.route(), dragging.point(), target.point());
            }
        }
        dragging = null;
        return true;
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
