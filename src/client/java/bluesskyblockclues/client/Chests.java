// Treasure chest detection adapted from SkyHanni and Skyblocker (LGPL)
// https://github.com/hannibal002/SkyHanni  https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Times the treasure chests you uncover, so you open the oldest one first
public class Chests {
    private static final int LIFE = 60_000; // chests vanish after a minute

    // When each chest block near you first showed up
    private static final Map<BlockPos, Long> noticed = new HashMap<>();
    // The ones that are yours, with the time they appeared
    private static final Map<BlockPos, Long> mine = new HashMap<>();
    private static int waiting;
    private static long waitingUntil;
    private static Object level;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && ChatFormatting.stripFormatting(message.getString()).equals("You uncovered a treasure chest!")
                    && active()) {
                waiting++;
                waitingUntil = System.currentTimeMillis() + 1500;
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(Chests::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> drawWorld());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "chests"), (graphics, delta) -> {
            if (active() && !mine.isEmpty() && !Hud.editing()) {
                Hud.draw(graphics, "chests", lines(System.currentTimeMillis()));
            }
        });
    }

    private static boolean active() {
        return Settings.get().chestTracker && Minecraft.getInstance().player != null
                && Stats.area().equals("Crystal Hollows");
    }

    private static void tick(Minecraft client) {
        if (!active() || client.level != level) {
            level = client.level;
            noticed.clear();
            mine.clear();
            waiting = 0;
            return;
        }
        long now = System.currentTimeMillis();
        if (now > waitingUntil) waiting = 0;

        BlockPos center = client.player.blockPosition();
        notice(client, center.offset(-9, -7, -9), center.offset(9, 8, 9), now);

        // The message and the block can arrive in either order
        if (waiting > 0) {
            var fresh = noticed.entrySet().stream()
                    .filter(e -> now - e.getValue() < 1500 && !mine.containsKey(e.getKey())
                            && e.getKey().distSqr(center) <= 64)
                    .min(Comparator.comparingDouble(e -> e.getKey().distSqr(center)));
            if (fresh.isPresent()) {
                mine.put(fresh.get().getKey(), fresh.get().getValue());
                waiting--;
            }
        }

        noticed.keySet().removeIf(pos -> client.level.hasChunkAt(pos) && !client.level.getBlockState(pos).is(Blocks.CHEST));
        mine.entrySet().removeIf(e -> {
            if (now - e.getValue() > LIFE) return true;
            if (!client.level.hasChunkAt(e.getKey())) return false;
            if (!client.level.getBlockState(e.getKey()).is(Blocks.CHEST)) return true;
            // An open lid means you got it
            return client.level.getBlockEntity(e.getKey()) instanceof ChestBlockEntity chest && chest.getOpenNess(1) > 0;
        });
    }

    // A chunk section knows which blocks it holds, so most of the box is skipped without looking
    private static void notice(Minecraft client, BlockPos min, BlockPos max, long now) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
            for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                var chunk = client.level.getChunk(cx, cz);
                for (int cy = min.getY() >> 4; cy <= max.getY() >> 4; cy++) {
                    int index = chunk.getSectionIndexFromSectionY(cy);
                    if (index < 0 || index >= chunk.getSections().length) continue;
                    var section = chunk.getSections()[index];
                    if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(Blocks.CHEST))) continue;
                    for (int x = Math.max(min.getX(), cx << 4); x <= Math.min(max.getX(), (cx << 4) + 15); x++) {
                        for (int y = Math.max(min.getY(), cy << 4); y <= Math.min(max.getY(), (cy << 4) + 15); y++) {
                            for (int z = Math.max(min.getZ(), cz << 4); z <= Math.min(max.getZ(), (cz << 4) + 15); z++) {
                                if (section.getBlockState(x & 15, y & 15, z & 15).is(Blocks.CHEST)) {
                                    noticed.putIfAbsent(pos.set(x, y, z).immutable(), now);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Oldest first, since it disappears first
    private static List<Map.Entry<BlockPos, Long>> ordered() {
        return mine.entrySet().stream().sorted(Map.Entry.comparingByValue()).toList();
    }

    static List<String> lines(long now) {
        List<String> lines = new ArrayList<>();
        var chests = ordered();
        var player = Minecraft.getInstance().player;
        lines.add("Treasure chests: " + chests.size());
        for (int i = 0; i < Math.min(4, chests.size()); i++) {
            long left = Math.max(0, LIFE - (now - chests.get(i).getValue())) / 1000;
            String line = (i == 0 ? "Open now: " : "Then: ") + left + "s left";
            if (player != null) {
                line += String.format(", %.0f blocks", Math.sqrt(chests.get(i).getKey().distSqr(player.blockPosition())));
            }
            lines.add(line);
        }
        return lines;
    }

    private static void drawWorld() {
        if (!active() || mine.isEmpty()) return;
        Settings s = Settings.get();
        var chests = ordered();
        for (int i = 0; i < chests.size(); i++) {
            BlockPos pos = chests.get(i).getKey();
            int color = Colors.argb(i == 0 ? "chestNext" : "chest");
            if (s.chestHighlight) Draw.box(new AABB(pos), color, i == 0 ? 2 : 0, true);
        }
        if (s.chestTracer) {
            Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
            var look = camera.forwardVector();
            Vec3 start = camera.position().add(look.x(), look.y(), look.z());
            Gizmos.line(start, Vec3.atCenterOf(chests.get(0).getKey()), Colors.argb("chestNext"), 2.0f).setAlwaysOnTop();
        }
    }
}
