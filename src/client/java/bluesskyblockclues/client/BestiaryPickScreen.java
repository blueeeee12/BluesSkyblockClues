package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class BestiaryPickScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable click) {}

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private int scroll;

    public BestiaryPickScreen(Screen parent) {
        super(Component.literal("Bestiaries to track"));
        this.parent = parent;
    }

    private int rows() {
        return Math.max(1, (height - 76) / 18);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        Settings s = Settings.get();
        int text = 0xFF000000 | s.textColor;
        int accent = 0xFF000000 | s.accentColor;
        int left = width / 2 - 170;
        areas.clear();

        graphics.fill(left - 8, 8, left + 348, height - 8, 0xF4000000 | s.panelColor);
        graphics.text(font, title, left, 16, text, false);

        List<String> names = s.bestiaryProgress.keySet().stream().sorted().toList();
        scroll = Math.clamp(scroll, 0, Math.max(0, names.size() - rows()));
        if (names.isEmpty()) {
            graphics.text(font, "Open /bestiary and click into a category first", left, 40, text, false);
        }
        int y = 34;
        for (String name : names.subList(scroll, Math.min(names.size(), scroll + rows()))) {
            boolean on = s.trackedBestiary.contains(name);
            graphics.fill(left, y, left + 340, y + 16, on ? 0x66000000 | s.accentColor : 0xFF23222B);
            graphics.text(font, font.plainSubstrByWidth(Bestiary.describe(name), 270), left + 6, y + 4, text, false);
            graphics.text(font, on ? "Tracking" : "Track", left + 290, y + 4, on ? accent : text, false);
            areas.add(new Area(left, y, 340, 16, () -> {
                if (!s.trackedBestiary.remove(name)) s.trackedBestiary.add(name);
            }));
            y += 18;
        }

        graphics.fill(left, height - 32, left + 100, height - 16, 0xFF33323D);
        graphics.centeredText(font, "Done", left + 50, height - 28, text);
        areas.add(new Area(left, height - 32, 100, 16, this::onClose));
        if (names.size() > rows()) graphics.text(font, "Scroll for more", left + 260, height - 28, 0xFFAAAAAA, false);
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
