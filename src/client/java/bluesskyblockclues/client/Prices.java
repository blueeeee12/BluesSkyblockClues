// Bazaar and NPC prices are from Hypixel's public API. Auction prices are from SkyCofl (sky.coflnet.com)
package bluesskyblockclues.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

// Price lines on SkyBlock items, and what an item is worth with its upgrades
public class Prices {
    // What something is looked up by. "rarity" is only used for pets
    record Key(String id, String rarity) {
        Key {
            // No rarity means any rarity
            if (rarity == null) rarity = "";
        }
    }

    // An auction price. Negative means there's none, so it isn't asked for again straight away
    private record Auction(double lowest, double average, long at) {}

    static volatile Map<String, double[]> bazaar = Map.of();
    static volatile Map<String, Double> npc = Map.of();
    private static final Map<Key, Auction> auctions = new ConcurrentHashMap<>();
    private static final Set<Key> wanted = new LinkedHashSet<>();
    private static final long KEEP = 300_000;
    private static volatile long nextBazaar;
    private static long nextAuction;
    private static boolean askedNpc;

    public static void init() {
        ItemTooltipCallback.EVENT.register((stack, context, type, tooltip) -> add(stack, tooltip));
        ClientTickEvents.END_CLIENT_TICK.register(client -> send());
    }

    static CompoundTag data(ItemStack stack) {
        return Cache.data(stack);
    }

    // The name the bazaar or auction house knows this item by, or null for things that aren't SkyBlock items
    static Key key(CompoundTag tag) {
        String id = tag.getStringOr("id", "");
        if (id.isEmpty() || id.equals("SKYBLOCK_MENU")) return null;
        if (id.equals("PET")) {
            try {
                JsonObject pet = JsonParser.parseString(tag.getStringOr("petInfo", "")).getAsJsonObject();
                return new Key("PET_" + pet.get("type").getAsString(), pet.get("tier").getAsString());
            } catch (Exception e) {
                return null;
            }
        }
        if (id.equals("ENCHANTED_BOOK")) {
            CompoundTag enchants = tag.getCompoundOrEmpty("enchantments");
            // A book with one enchant is sold on the bazaar as that enchant
            if (enchants.size() == 1) {
                String name = enchants.keySet().iterator().next();
                return new Key(enchant(name, enchants.getIntOr(name, 1)), "");
            }
        }
        return new Key(id, "");
    }

    private static String enchant(String name, int level) {
        return "ENCHANTMENT_" + name.toUpperCase() + "_" + level;
    }

    private static void send() {
        long now = System.currentTimeMillis();
        Key key;
        synchronized (wanted) {
            // SkyCofl allows 100 requests a minute, and each item takes two
            if (wanted.isEmpty() || now < nextAuction) return;
            key = wanted.iterator().next();
            wanted.remove(key);
        }
        nextAuction = now + 1300;
        // Keep showing the old price while the new one loads
        auctions.compute(key, (k, a) -> new Auction(a == null ? -1 : a.lowest(), a == null ? -1 : a.average(), now));
        String base = "https://sky.coflnet.com/api/item/price/" + key.id().replace(":", "%3A");
        String filter = key.rarity().isEmpty() ? "" : "?Rarity=" + key.rarity();
        get(base + "/bin" + filter, body -> {
            JsonElement lowest = JsonParser.parseString(body).getAsJsonObject().get("lowest");
            if (lowest == null) return;
            double value = lowest.getAsDouble();
            auctions.compute(key, (k, a) -> new Auction(value > 0 ? value : -1, a == null ? -1 : a.average(), now));
        });
        get(base + "/history/day" + filter, body -> {
            double value = average(body);
            auctions.compute(key, (k, a) -> new Auction(a == null ? -1 : a.lowest(), value, now));
        });
    }

    // Sales over the last day, weighted by how many sold each hour
    static double average(String body) {
        double sum = 0;
        double volume = 0;
        for (JsonElement element : JsonParser.parseString(body).getAsJsonArray()) {
            JsonObject hour = element.getAsJsonObject();
            if (!hour.has("avg") || !hour.has("volume")) continue;
            double sold = hour.get("volume").getAsDouble();
            sum += hour.get("avg").getAsDouble() * sold;
            volume += sold;
        }
        return volume > 0 ? sum / volume : -1;
    }

