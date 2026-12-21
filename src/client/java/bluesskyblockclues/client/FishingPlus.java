// Fishing features ported from Feesh by Sleepy-Panda (Apache-2.0), https://github.com/Sleepy-Panda/Feesh
// The sea creature list (data/seacreatures.json), chat formats, rare-drop and armor lists come from it
package bluesskyblockclues.client;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

// Fishing alerts, chat helpers, a sea creature tracker, item slot text and world helpers. Everything here reads chat
// lines, name tags and items; nothing is clicked or done for you, and party messages are only sent when turned on
public class FishingPlus {
    record Creature(String name, String rarity, String message, boolean rare, boolean doubleHook) {}

    static final List<Creature> CREATURES = new ArrayList<>();
    private static final Map<String, Creature> BY_MESSAGE = new HashMap<>();
    private static final Map<String, Creature> BY_NAME = new HashMap<>();
    private static final Set<String> DOUBLE_HOOK = Set.of("It's a Double Hook!", "It's a Double Hook! Woot woot!");
    private static final Pattern PARTY = Pattern.compile("^Party > (?:\\[[^\\]]+\\] )?(\\w+): (.*)$");
    private static final Pattern P_FEESH = Pattern.compile("^--> (?:A|An) (.+) has spawned.*<--$");
    private static final Pattern P_FEESH_DH = Pattern.compile("^--> DOUBLE HOOK! Two (.+)s have spawned.*<--$");
    private static final Pattern P_SH = Pattern.compile("^(DOUBLE HOOK: )?I caught (?:a|an) (.+)!$");
    private static final Pattern P_RFU = Pattern.compile("^WOAH! (?:A|An) (.+) just surfaced!( \\(Double Hook\\))?.*$");
    private static final Pattern RARE_DROP = Pattern.compile("^(?:RARE DROP!|PRAY TO RNGESUS DROP!|CRAZY RARE DROP!) (.+?)(?: \\(\\+\\d+.? Magic Find\\))?$");
    private static final Pattern TREASURE = Pattern.compile("^. (GOOD JUNK|GREAT JUNK|OUTSTANDING JUNK|GOOD|GREAT|OUTSTANDING|MUSICAL) CATCH!.*");
    private static final Pattern TROPHY = Pattern.compile("^. TROPHY (FISH|FROG)! You caught (?:(?:a|an) )?(.+?) (BRONZE|SILVER|GOLD|DIAMOND)(?: x\\d+)?!$");
    private static final Pattern DISCOVERY = Pattern.compile("^NEW DISCOVERY: (.+)$");
    private static final Pattern REINDRAKE = Pattern.compile("^WOAH! (.+?) summoned (a|(?i:two)) Reindrakes? from the depths!$");
    private static final Pattern PET_LEVEL = Pattern.compile("^Your (.+?) leveled up to level (\\d+)!$");
    private static final Pattern SALT = Pattern.compile("^SALT: Your (.+?) has expired!$");
    private static final Pattern DIED = Pattern.compile("^ ?\u2620 You were killed by (Ragnarok|Thunder|Lord Jawbus|Jawbus Follower|Wiki Tiki|Wiki Tiki Laser Totem|Titanoboa|Nessie|Torrid|Silkbreeze|Giant Isopod)\\.$");
    private static final Pattern TIME = Pattern.compile("^(\\d{1,2}):(\\d{2})(am|pm)\\b.*");
    // Rare drops Feesh shares and alerts on
    private static final List<String> RARE_DROPS = List.of("Lucky Clover Core", "Deep Sea Orb", "Radioactive Vial", "Magma Core",
            "Tiki Mask", "Titanoboa Shed", "Snake Eyes", "Octopus Tendril", "Troubled Bubble", "Scuttler Shell", "Burnt Texts",
            "Flash", "Pyroclasm", "Piscary", "Vibrant Coral", "True Ice", "Prince's Crown Jewel", "Distant Echo",
            "Reinforced Netting", "Water Hyacinth", "Severed Pincer", "Chain of the End Times", "Brimstone Handle",
            "Mound of Seagrass", "Isopod Husk", "Baby Yeti", "Megalodon", "Flying Fish", "Hermit Crab", "Ammonite", "Penguin",
            "Dolphin", "Squid", "Phoenix", "Golden Dragon", "Reaper Mask");
    private static final List<String> FISHING_ARMOR = List.of("MAGMA_LORD_", "THUNDER_", "SHARK_SCALE_", "SPONGE_", "ANGLER_",
            "ABYSSAL_", "DIVER_", "SALMON_", "BACKWATER_", "SLUG_BOOTS", "MOOGMA_LEGGINGS", "FLAMING_CHESTPLATE", "TAURUS_HELMET",
            "TIKI_MASK", "WATER_HYDRA_HEAD", "FROGGLES", "RED_SWEATER", "SQUID_HAT", "BRONZE_HUNTER_", "SILVER_HUNTER_",
            "GOLD_HUNTER_", "DIAMOND_HUNTER_", "FROZEN_BLAZE_");
    private static final Set<String> RECOMB_ITEMS = Set.of("Slug Boots", "Moogma Leggings", "Flaming Chestplate", "Taurus Helmet",
            "Blade of the Volcano", "Staff of the Volcano", "Fairy's Polo", "Fairy's Fedora", "Fairy's Trousers", "Fairy's Galoshes",
            "Squid Boots", "Rabbit Hat", "Water Hydra Head", "Lucky Hoof", "Tiki Mask");
    private static final Map<String, Integer> BOTTLES = Map.of("Empty Thunder in a Bottle", 50_000, "Thunder in a Bottle", 50_000,
            "Empty Storm Bottle", 500_000, "Empty Hurricane Bottle", 5_000_000);
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    // ---- This session's numbers ----
    private static final Map<String, Integer> caught = new LinkedHashMap<>();
    private static final Map<String, Integer> sinceLast = new HashMap<>();
    private static final Map<String, Integer> treasures = new LinkedHashMap<>();
    private static final Map<String, Integer> drops = new LinkedHashMap<>();
    private static int catches, doubleHooks, dhStreak, treasureStreak, greatStreak, festivalSharks, festivalGreatWhites;
    private static long firstCatch, lastCatch;
    private static boolean doubleHook, festival, baitSackOff, wasFishing, wormSeen;
    private static long spiritMaskAt;
    private static String lastTimeAlert = "";
    private static final List<Entity> rareMobs = new ArrayList<>();
    private static final List<ArmorStand> hotspots = new ArrayList<>();
    private static final Set<Integer> hotspotsSeen = new java.util.HashSet<>();
    private static int ticks;
    // The hook timer: Hypixel's countdown over your bobber ("1.2", then "!!!"), or how long it's been out
    private static String hookText = "";
    private static boolean hookReady;
    private static final Pattern HOOK_TIMER = Pattern.compile("^\\d+(\\.\\d+)?s?$");

