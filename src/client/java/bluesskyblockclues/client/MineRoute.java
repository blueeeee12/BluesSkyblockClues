// Gemstone and ore blocks as listed by SkyHanni (LGPL-2.1)
// https://github.com/hannibal002/SkyHanni
package bluesskyblockclues.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// The order to mine out a mineshaft in: finds the veins in the loaded chunks and walks them
public class MineRoute {
    // One vein, or a corpse spot to pass by when it has no blocks
    static class Stop {
        final String kind;
        final BlockPos target;
        final List<BlockPos> blocks;
        int left;

        Stop(String kind, BlockPos target, List<BlockPos> blocks) {
            this.kind = kind;
            this.target = target;
            this.blocks = blocks;
            left = blocks.size();
        }
    }

    private static final int CHUNKS = 6;
    // Smaller clumps are usually decoration and not worth the walk
    private static final int SMALLEST = 4;

    private static Object level;
    private static int age;
    private static List<Stop> stops = new ArrayList<>();
    private static final Set<BlockPos> known = new HashSet<>();
    private static final Set<BlockPos> skipped = new HashSet<>();

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(MineRoute::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
    }

    private static boolean active() {
        // A route you saved for this shaft wins over the automatic one
        return Settings.get().mineshaftVeins && Stats.area().equals("Mineshaft") && !Waypoints.hasShaftRoute();
    }

    // What a block counts as in this shaft, or null if it isn't worth mining
    static String kind(BlockState state, String shaft) {
        var block = state.getBlock();
        if (block instanceof StainedGlassBlock glass) return gem(glass.getColor().getName());
        if (block instanceof StainedGlassPaneBlock pane) return gem(pane.getColor().getName());
        if (shaft == null) return null;
        String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath();
        if (shaft.startsWith("TITA") && path.equals("polished_diorite")) return "Titanium";
        if (shaft.startsWith("UMBE") && (path.equals("terracotta") || path.equals("brown_terracotta")
                || path.equals("smooth_red_sandstone"))) return "Umber";
        if (shaft.startsWith("TUNG") && (path.equals("cobblestone") || path.equals("cobblestone_slab")
                || path.equals("cobblestone_stairs") || path.equals("clay"))) return "Tungsten";
        return null;
    }

    private static String gem(String color) {
        return switch (color) {
            case "red" -> "Ruby";
            case "orange" -> "Amber";
            case "purple" -> "Amethyst";
            case "lime" -> "Jade";
            case "light_blue" -> "Sapphire";
            case "yellow" -> "Topaz";
            case "magenta" -> "Jasper";
            case "white" -> "Opal";
            case "blue" -> "Aquamarine";
            case "brown" -> "Citrine";
            case "black" -> "Onyx";
            case "green" -> "Peridot";
            default -> null;
        };
    }

