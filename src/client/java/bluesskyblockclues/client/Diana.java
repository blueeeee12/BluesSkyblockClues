// Adapted from Skyblocker's MythologicalRitual (https://github.com/SkyblockerMod/Skyblocker, LGPL-3.0)
package bluesskyblockclues.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Diana's Mythological Ritual: finds griffin burrows from their particles, draws the line the dug burrow's
// particles point along and the line from the spade's echo, and boxes where the two lines cross: the next burrow
public class Diana {
    private static final Pattern DUG = Pattern.compile("(You dug out a Griffin Burrow!|You finished the Griffin burrow chain!) \\((\\d+)/(\\d+)\\)");
    private static final Set<String> SPADES = Set.of("ANCESTRAL_SPADE", "ARCHAIC_SPADE", "DEIFIC_SPADE");

    private static final class Burrow {
        final BlockPos pos;
        int crit, enchant;
        // 0 dug and done, 1 the last dug one (its lines show), 2 found and waiting to be dug
        int state;
        int n;
        double sx, sz, sxx, sxz;
        Vec3 nextFrom, nextDir;
        Vec3[] echo = new Vec3[2];
        Vec3 echoFrom, echoDir;
        BlockPos guess;

        Burrow(BlockPos pos) { this.pos = pos; }
    }

    private static final Map<BlockPos, Burrow> burrows = new HashMap<>();
    private static Burrow previous;
    private static BlockPos lastDug;
    private static long lastEcho;

