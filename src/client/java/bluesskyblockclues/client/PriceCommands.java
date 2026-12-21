// Price commands ported from Feesh by Sleepy-Panda (Apache-2.0), https://github.com/Sleepy-Panda/Feesh
// Shop lists (data/feeshshops.json), craft amounts and the pet list come from it
package bluesskyblockclues.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

// Chat commands that work out what fishing things are worth:
//   /bscpetprices      levelling fishing pets from 1 to 100
//   /bscgearprices     crafting fishing gear from its fragments, per fragment
//   /bscfearmongerer   Fear Mongerer's shop, against selling the candy as it is
//   /bscjunkerjoel     Junker Joel's shop
//   /bscterry          Terry's shop
//   /bscbests          your fishing personal bests
// Bazaar items count at their instant-sell price, everything else at its lowest BIN. Hover a line for the breakdown
public class PriceCommands {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final double PET_MAX_XP = 25_353_230.0;
    private static final String[] RARITIES = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};

    record Pet(String name, String rarity, int xpMultiplier) {}

    private static final List<Pet> PETS = List.of(new Pet("Blue Whale", "LEGENDARY", 1), new Pet("Flying Fish", "LEGENDARY", 1),
            new Pet("Flying Fish", "MYTHIC", 1), new Pet("Baby Yeti", "LEGENDARY", 1), new Pet("Baby Yeti", "MYTHIC", 1),
            new Pet("Penguin", "LEGENDARY", 1), new Pet("Spinosaurus", "LEGENDARY", 1), new Pet("Megalodon", "LEGENDARY", 1),
            new Pet("Ammonite", "LEGENDARY", 1), new Pet("Squid", "LEGENDARY", 1), new Pet("Dolphin", "LEGENDARY", 1),
            new Pet("Dolphin", "MYTHIC", 1), new Pet("Reindeer", "LEGENDARY", 2), new Pet("Hermit Crab", "LEGENDARY", 1),
            new Pet("Hermit Crab", "MYTHIC", 1), new Pet("Seal", "LEGENDARY", 1));

    // { fragment id, fragment name, then pairs of item id, item name, fragments needed }
    private static final Object[][] CRAFTS = {
            {"MAGMA_LORD_FRAGMENT", "Magma Lord Fragment", "MAGMA_LORD_HELMET", "Magma Lord Helmet", 5, "MAGMA_LORD_CHESTPLATE", "Magma Lord Chestplate", 8,
                    "MAGMA_LORD_LEGGINGS", "Magma Lord Leggings", 7, "MAGMA_LORD_BOOTS", "Magma Lord Boots", 4, "MAGMA_LORD_GAUNTLET", "Magma Lord Necklace", 5},
            {"THUNDER_SHARDS", "Thunder Fragment", "THUNDER_HELMET", "Thunder Helmet", 5, "THUNDER_CHESTPLATE", "Thunder Chestplate", 8,
                    "THUNDER_LEGGINGS", "Thunder Leggings", 7, "THUNDER_BOOTS", "Thunder Boots", 4, "THUNDERBOLT_NECKLACE", "Thunderbolt Necklace", 5},
            {"WALNUT", "Walnut", "NUTCRACKER_HELMET", "Nutcracker Helmet", 15, "NUTCRACKER_CHESTPLATE", "Nutcracker Chestplate", 24,
                    "NUTCRACKER_LEGGINGS", "Nutcracker Leggings", 21, "NUTCRACKER_BOOTS", "Nutcracker Boots", 12},
            {"DIVER_FRAGMENT", "Emperor's Skull", "EMPEROR_TALISMAN", "Emperor's Talisman", 4, "EMPEROR_RING", "Emperor's Ring", 16,
                    "EMPEROR_ARTIFACT", "Emperor's Artifact", 64}};

    private static final Map<String, String> MATERIAL_NAMES = Map.of("GREEN_CANDY", "Green Candy", "PURPLE_CANDY", "Purple Candy",
            "BAT_TALISMAN", "Bat Talisman", "RUSTY_COIN", "Rusty Coin", "BUSTED_BELT_BUCKLE", "Busted Belt Buckle",
            "OLD_LEATHER_BOOT", "Old Leather Boot", "ICE_HUNK", "Hunk of Ice", "BLUE_ICE_HUNK", "Hunk of Blue Ice");

    private static JsonObject shops;

    public static void init() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            dispatcher.register(ClientCommands.literal("bscpetprices").executes(c -> run(PriceCommands::pets)));
            dispatcher.register(ClientCommands.literal("bscgearprices").executes(c -> run(PriceCommands::gear)));
            dispatcher.register(ClientCommands.literal("bscfearmongerer").executes(c -> run(() -> shop("fear", "Fear Mongerer shop prices"))));
            dispatcher.register(ClientCommands.literal("bscjunkerjoel").executes(c -> run(() -> shop("joel", "Junker Joel shop prices"))));
            dispatcher.register(ClientCommands.literal("bscterry").executes(c -> run(() -> shop("terry", "Terry shop prices"))));
            dispatcher.register(ClientCommands.literal("bscbests").executes(c -> run(PriceCommands::bests)));
        });
    }

    private static int run(Runnable r) {
        try {
            r.run();
        } catch (Exception e) {
            say(Component.literal("Couldn't work that out: " + e.getMessage()).withStyle(ChatFormatting.RED));
        }
        return 1;
    }

    private static void say(Component line) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.sendSystemMessage(line);
        });
    }

    private static void title(String text, String sub) {
        say(Component.literal("[BluesSkyblockClues] " + text).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
        if (!sub.isEmpty()) say(Component.literal(sub).withStyle(ChatFormatting.GRAY));
    }

    // ---- Prices ----

    private static CompletableFuture<String> fetch(String url) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("User-Agent", "bluesskyblockclues").build();
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(r -> r.statusCode() == 200 ? r.body() : null);
    }

    private static volatile Map<String, double[]> bazaar = Map.of();

    private static CompletableFuture<Void> loadBazaar() {
        if (!Prices.bazaar.isEmpty()) {
            bazaar = Prices.bazaar;
            return CompletableFuture.completedFuture(null);
        }
        return fetch("https://api.hypixel.net/v2/skyblock/bazaar").thenAccept(body -> {
            if (body == null) return;
            Map<String, double[]> prices = new HashMap<>();
            for (var e : JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("products").entrySet()) {
                JsonObject q = e.getValue().getAsJsonObject().getAsJsonObject("quick_status");
                prices.put(e.getKey(), new double[] {q.get("buyPrice").getAsDouble(), q.get("sellPrice").getAsDouble()});
            }
            bazaar = prices;
        });
    }

    // Lowest BIN on SkyCofl, with an optional filter like "Rarity=LEGENDARY&PetLevel=100"; -1 when there's none
    private static CompletableFuture<Double> lowestBin(String id, String filter) {
        String url = "https://sky.coflnet.com/api/item/price/" + id + "/bin" + (filter.isEmpty() ? "" : "?" + filter);
        return fetch(url).thenApply(body -> {
            if (body == null) return -1.0;
            var lowest = JsonParser.parseString(body).getAsJsonObject().get("lowest");
            return lowest == null || lowest.isJsonNull() ? -1.0 : lowest.getAsDouble();
        }).exceptionally(e -> -1.0);
    }

    // "BLACK_CAT;4" style pet ids from the shop lists become PET_BLACK_CAT at that rarity, level 1
    private static CompletableFuture<Double> price(String id) {
        if (id.contains(";")) {
            String[] parts = id.split(";");
            String rarity = RARITIES[Math.min(5, Integer.parseInt(parts[1]))];
            return lowestBin("PET_" + parts[0], "Rarity=" + rarity + "&PetLevel=1");
        }
        double[] market = bazaar.get(id);
        if (market != null && market[1] > 0) return CompletableFuture.completedFuture(market[1]);
        return lowestBin(id, "");
    }

    // Prices for every id, then the work on the main thread
    private static void withPrices(List<String> ids, java.util.function.Consumer<Map<String, Double>> then) {
        say(Component.literal("Looking up prices...").withStyle(ChatFormatting.GRAY));
        loadBazaar().thenCompose(v -> {
            Map<String, CompletableFuture<Double>> futures = new LinkedHashMap<>();
            for (String id : ids) futures.putIfAbsent(id, price(id));
            return CompletableFuture.allOf(futures.values().toArray(new CompletableFuture[0])).orTimeout(30, TimeUnit.SECONDS)
                    .handle((x, e) -> {
                        Map<String, Double> out = new HashMap<>();
                        futures.forEach((k, f) -> out.put(k, f.isDone() && !f.isCompletedExceptionally() ? f.join() : -1.0));
                        return out;
                    });
        }).thenAccept(prices -> Minecraft.getInstance().execute(() -> then.accept(prices)));
    }

    private static String money(double value) {
        return value < 0 ? "N/A" : Profit.money(value);
    }

    private static MutableComponent hover(MutableComponent line, String hover) {
        return line.withStyle(s -> s.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }

    // ---- Commands ----

    private static void pets() {
        Map<String, CompletableFuture<Double>> lookups = new LinkedHashMap<>();
        say(Component.literal("Looking up prices...").withStyle(ChatFormatting.GRAY));
        for (Pet pet : PETS) {
            String id = "PET_" + pet.name().toUpperCase().replace(' ', '_');
            lookups.put(pet.name() + "|" + pet.rarity() + "|1", lowestBin(id, "Rarity=" + pet.rarity() + "&PetLevel=1"));
            lookups.put(pet.name() + "|" + pet.rarity() + "|100", lowestBin(id, "Rarity=" + pet.rarity() + "&PetLevel=100"));
        }
        CompletableFuture.allOf(lookups.values().toArray(new CompletableFuture[0])).orTimeout(30, TimeUnit.SECONDS).handle((x, e) -> null)
                .thenRun(() -> Minecraft.getInstance().execute(() -> {
                    title("Pet level up prices", "Profit from levelling fishing pets from level 1 to level 100.");
                    List<Object[]> rows = new ArrayList<>();
                    for (Pet pet : PETS) {
                        double l1 = get(lookups.get(pet.name() + "|" + pet.rarity() + "|1"));
                        double l100 = get(lookups.get(pet.name() + "|" + pet.rarity() + "|100"));
                        double diff = l1 > 0 && l100 > 0 ? l100 - l1 : Double.NaN;
                        double perXp = Double.isNaN(diff) ? Double.NaN : diff / PET_MAX_XP * pet.xpMultiplier();
                        rows.add(new Object[] {pet, l1, l100, diff, perXp});
                    }
                    rows.sort((a, b) -> Double.compare(Double.isNaN((double) b[4]) ? -1e18 : (double) b[4], Double.isNaN((double) a[4]) ? -1e18 : (double) a[4]));
                    for (Object[] r : rows) {
                        Pet pet = (Pet) r[0];
                        double diff = (double) r[3], perXp = (double) r[4];
                        String diffText = Double.isNaN(diff) ? "N/A" : (diff > 0 ? "+" : "") + Profit.money(diff);
                        say(Component.literal(" - " + pet.rarity().charAt(0) + pet.rarity().substring(1).toLowerCase() + " " + pet.name() + ": ")
                                .append(Component.literal(diffText).withStyle(!Double.isNaN(diff) && diff < 0 ? ChatFormatting.RED : ChatFormatting.GREEN))
                                .append(Component.literal(" (" + money((double) r[1]) + " -> " + money((double) r[2]) + ") | ").withStyle(ChatFormatting.GRAY))
                                .append(Component.literal(Double.isNaN(perXp) ? "N/A" : String.format("%.2f coins/XP", perXp)).withStyle(ChatFormatting.GOLD)));
                    }
                }));
    }

    private static double get(CompletableFuture<Double> f) {
        return f != null && f.isDone() && !f.isCompletedExceptionally() ? f.join() : -1;
    }

    private static void gear() {
        List<String> ids = new ArrayList<>();
        for (Object[] c : CRAFTS) {
            ids.add((String) c[0]);
            for (int i = 2; i < c.length; i += 3) ids.add((String) c[i]);
        }
        withPrices(ids, prices -> {
            title("Gear craft prices", "What crafting each piece makes per fragment, against selling the fragment.");
            for (Object[] c : CRAFTS) {
                double fragment = prices.getOrDefault((String) c[0], -1.0);
                say(Component.literal(c[1] + " (" + money(fragment) + " each)").withStyle(ChatFormatting.WHITE));
                List<Object[]> rows = new ArrayList<>();
                for (int i = 2; i < c.length; i += 3) {
                    double item = prices.getOrDefault((String) c[i], -1.0);
                    int amount = (int) c[i + 2];
                    rows.add(new Object[] {c[i + 1], item, item > 0 ? item / amount : -1, amount});
                }
                rows.sort((a, b) -> Double.compare((double) b[2], (double) a[2]));
                for (Object[] r : rows) {
                    double per = (double) r[2];
                    boolean better = per > fragment && fragment > 0;
                    say(hover(Component.literal(" - " + r[0] + ": " + money((double) r[1]) + " (")
                                    .append(Component.literal(money(per) + " per fragment").withStyle(better ? ChatFormatting.GREEN : ChatFormatting.RED))
                                    .append(")"),
                            r[0] + " needs " + r[3] + " " + c[1] + "\nSells for " + money((double) r[1]) + "\nFragments sell for "
                                    + money(fragment * (int) r[3])));
                }
            }
        });
    }

    private static JsonObject shops() {
        if (shops == null) {
            try (var in = PriceCommands.class.getResourceAsStream("/assets/bluesskyblockclues/data/feeshshops.json")) {
                shops = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception e) {
                shops = new JsonObject();
            }
        }
        return shops;
    }

    private static String material(String id) {
        return id == null ? "Coins" : MATERIAL_NAMES.getOrDefault(id, id.replace('_', ' '));
    }

    private static void shop(String key, String name) {
        var items = shops().getAsJsonArray(key);
        if (items == null) return;
        List<String> ids = new ArrayList<>();
        for (var e : items) {
            var o = e.getAsJsonObject();
            ids.add(o.get("id").getAsString());
            for (var b : o.getAsJsonArray("base")) ids.add(b.getAsJsonArray().get(0).getAsString());
            if (o.has("extra") && !o.get("extra").isJsonNull()) ids.add(o.get("extra").getAsString());
        }
        withPrices(ids, prices -> {
            title(name, "Profit from buying each item with its materials and selling it, against selling the materials. Hover a line for the breakdown.");
            List<Object[]> rows = new ArrayList<>();
            for (var e : items) {
                var o = e.getAsJsonObject();
                double sell = prices.getOrDefault(o.get("id").getAsString(), -1.0);
                double cost = o.get("coins").getAsDouble();
                StringBuilder breakdown = new StringBuilder("Materials:");
                boolean unknown = false;
                for (var b : o.getAsJsonArray("base")) {
                    String id = b.getAsJsonArray().get(0).getAsString();
                    int n = b.getAsJsonArray().get(1).getAsInt();
                    double p = prices.getOrDefault(id, -1.0);
                    if (p < 0) unknown = true;
                    cost += Math.max(0, p) * n;
                    breakdown.append("\n- ").append(material(id)).append(" ").append(n).append("x: ").append(money(p < 0 ? -1 : p * n));
                }
                if (o.get("coins").getAsDouble() > 0) breakdown.append("\n- Coins: ").append(Profit.money(o.get("coins").getAsDouble()));
                if (o.has("extra") && !o.get("extra").isJsonNull()) {
                    String id = o.get("extra").getAsString();
                    int n = o.get("extraN").getAsInt();
                    double p = prices.getOrDefault(id, -1.0);
                    if (p < 0) unknown = true;
                    cost += Math.max(0, p) * n;
                    breakdown.append("\n- ").append(material(id)).append(" ").append(n).append("x: ").append(money(p < 0 ? -1 : p * n));
                }
                double profit = sell < 0 || unknown ? Double.NaN : sell - cost;
                rows.add(new Object[] {o.get("name").getAsString(), sell, profit, breakdown.toString()});
            }
            rows.sort((a, b) -> Double.compare(Double.isNaN((double) b[2]) ? -1e18 : (double) b[2], Double.isNaN((double) a[2]) ? -1e18 : (double) a[2]));
            for (Object[] r : rows) {
                double profit = (double) r[2];
                say(hover(Component.literal(" - " + r[0] + ": " + money((double) r[1]) + " (")
                                .append(Component.literal((Double.isNaN(profit) ? "N/A" : Profit.money(profit)) + " profit")
                                        .withStyle(Double.isNaN(profit) || profit < 0 ? ChatFormatting.RED : ChatFormatting.GOLD))
                                .append(")"),
                        r[0] + ": " + money((double) r[1]) + "\n\n" + r[3] + "\n\nProfit: " + (Double.isNaN(profit) ? "N/A" : Profit.money(profit))));
            }
        });
    }

    private static void bests() {
        title("Fishing personal bests", "");
        List<String> list = FishingPlus.personalBests();
        if (list.isEmpty()) say(Component.literal("None yet.").withStyle(ChatFormatting.GRAY));
        for (String line : list) say(Component.literal(" - " + line).withStyle(ChatFormatting.WHITE));
    }
}
