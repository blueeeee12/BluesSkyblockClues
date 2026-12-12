// Corpse spawn spots from SkyHanni-REPO (MIT), entrance idea from SkyHanni
// https://github.com/hannibal002/SkyHanni-REPO
package blueminingclues.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;

public class Mineshaft {
    private static final Map<String, List<BlockPos>> SPOTS = new HashMap<>();
    private static Object level;
    private static int age;
    private static BlockPos entrance;
    private static String shaft;
    // Spots that turned out empty or that you've looted
    private static final Set<BlockPos> done = new HashSet<>();

    public static void init() {
        load();
        ClientTickEvents.END_CLIENT_TICK.register(Mineshaft::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            var player = Minecraft.getInstance().player;
            if (overlay || player == null || shaft == null) return;
            String text = ChatFormatting.stripFormatting(message.getString()).trim();
            if (!text.matches("[A-Z]+ CORPSE LOOT!.*")) return;
            remaining().stream()
                    .filter(pos -> pos.distSqr(player.blockPosition()) <= 64)
                    .min((a, b) -> Double.compare(a.distSqr(player.blockPosition()), b.distSqr(player.blockPosition())))
                    .ifPresent(done::add);
        });
    }

    private static void load() {
        try (var stream = Mineshaft.class.getResourceAsStream("/assets/blueminingclues/mineshaft_corpses.json");
                Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject locations = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("locations");
            for (var entry : locations.entrySet()) {
                List<BlockPos> spots = new ArrayList<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) {
                    String[] parts = element.getAsString().split(":");
                    spots.add(new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2])));
                }
                SPOTS.put(entry.getKey(), spots);
            }
        } catch (Exception e) {
            System.out.println("[blueminingclues] Couldn't read the corpse spots: " + e);
        }
    }

    static List<BlockPos> remaining() {
        if (shaft == null) return List.of();
        return SPOTS.get(shaft).stream().filter(pos -> !done.contains(pos)).toList();
    }

    // The shaft's code is at the bottom of the scoreboard, like TUNG_1
    static String shaftIn(List<String> lines) {
        for (String line : lines) {
            for (String code : SPOTS.keySet()) {
                if (line.contains(code)) return code;
            }
        }
        return null;
    }

    private static void tick(Minecraft client) {
        if (client.level != level) {
            level = client.level;
            age = 0;
            entrance = null;
            shaft = null;
            done.clear();
        }
        if (client.player == null || client.level == null) return;
        age++;
        // Where you're first standing is the way you came in
        if (entrance == null && age > 10 && client.player.onGround()) {
            entrance = client.player.blockPosition();
        }
        if (age % 10 != 0 || !Stats.area().equals("Mineshaft")) return;
        if (shaft == null) shaft = shaftIn(Markers.sidebar());
        if (age < 100) return;

        // Close enough to see a spot and nothing is there
        for (BlockPos pos : remaining()) {
            if (pos.distSqr(client.player.blockPosition()) > 36) continue;
            boolean corpse = false;
            for (var entity : client.level.entitiesForRendering()) {
                if (entity instanceof ArmorStand stand && stand.blockPosition().distSqr(pos) <= 9 && isCorpse(stand)) {
                    corpse = true;
                }
            }
            if (!corpse) done.add(pos);
        }
    }

    private static boolean isCorpse(ArmorStand stand) {
        CustomData data = stand.getItemBySlot(EquipmentSlot.HEAD).get(DataComponents.CUSTOM_DATA);
        return data != null && Extras.CORPSE_HELMETS.contains(data.copyTag().getStringOr("id", ""));
    }

    private static void draw() {
        if (!Stats.area().equals("Mineshaft")) return;
        Settings s = Settings.get();
        if (s.mineshaftEntrance && entrance != null) {
            Markers.mark(entrance, "Entrance", Colors.argb("entrance"), true);
        }
        if (s.mineshaftCorpses) {
            for (BlockPos pos : remaining()) {
                Markers.mark(pos, "Possible corpse", Colors.argb("corpseSpot"), true);
            }
        }
    }
}
