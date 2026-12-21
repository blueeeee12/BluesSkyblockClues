package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Extra help for each slayer boss. The names and numbers the bosses show above their heads are what's read here
public class SlayerFx {
    // "5s 3/4" over an egg sac, and "5s 12 hits" over a fire pillar
    static final Pattern EGG = Pattern.compile("(\\d+)s (\\d+)/(\\d+)");
    static final Pattern PILLAR = Pattern.compile("(\\d+)s (\\d+) hits");
    private static final Set<String> BOSS_NAMES = Set.of("Revenant Horror", "Atoned Horror", "Tarantula Broodfather",
            "Conjoined Brood", "Sven Packmaster", "Packmaster Soul", "Voidgloom Seraph", "Inferno Demonlord");
    private static final String[] SHIELDS = {"AURIC", "ASHEN", "SPIRIT", "CRYSTAL"};
    private static final String[][] DAGGERS = {{"Firedust", "Kindlebane", "Pyrochaos"}, {"Twilight", "Mawdredge", "Deathripper"}};
    private static final long BOSS_MEMORY = 15_000;

    private static final List<Entity> eggs = new ArrayList<>();
    private static final List<Entity> skulls = new ArrayList<>();
    // The skin of the Nukekubi Fixation skull (the same one SkyHanni looks for)
    static final String NUKEKUBI = "eb07594e2df273921a77c101d0bfdfa1115abed5b9b2029eb496ceba9bdbb4b3";
    private static final List<Entity> flying = new ArrayList<>();
    private static final List<BlockPos> beacons = new ArrayList<>();
    private static final Map<BlockPos, Long> beaconSeen = new HashMap<>();
    private static long bossAt;
    private static long boomSince;
    private static String shield = "";
    private static long shieldAt;
    private static int tick;
    // Your own boss's name tag: the one with "Spawned by: <you>" under it. Other players' bosses are left alone
    private static Entity myBoss;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(SlayerFx::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> drawWorld());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "blaze"), (graphics, delta) -> {
            if (!Settings.get().blaze || Hud.editing() || Minecraft.getInstance().player == null) return;
            List<String> lines = blazeLines(Minecraft.getInstance(), System.currentTimeMillis());
            if (!lines.isEmpty()) Hud.draw(graphics, "blaze", lines);
        });
    }

    private static void reset() {
        eggs.clear();
        skulls.clear();
        flying.clear();
        beacons.clear();
        beaconSeen.clear();
        bossAt = 0;
        boomSince = 0;
        shield = "";
        Alerts.clearAll();
    }

    // Finds your boss among the slayer bosses nearby
    static Entity findMyBoss(Minecraft client) {
        String me = client.player.getGameProfile().name();
        List<Entity> mine = new ArrayList<>();
        List<Entity> tags = new ArrayList<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            String name = plain(entity);
            if (name == null) continue;
            if (name.strip().equals("Spawned by: " + me)) mine.add(entity);
            else for (String boss : BOSS_NAMES) if (name.contains(boss)) tags.add(entity);
        }
        Entity best = null;
        double bestD = 3 * 3;
        for (Entity tag : tags) {
            for (Entity by : mine) {
                double dx = tag.getX() - by.getX(), dz = tag.getZ() - by.getZ(), dy = Math.abs(tag.getY() - by.getY());
                double d = dx * dx + dz * dz;
                if (dy < 2.5 && d < bestD) {
                    bestD = d;
                    best = tag;
                }
            }
        }
        return best;
    }

    // Whether a slayer boss name tag is your boss's
    static boolean isMine(Entity tag) {
        return myBoss != null && (tag == myBoss || tag.distanceToSqr(myBoss) < 1.5 * 1.5);
    }

    static Entity myBoss() {
        return myBoss;
    }

    // Near enough to your boss to be part of its fight
    private static boolean nearMine(Entity entity) {
        return myBoss != null && entity.distanceToSqr(myBoss) < 24 * 24;
    }

    static String plain(Entity entity) {
        return entity.getCustomName() == null ? null : ChatFormatting.stripFormatting(entity.getCustomName().getString());
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null) return;
        if (++tick % 2 != 0) return;
        Settings s = Settings.get();
        if (!(s.revBoom || s.spiderEggs || s.beaconHighlight || s.beaconTracer || s.beaconWarn || s.skullWarn
                || s.skullHighlight || s.blaze || s.pillarWarn || s.svenSolver || s.slayerOutline)) return;
        long now = System.currentTimeMillis();
        // No slayer quest, nothing to look for
        if (quest(client).isEmpty()) {
            if (!idle) {
                idle = true;
                eggs.clear();
                skulls.clear();
                flying.clear();
                svenReset();
                shield = "";
                boomSince = 0;
                scanBeacons(client, s, now, false);
                for (String alert : new String[] {"boom", "eggs", "skull", "pillar", "attune"}) Alerts.clear(alert);
            }
            return;
        }
        idle = false;
        myBoss = findMyBoss(client);
        eggs.clear();
        skulls.clear();
        flying.clear();
        boolean boom = false;
        boolean bossHere = false;
        int pillarSeconds = -1;
        int pillarHits = 0;
        double shieldDistance = 20 * 20;
        String shieldNow = "";
        List<Entity> heads = new ArrayList<>();

        for (Entity entity : client.level.entitiesForRendering()) {
            String name = plain(entity);
            if (name != null) {
                if (entity == myBoss && entity.distanceToSqr(client.player) < 64 * 64) bossHere = true;
                // Everything below belongs to a boss fight: only yours counts
                if (!nearMine(entity)) continue;
                if (name.contains("Boom!")) boom = true;
                Matcher egg = EGG.matcher(name.strip());
                if (egg.matches()) eggs.add(entity);
                Matcher pillar = PILLAR.matcher(name.strip());
                if (pillar.matches()) {
                    int seconds = Integer.parseInt(pillar.group(1));
                    if (pillarSeconds < 0 || seconds < pillarSeconds) {
                        pillarSeconds = seconds;
                        pillarHits = Integer.parseInt(pillar.group(2));
                    }
                }
                String upper = name.toUpperCase(Locale.ROOT);
                for (String word : SHIELDS) {
                    double distance = entity.distanceToSqr(client.player);
                    if (entity instanceof ArmorStand && upper.contains(word) && distance < shieldDistance) {
                        shieldDistance = distance;
                        shieldNow = word;
                    }
                }
            } else if (entity instanceof ArmorStand stand && nearMine(stand)) {
                ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
                // Only Nukekubi Fixations, by their skin. Other heads around the boss are decoration
                if (head.is(Items.PLAYER_HEAD) && Skins.hash(head).equals(NUKEKUBI)) heads.add(stand);
                else if (head.is(Items.BEACON)) flying.add(stand);
            }
        }
        // Only the helpers for the slayer you're doing: other bosses' mobs and names don't count
        String quest = quest(client);
        if (!quest.equals("Tarantula Broodfather")) eggs.clear();
        if (!quest.equals("Voidgloom Seraph")) {
            heads.clear();
            flying.clear();
        }
        if (!quest.equals("Inferno Demonlord")) {
            pillarSeconds = -1;
            shieldNow = "";
            shield = "";
        }
        if (!quest.equals("Revenant Horror")) boom = false;
        if (s.svenSolver && quest.equals("Sven Packmaster")) svenTick(client, now);
        else svenReset();
        if (bossHere) bossAt = now;
        boolean fight = now - bossAt < BOSS_MEMORY;
        if (!shieldNow.isEmpty()) {
            shield = shieldNow;
            shieldAt = now;
        }

        // Revenant Horror tier 5: the label that appears while it charges
        if (s.revBoom && boom) {
            if (boomSince == 0) boomSince = now;
            double left = Math.max(0, 5000 - (now - boomSince)) / 1000.0;
            Alerts.show("boom", String.format(Locale.ROOT, "RUN! BIG EXPLOSION %.1fs", left), Colors.rgb("alert"), 700);
        } else {
            boomSince = 0;
            Alerts.clear("boom");
        }

        // Tarantula Broodfather: the egg sacs to shoot
        if (s.spiderEggs && !eggs.isEmpty()) {
            Entity nearest = null;
            for (Entity egg : eggs) {
                if (nearest == null || egg.distanceToSqr(client.player) < nearest.distanceToSqr(client.player)) nearest = egg;
            }
            Matcher m = EGG.matcher(plain(nearest).strip());
            if (m.matches()) {
                Alerts.show("eggs", "SHOOT THE EGG SACS " + m.group(2) + "/" + m.group(3) + " (" + m.group(1) + "s)",
                        Colors.rgb("egg"), 700);
            }
        } else {
            Alerts.clear("eggs");
        }

        // Voidgloom Seraph: skulls and beacons
        skulls.addAll(heads.stream().filter(h -> fight && h.distanceToSqr(client.player) < 30 * 30).toList());
        if (s.skullWarn && !skulls.isEmpty()) Alerts.show("skull", "NUKEKUBI SKULL!", Colors.rgb("skull"), 700);
        else Alerts.clear("skull");
        scanBeacons(client, s, now, fight && quest.equals("Voidgloom Seraph"));

        // Inferno Demonlord: the fire pillar countdown
        if (s.pillarWarn && pillarSeconds >= 0 && pillarSeconds <= s.pillarSeconds) {
            Alerts.show("pillar", "FIRE PILLAR! " + pillarSeconds + "s (" + pillarHits + " hits)", Colors.rgb("pillar"), 700);
        } else {
            Alerts.clear("pillar");
        }
        if (s.blazeWarn && s.blaze) attunementAlert(client, now);
        else Alerts.clear("attune");
    }

    // ---- Which slayer you're doing, from the scoreboard ----

    private static final String[] QUESTS = {"Revenant Horror", "Tarantula Broodfather", "Sven Packmaster",
            "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend"};
    private static String quest = "";
    private static boolean idle;

    // The slayer you're doing right now, or "" for none
    static String currentQuest() {
        return quest;
    }
    private static int questTick;

    static String quest(Minecraft client) {
        if (++questTick % 10 != 1) return quest;
        quest = "";
        for (String line : Markers.sidebar()) {
            for (String name : QUESTS) if (line.contains(name)) quest = name;
        }
        return quest;
    }

    // ---- Sven Packmaster tier 5: which Alpha Chief the boss went into ----

    private static Entity svenTarget;
    private static String svenHow = "";
    private static Vec3 bossLast;
    private static final Map<Integer, Vec3> chiefWas = new HashMap<>();
    private static final Map<Integer, String> chiefName = new HashMap<>();

    private static void svenReset() {
        svenTarget = null;
        bossLast = null;
        chiefWas.clear();
        chiefName.clear();
        Alerts.clear("sven");
    }

    private static void svenTick(Minecraft client, long now) {
        Entity boss = null;
        Map<Entity, String> chiefs = new HashMap<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || entity.distanceToSqr(client.player) > 40 * 40) continue;
            String name = plain(stand);
            if (name == null) continue;
            if (name.contains("Sven Packmaster")) {
                Entity under = MobGlow.mobUnder(client, stand);
                if (under != null) boss = under;
            } else if (name.contains("Chief")) {
                Entity under = MobGlow.mobUnder(client, stand);
                if (under != null) chiefs.put(under, name);
            }
        }
        if (boss != null) bossLast = boss.position();
        boolean phase = !chiefs.isEmpty() && (boss == null || boss.isInvisible());
        if (!phase) {
            if (chiefs.isEmpty()) svenReset();
            return;
        }
        if (svenTarget != null && (svenTarget.isRemoved() || !chiefs.containsKey(svenTarget))) svenTarget = null;
        if (svenTarget == null && bossLast != null) {
            // The boss walks into the wolf it takes over: the chief where it was last seen, or where it still is
            Entity nearest = null;
            for (Entity chief : chiefs.keySet()) {
                if (nearest == null || chief.position().distanceTo(bossLast) < nearest.position().distanceTo(bossLast)) nearest = chief;
            }
            if (nearest != null && nearest.position().distanceTo(bossLast) < 2.5) {
                svenTarget = nearest;
                svenHow = "the boss went into it";
            }
        }
        if (svenTarget == null) {
            // Otherwise the first chief to do something: its name changes, or it jumps forward
            for (var entry : chiefs.entrySet()) {
                Entity chief = entry.getKey();
                Vec3 was = chiefWas.get(chief.getId());
                String name = chiefName.get(chief.getId());
                boolean acted = was != null && chief.position().distanceTo(was) > 1.2
                        || name != null && !name.equals(entry.getValue());
                if (acted) {
                    svenTarget = chief;
                    svenHow = "it used an ability first";
                    break;
                }
            }
        }
        for (var entry : chiefs.entrySet()) {
            chiefWas.put(entry.getKey().getId(), entry.getKey().position());
            chiefName.put(entry.getKey().getId(), entry.getValue());
        }
        if (svenTarget != null) Alerts.show("sven", "HIT THE GLOWING WOLF", Colors.rgb("svenTarget"), 500);
    }

    static String svenFoundBy() {
        return svenTarget == null ? "" : svenHow;
    }

    private static void scanBeacons(Minecraft client, Settings s, long now, boolean fight) {
        if (!(s.beaconWarn || s.beaconHighlight || s.beaconTracer) || !fight) {
            beacons.clear();
            beaconSeen.clear();
            Alerts.clear("beacon");
            return;
        }
        // The beacon blocks themselves only need looking for every fifth of a second or so
        if (tick % 10 == 0) {
            beacons.clear();
            BlockPos here = client.player.blockPosition();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = -20; x <= 20; x++) {
                for (int z = -20; z <= 20; z++) {
                    for (int y = -6; y <= 6; y++) {
                        pos.set(here.getX() + x, here.getY() + y, here.getZ() + z);
                        if (client.level.getBlockState(pos).is(Blocks.BEACON)) beacons.add(pos.immutable());
                    }
                }
            }
            beaconSeen.keySet().retainAll(beacons);
            for (BlockPos beacon : beacons) beaconSeen.putIfAbsent(beacon, now);
        }
        if (s.beaconWarn && !beaconSeen.isEmpty()) {
            long first = beaconSeen.values().stream().min(Long::compare).orElse(now);
            double left = Math.max(0, 5000 - (now - first)) / 1000.0;
            Alerts.show("beacon", String.format(Locale.ROOT, "BREAK THE BEACON! %.1fs", left), Colors.rgb("beacon"), 700);
        } else if (s.beaconWarn && !flying.isEmpty()) {
            Alerts.show("beacon", "BEACON INCOMING!", Colors.rgb("beacon"), 700);
        } else {
            Alerts.clear("beacon");
        }
    }

    private static List<String> loreOf(ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return List.of();
        return lore.lines().stream().map(line -> ChatFormatting.stripFormatting(line.getString())).toList();
    }

    // Which of the four modes the dagger in your hand is in, or "" if it doesn't say
    static String mode(ItemStack dagger) {
        for (String line : loreOf(dagger)) {
            int at = line.indexOf("Attuned:");
            if (at < 0) continue;
            String rest = line.substring(at + 8).toUpperCase(Locale.ROOT);
            for (String word : SHIELDS) if (rest.contains(word)) return word;
        }
        return "";
    }

    static int family(String shield) {
        return shield.equals("ASHEN") || shield.equals("AURIC") ? 0 : 1;
    }

    static boolean isDagger(ItemStack stack, int family) {
        if (stack.isEmpty()) return false;
        String name = ChatFormatting.stripFormatting(stack.getHoverName().getString());
        for (String word : DAGGERS[family]) if (name != null && name.contains(word)) return true;
        return false;
    }

    private static boolean shieldActive(long now) {
        return !shield.isEmpty() && now - shieldAt < 3000;
    }

    private static void attunementAlert(Minecraft client, long now) {
        if (!shieldActive(now)) {
            Alerts.clear("attune");
            return;
        }
        ItemStack held = client.player.getMainHandItem();
        int family = family(shield);
        if (!isDagger(held, family)) {
            Alerts.clear("attune");
            return;
        }
        String mode = mode(held);
        if (!mode.isEmpty() && !mode.equals(shield)) {
            Alerts.show("attune", "SWITCH TO " + shield + "! (right-click)", Colors.rgb("alert"), 700);
        } else {
            Alerts.clear("attune");
        }
    }

    static List<String> blazeLines(Minecraft client, long now) {
        if (!shieldActive(now)) return List.of();
        int family = family(shield);
        String need = family == 0 ? "Firedust, Kindlebane or Pyrochaos" : "Twilight, Mawdredge or Deathripper";
        List<String> lines = new ArrayList<>();
        lines.add("Hellion shield: " + shield);
        lines.add("Use a " + need + " dagger on " + shield);
        ItemStack held = client.player.getMainHandItem();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = client.player.getInventory().getItem(i);
            if (isDagger(stack, family)) {
                lines.add("Yours: " + ChatFormatting.stripFormatting(stack.getHoverName().getString()) + " (slot " + (i + 1) + ")");
                break;
            }
        }
        if (isDagger(held, family)) {
            String mode = mode(held);
            lines.add(mode.isEmpty() ? "In hand: right kind of dagger" : mode.equals(shield) ? "In hand: " + mode + "  OK"
                    : "In hand: " + mode + "  switch to " + shield);
        } else {
            lines.add("In hand: wrong kind of dagger");
        }
        return lines;
    }

    private static Vec3 cameraStart() {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        var look = camera.forwardVector();
        return camera.position().add(look.x(), look.y(), look.z());
    }

    private static void drawWorld() {
        Settings s = Settings.get();
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        if (s.spiderEggs) {
            int color = Colors.argb("egg");
            for (Entity egg : eggs) if (!egg.isRemoved()) Draw.box(new AABB(egg.position(), egg.position()).inflate(0.4, 0.6, 0.4), color, true);
        }
        if (s.skullHighlight) {
            int color = Colors.argb("skull");
            for (Entity skull : skulls) if (!skull.isRemoved()) Glow.outline(skull, skull.getBoundingBox().inflate(0.1), color, true);
        }
        if (svenTarget != null && !svenTarget.isRemoved()) {
            Glow.outline(svenTarget, svenTarget.getBoundingBox().inflate(0.1), Colors.argb("svenTarget"), true);
        }
        int beacon = Colors.argb("beacon");
        if (s.beaconHighlight) {
            for (BlockPos pos : beacons) Draw.box(new AABB(pos), beacon, true);
            for (Entity stand : flying) if (!stand.isRemoved()) Glow.outline(stand, stand.getBoundingBox().inflate(0.3), beacon, true);
        }
        if (s.beaconTracer) {
            Vec3 from = cameraStart();
            for (BlockPos pos : beacons) Gizmos.line(from, Vec3.atCenterOf(pos), beacon, 2.0f).setAlwaysOnTop();
            for (Entity stand : flying) {
                if (!stand.isRemoved()) Gizmos.line(from, stand.position().add(0, 0.5, 0), beacon, 2.0f).setAlwaysOnTop();
            }
        }
    }
}
