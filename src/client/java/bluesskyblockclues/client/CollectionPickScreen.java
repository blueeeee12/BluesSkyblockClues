package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Choose which collections show on screen
public class CollectionPickScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable click) {}

    private static String category = "Mining";
    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private int scroll;

    public CollectionPickScreen(Screen parent) {
        super(Component.literal("Collections to track"));
        this.parent = parent;
    }

    private int rows() {
        return Math.max(1, (height - 92) / 18);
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

        var all = Collections.entries().values();
        List<String> categories = all.stream().map(Collections.Entry::category).distinct().toList();
        int x = left;
        for (String name : categories) {
            int w = font.width(name) + 12;
            graphics.fill(x, 30, x + w, 45, name.equals(category) ? accent : 0xFF33323D);
            graphics.text(font, name, x + 6, 34, text, false);
            areas.add(new Area(x, 30, w, 15, () -> {
                category = name;
                scroll = 0;
            }));
            x += w + 4;
        }

        List<Collections.Entry> shown = all.stream().filter(e -> e.category().equals(category)).toList();
        scroll = Math.clamp(scroll, 0, Math.max(0, shown.size() - rows()));
        if (shown.isEmpty()) graphics.text(font, "Couldn't load the list from Hypixel yet", left, 56, text, false);

        int y = 52;
        for (var entry : shown.subList(scroll, Math.min(shown.size(), scroll + rows()))) {
            boolean on = s.trackedCollections.contains(entry.id());
            graphics.fill(left, y, left + 340, y + 16, on ? 0x66000000 | s.accentColor : 0xFF23222B);
            graphics.text(font, entry.name(), left + 6, y + 4, text, false);
            Long total = Collections.total(entry.id());
            String progress = total == null ? "not synced"
                    : total >= entry.max() ? "completed" : String.format("%,d / %,d", total, entry.max());
            graphics.text(font, progress, left + 140, y + 4,
                    total != null && total >= entry.max() ? Colors.argb("barDone") : 0xFFAAAAAA, false);
            graphics.text(font, on ? "Tracking" : "Track", left + 290, y + 4, on ? accent : text, false);
            areas.add(new Area(left, y, 340, 16, () -> {
                if (!s.trackedCollections.remove(entry.id())) s.trackedCollections.add(entry.id());
            }));
            y += 18;
        }

        graphics.fill(left, height - 32, left + 100, height - 16, 0xFF33323D);
        graphics.centeredText(font, "Done", left + 50, height - 28, text);
        areas.add(new Area(left, height - 32, 100, 16, this::onClose));
        if (shown.size() > rows()) graphics.text(font, "Scroll for more", left + 260, height - 28, 0xFFAAAAAA, false);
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
