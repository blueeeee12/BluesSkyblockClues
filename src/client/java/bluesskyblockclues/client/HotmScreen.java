package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Rename, look through and delete saved Heart of the Mountain setups
public class HotmScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable click) {}

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private EditBox name;
    private int viewing = -1;
    private int deleting = -1;
    private int scroll;

    public HotmScreen(Screen parent) {
        super(Component.literal("Heart of the Mountain presets"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        name = new EditBox(font, width / 2 - 170, 28, 160, 16, Component.literal("New name"));
        name.setMaxLength(20);
        name.setHint(Component.literal("Type a new name..."));
        addRenderableWidget(name);
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, int w, String label, Runnable click) {
        graphics.fill(x, y, x + w, y + 15, 0xFF33323D);
        graphics.centeredText(font, label, x + w / 2, y + 4, 0xFF000000 | Settings.get().textColor);
        areas.add(new Area(x, y, w, 15, click));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Settings s = Settings.get();
        int text = 0xFF000000 | s.textColor;
        int left = width / 2 - 170;
        areas.clear();

        graphics.fill(left - 8, 8, left + 348, height - 8, 0xF4000000 | s.panelColor);
        graphics.text(font, title, left, 14, text, false);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        if (s.hotmSaved.isEmpty()) {
            graphics.text(font, "Open your Heart of the Mountain and press Save", left, 56, text, false);
        }

        int y = 52;
        for (int i = 0; i < s.hotmSaved.size(); i++) {
            int index = i;
            Hotm.Preset preset = s.hotmSaved.get(i);
            if (y > height - 60) break;
            graphics.fill(left, y, left + 340, y + 17, 0xFF23222B);
            String label = preset.name + " (" + preset.perks.size() + " perks" + (preset.complete ? ")" : ", partial)");
            graphics.text(font, font.plainSubstrByWidth(label, 170), left + 6, y + 5, text, false);
            button(graphics, left + 180, y + 1, 50, "Rename", () -> {
                if (!name.getValue().isBlank()) preset.name = name.getValue().strip();
                name.setValue("");
            });
            button(graphics, left + 234, y + 1, 44, viewing == i ? "Hide" : "View", () -> {
                viewing = viewing == index ? -1 : index;
                scroll = 0;
            });
            button(graphics, left + 282, y + 1, 56, deleting == i ? "Sure?" : "Delete", () -> {
                if (deleting != index) {
                    deleting = index;
                    return;
                }
                s.hotmSaved.remove(index);
                deleting = -1;
                viewing = -1;
                Hotm.selected = -1;
            });
            y += 19;
            if (viewing == i) {
                List<String> lines = preset.perks.entrySet().stream().map(e -> e.getKey()
                        + (e.getValue().level > 0 ? "  " + e.getValue().level : "")
                        + (e.getValue().on ? "" : "  (off)")).toList();
                int rows = Math.max(1, (height - 60 - y) / 10);
                scroll = Math.clamp(scroll, 0, Math.max(0, lines.size() - rows));
                for (String line : lines.subList(scroll, Math.min(lines.size(), scroll + rows))) {
                    graphics.text(font, line, left + 14, y, 0xFFCCCCCC, false);
                    y += 10;
                }
            }
        }
        button(graphics, left, height - 30, 100, "Done", this::onClose);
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
