package blueminingclues.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

// What a rare drop is worth. Bazaar items use Hypixel's public API,
// auction items use the lowest BIN from SkyCofl (https://sky.coflnet.com)
public class Prices {
    static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");
    private static final long KEEP = 300_000;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    // value is below zero when there is no price
    record Price(double value, boolean auction, long at) {}

    private static final Map<String, Price> found = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> asking = new ConcurrentHashMap<>();
    private static volatile Map<String, Double> bazaar = Map.of();
    private static volatile long bazaarAt;
    private static volatile boolean bazaarAsking;

    // The last known price, or null while it is still being looked up
    static Price get(String id) {
        long now = System.currentTimeMillis();
        if (now - bazaarAt > KEEP) fetchBazaar();
        if (bazaarAt == 0) return null;
        Double market = bazaar.get(bazaarId(id));
        if (market != null) return new Price(market > 0 ? market : -1, false, now);
        Price price = found.get(id);
        if (price == null || now - price.at() > KEEP) fetchAuction(id);
        return price;
    }

    // The drop list doesn't know which rarity a pet will come out as, so until the pet
    // itself has been seen it is priced as whichever rarity is cheapest
    static String unsure(String id) {
        return id.indexOf(';') >= 0 && pet(id) ? id.substring(0, id.indexOf(';') + 1) + "-1" : id;
    }

    // The rarity in a seen pet's id, or null if it isn't known
    static String rarity(String id) {
        if (id.indexOf(';') < 0 || !pet(id)) return null;
        int tier = Integer.parseInt(id.substring(id.indexOf(';') + 1));
        return tier >= 0 && tier < RARITIES.size() ? RARITIES.get(tier) : null;
    }

    static boolean anyRarity(String id) {
        return id.endsWith(";-1");
    }

    // "ULTIMATE_WISE;5" is an enchanted book, which the bazaar names differently
    private static String bazaarId(String id) {
        int split = id.indexOf(';');
        if (split < 0) return id;
        if (id.contains("_RUNE;") || pet(id)) return id;
        return "ENCHANTMENT_" + id.substring(0, split) + "_" + id.substring(split + 1);
    }

    private static boolean pet(String id) {
        String type = id.substring(0, id.indexOf(';') + 1);
        DropData.load();
        return DropData.items.values().stream()
                .anyMatch(item -> item.id().startsWith(type) && item.name().endsWith(" Pet"));
    }

    private static void fetchBazaar() {
        if (bazaarAsking) return;
        bazaarAsking = true;
        send("https://api.hypixel.net/v2/skyblock/bazaar", body -> {
            if (body != null) {
                var products = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("products");
                Map<String, Double> prices = new java.util.HashMap<>();
                for (var entry : products.entrySet()) {
                    prices.put(entry.getKey(), entry.getValue().getAsJsonObject()
                            .getAsJsonObject("quick_status").get("sellPrice").getAsDouble());
                }
                bazaar = prices;
            }
            // Try again in a minute if it failed
            bazaarAt = System.currentTimeMillis() - (body == null ? KEEP - 60_000 : 0);
            bazaarAsking = false;
        });
    }

    private static void fetchAuction(String id) {
        int split = id.indexOf(';');
        String url;
        if (split < 0) {
            url = id + "/bin";
        } else if (pet(id)) {
            url = "PET_" + id.substring(0, split) + "/bin" + (rarity(id) == null ? "" : "?Rarity=" + rarity(id));
        } else {
            // Runes and books that aren't on the bazaar can't be told apart by tag alone
            found.put(id, new Price(-1, true, System.currentTimeMillis()));
            return;
        }
        if (asking.putIfAbsent(id, true) != null) return;
        int query = url.indexOf('/');
        String tag = URLEncoder.encode(url.substring(0, query), StandardCharsets.UTF_8);
        send("https://sky.coflnet.com/api/item/price/" + tag + url.substring(query), body -> {
            double value = -1;
            if (body != null) {
                JsonObject json = JsonParser.parseString(body).getAsJsonObject();
                if (json.has("lowest") && json.get("lowest").getAsDouble() > 0) value = json.get("lowest").getAsDouble();
            }
            found.put(id, new Price(value, true, System.currentTimeMillis()));
            asking.remove(id);
        });
    }

    // Hands over the answer, or null if there wasn't a good one
    private static void send(String url, Consumer<String> then) {
        var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("User-Agent", "blueminingclues").build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
            try {
                then.accept(error == null && response.statusCode() == 200 ? response.body() : null);
            } catch (RuntimeException e) {
                System.out.println("[blueminingclues] Couldn't read a price: " + e);
                then.accept(null);
            }
        });
    }
}
