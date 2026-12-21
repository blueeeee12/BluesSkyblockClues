// Tab list and ping reading adapted from Skyblocker (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PingDebugMonitor;
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.debugchart.LocalSampleLogger;

public class Stats {
    // Every stat the tab list's Stats widget can show (pick yours with /tablist)
    static final String[] KNOWN = {"Health", "Defense", "Strength", "Speed", "Crit Chance", "Crit Damage",
            "Intelligence", "Attack Speed", "Ferocity", "Ability Damage", "True Defense", "Health Regen", "Vitality",
            "Mending", "Magic Find", "Pet Luck", "Combat Wisdom", "Mining Speed", "Mining Fortune", "Mining Spread",
            "Gemstone Spread", "Ore Fortune", "Block Fortune", "Dwarven Metal Fortune", "Gemstone Fortune", "Pristine",
            "Mining Wisdom", "Cold Resistance", "Heat Resistance", "Breaking Power", "Farming Fortune", "Farming Wisdom",
            "Bonus Pest Chance", "Foraging Fortune", "Foraging Wisdom", "Sweep", "Hunter Fortune", "Fishing Speed",
            "Sea Creature Chance", "Double Hook Chance", "Treasure Chance", "Trophy Fish Chance", "Fishing Wisdom",
            "Alchemy Wisdom", "Enchanting Wisdom", "Social Wisdom", "Rift Time", "Mana Regen"};
    private static final Pattern STAT = Pattern.compile("^\\s*(" + String.join("|", KNOWN)
            + "):\\D*?([\\d,]+(?:\\.\\d+)?)");

    private static final Map<String, Double> values = new LinkedHashMap<>();
    private static final Pattern AREA = Pattern.compile("^\\s*(?:Area|Dungeon): (.+?)\\s*$");
    private static final Pattern SERVER = Pattern.compile("^\\s*Server: (\\w+)\\s*$");
    private static String server = "";
    private static String area = "";
    private static long ping = -1;
    private static int ticks = 0;
    private static long lastServerTime = -1;
    private static long lastRealTime = 0;
    private static double tps = 20;
    private static boolean hasTps = false;

    public static void onServerTime(long serverTime) {
        long now = System.currentTimeMillis();
        long passed = serverTime - lastServerTime;
        // Ignore the jump from changing servers
        if (lastServerTime >= 0 && passed > 0 && passed <= 100 && now > lastRealTime) {
            double measured = Math.min(20, passed * 1000.0 / (now - lastRealTime));
            tps = hasTps ? tps * 0.7 + measured * 0.3 : measured;
            hasTps = true;
        }
        lastServerTime = serverTime;
        lastRealTime = now;
    }

    public static double tps() {
        return Math.max(5, tps);
    }

    // The stats the tab list shows right now, for the menu
    static List<String> names() {
        return new ArrayList<>(values.keySet());
    }

    public static void init() {
        // The stats overlay used to show only on mining islands; now each island has its own picks
        Settings settings = Settings.get();
        if (!settings.statsPerIsland) {
            settings.statsPerIsland = true;
            settings.miningOnly.remove("stats");
            Settings.save();
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientPacketListener connection = client.getConnection();
            if (client.player == null || connection == null) return;
            ticks++;
            if (ticks % 10 == 0) readTabList(connection);
            if (Settings.get().pingDisplay) {
                if (ticks % 40 == 0) connection.send(new ServerboundPingRequestPacket(Util.getMillis()));
                ping = readPing(connection);
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "stats"),
                (graphics, delta) -> draw(graphics));
    }

    // The island you are on, from the tab list
    // Your Sweep from the Stats widget, or -1 when it isn't shown there
    static double sweep() {
        return values.getOrDefault("Sweep", -1.0);
    }

    public static String area() {
        return area;
    }

    // The islands where mining features belong
    public static boolean miningIsland() {
        return switch (area) {
            case "Dwarven Mines", "Crystal Hollows", "Mineshaft", "Glacite Mineshafts", "Gold Mine", "Deep Caverns" -> true;
            default -> false;
        };
    }

