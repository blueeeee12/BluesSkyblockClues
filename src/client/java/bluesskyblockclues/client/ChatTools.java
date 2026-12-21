package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

// Small chat and player helpers: chat filters, markers for coordinates people post, and hiding nearby players
public class ChatTools {
    private static final Pattern ABILITY = Pattern.compile(
            "^Your .+ hit \\d+ enem(y|ies) for [\\d,.]+ damage\\.?$|^Your (Implosion|Guided Sheep|Explosive Shot|Molten Wave|Spirit Sceptre|Giant's Sword|Livid Dagger) .+");
    private static final Pattern SPAM = Pattern.compile(
            "^There are blocks in the way!$|^This ability is on cooldown for \\d+s\\.$|^You do not have enough mana to do this!$"
            + "|^Whow! Slow down there!$|^This item's ability is temporarily disabled!$|^You are sending commands too fast.*");
    private static final Pattern LOBBY = Pattern.compile(
            "^(Warping\\.\\.\\.|Sending to server .+|Warping you to .+|Profile ID: .+|You are playing on profile: .+|Latest update: .+"
            + "|.+ joined the lobby!.*|.+ slid into the lobby!.*|.* found a .+ Mystery Box!|Welcome to Hypixel SkyBlock!)$");
    private static final Pattern COORDS = Pattern.compile("x:\\s*(-?\\d+)[,;]?\\s*y:\\s*(-?\\d+)[,;]?\\s*z:\\s*(-?\\d+)", Pattern.CASE_INSENSITIVE);

    private record Spot(BlockPos pos, String from, long at) {}
    private static final List<Spot> spots = new ArrayList<>();

    // Where the NPCs near you are, refreshed every few ticks
    private static List<net.minecraft.world.phys.Vec3> npcs = List.of();
    private static int npcTicks;

    public static void init() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || !Settings.get().hidePlayers || ++npcTicks % 5 != 0) return;
            List<net.minecraft.world.phys.Vec3> found = new ArrayList<>();
            for (Entity e : client.level.entitiesForRendering()) {
                if (e instanceof Player && e != client.player && e.getUUID().version() != 4) found.add(e.position());
                else if (e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager) found.add(e.position());
            }
            npcs = found;
        });
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !filtered(plain(message.getString())));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && Settings.get().chatWaypoints) coords(plain(message.getString()));
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
    }

    private static String plain(String s) {
        String p = ChatFormatting.stripFormatting(s);
        return p == null ? "" : p.strip();
    }

    static boolean filtered(String text) {
        Settings s = Settings.get();
        if (s.filterAbility && ABILITY.matcher(text).find()) return true;
        if (s.filterSpam && SPAM.matcher(text).matches()) return true;
        if (s.filterLobby && LOBBY.matcher(text).matches()) return true;
        // The Watcher's lines stay: the blood room timer listens for them
        return s.filterBoss && text.startsWith("[BOSS] ") && !text.startsWith("[BOSS] The Watcher");
    }

    static BlockPos coords(String text) {
        Matcher m = COORDS.matcher(text);
        if (!m.find()) return null;
        BlockPos pos = new BlockPos(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        // The name is the last word before the first colon: "Party > [MVP+] Steve: x: 1, y: 2, z: 3"
        int colon = text.indexOf(':');
        String from = "";
        if (colon > 0 && colon < m.start()) {
            String[] words = text.substring(0, colon).trim().split("\\s+");
            from = words[words.length - 1];
        }
        spots.removeIf(spot -> spot.pos().equals(pos));
        spots.add(new Spot(pos, from, System.currentTimeMillis()));
        if (spots.size() > 8) spots.remove(0);
        return pos;
    }

    private static void draw() {
        if (spots.isEmpty()) return;
        var player = Minecraft.getInstance().player;
        if (player == null || !Settings.get().chatWaypoints) return;
        long now = System.currentTimeMillis();
        spots.removeIf(spot -> now - spot.at() > 60_000 || spot.pos().closerToCenterThan(player.position(), 4));
        int color = 0xFF55FFFF;
        for (Spot spot : spots) {
            Draw.box(new AABB(spot.pos()), color, true);
            Draw.beam(spot.pos().getX() + 0.5, spot.pos().getY() + 1, spot.pos().getZ() + 0.5, color, true);
            Markers.mark(spot.pos().above(), spot.from().isEmpty() ? "Chat" : spot.from(), color, false);
        }
    }

    // Players standing near an NPC, so they don't block it. Real players have version 4 ids; Hypixel's NPCs don't,
    // so the NPCs themselves always stay
    public static boolean hidden(Entity entity, double camX, double camY, double camZ) {
        Settings s = Settings.get();
        if (FishingPlus.hidden(entity)) return true;
        if (!s.hidePlayers || !(entity instanceof Player) || entity == Minecraft.getInstance().player) return false;
        if (entity.getUUID().version() != 4 || DungeonDoors.inDungeon()) return false;
        double reach = (double) Math.max(1, s.hidePlayersRange) * Math.max(1, s.hidePlayersRange);
        for (var npc : npcs) if (entity.distanceToSqr(npc) < reach) return true;
        return false;
    }
}
