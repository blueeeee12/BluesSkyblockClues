package bluesskyblockclues.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

// Fishing helpers. To stay light, nothing looks at the world unless you've had your line out in the last two
// minutes, and then only twice a second. Sea creature names are from the Hypixel SkyBlock wiki (December 2026)
public class Fishing {
    // Legendary and Mythic catches, worth an alert
    static final Set<String> RARE = Set.of("Water Hydra", "Hub Guardian", "Alligator", "Titanoboa", "Puddle Jumper",
            "Frog Prince", "The Loch Emperor", "Nessie", "Silkbreeze", "Giant Isopod", "Thunder", "Fiery Scuttler",
            "Lord Jawbus", "Ragnarok", "Yeti", "Reindrake", "Phantom Fisher", "Grim Reaper", "Great White Shark",
            "Blue Ringed Octopus", "Wiki Tiki", "Abyssal Miner", "Plhlegblast", "Sea Emperor");
    private static final String[] OTHERS = {"Squid", "Night Squid", "Sea Walker", "Sea Witch", "Sea Archer",
            "Rider of the Deep", "Catfish", "Sea Leech", "Guardian Defender", "Deep Sea Protector", "Outpost Protector",
            "Trash Gobbler", "Dumpster Diver", "Banshee", "Bayou Sludge", "Atoll Croaker", "Lotus Guardian", "gorF",
            "Drowned Captain", "Bogged", "Wetwing", "Tadgang", "Ent", "Stridersurfer", "Haggard", "Brineling", "Sprawl",
            "Torrid", "Fried Chicken", "Volcanic Snail", "Fireproof Witch", "Magma Slug", "Moogma", "Lava Leech",
            "Pyroclastic Worm", "Magma Pillar", "Lava Flame", "Fire Eel", "Taurus", "Frosty", "Frozen Steve", "Grinch",
            "Nutcracker", "Jumpin' Jack", "Scarecrow", "Nightmare", "Werewolf", "Nurse Shark", "Blue Shark",
            "Tiger Shark", "Frog Man", "Inkling", "Snapping Turtle", "Manta Ray", "Mithril Grubber", "Oasis Sheep",
            "Oasis Rabbit", "Carrot King", "Agarimoo", "Water Worm", "Poisoned Water Worm", "Flaming Worm", "Lava Blaze",
            "Lava Pigman"};
    private static final Pattern CREATURE;
    static {
        Set<String> all = new HashSet<>(RARE);
        all.addAll(Set.of(OTHERS));
        // Longest first, so "Night Squid" wins over "Squid"
        String names = all.stream().sorted((a, b) -> b.length() - a.length()).map(Pattern::quote)
                .reduce((a, b) -> a + "|" + b).orElse("");
        CREATURE = Pattern.compile("\\[Lv\\d+\\].*?\\b(" + names + ")\\b");
    }
    private static final Pattern TROPHY = Pattern.compile("^TROPHY FISH! You caught an? (.+?) (BRONZE|SILVER|GOLD|DIAMOND)\\.?$");
    private static final String FULL = "There is not enough space for another Sea Creature!";
    private static final long ACTIVE = 120_000;

