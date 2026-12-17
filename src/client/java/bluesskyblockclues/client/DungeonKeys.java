package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

// A box through walls around the wither and blood keys lying in dungeon rooms. A key is an invisible armor stand
// named Wither Key or Blood Key, or wearing a head with that name
public class DungeonKeys {
    private record Key(ArmorStand stand, boolean blood) {}
    private static List<Key> keys = List.of();
    private static int ticks;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (++ticks % 10 != 0) return;
            if (!Settings.get().keyEsp || client.level == null || client.player == null || !DungeonDoors.inDungeon()) {
                keys = List.of();
                return;
            }
            List<Key> found = new ArrayList<>();
            for (var entity : client.level.entitiesForRendering()) {
                if (!(entity instanceof ArmorStand stand) || stand.isRemoved()) continue;
                String name = text(stand.getCustomName() == null ? "" : stand.getCustomName().getString())
                        + " " + text(stand.getItemBySlot(EquipmentSlot.HEAD).getHoverName().getString());
                if (name.contains("Wither Key")) found.add(new Key(stand, false));
                else if (name.contains("Blood Key")) found.add(new Key(stand, true));
            }
            keys = found;
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            if (!Settings.get().keyEsp) return;
            for (Key key : keys) {
                if (key.stand().isRemoved()) continue;
                // The head sits on top of the stand
                double x = key.stand().getX(), y = key.stand().getY(), z = key.stand().getZ();
                int color = Colors.argb(key.blood() ? "doorBlood" : "doorWither") | 0xFF000000;
                Draw.box(new AABB(x - 0.4, y + 1.2, z - 0.4, x + 0.4, y + 2.0, z + 0.4), color, true);
                Markers.mark(BlockPos.containing(x, y + 2.2, z), key.blood() ? "Blood Key" : "Wither Key", color, false);
            }
        });
    }

    private static String text(String s) {
        String plain = ChatFormatting.stripFormatting(s);
        return plain == null ? "" : plain;
    }
}
