package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

// The floor 7 devices in Goldor's phase. Simon Says: remembers the order the lights flash and boxes the next button.
// Lights: boxes the levers whose lamp is still off. Arrow Align: follows the frames from start to finish and says
// how many clicks each arrow needs. Sharpshooter: boxes the target to shoot. They only show, they never click
public class Devices {
    // Simon Says: buttons on x 110, lights behind them on x 111, a 4 by 4 grid
    private static final BlockPos SIMON_START = new BlockPos(110, 121, 91);
    private static final List<BlockPos> simon = new ArrayList<>();
    private static final java.util.Set<BlockPos> litBefore = new java.util.HashSet<>();
    private static int simonClicked;
    private static final List<BlockPos> levers = new ArrayList<>();
    private static final List<BlockPos> targets = new ArrayList<>();
    private record Arrow(BlockPos pos, int clicks) {}
    private static final List<Arrow> arrows = new ArrayList<>();

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Devices::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> draw());
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) clicked(hit.getBlockPos());
            return InteractionResult.PASS;
        });
    }

    private static boolean active() {
        return Settings.get().devices && BossSplits.phase().equals("Terminals");
    }

    private static void clicked(BlockPos pos) {
        if (pos.equals(SIMON_START)) {
            simon.clear();
            litBefore.clear();
            simonClicked = 0;
        } else if (pos.getX() == 110 && pos.getY() >= 120 && pos.getY() <= 123 && pos.getZ() >= 92 && pos.getZ() <= 95) {
            simonClicked++;
        }
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null || !active()) {
            levers.clear();
            targets.clear();
            arrows.clear();
            return;
        }
        if (client.player.tickCount % 2 != 0) return;
        var level = client.level;
        // Simon Says: a light that just came on is the next one in the order
        for (int y = 120; y <= 123; y++) {
            for (int z = 92; z <= 95; z++) {
                BlockPos light = new BlockPos(111, y, z);
                boolean lit = level.getBlockState(light).is(Blocks.SEA_LANTERN);
                BlockPos button = new BlockPos(110, y, z);
                if (lit && !litBefore.contains(light) && !simon.contains(button)) simon.add(button);
                if (lit) litBefore.add(light);
                else litBefore.remove(light);
            }
        }
        // Lights and Sharpshooter: anything close enough to be the device you're at
        levers.clear();
        targets.clear();
        BlockPos me = client.player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(me.offset(-12, -6, -12), me.offset(12, 8, 12))) {
            var state = level.getBlockState(pos);
            if (state.is(Blocks.EMERALD_BLOCK)) targets.add(pos.immutable());
            if (state.is(Blocks.LEVER)) {
                for (Direction d : Direction.values()) {
                    var lamp = level.getBlockState(pos.relative(d));
                    if (lamp.is(Blocks.REDSTONE_LAMP) && !lamp.getValue(BlockStateProperties.LIT)) {
                        levers.add(pos.immutable());
                        break;
                    }
                }
            }
        }
        arrows();
    }

    // Arrow Align: the frames on the wall at x -2 make the path. The start frame holds lime wool and the end red wool
    private static void arrows() {
        arrows.clear();
        var level = Minecraft.getInstance().level;
        Map<Long, ItemFrame> frames = new HashMap<>();
        BlockPos start = null;
        AABB wall = new AABB(-3, 119, 74, -1, 126, 81);
        for (ItemFrame frame : level.getEntitiesOfClass(ItemFrame.class, wall)) {
            BlockPos at = frame.blockPosition();
            frames.put(key(at), frame);
            if (frame.getItem().is(Items.WOOL.lime())) start = at;
        }
        if (start == null) return;
        BlockPos at = start;
        java.util.Set<Long> visited = new java.util.HashSet<>();
        visited.add(key(at));
        while (true) {
            BlockPos next = null;
            int want = -1;
            int[][] steps = {{1, 0, 7}, {0, -1, 1}, {-1, 0, 3}, {0, 1, 5}}; // dy, dz, rotation that points there
            for (int[] s : steps) {
                BlockPos n = at.offset(0, s[0], s[1]);
                ItemFrame f = frames.get(key(n));
                if (f != null && !visited.contains(key(n)) && (f.getItem().is(Items.ARROW) || f.getItem().is(Items.WOOL.red()))) {
                    next = n;
                    want = s[2];
                    break;
                }
            }
            if (next == null) return;
            ItemFrame here = frames.get(key(at));
            if (here.getItem().is(Items.ARROW)) {
                int clicks = Math.floorMod(want - here.getRotation(), 8);
                if (clicks > 0) arrows.add(new Arrow(at, clicks));
            }
            if (frames.get(key(next)).getItem().is(Items.WOOL.red())) return;
            visited.add(key(next));
            at = next;
        }
    }

    private static long key(BlockPos p) {
        return p.asLong();
    }

    private static void draw() {
        if (!active()) return;
        int next = 0xFF55FF55, after = 0xFFFFAA00;
        if (simonClicked < simon.size()) {
            Draw.box(new AABB(simon.get(simonClicked)).deflate(0.3), next, true);
            if (simonClicked + 1 < simon.size()) Draw.box(new AABB(simon.get(simonClicked + 1)).deflate(0.35), after, true);
        }
        for (BlockPos lever : levers) Draw.box(new AABB(lever).deflate(0.25), next, true);
        for (BlockPos target : targets) Draw.box(new AABB(target), next, true);
        for (Arrow a : arrows) Markers.mark(a.pos(), String.valueOf(a.clicks()), a.clicks() > 2 ? after : next, false);
    }

    static int simonCount() { return simon.size(); }
}
