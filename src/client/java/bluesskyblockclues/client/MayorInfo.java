package bluesskyblockclues.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

// The mayor and their perks, from Hypixel's public election data, and whether Cole's Mining Fiesta is on
public class MayorInfo {
    private static final String URL = "https://api.hypixel.net/v2/resources/skyblock/election";
    private static volatile List<String> lines = List.of();
    private static volatile boolean fetching;
    private static long nextFetch;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player != null && Settings.get().mayor) fetch();
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "mayor"), (graphics, delta) -> {
            if (Settings.get().mayor && !Hud.editing() && Minecraft.getInstance().player != null
                    && !Stats.area().isEmpty() && !lines.isEmpty()) {
                Hud.draw(graphics, "mayor", lines);
            }
        });
    }

    static void fetch() {
        long time = System.currentTimeMillis();
        if (fetching || time < nextFetch) return;
        fetching = true;
        nextFetch = time + 1_800_000;
        var request = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(20)).build();
        Cache.HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
            try {
                if (error != null || response.statusCode() != 200) throw new IllegalStateException("No mayor", error);
                lines = parse(JsonParser.parseString(response.body()).getAsJsonObject());
            } catch (Exception e) {
                System.out.println("[BluesSkyblockClues] Couldn't get the mayor: " + e);
                nextFetch = System.currentTimeMillis() + 300_000;
            } finally {
                fetching = false;
            }
        });
    }

    // What to show for the answer the election data gives
    static List<String> parse(JsonObject root) {
        List<String> lines = new ArrayList<>();
        if (!root.has("mayor")) return lines;
        JsonObject mayor = root.getAsJsonObject("mayor");
        List<String> perks = new ArrayList<>();
        boolean fiesta = false;
        if (mayor.has("perks")) {
            for (JsonElement perk : mayor.getAsJsonArray("perks")) {
                String name = perk.getAsJsonObject().get("name").getAsString();
                perks.add(name);
                fiesta |= name.equals("Mining Fiesta");
            }
        }
        lines.add("Mayor: " + mayor.get("name").getAsString());
        if (!perks.isEmpty()) lines.add("  " + String.join(", ", perks));
        if (mayor.has("minister") && mayor.get("minister").isJsonObject()) {
            JsonObject minister = mayor.getAsJsonObject("minister");
            String perk = minister.has("perk") ? minister.getAsJsonObject("perk").get("name").getAsString() : "";
            lines.add("Minister: " + minister.get("name").getAsString() + (perk.isEmpty() ? "" : " (" + perk + ")"));
            fiesta |= perk.equals("Mining Fiesta");
        }
        if (fiesta) lines.add("Mining Fiesta perk is active");
        return lines;
    }
}
