package blueminingclues.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Choose which rare drops spin the roulette
public class DropPickScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable click) {}

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private EditBox search;
    private String query = "";
    private int scroll;

    public DropPickScreen(Screen parent) {
        super(Component.literal("Roulette drops"));
        this.parent = parent;
        DropData.load();
    }

    @Override
    protected void init() {
        search = new EditBox(font, width / 2 - 170, 24, 340, 16, Component.literal("Search"));
        search.setHint(Component.literal("Search by drop or by mob..."));
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            scroll = 0;
        });
        addRenderableWidget(search);
        setInitialFocus(search);
    }

    List<DropData.Item> results() {
        String q = query.strip().toLowerCase();
        return DropData.items.values().stream()
                .filter(item -> item.name().toLowerCase().contains(q)
                        || item.from().stream().anyMatch(from -> from.toLowerCase().contains(q)))
                .toList();
    }

    void search(String text) {
        search.setValue(text);
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, int w, String label, Runnable click) {
        graphics.fill(x, y, x + w, y + 16, 0xFF33323D);
        graphics.centeredText(font, label, x + w / 2, y + 4, 0xFF000000 | Settings.get().textColor);
        areas.add(new Area(x, y, w, 16, click));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Settings s = Settings.get();
        int text = 0xFF000000 | s.textColor;
        int left = width / 2 - 170;
        areas.clear();

        graphics.fill(left - 8, 4, left + 348, height - 4, 0xF4000000 | s.panelColor);
        graphics.text(font, title, left, 12, text, false);
        String count = s.rouletteDrops.size() + " on";
        graphics.text(font, count, left + 340 - font.width(count), 12, text, false);
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        List<DropData.Item> items = results();
        int rows = Math.max(1, (height - 74) / 24);
        scroll = Math.clamp(scroll, 0, Math.max(0, items.size() - rows));
        int y = 46;
        for (DropData.Item item : items.subList(scroll, Math.min(items.size(), scroll + rows))) {
            boolean on = s.rouletteDrops.contains(item.id());
            graphics.fill(left, y, left + 340, y + 22, on ? 0x66000000 | s.accentColor : 0xFF23222B);
            graphics.text(font, font.plainSubstrByWidth(item.name(), 280), left + 6, y + 3, text, false);
            String from = String.join(", ", item.from()) + (item.announced() ? "" : "  (no chat message)");
            graphics.text(font, font.plainSubstrByWidth(from, 326), left + 6, y + 13, 0xFF999999, false);
            graphics.text(font, on ? "ON" : "OFF", left + 316, y + 3, on ? 0xFF55DD77 : 0xFF888888, false);
            areas.add(new Area(left, y, 340, 22, () -> {
                if (!s.rouletteDrops.remove(item.id())) s.rouletteDrops.add(item.id());
            }));
            y += 24;
        }
        button(graphics, left, height - 24, 80, "Done", this::onClose);
        button(graphics, left + 86, height - 24, 100, "All shown on",
                () -> results().forEach(item -> s.rouletteDrops.add(item.id())));
        button(graphics, left + 192, height - 24, 100, "All shown off",
                () -> results().forEach(item -> s.rouletteDrops.remove(item.id())));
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
        scroll -= (int) Math.signum(scrollY) * 2;
        return true;
    }

    @Override
    public void onClose() {
        Settings.save();
        minecraft.gui.setScreen(parent);
    }
}
