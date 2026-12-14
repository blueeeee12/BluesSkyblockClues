// Corpse loot and sack message formats adapted from Skyblocker (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package blueminingclues.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.HitResult;

// Adds up what your mining and corpses are worth
public class Profit {
    public static final String[] PRICE_MODES = {"Instant sell", "Sell offer", "NPC"};

    private record Item(String name, double npc) {}

    private static class Saved {
        Map<String, Long> counts = new LinkedHashMap<>();
        Map<String, Long> keys = new LinkedHashMap<>();
        long activeTicks;
    }

    private record Line(String name, long amount, double value) {}

    private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    private static final Map<String, String> IDS = new HashMap<>();

    private static final Pattern CORPSE = Pattern.compile(" *(LAPIS|UMBER|TUNGSTEN|VANGUARD) CORPSE LOOT! *");
    private static final Pattern REWARD = Pattern.compile(" {4}(.*?) ?x?([\\d,]*) *");
    private static final Pattern SACK_CHANGE = Pattern.compile("\\+([\\d,]+) (.+) \\(.+\\)");

    private static Saved data;
    private static boolean dirty;
    private static int ticks;
    private static int lastGain = Integer.MIN_VALUE / 2;
    // Items only count while you're mining, so buying, trading and sack withdrawals don't look like profit
    private static int lastMined = Integer.MIN_VALUE / 2;
    private static final int MINING = 900; // sack messages cover the last 30 seconds
    private static final double BAZAAR_TAX = 0.0125;
    // Paused by hand: the timer stops and drops aren't counted, so the hourly rate stays true
    private static boolean paused;
    private static final int IDLE = 2400; // the timer stops by itself after two minutes without a drop
    public static final String[] IDLE_ENDS = {"Stop the timer", "Start over"};
    // The idle countdown only shows once you've gone longer than sack messages are apart
    private static final int QUIET = 900;

    // Corpse loot also shows up in your sacks or inventory, so remember not to count it twice
    private static final Map<String, Long> fromCorpse = new HashMap<>();
    // Things you moved out of your inventory in a menu, which may turn up in a sack message
    private static final Map<String, Long> movedByMenu = new HashMap<>();
    private static int corpseExpires;
    private static int movedExpires;
    private static int corpseUntil = -1;

    private static Map<String, Long> baseline;
    private static Map<String, Long> beforeMenu;
    private static Object level;
    private static int settle;
    // Inventory changes wait a moment, in case a corpse message explains them
    private static final List<Pending> pending = new ArrayList<>();

    private record Pending(int due, String id, long amount) {}

    private static volatile Map<String, double[]> bazaar = Map.of();
    private static boolean fetching;
    private static long nextFetch;

    private static void item(String id, String name, double npc) {
        ITEMS.put(id, new Item(name, npc));
        IDS.put(name, id);
    }

