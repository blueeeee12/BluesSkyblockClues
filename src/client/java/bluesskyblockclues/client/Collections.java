// Collection menu formats adapted from SkyHanni (LGPL-2.1)
// https://github.com/hannibal002/SkyHanni
package bluesskyblockclues.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

// Shows how far you are from finishing the collections you pick
public class Collections {
    public static final String[] GOALS = {"Whole collection", "Next tier"};
    private static final String LIST_URL = "https://api.hypixel.net/v2/resources/skyblock/collections";

    public record Entry(String id, String name, String category, long[] tiers) {
        long max() {
            return tiers[tiers.length - 1];
        }
    }

    private static volatile Map<String, Entry> entries = new LinkedHashMap<>();
    private static Map<String, Long> totals;
    private static boolean dirty;
    private static int ticks;

    // What you've picked up since the game started, for the hourly rate
    private static class Rate {
        long amount;
        int activeTicks;
        int lastGain;
    }

    private static final Map<String, Rate> rates = new HashMap<>();

    private static final Pattern NAME = Pattern.compile("(.+?)(?: ([IVXL]+))?");
    private static final Pattern TOTAL = Pattern.compile("Total [Cc]ollected: ([\\d,.]+[kMB]?)");
    private static final Pattern PROGRESS = Pattern.compile("([\\d,.]+[kMB]?) ?/ ?[\\d,.]+[kMB]?\\s*$");
    private static final Pattern MEMBER = Pattern.compile("(?:\\[[^\\]]+\\] )?\\w{2,16}: ([\\d,.]+[kMB]?)");
    private static final Pattern LEVEL_UP = Pattern.compile(
            "COLLECTION LEVEL UP\\s+(.+?)\\s+(?:[IVXL]+[^A-Za-z0-9\\n]+)?([IVXL]+)\\s*$", Pattern.MULTILINE);

    // Bigger forms of mining items, so compactors don't lose progress
    private static final Map<String, String> FORMS = new HashMap<>();

    static {
        String pairs = "COBBLESTONE:COBBLESTONE COAL:COAL COAL_BLOCK:COAL IRON:IRON_INGOT IRON_BLOCK:IRON_INGOT "
                + "GOLD:GOLD_INGOT GOLD_BLOCK:GOLD_INGOT DIAMOND:DIAMOND DIAMOND_BLOCK:DIAMOND "
                + "LAPIS_LAZULI:INK_SACK:4 LAPIS_LAZULI_BLOCK:INK_SACK:4 EMERALD:EMERALD EMERALD_BLOCK:EMERALD "
                + "REDSTONE:REDSTONE REDSTONE_BLOCK:REDSTONE QUARTZ:QUARTZ QUARTZ_BLOCK:QUARTZ OBSIDIAN:OBSIDIAN "
                + "GLOWSTONE_DUST:GLOWSTONE_DUST GLOWSTONE:GLOWSTONE_DUST ICE:ICE PACKED_ICE:ICE "
                + "NETHERRACK:NETHERRACK ENDSTONE:ENDER_STONE SAND:SAND RED_SAND:SAND:1 RED_SAND_CUBE:SAND:1 "
                + "MITHRIL:MITHRIL_ORE HARD_STONE:HARD_STONE MYCELIUM:MYCEL MYCELIUM_CUBE:MYCEL "
                + "SULPHUR:SULPHUR_ORE SULPHUR_CUBE:SULPHUR_ORE GLACITE:GLACITE TUNGSTEN:TUNGSTEN UMBER:UMBER";
        for (String pair : pairs.split(" ")) {
            int colon = pair.indexOf(':');
            FORMS.put("ENCHANTED_" + pair.substring(0, colon), pair.substring(colon + 1));
        }
    }

