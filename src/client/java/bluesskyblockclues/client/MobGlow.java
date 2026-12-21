package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

// Outlines the mobs you add to a list, by the name over their head
public class MobGlow {
    // The name part of "[Lv100] Golden Goblin 1.2M/1.2M❤", without the level or the health
    private static final Pattern NAME = Pattern.compile(
            "^([A-Za-z][A-Za-z' \\-]*?)(?=\\s+[\\d.,]+[kKmMbB]?(?:\\s|/|$|\\u2764)|\\s*[\\u2764\\u2665]|$)");
    // The bosses of the four slayers, outlined in their own color when that option is on
    private static final java.util.Set<String> SLAYER_BOSSES = java.util.Set.of("Revenant Horror", "Atoned Horror",
            "Tarantula Broodfather", "Sven Packmaster", "Voidgloom Seraph", "Inferno Demonlord");
    private static final List<Entity> found = new ArrayList<>();
    private static final List<Entity> bosses = new ArrayList<>();
    // Mobs that matter in the boss fights, outlined with the starred mobs: Thorn's Spirit Bear, Scarf and his
    // four minions, and Sadan's giants. The giants and golems themselves are found by their kind of mob, since
    // their names float far above them
    private static final List<String> BOSS_FIGHT = List.of("Spirit Bear", "Scarf", "Undead Warrior", "Undead Priest",
            "Undead Mage", "Undead Archer", "Bigfoot", "L.A.S.R.", "Jolly Pink Giant", "The Diamond Giant",
            // The Professor's four guardians on floor 3
            "Healthy Guardian", "Reinforced Guardian", "Laser Guardian", "Chaos Guardian");
    // Dungeon mobs with a star in their name, the ones that count for score
    private static final List<Entity> starred = new ArrayList<>();

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null || client.player.tickCount % 4 != 0) return;
            scan(client);
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            if (!Settings.get().mobGlow) return;
            int color = Colors.argb("mobglow");
            for (Entity mob : found) {
                if (!mob.isRemoved()) Glow.outline(mob, mob.getBoundingBox().inflate(0.05), color, true);
            }
            if (Settings.get().starredMobs) {
                int starColor = Colors.argb("starred");
                for (Entity mob : starred) {
                    if (!mob.isRemoved()) Glow.outline(mob, mob.getBoundingBox().inflate(0.05), starColor, true);
                }
            }
            int bossColor = Colors.argb("slayerboss");
            for (Entity boss : bosses) {
                if (!boss.isRemoved()) Glow.outline(boss, boss.getBoundingBox().inflate(0.08), bossColor, true);
            }
        });
    }

    private static boolean bossFight(String shown) {
        String plain = ChatFormatting.stripFormatting(shown);
        if (plain == null) return false;
        for (String name : BOSS_FIGHT) if (plain.contains(name)) return true;
        return false;
    }

    static int starredCount() {
        return starred.size();
    }

    static String baseName(String shown) {
        String text = ChatFormatting.stripFormatting(shown);
        if (text == null) return "";
        text = text.strip().replaceFirst("^\\[[^\\]]*\\]\\s*", "").replaceFirst("^[^A-Za-z]+", "");
        Matcher m = NAME.matcher(text);
        return m.find() ? m.group(1).strip() : "";
    }

    static boolean wanted(String shown) {
        String name = baseName(shown);
        if (name.isEmpty()) return false;
        for (String listed : Settings.get().mobGlowNames) if (listed.equalsIgnoreCase(name)) return true;
        return false;
    }

    private static void scan(Minecraft client) {
        found.clear();
        bosses.clear();
        starred.clear();
        Settings s = Settings.get();
        boolean listed = s.mobGlow && !s.mobGlowNames.isEmpty();
        // Starred mobs are only in dungeons and slayer bosses only come with a quest
        boolean stars = s.starredMobs && DungeonDoors.inDungeon();
        boolean slayer = s.slayerOutline && !SlayerFx.currentQuest().isEmpty();
        if (!listed && !slayer && !stars) return;
        if (stars) {
            for (Entity entity : client.level.entitiesForRendering()) {
                String type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
                if ((type.equals("giant") || type.equals("iron_golem") || type.equals("guardian")) && entity.isAlive()) starred.add(entity);
            }
        }
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || stand.getCustomName() == null) continue;
            String shown = stand.getCustomName().getString();
            // Livid's starred tag sits over whichever clone is near it; the Livid finder outlines the real one
            if (stars && shown.contains("Livid")) continue;
            if (stars && (shown.indexOf('\u272F') >= 0 || bossFight(shown))) {
                Entity mob = mobUnder(client, stand);
                if (mob != null && !starred.contains(mob)) starred.add(mob);
                continue;
            }
            // Only your own slayer boss, not other players'
            boolean boss = slayer && SLAYER_BOSSES.contains(baseName(shown)) && SlayerFx.isMine(stand);
            if (!boss && !(listed && wanted(shown))) continue;
            Entity mob = mobUnder(client, stand);
            if (mob == null) continue;
            List<Entity> into = boss ? bosses : found;
            if (!into.contains(mob)) into.add(mob);
        }
    }

    // The mob a name tag floats over: the closest living thing below it
    static LivingEntity mobUnder(Minecraft client, ArmorStand tag) {
        LivingEntity best = null;
        double bestDistance = 2.5 * 2.5;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity instanceof ArmorStand || entity == client.player) continue;
            double dx = living.getX() - tag.getX(), dz = living.getZ() - tag.getZ();
            double dy = tag.getY() - living.getY();
            if (dy < -0.5 || dy > 4) continue;
            double distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = living;
            }
        }
        return best;
    }

    // Adds what you're looking at: the mob itself or the name tag over it
    public static void addLookedAt() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        Entity target = client.crosshairPickEntity;
        String name = "";
        if (target instanceof ArmorStand stand && stand.getCustomName() != null) {
            name = baseName(stand.getCustomName().getString());
        } else if (target != null) {
            if (target.getCustomName() != null) name = baseName(target.getCustomName().getString());
            if (name.isEmpty()) {
                // Hypixel puts the name on a separate invisible stand near the mob
                double best = 3 * 3;
                for (Entity entity : client.level.entitiesForRendering()) {
                    if (!(entity instanceof ArmorStand stand) || stand.getCustomName() == null) continue;
                    double dx = stand.getX() - target.getX(), dz = stand.getZ() - target.getZ();
                    double dy = stand.getY() - target.getY();
                    if (dy < -0.5 || dy > 4 || dx * dx + dz * dz > best) continue;
                    String candidate = baseName(stand.getCustomName().getString());
                    if (candidate.isEmpty()) continue;
                    best = dx * dx + dz * dz;
                    name = candidate;
                }
            }
        }
        if (name.isEmpty()) {
            say("Look at a mob (or its name) to add it.", ChatFormatting.RED);
        } else if (add(name)) {
            say("Highlighting " + name + ".", ChatFormatting.GREEN);
        } else {
            String removed = name;
            Settings.get().mobGlowNames.removeIf(n -> n.equalsIgnoreCase(removed));
            Settings.save();
            say("No longer highlighting " + name + ".", ChatFormatting.YELLOW);
        }
    }

    static boolean add(String name) {
        for (String listed : Settings.get().mobGlowNames) if (listed.equalsIgnoreCase(name)) return false;
        Settings.get().mobGlowNames.add(name);
        Settings.save();
        return true;
    }

    private static void say(String text, ChatFormatting color) {
        Minecraft.getInstance().player.sendSystemMessage(Component.literal("[BluesSkyblockClues] " + text).withStyle(color));
    }
}
