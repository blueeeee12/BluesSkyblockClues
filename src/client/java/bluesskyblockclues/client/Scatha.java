// Worm cooldown and drop chance from the Hypixel SkyBlock wiki (December 2026)
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.decoration.ArmorStand;

// Counts your worm kills, times the next spawn and works out the pet odds
public class Scatha {
    // Base chance per Scatha kill. Every pet drop is Common now
    static final double PET_CHANCE = 0.0075;
    private static final long COOLDOWN = 30_000;
    // A worm left alone this long burrows away, so it wasn't killed
    private static final long LIFETIME = 29_000;
    private static final String SPAWN = "You hear the sound of something approaching...";
    private static final Pattern WORM = Pattern.compile("\\[Lv\\d+\\]\\W*(Scatha|Stone ?[Ww]orm|Worm)\\b");
    private static final Pattern DEAD = Pattern.compile("(?<![\\d,.])0(?:/[\\d,.]+[kM]?)?\\s*❤");

    private static long spawnedAt;
    private static long readyAt;
    private static boolean announced = true;
    private static ArmorStand worm;
    private static boolean scatha;
    private static double wormDistance;
    private static Object level;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) onChat(ChatFormatting.stripFormatting(message.getString()).trim());
        });
        ClientReceiveMessageEvents.GAME_CANCELED.register((message, overlay) -> {
            if (!overlay) onChat(ChatFormatting.stripFormatting(message.getString()).trim());
        });
        ClientTickEvents.END_CLIENT_TICK.register(Scatha::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "scatha"), (graphics, delta) -> {
            if (Settings.get().scatha && !Hud.editing() && Stats.area().equals("Crystal Hollows")) {
                Hud.draw(graphics, "scatha", lines(System.currentTimeMillis()));
            }
        });
    }

    static void onChat(String text) {
        Settings s = Settings.get();
        if (text.equals(SPAWN)) {
            spawnedAt = System.currentTimeMillis();
            worm = null;
            if (!s.scathaTimerOnKill) startTimer();
        } else if (text.startsWith("PET DROP!") && text.matches(".*\\bScatha\\b.*")) {
            s.scathaPets++;
            s.scathaSincePet = 0;
            Settings.save();
        }
    }

    private static void startTimer() {
        readyAt = System.currentTimeMillis() + COOLDOWN;
        announced = false;
    }

    // "Scatha", "Worm" or null if the name tag isn't a worm
    static String wormType(String name) {
        Matcher m = WORM.matcher(name);
        if (!m.find()) return null;
        return m.group(1).equals("Scatha") ? "Scatha" : "Worm";
    }

    static boolean dead(String name) {
        return DEAD.matcher(name).find();
    }

    private static void tick(Minecraft client) {
        if (client.level != level) {
            level = client.level;
            worm = null;
            spawnedAt = 0;
            readyAt = 0;
            announced = true;
        }
        if (client.player == null || client.level == null) return;
        long now = System.currentTimeMillis();

        if (!announced && now >= readyAt) {
            announced = true;
            if (Settings.get().scatha && Settings.get().scathaSound) {
                client.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1, 0.6f);
            }
        }

        // Right after your spawn message, find the worm that appeared
        if (worm == null && now - spawnedAt < 4_000) {
            for (var entity : client.level.entitiesForRendering()) {
                if (!(entity instanceof ArmorStand stand) || !stand.hasCustomName()
                        || stand.distanceToSqr(client.player) > 40 * 40) continue;
                String name = stand.getCustomName().getString();
                String type = wormType(ChatFormatting.stripFormatting(name));
                if (type == null || dead(name)) continue;
                worm = stand;
                scatha = type.equals("Scatha");
                break;
            }
        }
        if (worm == null) return;

        boolean died = worm.hasCustomName() && dead(ChatFormatting.stripFormatting(worm.getCustomName().getString()));
        if (!worm.isRemoved() && !died) {
            wormDistance = worm.distanceToSqr(client.player);
            return;
        }
        // Disappearing far away just means it left your view
        if (died || now - spawnedAt < LIFETIME && wormDistance < 48 * 48) killed(scatha);
        worm = null;
        spawnedAt = 0;
    }

    static final Activity activity = new Activity();
    private static int sessionKills;

    static void killed(boolean wasScatha) {
        Settings s = Settings.get();
        activity.gain();
        sessionKills++;
        if (wasScatha) {
            s.scathaKills++;
            s.scathaSincePet++;
        } else {
            s.wormKills++;
        }
        if (s.scathaTimerOnKill) startTimer();
        Settings.save();
    }

    static double chance(int magicFind) {
        return Math.min(1, PET_CHANCE * (1 + magicFind / 100.0));
    }

    // Chance of seeing at least one pet in this many kills
    static double atLeastOne(int kills, int magicFind) {
        return 1 - Math.pow(1 - chance(magicFind), kills);
    }

    static int killsFor(double goal, int magicFind) {
        return (int) Math.ceil(Math.log(1 - goal) / Math.log(1 - chance(magicFind)));
    }

    static String percent(double part) {
        return String.format("%.1f%%", part * 100);
    }

    static List<String> lines(long now) {
        Settings s = Settings.get();
        List<String> lines = new ArrayList<>();
        lines.add("Scathas: " + s.scathaKills + "  Stoneworms: " + s.wormKills);
        lines.add("Since last pet: " + s.scathaSincePet + "  Pets: " + s.scathaPets);
        lines.add("Pet odds by now: " + percent(atLeastOne(s.scathaSincePet, s.scathaMagicFind)));
        if (s.scathaTimer) {
            lines.add(now < readyAt ? "Next worm: " + (readyAt - now + 999) / 1000 + "s" : "Worm can spawn");
        }
        if (worm != null) lines.add((scatha ? "Scatha" : "Stoneworm") + " alive");
        if (activity.started()) {
            lines.add(String.format("Worms: %,.0f/h", activity.perHour(sessionKills, now)));
            if (Activity.shown()) lines.add(activity.line(now));
        }
        return lines;
    }

    static void reset() {
        Settings s = Settings.get();
        s.scathaKills = 0;
        s.wormKills = 0;
        s.scathaSincePet = 0;
        s.scathaPets = 0;
        activity.reset();
        sessionKills = 0;
        Settings.save();
    }

    static void adjust(int by) {
        Settings s = Settings.get();
        s.scathaKills = Math.max(0, s.scathaKills + by);
        s.scathaSincePet = Math.max(0, s.scathaSincePet + by);
        Settings.save();
    }
}
