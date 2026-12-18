package bluesskyblockclues.client;

import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

// Master Mode floor 7, the Wither King: where each dragon spawns, an alert when one appears, the relics, and the
// cauldron each relic goes in while you hold it
public class M7Helpers {
    private record Spot(String color, BlockPos spawn, BlockPos cauldron, int rgb) {}
    private static final Spot[] DRAGONS = {
            new Spot("Red", new BlockPos(27, 14, 59), new BlockPos(51, 7, 42), 0xFF5555),
            new Spot("Orange", new BlockPos(85, 14, 56), new BlockPos(57, 7, 42), 0xFFAA00),
            new Spot("Green", new BlockPos(27, 14, 94), new BlockPos(49, 7, 44), 0x55FF55),
            new Spot("Blue", new BlockPos(84, 14, 94), new BlockPos(59, 7, 44), 0x55FFFF),
            new Spot("Purple", new BlockPos(56, 14, 125), new BlockPos(54, 7, 41), 0xFF55FF)};
    private static final Set<Integer> seen = new HashSet<>();

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(M7Helpers::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> draw());
    }

    private static boolean p5() {
        return BossSplits.phase().equals("Wither King");
    }

    private static void tick(Minecraft client) {
        if (client.level == null || !p5() || !Settings.get().m7Dragons) {
            seen.clear();
            return;
        }
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof EnderDragon dragon) || seen.contains(dragon.getId())) continue;
            seen.add(dragon.getId());
            Spot near = nearest(dragon.getX(), dragon.getZ());
            if (near != null) Alerts.show("dragon", near.color().toUpperCase() + " DRAGON!", near.rgb(), 2500);
        }
    }

    private static Spot nearest(double x, double z) {
        Spot best = null;
        double bestD = 30 * 30;
        for (Spot s : DRAGONS) {
            double d = (s.spawn().getX() - x) * (s.spawn().getX() - x) + (s.spawn().getZ() - z) * (s.spawn().getZ() - z);
            if (d < bestD) { bestD = d; best = s; }
        }
        return best;
    }

    private static void draw() {
        if (!p5()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Settings s = Settings.get();
        if (s.m7Dragons) {
            for (Spot d : DRAGONS) Draw.box(new AABB(d.spawn()).inflate(3), 0x80000000 | d.rgb(), true);
        }
        if (s.m7Relics) {
            // The relics lying around, and the right cauldron for the one in your hand
            for (var entity : mc.level.entitiesForRendering()) {
                if (entity instanceof ArmorStand stand && Hy.plain(stand.getItemBySlot(EquipmentSlot.HEAD).getHoverName().getString()).contains("Relic")) {
                    Draw.box(stand.getBoundingBox().inflate(0.2), 0xFFFFFFFF, true);
                }
            }
            String held = Hy.plain(mc.player.getMainHandItem().getHoverName().getString());
            for (Spot d : DRAGONS) {
                if (held.contains(d.color()) && held.contains("Relic")) {
                    Draw.box(new AABB(d.cauldron()), 0xFF000000 | d.rgb(), true);
                    Draw.beam(d.cauldron().getX() + 0.5, d.cauldron().getY() + 1, d.cauldron().getZ() + 0.5, 0xFF000000 | d.rgb(), true);
                }
            }
        }
    }
}
