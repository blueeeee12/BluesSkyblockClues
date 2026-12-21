// Structure block patterns from GumTuneClient by RoseGold (GPL-3.0)
// https://github.com/RoseGoldIsntGay/GumTuneClient
package bluesskyblockclues.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.zip.GZIPOutputStream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

// Finds Crystal Hollows structures by looking for a column of blocks unique to each one
public class Scanner {
    // One block of a column. No names means any block will do
    private record Part(Set<Block> blocks, String slab) {
        boolean matches(BlockState state) {
            if (blocks == null) return true;
            if (!blocks.contains(state.getBlock())) return false;
            return slab == null || state.toString().contains("type=" + slab);
        }
    }

    // The column from the bottom up, and where the waypoint goes from its bottom block
    private record Shape(String place, Predicate<BlockPos> where, int dx, int dy, int dz, List<Part> column) {}

    private static final String STONE = "stone|granite|polished_granite|diorite|polished_diorite|andesite|polished_andesite";
    private static final String BRICKS = "stone_bricks|mossy_stone_bricks|cracked_stone_bricks|chiseled_stone_bricks";
    private static final String DARK_LOG = "acacia_log|dark_oak_log|acacia_wood|dark_oak_wood";
    private static final String LEAVES = "oak_leaves|spruce_leaves|birch_leaves|jungle_leaves";
    private static final String SLAB = "smooth_stone_slab|stone_slab|sandstone_slab|petrified_oak_slab|cobblestone_slab"
            + "|brick_slab|stone_brick_slab|nether_brick_slab|quartz_slab";
    private static final String WOOD_SLAB = "oak_slab|spruce_slab|birch_slab|jungle_slab|acacia_slab|dark_oak_slab|petrified_oak_slab";

