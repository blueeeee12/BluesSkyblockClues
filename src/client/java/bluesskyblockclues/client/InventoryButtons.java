// Idea and tab layout adapted from Skyblocker's Quick Navigation (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public class InventoryButtons {
    // 0-6 go above the inventory, 7-13 go below it
    public static final Entry[] buttons = new Entry[14];

    public static class Entry {
        public String item = "";
        public String command = "";

        Entry(String item, String command) {
            this.item = item;
            this.command = command;
        }
    }

    public static void init() {
        load();
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> inventory)) return;
            if (client.player == null || client.player.isCreative()) return;

            // Drawn with the background, so item tooltips go over the buttons
            ScreenEvents.afterBackground(screen).register((s, graphics, mouseX, mouseY, delta) ->
                    draw(inventory, graphics, mouseX, mouseY));

            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (!Settings.get().buttons) return true;
                int i = buttonAt(inventory, event.x(), event.y());
                if (i == -1) return true;

                Minecraft mc = Minecraft.getInstance();
                String command = buttons[i].command;
                if (event.button() == 1) {
                    // Right click: edit
                    mc.player.closeContainer();
                    mc.gui.setScreen(new ButtonEditScreen(i, null));
                    return false;
                }
                if (event.button() == 0 && !command.isBlank()) {
                    mc.player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
                    return false;
                }
                return true;
            });
        });
    }

    private static int buttonX(AbstractContainerScreen<?> screen, int i) {
        return ScreenPos.get(screen, "leftPos") + i % 7 * 25;
    }

    private static int buttonY(AbstractContainerScreen<?> screen, int i) {
        int top = ScreenPos.get(screen, "topPos");
        return i < 7 ? top - 28 : top + ScreenPos.get(screen, "imageHeight") - 4;
    }

    private static int buttonAt(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
        for (int i = 0; i < buttons.length; i++) {
            int x = buttonX(screen, i);
            // Skip the 4 pixels that overlap the inventory
            int y = buttonY(screen, i) + (i < 7 ? 0 : 4);
            if (mouseX >= x && mouseX < x + 25 && mouseY >= y && mouseY < y + 28) return i;
        }
        return -1;
    }

    private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!Settings.get().buttons) return;
        for (int i = 0; i < buttons.length; i++) {
            if (buttons[i].command.isBlank()) continue;
            int x = buttonX(screen, i);
            int y = buttonY(screen, i);
            Identifier tab = Identifier.withDefaultNamespace("container/creative_inventory/tab_"
                    + (i < 7 ? "top" : "bottom") + "_unselected_" + (i % 7 + 1));
            // Draw only the part outside the inventory
            graphics.enableScissor(x, i < 7 ? y : y + 4, x + 26, i < 7 ? y + 28 : y + 32);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, tab, x, y, 26, 32);
            graphics.disableScissor();
            graphics.item(icon(buttons[i].item), x + 5, y + (i < 7 ? 9 : 7));
        }

        int hovered = buttonAt(screen, mouseX, mouseY);
        if (hovered != -1 && !buttons[hovered].command.isBlank()) {
            // A real tooltip, so it goes over everything like other tooltips do
            graphics.setTooltipForNextFrame(Minecraft.getInstance().font,
                    net.minecraft.network.chat.Component.literal(buttons[hovered].command), mouseX, mouseY);
        }
    }

    private static ItemStack icon(String name) {
        Identifier id = Identifier.tryParse(name);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) id = Identifier.parse("barrier");
        return new ItemStack(BuiltInRegistries.ITEM.getValue(id));
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-buttons.json");
    }

    private static void load() {
        for (int i = 0; i < buttons.length; i++) buttons[i] = new Entry("", "");
        buttons[0] = new Entry("ender_chest", "/storage");
        buttons[1] = new Entry("bone", "/pets");
        buttons[2] = new Entry("crafting_table", "/craft");
        buttons[3] = new Entry("lava_bucket", "/warp forge");
        try {
            if (Files.exists(file())) {
                Entry[] read = new Gson().fromJson(Files.readString(file()), Entry[].class);
                for (int i = 0; i < Math.min(read.length, buttons.length); i++) buttons[i] = read[i];
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void save() {
        try {
            Files.writeString(file(), new Gson().toJson(buttons));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
