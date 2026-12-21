package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

// Profit trackers for slayers, foraging, fishing and the Garden (pest drops included). While the activity is going,
// every item that turns up in your inventory or sacks counts at its sell price. Menus pause the counting, so buying,
// selling and taking things out of storage don't look like drops. The clock runs while you're at it, and stops after
// two minutes without a drop
public class ActivityProfit {
    final String key, title;
    private final BooleanSupplier on;
    private final BooleanSupplier doing;
    private final Map<String, Long> gained = new HashMap<>();
    private Map<String, Long> baseline;
    private long activeTicks, lastGain = -100_000, lastMenu = -100_000;
    private boolean paused;
    private Object level;
    private static long ticks;

    static final List<ActivityProfit> ALL = new ArrayList<>();
    static ActivityProfit SLAYER, FORAGING, FISHING, FARMING;

    ActivityProfit(String key, String title, BooleanSupplier on, BooleanSupplier doing) {
        this.key = key;
        this.title = title;
        this.on = on;
        this.doing = doing;
        ALL.add(this);
    }

    private static final Set<String> FORAGING_AREAS = Set.of("The Park", "Galatea", "Moonglade Marsh", "Murkwater Loch",
            "Westbound Woods", "Reefguard Pass", "Driptoad Delve", "Tangleburg", "Kelpwoven Tunnels");
    private static long lastFishing = -100_000;

    public static void init() {
        SLAYER = new ActivityProfit("slayerprofit", "Slayer profit", () -> Settings.get().slayerProfit,
                () -> !SlayerFx.currentQuest().isEmpty());
        FORAGING = new ActivityProfit("foragingprofit", "Foraging profit", () -> Settings.get().foragingProfit,
                () -> FORAGING_AREAS.contains(Stats.area()) || Stats.area().contains("Galatea"));
        FISHING = new ActivityProfit("fishingprofit", "Fishing profit", () -> Settings.get().fishingProfit,
                () -> ticks - lastFishing < 20 * 120);
        FARMING = new ActivityProfit("farmingprofit", "Garden profit", () -> Settings.get().gardenProfit,
                () -> Stats.area().equals("Garden") || Stats.area().startsWith("Plot"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ticks++;
            if (client.player != null && client.player.fishing != null) lastFishing = ticks;
            for (ActivityProfit p : ALL) p.tick(client);
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String text = ChatFormatting.stripFormatting(message.getString());
            if (!text.startsWith("[Sacks]")) return;
            Map<String, Long> changes = Profit.sackChanges(message);
            for (ActivityProfit p : ALL) p.sacks(changes);
        });
        for (ActivityProfit p : ALL) {
            HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", p.key), (g, delta) -> {
                // Only where (and while) you're doing that activity
                if (!p.on.getAsBoolean() || Hud.editing() || !p.doing.getAsBoolean()) return;
                Hud.draw(g, p.key, p.lines());
            });
        }
    }

    private boolean counting() {
        return on.getAsBoolean() && !paused && doing.getAsBoolean();
    }

    private void tick(Minecraft client) {
        if (!counting() || client.player == null) {
            baseline = null;
            return;
        }
        if (ticks % 200 == 0) Prices.refresh();
        if (ticks - lastGain < 20 * 120) activeTicks++;
        if (client.level != level) {
            level = client.level;
            baseline = null;
        }
        if (client.gui.screen() instanceof AbstractContainerScreen<?>) {
            baseline = null;
            lastMenu = ticks;
            return;
        }
        if (ticks % 5 != 0) return;
        Map<String, Long> now = scan(client);
        if (baseline != null && ticks - lastMenu > 20) {
            Set<String> ids = new HashSet<>(now.keySet());
            ids.addAll(baseline.keySet());
            for (String id : ids) {
                long change = now.getOrDefault(id, 0L) - baseline.getOrDefault(id, 0L);
                if (change > 0) gain(id, change);
            }
        }
        baseline = now;
    }

    private void sacks(Map<String, Long> changes) {
        // Right after a menu, sack changes may be you taking things out or putting them in
        if (!counting() || ticks - lastMenu < 20 * 30) return;
        changes.forEach((id, amount) -> {
            if (amount > 0) gain(id, amount);
        });
    }

    private void gain(String id, long amount) {
        gained.merge(id, amount, Long::sum);
        lastGain = ticks;
    }

    private static Map<String, Long> scan(Minecraft client) {
        Map<String, Long> found = new HashMap<>();
        var inventory = client.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            String id = Cache.data(stack).getStringOr("id", "");
            // Things with their own uuid (gear) are only picked up once and are worth looking at on their own
            if (!id.isEmpty()) found.merge(id, (long) stack.getCount(), Long::sum);
        }
        return found;
    }

    // Sell price: instant sell on the Bazaar, else lowest BIN, else what an NPC pays
    static double price(String id) {
        double[] market = Prices.bazaar.get(id);
        if (market != null && market[1] > 0) return market[1];
        double worth = Prices.worth(new Prices.Key(id, ""));
        if (worth > 0) return worth;
        return Prices.npc.getOrDefault(id, 0.0);
    }

    List<String> lines() {
        List<String> out = new ArrayList<>();
        double total = 0;
        List<Object[]> rows = new ArrayList<>();
        for (var e : gained.entrySet()) {
            double value = price(e.getKey()) * e.getValue();
            total += value;
            rows.add(new Object[] {e.getKey(), e.getValue(), value});
        }
        rows.sort((a, b) -> Double.compare((double) b[2], (double) a[2]));
        out.add(title + (paused ? " (paused)" : ""));
        for (int i = 0; i < Math.min(8, rows.size()); i++) {
            Object[] r = rows.get(i);
            Recipes.Item item = Recipes.lookup((String) r[0]);
            String name = item == null ? ((String) r[0]).replace('_', ' ') : Hy.plain(item.name());
            out.add("  " + Prices.coins((long) r[1]) + "x " + name + ": " + Profit.money((double) r[2]));
        }
        if (rows.size() > 8) out.add("  and " + (rows.size() - 8) + " more");
        long seconds = activeTicks / 20;
        out.add("Total: " + Profit.money(total) + "  Time: " + Profit.clock(seconds));
        if (seconds >= 60) out.add("Per hour: " + Profit.money(total * 3600 / seconds));
        return out;
    }

    void reset() {
        gained.clear();
        activeTicks = 0;
        lastGain = -100_000;
        baseline = null;
    }

    void togglePause() {
        paused = !paused;
    }

    boolean isPaused() {
        return paused;
    }

    // For the HUD mover
    static List<String> sample(String key) {
        for (ActivityProfit p : ALL) {
            if (p.key.equals(key)) return List.of(p.title, "  12x Enchanted Item: 48.2k", "Total: 1.2M  Time: 14:02", "Per hour: 5.1M");
        }
        return List.of();
    }
}
