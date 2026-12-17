package bluesskyblockclues.client;

import java.util.List;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

// Times how long a slayer boss takes to appear and to kill, from the chat messages Hypixel sends
public class Slayer {
    private static long questAt;
    private static long bossAt;
    private static long lastSpawn = -1;
    private static long lastKill = -1;
    private static long bestSpawn = -1;
    private static long bestKill = -1;
    private static long totalSpawn;
    private static long totalKill;
    private static int spawns;
    private static int kills;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && Settings.get().slayer) {
                onMessage(ChatFormatting.stripFormatting(message.getString()), System.currentTimeMillis());
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "slayer"), (graphics, delta) -> {
            if (!Settings.get().slayer || Hud.editing() || Minecraft.getInstance().player == null) return;
            List<String> lines = lines(System.currentTimeMillis());
            if (!lines.isEmpty()) Hud.draw(graphics, "slayer", lines);
        });
    }

    static String time(long millis) {
        long tenths = millis / 100;
        return tenths >= 600 ? String.format("%d:%02d", tenths / 600, tenths / 10 % 60)
                : String.format("%d.%ds", tenths / 10, tenths % 10);
    }

    // Returns true if the message was one of the slayer ones
    static boolean onMessage(String text, long now) {
        String line = text.strip();
        if (line.equalsIgnoreCase("SLAYER QUEST STARTED!")) {
            questAt = now;
            bossAt = 0;
            return true;
        }
        if (line.equalsIgnoreCase("SLAY THE BOSS!")) {
            bossAt = now;
            lastSpawn = questAt == 0 ? -1 : now - questAt;
            if (lastSpawn >= 0) {
                spawns++;
                totalSpawn += lastSpawn;
                bestSpawn = bestSpawn < 0 ? lastSpawn : Math.min(bestSpawn, lastSpawn);
            }
            return true;
        }
        if (line.equalsIgnoreCase("NICE! SLAYER BOSS SLAIN!")) {
            if (bossAt == 0) return true;
            lastKill = now - bossAt;
            bossAt = 0;
            questAt = 0;
            kills++;
            totalKill += lastKill;
            bestKill = bestKill < 0 ? lastKill : Math.min(bestKill, lastKill);
            var player = Minecraft.getInstance().player;
            if (player != null && Settings.get().slayerChat) {
                String spawn = lastSpawn >= 0 ? "spawn " + time(lastSpawn) + ", " : "";
                String total = lastSpawn >= 0 ? ", total " + time(lastSpawn + lastKill) : "";
                player.sendSystemMessage(Component.literal("[BluesSkyblockClues] Slayer splits: " + spawn + "kill " + time(lastKill)
                        + total + (lastKill == bestKill ? " (best kill!)" : "")).withStyle(ChatFormatting.GOLD));
            }
            return true;
        }
        if (line.equalsIgnoreCase("SLAYER QUEST COMPLETE!") || line.equalsIgnoreCase("SLAYER QUEST FAILED!")) {
            questAt = 0;
            bossAt = 0;
            return true;
        }
        return false;
    }

    // Two splits: spawning the boss, then killing it
    static List<String> lines(long now) {
        if (bossAt != 0) {
            return List.of("Spawning: " + (lastSpawn >= 0 ? time(lastSpawn) : "?"), "Killing: " + time(now - bossAt));
        }
        if (questAt != 0) return List.of("Spawning: " + time(now - questAt), "Killing: -");
        if (kills == 0) return List.of();
        return List.of("Last: spawn " + (lastSpawn >= 0 ? time(lastSpawn) : "?") + ", kill " + time(lastKill),
                "Best: spawn " + (bestSpawn >= 0 ? time(bestSpawn) : "?") + ", kill " + time(bestKill),
                "Average: spawn " + (spawns > 0 ? time(totalSpawn / spawns) : "?") + ", kill " + time(totalKill / kills)
                        + " (" + kills + ")");
    }

    static void reset() {
        kills = 0;
        totalKill = 0;
        bestKill = -1;
        lastKill = -1;
        lastSpawn = -1;
        bestSpawn = -1;
        totalSpawn = 0;
        spawns = 0;
    }
}
