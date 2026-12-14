// Corpse spawn spots from SkyHanni-REPO (MIT), entrance idea from SkyHanni
// https://github.com/hannibal002/SkyHanni-REPO
package blueminingclues.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;

public class Mineshaft {
    private static final Map<String, List<BlockPos>> SPOTS = new HashMap<>();
    private static Object level;
    private static int age;
    private static BlockPos entrance;
    private static String shaft;
    // Spots that turned out empty or that you've looted
    private static final Set<BlockPos> done = new HashSet<>();
    // The automatic route: every spot in walking order, and the ones you've reached
    private static List<BlockPos> route = List.of();
    private static final Set<BlockPos> visited = new HashSet<>();
    private static boolean told;
    private static final Pattern CORPSE_LINE = Pattern.compile(
            "^\\s*(Lapis|Umber|Tungsten|Vanguard): (?:NOT )?LOOTED\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("TOPA", "Topaz"), Map.entry("SAPP", "Sapphire"), Map.entry("AMET", "Amethyst"),
            Map.entry("AMBE", "Amber"), Map.entry("JADE", "Jade"), Map.entry("TITA", "Titanium"),
            Map.entry("UMBE", "Umber"), Map.entry("TUNG", "Tungsten"), Map.entry("RUBY", "Ruby"),
            Map.entry("ONYX", "Onyx"), Map.entry("AQUA", "Aquamarine"), Map.entry("CITR", "Citrine"),
            Map.entry("PERI", "Peridot"), Map.entry("JASP", "Jasper"), Map.entry("OPAL", "Opal"));

