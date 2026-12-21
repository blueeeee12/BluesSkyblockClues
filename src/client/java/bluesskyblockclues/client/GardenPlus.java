package bluesskyblockclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

// Garden helpers: outlines around plots that have pests, a plot teleport grid next to your inventory, a shopping
// list of what your visitors want, and a mouse lock for farming
public class GardenPlus {
    // The plot numbers as they're laid out, north-west first; 0 is the barn
    static final int[][] LAYOUT = {
            {21, 13, 9, 14, 22},
            {15, 5, 1, 6, 16},
            {10, 2, 0, 3, 11},
            {17, 7, 4, 8, 18},
            {23, 19, 12, 20, 24}};
    private static final Pattern PLOTS = Pattern.compile("Plots: (.+)");
    private static final Pattern ITEM = Pattern.compile("^(.+?)(?: x([\\d,]+))?$");
    private static final List<Integer> pestPlots = new ArrayList<>();
    // Each visitor's name and what they asked for
    private static final Map<String, Map<String, Integer>> visitors = new LinkedHashMap<>();
    public static boolean mouseLocked;
    static KeyMapping lockKey;
    private static final List<int[]> plotButtons = new ArrayList<>();

    public static void init(KeyMapping.Category category) {
        lockKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("Lock the mouse (farming)", InputConstants.UNKNOWN.getValue(), category));
        ClientTickEvents.END_CLIENT_TICK.register(GardenPlus::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> drawPlots());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "shopping"), (g, delta) -> {
            if (!Settings.get().gardenShopping || Hud.editing() || visitors.isEmpty() || !Hy.onIsland("Garden")) return;
            Hud.draw(g, "shopping", shoppingLines());
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "mouselock"), (g, delta) -> {
            if (mouseLocked) g.centeredText(Minecraft.getInstance().font, "Mouse locked", g.guiWidth() / 2, g.guiHeight() / 2 + 12, 0xFFFF5555);
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String text = ChatFormatting.stripFormatting(message.getString()).strip();
            // "OFFER ACCEPTED with Jacob (UNCOMMON)": that visitor's items are done
            if (text.startsWith("OFFER ACCEPTED with ")) {
                String who = text.substring("OFFER ACCEPTED with ".length()).replaceAll("\\s*\\(.*\\)$", "").strip();
                visitors.remove(who);
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof InventoryScreen inv) {
                ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> drawPlotGrid(inv, g, mx, my));
                ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                    if (!Settings.get().gardenPlotMenu || !Hy.onIsland("Garden")) return true;
                    for (int[] b : plotButtons) {
                        if (Ui.over(event.x(), event.y(), b[0], b[1], b[2], b[3])) {
                            teleport(b[4]);
                            return false;
                        }
                    }
                    return true;
                });
            } else if (screen instanceof AbstractContainerScreen<?> chest) {
                client.execute(() -> readVisitor(chest));
            }
        });
    }

    private static void tick(Minecraft client) {
        if (lockKey != null) {
            while (lockKey.consumeClick()) {
                mouseLocked = !mouseLocked;
                if (client.player != null) client.player.sendSystemMessage(Component.literal("[BluesSkyblockClues] Mouse "
                        + (mouseLocked ? "locked" : "unlocked")).withStyle(ChatFormatting.YELLOW));
            }
        }
        if (mouseLocked && !Hy.onIsland("Garden")) mouseLocked = false;
        if (client.player == null || client.player.tickCount % 20 != 0) return;
        pestPlots.clear();
        if (!Hy.onIsland("Garden") || client.getConnection() == null) return;
        for (String line : Cache.tab(client.getConnection())) {
            Matcher p = PLOTS.matcher(line);
            if (!p.find()) continue;
            for (String part : p.group(1).split("[,\\s]+")) {
                try {
                    pestPlots.add(Integer.parseInt(part.strip()));
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    // The middle of a plot, as { x, z }
    static int[] center(int plot) {
        for (int r = 0; r < 5; r++) for (int c = 0; c < 5; c++) if (LAYOUT[r][c] == plot) return new int[] {(c - 2) * 96, (r - 2) * 96};
        return null;
    }

    private static void drawPlots() {
        if (!Settings.get().gardenPestPlots || pestPlots.isEmpty() || !Hy.onIsland("Garden")) return;
        for (int plot : pestPlots) {
            int[] c = center(plot);
            if (c == null) continue;
            Draw.box(new AABB(c[0] - 48, 66, c[1] - 48, c[0] + 48, 90, c[1] + 48), 0xFFFF5555, 0, true);
        }
    }

    private static void teleport(int plot) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        Minecraft.getInstance().gui.setScreen(null);
        player.connection.sendCommand(plot == 0 ? "tptoplot barn" : "plottp " + plot);
    }

    // Plot buttons to the left of your inventory, pest plots in red
    private static void drawPlotGrid(InventoryScreen screen, GuiGraphicsExtractor g, int mx, int my) {
        plotButtons.clear();
        if (!Settings.get().gardenPlotMenu || !Hy.onIsland("Garden")) return;
        int size = 18, gap = 2;
        int total = 5 * size + 4 * gap;
        int x = ScreenPos.get(screen, "leftPos") - total - 8;
        int y = ScreenPos.get(screen, "topPos") + 10;
        if (x < 2) return;
        var font = Minecraft.getInstance().font;
        g.fill(x - 4, y - 14, x + total + 4, y + total + 4, 0xE0101018);
        g.text(font, "Plots", x, y - 11, 0xFFFFFF55, false);
        for (int r = 0; r < 5; r++) {
            for (int c = 0; c < 5; c++) {
                int plot = LAYOUT[r][c];
                int bx = x + c * (size + gap), by = y + r * (size + gap);
                boolean pests = pestPlots.contains(plot);
                boolean over = Ui.over(mx, my, bx, by, size, size);
                int color = pests ? 0xFFAA2222 : plot == 0 ? 0xFF6A4B2A : 0xFF2E5A2E;
                g.fill(bx, by, bx + size, by + size, over ? color | 0x00303030 : color);
                String label = plot == 0 ? "B" : String.valueOf(plot);
                g.centeredText(font, label, bx + size / 2, by + 5, 0xFFFFFFFF);
                plotButtons.add(new int[] {bx, by, size, size, plot});
            }
        }
    }

    // A visitor's menu: what they want goes on the shopping list
    private static void readVisitor(AbstractContainerScreen<?> screen) {
        if (!Settings.get().gardenShopping || !Hy.onIsland("Garden")) return;
        var slots = screen.getMenu().slots;
        for (int i = 0; i < Math.max(0, slots.size() - 36); i++) {
            ItemStack stack = slots.get(i).getItem();
            if (!Hy.plain(stack.getHoverName().getString()).equals("Accept Offer")) continue;
            var lore = stack.get(DataComponents.LORE);
            if (lore == null) return;
            List<String> lines = new ArrayList<>();
            for (var l : lore.lines()) lines.add(Hy.plain(l.getString()));
            int at = lines.indexOf("Items Required:");
            if (at < 0) return;
            Map<String, Integer> wants = new LinkedHashMap<>();
            for (int k = at + 1; k < lines.size() && !lines.get(k).isBlank(); k++) {
                Matcher m = ITEM.matcher(lines.get(k).strip());
                if (!m.matches()) continue;
                wants.merge(m.group(1).strip(), m.group(2) == null ? 1 : Integer.parseInt(m.group(2).replace(",", "")), Integer::sum);
            }
            if (!wants.isEmpty()) visitors.put(Ui.title(screen.getTitle()).strip(), wants);
            return;
        }
    }

    static List<String> shoppingLines() {
        Map<String, Integer> all = new LinkedHashMap<>();
        for (var wants : visitors.values()) wants.forEach((item, n) -> all.merge(item, n, Integer::sum));
        List<String> out = new ArrayList<>();
        out.add("Visitor shopping list (" + visitors.size() + ")");
        double total = 0;
        boolean unknown = false;
        for (var e : all.entrySet()) {
            String id = ChestProfit.idFor(e.getKey());
            double[] market = id == null ? null : Prices.bazaar.get(id);
            double cost = market == null ? -1 : market[0] * e.getValue();
            if (cost > 0) total += cost;
            else unknown = true;
            out.add("  " + Prices.coins(e.getValue()) + "x " + e.getKey() + (cost > 0 ? "  " + Profit.money(cost) : ""));
        }
        out.add("Cost: " + Profit.money(total) + (unknown ? " + unpriced" : ""));
        return out;
    }

    static void clearShopping() {
        visitors.clear();
    }
}
