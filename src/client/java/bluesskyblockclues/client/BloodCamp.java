package bluesskyblockclues.client;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Blood camping: the Watcher throws each blood mob out as a head on an invisible armor stand, and it turns into the
// mob where it lands. This boxes every one of them near the Watcher. While one is flying, a line shows where it's
// heading; once it stops, the box says it has landed and for how long, so you know where to aim
public class BloodCamp {
    private static final class Track {
        Vec3 last;
        // How high the head is above the stand's feet: small stands carry it much lower
        double headY;
        Vec3 velocity = Vec3.ZERO;
        int still;
        boolean moved;
        long landedAt;
        // Came out of the Watcher. Heads that were already there, or turned up somewhere else, are decoration
        boolean blood;
    }

    private static final Map<Integer, Track> tracks = new HashMap<>();
    private static Vec3 watcher;
    // The first look around the room after finding the Watcher: every head there then is decoration
    private static boolean firstLook = true;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(BloodCamp::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
    }

    private static void tick(Minecraft client) {
        if (!Settings.get().bloodCamp || client.level == null || client.player == null || !DungeonDoors.inDungeon()) {
            tracks.clear();
            watcher = null;
            firstLook = true;
            return;
        }
        // The Watcher's name tag says where the blood room is
        watcher = null;
        for (var entity : client.level.entitiesForRendering()) {
            if (entity instanceof ArmorStand stand && stand.getCustomName() != null) {
                String name = ChatFormatting.stripFormatting(stand.getCustomName().getString());
                if (name != null && name.contains("The Watcher")) {
                    watcher = stand.position();
                    break;
                }
            }
        }
        if (watcher == null) {
            tracks.clear();
            firstLook = true;
            return;
        }
        Map<Integer, Track> now = new HashMap<>();
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || stand.isRemoved() || stand.getCustomName() != null) continue;
            if (!stand.getItemBySlot(EquipmentSlot.HEAD).is(Items.PLAYER_HEAD)) continue;
            if (stand.position().distanceToSqr(watcher) > 30 * 30) continue;
            Vec3 pos = stand.position();
            Track t = tracks.get(stand.getId());
            if (t == null) {
                t = new Track();
                double dx = pos.x - watcher.x, dz = pos.z - watcher.z;
                t.blood = !firstLook && dx * dx + dz * dz < 4 * 4 && Math.abs(pos.y - watcher.y) < 4;
            }
            if (t.last != null) {
                Vec3 step = pos.subtract(t.last);
                // Faster than a slow drift, so heads bobbing in place count as landed
                if (step.lengthSqr() > 0.0025) {
                    t.velocity = step;
                    t.still = 0;
                    t.moved = true;
                    t.landedAt = 0;
                } else if (++t.still == 3 && t.moved) {
                    t.landedAt = System.currentTimeMillis();
                }
            }
            t.last = pos;
            t.headY = stand.getEyeHeight() * 0.92;
            now.put(stand.getId(), t);
        }
        tracks.clear();
        tracks.putAll(now);
        firstLook = false;
    }

    private static void draw() {
        if (!Settings.get().bloodCamp || watcher == null) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        int color = Colors.argb("bloodMob") | 0xFF000000;
        for (var entry : tracks.entrySet()) {
            Track t = entry.getValue();
            if (!t.blood || !t.moved || t.last == null) continue;
            // The head sits around the stand's eye height
            Vec3 head = t.last.add(0, t.headY, 0);
            AABB box = new AABB(head.x - 0.35, head.y - 0.35, head.z - 0.35, head.x + 0.35, head.y + 0.35, head.z + 0.35);
            if (t.landedAt == 0) {
                // Still flying: where it's heading over the next second
                Gizmos.line(head, head.add(t.velocity.scale(20)), color, 2.0f).setAlwaysOnTop();
                Draw.box(box, color & 0x80FFFFFF, true);
            } else {
                double seconds = (System.currentTimeMillis() - t.landedAt) / 1000.0;
                Draw.box(box, 0xFF55FF55, true);
                Markers.mark(BlockPos.containing(head.x, head.y + 0.6, head.z), String.format("landed %.1fs", seconds), 0xFF55FF55, false);
            }
        }
    }
}
