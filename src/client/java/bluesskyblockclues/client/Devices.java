// Floor 7 devices in Goldor's phase. Simon Says, Arrow Align (with its nine layouts) and Sharpshooter are ported from
// Odin (https://github.com/odtheking/Odin, BSD-3-Clause, notice in Puzzles.java); Lights is the mod's own. They show what
// to do and can stop wrong clicks (sneak to click anyway); they never click for you
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

public class Devices {
    // ---- Simon Says ----
    private static final BlockPos SIMON_START = new BlockPos(110, 121, 91);
    private static final List<BlockPos> order = new ArrayList<>();
    private static final Map<BlockPos, Boolean> lanternWas = new HashMap<>();
    private static final Map<BlockPos, Boolean> pressedWas = new HashMap<>();
    private static boolean startWas;
    private static int clickNeeded;
    private static boolean firstPhase = true;
    private static long lastLantern;

    // ---- Arrow Align ----
    private static final BlockPos CORNER = new BlockPos(-2, 120, 75);
    private static final BlockPos CENTER = new BlockPos(0, 120, 77);
    private static final int[][] SOLUTIONS = {
            {7, 7, -1, -1, -1, 1, -1, -1, -1, -1, 1, 3, 3, 3, 3, -1, -1, -1, -1, 1, -1, -1, -1, 7, 1},
            {-1, -1, 7, 7, 5, -1, 7, 1, -1, 5, -1, -1, -1, -1, -1, -1, 7, 5, -1, 1, -1, -1, 7, 7, 1},
            {7, 7, -1, -1, -1, 1, -1, -1, -1, -1, 1, 3, -1, 7, 5, -1, -1, -1, -1, 5, -1, -1, -1, 3, 3},
            {5, 3, 3, 3, -1, 5, -1, -1, -1, -1, 7, 7, -1, -1, -1, 1, -1, -1, -1, -1, 1, 3, 3, 3, -1},
            {5, 3, 3, 3, 3, 5, -1, -1, -1, 1, 7, 7, -1, -1, 1, -1, -1, -1, -1, 1, -1, 7, 7, 7, 1},
            {7, 7, 7, 7, -1, 1, -1, -1, -1, -1, 1, 3, 3, 3, 3, -1, -1, -1, -1, 1, -1, 7, 7, 7, 1},
            {-1, -1, -1, -1, -1, 1, -1, 1, -1, 1, 1, -1, 1, -1, 1, 1, -1, 1, -1, 1, -1, -1, -1, -1, -1},
            {-1, -1, -1, -1, -1, 1, 3, 3, 3, 3, -1, -1, -1, -1, 1, 7, 7, 7, 7, 1, -1, -1, -1, -1, -1},
            {-1, -1, -1, -1, -1, -1, 1, -1, 1, -1, 7, 1, 7, 1, 3, 1, -1, 1, -1, 1, -1, -1, -1, -1, -1}};
    private static int[] rotations;
    private static final Map<Integer, Long> recentClicks = new HashMap<>();
    private static final Map<Integer, Integer> clicksLeft = new HashMap<>();
    private static int[] target;

    // ---- Sharpshooter ----
    private static final List<BlockPos> SHOOTER = List.of(
            new BlockPos(68, 130, 50), new BlockPos(66, 130, 50), new BlockPos(64, 130, 50),
            new BlockPos(68, 128, 50), new BlockPos(66, 128, 50), new BlockPos(64, 128, 50),
            new BlockPos(68, 126, 50), new BlockPos(66, 126, 50), new BlockPos(64, 126, 50));
    private static final Set<BlockPos> marked = new HashSet<>();
    private static BlockPos shootAt;

