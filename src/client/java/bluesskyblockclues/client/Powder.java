// Tab list powder lines adapted from Skyblocker (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

// Counts the Mithril, Gemstone and Glacite powder you make
public class Powder {
    public static final String[] TYPES = {"Mithril", "Gemstone", "Glacite"};
    private static final Pattern LINE = Pattern.compile("^\\s*(Mithril|Gemstone|Glacite): ([\\d,]+)\\s*$");
    private static final Pattern CORPSE = Pattern.compile(" *(LAPIS|UMBER|TUNGSTEN|VANGUARD) CORPSE LOOT! *");

    private static class Track {
        Long total; // null until the tab list has shown it
        long gained;
        // The rate only counts powder that has a known amount of time behind it
        long timedGain;
        int activeTicks;
        int lastGain = -1;
    }

    private static final Track[] tracks = {new Track(), new Track(), new Track()};
    // The HOTM menu lists what you're holding, even with the tab list widget off
    private static final Pattern MENU_LINE = Pattern.compile("^\\s*(Mithril|Gemstone|Glacite) Powder: ([\\d,]+)\\s*$");
    private static boolean unsaved;
    private static final Map<String, Integer> corpses = new LinkedHashMap<>();
    private static int ticks;
    private static int ignoreUntil;
    private static Object level;
    private static final int LONGEST_GAP = 2400; // a longer break only counts as two minutes

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Powder::tick);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) onChat(ChatFormatting.stripFormatting(message.getString()));
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "powder"), (graphics, delta) -> {
            if (Settings.get().powder && !Hud.editing() && Minecraft.getInstance().player != null && (onMiningIsland() || !Settings.get().miningOnly.contains("powder"))) {
                draw(graphics);
            }
        });
    }

    public static boolean onMiningIsland() {
        String area = Stats.area();
        return area.equals("Dwarven Mines") || area.equals("Crystal Hollows") || area.equals("Mineshaft");
    }

    static final Activity activity = new Activity();

    public static void reset() {
        activity.reset();
        for (Track track : tracks) {
            track.gained = 0;
            track.timedGain = 0;
            track.activeTicks = 0;
            track.lastGain = -1;
        }
        corpses.clear();
    }

    // Whether each type is switched on
    public static boolean shown(int type) {
        Settings s = Settings.get();
        return type == 0 ? s.powderMithril : type == 1 ? s.powderGemstone : s.powderGlacite;
    }

    public static int goal(int type) {
        Settings s = Settings.get();
        return type == 0 ? s.goalMithril : type == 1 ? s.goalGemstone : s.goalGlacite;
    }

    // Powder of this type you're holding, or null before the tab list has shown it
    static Long total(int type) {
        Long total = tracks[type].total;
        return total != null ? total : Settings.get().powderHeld.get(TYPES[type]);
    }

    // How far along the goal you are: what you hold, plus what's already in your HOTM tree
    static long toward(int type, long held) {
        Settings s = Settings.get();
        return s.goalCountsSpent ? held + HotmPowder.spentTotal(type, s.hotmLevels) : held;
    }

    static void onChat(String text) {
        Matcher m = CORPSE.matcher(text);
        if (m.matches()) {
            String name = m.group(1);
            corpses.merge(name.charAt(0) + name.substring(1).toLowerCase(), 1, Integer::sum);
        }
    }

    // One line from the tab list
    static void read(String line) {
        Matcher m = LINE.matcher(line);
        if (!m.matches()) return;
        int type = m.group(1).equals("Mithril") ? 0 : m.group(1).equals("Gemstone") ? 1 : 2;
        long total = Long.parseLong(m.group(2).replace(",", ""));
        Track track = tracks[type];
        // Spending powder isn't a loss, and resetting your tree isn't a gain
        if (track.total != null && total > track.total && ticks >= ignoreUntil) {
            long more = total - track.total;
            track.gained += more;
            activity.gain();
            // The first gain only starts the clock
            if (track.lastGain >= 0) {
                track.timedGain += more;
                track.activeTicks += Math.min(ticks - track.lastGain, LONGEST_GAP);
            }
            track.lastGain = ticks;
        }
        track.total = total;
        remember(type, total);
    }

    private static void remember(int type, long total) {
        Long before = Settings.get().powderHeld.put(TYPES[type], total);
        if (before == null || before != total) unsaved = true;
    }

    // One lore line from an item in the HOTM menu
    static void readMenu(String line) {
        Matcher m = MENU_LINE.matcher(line);
        if (!m.matches()) return;
        int type = m.group(1).equals("Mithril") ? 0 : m.group(1).equals("Gemstone") ? 1 : 2;
        long total = Long.parseLong(m.group(2).replace(",", ""));
        // The tab list takes over again from here, without counting what was spent as made
        tracks[type].total = total;
        remember(type, total);
    }

    private static void tick(Minecraft client) {
        ticks++;
        // Totals can be wrong for a moment after changing lobbies
        if (client.level != level) {
            level = client.level;
            ignoreUntil = ticks + 100;
        }
        // Not on every change, powder moves all the time while mining
        if (unsaved && ticks % 600 == 0) {
            unsaved = false;
            Settings.save();
        }
        if (client.player == null || client.getConnection() == null || ticks % 10 != 0) return;
        var screen = client.gui.screen();
        if (screen != null && screen.getTitle().getString().contains("Heart of the Mountain")) {
            ignoreUntil = ticks + 100;
        }
        Cache.tab(client.getConnection()).forEach(Powder::read);
    }

    static List<String> corpseLines() {
        int all = corpses.values().stream().mapToInt(Integer::intValue).sum();
        List<String> lines = new ArrayList<>();
        String line = "Corpses opened: " + all;
        if (all > 0) {
            List<String> parts = new ArrayList<>();
            corpses.forEach((name, count) -> parts.add(count + " " + name));
            line += " (" + String.join(", ", parts) + ")";
        }
        lines.add(line);
        return lines;
    }

    static void draw(GuiGraphicsExtractor graphics) {
        Settings s = Settings.get();
        var font = Minecraft.getInstance().font;
        int x = Hud.x("powder", graphics.guiWidth());
        int y = Hud.y("powder", graphics.guiHeight());

        for (int type = 0; type < TYPES.length; type++) {
            if (!shown(type)) continue;
            Track track = tracks[type];
            long goal = goal(type);
            Long held = total(type);
            long have = held == null ? 0 : toward(type, held);
            boolean done = goal > 0 && held != null && have >= goal;
            int color = Colors.argb(done ? "powderDone" : "powder" + TYPES[type]);

            graphics.text(font, TYPES[type] + " powder: +" + String.format("%,d", track.gained), x, y, color, true);
            y += 10;

            String above = "";
            if (s.powderNumbers && held != null) {
                above = goal > 0 ? String.format("%,d / %,d", have, goal) : String.format("%,d", held);
            } else if (goal > 0 && held == null) {
                above = "Open /hotm to read your powder";
            }
            if (s.powderHourly) {
                String rate = track.activeTicks < 1200 ? "--/h"
                        : String.format("%,d/h", track.timedGain * 72000 / track.activeTicks);
                above += (above.isEmpty() ? "" : "  ") + rate;
            }
            if (!above.isEmpty()) {
                graphics.text(font, above, x, y, color, true);
                y += 10;
            }
            if (s.powderBar && goal > 0 && held != null) {
                graphics.fill(x, y, x + 122, y + 6, 0xC0000000);
                int width = (int) (120 * Math.min(1.0, (double) have / goal));
                graphics.fill(x + 1, y + 1, x + 1 + width, y + 5, color);
                y += 9;
            }
            if (type == 2 && s.powderCorpses) {
                for (String line : corpseLines()) {
                    graphics.text(font, line, x, y, color, true);
                    y += 10;
                }
            }
        }
        if (Activity.shown() && activity.started()) {
            graphics.text(font, activity.line(System.currentTimeMillis()), x, y, Colors.argb("powder" + TYPES[0]), true);
        }
    }
}
