package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;

// The dungeon score as it stands, worked out the way Skytils and SkyHanni do from the tab list and sidebar,
// plus each teammate's deaths and the class level of people who join from Party Finder
public class DungeonScore {
    private static final Pattern SECRETS = Pattern.compile("Secrets Found: ([\\d.]+)%");
    private static final Pattern CRYPTS = Pattern.compile("Crypts: (\\d+)");
    private static final Pattern PUZZLES = Pattern.compile("Puzzles: \\((\\d+)\\)");
    private static final Pattern PUZZLE = Pattern.compile("^[A-Za-z ]+: \\[([^\\]]+)\\]");
    private static final Pattern CLEARED = Pattern.compile("Cleared: (\\d+)%");
    private static final Pattern TIME = Pattern.compile("Time Elapsed: (?:(\\d+)h )?(?:(\\d+)m )?(\\d+)s");
    private static final Pattern FLOOR = Pattern.compile("The Catacombs \\(([FME])(\\d?)\\)");
    private static final Pattern DEATH = Pattern.compile("^\\u2620 (\\w+|You) (?:were|was) .+");
    private static final Pattern PF = Pattern.compile("^Party Finder > (\\w+) joined the dungeon group! \\((\\w+) Level (\\d+)\\)$");

    private static final Map<String, Integer> deaths = new LinkedHashMap<>();
    private static boolean announced;
    static int score;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String text = Hy.plain(message.getString());
            Matcher d = DEATH.matcher(text);
            if (d.matches() && DungeonDoors.inDungeon()) {
                String who = d.group(1).equals("You") ? Minecraft.getInstance().player.getName().getString() : d.group(1);
                deaths.merge(who, 1, Integer::sum);
            }
            if (text.startsWith("[NPC] Mort: Here, I found this map")) {
                deaths.clear();
                announced = false;
            }
            Matcher pf = PF.matcher(text);
            if (pf.matches() && Settings.get().partyFinderStats) partyFinder(pf.group(1), pf.group(2), pf.group(3));
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "score"), (g, delta) -> {
            if (!Settings.get().dungeonScore || Hud.editing() || !DungeonDoors.inDungeon()) return;
            List<String> lines = lines();
            if (!lines.isEmpty()) Hud.draw(g, "score", lines);
        });
    }

    private static void partyFinder(String name, String cls, String level) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        String link = "https://sky.shiiyu.moe/stats/" + name;
        Component msg = Component.literal("[BluesSkyblockClues] " + name + ": " + cls + " " + level + " ").withStyle(ChatFormatting.AQUA)
                .append(Component.literal("[View stats]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withUnderlined(true)
                        .withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(link)))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Opens SkyCrypt for " + name)))));
        player.sendSystemMessage(msg);
    }

    // Floor 1 to 7 and Entrance need this share of secrets for full exploration; Master Mode needs all of them
    private static double needed(String mode, int floor) {
        if (mode.equals("M")) return 1.0;
        if (mode.equals("E")) return 0.3;
        return switch (floor) { case 1 -> 0.3; case 2 -> 0.4; case 3 -> 0.5; case 4 -> 0.6; case 5 -> 0.7; case 6 -> 0.85; default -> 1.0; };
    }

    private static int timeLimit(String mode, int floor) {
        if (mode.equals("M")) return floor <= 5 ? 480 : floor == 6 ? 600 : 720;
        return floor <= 5 ? 600 : floor == 6 ? 720 : 840;
    }

    static List<String> lines() {
        var mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return List.of();
        double secrets = -1;
        int crypts = 0, puzzles = 0, puzzlesDone = 0;
        for (String line : Cache.tab(mc.getConnection())) {
            Matcher m = SECRETS.matcher(line);
            if (m.find()) secrets = Double.parseDouble(m.group(1)) / 100;
            m = CRYPTS.matcher(line);
            if (m.find()) crypts = Integer.parseInt(m.group(1));
            m = PUZZLES.matcher(line);
            if (m.find()) puzzles = Integer.parseInt(m.group(1));
            m = PUZZLE.matcher(line.strip());
            if (m.find() && m.group(1).contains("\u2714")) puzzlesDone++;
        }
        int cleared = 0, seconds = 0, floor = 0;
        String mode = "F";
        for (String line : Markers.sidebar()) {
            Matcher m = CLEARED.matcher(line);
            if (m.find()) cleared = Integer.parseInt(m.group(1));
            m = TIME.matcher(line);
            if (m.find()) seconds = (m.group(1) == null ? 0 : Integer.parseInt(m.group(1)) * 3600)
                    + (m.group(2) == null ? 0 : Integer.parseInt(m.group(2)) * 60) + Integer.parseInt(m.group(3));
            m = FLOOR.matcher(line);
            if (m.find()) {
                mode = m.group(1);
                floor = m.group(2).isEmpty() ? 0 : Integer.parseInt(m.group(2));
            }
        }
        if (secrets < 0) return List.of();
        int totalDeaths = deaths.values().stream().mapToInt(Integer::intValue).sum();
        int skill = Math.clamp(20 + (int) (80 * cleared / 100.0) - 10 * (puzzles - puzzlesDone) - 2 * totalDeaths, 20, 100);
        int explore = (int) (60 * cleared / 100.0) + (int) (40 * Math.min(1, secrets / needed(mode, floor)));
        int over = seconds - timeLimit(mode, floor);
        int speed = over <= 0 ? 100 : Math.max(0, 100 - over / 6);
        int bonus = Math.min(5, crypts) + (DungeonExtras.mimicDead() ? 2 : 0) + (Settings.get().scorePaul ? 10 : 0);
        score = skill + explore + speed + bonus;
        String grade = score >= 300 ? "S+" : score >= 270 ? "S" : score >= 230 ? "A" : score >= 160 ? "B" : "C";
        if (score >= 300 && !announced && Settings.get().scoreAlert) {
            announced = true;
            Alerts.show("score", "300 SCORE!", 0x55FF55, 2500);
        }
        List<String> out = new ArrayList<>();
        out.add("Score: " + score + " (" + grade + ")");
        out.add("  Skill " + skill + "  Explore " + explore + "  Speed " + speed + "  Bonus " + bonus);
        out.add("  Crypts " + crypts + "/5  Secrets " + Math.round(secrets * 100) + "%/" + Math.round(needed(mode, floor) * 100) + "%");
        if (!deaths.isEmpty()) {
            StringBuilder b = new StringBuilder("  Deaths:");
            deaths.forEach((who, n) -> b.append(' ').append(who).append(' ').append(n));
            out.add(b.toString());
        }
        return out;
    }

    static void deathForTest(String text) {
        Matcher d = DEATH.matcher(text);
        if (d.matches()) deaths.merge(d.group(1), 1, Integer::sum);
    }
}