    private static List<Shape> shapes;
    private static final Map<Block, List<Shape>> byBase = new IdentityHashMap<>();
    private static final Set<String> scannedPlaces = new HashSet<>();
    private static final Set<Long> scannedChunks = new HashSet<>();
    private static Object level;
    // Lets the launch test scan outside the Crystal Hollows
    static boolean force;
    private static int ticks;
    private static final Set<String> recorded = new HashSet<>();
    // Where each grotto was found, since a lobby has several
    private static final List<BlockPos> grottos = new ArrayList<>();

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Scanner::tick);
    }

    // How many places scanning has found in this lobby
    static int count() {
        return scannedPlaces.size();
    }

    private static boolean jungle(BlockPos p) {
        return p.getX() <= 576 && p.getZ() <= 576;
    }

    private static boolean precursor(BlockPos p) {
        return p.getX() > 448 && p.getZ() > 448;
    }

    private static boolean goblin(BlockPos p) {
        return p.getX() <= 576 && p.getZ() > 448;
    }

    private static boolean mithril(BlockPos p) {
        return p.getX() > 448 && p.getZ() <= 576;
    }

    // "a|b" is either block, "*_wool" any block ending that way, "?" anything.
    // A part ending in "@top" is a slab of that half, and "x3" repeats it
    private static List<Part> column(String... specs) {
        List<Part> parts = new ArrayList<>();
        for (String spec : specs) {
            int times = 1;
            int x = spec.lastIndexOf(" x");
            if (x > 0) {
                times = Integer.parseInt(spec.substring(x + 2));
                spec = spec.substring(0, x);
            }
            String slab = null;
            int at = spec.indexOf('@');
            if (at > 0) {
                slab = spec.substring(at + 1);
                spec = spec.substring(0, at);
            }
            Set<Block> blocks = spec.equals("?") ? null : blocks(spec);
            for (int i = 0; i < times; i++) parts.add(new Part(blocks, slab));
        }
        return parts;
    }

    private static Set<Block> blocks(String spec) {
        String[] names = spec.split("\\|");
        Set<Block> found = new HashSet<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
            for (String name : names) {
                if (name.startsWith("*") ? path.endsWith(name.substring(1)) : path.equals(name)) found.add(block);
            }
        }
        if (found.isEmpty()) System.out.println("[BluesSkyblockClues] No block called " + spec);
        return found;
    }

    private static void add(String place, Predicate<BlockPos> where, int dx, int dy, int dz, String... column) {
        Shape shape = new Shape(place, where, dx, dy, dz, column(column));
        shapes.add(shape);
        for (Block base : shape.column().getFirst().blocks()) {
            byBase.computeIfAbsent(base, b -> new ArrayList<>()).add(shape);
        }
    }

    private static void load() {
        if (shapes != null) return;
        shapes = new ArrayList<>();
        add("Jungle Temple", Scanner::jungle, -45, 47, -18,
                "bedrock", "clay x2", "terracotta|*_terracotta", "*_wool", LEAVES + " x2");
        add("Mines of Divan", Scanner::mithril, 0, 5, 0,
                "quartz_block|chiseled_quartz_block|quartz_pillar", "quartz_stairs", "stone_brick_stairs", BRICKS);
        add("Goblin Queen's Den", Scanner::goblin, 0, 5, 0, STONE, DARK_LOG + " x4", "cauldron|water_cauldron");
        add("Lost Precursor City", Scanner::precursor, 24, 0, -17,
                "cobblestone x4", "cobblestone_stairs", "polished_andesite x2", "dark_oak_stairs");
        // Only barrier blocks: a stack of them, found from its bottom one
        add("Khazad-dûm", p -> p.getY() < 80, 0, 0, 0, "barrier x10");
        add("King Yolkar", Scanner::goblin, 1, -1, 2, "*_wool", "dark_oak_stairs x3");
        add("Fairy Grotto", p -> true, 0, 0, 0, "magenta_stained_glass|magenta_stained_glass_pane");
        add("Dragon's Lair", p -> true, 0, -3, 5,
                STONE, "red_terracotta x3", "*_skull|*_head", "red_wool");
        add("Odawa", Scanner::jungle, 0, 0, 0, "jungle_log", "spruce_stairs x2", "jungle_log",
                "spruce_stairs x2", "jungle_log x3", "hay_block", "yellow_terracotta");
        add("Corleone", Scanner::mithril, 23, 11, 17,
                BRICKS + " x4", "? x20", BRICKS + " x2", "fire", BRICKS);
        add("Corleone", Scanner::mithril, 0, -3, 34,
                SLAB + "@bottom", "? x13", SLAB + "@top", SLAB + "|smooth_stone@double", "?", SLAB + "@top", BRICKS);
        add("Key Guardian", Scanner::jungle, 0, 0, 0, "jungle_stairs", "*_planks", "glowstone", "*_carpet", "?",
                WOOD_SLAB, "?", "jungle_stairs", STONE + " x3");
    }

    private static void tick(Minecraft client) {
        if (client.level != level) {
            level = client.level;
            scannedChunks.clear();
            scannedPlaces.clear();
            recorded.clear();
            grottos.clear();
        }
        if (!Settings.get().hollowsScanner || client.level == null || client.player == null) return;
        if (!force && !Stats.area().equals("Crystal Hollows")) return;
        load();
        // Goes over everything again every 30 seconds, in case a chunk changed after its first look
        if (++ticks % 600 == 0) scannedChunks.clear();
        if (ticks % 20 == 0) {
            recordMissed(client, "Jungle Temple", "temple", !scannedPlaces.contains("Jungle Temple"));
            recordMissed(client, "Fairy Grotto", "grotto", !nearGrotto(client.player.blockPosition(), 100));
        }

        // Nearest chunks first, stopping after 3 milliseconds so the game stays smooth
        long stop = System.nanoTime() + 3_000_000;
        int cx = client.player.chunkPosition().x();
        int cz = client.player.chunkPosition().z();
        int range = client.options.getEffectiveRenderDistance();
        for (int ring = 0; ring <= range; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = cx + dx;
                    int z = cz + dz;
                    long key = (long) x << 32 | z & 0xFFFFFFFFL;
                    if (scannedChunks.contains(key)) continue;
                    if (!(client.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) instanceof LevelChunk chunk)
                            || chunk.isEmpty()) continue;
                    scan(client, chunk, x, z);
                    scannedChunks.add(key);
                    if (System.nanoTime() > stop) return;
                }
            }
        }
    }

    // If you're standing somewhere scanning should have found and didn't, save the blocks
    // around you to a file, so the pattern can be corrected from the real thing
    private static void recordMissed(Minecraft client, String place, String shortName, boolean missed) {
        if (!missed || recorded.contains(place)) return;
        if (!force && Markers.sidebar().stream().noneMatch(line -> line.contains(place))) return;
        recorded.add(place);
        BlockPos at = client.player.blockPosition();
        StringBuilder out = new StringBuilder("player " + at.getX() + " " + at.getY() + " " + at.getZ() + "\n");
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = at.getX() - 64; x <= at.getX() + 64; x++) {
            for (int z = at.getZ() - 64; z <= at.getZ() + 64; z++) {
                for (int y = Math.max(30, at.getY() - 70); y <= Math.min(188, at.getY() + 20); y++) {
                    BlockState state = client.level.getBlockState(pos.set(x, y, z));
                    String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
                    if (state.isAir() || name.equals("stone")) continue;
                    out.append(x).append(' ').append(y).append(' ').append(z).append(' ').append(name).append('\n');
                }
            }
        }
        Path file = FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-" + shortName + "-blocks.txt.gz");
        Thread writer = new Thread(() -> {
            try (var stream = new GZIPOutputStream(Files.newOutputStream(file))) {
                stream.write(out.toString().getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                System.out.println("[BluesSkyblockClues] Couldn't save the temple blocks: " + e);
            }
        });
        writer.start();
        client.gui.hud.getChat().addClientSystemMessage(Component.literal(
                "[BluesSkyblockClues] The scanner missed this " + shortName + ". Saved its blocks to config/" + file.getFileName()));
    }

    private static boolean nearGrotto(BlockPos pos, int reach) {
        return grottos.stream().anyMatch(g -> Math.abs(g.getX() - pos.getX()) < reach
                && Math.abs(g.getZ() - pos.getZ()) < reach);
    }

    private static void scan(Minecraft client, LevelChunk chunk, int cx, int cz) {
        LevelChunkSection[] sections = chunk.getSections();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            int bottom = chunk.getSectionYFromSectionIndex(i) * 16;
            if (bottom > 188 || bottom + 15 < 30 || section.hasOnlyAir()
                    || !section.maybeHas(state -> byBase.containsKey(state.getBlock()))) continue;
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        List<Shape> candidates = byBase.get(section.getBlockState(x, y, z).getBlock());
                        if (candidates == null) continue;
                        BlockPos base = new BlockPos(cx * 16 + x, bottom + y, cz * 16 + z);
                        for (Shape shape : candidates) check(client, chunk, shape, base, pos);
                    }
                }
            }
        }
    }

    private static void check(Minecraft client, LevelChunk chunk, Shape shape, BlockPos base,
                              BlockPos.MutableBlockPos pos) {
        boolean grotto = shape.place().equals("Fairy Grotto");
        if (!grotto && scannedPlaces.contains(shape.place()) || !shape.where().test(base)) return;
        if (grotto && (nearGrotto(base, 80) || grottos.size() >= 12)) return;
        // The Crystal Nucleus has magenta glass of its own, and no structure is inside it
        if (base.getX() >= 463 && base.getX() <= 564 && base.getZ() >= 462 && base.getZ() <= 565
                && base.getY() >= 60) return;
        // A barrier stack is matched from its lowest barrier, so the waypoint doesn't land halfway up it
        if (shape.place().startsWith("Khazad")
                && shape.column().getFirst().matches(chunk.getBlockState(pos.set(base.getX(), base.getY() - 1, base.getZ())))) return;
        for (int i = 0; i < shape.column().size(); i++) {
            pos.set(base.getX(), base.getY() + i, base.getZ());
            if (!shape.column().get(i).matches(chunk.getBlockState(pos))) return;
        }
        BlockPos at = base.offset(shape.dx(), shape.dy(), shape.dz());
        String name = shape.place();
        scannedPlaces.add(name);
        if (grotto) {
            grottos.add(base);
            if (grottos.size() > 1) name += " " + grottos.size();
        }
        // Better than a spot marked from where you were standing
        Hollows.found.put(name, at);
        client.gui.hud.getChat().addClientSystemMessage(Component.literal("[BluesSkyblockClues] Found "
                + name + " at " + at.getX() + " " + at.getY() + " " + at.getZ()));
    }
}
