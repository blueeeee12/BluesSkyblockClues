package bluesskyblockclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Lists your command keys: click the key to change it, type the command, x removes the row
public class CommandBindsScreen extends Screen {
    private static final int ROW = 22;
    private static final int MAX = 20;
    private final Screen parent;
    private final List<EditBox> boxes = new ArrayList<>();
    private CommandBinds.Bind binding;
    private int mouseX;
    private int mouseY;

    public CommandBindsScreen(Screen parent) {
        super(Component.literal("Command keys"));
        this.parent = parent;
    }

    private int pw() { return Math.min(320, width - 20); }
    private int left() { return (width - pw()) / 2; }
    private int top() { return Math.max(10, (height - (60 + MAX * ROW)) / 2); }

    @Override
    protected void init() {
        boxes.clear();
        var binds = Settings.get().commandBinds;
        int y = top() + 34;
        for (CommandBinds.Bind bind : binds) {
            EditBox box = new EditBox(font, left() + 96, y + 5, pw() - 130, 12, Component.literal("Command"));
            box.setBordered(false);
            box.setMaxLength(100);
            box.setHint(Component.literal("/warp garden"));
            box.setValue(bind.command);
            box.setResponder(text -> bind.command = text);
            addRenderableWidget(box);
            boxes.add(box);
            y += ROW;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        var binds = Settings.get().commandBinds;
        int x = left();
        int y = top();
        int h = 60 + Math.max(1, binds.size()) * ROW;
        Ui.panel(g, x, y, pw(), h, "Command keys");
        int ry = y + 32;
        for (CommandBinds.Bind bind : binds) {
            Ui.card(g, x + 6, ry, pw() - 12, ROW - 2, false);
            String key = bind == binding ? "Press a key" : bind.key < 0 ? "Pick a key" : SettingsScreen.keyLabel(bind.key);
            Ui.button(g, x + 10, ry + 3, 80, 14, key, bind == binding ? Ui.ON : Ui.PLAIN, mouseX, mouseY);
            Ui.field(g, x + 94, ry + 3, pw() - 128, 14, false);
            Ui.button(g, x + pw() - 30, ry + 3, 18, 14, "x", Ui.DANGER, mouseX, mouseY);
            ry += ROW;
        }
        if (binds.isEmpty()) {
            g.text(font, "No command keys yet.", x + 12, ry + 6, 0xFFAAAAAA, false);
            ry += ROW;
        }
        if (binds.size() < MAX) Ui.button(g, x + 10, ry + 4, 130, 16, "+ Add a command key", Ui.PLAIN, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        var binds = Settings.get().commandBinds;
        int x = left();
        int ry = top() + 32;
        for (int i = 0; i < binds.size(); i++) {
            CommandBinds.Bind bind = binds.get(i);
            if (Ui.over(event.x(), event.y(), x + 10, ry + 3, 80, 14)) {
                binding = bind;
                return true;
            }
            if (Ui.over(event.x(), event.y(), x + pw() - 30, ry + 3, 18, 14)) {
                binds.remove(i);
                Settings.save();
                rebuildWidgets();
                return true;
            }
            ry += ROW;
        }
        if (binds.isEmpty()) ry += ROW;
        if (binds.size() < MAX && Ui.over(event.x(), event.y(), x + 10, ry + 4, 130, 16)) {
            CommandBinds.Bind bind = new CommandBinds.Bind();
            binds.add(bind);
            binding = bind;
            rebuildWidgets();
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (binding != null) {
            int key = event.key();
            if (key != InputConstants.KEY_ESCAPE) {
                binding.key = key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE ? -1 : key;
                Settings.save();
            }
            binding = null;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Settings.save();
        minecraft.gui.setScreen(parent);
    }
}
