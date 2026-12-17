package bluesskyblockclues.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import net.fabricmc.loader.api.FabricLoader;

// SkyBlock items and how to make them, from the NotEnoughUpdates item repository (MIT licensed).
// It is downloaded once when you first open the recipe menu, then kept on your computer
public class Recipes {
    private static final String ZIP = "https://codeload.github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/zip/refs/heads/master";
    private static final long REFRESH = 7L * 24 * 3600 * 1000;
    private static final Gson GSON = new Gson();

    // g is the 3 by 3 grid, A1 to C3, each "ITEM_ID:amount". x holds any other kinds of recipe as plain text
    // f is the forge inputs ("ITEM_ID:amount", coins are SKYBLOCK_COIN) and d is how many seconds the forge takes
    public record Item(String id, String name, String icon, Map<String, String> g, List<String> x, int count, List<String> f, int d) {
        String lower() { return (name + " " + id).toLowerCase(); }
        List<String> inputs() { return f == null ? List.of() : f; }
    }

    private static volatile Map<String, Item> items = Map.of();
    private static volatile String status = "";
    private static volatile boolean busy;

    static Map<String, Item> items() { return items; }
    static String status() { return status; }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues").resolve("recipes-v2.json");
    }

    // Loads what's saved, and fetches fresh data if there is none or it's old
    static synchronized void ensure() {
        if (busy) return;
        Path file = file();
        boolean have = !items.isEmpty();
        if (!have && Files.exists(file)) {
            try {
                load(Files.readString(file));
                have = !items.isEmpty();
            } catch (Exception e) {
                System.out.println("[BluesSkyblockClues] Couldn't read the saved recipes: " + e);
            }
        }
        boolean old = !Files.exists(file) || System.currentTimeMillis() - file.toFile().lastModified() > REFRESH;
        if (have && !old) return;
        busy = true;
        status = have ? "" : "Downloading recipes...";
        var request = HttpRequest.newBuilder(URI.create(ZIP)).timeout(Duration.ofSeconds(180)).build();
        Cache.HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream()).whenComplete((response, error) -> {
            try {
                if (error != null) throw new IllegalStateException(error);
                if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode());
                Map<String, Item> read = parseZip(response.body());
                if (read.isEmpty()) throw new IllegalStateException("no items found");
                items = read;
                Files.createDirectories(file.getParent());
                Files.writeString(file, GSON.toJson(new ArrayList<>(read.values())));
                status = "";
            } catch (Exception e) {
                System.out.println("[BluesSkyblockClues] Couldn't download the recipes: " + e);
                if (items.isEmpty()) status = "Couldn't download the recipes. Check your connection and reopen this.";
            } finally {
                busy = false;
            }
        });
    }

    private static void load(String json) {
        Map<String, Item> read = new LinkedHashMap<>();
        for (JsonElement e : JsonParser.parseString(json).getAsJsonArray()) {
            Item item = GSON.fromJson(e, Item.class);
            read.put(item.id(), item);
        }
        items = read;
    }

    static Map<String, Item> parseZip(java.io.InputStream stream) throws java.io.IOException {
        Map<String, Item> read = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(stream)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (entry.isDirectory() || !name.endsWith(".json") || !name.contains("/items/")) continue;
                try {
                    Item item = parse(JsonParser.parseReader(new InputStreamReader(zip, StandardCharsets.UTF_8)).getAsJsonObject());
                    if (item != null) read.put(item.id(), item);
                } catch (Exception e) {
                    // One odd file shouldn't lose the rest
                }
            }
        }
        return read;
    }

    private static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    static Item parse(JsonObject o) {
        String id = text(o, "internalname");
        if (id.isEmpty()) return null;
        String name = text(o, "displayname").replaceAll("§.", "");
        Map<String, String> grid = new LinkedHashMap<>();
        int count = 1;
        if (o.has("recipe") && o.get("recipe").isJsonObject()) {
            for (var entry : o.getAsJsonObject("recipe").entrySet()) {
                if (entry.getKey().equals("count")) {
                    count = entry.getValue().getAsInt();
                } else if (entry.getKey().matches("[A-C][1-3]") && !entry.getValue().getAsString().isEmpty()) {
                    grid.put(entry.getKey(), entry.getValue().getAsString());
                }
            }
        }
        List<String> extra = new ArrayList<>();
        List<String> forge = new ArrayList<>();
        int duration = 0;
        if (o.has("recipes") && o.get("recipes").isJsonArray()) {
            for (JsonElement r : (JsonArray) o.get("recipes")) {
                if (!r.isJsonObject()) continue;
                JsonObject recipe = r.getAsJsonObject();
                String type = text(recipe, "type");
                if (type.equals("crafting") || type.isEmpty() && recipe.has("A1")) {
                    // The same grid in the newer layout
                    for (var entry : recipe.entrySet()) {
                        if (entry.getKey().matches("[A-C][1-3]") && entry.getValue().isJsonPrimitive()
                                && !entry.getValue().getAsString().isEmpty() && !grid.containsKey(entry.getKey())) {
                            grid.put(entry.getKey(), entry.getValue().getAsString());
                        }
                    }
                    continue;
                }
                if (type.equals("forge") && forge.isEmpty() && recipe.has("inputs") && recipe.get("inputs").isJsonArray()) {
                    for (JsonElement p : recipe.getAsJsonArray("inputs")) if (p.isJsonPrimitive()) forge.add(p.getAsString());
                    try {
                        if (recipe.has("duration") && recipe.get("duration").isJsonPrimitive()) duration = recipe.get("duration").getAsInt();
                        if (grid.isEmpty() && recipe.has("count") && recipe.get("count").isJsonPrimitive()) count = recipe.get("count").getAsInt();
                    } catch (RuntimeException e) {
                        // Keep what we have
                    }
                    if (!forge.isEmpty()) continue;
                }
                StringBuilder line = new StringBuilder(type.isEmpty() ? "recipe" : type);
                for (var entry : recipe.entrySet()) {
                    if (entry.getKey().equals("type")) continue;
                    JsonElement v = entry.getValue();
                    if (v.isJsonPrimitive()) line.append("  ").append(entry.getKey()).append(": ").append(v.getAsString());
                    else if (v.isJsonArray()) {
                        List<String> parts = new ArrayList<>();
                        for (JsonElement p : v.getAsJsonArray()) if (p.isJsonPrimitive()) parts.add(p.getAsString());
                        if (!parts.isEmpty()) line.append("  ").append(entry.getKey()).append(": ").append(String.join(", ", parts));
                    }
                }
                extra.add(line.toString());
            }
        }
        return new Item(id, name.isEmpty() ? id : name, text(o, "itemid"), grid, extra, count, forge, duration);
    }

    // The items that need this one to make them
    static List<Item> usedIn(String id) {
        List<Item> out = new ArrayList<>();
        for (Item item : items.values()) {
            boolean uses = false;
            for (String slot : item.g().values()) if (ingredient(slot).equals(id)) uses = true;
            for (String slot : item.inputs()) if (ingredient(slot).equals(id)) uses = true;
            for (String line : item.x()) if (line.contains(id + ":") || line.contains(id + ",") || line.endsWith(id)) uses = true;
            if (uses) out.add(item);
        }
        out.sort(java.util.Comparator.comparing(i -> i.name().toLowerCase()));
        return out;
    }

    // Ingredients with a damage value, like INK_SACK:3, are stored as INK_SACK-3
    static Item lookup(String id) {
        Item item = items.get(id);
        return item != null || !id.contains(":") ? item : items.get(id.replace(':', '-'));
    }

    static String time(int seconds) {
        if (seconds <= 0) return "";
        if (seconds < 60) return seconds + "s";
        if (seconds < 3600) return seconds / 60 + "m" + (seconds % 60 > 0 ? " " + seconds % 60 + "s" : "");
        if (seconds < 86400) return seconds / 3600 + "h" + (seconds % 3600 >= 60 ? " " + seconds % 3600 / 60 + "m" : "");
        return seconds / 86400 + "d" + (seconds % 86400 >= 3600 ? " " + seconds % 86400 / 3600 + "h" : "");
    }

    static String compact(int n) {
        if (n >= 1_000_000) return trim(n / 1_000_000.0) + "M";
        if (n >= 10_000) return trim(n / 1000.0) + "k";
        return String.valueOf(n);
    }

    private static String trim(double v) {
        String t = String.format(java.util.Locale.ROOT, "%.1f", v);
        return t.endsWith(".0") ? t.substring(0, t.length() - 2) : t;
    }

    static String ingredient(String slot) {
        int at = slot.lastIndexOf(':');
        return at < 0 ? slot : slot.substring(0, at);
    }

    static int amount(String slot) {
        int at = slot.lastIndexOf(':');
        if (at < 0) return 1;
        try {
            return Integer.parseInt(slot.substring(at + 1).trim());
        } catch (NumberFormatException e) {
            try {
                return (int) Double.parseDouble(slot.substring(at + 1).trim());
            } catch (NumberFormatException e2) {
                return 1;
            }
        }
    }

    static void setForTest(Map<String, Item> map) { items = map; }
}
