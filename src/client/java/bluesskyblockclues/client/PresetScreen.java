package bluesskyblockclues.client;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class PresetScreen extends Screen {
    private final Screen parent;
    private EditBox name;
    private String status = "";
    private String selected = "";
    private boolean open;
    private int first;

    public PresetScreen(Screen parent) {
        super(Component.literal("Viewmodel presets"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = width / 2 - 130;
        name = new EditBox(font, x, 30, 190, 20, Component.literal("Preset name"));
        name.setMaxLength(30);
        name.setHint(Component.literal("New preset name"));
        addRenderableWidget(name);
        button("Save", x + 195, 30, 65, () -> {
            HandPresets.save(name.getValue());
            selected = name.getValue().replaceAll("[^A-Za-z0-9 _-]", "");
            open = false;
            rebuildWidgets();
        });

        List<String> presets = HandPresets.names();
        if (!presets.contains(selected)) selected = presets.isEmpty() ? "" : presets.getFirst();
        String label = presets.isEmpty() ? "No saved presets yet" : selected;
        button(label + (open ? "  \u25B4" : "  \u25BE"), x, 56, 260, () -> {
            open = !open && !presets.isEmpty();
            rebuildWidgets();
        });
        if (open) {
            int rows = Math.min(presets.size(), shown());
            first = Math.clamp(first, 0, presets.size() - rows);
            for (int i = 0; i < rows; i++) {
                String preset = presets.get(first + i);
                button(preset, x + 10, 78 + i * 20, 240, () -> {
                    selected = preset;
                    open = false;
                    rebuildWidgets();
                });
            }
            // Only the list while it's open, so nothing sits underneath it
            button("Done", width / 2 - 60, height - 30, 120, this::onClose);
            return;
        }
        if (!presets.isEmpty()) {
            button("Load", x, 80, 128, () -> {
                HandPresets.load(selected);
                status = "Loaded " + selected;
            });
            button("Delete", x + 132, 80, 128, () -> {
                HandPresets.delete(selected);
                rebuildWidgets();
            });
        }

        button("Export to clipboard", x, height - 54, 128, () -> {
            minecraft.keyboardHandler.setClipboard(HandPresets.export());
            status = "Copied";
        });
        button("Import from clipboard", x + 132, height - 54, 128, () ->
                status = HandPresets.importText(minecraft.keyboardHandler.getClipboard())
                        ? "Imported" : "No preset in the clipboard");
        button("Done", width / 2 - 60, height - 30, 120, this::onClose);
    }

    private int shown() {
        return Math.max(1, (height - 118) / 20);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!open) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        first -= (int) Math.signum(scrollY);
        rebuildWidgets();
        return true;
    }

    private void button(String label, int x, int y, int w, Runnable click) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> click.run())
                .bounds(x, y, w, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, title, width / 2, 12, 0xFFFFFFFF);
        graphics.centeredText(font, status, width / 2, height - 68, 0xFFAAAAAA);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