    public static void init() {
        try (var in = FishingPlus.class.getResourceAsStream("/assets/bluesskyblockclues/data/seacreatures.json")) {
            for (var e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray()) {
                var o = e.getAsJsonObject();
                Creature c = new Creature(o.get("name").getAsString(), o.get("rarity").getAsString(), o.get("message").getAsString(),
                        o.get("rare").getAsBoolean(), o.get("doubleHook").getAsBoolean());
                CREATURES.add(c);
                BY_MESSAGE.put(c.message(), c);
                BY_NAME.put(c.name().toUpperCase(Locale.ROOT), c);
            }
        } catch (Exception e) {
            System.out.println("[BluesSkyblockClues] Couldn't read the sea creature list: " + e);
        }
        // Messages that can be hidden or shortened go through here; everything else just listens
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || allow(ChatFormatting.stripFormatting(message.getString())));
        ClientTickEvents.END_CLIENT_TICK.register(FishingPlus::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> {
            Settings s = Settings.get();
            if (s.fishHighlightRare) for (Entity e : rareMobs) if (!e.isRemoved()) Glow.outline(e, e.getBoundingBox().inflate(0.1), 0xFFFF55FF, false);
            if (s.fishHotspot) for (ArmorStand h : hotspots) if (!h.isRemoved()) Markers.mark(h.blockPosition(), "Hotspot", 0xFFFF55FF, false);
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "seacreatures"), (g, d) -> {
            if (!Settings.get().fishScTracker || Hud.editing() || catches == 0) return;
            Hud.draw(g, "seacreatures", trackerLines());
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "hooktimer"), (g, d) -> {
            if (!Settings.get().fishHookTimer || Hud.editing() || hookText.isEmpty()) return;
            var font = Minecraft.getInstance().font;
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(g.guiWidth() / 2f, g.guiHeight() / 2f - 30);
            pose.scale(2, 2);
            g.centeredText(font, hookText, 0, 0, hookReady ? 0xFFFF5555 : 0xFFFFFF55);
            pose.popMatrix();
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "fishextra"), (g, d) -> {
            if (Hud.editing()) return;
            List<String> lines = extraLines();
            if (!lines.isEmpty()) Hud.draw(g, "fishextra", lines);
        });
    }

    private static Settings s() {
        return Settings.get();
    }

    private static void say(String text, ChatFormatting color) {
        var p = Minecraft.getInstance().player;
        if (p != null) p.sendSystemMessage(Component.literal("[BluesSkyblockClues] " + text).withStyle(color));
    }

    private static void alert(String key, String text, int rgb) {
        Alerts.show(key, text, rgb, 3000);
        var p = Minecraft.getInstance().player;
        if (p != null && s().fishSounds) p.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f, 1.2f);
    }

    private static void party(String text) {
        var p = Minecraft.getInstance().player;
        if (p != null) p.connection.sendCommand("pc " + text);
    }

    private static int rarityColor(String rarity) {
        return switch (rarity) {
            case "UNCOMMON" -> 0x55FF55;
            case "RARE" -> 0x5555FF;
            case "EPIC" -> 0xAA00AA;
            case "LEGENDARY" -> 0xFFAA00;
            case "MYTHIC" -> 0xFF55FF;
            default -> 0xFFFFFF;
        };
    }

    private static String article(String name) {
        return "AEIOU".indexOf(Character.toUpperCase(name.charAt(0))) >= 0 ? "An" : "A";
    }

    // False for messages that should be hidden
    private static boolean allow(String text) {
        try {
            return handle(text.strip());
        } catch (Exception e) {
            return true;
        }
    }

    private static boolean handle(String text) {
        Settings s = s();
        if (DOUBLE_HOOK.contains(text)) {
            doubleHook = true;
            return !s.fishCompact;
        }
        Creature c = BY_MESSAGE.get(text);
        if (c != null) {
            boolean dh = c.doubleHook() && doubleHook;
            doubleHook = false;
            caughtCreature(c, dh);
            if (s.fishCompact) {
                say((dh ? "DOUBLE HOOK! " : "") + article(c.name()) + " " + c.name() + (dh ? " x2" : ""), ChatFormatting.AQUA);
                return false;
            }
            return true;
        }
        Matcher m;
        if ((m = TREASURE.matcher(text)).matches()) {
            treasures.merge(m.group(1), 1, Integer::sum);
            treasureStreak++;
            greatStreak = m.group(1).contains("GREAT") || m.group(1).contains("OUTSTANDING") ? greatStreak + 1 : 0;
            best("Treasure catch streak", treasureStreak);
            best("Great / Outstanding streak", greatStreak);
            return true;
        }
        if ((m = TROPHY.matcher(text)).matches()) {
            String rarity = m.group(3);
            return !(m.group(1).equals("FISH") ? s.fishHideTrophy.contains(rarity) : s.fishHideFrog.contains(rarity));
        }
        if ((m = DISCOVERY.matcher(text)).matches()) {
            if (s.fishTrophyDiscovered) alert("trophy", "NEW: " + m.group(1), 0x55FFFF);
            if (s.fishShareTrophy) party("NEW DISCOVERY: " + m.group(1));
            return true;
        }
        if ((m = RARE_DROP.matcher(text)).matches()) {
            String item = m.group(1).strip();
            for (String drop : RARE_DROPS) {
                if (!item.contains(drop)) continue;
                drops.merge(drop, 1, Integer::sum);
                if (s.fishRareDropAlert) alert("fishdrop", "RARE DROP: " + item, 0xFFAA00);
                if (s.fishShareDrops) party("RARE DROP! " + item);
                break;
            }
            return true;
        }
        if ((m = PARTY.matcher(text)).matches()) {
            partyMessage(m.group(1), m.group(2));
            return true;
        }
        if (text.contains("LOOT SHARE") && s.fishHideLootshare && wearingFrozenBlaze()) return false;
        if ((m = REINDRAKE.matcher(text)).matches()) {
            if (s.fishAnyReindrake) {
                alert("reindrake", "REINDRAKE SPAWNED!", 0xFF5555);
                var p = Minecraft.getInstance().player;
                if (p != null) p.sendSystemMessage(Component.literal("[BluesSkyblockClues] Click to warp to Jerry's Workshop")
                        .withStyle(st -> st.withColor(ChatFormatting.YELLOW).withClickEvent(new ClickEvent.RunCommand("/warp workshop"))));
            }
            return true;
        }
        if ((m = PET_LEVEL.matcher(text)).matches()) {
            int level = Integer.parseInt(m.group(2));
            String pet = m.group(1);
            int max = pet.contains("Golden Dragon") || pet.contains("Jade Dragon") || pet.contains("Rose Dragon") ? 200 : 100;
            if (s.fishPetMax && level >= max) alert("petmax", pet.toUpperCase(Locale.ROOT) + " IS MAX LEVEL!", 0x55FF55);
            return true;
        }
        if ((m = SALT.matcher(text)).matches()) {
            if (s.fishSalt) alert("salt", m.group(1).toUpperCase(Locale.ROOT) + " EXPIRED", 0xFFFF55);
            return true;
        }
        if (DIED.matcher(text).matches()) {
            if (s.fishDeathMessage) party("--> I was killed, please wait for me until I come back <--");
            return true;
        }
        if (text.equals("Second Wind Activated! Your Spirit Mask saved your life!")) {
            if (s.fishSpiritMask) alert("spirit", "SPIRIT MASK USED", 0xFF5555);
            spiritMaskAt = System.currentTimeMillis();
            return true;
        }
        if (text.equals("Automatically picked up the Chum Bucket you left back there!") && s.fishChum) alert("chum", "CHUM BUCKET PICKED UP", 0xFFFF55);
        if (text.equals("You spot a Golden Fish surface from beneath the lava!") && s.fishGoldenFish) alert("goldfish", "GOLDEN FISH!", 0xFFAA00);
        if (text.equals("Your Wormhole closed up...") && s.fishWormhole) alert("wormhole", "WORMHOLE GONE", 0xAA00AA);
        if (text.endsWith("has fully charged!") && (text.contains("thunder") || text.contains("Storm") || text.contains("Hurricane")) && s.fishBottle) {
            alert("bottle", "BOTTLE CHARGED", 0x55FFFF);
        }
        if (text.equals("Use Baits From Sacks are now disabled!")) baitSackOff = true;
        if (text.equals("Use Baits From Sacks are now enabled!")) baitSackOff = false;
        if (text.contains("FISHING FESTIVAL") && text.contains("started")) {
            festival = true;
            festivalSharks = festivalGreatWhites = 0;
        }
        if (festival && text.contains("Fishing Festival") && text.contains("over")) {
            festival = false;
            if (s.fishFestival) {
                alert("festival", "FISHING FESTIVAL OVER", 0x55FFFF);
                say("Sharks this festival: " + festivalSharks + " (" + festivalGreatWhites + " Great White)", ChatFormatting.AQUA);
            }
            best("Sharks in one festival", festivalSharks);
            best("Great Whites in one festival", festivalGreatWhites);
        }
        return true;
    }

    private static void caughtCreature(Creature c, boolean dh) {
        Settings s = s();
        long now = System.currentTimeMillis();
        if (firstCatch == 0) firstCatch = now;
        lastCatch = now;
        int n = dh ? 2 : 1;
        catches++;
        caught.merge(c.name(), n, Integer::sum);
        if (dh) {
            doubleHooks++;
            dhStreak++;
            best("Double Hook streak", dhStreak);
        } else {
            dhStreak = 0;
        }
        treasureStreak = 0;
        greatStreak = 0;
        for (Creature r : CREATURES) if (r.rare()) sinceLast.merge(r.name(), 1, Integer::sum);
        if (c.name().contains("Shark") && festival) {
            festivalSharks += n;
            if (c.name().equals("Great White Shark")) festivalGreatWhites += n;
        }
        if (!c.rare()) return;
        int since = sinceLast.getOrDefault(c.name(), 0);
        sinceLast.put(c.name(), 0);
        if (s.fishRareAlert) alert("seacreature", (dh ? "DOUBLE HOOK! " : "") + c.name().toUpperCase(Locale.ROOT) + (dh ? " x2" : ""), rarityColor(c.rarity()));
        if (since > 1) say(c.name() + " after " + since + " catches", ChatFormatting.GRAY);
        if (s.fishShareCreatures) {
            party(dh ? "--> DOUBLE HOOK! Two " + c.name().toUpperCase(Locale.ROOT) + "s have spawned <--"
                    : "--> " + article(c.name()) + " " + c.name().toUpperCase(Locale.ROOT) + " has spawned <--");
        }
        if (s.fishShareAllChat && c.rarity().equals("MYTHIC")) {
            var p = Minecraft.getInstance().player;
            if (p != null) p.connection.sendCommand("ac " + c.name() + " spawned at x: " + p.getBlockX() + ", y: " + p.getBlockY() + ", z: " + p.getBlockZ());
        }
    }

    private static void partyMessage(String who, String msg) {
        Settings s = s();
        var me = Minecraft.getInstance().player;
        if (me == null || who.equals(me.getGameProfile().name())) return;
        if (msg.equalsIgnoreCase("Lootshare!") && s.fishLootshareAlert) alert("lootshare", "LOOTSHARE!", 0xFFFF55);
        if (msg.equals("--> I was killed, please wait for me until I come back <--") && s.fishDeathMessage) alert("partydeath", who + " DIED", 0xFF5555);
        if (s.fishPartyCommands && msg.startsWith("!bsc")) partyCommand(msg.substring(4).strip().toLowerCase(Locale.ROOT));
        if (!s.fishRareAlert) return;
        String name = null;
        boolean dh = false;
        Matcher m;
        if ((m = P_FEESH_DH.matcher(msg)).matches()) {
            name = m.group(1);
            dh = true;
        } else if ((m = P_FEESH.matcher(msg)).matches()) {
            name = m.group(1);
        } else if ((m = P_SH.matcher(msg)).matches()) {
            name = m.group(2);
            dh = m.group(1) != null;
        } else if ((m = P_RFU.matcher(msg)).matches()) {
            name = m.group(1);
            dh = m.group(2) != null;
        }
        if (name == null) return;
        Creature c = BY_NAME.get(name.toUpperCase(Locale.ROOT));
        if (c == null || !c.rare()) return;
        alert("seacreature", who + ": " + (dh ? "DOUBLE " : "") + c.name().toUpperCase(Locale.ROOT), rarityColor(c.rarity()));
    }

    // "!bsc", "!bsc sc", "!bsc rate", "!bsc dh": answers in party chat with this session's numbers
    private static void partyCommand(String what) {
        switch (what) {
            case "", "help" -> party("BluesSkyblockClues: !bsc sc (sea creatures), !bsc rate (per hour), !bsc dh (double hooks)");
            case "sc" -> {
                StringBuilder b = new StringBuilder("Sea creatures: " + catches + " caught.");
                caught.forEach((k, v) -> {
                    Creature c = BY_NAME.get(k.toUpperCase(Locale.ROOT));
                    if (c != null && c.rare()) b.append(" ").append(k).append(": ").append(v).append(".");
                });
                party(b.toString());
            }
            case "rate" -> party(String.format(Locale.ROOT, "%.0f sea creatures per hour", perHour()));
            case "dh" -> party("Double hooks: " + doubleHooks + " of " + catches
                    + String.format(Locale.ROOT, " (%.1f%%)", catches == 0 ? 0 : doubleHooks * 100.0 / catches));
            default -> {}
        }
    }

    private static double perHour() {
        long span = Math.max(60_000, lastCatch - firstCatch);
        return catches * 3_600_000.0 / span;
    }

    private static void best(String name, int value) {
        var bests = s().fishBests;
        int old = bests.getOrDefault(name, 0);
        if (value <= old) return;
        if (old > 0 && value > 2) say("New personal best! " + name + ": " + value, ChatFormatting.GOLD);
        bests.put(name, value);
        Settings.save();
    }

    static List<String> personalBests() {
        List<String> out = new ArrayList<>();
        s().fishBests.forEach((k, v) -> out.add(k + ": " + v));
        return out;
    }

    private static boolean wearingFrozenBlaze() {
        var p = Minecraft.getInstance().player;
        if (p == null) return false;
        for (EquipmentSlot slot : ARMOR) if (Cache.data(p.getItemBySlot(slot)).getStringOr("id", "").startsWith("FROZEN_BLAZE_")) return true;
        return false;
    }

    private static boolean fishingArmor(ItemStack piece) {
        String id = Cache.data(piece).getStringOr("id", "");
        for (String prefix : FISHING_ARMOR) if (id.startsWith(prefix)) return true;
        var lore = piece.get(DataComponents.LORE);
        if (lore != null) {
            for (var l : lore.lines()) {
                String t = Hy.plain(l.getString());
                if (t.startsWith("Sea Creature Chance:") || t.startsWith("Fishing Speed:") || t.startsWith("Treasure Chance:")
                        || t.startsWith("Trophy Chance:")) return true;
            }
        }
        return false;
    }

    private static void tick(Minecraft client) {
        if (client.player == null || client.level == null) return;
        Settings s = s();
        var p = client.player;
        boolean fishing = p.fishing != null;
        // Just cast
        if (fishing && !wasFishing) {
            String held = Hy.plain(p.getMainHandItem().getHoverName().getString());
            if (s.fishWrongTool && (held.contains("Grappling Hook") || held.contains("Zombie Commander Whip"))) alert("wrongtool", "THAT'S NOT A FISHING ROD", 0xFF5555);
            if (s.fishBaitSack && baitSackOff) alert("baitsack", "BAITS FROM SACKS ARE OFF", 0xFFFF55);
            if (s.fishNoArmor && !Stats.area().isEmpty()) {
                int pieces = 0;
                for (EquipmentSlot slot : ARMOR) if (fishingArmor(p.getItemBySlot(slot))) pieces++;
                if (pieces == 0) alert("noarmor", "EQUIP FISHING ARMOR!", 0xFF5555);
            }
        }
        wasFishing = fishing;
        hookTimer(client);
        if (++ticks % 10 != 0) return;
        // Spirit Mask is back after 30 seconds
        if (spiritMaskAt != 0 && System.currentTimeMillis() - spiritMaskAt > 30_000) {
            spiritMaskAt = 0;
            if (s.fishSpiritMask) alert("spirit", "SPIRIT MASK READY", 0x55FF55);
        }
        // Day and night, from the scoreboard clock
        for (String line : Markers.sidebar()) {
            Matcher m = TIME.matcher(line.strip());
            if (!m.matches()) continue;
            String at = m.group(1) + ":" + m.group(2) + m.group(3);
            boolean day = at.equals("6:00am"), night = at.equals("7:00pm");
            if (s.fishDayNight && (day || night) && !at.equals(lastTimeAlert)) alert("daynight", day ? "DAY STARTED" : "NIGHT STARTED", 0xFFFF55);
            lastTimeAlert = at;
        }
        // Air, where you fish under water
        String area = Stats.area();
        if (s.fishOutOfAir && (area.contains("Moonglade") || area.contains("Torrhus")) && p.isUnderWater()
                && p.getAirSupply() < p.getMaxAirSupply() / 4) {
            alert("air", "OUT OF AIR!", 0xFF5555);
        }
        rareMobs.clear();
        List<ArmorStand> hotspotNow = new ArrayList<>();
        boolean worm = false;
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof ArmorStand stand) || stand.getCustomName() == null) continue;
            String name = Hy.plain(stand.getCustomName().getString());
            if (name.equals("HOTSPOT")) {
                hotspotNow.add(stand);
                if (hotspotsSeen.add(stand.getId()) && s.fishHotspot && stand.distanceToSqr(p) < 60 * 60) {
                    alert("hotspot", "HOTSPOT NEARBY", 0xFF55FF);
                    if (s.fishShareHotspot) {
                        String where = "x: " + stand.getBlockX() + ", y: " + stand.getBlockY() + ", z: " + stand.getBlockZ();
                        p.sendSystemMessage(Component.literal("[BluesSkyblockClues] Hotspot at " + where + ". Click to share it with your party")
                                .withStyle(st -> st.withColor(ChatFormatting.LIGHT_PURPLE).withClickEvent(new ClickEvent.RunCommand("/pc Hotspot at " + where))));
                    }
                }
            }
            if (name.contains("Worm the Fish")) worm = true;
            if (s.fishHighlightRare) {
                for (Creature c : CREATURES) {
                    if (!c.rare() || !name.contains(c.name())) continue;
                    Entity mob = MobGlow.mobUnder(client, stand);
                    if (mob != null) rareMobs.add(mob);
                    break;
                }
            }
        }
        for (ArmorStand old : hotspots) {
            if (!hotspotNow.contains(old) && old.distanceToSqr(p) < 40 * 40 && s.fishHotspot) alert("hotspot", "HOTSPOT GONE", 0xAA00AA);
        }
        hotspots.clear();
        hotspots.addAll(hotspotNow);
        if (worm && !wormSeen && s.fishWorm) alert("worm", "WORM THE FISH!", 0xFFAA00);
        wormSeen = worm;
    }

    private static void hookTimer(Minecraft client) {
        var hook = client.player.fishing;
        hookText = "";
        hookReady = false;
        if (hook == null || !s().fishHookTimer) return;
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof ArmorStand stand) || stand.getCustomName() == null || stand.distanceToSqr(hook) > 5 * 5) continue;
            String name = Hy.plain(stand.getCustomName().getString()).strip();
            if (name.equals("!!!")) {
                hookReady = true;
                hookText = "!!!";
                return;
            }
            if (s().fishHookMode == 0 && HOOK_TIMER.matcher(name).matches()) hookText = name.endsWith("s") ? name : name + "s";
        }
        if (s().fishHookMode == 1) hookText = String.format(Locale.ROOT, "%.1fs", hook.tickCount / 20.0);
    }

    // Other players' hooks, players right by your bobber, and Tadgang name tags, when those are turned on
    public static boolean hidden(Entity entity) {
        Settings s = s();
        var me = Minecraft.getInstance().player;
        if (me == null) return false;
        if (s.fishHideHooks && entity instanceof FishingHook hook && hook.getPlayerOwner() != me) return true;
        if (s.fishHidePlayersNearBobber && me.fishing != null && entity instanceof Player other && other != me
                && other.getUUID().version() == 4 && other.distanceToSqr(me.fishing) < 6 * 6) return true;
        return s.fishHideTadgang && entity instanceof ArmorStand stand && stand.getCustomName() != null
                && stand.getCustomName().getString().contains("Tadgang");
    }

    static List<String> trackerLines() {
        List<String> out = new ArrayList<>();
        out.add("Sea creatures: " + catches + String.format(Locale.ROOT, "  (%.0f/h)", perHour()));
        List<Map.Entry<String, Integer>> list = new ArrayList<>(caught.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());
        int total = caught.values().stream().mapToInt(Integer::intValue).sum();
        for (var e : list.subList(0, Math.min(10, list.size()))) {
            out.add(String.format(Locale.ROOT, "  %s: %d (%.1f%%)", e.getKey(), e.getValue(), e.getValue() * 100.0 / Math.max(1, total)));
        }
        out.add(String.format(Locale.ROOT, "Double hooks: %d (%.1f%%)", doubleHooks, doubleHooks * 100.0 / Math.max(1, catches)));
        // Catches since the last of each rare one caught this session
        for (String name : caught.keySet()) {
            Creature c = BY_NAME.get(name.toUpperCase(Locale.ROOT));
            if (c != null && c.rare()) out.add("  Since last " + name + ": " + sinceLast.getOrDefault(name, 0));
        }
        if (!treasures.isEmpty()) {
            StringBuilder b = new StringBuilder("Treasure:");
            treasures.forEach((k, v) -> b.append(" ").append(k.toLowerCase(Locale.ROOT)).append(" ").append(v));
            out.add(b.toString());
        }
        if (!drops.isEmpty()) {
            StringBuilder b = new StringBuilder("Drops:");
            drops.forEach((k, v) -> b.append(" ").append(k).append(" ").append(v));
            out.add(b.toString());
        }
        if (festival) out.add("Festival sharks: " + festivalSharks + " (" + festivalGreatWhites + " Great White)");
        return out;
    }

    // Nearby players and hooks, bait left, and the health of rare sea creatures near you
    static List<String> extraLines() {
        Settings s = s();
        var mc = Minecraft.getInstance();
        List<String> out = new ArrayList<>();
        if (mc.player == null || mc.level == null || mc.player.fishing == null && System.currentTimeMillis() - lastCatch > 120_000) return out;
        if (s.fishNearby) {
            int players = 0, hooks = 0;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == mc.player || e.distanceToSqr(mc.player) > 30 * 30) continue;
                if (e instanceof Player pl && pl.getUUID().version() == 4) players++;
                if (e instanceof FishingHook) hooks++;
            }
            out.add("Nearby: " + players + " players, " + hooks + " hooks");
        }
        if (s.fishBait) {
            ItemStack bait = mc.player.getInventory().getItem(8);
            String name = Hy.plain(bait.getHoverName().getString());
            if (!bait.isEmpty() && name.contains("Bait")) {
                out.add("Bait: " + name + " x" + bait.getCount());
                if (bait.getCount() < 10) Alerts.show("bait", "RUNNING OUT OF BAIT", 0xFFFF55, 1000);
            }
        }
        if (s.fishScHp) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof ArmorStand stand) || stand.getCustomName() == null || stand.distanceToSqr(mc.player) > 30 * 30) continue;
                String name = Hy.plain(stand.getCustomName().getString());
                if (name.indexOf('\u2764') < 0) continue;
                for (Creature c : CREATURES) {
                    if (c.rare() && name.contains(c.name())) {
                        out.add(name.replaceAll("^\\[Lv\\d+\\]\\s*", ""));
                        break;
                    }
                }
            }
        }
        return out;
    }

    // Slot text: bottle charge, R on recombobulated fishing drops, rod parts, trash books
    public static void drawSlot(GuiGraphicsExtractor g, Slot slot) {
        Settings s = s();
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        String name = Hy.plain(stack.getHoverName().getString()).replaceAll("^[^A-Za-z]+", "").strip();
        var data = Cache.data(stack);
        if (s.fishBottleProgress && BOTTLES.containsKey(name)) {
            double charge = data.getDoubleOr("thunder_charge", 0);
            String pct = Math.min(100, (int) (charge * 100 / BOTTLES.get(name))) + "%";
            g.text(font, pct, slot.x + 17 - font.width(pct), slot.y + 9, 0xFF54FCFC, true);
        }
        if (s.fishRecombFlag && data.getIntOr("rarity_upgrades", 0) == 1) {
            for (String item : RECOMB_ITEMS) {
                if (name.endsWith(item)) {
                    g.text(font, "R", slot.x + 1, slot.y + 1, 0xFFFFAA00, true);
                    break;
                }
            }
        }
        if (s.fishRodParts && name.contains("Rod")) {
            var lore = stack.get(DataComponents.LORE);
            if (lore != null) {
                StringBuilder parts = new StringBuilder();
                for (var l : lore.lines()) {
                    String t = Hy.plain(l.getString()).replaceAll("^[^A-Za-z]+", "").strip();
                    if (t.endsWith(" NONE") || !(t.endsWith(" Hook") || t.endsWith(" Line") || t.endsWith(" Sinker"))) continue;
                    for (String w : t.split(" ")) {
                        if (!w.isEmpty() && !w.equals("Hook") && !w.equals("Line") && !w.equals("Sinker")) parts.append(w.charAt(0));
                    }
                    parts.append(' ');
                }
                String text = parts.toString().strip();
                if (!text.isEmpty()) g.text(font, font.plainSubstrByWidth(text, 18), slot.x, slot.y, 0xFF55FFFF, true);
            }
        }
        if (s.fishTrashBooks && name.equals("Enchanted Book") && !s.fishTrashBookNames.isBlank()) {
            var lore = stack.get(DataComponents.LORE);
            if (lore != null && !lore.lines().isEmpty()) {
                String first = Hy.plain(lore.lines().get(0).getString());
                for (String trash : s.fishTrashBookNames.split(",")) {
                    if (!trash.isBlank() && first.contains(trash.strip())) {
                        g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x80FF3333);
                        break;
                    }
                }
            }
        }
    }

    static void reset() {
        caught.clear();
        sinceLast.clear();
        treasures.clear();
        drops.clear();
        catches = doubleHooks = dhStreak = treasureStreak = greatStreak = 0;
        firstCatch = lastCatch = 0;
    }

    // For the launch test
    static boolean feed(String text) {
        return allow(text);
    }

    static int catchesForTest() {
        return catches;
    }
}
