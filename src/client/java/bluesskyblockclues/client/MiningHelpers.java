// Precision Mining and lock picking highlights adapted from SkyHanni and Skyblocker (LGPL)
// https://github.com/hannibal002/SkyHanni  https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class MiningHelpers {
    // Placed lanterns and wisps are armor stands counting down, all with a 30 block radius
    private static final Pattern ORB = Pattern.compile(
            "(Dwarven Lantern|Mithril Lantern|Titanium Lantern|Glacite Lantern|Will-o'-wisp) \\d+s");
    private static final double ORB_RADIUS = 30;
    private static final int SEGMENTS = 64;

    static final List<Entity> orbs = new ArrayList<>();
    private static AABB precisionSpot;
    private static boolean precisionHit;
    private static long precisionAt;
    // Lock picking spots, by the chest they're on
    private record Spot(Vec3 at, long time) {}
    private static final Map<BlockPos, Spot> locks = new HashMap<>();
    private static int ticks;

    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (++ticks % 10 == 0) findOrbs(client);
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
    }

    private static void findOrbs(Minecraft client) {
        orbs.clear();
        if (client.level == null || !Settings.get().orbRadius || !Stats.miningIsland()) return;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand) || !entity.hasCustomName()) continue;
            String name = ChatFormatting.stripFormatting(entity.getCustomName().getString());
            if (ORB.matcher(name).find()) orbs.add(entity);
        }
    }

    // Called for every particle the server sends, even with particles hidden
    public static void particle(ParticleType<?> type, double x, double y, double z) {
        Settings s = Settings.get();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || (type != ParticleTypes.CRIT && type != ParticleTypes.HAPPY_VILLAGER)) return;
        Vec3 at = new Vec3(x, y, z);

        // Precision Mining: a particle on the block you're mining, green once you're aiming at it
        if (s.precision && mc.options.keyAttack.isDown() && mc.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK) {
            AABB spot = AABB.ofSize(at, 0.24, 0.24, 0.24);
            if (new AABB(hit.getBlockPos()).intersects(spot)) {
                precisionSpot = spot;
                precisionHit = type == ParticleTypes.HAPPY_VILLAGER;
                precisionAt = System.currentTimeMillis();
            }
        }

        // Lock picking: the particle on a treasure chest is where to look
        if (s.chestHelper && type == ParticleTypes.CRIT && Stats.area().equals("Crystal Hollows")) {
            BlockPos chest = chestAt(at);
            if (chest != null) locks.put(chest, new Spot(at, System.currentTimeMillis()));
        }
    }

    private static BlockPos chestAt(Vec3 at) {
        var level = Minecraft.getInstance().level;
        BlockPos pos = BlockPos.containing(at);
        if (level.getBlockState(pos).is(Blocks.CHEST) && Vec3.atCenterOf(pos).distanceTo(at) < 0.8) return pos;
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (level.getBlockState(next).is(Blocks.CHEST) && Vec3.atCenterOf(next).distanceTo(at) < 0.8) return next;
        }
        return null;
    }

    private static void draw() {
        Settings s = Settings.get();
        long now = System.currentTimeMillis();
        if (s.precision && precisionSpot != null && now - precisionAt < 300) {
            Draw.box(precisionSpot, Colors.argb(precisionHit ? "precisionHit" : "precision"), 2, true);
        }
        locks.values().removeIf(spot -> now - spot.time() > 500);
        if (s.chestHelper) {
            for (Spot spot : locks.values()) {
                Draw.box(AABB.ofSize(spot.at(), 0.12, 0.12, 0.12), Colors.argb("chestSpot"), 2, true);
            }
        }
        if (s.orbRadius) {
            for (Entity orb : orbs) {
                if (!orb.isRemoved()) sphere(orb.position(), Colors.argb("orb"));
            }
        }
    }

    // A cage of rings showing how far the buff reaches
    private static void sphere(Vec3 center, int color) {
        for (int lat = -60; lat <= 60; lat += 20) {
            double r = ORB_RADIUS * Math.cos(Math.toRadians(lat));
            double y = ORB_RADIUS * Math.sin(Math.toRadians(lat));
            for (int i = 0; i < SEGMENTS; i++) {
                line(center, r, y, i, r, y, i + 1, color, lat == 0 ? 4 : 2);
            }
        }
        for (int lon = 0; lon < 12; lon++) {
            double angle = Math.PI * lon / 6;
            for (int lat = -90; lat < 90; lat += 10) {
                Vec3 from = point(center, angle, Math.toRadians(lat));
                Vec3 to = point(center, angle, Math.toRadians(lat + 10));
                Gizmos.line(from, to, color, 2);
            }
        }
    }

    private static void line(Vec3 center, double r, double y, int from, double r2, double y2, int to, int color,
            float width) {
        double a = Math.PI * 2 * from / SEGMENTS;
        double b = Math.PI * 2 * to / SEGMENTS;
        Gizmos.line(center.add(r * Math.cos(a), y, r * Math.sin(a)),
                center.add(r2 * Math.cos(b), y2, r2 * Math.sin(b)), color, width);
    }

    private static Vec3 point(Vec3 center, double angle, double lat) {
        double r = ORB_RADIUS * Math.cos(lat);
        return center.add(r * Math.cos(angle), ORB_RADIUS * Math.sin(lat), r * Math.sin(angle));
    }
}
