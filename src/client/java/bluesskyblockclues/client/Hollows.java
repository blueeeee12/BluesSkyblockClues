// Location names, chat lines and map texture from Skyblocker (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

// Crystal Hollows waypoints and minimap
public class Hollows {
    private static final Identifier MAP =
            Identifier.fromNamespaceAndPath("bluesskyblockclues", "textures/gui/crystals_map.png");
    private static final Identifier ARROW =
            Identifier.withDefaultNamespace("textures/map/decorations/player.png");
    private static final BlockPos NUCLEUS = new BlockPos(513, 106, 513);
    private static final Pattern COORDS = Pattern.compile(
            "(?:x: ?)?\\b(\\d{3}),? (?:y: ?)?(\\d{2,3}),? (?:z: ?)?(\\d{3})\\b");

    private static final Map<String, Integer> PLACES = new LinkedHashMap<>();
    // Words people use in chat for each place
    private static final Map<String, String> WORDS = new LinkedHashMap<>();
    // What the person there says when they talk to you
    private static final Map<String, String> SPEAKERS = new LinkedHashMap<>();
    static final Map<String, BlockPos> found = new LinkedHashMap<>();
    private static Object level;
    private static int ticks;

    static {
        place("Jungle Temple", 0xFF8932B8, "temple");
        place("Mines of Divan", 0xFF00FF00, "divan");
        place("Goblin Queen's Den", 0xFFF9801D, "queen");
        place("Lost Precursor City", 0xFF00FFFF, "precursor");
        place("Khazad-dûm", 0xFFFFFF00, "khazad");
        place("Fairy Grotto", 0xFFFFAFAF, "fairy");
        place("Dragon's Lair", 0xFFFFAA00, "dragon");
        place("Corleone", 0xFFFFFFFF, "corleone");
        place("King Yolkar", 0xFFFF0000, "yolkar");
        place("Odawa", 0xFFFF00FF, "odawa");
        place("Key Guardian", 0xFFC0C0C0, "guardian");
        place("Xalx", 0xFF00FF00, "xalx");
        SPEAKERS.put("[NPC] Kalhuiki Door Guardian:", "Jungle Temple");
        SPEAKERS.put("[NPC] Golden Dragon:", "Dragon's Lair");
        SPEAKERS.put("[NPC] King Yolkar:", "King Yolkar");
        SPEAKERS.put("[NPC] Odawa:", "Odawa");
        SPEAKERS.put("[NPC] Xalx:", "Xalx");
    }

    private static void place(String name, int color, String word) {
        PLACES.put(name, color);
        WORDS.put(word, name);
    }

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && inHollows()) onChat(ChatFormatting.stripFormatting(message.getString()));
        });
        ClientTickEvents.END_CLIENT_TICK.register(Hollows::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> drawWorld());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "minimap"), (graphics, delta) -> {
            if (Settings.get().minimap && inHollows() && !Hud.editing() && Minecraft.getInstance().player != null) {
                drawMap(graphics);
            }
        });
    }

    private static boolean inHollows() {
        return Stats.area().equals("Crystal Hollows");
    }

    private static boolean inside(BlockPos pos) {
        return pos.getX() >= 202 && pos.getX() <= 823 && pos.getZ() >= 202 && pos.getZ() <= 823
                && pos.getY() >= 31 && pos.getY() <= 188;
    }

    static void onChat(String text) {
        var player = Minecraft.getInstance().player;
        for (var speaker : SPEAKERS.entrySet()) {
            // Talking to them means you're standing there
            if (text.startsWith(speaker.getKey()) && player != null) {
                discover(speaker.getValue(), player.blockPosition());
                return;
            }
        }
        // Coordinates someone else shared
        int colon = text.indexOf(':');
        if (colon < 0 || text.startsWith("[NPC]")) return;
        String said = text.substring(colon + 1);
        Matcher m = COORDS.matcher(said);
        if (!m.find()) return;
        BlockPos pos = new BlockPos(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)));
        if (!inside(pos)) return;
        for (var word : WORDS.entrySet()) {
            if (said.toLowerCase().contains(word.getKey())) {
                found.putIfAbsent(word.getValue(), pos);
                return;
            }
        }
    }

    // Numbered grottos and compass guesses share their place's color
    private static int color(String name) {
        String place = name.replaceFirst("^Compass: ", "").replaceFirst(" \\d+$", "");
        return PLACES.getOrDefault(place, 0xFF55FFAA);
    }

    private static void discover(String name, BlockPos pos) {
        // The real place replaces where the compass thought it was
        found.remove("Compass: " + name);
        found.putIfAbsent(name, pos);
    }

    private static void tick(Minecraft client) {
        if (client.level != level) {
            level = client.level;
            found.clear();
        }
        if (++ticks % 20 != 0 || client.player == null || !inHollows()) return;
        // The temple's door guard can be seen from further off than the temple's own name shows
        for (var entity : client.level.entitiesForRendering()) {
            if (entity.getName().getString().contains("Kalhuiki Door Guardian")) {
                discover("Jungle Temple", entity.blockPosition());
            }
        }
        // The scoreboard names the place you're in
        for (String line : Markers.sidebar()) {
            for (String name : PLACES.keySet()) {
                if (line.contains(name)) discover(name, client.player.blockPosition());
            }
        }
    }

    private static void drawWorld() {
        if (!Settings.get().hollowsWaypoints || !inHollows()) return;
        Markers.mark(NUCLEUS, "Crystal Nucleus", 0xFFFFFFFF, false);
        found.forEach((name, pos) -> Markers.mark(pos, name, color(name), true));
    }

    static int mapPixels() {
        return 62 * Settings.get().mapSize / 100;
    }

    // Where a world position falls on the 62 pixel map
    private static float onMap(double coordinate) {
        return (float) Math.clamp((coordinate - 202) / 621 * 62, 0, 62);
    }

    static void drawMap(GuiGraphicsExtractor graphics) {
        var player = Minecraft.getInstance().player;
        float scale = Settings.get().mapSize / 100f;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(Hud.x("minimap", graphics.guiWidth()), Hud.y("minimap", graphics.guiHeight()));
        pose.scale(scale, scale);
        graphics.blit(RenderPipelines.GUI_TEXTURED, MAP, 0, 0, 0, 0, 62, 62, 62, 62);
        found.forEach((name, pos) -> {
            int x = (int) onMap(pos.getX());
            int y = (int) onMap(pos.getZ());
            graphics.fill(x - 3, y - 3, x + 3, y + 3, 0xFF000000);
            graphics.fill(x - 2, y - 2, x + 2, y + 2, color(name));
        });
        if (player != null) {
            pose.translate(onMap(player.getX()), onMap(player.getZ()));
            pose.rotate((float) Math.toRadians(player.getYRot() + 180));
            graphics.blit(RenderPipelines.GUI_TEXTURED, ARROW, -4, -4, 0, 0, 8, 8, 8, 8);
        }
        pose.popMatrix();
    }
}
