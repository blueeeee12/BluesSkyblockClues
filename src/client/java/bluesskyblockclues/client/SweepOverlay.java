package bluesskyblockclues.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

// Sweep on the tree you're looking at: the logs that one chop would break are outlined, and the Sweep display says
// how many that is. Each log takes Sweep equal to its toughness (Fig 7, Mangrove 50, Helix 200, from the wiki), so
// one chop breaks about Sweep / toughness logs, starting from the one you hit and spreading through the tree
public class SweepOverlay {
    private static final List<BlockPos> breaks = new ArrayList<>();
    private static int treeSize;
    private static String treeName = "";
    private static int ticks;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(SweepOverlay::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            if (breaks.isEmpty() || !Settings.get().sweepDisplay) return;
            int color = Colors.argb("sweep");
            for (BlockPos pos : breaks) Draw.box(new AABB(pos), color, 0, false);
        });
    }

    static String summary() {
        if (treeSize == 0) return "";
        return treeName + ": breaks " + breaks.size() + " of " + treeSize + " logs";
    }

    private static boolean isLog(BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return path.endsWith("_log") || path.endsWith("_wood") || path.endsWith("_stem") || path.endsWith("_hyphae");
    }

    // { toughness, tree name } for a log on the island you're on
    private static Object[] toughness(BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        String area = Stats.area();
        if (area.contains("Torrhus") || area.contains("Helix")) return new Object[] {200, "Helix"};
        if (path.contains("mangrove")) return new Object[] {50, "Mangrove"};
        return new Object[] {7, "Fig"};
    }

    private static void tick(Minecraft client) {
        if (++ticks % 4 != 0) return;
        breaks.clear();
        treeSize = 0;
        double sweep = Stats.sweep();
        if (!Settings.get().sweepDisplay || client.level == null || client.player == null || sweep < 0) return;
        String area = Stats.area();
        if (!(area.contains("Galatea") || area.contains("Moonglade") || area.contains("Torrhus") || area.contains("Reaches")
                || area.contains("Tangleburg") || area.contains("Plateau") || area.contains("Wetlands") || area.contains("Murkwater"))) return;
        if (!(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockState first = client.level.getBlockState(hit.getBlockPos());
        if (!isLog(first)) return;
        Object[] tough = toughness(first);
        int canBreak = Math.max(1, (int) Math.floor(sweep / (int) tough[0]));
        // The whole tree: logs joined to this one, nearest first
        List<BlockPos> tree = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(hit.getBlockPos());
        seen.add(hit.getBlockPos());
        while (!queue.isEmpty() && tree.size() < 400) {
            BlockPos pos = queue.poll();
            tree.add(pos);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos next = pos.offset(dx, dy, dz);
                        if (seen.contains(next) || next.distManhattan(hit.getBlockPos()) > 40) continue;
                        seen.add(next);
                        if (isLog(client.level.getBlockState(next))) queue.add(next);
                    }
                }
            }
        }
        treeSize = tree.size();
        treeName = (String) tough[1];
        for (int i = 0; i < Math.min(canBreak, tree.size()); i++) breaks.add(tree.get(i));
    }
}
