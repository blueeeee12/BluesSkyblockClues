// King rotation and visit detection adapted from SkyHanni (LGPL-2.1)
// https://github.com/hannibal002/SkyHanni
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;

// Keeps track of which of the seven Dwarven Kings you still need to talk to
public class KingTracker {
    private static final String[] KINGS = {"Brammor", "Emkam", "Redros", "Erren", "Thormyr", "Emmor", "Grandan"};
    private static final long EPOCH = 1559829300000L; // the first SkyBlock day
    private static final long DAY = 20 * 60 * 1000L;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(KingTracker::tick);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && ChatFormatting.stripFormatting(message.getString()).equals("You have received a King Talisman!")) {
                for (String king : KINGS) visit(king);
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "king"), (graphics, delta) -> {
            Settings s = Settings.get();
            if (s.kingTracker && !Hud.editing() && Minecraft.getInstance().player != null
                    && (Stats.area().equals("Dwarven Mines") || s.kingEverywhere && !Stats.area().isEmpty())) {
                Hud.draw(graphics, "king", Cache.lines("king", () -> lines(System.currentTimeMillis())));
            }
        });
    }

    // Kings change every SkyBlock day
    static int kingAt(long time) {
        long day = (time - EPOCH) / DAY;
        int dayOfMonth = (int) (day % 31) + 1;
        return (dayOfMonth + 5) % KINGS.length;
    }

    static String current() {
        return KINGS[kingAt(System.currentTimeMillis())];
    }

    static void visit(String king) {
        if (!Settings.get().kingsVisited.contains(king)) {
            Settings.get().kingsVisited.add(king);
            Settings.save();
        }
    }

    public static void markCurrent() {
        visit(current());
    }

    public static void reset() {
        Settings.get().kingsVisited.clear();
        Settings.save();
    }

    // Milliseconds until a king next takes the throne
    private static long until(int king, long now) {
        long start = now - (now - EPOCH) % DAY;
        for (int days = 1; days <= 45; days++) {
            if (kingAt(start + days * DAY) == king) return start + days * DAY - now;
        }
        return 0;
    }

    private static String time(long millis) {
        long minutes = millis / 60_000;
        if (minutes >= 60) return minutes / 60 + "h " + minutes % 60 + "m";
        return minutes > 0 ? minutes + "m" : millis / 1000 + "s";
    }

    static List<String> lines(long now) {
        List<String> visited = Settings.get().kingsVisited;
        List<String> lines = new ArrayList<>();
        int have = 0;
        for (String king : KINGS) if (visited.contains(king)) have++;
        if (have == KINGS.length) {
            lines.add("King Talisman: all 7 kings visited");
            return lines;
        }
        lines.add("King Talisman: " + have + "/7 kings");

        int now_ = kingAt(now);
        long left = DAY - (now - EPOCH) % DAY;
        lines.add("Now: King " + KINGS[now_]
                + (visited.contains(KINGS[now_]) ? " (visited)" : " (go talk!)") + ", " + time(left) + " left");

        int next = -1;
        long wait = Long.MAX_VALUE;
        for (int i = 0; i < KINGS.length; i++) {
            if (i != now_ && !visited.contains(KINGS[i]) && until(i, now) < wait) {
                next = i;
                wait = until(i, now);
            }
        }
        if (next >= 0) lines.add("Next needed: King " + KINGS[next] + " in " + time(wait));
        return lines;
    }

    // Opening the king's commissions in the Royal Palace counts as talking to him
    private static void tick(Minecraft client) {
        if (client.player == null || !Settings.get().kingTracker || !Stats.area().equals("Dwarven Mines")) return;
        if (client.gui.screen() instanceof AbstractContainerScreen<?> screen
                && ChatFormatting.stripFormatting(screen.getTitle().getString()).equals("Commissions")
                && client.player.position().distanceToSqr(129.6, 196.5, 194.1) < 100) {
            visit(current());
        }
    }
}