    public static void init() {
        load();
        ClientTickEvents.END_CLIENT_TICK.register(Mineshaft::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            var player = Minecraft.getInstance().player;
            if (overlay || player == null || shaft == null) return;
            String text = ChatFormatting.stripFormatting(message.getString()).trim();
            if (!text.matches("[A-Z]+ CORPSE LOOT!.*")) return;
            remaining().stream()
                    .filter(pos -> pos.distSqr(player.blockPosition()) <= 64)
                    .min((a, b) -> Double.compare(a.distSqr(player.blockPosition()), b.distSqr(player.blockPosition())))
                    .ifPresent(done::add);
        });
    }

    private static void load() {
        try (var stream = Mineshaft.class.getResourceAsStream("/assets/blueminingclues/mineshaft_corpses.json");
                Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject locations = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("locations");
            for (var entry : locations.entrySet()) {
                List<BlockPos> spots = new ArrayList<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) {
                    String[] parts = element.getAsString().split(":");
                    spots.add(new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2])));
                }
                SPOTS.put(entry.getKey(), spots);
            }
        } catch (Exception e) {
            System.out.println("[blueminingclues] Couldn't read the corpse spots: " + e);
        }
    }

    static String shaft() {
        return shaft;
    }

    // Spots that haven't been walked up to or ruled out
    static List<BlockPos> unchecked() {
        return remaining().stream().filter(pos -> !visited.contains(pos)).toList();
    }

    static void visit(BlockPos pos) {
        visited.add(pos);
    }

    static List<BlockPos> remaining() {
        if (shaft == null) return List.of();
        return SPOTS.get(shaft).stream().filter(pos -> !done.contains(pos)).toList();
    }

    // The shaft's code is at the bottom of the scoreboard, like TUNG_1
    static String shaftIn(List<String> lines) {
        for (String line : lines) {
            for (String code : SPOTS.keySet()) {
                if (line.contains(code)) return code;
            }
        }
        return null;
    }

    private static void tick(Minecraft client) {
        if (client.level != level) {
            level = client.level;
            age = 0;
            entrance = null;
            shaft = null;
            done.clear();
            route = List.of();
            visited.clear();
            told = false;
        }
        if (client.player == null || client.level == null) return;
        age++;
        // Where you're first standing is the way you came in
        if (entrance == null && age > 10 && client.player.onGround()) {
            entrance = client.player.blockPosition();
        }
        if (age % 10 != 0 || !Stats.area().equals("Mineshaft")) return;
        if (shaft == null) shaft = shaftIn(Markers.sidebar());
        if (shaft != null && route.isEmpty()) {
            route = order(entrance != null ? entrance : client.player.blockPosition(), SPOTS.get(shaft));
        }
        BlockPos next = next();
        double reach = Math.max(3, Settings.get().radius);
        if (next != null && next.distSqr(client.player.blockPosition()) <= reach * reach) visited.add(next);
        if (age < 100) return;
        announce(client);

        // Close enough to see a spot and nothing is there
        for (BlockPos pos : remaining()) {
            if (pos.distSqr(client.player.blockPosition()) > 36) continue;
            boolean corpse = false;
            for (var entity : client.level.entitiesForRendering()) {
                if (entity instanceof ArmorStand stand && stand.blockPosition().distSqr(pos) <= 9 && isCorpse(stand)) {
                    corpse = true;
                }
            }
            if (!corpse) done.add(pos);
        }
    }

    // Shortest walk through every spot, in straight lines. A shaft has six at most, so every order is tried
    static List<BlockPos> order(BlockPos start, List<BlockPos> spots) {
        List<BlockPos> best = new ArrayList<>(spots);
        search(start, new ArrayList<>(spots), new ArrayList<>(), 0, best, new double[] {Double.MAX_VALUE});
        return best;
    }

    private static void search(BlockPos at, List<BlockPos> left, List<BlockPos> path, double length,
            List<BlockPos> best, double[] shortest) {
        if (length >= shortest[0]) return;
        if (left.isEmpty()) {
            shortest[0] = length;
            best.clear();
            best.addAll(path);
            return;
        }
        for (int i = 0; i < left.size(); i++) {
            BlockPos next = left.remove(i);
            path.add(next);
            search(next, left, path, length + Math.sqrt(at.distSqr(next)), best, shortest);
            path.removeLast();
            left.add(i, next);
        }
    }

    private static BlockPos next() {
        return route.stream().filter(pos -> !done.contains(pos) && !visited.contains(pos)).findFirst().orElse(null);
    }

    // Counts what the tab list's Frozen Corpses section shows, like "2 Lapis, 1 Umber"
    static String corpsesIn(List<String> tab) {
        Map<String, Integer> counts = new TreeMap<>();
        for (String line : tab) {
            Matcher m = CORPSE_LINE.matcher(line);
            if (m.matches()) counts.merge(m.group(1), 1, Integer::sum);
        }
        return counts.entrySet().stream().map(e -> e.getValue() + " " + e.getKey())
                .collect(Collectors.joining(", "));
    }

    static String name(String code) {
        String gem = NAMES.get(code.substring(0, 4));
        if (gem == null) return "Glacite Mineshaft (" + code + ")";
        return gem + (code.endsWith("_C") ? " Crystal" : "") + " Mineshaft (" + code + ")";
    }

    private static List<String> tabLines(Minecraft client) {
        List<String> lines = new ArrayList<>();
        for (var entry : client.getConnection().getListedOnlinePlayers()) {
            var display = entry.getTabListDisplayName();
            if (display != null) lines.add(ChatFormatting.stripFormatting(display.getString()));
        }
        return lines;
    }

    // One message per shaft, so a party isn't sent two in a row
    private static void announce(Minecraft client) {
        Settings s = Settings.get();
        if (told || shaft == null || !(s.mineshaftAnnounce || s.mineshaftListCorpses)) return;
        String corpses = s.mineshaftListCorpses ? corpsesIn(tabLines(client)) : "";
        // The tab list can take a while to fill in
        if (s.mineshaftListCorpses && corpses.isEmpty() && age < 300) return;
        told = true;
        List<String> parts = new ArrayList<>();
        if (s.mineshaftAnnounce) parts.add(name(shaft));
        if (!corpses.isEmpty()) parts.add("Corpses: " + corpses);
        if (!parts.isEmpty()) PartyCommands.tell(String.join(" | ", parts));
        if (s.mineshaftListCorpses && corpses.isEmpty()) {
            client.player.sendSystemMessage(Component.literal(
                    "[blueminingclues] No corpses in the tab list. Turn on its Frozen Corpses widget with /widget")
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    private static boolean isCorpse(ArmorStand stand) {
        CustomData data = stand.getItemBySlot(EquipmentSlot.HEAD).get(DataComponents.CUSTOM_DATA);
        return data != null && Extras.CORPSE_HELMETS.contains(data.copyTag().getStringOr("id", ""));
    }

    private static void draw() {
        if (!Stats.area().equals("Mineshaft")) return;
        Settings s = Settings.get();
        if (s.mineshaftEntrance && entrance != null) {
            Markers.mark(entrance, "Entrance", Colors.argb("entrance"), true);
        }
        BlockPos next = s.mineshaftRoute && !MineRoute.showing() ? next() : null;
        if (s.mineshaftCorpses) {
            for (BlockPos pos : remaining()) {
                if (!pos.equals(next)) Markers.mark(pos, "Possible corpse", Colors.argb("corpseSpot"), true);
            }
        }
        if (next != null) {
            Markers.mark(next, "Next spot " + (route.indexOf(next) + 1) + "/" + route.size(),
                    Colors.argb("waypoint"), true);
            if (s.beam) {
                Draw.beam(next.getX() + 0.5, next.getY() + 1, next.getZ() + 0.5, Colors.argb("beam"), s.throughWalls);
            }
            if (s.tracer) Markers.line(next, Colors.argb("tracer"));
        }
    }
}
