package blueminingclues.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

// Draws the dungeon's own map, the one Hypixel gives you in your hotbar, wherever you put it on screen
public class DungeonMap {
    public static final int SIZE = 128;
    private record Rect(int x, int y, int w, int h, int color) {}

    private static List<Rect> rects = List.of();
    private static int drawnHash;
    private static byte[] drawnFrom;

    public static void init() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("blueminingclues", "dungeonmap"), (graphics, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!Settings.get().dungeonMap || Hud.editing() || mc.player == null || mc.level == null) return;
            MapItemSavedData data = find(mc);
            if (data != null) draw(graphics, data);
        });
    }

    // The map in your hotbar. Hypixel names it Magical Map
    static MapItemSavedData find(Minecraft mc) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (!stack.is(Items.FILLED_MAP)) continue;
            if (!stack.getHoverName().getString().contains("Magical Map")) continue;
            MapItemSavedData data = MapItem.getSavedData(stack, mc.level);
            if (data != null) return data;
        }
        return null;
    }

    static int argb(int packed) {
        return 0xFF000000 | MapColor.getColorFromPackedId(packed & 0xFF) & 0xFFFFFF;
    }

    // Joins same-colored pixels into as few rectangles as it can, because the map is mostly big flat areas
    static List<Rect> rectsFor(byte[] colors) {
        List<Rect> out = new ArrayList<>();
        boolean[] used = new boolean[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int i = y * SIZE + x;
                if (used[i] || (colors[i] & 0xFF) < 4) continue;
                byte c = colors[i];
                int w = 1;
                while (x + w < SIZE && colors[i + w] == c && !used[i + w]) w++;
                int h = 1;
                grow:
                while (y + h < SIZE) {
                    for (int k = 0; k < w; k++) {
                        int j = (y + h) * SIZE + x + k;
                        if (colors[j] != c || used[j]) break grow;
                    }
                    h++;
                }
                for (int yy = 0; yy < h; yy++) Arrays.fill(used, (y + yy) * SIZE + x, (y + yy) * SIZE + x + w, true);
                out.add(new Rect(x, y, w, h, argb(c)));
            }
        }
        return out;
    }

    private static void draw(GuiGraphicsExtractor graphics, MapItemSavedData data) {
        int hash = Arrays.hashCode(data.colors);
        if (hash != drawnHash || drawnFrom != data.colors) {
            rects = rectsFor(data.colors);
            drawnHash = hash;
            drawnFrom = data.colors;
        }
        int x = Hud.x("dungeonmap", graphics.guiWidth());
        int y = Hud.y("dungeonmap", graphics.guiHeight());
        Hud.scaled(graphics, "dungeonmap", x, y, () -> {
            if (Settings.get().dungeonMapBackground) graphics.fill(x - 2, y - 2, x + SIZE + 2, y + SIZE + 2, 0xA0000000);
            for (Rect r : rects) graphics.fill(x + r.x(), y + r.y(), x + r.x() + r.w(), y + r.y() + r.h(), r.color());
            // The players on the map, a dot each
            for (MapDecoration marker : data.getDecorations()) {
                int px = x + marker.x() / 2 + SIZE / 2;
                int py = y + marker.y() / 2 + SIZE / 2;
                graphics.fill(px - 2, py - 2, px + 2, py + 2, 0xFF000000);
                graphics.fill(px - 1, py - 1, px + 1, py + 1, 0xFF55FF55);
            }
        });
    }
}
