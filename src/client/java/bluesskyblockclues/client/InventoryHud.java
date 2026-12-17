package bluesskyblockclues.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

// Your inventory on screen, so you can see it without opening it
public class InventoryHud {
    private static final int SLOT = 18, EDGE = 3;
    public static final int WIDTH = 9 * SLOT + EDGE * 2;

    static void init() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "inventory"), (graphics, delta) -> {
            if (!Settings.get().invHud || Hud.editing() || Minecraft.getInstance().player == null) return;
            int x = Hud.x("inventory", graphics.guiWidth());
            int y = Hud.y("inventory", graphics.guiHeight());
            Hud.scaled(graphics, "inventory", x, y, () -> draw(graphics, x, y));
        });
    }

    // The hotbar row sits a little apart, under the other three
    public static int height() {
        return 3 * SLOT + EDGE * 2 + (Settings.get().invHudHotbar ? SLOT + EDGE : 0);
    }

    static void draw(GuiGraphicsExtractor graphics, int x, int y) {
        var player = Minecraft.getInstance().player;
        int height = height();
        graphics.fill(x, y, x + WIDTH, y + height, Colors.argb("invhud"));
        if (Settings.get().invHudBorder) {
            int color = Colors.argb("invhudBorder");
            graphics.fill(x - 1, y - 1, x + WIDTH + 1, y, color);
            graphics.fill(x - 1, y + height, x + WIDTH + 1, y + height + 1, color);
            graphics.fill(x - 1, y, x, y + height, color);
            graphics.fill(x + WIDTH, y, x + WIDTH + 1, y + height, color);
        }
        var font = Minecraft.getInstance().font;
        int shown = Settings.get().invHudHotbar ? 36 : 27;
        for (int i = 0; i < shown; i++) {
            int left = x + EDGE + i % 9 * SLOT;
            int top = y + EDGE + i / 9 * SLOT + (i >= 27 ? EDGE : 0);
            graphics.fill(left + 1, top + 1, left + SLOT - 1, top + SLOT - 1, 0x22FFFFFF);
            if (player == null) continue;
            // Slots 9 to 35 are the main inventory, 0 to 8 the hotbar
            var item = player.getInventory().getItem(i < 27 ? i + 9 : i - 27);
            if (item.isEmpty()) continue;
            graphics.item(item, left + 1, top + 1);
            graphics.itemDecorations(font, item, left + 1, top + 1);
        }
    }
}
