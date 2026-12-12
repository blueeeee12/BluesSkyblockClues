// Locations from SkyHanni-REPO's Glacite Tunnels graph (MIT)
// https://github.com/hannibal002/SkyHanni-REPO
package blueminingclues.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

// Waypoints for the Dwarven Base Camp and the commissions you get there
public class BaseCamp {
    private static final Map<String, BlockPos> CAMP = new LinkedHashMap<>();
    private static final BlockPos EMISSARY = new BlockPos(2, 122, 236);
    // Vein positions by name, such as "Umber" or "Onyx Gemstone"
    private static final Map<String, List<BlockPos>> VEINS = new HashMap<>();
    private static final Pattern LINE = Pattern.compile(
            "^\\s*((?:Onyx|Aquamarine|Peridot|Citrine) Gemstone Collector|Umber Collector|Tungsten Collector"
            + "|Glacite Collector|Scrap Collector|Corpse Looter|Mineshaft Explorer|Maniac Slayer)"
            + ": (\\d+(?:\\.\\d+)?%|DONE)\\s*$");

    // "where" is null for commissions with no fixed spot
    public record Goal(String name, String progress, BlockPos where) {}

    private static List<Goal> goals = List.of();
    private static int ticks;

    static {
        CAMP.put("Campfire", new BlockPos(-7, 126, 227));
        CAMP.put("Emissary Lissandra", EMISSARY);
        CAMP.put("Fossil Excavator", new BlockPos(19, 121, 228));
        CAMP.put("Dr. Stone", new BlockPos(27, 121, 237));
        CAMP.put("Researcher Beryl", new BlockPos(35, 129, 236));
        CAMP.put("Scout Scardius", new BlockPos(-16, 122, 232));
        CAMP.put("Scout Plinius", new BlockPos(9, 122, 244));
        CAMP.put("Cold Enjoyer", new BlockPos(-16, 138, 218));
        CAMP.put("Dulin", new BlockPos(15, 129, 205));
        CAMP.put("Rail System", new BlockPos(21, 129, 207));
    }

    public static void init() {
        load();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (++ticks % 10 != 0 || client.player == null || client.getConnection() == null) return;
            if (!Stats.area().equals("Dwarven Mines")) {
                goals = List.of();
                return;
            }
            List<String> lines = new ArrayList<>();
            for (var entry : client.getConnection().getListedOnlinePlayers()) {
                var name = entry.getTabListDisplayName();
                if (name != null) lines.add(ChatFormatting.stripFormatting(name.getString()));
            }
            goals = goals(lines, client.player.blockPosition());
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
    }

    private static void load() {
        try (var stream = BaseCamp.class.getResourceAsStream("/assets/blueminingclues/glacite_veins.json");
                Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject veins = JsonParser.parseReader(reader).getAsJsonObject();
            for (var entry : veins.entrySet()) {
                List<BlockPos> spots = new ArrayList<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) {
                    var xyz = element.getAsJsonArray();
                    spots.add(new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt()));
                }
                VEINS.put(entry.getKey(), spots);
            }
        } catch (Exception e) {
            System.out.println("[blueminingclues] Couldn't read the vein list: " + e);
        }
    }

    // Each commission with the closest place to do it
    static List<Goal> goals(List<String> tab, BlockPos from) {
        List<Goal> goals = new ArrayList<>();
        for (String line : tab) {
            Matcher m = LINE.matcher(line);
            if (!m.matches()) continue;
            String name = m.group(1);
            BlockPos where;
            if (m.group(2).equals("DONE")) {
                where = EMISSARY;
            } else {
                where = VEINS.getOrDefault(name.replace(" Collector", ""), List.of()).stream()
                        .min(Comparator.comparingDouble(pos -> pos.distSqr(from))).orElse(null);
            }
            goals.add(new Goal(name, m.group(2), where));
        }
        return goals;
    }

    // The tunnels and base camp sit south of the rest of the Dwarven Mines
    private static boolean glacite(BlockPos pos) {
        return pos.getZ() >= 185 && Math.abs(pos.getX()) < 150;
    }

    private static void draw() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !Stats.area().equals("Dwarven Mines")) return;
        BlockPos here = mc.player.blockPosition();
        if (!glacite(here)) return;
        Settings s = Settings.get();

        if (s.campWaypoints && here.distSqr(CAMP.get("Campfire")) < 100 * 100) {
            CAMP.forEach((name, pos) -> Markers.mark(pos, name, Colors.argb("camp"), false));
        }
        if (!s.campCommissions) return;

        Goal closest = null;
        for (Goal goal : goals) {
            if (goal.where() == null) continue;
            String progress = goal.progress().equals("DONE") ? "claim " + goal.name() : goal.name() + " " + goal.progress();
            Markers.mark(goal.where(), progress, Colors.argb("commissionSpot"), true);
            // Handing in a finished one comes first, then whatever is nearest
            if (closest == null || better(goal, closest, here)) closest = goal;
        }
        if (s.campLine && closest != null && closest.where().distSqr(here) > 64) {
            Markers.line(closest.where(), Colors.argb("commissionSpot"));
        }
    }

    private static boolean better(Goal a, Goal b, BlockPos here) {
        boolean doneA = a.progress().equals("DONE");
        boolean doneB = b.progress().equals("DONE");
        if (doneA != doneB) return doneA;
        return a.where().distSqr(here) < b.where().distSqr(here);
    }
}
