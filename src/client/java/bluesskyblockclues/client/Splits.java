// Chat messages for a Crystal Nucleus run, as matched by SkyHanni (LGPL)
// https://github.com/hannibal002/SkyHanni
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

// Times a Crystal Nucleus run, with a split for each crystal found and placed
public class Splits {
    private static final Pattern CRYSTAL = Pattern.compile("(Jade|Amber|Amethyst|Sapphire|Topaz) Crystal");
    private static final Pattern PLACED = Pattern.compile("✦ You placed the (\\w+) Crystal!");
    static final String[] STARTS = {"Last run ends", "First crystal"};
    static final String[] ENDS = {"Loot claimed", "Last crystal placed"};

    // 0 while no run is being timed
    private static long start;
    // Split name to time into the run, in the order they happened
    private static final Map<String, Long> current = new LinkedHashMap<>();
    private static final Map<String, Long> last = new LinkedHashMap<>();
    private static long lastTotal;
    private static long lastDifference;
    private static boolean lastHadBest;
    private static int placed;
    // How long the line after "CRYSTAL FOUND" has to name the crystal
    private static long namingUntil;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) read(message.getString());
        });
        // Still counts when another mod hides the message
        ClientReceiveMessageEvents.GAME_CANCELED.register((message, overlay) -> {
            if (!overlay) read(message.getString());
        });
        ClientTickEvents.END_CLIENT_TICK.register(Splits::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "splits"), (graphics, delta) -> {
            if (!Settings.get().splits || !inHollows() || Hud.editing()) return;
            List<String> lines = lines();
            if (!lines.isEmpty()) Hud.draw(graphics, "splits", lines);
        });
    }

    private static boolean inHollows() {
        return Stats.area().equals("Crystal Hollows");
    }

    private static void tick(Minecraft client) {
        if (start == 0 && last.isEmpty() && Settings.get().splitStart == 0
                && client.player != null && inHollows()) begin();
    }

    private static void begin() {
        start = System.currentTimeMillis();
        current.clear();
        placed = 0;
    }

    // Also the hotkey: starts the clock again from zero
    static void restart() {
        last.clear();
        begin();
    }

    private static void read(String message) {
        for (String line : ChatFormatting.stripFormatting(message).split("\n")) onChat(line.trim());
    }

    static void onChat(String text) {
        if (!Settings.get().splits) return;
        long now = System.currentTimeMillis();
        if (text.startsWith("✦ CRYSTAL FOUND")) {
            namingUntil = now + 2000;
            return;
        }
        Matcher found = CRYSTAL.matcher(text);
        if (now < namingUntil && found.matches()) {
            namingUntil = 0;
            if (start == 0) begin();
            current.putIfAbsent(found.group(1) + " found", now - start);
            return;
        }
        Matcher put = PLACED.matcher(text);
        if (put.matches()) {
            if (start == 0) begin();
            if (current.putIfAbsent(put.group(1) + " placed", now - start) == null) placed++;
            if (placed == 5 && Settings.get().splitEnd == 1) finish(now);
            return;
        }
        if (text.startsWith("CRYSTAL NUCLEUS LOOT BUNDLE")) {
            if (start != 0 && Settings.get().splitEnd == 0) finish(now);
            // The next run starts the moment this one is claimed
            if (Settings.get().splitStart == 0) begin();
        }
    }

    private static void finish(long now) {
        Settings s = Settings.get();
        lastTotal = now - start;
        last.clear();
        last.putAll(current);
        // Only whole runs count, so joining halfway can't set a record
        boolean whole = placed == 5;
        lastHadBest = whole && s.splitBest > 0;
        lastDifference = lastTotal - s.splitBest;
        if (whole && (s.splitBest == 0 || lastTotal < s.splitBest)) {
            s.splitBest = lastTotal;
            s.splitBestTimes = new LinkedHashMap<>(current);
            Settings.save();
        }
        var player = Minecraft.getInstance().player;
        if (player != null) {
            Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.literal(
                    "[BluesSkyblockClues] Nucleus run: " + time(lastTotal)
                            + (lastHadBest ? " (" + difference(lastDifference) + " vs best)" : "")));
        }
        start = 0;
        current.clear();
        placed = 0;
    }

    static List<String> lines() {
        Settings s = Settings.get();
        List<String> lines = new ArrayList<>();
        boolean running = start != 0;
        if (running) lines.add("Nucleus run " + time(System.currentTimeMillis() - start));
        else if (!last.isEmpty()) lines.add("Last run " + time(lastTotal)
                + (lastHadBest ? "  " + difference(lastDifference) : ""));
        // A run that hasn't reached its first split shows the last one instead
        boolean old = !running || current.isEmpty();
        if (running && old && !last.isEmpty()) {
            lines.add("Last run " + time(lastTotal) + (lastHadBest ? "  " + difference(lastDifference) : ""));
        }
        if (s.splitList) {
            Map<String, Long> shown = old ? last : current;
            // One line for each crystal: when it was found, then when it was placed
            Set<String> crystals = new LinkedHashSet<>();
            shown.keySet().forEach(name -> crystals.add(name.substring(0, name.indexOf(' '))));
            for (String crystal : crystals) {
                Long found = shown.get(crystal + " found");
                Long placed = shown.get(crystal + " placed");
                String key = crystal + (placed != null ? " placed" : " found");
                Long best = s.splitBestTimes.get(key);
                lines.add("  " + crystal + "  " + (found == null ? "-" : time(found))
                        + " / " + (placed == null ? "-" : time(placed))
                        + (best == null || best.equals(shown.get(key)) ? "" : "  " + difference(shown.get(key) - best)));
            }
        }
        if (s.splitBest > 0 && !lines.isEmpty()) lines.add("Best " + time(s.splitBest));
        return lines;
    }

    static String time(long millis) {
        return String.format("%d:%04.1f", millis / 60000, millis % 60000 / 100 / 10.0);
    }

    private static String difference(long millis) {
        return String.format("%+.1fs", millis / 1000.0);
    }

    static void resetBest() {
        Settings.get().splitBest = 0;
        Settings.get().splitBestTimes.clear();
        Settings.save();
    }
}
