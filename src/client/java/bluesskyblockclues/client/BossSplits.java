package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;

// Phase splits for the floor 7 boss (Maxor, Storm, Goldor, Necron, and the Wither King in Master Mode) and for Kuudra,
// from the boss and NPC lines in chat. The current phase also switches the device and dragon helpers on
public class BossSplits {
    // The line that starts each phase
    private static final Map<String, String> F7 = Map.of(
            "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!", "Maxor",
            "[BOSS] Storm: Pathetic Maxor, just like expected.", "Storm",
            "[BOSS] Goldor: Who dares trespass into my domain?", "Terminals",
            "The Core entrance is opening!", "Goldor",
            "[BOSS] Necron: You went further than you should have.", "Necron",
            "[BOSS] Necron: All this, for nothing...", "Wither King");
    private static final Map<String, String> KUUDRA = Map.of(
            "[NPC] Elle: Okay adventurers, I will go and fish up Kuudra!", "Supplies",
            "[NPC] Elle: OMG! Great work collecting my supplies!", "Build",
            "[NPC] Elle: Phew! The Ballista is finally ready! It should be strong enough to tank Kuudra's blows now!", "Stun",
            "[NPC] Elle: POW! SURELY THAT'S IT! I don't think he has any more in him!", "Kill");

    private record Split(String name, long start) {}
    private static final List<Split> splits = new ArrayList<>();
    private static long end;
    private static String fight = "";

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) onChat(Hy.plain(message.getString()));
        });
    }

    static void onChat(String text) {
        long now = System.currentTimeMillis();
        String f7 = F7.get(text);
        String kuudra = KUUDRA.get(text);
        if (f7 != null || kuudra != null) {
            String kind = f7 != null ? "F7" : "Kuudra";
            if (!fight.equals(kind) || f7 != null && f7.equals("Maxor") || kuudra != null && kuudra.equals("Supplies")) {
                splits.clear();
                end = 0;
                fight = kind;
            }
            // The phase before this one is done: say how long it took
            if (!splits.isEmpty()) say(splits.getLast().name() + " took " + secs(now - splits.getLast().start()));
            splits.add(new Split(f7 != null ? f7 : kuudra, now));
            return;
        }
        if (!splits.isEmpty() && end == 0 && (text.contains("> EXTRA STATS <") || text.contains("KUUDRA DOWN!"))) {
            end = now;
            say(splits.getLast().name() + " took " + secs(now - splits.getLast().start()) + ". Total: " + secs(now - splits.getFirst().start()));
        }
        if (text.startsWith("[NPC] Mort: Here, I found this map")) {
            splits.clear();
            fight = "";
        }
    }

    private static String secs(long millis) {
        return millis >= 60_000 ? String.format("%d:%04.1f", millis / 60_000, millis % 60_000 / 1000.0) : String.format("%.1fs", millis / 1000.0);
    }

    // Splits go to your chat only (nothing is sent to anyone else)
    private static void say(String text) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null || !Settings.get().bossSplits) return;
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("[BluesSkyblockClues] " + (fight.equals("Kuudra") ? "Kuudra: " : "F7: ") + text)
                .withStyle(net.minecraft.ChatFormatting.GOLD));
    }

    // The phase you're in now, like "Terminals", or "" outside these fights
    static String phase() {
        return splits.isEmpty() || end != 0 ? "" : splits.getLast().name();
    }

    static List<String> lines() {
        long now = end != 0 ? end : System.currentTimeMillis();
        List<String> out = new ArrayList<>();
        out.add(fight.equals("Kuudra") ? "Kuudra splits" : "Boss splits");
        for (int i = 0; i < splits.size(); i++) {
            long until = i + 1 < splits.size() ? splits.get(i + 1).start() : now;
            out.add("  " + splits.get(i).name() + "  " + String.format("%.1fs", (until - splits.get(i).start()) / 1000.0));
        }
        out.add("  Total  " + String.format("%.1fs", (now - splits.getFirst().start()) / 1000.0));
        return out;
    }
}
