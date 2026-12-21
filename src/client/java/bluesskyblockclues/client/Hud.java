package bluesskyblockclues.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

// Positions and drawing for the movable on-screen text
public class Hud {
    public static final List<String> ELEMENTS = List.of("stats", "ping", "tps", "fps", "profit", "collections", "commissions", "king", "powder", "chests", "events", "drill", "mayor", "pet", "fetchur", "skymall", "pristine", "blaze", "secrets", "dungeonmap", "roomnext", "score", "kuudrahp", "bosshp", "dps", "cooldowns", "buffs", "garden", "slayerprofit", "foragingprofit", "fishingprofit", "farmingprofit", "shopping", "seacreatures", "fishextra", "minimap", "scatha", "fishing", "foraging", "sweep", "splits", "music", "inventory");

    public static int[] defaultPos(String name) {
        return switch (name) {
            case "stats" -> new int[] {5, 5};
            case "ping" -> new int[] {5, 60};
            case "tps" -> new int[] {5, 72};
            case "profit" -> new int[] {5, 100};
            case "collections" -> new int[] {200, 5};
            case "commissions" -> new int[] {200, 110};
            case "king" -> new int[] {200, 200};
            case "powder" -> new int[] {110, 5};
            case "chests" -> new int[] {110, 130};
            case "events" -> new int[] {5, 200};
            case "drill" -> new int[] {110, 60};
            case "mayor" -> new int[] {320, 60};
            case "pet" -> new int[] {320, 100};
            case "fetchur" -> new int[] {320, 150};
            case "skymall" -> new int[] {320, 170};
            case "pristine" -> new int[] {320, 190};
            case "blaze" -> new int[] {320, 235};
            case "secrets" -> new int[] {200, 150};
            case "dungeonmap" -> new int[] {5, 130};
            case "roomnext" -> new int[] {180, 60};
            case "score" -> new int[] {5, 280};
            case "kuudrahp" -> new int[] {420, 140};
            case "bosshp" -> new int[] {170, 8};
            case "dps" -> new int[] {170, 30};
            case "cooldowns" -> new int[] {420, 160};
            case "buffs" -> new int[] {420, 250};
            case "garden" -> new int[] {420, 270};
            case "shopping" -> new int[] {420, 320};
            case "seacreatures" -> new int[] {5, 120};
            case "fishextra" -> new int[] {5, 90};
            case "slayerprofit", "foragingprofit", "fishingprofit", "farmingprofit" -> new int[] {5, 260};
            case "scatha" -> new int[] {110, 155};
            case "minimap" -> new int[] {320, 5};
            case "splits" -> new int[] {250, 140};
            case "music" -> new int[] {245, 156};
            case "inventory" -> new int[] {254, 90};
            case "fishing" -> new int[] {5, 200};
            case "foraging" -> new int[] {5, 230};
            case "sweep" -> new int[] {5, 260};
            default -> new int[] {5, 84};
        };
    }

    public static int[] saved(String name) {
        return Settings.get().hud.computeIfAbsent(name, Hud::defaultPos);
    }

    public static int x(String name, int screenWidth) {
        int x = saved(name)[0];
        // The inventory is a solid panel, so all of it stays on screen
        if (name.equals("inventory")) return Math.clamp(x, 0, Math.max(0, screenWidth - InventoryHud.WIDTH * percent(name) / 100 - 1));
        return Math.clamp(x, 0, Math.max(0, screenWidth - 20));
    }

    public static int y(String name, int screenHeight) {
        int y = saved(name)[1];
        if (name.equals("inventory")) return Math.clamp(y, 0, Math.max(0, screenHeight - InventoryHud.height() * percent(name) / 100 - 1));
        return Math.clamp(y, 0, Math.max(0, screenHeight - 10));
    }

    // The minimap has its own size setting, so it's the same number here and in the menu
    public static int percent(String name) {
        Settings s = Settings.get();
        return name.equals("minimap") ? s.mapSize : s.hudScale.getOrDefault(name, name.equals("dungeonmap") ? 75 : 100);
    }

    public static void setPercent(String name, int percent) {
        Settings s = Settings.get();
        if (name.equals("minimap")) s.mapSize = Math.clamp(percent, 100, 300);
        else s.hudScale.put(name, Math.clamp(percent, 50, 300));
    }

    // Draws at the element's size, growing from its top left corner at x, y
    public static void scaled(GuiGraphicsExtractor graphics, String name, int x, int y, Runnable drawing) {
        if (hiddenHere(name)) return;
        float scale = percent(name) / 100f;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        pose.translate(-x, -y);
        drawing.run();
        pose.popMatrix();
    }

    // Mining text, which only shows on mining islands
    private static final java.util.Set<String> MINING = java.util.Set.of("profit", "items", "powder", "commissions",
            "drill", "pristine", "skymall", "fetchur");

    public static boolean miningOnly(String name) {
        return MINING.contains(name);
    }

    // Mining text while you're somewhere other than a mining island
    public static boolean hiddenHere(String name) {
        return !editing() && MINING.contains(name) && !Stats.miningIsland();
    }

    // Elements that can be turned on and off from the HUD mover, as { is it on, flip it }
    public record Toggle(java.util.function.BooleanSupplier on, Runnable flip) {}

    public static Toggle toggle(String name) {
        Settings s = Settings.get();
        return switch (name) {
            case "dungeonmap" -> new Toggle(() -> s.dungeonMap, () -> s.dungeonMap = !s.dungeonMap);
            case "secrets" -> new Toggle(() -> s.secretsHud, () -> s.secretsHud = !s.secretsHud);
            case "roomnext" -> new Toggle(() -> s.roomDoneNext, () -> s.roomDoneNext = !s.roomDoneNext);
            default -> null;
        };
    }

    public static boolean editing() {
        return Minecraft.getInstance().gui.screen() instanceof HudEditScreen;
    }

    public static void draw(GuiGraphicsExtractor graphics, String name, List<String> lines) {
        if (hiddenHere(name)) return;
        int x = x(name, graphics.guiWidth());
        int y = y(name, graphics.guiHeight());
        scaled(graphics, name, x, y, () -> {
            for (int i = 0; i < lines.size(); i++) {
                graphics.text(Minecraft.getInstance().font, lines.get(i), x, y + i * 10,
                        Colors.argb(name), true);
            }
        });
    }
}
