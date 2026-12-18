package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;

// Kuudra: the supply crates (giants) and where to stand for them, and Kuudra's health on screen
public class Kuudra {
    private record Pre(String name, double x, double y, double z) {}
    private static final Pre[] PRES = {new Pre("Triangle", -67.5, 77, -122.5), new Pre("X", -142.5, 77, -151),
            new Pre("Equals", -65.5, 76, -87.5), new Pre("Slash", -113.5, 77, -68.5), new Pre("Shop", -81, 76, -143),
            new Pre("X Cannon", -143, 76, -125), new Pre("Square", -143, 76, -80)};
    private static final List<Entity> supplies = new ArrayList<>();
    private static LivingEntity kuudra;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Kuudra::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> draw());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "kuudrahp"), (g, delta) -> {
            LivingEntity k = kuudra;
            if (!Settings.get().kuudraHp || Hud.editing() || k == null || k.isRemoved()) return;
            float pct = k.getHealth() / Math.max(1, k.getMaxHealth());
            Hud.draw(g, "kuudrahp", List.of(String.format("Kuudra: %.1f%%", pct * 100)));
        });
    }

    private static void tick(Minecraft client) {
        supplies.clear();
        kuudra = null;
        if (client.level == null || !Hy.inKuudra()) return;
        float biggest = 0;
        for (var entity : client.level.entitiesForRendering()) {
            String type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
            if (type.equals("giant") && entity.getY() < 67) supplies.add(entity);
            if (entity instanceof MagmaCube cube && cube.getSize() > biggest && cube.getSize() >= 10) {
                biggest = cube.getSize();
                kuudra = cube;
            }
        }
    }

    private static void draw() {
        if (!Hy.inKuudra()) return;
        Settings s = Settings.get();
        if (s.kuudraSupplies) {
            for (Entity crate : supplies) {
                // The crate is the chest the giant holds, not the giant
                double x = crate.getX(), z = crate.getZ();
                double yaw = Math.toRadians(crate.getYRot() + 130);
                double cx = x + 3.7 * Math.cos(yaw), cz = z + 3.7 * Math.sin(yaw);
                Draw.box(new net.minecraft.world.phys.AABB(cx - 1, 72, cz - 1, cx + 1, 74, cz + 1), 0xFFFFFF55, true);
                Draw.beam(cx, 74, cz, 0x80FFFF55, true);
            }
        }
        if (s.kuudraPres && BossSplits.phase().equals("Supplies")) {
            for (Pre p : PRES) Markers.mark(BlockPos.containing(p.x(), p.y(), p.z()), p.name(), 0xFF55FFFF, true);
        }
    }
}