    static {
        String table = """
            COBBLESTONE|Cobblestone|1
            ENCHANTED_COBBLESTONE|Enchanted Cobblestone|160
            COAL|Coal|1
            ENCHANTED_COAL|Enchanted Coal|160
            ENCHANTED_COAL_BLOCK|Enchanted Coal Block|25600
            IRON_INGOT|Iron Ingot|3
            ENCHANTED_IRON|Enchanted Iron Ingot|480
            ENCHANTED_IRON_BLOCK|Enchanted Iron Block|76800
            GOLD_INGOT|Gold Ingot|3
            ENCHANTED_GOLD|Enchanted Gold Ingot|480
            ENCHANTED_GOLD_BLOCK|Enchanted Gold Block|76800
            DIAMOND|Diamond|8
            ENCHANTED_DIAMOND|Enchanted Diamond|1280
            ENCHANTED_DIAMOND_BLOCK|Enchanted Diamond Block|204800
            INK_SACK:4|Lapis Lazuli|0.5
            ENCHANTED_LAPIS_LAZULI|Enchanted Lapis Lazuli|80
            ENCHANTED_LAPIS_LAZULI_BLOCK|Enchanted Lapis Lazuli Block|12800
            EMERALD|Emerald|6
            ENCHANTED_EMERALD|Enchanted Emerald|960
            ENCHANTED_EMERALD_BLOCK|Enchanted Emerald Block|153600
            REDSTONE|Redstone Dust|1
            ENCHANTED_REDSTONE|Enchanted Redstone Dust|160
            ENCHANTED_REDSTONE_BLOCK|Enchanted Redstone Block|25600
            QUARTZ|Nether Quartz|4
            ENCHANTED_QUARTZ|Enchanted Nether Quartz|640
            ENCHANTED_QUARTZ_BLOCK|Enchanted Quartz Block|102400
            OBSIDIAN|Obsidian|7
            ENCHANTED_OBSIDIAN|Enchanted Obsidian|1120
            GLOWSTONE_DUST|Glowstone Dust|2
            ENCHANTED_GLOWSTONE_DUST|Enchanted Glowstone Dust|320
            ENCHANTED_GLOWSTONE|Enchanted Glowstone|51200
            GRAVEL|Gravel|3
            FLINT|Flint|4
            ENCHANTED_FLINT|Enchanted Flint|640
            ICE|Ice|0.5
            PACKED_ICE|Packed Ice|4.5
            ENCHANTED_ICE|Enchanted Ice|80
            ENCHANTED_PACKED_ICE|Enchanted Packed Ice|12800
            NETHERRACK|Netherrack|1
            ENCHANTED_NETHERRACK|Enchanted Netherrack|160
            ENDER_STONE|End Stone|2
            ENCHANTED_ENDSTONE|Enchanted End Stone|320
            SAND|Sand|2
            ENCHANTED_SAND|Enchanted Sand|320
            SAND:1|Red Sand|5
            ENCHANTED_RED_SAND|Enchanted Red Sand|800
            ENCHANTED_RED_SAND_CUBE|Enchanted Red Sand Cube|128000
            MITHRIL_ORE|Mithril|8
            ENCHANTED_MITHRIL|Enchanted Mithril|1280
            TITANIUM_ORE|Titanium|20
            ENCHANTED_TITANIUM|Enchanted Titanium|3200
            HARD_STONE|Hard Stone|1
            ENCHANTED_HARD_STONE|Enchanted Hard Stone|576
            MYCEL|Mycelium|5
            ENCHANTED_MYCELIUM|Enchanted Mycelium|800
            ENCHANTED_MYCELIUM_CUBE|Enchanted Mycelium Cube|128000
            SULPHUR_ORE|Sulphur|10
            ENCHANTED_SULPHUR|Enchanted Sulphur|1600
            ENCHANTED_SULPHUR_CUBE|Enchanted Sulphur Cube|256000
            COPPER_INGOT|Copper Ingot|0.5
            GLACITE|Glacite|12
            ENCHANTED_GLACITE|Enchanted Glacite|1920
            TUNGSTEN|Tungsten|10
            ENCHANTED_TUNGSTEN|Enchanted Tungsten|1600
            UMBER|Umber|10
            ENCHANTED_UMBER|Enchanted Umber|1600
            GOBLIN_EGG|Goblin Egg|421
            GOBLIN_EGG_GREEN|Green Goblin Egg|1000
            GOBLIN_EGG_BLUE|Blue Goblin Egg|100000
            GOBLIN_EGG_RED|Red Goblin Egg|25000
            GOBLIN_EGG_YELLOW|Yellow Goblin Egg|10000
            REFINED_UMBER|Refined Umber|256000
            REFINED_TUNGSTEN|Refined Tungsten|256000
            REFINED_MITHRIL|Refined Mithril|204800
            REFINED_TITANIUM|Refined Titanium|51200
            MITHRIL_PLATE|Mithril Plate|10108
            UMBER_PLATE|Umber Plate|0
            TUNGSTEN_PLATE|Tungsten Plate|0
            SKELETON_KEY|Skeleton Key|10000
            TUNGSTEN_KEY|Tungsten Key|0
            UMBER_KEY|Umber Key|0
            GLACITE_AMALGAMATION|Glacite Amalgamation|0
            BEJEWELED_HANDLE|Bejeweled Handle|100
            GLACITE_JEWEL|Glacite Jewel|2000
            SUSPICIOUS_SCRAP|Suspicious Scrap|0
            ENCHANTMENT_ICE_COLD_1|Enchanted Book (Ice Cold I)|0
            DWARVEN_OS_METALLIC_MINIS|Dwarven O's Metallic Minis|0
            FROZEN_SCUTE|Frozen Scute|5000000
            SHATTERED_PENDANT|Shattered Locket|5000000
            CAGED_WISP|Caged Wisp|5000000
            DYE_FROSTBITTEN|Frostbitten Dye|0
            """;
        for (String row : table.split("\n")) {
            String[] parts = row.strip().split("\\|");
            item(parts[0], parts[1], Double.parseDouble(parts[2]));
        }

        String[] gems = {"Ruby:3", "Amber:4", "Amethyst:4", "Jade:4", "Sapphire:4", "Topaz:5",
                "Jasper:6", "Opal:4", "Aquamarine:6", "Citrine:6", "Onyx:6", "Peridot:6"};
        String[] qualities = {"Rough", "Flawed", "Fine", "Flawless", "Perfect"};
        double[] worth = {1, 80, 6400, 512000, 0};
        for (String gem : gems) {
            String[] parts = gem.split(":");
            for (int q = 0; q < qualities.length; q++) {
                item(qualities[q].toUpperCase() + "_" + parts[0].toUpperCase() + "_GEM",
                        qualities[q] + " " + parts[0] + " Gemstone", Integer.parseInt(parts[1]) * worth[q]);
            }
        }
    }

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && active()) onChat(message);
        });
        ClientReceiveMessageEvents.GAME_CANCELED.register((message, overlay) -> {
            if (!overlay && active()) onChat(message);
        });
        // Taking things out of sacks isn't profit
        ClientSendMessageEvents.COMMAND.register(command -> {
            String name = command.split(" ")[0].toLowerCase();
            if (name.equals("gfs") || name.equals("getfromsacks") || name.equals("pickupstash")) {
                baseline = null;
                settle = 40;
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(Profit::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> save());

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("blueminingclues", "profit"), (graphics, delta) -> {
            if (Settings.get().profit && !Hud.editing() && Minecraft.getInstance().player != null
                    && !Stats.area().isEmpty()) {
                Hud.draw(graphics, "profit", lines());
            }
        });
    }

    // The collection tracker uses the same item pickups
    private static boolean active() {
        Settings s = Settings.get();
        return s.profit || s.collections && !s.trackedCollections.isEmpty();
    }

    static double npc(String id) {
        return ITEMS.get(id).npc();
    }

    private static String idForName(String name) {
        String id = IDS.get(name);
        return id != null ? id : Collections.itemId(name);
    }

    private static Saved data() {
        if (data == null) {
            try {
                if (Files.exists(file())) data = new Gson().fromJson(Files.readString(file()), Saved.class);
            } catch (Exception e) {
                e.printStackTrace();
            }
            if (data == null) data = new Saved();
        }
        return data;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("blueminingclues-profit.json");
    }

    private static void save() {
        if (!dirty) return;
        try {
            Files.writeString(file(), new Gson().toJson(data()));
            dirty = false;
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static boolean paused() {
        return paused;
    }

    public static void togglePause() {
        paused = !paused;
        lastGain = Integer.MIN_VALUE / 2;
        lastMined = Integer.MIN_VALUE / 2;
        // Picks up again on your next drop
    }

    public static void reset() {
        paused = false;
        data = new Saved();
        pending.clear();
        fromCorpse.clear();
        movedByMenu.clear();
        lastGain = Integer.MIN_VALUE / 2;
        lastMined = Integer.MIN_VALUE / 2;
        dirty = true;
        save();
    }

    // Removes colors and the little icon in front of some item names
    private static String clean(String name) {
        return ChatFormatting.stripFormatting(name).replaceFirst("^[^A-Za-z]+", "").strip();
    }

    static void onChat(Component message) {
        String text = ChatFormatting.stripFormatting(message.getString());

        if (text.startsWith("[Sacks]")) {
            Map<String, Long> gains = new HashMap<>();
            readSacks(message, new HashSet<>(), gains);
            record(gains);
            return;
        }

        Matcher corpse = CORPSE.matcher(text);
        if (corpse.matches()) {
            corpseUntil = ticks + 40;
            String key = switch (corpse.group(1)) {
                case "UMBER" -> "UMBER_KEY";
                case "TUNGSTEN" -> "TUNGSTEN_KEY";
                case "VANGUARD" -> "SKELETON_KEY";
                default -> null;
            };
            if (key != null && Settings.get().profit && !paused) {
                data().keys.merge(key, 1L, Long::sum);
                dirty = true;
            }
            return;
        }
        if (ticks > corpseUntil) return;
        if (text.startsWith("▬▬")) {
            corpseUntil = -1;
            return;
        }
        Matcher reward = REWARD.matcher(text);
        if (!reward.matches()) return;
        String id = IDS.get(clean(reward.group(1)));
        if (id == null) return;
        long amount = reward.group(2).isEmpty() ? 1 : Long.parseLong(reward.group(2).replace(",", ""));
        add(id, amount);
        fromCorpse.merge(id, amount, Long::sum);
        corpseExpires = ticks + 900;
    }

    // The list of items is in the text you see when hovering over the message
    private static void readSacks(Component part, Set<String> seen, Map<String, Long> gains) {
        if (part.getStyle().getHoverEvent() instanceof HoverEvent.ShowText(Component hover)) {
            String text = ChatFormatting.stripFormatting(hover.getString());
            if (text.startsWith("Added items") && seen.add(text)) {
                Matcher m = SACK_CHANGE.matcher(text);
                while (m.find()) {
                    String id = idForName(clean(m.group(2)));
                    if (id == null) continue;
                    long amount = Long.parseLong(m.group(1).replace(",", ""));
                    amount -= use(fromCorpse, id, amount);
                    amount -= use(movedByMenu, id, amount);
                    if (amount > 0) gains.merge(id, amount, Long::sum);
                }
            }
        }
        for (Component child : part.getSiblings()) readSacks(child, seen, gains);
    }

    private static long use(Map<String, Long> map, String id, long amount) {
        long used = Math.min(map.getOrDefault(id, 0L), amount);
        if (used > 0) map.merge(id, -used, Long::sum);
        return used;
    }

    private static void record(Map<String, Long> changes) {
        if (Settings.get().collections) Collections.gained(changes);
        if (Settings.get().profit && ticks - lastMined < MINING) changes.forEach((id, amount) -> {
            if (ITEMS.containsKey(id) && amount != 0) add(id, amount);
        });
    }

    private static void add(String id, long amount) {
        if (paused) return;
        Map<String, Long> counts = data().counts;
        long total = counts.getOrDefault(id, 0L) + amount;
        if (total != 0) counts.put(id, total);
        else counts.remove(id);
        if (amount > 0) lastGain = ticks;
        dirty = true;
    }

    private static String idOf(ItemStack stack) {
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            var tag = custom.copyTag();
            String id = tag.getStringOr("id", "");
            if (id.equals("ENCHANTED_BOOK") && tag.getCompoundOrEmpty("enchantments").contains("ice_cold")) {
                return "ENCHANTMENT_ICE_COLD_1";
            }
            if (!id.isEmpty()) return ITEMS.containsKey(id) || Collections.known(id) ? id : null;
        }
        return idForName(clean(stack.getHoverName().getString()));
    }

    private static Map<String, Long> scan(Minecraft client) {
        Map<String, Long> found = new HashMap<>();
        var inventory = client.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            String id = idOf(stack);
            if (id != null) found.merge(id, (long) stack.getCount(), Long::sum);
        }
        return found;
    }

    private static void tick(Minecraft client) {
        ticks++;
        if (ticks % 600 == 0) save();
        if (Settings.get().profit && Settings.get().profitIdle && Settings.get().profitIdleEnd == 1
                && !paused && hasGained() && ticks - lastGain >= idleLimit()) {
            startOver(client);
        }
        if (!active() || client.player == null || Stats.area().isEmpty()) {
            baseline = null;
            beforeMenu = null;
            pending.clear();
            return;
        }
        if (Settings.get().profit) fetchPrices();
        if (client.gui.screen() == null && client.options.keyAttack.isDown() && client.hitResult != null
                && client.hitResult.getType() == HitResult.Type.BLOCK) {
            lastMined = ticks;
        }
        // The clock starts when you start mining, so your first drops have time behind them
        if (Settings.get().profit && !paused && clockRunning()) {
            data().activeTicks++;
            dirty = true;
        }
        if (ticks > corpseExpires) fromCorpse.clear();
        if (ticks > movedExpires) movedByMenu.clear();

        // Changing servers refills your inventory
        if (client.level != level) {
            level = client.level;
            baseline = null;
            beforeMenu = null;
            settle = 60;
        }

        if (client.gui.screen() instanceof AbstractContainerScreen<?>) {
            if (beforeMenu == null) beforeMenu = baseline;
            baseline = null;
            settle = 10;
        } else if (settle > 0) {
            settle--;
        } else if (ticks % 5 == 0) {
            Map<String, Long> now = scan(client);
            if (beforeMenu != null) {
                beforeMenu.forEach((id, had) -> {
                    long gone = had - now.getOrDefault(id, 0L);
                    if (gone > 0) {
                        movedByMenu.merge(id, gone, Long::sum);
                        movedExpires = ticks + 900;
                    }
                });
                beforeMenu = null;
            } else if (baseline != null) {
                Set<String> ids = new HashSet<>(now.keySet());
                ids.addAll(baseline.keySet());
                for (String id : ids) {
                    long change = now.getOrDefault(id, 0L) - baseline.getOrDefault(id, 0L);
                    // Keys used on corpses are counted from the corpse message instead
                    if (change == 0 || (change < 0 && id.endsWith("_KEY"))) continue;
                    pending.add(new Pending(ticks + 40, id, change));
                }
            }
            baseline = now;
        }

        Map<String, Long> changes = new HashMap<>();
        pending.removeIf(p -> {
            if (ticks < p.due()) return false;
            long amount = p.amount();
            if (amount > 0) amount -= use(fromCorpse, p.id(), amount);
            // A negative amount is usually a compactor turning items into bigger ones
            if (amount != 0) changes.merge(p.id(), amount, Long::sum);
            return true;
        });
        if (!changes.isEmpty()) record(changes);
    }

    // Bazaar prices from Hypixel's public API, refreshed every five minutes
    static void fetchPrices() {
        long time = System.currentTimeMillis();
        if (fetching || time < nextFetch) return;
        fetching = true;
        nextFetch = time + 300_000;
        var request = HttpRequest.newBuilder(URI.create("https://api.hypixel.net/v2/skyblock/bazaar")).build();
        HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
            try {
                if (error != null || response.statusCode() != 200) throw new IllegalStateException("No prices", error);
                JsonObject products = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("products");
                Map<String, double[]> prices = new HashMap<>();
                for (String id : ITEMS.keySet()) {
                    if (!products.has(id)) continue;
                    JsonObject status = products.getAsJsonObject(id).getAsJsonObject("quick_status");
                    // "sellPrice" is what you get selling now, "buyPrice" is what a sell offer can get
                    prices.put(id, new double[] {status.get("sellPrice").getAsDouble(), status.get("buyPrice").getAsDouble()});
                }
                bazaar = prices;
            } catch (Exception e) {
                System.out.println("[blueminingclues] Couldn't get bazaar prices: " + e);
                nextFetch = System.currentTimeMillis() + 60_000;
            }
            fetching = false;
        });
    }

    static double price(String id) {
        int mode = Math.floorMod(Settings.get().profitPrices, 3);
        double[] market = bazaar.get(id);
        if (mode < 2 && market != null && market[mode] > 0) return market[mode] * (1 - BAZAAR_TAX);
        return ITEMS.get(id).npc();
    }

    // What a key costs you to get, which can be far above what it sells for
    private static double cost(String id) {
        double[] market = bazaar.get(id);
        return market != null && market[1] > 0 ? market[1] : ITEMS.get(id).npc();
    }

    static List<String> lines() {
        Settings s = Settings.get();
        List<Line> gems = new ArrayList<>();
        List<Line> others = new ArrayList<>();
        data().counts.forEach((id, amount) -> {
            Item item = ITEMS.get(id);
            if (item == null) return;
            (id.endsWith("_GEM") ? gems : others).add(new Line(item.name(), amount, amount * price(id)));
        });
        data().keys.forEach((id, used) -> {
            if (ITEMS.containsKey(id)) others.add(new Line(ITEMS.get(id).name() + " (used)", used, -used * cost(id)));
        });

        double total = total(gems) + total(others);
        List<String> lines = new ArrayList<>();
        String header = "Mining profit: " + money(total);
        long seconds = data().activeTicks / 20;
        if (s.profitTimer) {
            // A few seconds of mining would give a wild rate, so wait for a minute
            header += "  (" + (seconds >= 60 ? money(total * 3600 / seconds) : "--") + "/h)";
        }
        lines.add(header);
        if (s.profitTimer) {
            String time = "Time: " + clock(seconds);
            if (paused) time += "  (paused)";
            else if (!clockRunning()) time += "  (waiting for you to mine)";
            lines.add(time);
        }
        if (s.profitIdle && !paused && hasGained() && ticks - lastGain >= QUIET) {
            long left = (idleLimit() - (ticks - lastGain) + 19) / 20;
            if (left > 0) lines.add((s.profitIdleEnd == 1 ? "Starts over in: " : "Timer stops in: ") + clock(left));
            else lines.add("No profit for " + idleMinutes() + " minutes, timer stopped");
        }
        if (s.profitPrices != 2 && bazaar.isEmpty()) lines.add("Getting bazaar prices...");

        if (s.profitSplit) {
            lines.add("Gemstones: " + money(total(gems)));
            list(lines, gems, "  ");
            lines.add("Everything else: " + money(total(others)));
            list(lines, others, "  ");
        } else {
            List<Line> all = new ArrayList<>(gems);
            all.addAll(others);
            list(lines, all, "");
        }
        return lines;
    }

    private static boolean hasGained() {
        return lastGain > Integer.MIN_VALUE / 2;
    }

    private static int idleMinutes() {
        return Math.clamp(Settings.get().profitIdleMinutes, 5, 15);
    }

    private static int idleLimit() {
        return idleMinutes() * 1200;
    }

    // With the idle timer on it decides when the clock stops, otherwise it's two minutes
    private static boolean clockRunning() {
        if (Settings.get().profitIdle && hasGained()) return ticks - lastGain < idleLimit();
        return ticks - Math.max(lastGain, lastMined) < IDLE;
    }

    private static void startOver(Minecraft client) {
        double total = 0;
        for (var entry : data().counts.entrySet()) {
            if (ITEMS.containsKey(entry.getKey())) total += entry.getValue() * price(entry.getKey());
        }
        for (var entry : data().keys.entrySet()) {
            if (ITEMS.containsKey(entry.getKey())) total -= entry.getValue() * cost(entry.getKey());
        }
        // Say what it was, since it's about to be gone
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("[blueminingclues] No profit for " + idleMinutes()
                    + " minutes, so the profit tracker started over. It was " + money(total) + " over "
                    + clock(data().activeTicks / 20) + "."));
        }
        reset();
    }

    static String clock(long seconds) {
        if (seconds < 3600) return String.format("%d:%02d", seconds / 60, seconds % 60);
        return String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    private static double total(List<Line> lines) {
        return lines.stream().mapToDouble(Line::value).sum();
    }

    private static void list(List<String> out, List<Line> lines, String indent) {
        lines.sort(Comparator.comparingDouble((Line line) -> -Math.abs(line.value())));
        int shown = Math.min(lines.size(), Settings.get().profitLines);
        for (Line line : lines.subList(0, shown)) {
            // Some rare drops are only sold on the auction house
            String worth = line.value() == 0 ? "no price" : money(line.value());
            out.add(indent + line.name() + " x" + String.format("%,d", line.amount()) + "  " + worth);
        }
        if (shown > 0 && shown < lines.size()) {
            out.add(indent + "+" + (lines.size() - shown) + " more  " + money(total(lines.subList(shown, lines.size()))));
        }
    }

    static String money(double value) {
        double size = Math.abs(value);
        if (size >= 1_000_000_000) return String.format("%.2fB", value / 1_000_000_000);
        if (size >= 1_000_000) return String.format("%.2fM", value / 1_000_000);
        if (size >= 1_000) return String.format("%.1fk", value / 1_000);
        return String.format("%.0f", value);
    }
}