    public static void init() {
        loadList();
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) onChat(ChatFormatting.stripFormatting(message.getString()));
        });
        ClientTickEvents.END_CLIENT_TICK.register(Collections::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> save());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "collections"), (graphics, delta) -> {
            Settings s = Settings.get();
            if ((s.collections && !s.trackedCollections.isEmpty() || s.bestiary && !s.trackedBestiary.isEmpty()) && !Hud.editing()
                    && Minecraft.getInstance().player != null && !Stats.area().isEmpty()) {
                Hud.scaled(graphics, "collections", Hud.x("collections", graphics.guiWidth()),
                        Hud.y("collections", graphics.guiHeight()),
                        () -> draw(graphics, s.collections ? s.trackedCollections : List.of()));
            }
        });
    }

    public static Map<String, Entry> entries() {
        return entries;
    }

    private static Path path(String name) {
        return FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-" + name + ".json");
    }

    // The list of collections and their tiers comes from Hypixel, with a saved copy for next time
    private static void loadList() {
        try {
            if (Files.exists(path("collection-list"))) parseList(Files.readString(path("collection-list")));
        } catch (Exception e) {
            e.printStackTrace();
        }
        var request = HttpRequest.newBuilder(URI.create(LIST_URL)).build();
        Cache.HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenAccept(response -> {
            try {
                if (response.statusCode() != 200) return;
                parseList(response.body());
                Files.writeString(path("collection-list"), response.body());
            } catch (Exception e) {
                System.out.println("[BluesSkyblockClues] Couldn't read the collection list: " + e);
            }
        });
    }

    private static void parseList(String json) {
        Map<String, Entry> found = new LinkedHashMap<>();
        JsonObject categories = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("collections");
        for (var category : categories.entrySet()) {
            JsonObject group = category.getValue().getAsJsonObject();
            for (var item : group.getAsJsonObject("items").entrySet()) {
                JsonObject info = item.getValue().getAsJsonObject();
                var tiers = info.getAsJsonArray("tiers");
                if (tiers.isEmpty()) continue;
                long[] needed = new long[tiers.size()];
                for (int i = 0; i < needed.length; i++) {
                    needed[i] = tiers.get(i).getAsJsonObject().get("amountRequired").getAsLong();
                }
                found.put(item.getKey(), new Entry(item.getKey(), info.get("name").getAsString(),
                        group.get("name").getAsString(), needed));
            }
        }
        if (!found.isEmpty()) entries = found;
    }

    private static Map<String, Long> totals() {
        if (totals == null) {
            try {
                if (Files.exists(path("collections"))) {
                    totals = new Gson().fromJson(Files.readString(path("collections")),
                            new TypeToken<Map<String, Long>>() {}.getType());
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            if (totals == null) totals = new HashMap<>();
        }
        return totals;
    }

    private static void save() {
        if (!dirty) return;
        try {
            Files.writeString(path("collections"), new Gson().toJson(totals()));
            dirty = false;
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // Returns null if you haven't opened the menu for it yet
    public static Long total(String id) {
        return totals().get(id);
    }

    private static void set(String id, long amount) {
        Long old = totals().put(id, amount);
        if (old == null || old != amount) dirty = true;
    }

    private static Entry byName(String name) {
        for (Entry entry : entries.values()) {
            if (entry.name().equalsIgnoreCase(name)) return entry;
        }
        return null;
    }

    // The item id for a collection's own item, or a bigger form of it
    static String itemId(String name) {
        Entry entry = byName(name);
        if (entry != null) return entry.id();
        if (name.equals("Red Mushroom")) return "RED_MUSHROOM";
        if (name.equals("Brown Mushroom")) return "BROWN_MUSHROOM";
        if (name.startsWith("Enchanted ")) {
            String base = name.substring(10);
            boolean block = base.endsWith(" Block");
            entry = byName(block ? base.substring(0, base.length() - 6) : base);
            if (entry != null) return (block ? "BLOCK_OF:" : "ENCHANTED:") + entry.id();
        }
        return null;
    }

    static boolean known(String id) {
        return convert(id) != null;
    }

    private record Units(String collection, long each) {}

    // Which collection an item counts toward, and how many it's worth
    private static Units convert(String id) {
        if (id.endsWith("_GEM")) {
            long each = id.startsWith("ROUGH") ? 1 : id.startsWith("FLAWED") ? 80 : id.startsWith("FINE") ? 6400
                    : id.startsWith("FLAWLESS") ? 512000 : 40960000;
            return new Units("GEMSTONE_COLLECTION", each);
        }
        if (id.equals("RED_MUSHROOM") || id.equals("BROWN_MUSHROOM")) return new Units("MUSHROOM_COLLECTION", 1);
        if (id.startsWith("ENCHANTED:")) return new Units(id.substring(10), 160);
        if (id.startsWith("BLOCK_OF:")) return new Units(id.substring(9), 25600);
        // Flint comes from gravel
        if (id.equals("FLINT")) return new Units("GRAVEL", 1);
        if (id.equals("ENCHANTED_FLINT")) return new Units("GRAVEL", 160);
        if (id.equals("PACKED_ICE")) return new Units("ICE", 9);
        String base = FORMS.get(id);
        if (base != null) return new Units(base, Math.max(1, Math.round(Profit.npc(id) / Profit.npc(base))));
        return entries.containsKey(id) ? new Units(id, 1) : null;
    }

    // How many of an item would have gone into making the other items listed, of the same collection
    static long compacted(String id, Map<String, Long> made) {
        Units from = convert(id);
        if (from == null) return 0;
        long units = 0;
        for (var entry : made.entrySet()) {
            Units into = convert(entry.getKey());
            if (into != null && into.collection().equals(from.collection()) && into.each() > from.each()) {
                units += entry.getValue() * into.each();
            }
        }
        return units / from.each();
    }

    // Called with everything that changed at once, so compacting cancels itself out
    static void gained(Map<String, Long> items) {
        Map<String, Long> sums = new HashMap<>();
        items.forEach((id, amount) -> {
            Units units = convert(id);
            if (units != null) sums.merge(units.collection(), amount * units.each(), Long::sum);
        });
        // Collections never go down, and only ones we've read can be added to
        sums.forEach((collection, amount) -> {
            if (amount <= 0) return;
            Rate rate = rates.computeIfAbsent(collection, key -> new Rate());
            rate.amount += amount;
            activity.gain();
            rate.lastGain = ticks;
            if (totals().containsKey(collection)) set(collection, totals().get(collection) + amount);
        });
    }

    private static long number(String text) {
        double scale = 1;
        if (text.endsWith("k")) scale = 1_000;
        else if (text.endsWith("M")) scale = 1_000_000;
        else if (text.endsWith("B")) scale = 1_000_000_000;
        if (scale > 1) text = text.substring(0, text.length() - 1);
        return Math.round(Double.parseDouble(text.replace(",", "")) * scale);
    }

    private static int roman(String text) {
        int total = 0;
        int previous = 0;
        for (int i = text.length() - 1; i >= 0; i--) {
            int value = switch (text.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                default -> 50;
            };
            total += value < previous ? -value : value;
            previous = value;
        }
        return total;
    }

    static final Activity activity = new Activity();

    public static void resetRates() {
        activity.reset();
        rates.clear();
    }

    // Returns -1 until there is a minute of data to work from
    private static long perHour(String id) {
        Rate rate = rates.get(id);
        if (rate == null || rate.activeTicks < 1200) return -1;
        return rate.amount * 72000 / rate.activeTicks;
    }

    static void onChat(String text) {
        Matcher m = LEVEL_UP.matcher(text);
        if (!m.find()) return;
        Entry entry = byName(m.group(1));
        if (entry == null) return;
        int tier = Math.min(roman(m.group(2)), entry.tiers().length);
        if (tier < 1) return;
        set(entry.id(), Math.max(totals().getOrDefault(entry.id(), 0L), entry.tiers()[tier - 1]));
    }

    // One item in a menu like "Mining Collections"
    static void readListItem(String title, List<String> lore) {
        Matcher name = NAME.matcher(title);
        if (!name.matches()) return;
        Entry entry = byName(name.group(1));
        if (entry == null || lore.stream().noneMatch(line -> line.contains("Click to view"))) return;

        Long amount = null;
        for (String line : lore) {
            Matcher m = TOTAL.matcher(line);
            if (m.find()) {
                amount = number(m.group(1));
                break;
            }
            m = PROGRESS.matcher(line);
            if (m.find()) amount = number(m.group(1));
        }
        if (amount == null) {
            // Finished co-op collections only list what each member got
            int start = lore.indexOf("Co-op Contributions:");
            for (int i = start + 1; start >= 0 && i < lore.size() && !lore.get(i).isBlank(); i++) {
                Matcher m = MEMBER.matcher(lore.get(i).strip());
                if (m.matches()) amount = (amount == null ? 0 : amount) + number(m.group(1));
            }
        }
        // The top tier in the name means it's finished, whatever the numbers were rounded to
        if (name.group(2) != null && roman(name.group(2)) >= entry.tiers().length) {
            // Keep a higher count we already had if the menu gives no number
            amount = Math.max(entry.max(), amount != null ? amount : totals().getOrDefault(entry.id(), 0L));
        } else if (amount == null && lore.stream().anyMatch(line -> line.startsWith("Progress to "))) {
            amount = 0L;
        }
        if (amount != null) set(entry.id(), amount);
    }

    // The menu for a single collection, like "Coal Collection"
    static void readSingle(String title, List<String> lore) {
        Entry entry = byName(title);
        if (entry == null) return;
        for (String line : lore) {
            Matcher m = TOTAL.matcher(line);
            if (m.find()) set(entry.id(), number(m.group(1)));
        }
    }

    private static List<String> lore(ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return List.of();
        return lore.lines().stream().map(line -> ChatFormatting.stripFormatting(line.getString())).toList();
    }

    private static void readMenu(AbstractContainerScreen<?> screen) {
        String title = ChatFormatting.stripFormatting(screen.getTitle().getString());
        if (title.endsWith(" Collections")) {
            for (Slot slot : screen.getMenu().slots) {
                if (slot.container instanceof Inventory || !slot.hasItem()) continue;
                ItemStack stack = slot.getItem();
                readListItem(ChatFormatting.stripFormatting(stack.getHoverName().getString()), lore(stack));
            }
        } else if (title.endsWith(" Collection") && screen.getMenu().slots.size() > 4) {
            readSingle(title.substring(0, title.length() - 11), lore(screen.getMenu().slots.get(4).getItem()));
        }
    }

    private static void tick(Minecraft client) {
        ticks++;
        if (ticks % 600 == 0) save();
        // The clock stops after two minutes without picking any up
        for (Rate rate : rates.values()) {
            if (ticks - rate.lastGain < 2400) rate.activeTicks++;
        }
        if (ticks % 5 == 0 && Settings.get().collections && !Stats.area().isEmpty()
                && client.gui.screen() instanceof AbstractContainerScreen<?> screen) {
            readMenu(screen);
        }
    }

    public static String tierName(int tier) {
        String[] tens = {"", "X", "XX", "XXX"};
        String[] ones = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX"};
        return tens[Math.min(3, tier / 10)] + ones[tier % 10];
    }

    private static void draw(GuiGraphicsExtractor graphics, List<String> ids) {
        Settings s = Settings.get();
        var font = Minecraft.getInstance().font;
        int x = Hud.x("collections", graphics.guiWidth());
        int y = Hud.y("collections", graphics.guiHeight());
        for (String id : ids) {
            Entry entry = entries.get(id);
            if (entry == null) continue;
            Long total = total(id);
            String text;
            String numbers = null;
            double progress = 0;
            boolean done = false;
            if (total == null) {
                text = entry.name() + ": open " + entry.category() + " Collections to sync";
            } else if (total >= entry.max()) {
                text = entry.name() + ": completed!";
                numbers = String.format("%,d / %,d", total, entry.max());
                progress = 1;
                done = true;
            } else {
                int tier = 0;
                while (total >= entry.tiers()[tier]) tier++;
                long next = entry.tiers()[tier];
                long before = tier == 0 ? 0 : entry.tiers()[tier - 1];
                text = String.format("%s: %,d to tier %s", entry.name(), next - total, tierName(tier + 1));
                if (next < entry.max()) text += String.format("  (%,d to finish)", entry.max() - total);
                boolean toNext = s.collectionGoal == 1;
                numbers = String.format("%,d / %,d", total, toNext ? next : entry.max());
                progress = toNext ? (double) (total - before) / (next - before) : (double) total / entry.max();
            }
            int color = done ? Colors.argb("barDone") : Colors.argb("collections");
            graphics.text(font, text, x, y, color, true);
            y += 10;

            String above = s.collectionNumbers && numbers != null ? numbers : "";
            long hourly = perHour(id);
            if (s.collectionHourly) {
                above += (above.isEmpty() ? "" : "  ") + (hourly < 0 ? "--/h" : String.format("%,d/h", hourly));
            }
            if (!above.isEmpty()) {
                graphics.text(font, above, x, y, color, true);
                y += 10;
            }
            if (s.collectionBar && total != null) {
                graphics.fill(x, y, x + 122, y + 6, 0xC0000000);
                int width = (int) (120 * Math.clamp(progress, 0, 1));
                graphics.fill(x + 1, y + 1, x + 1 + width, y + 5, Colors.argb(done ? "barDone" : "bar"));
                y += 9;
            }
        }
        if (Activity.shown() && activity.started()) {
            graphics.text(font, activity.line(System.currentTimeMillis()), x, y, Colors.argb("collections"), true);
            y += 10;
        }
        if (s.bestiary) Bestiary.draw(graphics, x, y);
    }

    // Stand-in shown while moving the HUD
    static void drawSample(GuiGraphicsExtractor graphics) {
        var font = Minecraft.getInstance().font;
        int x = Hud.x("collections", graphics.guiWidth());
        int y = Hud.y("collections", graphics.guiHeight());
        Settings s = Settings.get();
        graphics.text(font, "Coal: 12,655 to tier VII", x, y, Colors.argb("collections"), true);
        if (s.collectionNumbers || s.collectionHourly) {
            y += 10;
            graphics.text(font, "12,345 / 50,000  8,200/h", x, y, Colors.argb("collections"), true);
        }
        if (s.collectionBar) {
            graphics.fill(x, y + 10, x + 122, y + 16, 0xC0000000);
            graphics.fill(x + 1, y + 11, x + 31, y + 15, Colors.argb("bar"));
        }
    }
}
