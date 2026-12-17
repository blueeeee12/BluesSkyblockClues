package bluesskyblockclues.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ButtonEditScreen extends Screen {
    private final int index;
    private final Screen parent;
    private EditBox command;
    private EditBox item;

    public ButtonEditScreen(int index, Screen parent) {
        super(Component.literal("Edit button " + (index + 1)));
        this.index = index;
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = width / 2 - 100;
        int y = height / 2 - 50;

        command = new EditBox(font, x, y, 200, 20, Component.literal("Command"));
        command.setMaxLength(200);
        command.setValue(InventoryButtons.buttons[index].command);
        addRenderableWidget(command);

        item = new EditBox(font, x, y + 40, 200, 20, Component.literal("Item"));
        item.setMaxLength(100);
        item.setValue(InventoryButtons.buttons[index].item);
        addRenderableWidget(item);

        addRenderableWidget(Button.builder(Component.literal("Save"), button -> {
            InventoryButtons.buttons[index].command = command.getValue().trim();
            InventoryButtons.buttons[index].item = item.getValue().trim();
            InventoryButtons.save();
            onClose();
        }).bounds(x, y + 70, 200, 20).build());
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int x = width / 2 - 100;
        int y = height / 2 - 50;
        graphics.text(font, "Command (like /warp forge)", x, y - 12, 0xFFFFFFFF, true);
        graphics.text(font, "Icon item (like diamond_pickaxe)", x, y + 28, 0xFFFFFFFF, true);
    }
}
