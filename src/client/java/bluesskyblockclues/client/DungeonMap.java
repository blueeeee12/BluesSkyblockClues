package bluesskyblockclues.client;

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
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

// Draws the dungeon's own map, the one Hypixel gives you in your hotbar, wherever you put it on screen
public class DungeonMap {
    public static final int SIZE = 128;
    private record Rect(int x, int y, int w, int h, int color) {}

    private static List<Rect> rects = List.of();
    private static int drawnHash;
    private static byte[] drawnFrom;

    public static void init() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "dungeonmap"), (graphics, delta) -> {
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

    // How world spots line up with the map, worked out from where your own arrow is as you walk
    private static double scale, offsetX, offsetZ;
    private static double[] first;
    private static byte[] learnedFor;

    private static void learn(double wx, double wz, double mx, double mz) {
        if (first == null) {
            first = new double[] {wx, wz, mx, mz};
            return;
        }
        double dw = Math.max(Math.abs(wx - first[0]), Math.abs(wz - first[1]));
        if (dw < 16) return;
        double raw = Math.abs(wx - first[0]) > Math.abs(wz - first[1]) ? (mx - first[2]) / (wx - first[0]) : (mz - first[3]) / (wz - first[1]);
        // Rooms are 32 blocks, drawn 20 or 22 pixels apart on the map
        double s = Math.abs(raw - 0.625) < Math.abs(raw - 0.6875) ? 0.625 : 0.6875;
        if (Math.abs(raw - s) > 0.12) return;
        scale = s;
        offsetX = mx - s * wx;
        offsetZ = mz - s * wz;
    }

    static double[] mappingForTest() {
        return new double[] {scale, offsetX, offsetZ};
    }

    // A map-style arrow, worked out pixel by pixel so it looks right at any angle
    private static final float[][] ARROW = {{0, -5f}, {3.5f, 4f}, {0, 2.6f}, {-3.5f, 4f}};

    private static boolean inArrow(float x, float y, float grow) {
        boolean inside = false;
        for (int i = 0, j = ARROW.length - 1; i < ARROW.length; j = i++) {
            float xi = ARROW[i][0] * grow, yi = ARROW[i][1] * grow, xj = ARROW[j][0] * grow, yj = ARROW[j][1] * grow;
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside;
        }
        return inside;
    }

    static void arrow(GuiGraphicsExtractor graphics, float px, float py, float degrees, int color) {
        double angle = Math.toRadians(degrees);
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        int cx = Math.round(px), cy = Math.round(py);
        for (int dy = -7; dy <= 7; dy++) {
            for (int dx = -7; dx <= 7; dx++) {
                float ox = cx + dx + 0.5f - px, oy = cy + dy + 0.5f - py;
                float lx = ox * cos + oy * sin;
                float ly = -ox * sin + oy * cos;
                int c = inArrow(lx, ly, 1f) ? color : inArrow(lx, ly, 1.4f) ? 0xFF000000 : 0;
                if (c != 0) graphics.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, c);
            }
        }
    }

    private static void draw(GuiGraphicsExtractor graphics, MapItemSavedData data) {
        // A new dungeon is a new map: learn it again
        if (learnedFor != data.colors && (first == null || data.colors != learnedFor)) {
            learnedFor = data.colors;
            first = null;
            scale = 0;
        }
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
            Minecraft mc = Minecraft.getInstance();
            // Secrets in the rooms you've been in, each kind in its own color
            if (Settings.get().secretsOnMap && scale > 0) {
                for (SecretRoutes.MapSpot spot : SecretRoutes.mapSpots()) {
                    int sx = x + (int) Math.round(scale * spot.pos().getX() + offsetX);
                    int sy = y + (int) Math.round(scale * spot.pos().getZ() + offsetZ);
                    if (sx < x || sy < y || sx >= x + SIZE || sy >= y + SIZE) continue;
                    int color = SecretRoutes.kindColor(spot.kind()) & 0x00FFFFFF | (spot.done() ? 0x60000000 : 0xFF000000);
                    graphics.fill(sx - 1, sy - 1, sx + 1, sy + 1, color);
                }
            }
            // The players, as arrows pointing where they look, like a normal map
            for (MapDecoration marker : data.getDecorations()) {
                float px = x + marker.x() / 2f + SIZE / 2f;
                float py = y + marker.y() / 2f + SIZE / 2f;
                boolean you = marker.type().equals(MapDecorationTypes.FRAME);
                float degrees = you && mc.player != null ? mc.player.getYRot() - 180 : marker.rot() * 22.5f - 180;
                if (you && mc.player != null) learn(mc.player.getX(), mc.player.getZ(), px - x, py - y);
                arrow(graphics, px, py, degrees, you ? 0xFF55FF55 : 0xFFFFFFFF);
            }
        });
    }
}
