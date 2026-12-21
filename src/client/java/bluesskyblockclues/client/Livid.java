// The way to tell the real Livid is from Skyblocker's LividColor (https://github.com/SkyblockerMod/Skyblocker, LGPL-3.0)
package bluesskyblockclues.client;

import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;

// Floor 5: the wool block at 5, 110, 42 is the real Livid's color, and each color goes with one Livid's name. Once
// you can see again after the fight starts, the Livid with that name is found and followed by its entity, since in
// Master Mode the real one can change color later. It's outlined tightly in its own color
public class Livid {
    private static final BlockPos BLOCK = new BlockPos(5, 110, 42);
    private static final Map<String, String> NAMES = Map.of(
            "red", "Hockey Livid", "yellow", "Arcade Livid", "lime", "Smile Livid", "green", "Frog Livid",
            "blue", "Scream Livid", "magenta", "Crossed Livid", "purple", "Purple Livid", "gray", "Doctor Livid",
            "white", "Vendetta Livid");
    private static final Map<String, Integer> COLORS = Map.of(
            "red", 0xFF5555, "yellow", 0xFFFF55, "lime", 0x55FF55, "green", 0x00AA00, "blue", 0x5555FF,
            "magenta", 0xFF55FF, "purple", 0xAA00AA, "gray", 0xAAAAAA, "white", 0xFFFFFF);
    private static long blindAt;
    private static int realId = -1;
    private static int rgb = 0xFFFFFF;

    public static void init() {
        ClientPlayConnectionEvents.JOIN.register((h, s, c) -> reset());
        ClientTickEvents.END_CLIENT_TICK.register(Livid::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> {
            Entity real = real();
            if (real != null) Glow.mark(real, 0xFF000000 | rgb);
        });
    }

    private static void reset() {
        blindAt = 0;
        realId = -1;
    }

    private static boolean here(Minecraft client) {
        return Settings.get().lividFinder && client.player != null && client.level != null && DungeonDoors.inDungeon()
                && DungeonExtras.floor() == 5 && client.player.distanceToSqr(BLOCK.getX(), BLOCK.getY(), BLOCK.getZ()) < 90 * 90;
    }

    private static void tick(Minecraft client) {
        if (!here(client)) {
            if (client.player == null || !DungeonDoors.inDungeon()) reset();
            return;
        }
        if (realId >= 0) return;
        // The color is wrong while you're blinded at the start, so wait two seconds after it
        if (blindAt == 0) {
            if (client.player.hasEffect(MobEffects.BLINDNESS)) blindAt = System.currentTimeMillis();
            return;
        }
        if (System.currentTimeMillis() - blindAt < 2000) return;
        String path = BuiltInRegistries.BLOCK.getKey(client.level.getBlockState(BLOCK).getBlock()).getPath();
        if (!path.endsWith("_wool")) return;
        String color = path.substring(0, path.length() - 5);
        String name = NAMES.get(color);
        if (name == null) return;
        for (var p : client.level.players()) {
            if (p.getName().getString().equals(name)) {
                realId = p.getId();
                rgb = COLORS.get(color);
                return;
            }
        }
    }

    static Entity real() {
        var client = Minecraft.getInstance();
        if (realId < 0 || client.level == null || !here(client)) return null;
        Entity e = client.level.getEntity(realId);
        return e == null || e.isRemoved() ? null : e;
    }
}