    private static final Map<Integer, Long> seen = new HashMap<>();
    private static long lastLine;
    private static long castAt;
    static final Activity activity = new Activity();
    private static long lastTick;
    private static int caught;
    private static int nearby;
    private static long oldest;
    private static boolean capWarned;
    private static final Set<Integer> oldWarned = new HashSet<>();
    private static final Map<String, Integer> trophies = new HashMap<>();
    private static int ticks;

    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Fishing::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            seen.clear();
            oldWarned.clear();
            nearby = 0;
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String text = ChatFormatting.stripFormatting(message.getString()).trim();
            onChat(text);
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "fishing"), (graphics, delta) -> {
            if (Settings.get().fishing && !Hud.editing() && active(System.currentTimeMillis())) {
                Hud.draw(graphics, "fishing", Cache.lines("fishing", () -> lines(System.currentTimeMillis())));
            }
        });
    }

    static void onChat(String text) {
        Settings s = Settings.get();
        if (!s.fishing) return;
        Matcher trophy = TROPHY.matcher(text);
        if (trophy.matches()) {
            trophies.merge(trophy.group(2), 1, Integer::sum);
        } else if (text.startsWith(FULL) && s.fishingCap) {
            Alerts.show("seacap", "SEA CREATURE CAP REACHED", Colors.rgb("alert"), 2500);
        }
    }

    private static boolean active(long now) {
        return now - lastLine < ACTIVE;
    }

    private static void tick(Minecraft client) {
        if (client.player == null || client.level == null) return;
        Settings s = Settings.get();
        long now = System.currentTimeMillis();
        // Running out of air, on Galatea or anywhere else
        if (s.airWarning && client.player.isUnderWater()) {
            int air = client.player.getAirSupply();
            if (air < client.player.getMaxAirSupply() / 4) Alerts.show("air", "LOW ON AIR!", Colors.rgb("alert"), 400);
        }
        if (!s.fishing) return;
        if (client.player.fishing != null) {
            if (castAt == 0) castAt = now;
            lastLine = now;
            // Fishing time counts while your line is out
            if (now - lastTick > 1000) {
                lastTick = now;
                activity.gain();
            }
        } else {
            castAt = 0;
        }
        if (!active(now)) {
            if (!seen.isEmpty()) {
                seen.clear();
                oldWarned.clear();
                nearby = 0;
            }
            return;
        }
        if (++ticks % 10 != 0) return;
        scan(client, s, now);
    }

    private static void scan(Minecraft client, Settings s, long now) {
        Set<Integer> here = new HashSet<>();
        long first = now;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || !stand.hasCustomName()
                    || stand.distanceToSqr(client.player) > 30 * 30) continue;
            String name = ChatFormatting.stripFormatting(stand.getCustomName().getString());
            Matcher m = CREATURE.matcher(name);
            if (!m.find()) continue;
            int id = stand.getId();
            here.add(id);
            Long since = seen.get(id);
            if (since == null) {
                seen.put(id, now);
                since = now;
                // Appearing right by you while you fish is your catch
                if (stand.distanceToSqr(client.player) < 12 * 12) {
                    caught++;
                    String creature = m.group(1);
                    if (RARE.contains(creature)) rare(client, s, creature);
                }
            }
            first = Math.min(first, since);
        }
        seen.keySet().retainAll(here);
        oldWarned.retainAll(here);
        nearby = here.size();
        oldest = here.isEmpty() ? 0 : now - first;
        if (s.fishingCap) {
            if (nearby >= s.fishingCapAt && !capWarned) {
                capWarned = true;
                Alerts.show("seacap", nearby + " SEA CREATURES OUT", Colors.rgb("alert"), 2500);
            } else if (nearby < s.fishingCapAt) {
                capWarned = false;
            }
        }
        if (s.fishingOld) {
            for (var entry : seen.entrySet()) {
                if (now - entry.getValue() > s.fishingOldMinutes * 60_000L && oldWarned.add(entry.getKey())) {
                    Alerts.show("seaold", "A SEA CREATURE IS " + s.fishingOldMinutes + " MINUTES OLD", Colors.rgb("alert"), 2500);
                }
            }
        }
    }

    private static void rare(Minecraft client, Settings s, String creature) {
        if (s.fishingRareAlert) {
            Alerts.show("searare", creature.toUpperCase() + "!", Colors.rgb("fishing"), 3000);
            client.player.playSound(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1, 1);
        }
        if (s.fishingParty) client.player.connection.sendCommand("pc I caught a " + creature + "!");
    }

    private static java.util.List<String> lines(long now) {
        Settings s = Settings.get();
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("Sea creatures nearby: " + nearby + (nearby > 0 ? " (oldest " + clock(oldest) + ")" : ""));
        out.add("Caught: " + caught + (caught > 0 ? " (" + Math.round(activity.perHour(caught, now)) + "/h)" : ""));
        if (Activity.shown() && activity.started()) out.add(activity.line(now));
        if (castAt > 0 && s.fishingBobber) out.add("Line out: " + String.format(java.util.Locale.ROOT, "%.1fs", (now - castAt) / 1000.0));
        if (!trophies.isEmpty()) {
            int total = trophies.values().stream().mapToInt(Integer::intValue).sum();
            StringBuilder line = new StringBuilder("Trophy fish: " + total);
            for (String tier : new String[] {"DIAMOND", "GOLD", "SILVER"}) {
                if (trophies.containsKey(tier)) line.append(", ").append(trophies.get(tier)).append(" ").append(tier.toLowerCase());
            }
            out.add(line.toString());
        }
        return out;
    }

    private static String clock(long millis) {
        long seconds = millis / 1000;
        return seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    static void reset() {
        caught = 0;
        activity.reset();
        trophies.clear();
    }

    // For the HUD editor
    static java.util.List<String> sample() {
        return java.util.List.of("Sea creatures nearby: 7 (oldest 3:12)", "Caught: 42 (310/h)", "Time: 8:07", "Line out: 12.3s",
                "Trophy fish: 5, 1 gold");
    }

    // For testing
    static boolean creature(String name) {
        return CREATURE.matcher(name).find();
    }
}
