package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;

public class Crosshair {
    public static final String[] STYLES = {"Cross", "T shape", "Dot", "Circle", "Square", "Drawn"};
    public static final int DRAWN = 5;
    public static final int GRID = 21;

    private record Box(int x1, int y1, int x2, int y2) {}

    public static void init() {
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, delta) -> {
            if (!Settings.get().crosshair) original.extractRenderState(graphics, delta);
            else if (allowedHere()) drawCentered(graphics);
        });

        // Menus cover the HUD, so draw again on top of them
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof CrosshairDrawScreen) return;
            ScreenEvents.afterExtract(screen).register((current, graphics, mouseX, mouseY, delta) -> {
                Settings s = Settings.get();
                if (s.crosshair && s.crosshairMenus && client.level != null && allowedHere()) {
                    graphics.nextStratum();
                    drawCentered(graphics);
                }
            });
        });
    }

    // Called when the HUD is hidden
    public static void drawHidden(GuiGraphicsExtractor graphics) {
        Settings s = Settings.get();
        if (s.crosshair && s.crosshairHidden && allowedHere()) drawCentered(graphics);
    }

    // Whether your settings allow it in the current view
    private static boolean allowedHere() {
        Minecraft client = Minecraft.getInstance();
        Settings s = Settings.get();
        if (client.player == null) return false;
        var view = client.options.getCameraType();
        if (!view.isFirstPerson()) {
            if (view == CameraType.THIRD_PERSON_BACK ? !s.crosshairThirdBack : !s.crosshairThirdFront) return false;
        }
        if (client.player.isSpectator() && !s.crosshairSpectator && client.crosshairPickEntity == null) return false;
        return s.crosshairDebug
                || !client.debugEntries.isCurrentlyEnabled(DebugScreenEntries.THREE_DIMENSIONAL_CROSSHAIR);
    }

    private static void drawCentered(GuiGraphicsExtractor graphics) {
        var window = Minecraft.getInstance().getWindow();
        draw(graphics, window.getWidth() / 2f, window.getHeight() / 2f);
    }

    // x and y are in real screen pixels, so sizes don't change with GUI scale
    private static void draw(GuiGraphicsExtractor graphics, float x, float y) {
        float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(1 / scale);
        shape(graphics, Math.round(x), Math.round(y));
        pose.popMatrix();
    }

    // Draws it centred on a point in menu coordinates, for the preview
    public static void preview(GuiGraphicsExtractor graphics, int x, int y) {
        float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
        draw(graphics, x * scale, y * scale);
    }

    private static void shape(GuiGraphicsExtractor graphics, int cx, int cy) {
        Settings s = Settings.get();
        if (s.crosshairStyle == DRAWN) {
            drawn(graphics, cx, cy);
            return;
        }
        List<Box> boxes = boxes(cx, cy);
        int color = Colors.argb("crosshair");
        if (s.crosshairOutline) {
            int black = color & 0xFF000000;
            for (Box b : boxes) graphics.fill(b.x1() - 1, b.y1() - 1, b.x2() + 1, b.y2() + 1, black);
        }
        for (Box b : boxes) graphics.fill(b.x1(), b.y1(), b.x2(), b.y2(), color);
    }

    // Your own drawing, one square for each painted pixel
    private static void drawn(GuiGraphicsExtractor graphics, int cx, int cy) {
        Settings s = Settings.get();
        int[] pixels = s.crosshairPixels;
        if (pixels == null || pixels.length != GRID * GRID) return;
        int size = s.crosshairPixelSize;
        int main = Colors.argb("crosshair");
        int alpha = main & 0xFF000000;
        int startX = cx - size / 2 - GRID / 2 * size;
        int startY = cy - size / 2 - GRID / 2 * size;

        // All the outlines go first so they never cover a neighbour
        for (int pass = s.crosshairOutline ? 0 : 1; pass < 2; pass++) {
            // A new layer, or the game can sort an outline on top of the pixel beside it
            if (pass == 1) graphics.nextStratum();
            for (int i = 0; i < pixels.length; i++) {
                if (pixels[i] == 0) continue;
                int x = startX + i % GRID * size;
                int y = startY + i / GRID * size;
                if (pass == 0) graphics.fill(x - 1, y - 1, x + size + 1, y + size + 1, alpha);
                else graphics.fill(x, y, x + size, y + size, pixels[i] == 1 ? main : alpha | pixels[i] & 0xFFFFFF);
            }
        }
    }

    // Paints the last built-in shape onto the editor's grid
    public static void copyShape(int[] pixels) {
        Settings s = Settings.get();
        int style = s.crosshairStyle;
        if (style == DRAWN) s.crosshairStyle = 0;
        Arrays.fill(pixels, 0);
        for (Box b : boxes(GRID / 2, GRID / 2)) {
            for (int y = Math.max(0, b.y1()); y < Math.min(GRID, b.y2()); y++) {
                for (int x = Math.max(0, b.x1()); x < Math.min(GRID, b.x2()); x++) pixels[y * GRID + x] = 1;
            }
        }
        s.crosshairStyle = style;
    }

    private static List<Box> boxes(int cx, int cy) {
        Settings s = Settings.get();
        int size = s.crosshairSize;
        int gap = s.crosshairGap;
        int thick = s.crosshairThickness;
        int left = cx - thick / 2;
        int top = cy - thick / 2;
        List<Box> boxes = new ArrayList<>();

        switch (s.crosshairStyle) {
            case 0, 1 -> {
                boxes.add(new Box(cx - gap - size, top, cx - gap, top + thick));
                boxes.add(new Box(cx + gap, top, cx + gap + size, top + thick));
                boxes.add(new Box(left, cy + gap, left + thick, cy + gap + size));
                if (s.crosshairStyle == 0) boxes.add(new Box(left, cy - gap - size, left + thick, cy - gap));
            }
            case 2 -> boxes.add(new Box(cx - size / 2, cy - size / 2, cx - size / 2 + size, cy - size / 2 + size));
            case 3 -> {
                double inner = size - thick / 2.0;
                double outer = size + thick / 2.0;
                for (int dy = -size - thick; dy <= size + thick; dy++) {
                    int start = Integer.MIN_VALUE;
                    // Joins neighbouring pixels into one strip
                    for (int dx = -size - thick; dx <= size + thick + 1; dx++) {
                        double distance = Math.hypot(dx + 0.5, dy + 0.5);
                        boolean inside = distance >= inner && distance < outer;
                        if (inside && start == Integer.MIN_VALUE) start = dx;
                        if (!inside && start != Integer.MIN_VALUE) {
                            boxes.add(new Box(cx + start, cy + dy, cx + dx, cy + dy + 1));
                            start = Integer.MIN_VALUE;
                        }
                    }
                }
            }
            default -> {
                boxes.add(new Box(cx - size, cy - size, cx + size, cy - size + thick));
                boxes.add(new Box(cx - size, cy + size - thick, cx + size, cy + size));
                boxes.add(new Box(cx - size, cy - size + thick, cx - size + thick, cy + size - thick));
                boxes.add(new Box(cx + size - thick, cy - size + thick, cx + size, cy + size - thick));
            }
        }
        if (s.crosshairDot) boxes.add(new Box(left, top, left + thick, top + thick));
        return boxes;
    }
}