    public static void init() {
        reset();
        ClientPlayConnectionEvents.JOIN.register((h, s, c) -> reset());
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> draw());
        AttackBlockCallback.EVENT.register((p, l, h, pos, d) -> interact(pos));
        UseBlockCallback.EVENT.register((p, l, h, hit) -> interact(hit.getBlockPos()));
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (active() && SPADES.contains(Cache.data(player.getItemInHand(hand)).getStringOr("id", ""))) lastEcho = System.currentTimeMillis();
            return InteractionResult.PASS;
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay || !active() || !DUG.matcher(Hy.plain(message.getString())).matches()) return;
            previous.state = 0;
            if (lastDug == null || !burrows.containsKey(lastDug)) return;
            previous = burrows.get(lastDug);
            previous.state = 1;
        });
    }

    private static InteractionResult interact(BlockPos pos) {
        if (active() && burrows.containsKey(pos)) lastDug = pos;
        return InteractionResult.PASS;
    }

    private static void reset() {
        burrows.clear();
        lastDug = null;
        // A root burrow, so the echo works before anything has been dug
        previous = new Burrow(BlockPos.ZERO);
        previous.state = 1;
        burrows.put(BlockPos.ZERO, previous);
    }

    static boolean active() {
        return Settings.get().diana && Hy.onIsland("Hub");
    }

    public static void onParticle(ClientboundLevelParticlesPacket packet) {
        if (!active()) return;
        var type = packet.getParticle().getType();
        if (type == ParticleTypes.CRIT || type == ParticleTypes.ENCHANT) burrowParticle(packet, type == ParticleTypes.CRIT);
        else if (type == ParticleTypes.DUST) nextParticle(packet);
        else if (type == ParticleTypes.DRIPPING_LAVA && packet.getCount() == 2) echoParticle(packet);
    }

    private static void burrowParticle(ClientboundLevelParticlesPacket p, boolean crit) {
        var level = Minecraft.getInstance().level;
        BlockPos pos = BlockPos.containing(p.getX(), p.getY(), p.getZ()).below();
        if (level == null || !level.getBlockState(pos).is(Blocks.GRASS_BLOCK)) return;
        Burrow b = burrows.computeIfAbsent(pos, Burrow::new);
        if (crit) b.crit++;
        else b.enchant++;
        if (b.crit >= 5 && b.enchant >= 5 && b.state == 0) {
            b.state = 2;
            b.n = 0;
            b.sx = b.sz = b.sxx = b.sxz = 0;
        }
    }

    private static void nextParticle(ClientboundLevelParticlesPacket p) {
        var level = Minecraft.getInstance().level;
        BlockPos pos = BlockPos.containing(p.getX(), p.getY(), p.getZ());
        BlockPos at = level != null ? level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, pos) : pos.below(2);
        Burrow b = burrows.get(at);
        if (b == null) return;
        b.n++;
        b.sx += p.getX();
        b.sz += p.getZ();
        b.sxx += p.getX() * p.getX();
        b.sxz += p.getX() * p.getZ();
        double denom = b.n * b.sxx - b.sx * b.sx;
        if (b.n < 2 || Math.abs(denom) < 1e-9) return;
        double slope = (b.n * b.sxz - b.sx * b.sz) / denom;
        b.nextFrom = Vec3.atCenterOf(pos.above());
        b.nextDir = new Vec3(1, 0, slope).normalize();
        guess(b);
    }

    private static void echoParticle(ClientboundLevelParticlesPacket p) {
        if (System.currentTimeMillis() > lastEcho + 10_000) return;
        var level = Minecraft.getInstance().level;
        if (level != null && !level.getBlockState(BlockPos.containing(p.getX(), p.getY() - 0.25, p.getZ())).isAir()) return;
        Burrow b = previous;
        b.echo[0] = b.echo[1];
        b.echo[1] = new Vec3(p.getX(), p.getY(), p.getZ());
        if (b.echo[0] == null) return;
        Vec3 d = b.echo[1].subtract(b.echo[0]);
        if (d.horizontalDistanceSqr() < 1e-6) return;
        b.echoFrom = b.echo[0];
        b.echoDir = new Vec3(d.x, 0, d.z).normalize();
        guess(b);
    }

    // Where the burrow's own line and the echo line cross
    private static void guess(Burrow b) {
        if (b.nextDir == null || b.echoDir == null) return;
        double cross = b.nextDir.x * b.echoDir.z - b.nextDir.z * b.echoDir.x;
        if (Math.abs(cross) < 1e-4) return;
        double dx = b.echoFrom.x - b.nextFrom.x, dz = b.echoFrom.z - b.nextFrom.z;
        double t = (dx * b.echoDir.z - dz * b.echoDir.x) / cross;
        double x = b.nextFrom.x + t * b.nextDir.x, z = b.nextFrom.z + t * b.nextDir.z;
        var level = Minecraft.getInstance().level;
        int y = level != null ? level.getHeight(Heightmap.Types.WORLD_SURFACE, (int) Math.floor(x), (int) Math.floor(z)) - 1 : 70;
        b.guess = BlockPos.containing(x, y < 40 ? 70 : y, z);
    }

    static BlockPos guessForTest(Vec3 nextFrom, Vec3 nextDir, Vec3 echoFrom, Vec3 echoDir) {
        Burrow b = new Burrow(BlockPos.ZERO);
        b.nextFrom = nextFrom; b.nextDir = nextDir; b.echoFrom = echoFrom; b.echoDir = echoDir;
        guess(b);
        return b.guess;
    }

    private static void draw() {
        if (!active()) return;
        int orange = 0xFFFFAA00, red = 0xFFFF5555;
        for (Burrow b : burrows.values()) {
            if (b.state == 2) {
                Draw.box(new AABB(b.pos), orange, true);
                Markers.mark(b.pos.above(), "Burrow", orange, false);
            }
            if (b.state == 0) continue;
            if (b.nextDir != null) Gizmos.line(b.nextFrom.subtract(b.nextDir.scale(80)), b.nextFrom.add(b.nextDir.scale(80)), orange, 3f).setAlwaysOnTop();
            if (b.echoDir != null) Gizmos.line(b.echoFrom.subtract(b.echoDir.scale(80)), b.echoFrom.add(b.echoDir.scale(80)), orange, 3f).setAlwaysOnTop();
            if (b.guess != null && b.state == 1) {
                Draw.box(new AABB(b.guess), red, true);
                Draw.beam(b.guess.getX() + 0.5, b.guess.getY() + 1, b.guess.getZ() + 0.5, 0x80FF5555, true);
                Markers.mark(b.guess.above(), "Next burrow", red, false);
            }
        }
    }
}