    // ---- Lights ----
    private static final List<BlockPos> levers = new ArrayList<>();

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Devices::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> draw());
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!level.isClientSide() || !active()) return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            if (pos.getX() == 110 && pos.getY() >= 120 && pos.getY() <= 123 && pos.getZ() >= 92 && pos.getZ() <= 95
                    && blocking() && clickNeeded < order.size() && !pos.east().equals(order.get(clickNeeded))) {
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!level.isClientSide() || !active() || !(entity instanceof ItemFrame frame) || !frame.getItem().is(Items.ARROW)) return InteractionResult.PASS;
            BlockPos at = frame.blockPosition();
            int index = (at.getY() - CORNER.getY()) + (at.getZ() - CORNER.getZ()) * 5;
            if (at.getX() != CORNER.getX() || index < 0 || index > 24 || rotations == null || rotations[index] == -1) return InteractionResult.PASS;
            if (blocking() && !clicksLeft.containsKey(index)) return InteractionResult.FAIL;
            recentClicks.put(index, System.currentTimeMillis());
            rotations[index] = (rotations[index] + 1) % 8;
            if (target != null && clicks(rotations[index], target[index]) == 0) clicksLeft.remove(index);
            return InteractionResult.PASS;
        });
    }

    private static boolean active() {
        return Settings.get().devices && BossSplits.phase().equals("Terminals");
    }

    private static boolean blocking() {
        var p = Minecraft.getInstance().player;
        return Settings.get().devicesBlockWrong && p != null && !p.isShiftKeyDown();
    }

    private static void reset() {
        order.clear();
        clickNeeded = 0;
        lastLantern = System.currentTimeMillis();
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null || !active()) {
            levers.clear();
            clicksLeft.clear();
            marked.clear();
            shootAt = null;
            firstPhase = true;
            if (client.level == null) reset();
            return;
        }
        var level = client.level;
        // Simon Says, from block changes: a light going out adds to the order, a button pressing moves along it
        boolean start = level.getBlockState(SIMON_START).is(Blocks.STONE_BUTTON) && level.getBlockState(SIMON_START).getValue(BlockStateProperties.POWERED);
        if (start && !startWas) {
            reset();
            firstPhase = true;
        }
        startWas = start;
        int buttons = 0, air = 0;
        for (int y = 120; y <= 123; y++) {
            for (int z = 92; z <= 95; z++) {
                BlockPos light = new BlockPos(111, y, z);
                boolean lit = level.getBlockState(light).is(Blocks.SEA_LANTERN);
                Boolean was = lanternWas.put(light, lit);
                if (was != null && was && !lit && level.getBlockState(light).is(Blocks.OBSIDIAN) && !order.contains(light)) {
                    order.add(light);
                    lastLantern = System.currentTimeMillis();
                    // How the first round shows up, the way Odin handles it
                    if (firstPhase && order.size() == 2) Collections.reverse(order);
                    else if (firstPhase && order.size() == 3) order.remove(order.size() - 2);
                }
                BlockPos button = new BlockPos(110, y, z);
                var state = level.getBlockState(button);
                if (state.isAir()) air++;
                if (state.is(Blocks.STONE_BUTTON)) {
                    buttons++;
                    boolean pressed = state.getValue(BlockStateProperties.POWERED);
                    Boolean pw = pressedWas.put(button, pressed);
                    if (pressed && pw != null && !pw) {
                        clickNeeded = order.indexOf(light) + 1;
                        if (clickNeeded >= order.size()) {
                            reset();
                            firstPhase = false;
                        }
                    }
                }
            }
        }
        if (air > 8) reset();
        if (firstPhase && System.currentTimeMillis() - lastLantern > 550 && buttons > 8) firstPhase = false;

        // Arrow Align
        clicksLeft.clear();
        if (client.player.blockPosition().distSqr(CENTER) <= 200) {
            rotations = frames(level);
            target = null;
            for (int[] s : SOLUTIONS) {
                boolean fits = true;
                for (int i = 0; i < 25 && fits; i++) if ((s[i] == -1 || rotations[i] == -1) && s[i] != rotations[i]) fits = false;
                if (!fits) continue;
                target = s;
                for (int i = 0; i < 25; i++) {
                    int n = s[i] == -1 ? 0 : clicks(rotations[i], s[i]);
                    if (n != 0) clicksLeft.put(i, n);
                }
            }
        } else {
            rotations = null;
            target = null;
        }

        // Sharpshooter: the emerald is the one to hit, blue clay ones are done
        shootAt = null;
        for (BlockPos pos : SHOOTER) {
            var state = level.getBlockState(pos);
            if (state.is(Blocks.EMERALD_BLOCK)) shootAt = pos;
            if (state.is(Blocks.DYED_TERRACOTTA.blue())) marked.add(pos);
            else marked.remove(pos);
        }

        // Lights: levers next to a lamp that's still off
        levers.clear();
        if (client.player.tickCount % 4 == 0) {
            BlockPos me = client.player.blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(me.offset(-10, -5, -10), me.offset(10, 6, 10))) {
                if (!level.getBlockState(pos).is(Blocks.LEVER)) continue;
                for (Direction d : Direction.values()) {
                    var lamp = level.getBlockState(pos.relative(d));
                    if (lamp.is(Blocks.REDSTONE_LAMP) && !lamp.getValue(BlockStateProperties.LIT)) {
                        levers.add(pos.immutable());
                        break;
                    }
                }
            }
        }
    }

    private static int[] frames(net.minecraft.client.multiplayer.ClientLevel level) {
        int[] out = new int[25];
        java.util.Arrays.fill(out, -1);
        Map<BlockPos, ItemFrame> found = new HashMap<>();
        for (ItemFrame f : level.getEntitiesOfClass(ItemFrame.class, new AABB(CORNER).inflate(1, 6, 6))) {
            if (f.getItem().is(Items.ARROW)) found.put(f.blockPosition(), f);
        }
        long now = System.currentTimeMillis();
        for (int i = 0; i < 25; i++) {
            // Right after a click the server hasn't caught up, so keep counting our own clicks for a second
            if (rotations != null && now - recentClicks.getOrDefault(i, 0L) < 1000) {
                out[i] = rotations[i];
                continue;
            }
            ItemFrame f = found.get(CORNER.offset(0, i % 5, i / 5));
            out[i] = f == null ? -1 : f.getRotation();
        }
        return out;
    }

    private static int clicks(int now, int want) {
        return (8 - now + want) % 8;
    }

    private static void draw() {
        if (!active()) return;
        int[] colors = {0xFF55FF55, 0xFFFFAA00, 0xFFFF5555};
        for (int i = clickNeeded; i < order.size(); i++) {
            BlockPos b = order.get(i);
            int color = colors[Math.min(2, i - clickNeeded)];
            Draw.box(new AABB(b.getX() - 0.15, b.getY() + 0.37, b.getZ() + 0.3, b.getX() + 0.05, b.getY() + 0.63, b.getZ() + 0.7), color, 2, true);
        }
        clicksLeft.forEach((i, n) -> {
            int color = n < 3 ? 0xFF55FF55 : n < 5 ? 0xFFFFAA00 : 0xFFFF5555;
            Markers.mark(CORNER.offset(0, i % 5, i / 5), String.valueOf(n), color, false);
        });
        for (BlockPos pos : marked) Draw.box(new AABB(pos), 0x8055FFFF, true);
        if (shootAt != null) Draw.box(new AABB(shootAt), 0xFFFF55FF, true);
        for (BlockPos lever : levers) Draw.box(new AABB(lever).deflate(0.25), 0xFF55FF55, true);
    }

    static int simonCount() { return order.size(); }
}