    // The lobby's name, like mini123AB
    public static String server() {
        return server;
    }

    // Returns 0 if the stat isn't in the tab list
    public static double get(String name) {
        return values.getOrDefault(name, 0.0);
    }

    public static boolean has(String name) {
        return values.containsKey(name);
    }

    private static void readTabList(ClientPacketListener connection) {
        values.clear();
        area = "";
        server = "";
        for (String line : Cache.tab(connection)) {
            Matcher island = AREA.matcher(line);
            if (island.find()) area = island.group(1);
            Matcher lobby = SERVER.matcher(line);
            if (lobby.find()) server = lobby.group(1);
            Matcher m = STAT.matcher(line);
            if (m.find()) values.put(m.group(1), Double.parseDouble(m.group(2).replace(",", "")));
        }
    }

    // The game keeps ping results in a private log
    private static long readPing(ClientPacketListener connection) {
        try {
            PingDebugMonitor monitor = field(connection, ClientPacketListener.class, PingDebugMonitor.class);
            LocalSampleLogger log = field(monitor, PingDebugMonitor.class, LocalSampleLogger.class);
            return log.size() == 0 ? -1 : log.get(log.size() - 1);
        } catch (ReflectiveOperationException e) {
            return -1;
        }
    }

    private static final Map<Class<?>, java.lang.reflect.Field> FIELDS = new java.util.HashMap<>();

    private static <T> T field(Object owner, Class<?> ownerClass, Class<T> type) throws ReflectiveOperationException {
        var field = FIELDS.get(type);
        if (field == null) {
            for (var found : ownerClass.getDeclaredFields()) {
                if (found.getType() == type) {
                    found.setAccessible(true);
                    FIELDS.put(type, field = found);
                    break;
                }
            }
        }
        if (field == null) throw new NoSuchFieldException(type.getName());
        return type.cast(field.get(owner));
    }

    private static void draw(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        Settings s = Settings.get();
        if (client.player == null || Hud.editing()) return;

        if (s.statsDisplay) {
            // Each island shows the stats you picked for it
            var hidden = s.statsHidden.getOrDefault(area, java.util.Set.of());
            List<String> lines = new ArrayList<>();
            values.forEach((name, value) -> {
                if (!hidden.contains(name)) lines.add(name + ": " + format(value));
            });
            // Off SkyBlock there's nothing to read, so nothing is shown
            if (values.isEmpty() && !area.isEmpty()) lines.add("No stats: turn on the Stats widget with /tablist");
            if (!lines.isEmpty()) Hud.draw(graphics, "stats", lines);
        }
        if (s.sweepDisplay) {
            // Sweep, while you hold an axe or when the tab list shows it
            var held = client.player.getMainHandItem();
            boolean axe = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).getPath().endsWith("_axe");
            if (values.containsKey("Sweep") && (axe || area.contains("Galatea") || area.contains("Park"))) {
                List<String> sweepLines = new ArrayList<>();
                sweepLines.add("Sweep: " + format(values.get("Sweep")));
                String looked = SweepOverlay.summary();
                if (!looked.isEmpty()) sweepLines.add(looked);
                Hud.draw(graphics, "sweep", sweepLines);
            } else if (axe && !values.containsKey("Sweep")) {
                Hud.draw(graphics, "sweep", List.of("Sweep: add it to the Stats widget in /tablist"));
            }
        }
        if (s.pingDisplay && ping >= 0) {
            // 1 tick is 50 ms
            Hud.draw(graphics, "ping", List.of(String.format("Ping: %d ms (%.1f ticks)", ping, ping / 50.0)));
        }
        if (s.tpsDisplay) {
            Hud.draw(graphics, "tps", List.of(hasTps ? String.format("TPS: %.1f", tps) : "TPS: ?"));
        }
        if (s.fpsDisplay) Hud.draw(graphics, "fps", List.of("FPS: " + client.getFps()));
    }

    private static String format(double value) {
        return value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(value);
    }
}
