// Waypoints from Skyblocker's mirrorverse_waypoints.json (https://github.com/SkyblockerMod/Skyblocker, LGPL-3.0)
package bluesskyblockclues.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

// The Rift's Mirrorverse: the safe blocks for the Lava Path, the Upside Down Parkour and the Turbulator Parkour
public class Mirrorverse {
    private static final List<BlockPos> spots = new ArrayList<>();

    public static void init() {
        try (var in = Mirrorverse.class.getResourceAsStream("/assets/bluesskyblockclues/data/mirrorverse_waypoints.json")) {
            for (JsonElement section : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("sections")) {
                for (JsonElement w : section.getAsJsonObject().getAsJsonArray("waypoints")) {
                    var o = w.getAsJsonObject();
                    spots.add(new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()));
                }
            }
        } catch (Exception e) {
            System.out.println("[BluesSkyblockClues] Couldn't read the Mirrorverse waypoints: " + e);
        }
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> {
            var player = Minecraft.getInstance().player;
            if (!Settings.get().mirrorverse || player == null || !Hy.sidebarHas("Mirrorverse")) return;
            for (BlockPos pos : spots) {
                if (pos.closerToCenterThan(player.position(), 40)) Draw.box(new AABB(pos), 0x80FF5555, false);
            }
        });
    }

    static int count() { return spots.size(); }
}
