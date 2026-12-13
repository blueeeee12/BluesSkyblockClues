// Wishing Compass solving adapted from Skyblocker (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package blueminingclues.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Two Wishing Compass trails, taken from two places, cross at the thing it's pointing to
public class CompassSolver {
    // How many particles make a reading, and the fewest that will do if the trail stops early
    private static final int ENOUGH = 25;
    private static final int FEWEST = 8;

    private static Vec3 firstStart;
    private static Vec3 firstWay;
    // The reading being taken: where from, the directions added up, and the last particle
    private static Vec3 start;
    private static Vec3 sum;
    private static Vec3 lastParticle;
    private static int count;
    private static long heard;
    private static long used;
    private static Object level;
    // Lets the launch test run outside the Crystal Hollows
    static boolean force;

    public static void init() {
        UseItemCallback.EVENT.register((player, world, hand) ->
                world.isClientSide() ? use(player, hand) : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, world, hand, hit) ->
                world.isClientSide() ? use(player, hand) : InteractionResult.PASS);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && ChatFormatting.stripFormatting(message.getString())
                    .equals("The Wishing Compass can't seem to locate anything!")) reset();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != level) {
                level = client.level;
                reset();
            }
            // The trail has stopped short of a full reading
            if (start != null && System.currentTimeMillis() - heard > 800) finishReading();
        });
    }

    private static boolean active() {
        return Settings.get().compassSolver && (force || Stats.area().equals("Crystal Hollows"));
    }

    private static void reset() {
        firstStart = null;
        firstWay = null;
        start = null;
    }

    private static InteractionResult use(Player player, InteractionHand hand) {
        if (!active() || !player.getItemInHand(hand).getHoverName().getString().contains("Wishing Compass")) {
            return InteractionResult.PASS;
        }
        long now = System.currentTimeMillis();
        // Clicking a block reports the same click twice
        if (now - used < 250) return InteractionResult.PASS;
        return begin(player.position().add(0, 1.62, 0)) ? InteractionResult.PASS : InteractionResult.FAIL;
    }

    // False if using the compass now would waste it
    static boolean begin(Vec3 from) {
        if (start != null) {
            say("Still reading the last trail, give it a second.");
            return false;
        }
        if (!force && zone(from) == 0) {
            say("Leave the Crystal Nucleus before using the compass.");
            return false;
        }
        if (firstStart != null) {
            if (firstStart.closerThan(from, 8)) {
                say("Move at least 8 blocks from the first spot, then use it again.");
                return false;
            }
            if (!force && zone(from) != zone(firstStart)) {
                say("You changed area, so this counts as the first reading again.");
                firstStart = null;
            }
        }
        used = System.currentTimeMillis();
        heard = used;
        start = from;
        sum = Vec3.ZERO;
        lastParticle = from;
        count = 0;
        return true;
    }

    // Called for every green particle the server sends
    public static void particle(double x, double y, double z) {
        if (start == null) return;
        Vec3 at = new Vec3(x, y, z);
        // Only the ones that continue the trail
        if (at.distanceTo(lastParticle) > 0.9) return;
        lastParticle = at;
        heard = System.currentTimeMillis();
        sum = sum.add(at.subtract(start).normalize());
        if (++count >= ENOUGH) finishReading();
    }

    private static void finishReading() {
        Vec3 from = start;
        start = null;
        if (count < FEWEST) {
            say("Couldn't see the trail. Use the compass again.");
            return;
        }
        Vec3 way = sum.normalize();
        if (firstStart == null) {
            firstStart = from;
            firstWay = way;
            say("First reading taken. Move at least 8 blocks to the side and use it again.");
            return;
        }
        Vec3 target = cross(firstStart, firstWay, from, way);
        int area = zone(firstStart);
        firstStart = null;
        if (target == null) {
            say("The two trails don't meet. Try two spots further apart.");
            return;
        }
        String name = guess(area);
        // The compass points at the temple's crystal, and the door is some way off
        if (name.equals("Jungle Temple")) target = target.add(-57, 36, -21);
        BlockPos pos = BlockPos.containing(target);
        String label = "Compass: " + name;
        Hollows.found.put(label, pos);
        say(name + " should be at " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + ".");
    }

    // The point halfway between the closest points of two lines of sight, or null if they miss
    static Vec3 cross(Vec3 p1, Vec3 d1, Vec3 p2, Vec3 d2) {
        Vec3 between = p1.subtract(p2);
        double b = d1.dot(d2);
        double d = d1.dot(between);
        double e = d2.dot(between);
        double spread = 1 - b * b;
        if (spread < 1e-6) return null;
        double t = (b * e - d) / spread;
        double u = (e - b * d) / spread;
        // Behind where you stood means the trails point apart
        if (t < 0 || u < 0) return null;
        Vec3 one = p1.add(d1.scale(t));
        Vec3 two = p2.add(d2.scale(u));
        return one.distanceTo(two) > 8 ? null : one.add(two).scale(0.5);
    }

    // 0 nucleus, 1 jungle, 2 mithril deposits, 3 goblin holdout, 4 precursor remnants, 5 magma fields
    static int zone(Vec3 at) {
        if (at.y < 64) return 5;
        if (at.x >= 462 && at.x <= 564 && at.z >= 461 && at.z <= 565) return 0;
        if (at.z < 513) return at.x < 513 ? 1 : 2;
        return at.x < 513 ? 3 : 4;
    }

    // What the compass points at depends on the area and what you're carrying
    private static String guess(int area) {
        var client = Minecraft.getInstance();
        List<String> tab = new ArrayList<>();
        if (client.getConnection() != null) {
            for (var entry : client.getConnection().getListedOnlinePlayers()) {
                if (entry.getTabListDisplayName() != null) {
                    tab.add(ChatFormatting.stripFormatting(entry.getTabListDisplayName().getString()).strip());
                }
            }
        }
        String[] crystals = {"", "Amethyst", "Jade", "Amber", "Sapphire", "Topaz"};
        // You already have this area's crystal, so it could be anything
        if (area > 0 && tab.stream().anyMatch(line -> line.startsWith(crystals[area] + ":")
                && !line.contains("Not Found"))) return "Target";
        return switch (area) {
            case 1 -> hasItem("Jungle Key") ? "Jungle Temple" : "Odawa";
            case 2 -> "Mines of Divan";
            case 3 -> tab.stream().anyMatch(line -> line.startsWith("King's Scent")) ? "Goblin Queen's Den" : "King Yolkar";
            case 4 -> "Lost Precursor City";
            case 5 -> "Khazad-dûm";
            default -> "Target";
        };
    }

    private static boolean hasItem(String name) {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getHoverName().getString().contains(name)) return true;
        }
        return false;
    }

    private static void say(String text) {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(
                    Component.literal("[blueminingclues] " + text));
        }
    }
}