    private static void get(String url, Consumer<String> then) {
        get(url, then, () -> {});
    }

    private static void get(String url, Consumer<String> then, Runnable failed) {
        var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("User-Agent", "bluesskyblockclues").build();
        Cache.HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
            if (error != null || response.statusCode() != 200) {
                failed.run();
                return;
            }
            try {
                then.accept(response.body());
            } catch (Exception e) {
                System.out.println("[BluesSkyblockClues] Couldn't read prices from " + url + ": " + e);
                failed.run();
            }
        });
    }

    static void refresh() {
        long now = System.currentTimeMillis();
        if (now >= nextBazaar) {
            nextBazaar = now + KEEP;
            get("https://api.hypixel.net/v2/skyblock/bazaar", body -> {
                JsonObject products = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("products");
                Map<String, double[]> prices = new HashMap<>();
                for (var entry : products.entrySet()) {
                    JsonObject status = entry.getValue().getAsJsonObject().getAsJsonObject("quick_status");
                    // Buying costs the "buyPrice", selling gets you the "sellPrice"
                    prices.put(entry.getKey(), new double[] {
                            status.get("buyPrice").getAsDouble(), status.get("sellPrice").getAsDouble()});
                }
                bazaar = prices;
            }, () -> nextBazaar = System.currentTimeMillis() + 60_000);
        }
        if (!askedNpc) {
            askedNpc = true;
            get("https://api.hypixel.net/v2/resources/skyblock/items", body -> {
                Map<String, Double> prices = new HashMap<>();
                for (JsonElement element : JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("items")) {
                    JsonObject item = element.getAsJsonObject();
                    if (item.has("npc_sell_price")) {
                        prices.put(item.get("id").getAsString(), item.get("npc_sell_price").getAsDouble());
                    }
                }
                npc = prices;
            });
        }
    }

    // The auction price if it's known, and asks for it if it isn't
    private static Auction auction(Key key) {
        Auction known = auctions.get(key);
        if (known == null || System.currentTimeMillis() - known.at() > KEEP) {
            synchronized (wanted) {
                wanted.add(key);
            }
        }
        return known;
    }

    // What one of something costs to get: bazaar, then lowest BIN. Negative if neither is known
    static double worth(Key key) {
        double[] market = bazaar.get(key.id());
        if (market != null) return market[0] > 0 ? market[0] : -1;
        Auction a = auction(key);
        return a == null ? -1 : a.lowest();
    }

    // Each upgrade on the item and what it would cost to buy again
    static Map<String, Double> upgrades(CompoundTag tag) {
        Map<String, Double> parts = new java.util.LinkedHashMap<>();
        if (tag.getIntOr("rarity_upgrades", 0) > 0) put(parts, "Recombobulator", "RECOMBOBULATOR_3000", 1);
        int potatoes = tag.getIntOr("hot_potato_count", 0);
        put(parts, "Hot potato books", "HOT_POTATO_BOOK", Math.min(potatoes, 10));
        put(parts, "Fuming potato books", "FUMING_POTATO_BOOK", potatoes - 10);
        put(parts, "Art of War", "THE_ART_OF_WAR", tag.getIntOr("art_of_war_count", 0));

        if (!tag.getStringOr("id", "").equals("ENCHANTED_BOOK")) {
            CompoundTag enchants = tag.getCompoundOrEmpty("enchantments");
            double total = 0;
            for (String name : enchants.keySet()) {
                double[] market = bazaar.get(enchant(name, enchants.getIntOr(name, 1)));
                if (market != null) total += market[0];
            }
            if (total > 0) parts.put("Enchants", total);
        }

        CompoundTag gems = tag.getCompoundOrEmpty("gems");
        double total = 0;
        for (String slot : gems.keySet()) {
            int under = slot.lastIndexOf('_');
            if (under < 0 || slot.endsWith("_gem")) continue;
            // Perfect gems are stored with extra data, the rest as just their quality
            String quality = gems.getStringOr(slot, gems.getCompoundOrEmpty(slot).getStringOr("quality", ""));
            String type = gems.getStringOr(slot + "_gem", slot.substring(0, under));
            double[] market = bazaar.get(quality + "_" + type + "_GEM");
            if (market != null) total += market[0];
        }
        if (total > 0) parts.put("Gemstones", total);

        for (String part : new String[] {"drill_part_engine", "drill_part_fuel_tank", "drill_part_upgrade_module"}) {
            String id = tag.getStringOr(part, "");
            if (!id.isEmpty()) {
                double price = worth(new Key(id.toUpperCase(), ""));
                if (price > 0) parts.merge("Drill parts", price, Double::sum);
            }
        }
        return parts;
    }

    private static void put(Map<String, Double> parts, String name, String id, int amount) {
        double[] market = bazaar.get(id);
        if (amount > 0 && market != null && market[0] > 0) parts.put(name, market[0] * amount);
    }

    static String coins(double value) {
        return value < 100 ? String.format("%,.1f", value) : String.format("%,d", Math.round(value));
    }

    private static void line(List<Component> tooltip, String label, ChatFormatting color, double each, int count) {
        if (each <= 0) return;
        var text = Component.literal(label + ": ").withStyle(color)
                .append(Component.literal(coins(each * count) + " coins").withStyle(ChatFormatting.DARK_AQUA));
        if (count > 1) {
            text.append(Component.literal(" (" + coins(each) + " each)").withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(text);
    }

    static void add(ItemStack stack, List<Component> tooltip) {
        Settings s = Settings.get();
        if (!s.priceTooltips || stack.isEmpty()) return;
        CompoundTag tag = data(stack);
        Key key = key(tag);
        if (key == null) return;
        refresh();
        int count = stack.getCount();

        if (s.priceNpc) line(tooltip, "NPC sell", ChatFormatting.YELLOW, npc.getOrDefault(key.id(), -1.0), count);
        double[] market = bazaar.get(key.id());
        Auction a = null;
        if (market != null) {
            if (s.priceBazaar) {
                line(tooltip, "Bazaar buy", ChatFormatting.GOLD, market[0], count);
                line(tooltip, "Bazaar sell", ChatFormatting.GOLD, market[1], count);
            }
        } else if (!bazaar.isEmpty() && (s.priceLowest || s.priceAverage || s.priceValue)) {
            a = auction(key);
            if (a != null && s.priceLowest) line(tooltip, "Lowest BIN", ChatFormatting.GOLD, a.lowest(), count);
            if (a != null && s.priceAverage) line(tooltip, "24h average", ChatFormatting.GOLD, a.average(), count);
        }

        if (s.priceValue) {
            Map<String, Double> parts = upgrades(tag);
            if (a == null && market == null && !bazaar.isEmpty()) a = auction(key);
            // The item itself: its market price, or what an NPC pays when it has no market
            double base = market != null ? market[0] : a != null && a.lowest() > 0 ? a.lowest() : npc.getOrDefault(key.id(), -1.0);
            if (!parts.isEmpty()) {
                double added = parts.values().stream().mapToDouble(Double::doubleValue).sum();
                if (base > 0) {
                    tooltip.add(Component.literal("  Item: " + coins(base * count)).withStyle(ChatFormatting.DARK_GRAY));
                } else {
                    tooltip.add(Component.literal("  Item: price not known yet").withStyle(ChatFormatting.DARK_GRAY));
                }
                parts.forEach((name, value) -> tooltip.add(Component.literal("  + " + name + ": " + coins(value))
                        .withStyle(ChatFormatting.DARK_GRAY)));
                double value = Math.max(0, base) * count + added;
                line(tooltip, "Estimated value", ChatFormatting.GREEN, value, 1);
            }
        }
        if (a != null && a.lowest() > 0 && (s.priceLowest || s.priceAverage)) {
            tooltip.add(Component.literal("Auction prices by SkyCofl").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
