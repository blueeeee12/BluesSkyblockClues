package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

// The Watcher's timer in the blood room, and the Mimic on floors 6 and 7
public class DungeonExtras {
    // The Watcher's greetings when the blood room opens (from Odin, BSD-3-Clause)
    private static final Pattern BLOOD_OPEN = Pattern.compile("^\\[BOSS] The Watcher: (Congratulations, you made it through the Entrance\\.|"
            + "Ah, you've finally arrived\\.|Ah, we meet again\\.\\.\\.|So you made it this far\\.\\.\\. interesting\\.|"
            + "You've managed to scratch and claw your way here, eh\\?|I'm starting to get tired of seeing you around here\\.\\.\\.|"
            + "Oh\\.\\. hello\\?|Things feel a little more roomy now, eh\\?|Ah, we meet again\\. As I foresaw\\.\\.\\.)$");
    private static final Pattern FLOOR = Pattern.compile("The Catacombs \\(([FM])(\\d)\\)");
    private static final long WATCHER_MOVES = 20_500;

    private static long bloodOpened;
    private static boolean mimicDead;
    private static final List<BlockPos> trapped = new ArrayList<>();
    private static int ticks;

    public static void init() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            bloodOpened = 0;
            mimicDead = false;
            trapped.clear();
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String text = ChatFormatting.stripFormatting(message.getString());
            if (BLOOD_OPEN.matcher(text).matches()) {
                bloodOpened = System.currentTimeMillis();
                if (Settings.get().bloodTimer) say("The Watcher moves in 20.5s.");
            }
            if (text.equals("Mimic Killed!") || text.endsWith(": Mimic Killed!") || text.endsWith(": Mimic dead!")) mimicDead = true;
        });
        ClientTickEvents.END_CLIENT_TICK.register(DungeonExtras::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            if (!Settings.get().trappedChests || mimicDead) return;
            for (BlockPos pos : trapped) Draw.box(new AABB(pos), Colors.argb("puzzleWrong"), true);
        });
    }

    private static void say(String text) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.sendSystemMessage(Component.literal("[BluesSkyblockClues] " + text).withStyle(ChatFormatting.RED));
    }

    static boolean mimicDead() {
        return mimicDead;
    }

    static int floor() {
        for (String line : Markers.sidebar()) {
            Matcher m = FLOOR.matcher(line);
            if (m.find()) return Integer.parseInt(m.group(2));
        }
        return 0;
    }

    private static void tick(Minecraft client) {
        if (client.player == null || client.level == null) return;
        Settings s = Settings.get();
        if (bloodOpened > 0 && s.bloodTimer) {
            long left = WATCHER_MOVES - (System.currentTimeMillis() - bloodOpened);
            if (left > 0 && left < 5000) {
                Alerts.show("blood", String.format("Watcher moves in %.1fs", left / 1000.0), Colors.rgb("alert"), 300);
            } else if (left <= 0 && left > -2500) {
                Alerts.show("blood", "KILL THE BLOOD MOBS!", Colors.rgb("alert"), 300);
            } else if (left <= -2500) {
                bloodOpened = 0;
            }
        }
        if (++ticks % 10 != 0 || !(s.mimicAlert || s.trappedChests) || mimicDead) return;
        int floor = floor();
        if (floor != 6 && floor != 7) {
            trapped.clear();
            return;
        }
        // The Mimic is a baby zombie; when one dies, it's dead
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity instanceof Zombie zombie && zombie.isBaby() && zombie.isDeadOrDying()) {
                mimicDead = true;
                trapped.clear();
                if (s.mimicAlert) Alerts.show("mimic", "MIMIC KILLED!", Colors.rgb("puzzle"), 2000);
                if (s.mimicParty) client.player.connection.sendCommand("pc Mimic Killed!");
                return;
            }
        }
        if (s.trappedChests && ticks % 20 == 0) {
            trapped.clear();
            BlockPos here = client.player.blockPosition();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = -24; x <= 24; x++) {
                for (int z = -24; z <= 24; z++) {
                    for (int y = -10; y <= 10; y++) {
                        pos.set(here.getX() + x, here.getY() + y, here.getZ() + z);
                        if (client.level.getBlockState(pos).is(Blocks.TRAPPED_CHEST)) trapped.add(pos.immutable());
                    }
                }
            }
        }
    }
}
