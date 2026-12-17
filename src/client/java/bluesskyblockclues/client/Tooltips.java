package bluesskyblockclues.client;

import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

// Scroll long item descriptions. Hold shift to move sideways.
public class Tooltips {
    private static int offsetX;
    private static int offsetY;
    private static String current = "";
    private static long lastShown;

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?>)) return;
            reset();
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) -> {
                if (!Settings.get().scrollTooltips || System.currentTimeMillis() - lastShown > 100) return true;
                if (Minecraft.getInstance().hasShiftDown()) {
                    offsetX += (int) ((vertical + horizontal) * 10);
                } else {
                    offsetX += (int) (horizontal * 10);
                    offsetY += (int) (vertical * 10);
                }
                return false;
            });
        });
    }

    private static void reset() {
        offsetX = 0;
        offsetY = 0;
    }

    // A different tooltip starts back in its normal place
    public static void shown(Font font, List<ClientTooltipComponent> lines) {
        String key = lines.size() + ":" + (lines.isEmpty() ? 0 : lines.getFirst().getWidth(font));
        if (!key.equals(current)) {
            current = key;
            reset();
        }
        lastShown = System.currentTimeMillis();
    }

    public static int x() {
        return Settings.get().scrollTooltips ? offsetX : 0;
    }

    public static int y() {
        return Settings.get().scrollTooltips ? offsetY : 0;
    }
}
