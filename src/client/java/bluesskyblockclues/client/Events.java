// Mining event data comes from Soopy's public feed, as used by SkyHanni
// https://api.soopy.dev/skyblock/chevents/get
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
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

// Shows the mining events going on in the Dwarven Mines and Crystal Hollows
public class Events {
    private static final String URL = "https://api.soopy.dev/skyblock/chevents/get";
    private static volatile JsonObject data;
    private static volatile boolean fetching;
    private static long nextFetch;
    // Their clock minus ours
    private static volatile long offset;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player != null && shown()) fetch();
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "events"), (graphics, delta) -> {
            if (shown() && !Hud.editing() && Minecraft.getInstance().player != null) {
                Hud.draw(graphics, "events", Cache.lines("events",
                        () -> lines(data, System.currentTimeMillis() + offset)));
            }
        });
    }

    private static boolean shown() {
        Settings s = Settings.get();
        return s.events && !Stats.area().isEmpty() && (s.eventsEverywhere || Powder.onMiningIsland());
    }

    static void fetch() {
        long time = System.currentTimeMillis();
        if (fetching || time < nextFetch) return;
        fetching = true;
        nextFetch = time + 60_000;
        var request = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(20)).build();
        Cache.HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
            try {
                if (error != null || response.statusCode() != 200) throw new IllegalStateException("No events", error);
                JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("data");
                offset = root.get("curr_time").getAsLong() - System.currentTimeMillis();
                data = root;
            } catch (Exception e) {
                System.out.println("[BluesSkyblockClues] Couldn't get mining events: " + e);
                nextFetch = System.currentTimeMillis() + 300_000;
            }
            fetching = false;
        });
    }

    // "DOUBLE_POWDER" becomes "2x Powder"
    private static String name(String id) {
        if (id.equals("DOUBLE_POWDER")) return "2x Powder";
        StringBuilder name = new StringBuilder();
        for (String word : id.split("_")) {
            name.append(name.isEmpty() ? "" : " ").append(word.charAt(0)).append(word.substring(1).toLowerCase());
        }
        return name.toString();
    }

    private static String time(long millis) {
        long minutes = millis / 60_000;
        return minutes > 0 ? minutes + "m" : Math.max(0, millis / 1000) + "s";
    }

    static List<String> lines(JsonObject data, long now) {
        List<String> lines = new ArrayList<>();
        lines.add("Mining events");
        if (data == null) {
            lines.add("Waiting for event data...");
            return lines;
        }
        for (String island : new String[] {"DWARVEN_MINES", "CRYSTAL_HOLLOWS"}) {
            List<String> running = new ArrayList<>();
            List<String> running_ids = new ArrayList<>();
            var list = data.getAsJsonObject("running_events").getAsJsonArray(island);
            if (list != null) {
                for (JsonElement element : list) {
                    JsonObject event = element.getAsJsonObject();
                    long left = event.get("ends_at").getAsLong() - now;
                    if (left <= 0) continue;
                    String id = event.get("event").getAsString();
                    running_ids.add(id);
                    running.add(name(id) + " " + time(left));
                }
            }
            lines.add((island.equals("DWARVEN_MINES") ? "Dwarven: " : "Hollows: ")
                    + (running.isEmpty() ? "nothing right now" : String.join(", ", running)));

            JsonObject coming = data.getAsJsonObject("event_datas").getAsJsonObject(island);
            if (coming == null) continue;
            for (var entry : coming.entrySet()) {
                long wait = entry.getValue().getAsJsonObject().get("starts_at_min").getAsLong() - now;
                if (wait > 0 && !running_ids.contains(entry.getKey())) {
                    lines.add("  soon: " + name(entry.getKey()) + " in about " + time(wait));
                }
            }
        }
        return lines;
    }
}
