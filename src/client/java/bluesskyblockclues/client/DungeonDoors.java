package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.AABB;

// Outlines the closed wither and blood doors in the Catacombs. The dungeon is a 6 by 6 grid of rooms that are 31 blocks
// wide, with the doors in the gaps between them. Wither doors are made of coal blocks and blood doors of red terracotta
public class DungeonDoors {
    private record Door(AABB box, boolean blood) {}

    private static final int START = -200;
    private static final int CELL = 32;
    private static final List<Door> doors = new ArrayList<>();
    private static int ticks;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null || ++ticks % 20 != 0) return;
            scan(client);
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            Settings s = Settings.get();
            Door next = s.doorCurrentOnly ? nearest() : null;
            for (Door door : doors) {
                if (next != null && door != next) continue;
                if (door.blood() ? s.doorBlood : s.doorWither) {
                    Draw.box(door.box(), Colors.argb(door.blood() ? "doorBlood" : "doorWither"), true);
                }
            }
        });
    }

    static boolean inDungeon() {
        for (String line : Markers.sidebar()) {
            if (line.contains("The Catacombs")) return true;
        }
        return false;
    }

    private static void scan(Minecraft client) {
        doors.clear();
        Settings s = Settings.get();
        if (!s.doorWither && !s.doorBlood || !inDungeon()) return;
        for (int room = 0; room < 6; room++) {
            for (int gap = 0; gap < 5; gap++) {
                // A door between two rooms side by side, then one between two rooms one above the other
                check(client, START + CELL * gap + 31, START + CELL * room + 15, true);
                check(client, START + CELL * room + 15, START + CELL * gap + 31, false);
            }
        }
    }

    private static void check(Minecraft client, int x, int z, boolean alongX) {
        BlockPos pos = new BlockPos(x, 69, z);
        if (!client.level.hasChunkAt(pos)) return;
        Block block = client.level.getBlockState(pos).getBlock();
        String id = BuiltInRegistries.BLOCK.getKey(block).getPath();
        boolean blood = id.equals("red_terracotta");
        if (!blood && !id.equals("coal_block")) return;
        AABB box = alongX ? new AABB(x, 69, z - 1, x + 1, 73, z + 2) : new AABB(x - 1, 69, z, x + 2, 73, z + 1);
        doors.add(new Door(box, blood));
    }

    // The door you're working towards: the closest closed one (wither doors open one at a time, and the blood door
    // is last). Only doors you have turned on count
    private static Door nearest() {
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        Settings s = Settings.get();
        Door best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Door door : doors) {
            if (!(door.blood() ? s.doorBlood : s.doorWither)) continue;
            double d = door.box().getCenter().distanceToSqr(player.position());
            if (d < bestDistance) {
                bestDistance = d;
                best = door;
            }
        }
        return best;
    }

    static int count() {
        return doors.size();
    }
}
