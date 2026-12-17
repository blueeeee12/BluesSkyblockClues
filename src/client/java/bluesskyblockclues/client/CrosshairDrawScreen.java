package bluesskyblockclues.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Paint your own crosshair pixel by pixel
public class CrosshairDrawScreen extends Screen {
    private static final int N = Crosshair.GRID;
    // 1 means "use the crosshair color", so it follows the color wheel and rainbow
    private static final int[] PALETTE = {1, 0xFFFFFFFF, 0xFF101010, 0xFFFF3333, 0xFF55FF55,
            0xFF3388FF, 0xFFFFFF33, 0xFF33FFFF, 0xFFFF55FF};

    private record Area(int x, int y, int w, int h, Runnable click) {}

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private final Deque<int[]> history = new ArrayDeque<>();
    private int color = 1;
    private boolean mirror = true;
    private int lastCell = -1;

    public CrosshairDrawScreen(Screen parent) {
        super(Component.literal("Draw your crosshair"));
        this.parent = parent;
    }

    private int cell() {
        return Math.clamp((height - 46) / N, 4, 11);
    }

    private int left() {
        return (width - (N * cell() + 130)) / 2;
    }

    private int top() {
        return Math.max(22, (height - N * cell()) / 2);
    }

    private static int[] pixels() {
        Settings s = Settings.get();
        if (s.crosshairPixels == null || s.crosshairPixels.length != N * N) s.crosshairPixels = new int[N * N];
        return s.crosshairPixels;
    }

    private void remember() {
        history.push(pixels().clone());
        if (history.size() > 50) history.removeLast();
    }

    private void paint(double mx, double my, int value) {
        int col = (int) Math.floor((mx - left()) / cell());
        int row = (int) Math.floor((my - top()) / cell());
        if (col < 0 || row < 0 || col >= N || row >= N) return;
        set(col, row, value);
        if (mirror) {
            set(N - 1 - col, row, value);
            set(col, N - 1 - row, value);
            set(N - 1 - col, N - 1 - row, value);
        }
        // Drawing switches the crosshair to your drawing
        Settings.get().crosshairStyle = Crosshair.DRAWN;
        Settings.get().crosshair = true;
    }

    private static void set(int col, int row, int value) {
        pixels()[row * N + col] = value;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        Settings s = Settings.get();
        int cell = cell();
        int x = left();
        int y = top();
        int size = N * cell;
        int text = 0xFF000000 | s.textColor;
        areas.clear();

        graphics.fill(x - 8, y - 18, x + size + 134, y + size + 8, 0xF4000000 | s.panelColor);
        graphics.text(font, title, x, y - 13, text, false);

        // Checkerboard canvas with the middle lines marked
        int[] pixels = pixels();
        for (int row = 0; row < N; row++) {
            for (int col = 0; col < N; col++) {
                int back = (row + col) % 2 == 0 ? 0xFF2A2933 : 0xFF33323D;
                if (row == N / 2 || col == N / 2) back = 0xFF45435A;
                int px = x + col * cell;
                int py = y + row * cell;
                graphics.fill(px, py, px + cell, py + cell, back);
                int value = pixels[row * N + col];
                if (value != 0) graphics.fill(px, py, px + cell, py + cell, shown(value));
            }
        }

        int side = x + size + 8;
        for (int i = 0; i < PALETTE.length; i++) {
            int value = PALETTE[i];
            int bx = side + i % 5 * 24;
            int by = y + i / 5 * 18;
            if (value == color) graphics.fill(bx - 1, by - 1, bx + 21, by + 15, 0xFFFFFFFF);
            graphics.fill(bx, by, bx + 20, by + 14, shown(value));
            if (value == 1) graphics.centeredText(font, "M", bx + 10, by + 3, 0xFF000000);
            areas.add(new Area(bx, by, 20, 14, () -> color = value));
        }

        int row = y + 40;
        button(graphics, side, row, "Mirror: " + (mirror ? "ON" : "OFF"), () -> mirror = !mirror);
        button(graphics, side, row + 17, "Undo", () -> {
            if (!history.isEmpty()) s.crosshairPixels = history.pop();
        });
        button(graphics, side, row + 34, "Clear", () -> {
            remember();
            Arrays.fill(pixels(), 0);
        });
        button(graphics, side, row + 51, "Start from shape", () -> {
            remember();
            Crosshair.copyShape(pixels());
            s.crosshairStyle = Crosshair.DRAWN;
        });
        button(graphics, side, row + 68, "Pixel size: " + s.crosshairPixelSize,
                () -> s.crosshairPixelSize = s.crosshairPixelSize % 6 + 1);
        button(graphics, side, row + 85, "Done", this::onClose);

        // Actual size on dark and light, if there's room
        int previewY = row + 104;
        int bottom = y + size;
        if (bottom - previewY >= 20) {
            graphics.fill(side, previewY, side + 59, bottom, 0xFF2A3038);
            graphics.fill(side + 59, previewY, side + 118, bottom, 0xFF9DB8D8);
            graphics.enableScissor(side, previewY, side + 118, bottom);
            Crosshair.preview(graphics, side + 59, (previewY + bottom) / 2);
            graphics.disableScissor();
        }
        graphics.centeredText(font, "Left click draws, right click erases", width / 2, y + size + 12, 0xFFCCCCCC);
    }

    private static int shown(int value) {
        return value == 1 ? 0xFF000000 | Colors.rgb("crosshair") : value;
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, String label, Runnable click) {
        Settings s = Settings.get();
        graphics.fill(x, y, x + 118, y + 15, 0xFF33323D);
        graphics.centeredText(font, label, x + 59, y + 4, 0xFF000000 | s.textColor);
        areas.add(new Area(x, y, 118, 15, click));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x();
        double my = event.y();
        for (Area a : areas) {
            if (event.button() == 0 && mx >= a.x() && mx < a.x() + a.w() && my >= a.y() && my < a.y() + a.h()) {
                a.click().run();
                return true;
            }
        }
        if (event.button() > 1 || mx < left() || my < top()
                || mx >= left() + N * cell() || my >= top() + N * cell()) return false;
        remember();
        lastCell = event.button();
        paint(mx, my, event.button() == 0 ? color : 0);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (lastCell < 0) return false;
        // Fill in the gaps when the mouse moves fast
        int steps = (int) Math.ceil(Math.max(Math.abs(deltaX), Math.abs(deltaY)) / cell()) + 1;
        for (int i = 0; i < steps; i++) {
            paint(event.x() - deltaX * i / steps, event.y() - deltaY * i / steps, lastCell == 0 ? color : 0);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        lastCell = -1;
        return true;
    }

    @Override
    public void onClose() {
        Settings.save();
        minecraft.gui.setScreen(parent);
    }
}
