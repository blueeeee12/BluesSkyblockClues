// Egg skins and the found / none-nearby messages are from Skyblocker's EggFinder
// (https://github.com/SkyblockerMod/Skyblocker, LGPL-3.0)
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

// Hoppity's Hunt: boxes the hidden Chocolate Rabbit Eggs near you (by their skins), and greys out the ones you've found
public class HoppityEggs {
    private static final Map<String, String> SKINS = Map.of(
            "a49333d85b8a315d0336eb2df37d8a714ca24c51b8c6074f1b5b927deb516c24", "Breakfast",
            "7ae6d2d31d8167bcaf95293b68a4acd872d66e751db5a34f2cbc6766a0356d0a", "Lunch",
            "e5e36165819fd2850f98552edcd763ff986313119283c126ace0c4cc495e76a8", "Dinner");
    private static final Map<String, Integer> COLORS = Map.of("Breakfast", 0xFFFFAA00, "Lunch", 0xFF5555FF, "Dinner", 0xFF55FF55);
    private static final Pattern FOUND = Pattern.compile("^(?:HOPPITY'S HUNT You found a Chocolate|You have already collected this Chocolate) (Breakfast|Lunch|Dinner|Brunch|D\\u00e9jeuner|Supper) Egg");
    private record Egg(BlockPos pos, String meal) {}
    private static List<Egg> eggs = List.of();
    private static final Set<BlockPos> found = new HashSet<>();

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null || client.player.tickCount % 10 != 0 || !Settings.get().hoppity) return;
            List<Egg> now = new ArrayList<>();
            for (var e : client.level.entitiesForRendering()) {
                if (!(e instanceof ArmorStand stand) || stand.hasCustomName() || !stand.isInvisible()) continue;
                String meal = SKINS.get(Skins.hash(stand.getItemBySlot(EquipmentSlot.HEAD)));
                if (meal != null) now.add(new Egg(stand.blockPosition().above(2), meal));
            }
            eggs = now;
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            Matcher m = FOUND.matcher(Hy.plain(message.getString()));
            var player = Minecraft.getInstance().player;
            if (!m.find() || player == null) return;
            for (Egg egg : eggs) if (egg.pos().closerToCenterThan(player.position(), 6)) found.add(egg.pos());
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> {
            if (!Settings.get().hoppity) return;
            for (Egg egg : eggs) {
                boolean got = found.contains(egg.pos());
                int color = got ? 0x60808080 : COLORS.get(egg.meal());
                Draw.box(new AABB(egg.pos().below(2)).move(0, 1.4, 0).deflate(0.25), color, true);
                if (!got) {
                    Draw.beam(egg.pos().getX() + 0.5, egg.pos().getY(), egg.pos().getZ() + 0.5, color & 0x80FFFFFF, true);
                    Markers.mark(egg.pos(), egg.meal() + " Egg", color, false);
                }
            }
        });
    }
}