    // Blocks of one kind that touch, corners included, make one vein
    static List<Stop> veins(Map<BlockPos, String> blocks) {
        List<Stop> found = new ArrayList<>();
        Set<BlockPos> used = new HashSet<>();
        for (var start : blocks.entrySet()) {
            if (!used.add(start.getKey())) continue;
            List<BlockPos> vein = new ArrayList<>();
            ArrayDeque<BlockPos> open = new ArrayDeque<>(List.of(start.getKey()));
            while (!open.isEmpty()) {
                BlockPos at = open.poll();
                vein.add(at);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            BlockPos near = at.offset(dx, dy, dz);
                            if (start.getValue().equals(blocks.get(near)) && used.add(near)) open.add(near);
                        }
                    }
                }
            }
            if (vein.size() < SMALLEST) continue;
            double x = 0, y = 0, z = 0;
            for (BlockPos pos : vein) {
                x += pos.getX();
                y += pos.getY();
                z += pos.getZ();
            }
            BlockPos middle = BlockPos.containing(x / vein.size(), y / vein.size(), z / vein.size());
            BlockPos target = vein.stream()
                    .min((a, b) -> Double.compare(a.distSqr(middle), b.distSqr(middle))).orElseThrow();
            found.add(new Stop(start.getValue(), target, vein));
        }
        return found;
    }

    private static double walk(BlockPos a, BlockPos b) {
        return Math.sqrt(a.distSqr(b));
    }

    // Nearest first, then stretches are turned around and single stops moved while that shortens the walk
    static List<Stop> order(BlockPos from, List<Stop> all) {
        List<Stop> left = new ArrayList<>(all);
        List<Stop> path = new ArrayList<>();
        BlockPos at = from;
        while (!left.isEmpty()) {
            BlockPos here = at;
            Stop next = left.stream()
                    .min((a, b) -> Double.compare(here.distSqr(a.target), here.distSqr(b.target))).orElseThrow();
            left.remove(next);
            path.add(next);
            at = next.target;
        }
        boolean better = true;
        for (int round = 0; better && round < 20; round++) {
            better = false;
            for (int i = 0; i < path.size(); i++) {
                for (int j = i + 1; j < path.size(); j++) {
                    // Turning a stretch around only changes the leg into it and the leg out of it
                    BlockPos before = at(from, path, i - 1);
                    BlockPos first = path.get(i).target;
                    BlockPos last = path.get(j).target;
                    double change = walk(before, last) - walk(before, first);
                    if (j + 1 < path.size()) {
                        BlockPos after = path.get(j + 1).target;
                        change += walk(first, after) - walk(last, after);
                    }
                    if (change < -0.001) {
                        java.util.Collections.reverse(path.subList(i, j + 1));
                        better = true;
                    }
                }
            }
            for (int i = 0; i < path.size(); i++) {
                for (int j = 0; j < path.size(); j++) {
                    if (i == j) continue;
                    // Taking a stop out joins its neighbours, putting it in splits one leg
                    Stop moved = path.get(i);
                    double change = -walk(at(from, path, i - 1), moved.target);
                    if (i + 1 < path.size()) {
                        BlockPos after = path.get(i + 1).target;
                        change += walk(at(from, path, i - 1), after) - walk(moved.target, after);
                    }
                    path.remove(i);
                    BlockPos before = at(from, path, j - 1);
                    change += walk(before, moved.target);
                    if (j < path.size()) {
                        BlockPos after = path.get(j).target;
                        change += walk(moved.target, after) - walk(before, after);
                    }
                    if (change < -0.001) {
                        path.add(j, moved);
                        better = true;
                    } else {
                        path.add(i, moved);
                    }
                }
            }
        }
        return path;
    }

    // Where you are before the first stop
    private static BlockPos at(BlockPos from, List<Stop> path, int index) {
        return index < 0 ? from : path.get(index).target;
    }

    static double length(BlockPos from, List<Stop> path) {
        double total = 0;
        for (Stop stop : path) {
            total += walk(from, stop.target);
            from = stop.target;
        }
        return total;
    }

    private static Map<BlockPos, String> scan(Minecraft client, String shaft) {
        Map<BlockPos, String> found = new HashMap<>();
        var center = client.player.chunkPosition();
        int cx = center.x();
        int cz = center.z();
        for (int x = cx - CHUNKS; x <= cx + CHUNKS; x++) {
            for (int z = cz - CHUNKS; z <= cz + CHUNKS; z++) {
                if (!(client.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false)
                        instanceof LevelChunk chunk)) continue;
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection section = sections[i];
                    if (section.hasOnlyAir() || !section.maybeHas(state -> kind(state, shaft) != null)) continue;
                    int bottom = chunk.getSectionYFromSectionIndex(i) * 16;
                    for (int bx = 0; bx < 16; bx++) {
                        for (int by = 0; by < 16; by++) {
                            for (int bz = 0; bz < 16; bz++) {
                                String kind = kind(section.getBlockState(bx, by, bz), shaft);
                                if (kind != null) found.put(new BlockPos(x * 16 + bx, bottom + by, z * 16 + bz), kind);
                            }
                        }
                    }
                }
            }
        }
        return found;
    }

    private static void tick(Minecraft client) {
        if (client.level != level) {
            level = client.level;
            age = 0;
            stops = new ArrayList<>();
            known.clear();
            skipped.clear();
        }
        if (client.player == null || client.level == null || !active()) return;
        age++;
        // Give the chunks a moment to arrive
        if (age == 60 || age > 60 && age % 100 == 0) rescan(client);
        if (age % 10 != 0) return;

        double reach = Math.max(3, Settings.get().radius);
        for (Stop stop : stops) {
            if (stop.blocks.isEmpty()) continue;
            int left = 0;
            for (BlockPos pos : stop.blocks) {
                // An unloaded chunk reads as air, which doesn't mean you mined it
                if (!client.level.hasChunkAt(pos) || stop.kind.equals(kind(client.level.getBlockState(pos), Mineshaft.shaft()))) {
                    left++;
                }
            }
            stop.left = left;
        }
        Stop next = next();
        if (next != null && next.blocks.isEmpty()
                && next.target.distSqr(client.player.blockPosition()) <= reach * reach) {
            Mineshaft.visit(next.target);
        }
    }

    // The route is only worked out again when veins turn up that weren't known, so it doesn't jump about
    private static void rescan(Minecraft client) {
        Map<BlockPos, String> blocks = scan(client, Mineshaft.shaft());
        List<Stop> found = veins(blocks);
        boolean fresh = stops.isEmpty()
                || found.stream().anyMatch(vein -> vein.blocks.stream().noneMatch(known::contains));
        if (!fresh) return;
        known.clear();
        found.removeIf(vein -> vein.blocks.stream().anyMatch(skipped::contains));
        found.forEach(vein -> known.addAll(vein.blocks));
        if (Settings.get().mineshaftRoute) {
            for (BlockPos spot : Mineshaft.unchecked()) found.add(new Stop("Corpse spot", spot, List.of()));
        }
        stops = order(client.player.blockPosition(), found);
    }

    private static boolean done(Stop stop) {
        return stop.blocks.isEmpty() ? !Mineshaft.unchecked().contains(stop.target) : stop.left == 0;
    }

    static Stop next() {
        return stops.stream().filter(stop -> !done(stop)).findFirst().orElse(null);
    }

    // True when this is drawing the route, so the corpse-only one stays out of the way
    static boolean showing() {
        return active() && !stops.isEmpty();
    }

    static void skip() {
        Stop next = next();
        if (next == null) return;
        if (next.blocks.isEmpty()) {
            Mineshaft.visit(next.target);
        } else {
            skipped.addAll(next.blocks);
            stops.remove(next);
        }
    }

    private static void draw() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !active()) return;
        Stop next = next();
        if (next == null) return;
        Settings s = Settings.get();
        int number = stops.indexOf(next) + 1;
        String label = next.blocks.isEmpty() ? next.kind : next.kind + " vein, " + next.left + " left";
        Markers.mark(next.target, number + "/" + stops.size() + " " + label, Colors.argb("waypoint"), true);
        if (s.beam) {
            Draw.beam(next.target.getX() + 0.5, next.target.getY() + 1, next.target.getZ() + 0.5,
                    Colors.argb("beam"), s.throughWalls);
        }
        if (s.tracer) Markers.line(next.target, Colors.argb("tracer"));

        // The next few legs, so you can see where the route goes after this
        Vec3 from = Vec3.atCenterOf(next.target);
        int shown = 0;
        for (int i = number; i < stops.size() && shown < 3; i++) {
            Stop stop = stops.get(i);
            if (done(stop)) continue;
            Vec3 to = Vec3.atCenterOf(stop.target);
            Gizmos.line(from, to, Colors.argb("tracer"), 2.0f).setAlwaysOnTop();
            Draw.box(new AABB(stop.target), Colors.argb("corpseSpot"), true);
            from = to;
            shown++;
        }
    }
}
