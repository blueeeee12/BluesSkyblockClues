package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Lists the sounds you just heard so you can mute any of them
public class SoundsScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable click) {}

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private List<String> list = List.of();
    private int scroll;

    public SoundsScreen(Screen parent) {
        super(Component.literal("Recently heard sounds"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        refresh();
    }

    // Muted ones stay at the top; the rest only change when you press Refresh, so rows don't jump
    private void refresh() {
        List<String> all = new ArrayList<>(Settings.get().mutedSounds);
        for (String id : Sounds.recent()) {
            if (!all.contains(id)) all.add(id);
        }
        list = all;
    }

    private int rows() {
        return Math.max(1, (height - 76) / 18);
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, int w, String label, boolean on, Runnable click) {
        graphics.fill(x, y, x + w, y + 15, on ? 0xFF000000 | Settings.get().accentColor : 0xFF33323D);
        graphics.centeredText(font, label, x + w / 2, y + 4, 0xFF000000 | Settings.get().textColor);
        areas.add(new Area(x, y, w, 15, click));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        Settings s = Settings.get();
        int text = 0xFF000000 | s.textColor;
        int left = width / 2 - 170;
        areas.clear();

        graphics.fill(left - 8, 8, left + 348, height - 8, 0xF4000000 | s.panelColor);
        graphics.text(font, title, left, 16, text, false);

        scroll = Math.clamp(scroll, 0, Math.max(0, list.size() - rows()));
        if (list.isEmpty()) graphics.text(font, "Nothing yet. Play for a bit, then come back", left, 40, text, false);
        int y = 34;
        for (String id : list.subList(scroll, Math.min(list.size(), scroll + rows()))) {
            boolean muted = s.mutedSounds.contains(id);
            graphics.fill(left, y, left + 340, y + 16, 0xFF23222B);
            graphics.text(font, font.plainSubstrByWidth(id.replace("minecraft:", ""), 270), left + 6, y + 4, text, false);
            button(graphics, left + 284, y, 56, muted ? "Muted" : "Mute", muted, () -> Sounds.toggle(id));
            y += 18;
        }
        button(graphics, left, height - 32, 100, "Done", false, this::onClose);
        button(graphics, left + 108, height - 32, 100, "Refresh", false, this::refresh);
        if (list.size() > rows()) graphics.text(font, "Scroll for more", left + 260, height - 28, 0xFFAAAAAA, false);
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
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= (int) Math.signum(scrollY);
        return true;
    }

    @Override
    public void onClose() {
        Settings.save();
        minecraft.gui.setScreen(parent);
    }
}
