package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

// The Dwarven Mines NPCs and the daily Sky Mall buff, all worked out from the chat messages
public class Dwarven {
    private static final Pattern FETCHUR_HINT = Pattern.compile("^\\[NPC\\] Fetchur: (?:its|theyre) (.+)$");
    private static final Pattern FETCHUR_AMOUNT = Pattern.compile("^\\[NPC\\] Fetchur: i need (\\d+) pls$");
    private static final Pattern PUZZLER = Pattern.compile("^\\[NPC\\] Puzzler: ([▲▶◀▼]{10})$");
    private static final Pattern SKY_MALL = Pattern.compile("^New buff: (.+?)\\.?$");
    // Hint, then item. The amount is read from what he says
    private static final String[][] FETCHUR = {
        {"yellow and see through", "Yellow Stained Glass"}, {"circular and sometimes moves", "Compass"},
        {"expensive minerals", "Mithril"}, {"useful during celebrations", "Firework Rocket"},
        {"hot and gives energy", "Coffee (any kind)"}, {"tall and can be opened", "Iron Door or Wood Door"},
        {"brown and fluffy", "Rabbit's Foot"}, {"explosive but more than usual", "Superboom TNT"},
        {"wearable and grows", "Pumpkin"}, {"shiny and makes sparks", "Flint and Steel"},
        {"green and some dudes trade stuff for it", "Emerald"}, {"red and soft", "Red Wool"}};

    private static String fetchurItem = "";
    private static String fetchurAmount = "";
    private static BlockPos puzzler;
    private static boolean buffChanged;
    private static long buffChangedAt;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) onMessage(ChatFormatting.stripFormatting(message.getString()), System.currentTimeMillis());
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            if (puzzler != null && Settings.get().puzzler) {
                Draw.box(new AABB(puzzler), Colors.argb("waypoint"), true);
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "fetchur"), (graphics, delta) -> {
            if (Settings.get().fetchur && !Hud.editing() && Minecraft.getInstance().player != null
                    && !fetchurItem.isEmpty()) {
                Hud.draw(graphics, "fetchur", List.of("Fetchur: " + fetchurAmount + fetchurItem));
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "skymall"), (graphics, delta) -> {
            if (Settings.get().skyMall && !Hud.editing() && Minecraft.getInstance().player != null) {
                List<String> lines = skyMallLines(System.currentTimeMillis());
                if (!lines.isEmpty()) Hud.draw(graphics, "skymall", lines);
            }
        });
    }

    // A SkyBlock day is 20 minutes, so a buff we haven't heard about for longer is old
    static List<String> skyMallLines(long now) {
        Settings s = Settings.get();
        if (s.skyMallBuff.isEmpty() || now - s.skyMallAt > 25 * 60_000L) return List.of();
        return List.of("Sky Mall: " + s.skyMallBuff.replace("\u26CF", "").replaceAll("\\s+", " ").strip());
    }

    static String fetchurFor(String hint) {
        for (String[] row : FETCHUR) if (hint.equals(row[0])) return row[1];
        return null;
    }

    static BlockPos puzzlerSolution(String arrows) {
        int x = 181, z = 135;
        for (char c : arrows.toCharArray()) {
            if (c == '▲') z++;
            else if (c == '▼') z--;
            else if (c == '◀') x++;
            else if (c == '▶') x--;
        }
        return new BlockPos(x, 195, z);
    }

    // Returns true if the message was one of these
    static boolean onMessage(String text, long now) {
        Settings s = Settings.get();
        Matcher m = FETCHUR_HINT.matcher(text);
        if (m.matches()) {
            String item = fetchurFor(m.group(1));
            fetchurItem = item != null ? item : "\"" + m.group(1) + "\"";
            fetchurAmount = "";
            return true;
        }
        m = FETCHUR_AMOUNT.matcher(text);
        if (m.matches()) {
            fetchurAmount = m.group(1) + "x ";
            return true;
        }
        if (text.startsWith("[NPC] Fetchur: thanks thats probably") || text.startsWith("[NPC] Fetchur: come back another")) {
            fetchurItem = "";
            return true;
        }
        m = PUZZLER.matcher(text);
        if (m.matches()) {
            puzzler = puzzlerSolution(m.group(1));
            return true;
        }
        if (text.startsWith("Puzzler gave you") || text.contains("[NPC] Puzzler: ▶▶Nice!")
                || text.contains("Come▲") || text.contains("[NPC] Puzzler: ▶▲Come")) {
            puzzler = null;
            return true;
        }
        if (text.startsWith("New day! Your Sky Mall buff changed")) {
            buffChanged = true;
            buffChangedAt = now;
            return true;
        }
        m = SKY_MALL.matcher(text);
        if (buffChanged && now - buffChangedAt < 5000 && m.matches()) {
            String buff = m.group(1).strip();
            s.skyMallBuff = buff.startsWith("Gain ") ? buff.substring(5) : buff;
            s.skyMallAt = now;
            buffChanged = false;
            return true;
        }
        return false;
    }

    static BlockPos puzzlerBlock() { return puzzler; }
}
