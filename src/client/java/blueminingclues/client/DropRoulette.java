package blueminingclues.client;

import com.google.gson.JsonParser;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

// Cosmetic only. Hypixel has already decided the drop by the time you see it;
// this just holds back the answer behind a spinning number
public class DropRoulette {
    static final int WIDTH = 132;
    static final int ROW = 24;
    // Height of the three slots above the number
    private static final int REELS = 22;
    private static final int SLOT = 18;
    private static final int FACES = 7;
    private static final long CARD = 6_000;
    // Drops from this many different mobs don't spin on every kill
    private static final int MANY = 6;
    // How long after a kill an item turning up can still have come from it
    private static final long FRESH = 30_000;
    private static final Pattern DYE = Pattern.compile(
            "^WOW! (?:\\[[A-Z+]+\\] )?(\\w+) found (?:a|an) (.+? Dye)(?: #[\\d,]+)?!$");
    private static final int VISIBLE = 3;
    private static final int QUEUE = 8;
    // A reward chest shows all its drops at once
    private static final int CHEST_VISIBLE = 8;
    private static final long DRAGON_WAIT = 20_000;
    private static final long SACK_WAIT = 32_000;
    private static final int STEPS = 34;
    private static final long SHOW = 1_800;
    // A drop message can arrive just before the mob is seen to die
    private static final long EARLY = 2_000;

    private static final Pattern DROP = Pattern.compile(
            "^(?:PET DROP!|(?:RARE|VERY RARE|CRAZY RARE|INSANE|PRAY TO RNGESUS|RNGESUS) DROP!)\\s+(.+)$");
    private static final Pattern CORPSE = Pattern.compile("\\s*(LAPIS|UMBER|TUNGSTEN|VANGUARD) CORPSE LOOT!\\s*");
    private static final Pattern SLAIN = Pattern.compile("\\s*(SLAYER QUEST COMPLETE!|NICE! SLAYER BOSS SLAIN!)\\s*");
    private static final Pattern SLAYER = Pattern.compile(
            "(Revenant Horror|Tarantula Broodfather|Sven Packmaster|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend) [IV]+");
    // A mob's name tag, like "[Lv55] ☠ Crypt Ghoul 2,000/2,000❤"
    private static final Pattern TAG = Pattern.compile(
            "^(?:\\[Lv([\\d,]+)\\]\\s*)?[^\\p{L}\\[]*(.+?)\\s+[\\d,.]+[kMB]?(?:/[\\d,.]+[kMB]?)?\\s*❤.*$");
    private static final Pattern MODIFIER = Pattern.compile("^(Runic|Corrupted) ");
    private static final Pattern DEAD = Pattern.compile("(?<![\\d,.])0(?:/[\\d,.]+[kMB]?)?\\s*❤");
    private static final Pattern DRAGON = Pattern.compile(
            "\\s*(PROTECTOR|OLD|WISE|UNSTABLE|YOUNG|STRONG|SUPERIOR) DRAGON DOWN!\\s*");
    private static final Pattern EYE = Pattern.compile("☬ You placed a Summoning Eye!.*");
    private static final Pattern GIFT = Pattern.compile("\\s*[A-Z ]+! .+ gift with .+");
    private static final Pattern TREE = Pattern.compile("\\b(Fig|Mangrove|Helix) Tree\\b");
    private static final Pattern SACK_LINE = Pattern.compile("\\+[\\d,]+ (.+) \\(.+\\)");
    private static final Pattern STORED = Pattern.compile("\\s*RNG Meter - ([\\d,]+) Stored XP\\s*");

    static class Spin {
        String id;
        String name;
        int odds;
        double percent;
        // The dropped item itself, once it has been seen
        ItemStack icon;
        long started;
        long duration;
        long seed;
        boolean won;
        int lastStep;
        boolean landed;
        long baseline;
        boolean dragon;
        // Opening a menu means new items might not be drops
        boolean chatOnly;
    }

    // The card shown in the middle of the screen after a win
    private static class Win {
        String id;
        // What to look the price up as, which gains a pet's rarity once the pet is seen
        String priceId;
        String name;
        double percent;
        ItemStack icon;
        long shownAt;
    }

    private static class Watched {
        String name;
        int level;
        long hitAt;
        double distance;
    }

    private record Seen(String id, long at) {}

    // The chance from the last kill that could have dropped something
    private record Chance(double percent, long at) {}

    // Chat lines kept back until the spins they would spoil have landed
    private static class Held {
        final List<Component> lines = new ArrayList<>();
        final List<Spin> spins = new ArrayList<>();
        // More lines of the same block are taken until then
        long until;
        boolean open;
    }

    static final List<Spin> spins = new ArrayList<>();
    static final List<Spin> waiting = new ArrayList<>();
    private static final List<Win> wins = new ArrayList<>();
    private static final Map<ArmorStand, Watched> watched = new HashMap<>();
    private static final List<Seen> recent = new ArrayList<>();
    // Inventory contents from the last few seconds, since a drop can arrive before the kill is noticed
    private static final ArrayDeque<Map<String, Long>> history = new ArrayDeque<>();
    private static final Random random = new Random();
    private static final Map<String, Chance> lately = new HashMap<>();
    private static final Map<String, Long> lastGot = new HashMap<>();
    private static final Map<String, Boolean> many = new HashMap<>();
    private static Object level;
    private static String slayerBoss;
    private static final List<Held> holds = new ArrayList<>();
    // A corpse or tree gift block that is being read
    private static Held block;
    private static long blockUntil;
    private static boolean tree;
    private static int eyes;
    private static String giftHeld;
    private static long giftHeldAt;
    private static int ticks;

    public static void init() {
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !onChat(message));
        ClientTickEvents.END_CLIENT_TICK.register(DropRoulette::tick);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide()) hit(entity);
            return InteractionResult.PASS;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("blueminingclues", "drop_roulette"), (graphics, delta) -> {
            if (!Hud.editing()) draw(graphics, System.currentTimeMillis());
        });
    }

    private static boolean enabled() {
        Settings s = Settings.get();
        return s.roulette && !s.rouletteDrops.isEmpty();
    }

    // Returns true if the message should be held back until the number lands
    static boolean onChat(Component message) {
        if (!enabled()) return false;
        Settings s = Settings.get();
        String text = ChatFormatting.stripFormatting(message.getString());
        String plain = text.trim();
        long now = System.currentTimeMillis();

        if (text.startsWith("[Sacks]")) {
            if (s.rouletteSacks) readSacks(message, now);
            return false;
        }
        Matcher stored = STORED.matcher(text);
        if (stored.matches()) {
            if (slayerBoss != null) stored(family(slayerBoss), Double.parseDouble(stored.group(1).replace(",", "")));
            return false;
        }
        // Lines inside a corpse or tree gift block
        if (now < blockUntil && (text.isEmpty() || text.startsWith(" ") || text.startsWith("▬"))) {
            return blockLine(message, text, now);
        }

        if (SLAIN.matcher(text).matches()) {
            if (slayerBoss != null) {
                for (var source : DropData.find("slayer", slayerBoss, 0)) begin(source, now);
                slayerBoss = null;
            }
            return false;
        }
        Matcher corpse = CORPSE.matcher(text);
        if (corpse.matches()) {
            String kind = corpse.group(1);
            String name = kind.charAt(0) + kind.substring(1).toLowerCase() + " Corpse";
            openBlock(now, false);
            for (var source : DropData.find("corpse", name, 0)) block.spins.addAll(begin(source, now));
            // Nothing to hide if none of its drops are switched on
            if (block.spins.isEmpty()) {
                holds.remove(block);
                blockUntil = 0;
                return false;
            }
            return blockLine(message, text, now);
        }
        if (plain.equals("TREE GIFT")) {
            if (!s.rouletteGifts) return false;
            openBlock(now, true);
            return blockLine(message, text, now);
        }
        if (EYE.matcher(plain).matches()) {
            eyes = Math.min(8, eyes + 1);
            return false;
        }
        if (plain.equals("You recovered a Summoning Eye!")) {
            eyes = Math.max(0, eyes - 1);
            return false;
        }
        Matcher dragon = DRAGON.matcher(text);
        if (dragon.matches()) {
            if (s.rouletteDragons) {
                String kind = dragon.group(1);
                String name = kind.charAt(0) + kind.substring(1).toLowerCase() + " Dragon";
                for (var source : DropData.find("dragon", name, 0)) begin(source, now);
            }
            eyes = 0;
            return false;
        }
        if (GIFT.matcher(text).matches()) {
            if (!s.rouletteGifts) return false;
            // Someone else's gift doesn't say which kind it was
            String name = giftHeld != null && now - giftHeldAt < 5_000 ? giftHeld : "White Gift";
            Held held = new Held();
            for (var source : DropData.find("gift", name, 0)) held.spins.addAll(begin(source, now));
            String id = named(plain);
            if (id != null && s.rouletteDrops.contains(id)) won(id, now);
            if (held.spins.isEmpty() || !s.rouletteHideMessage) return false;
            held.lines.add(message);
            holds.add(held);
            return true;
        }

        Matcher drop = DROP.matcher(plain);
        String got = null;
        if (drop.matches()) {
            got = drop.group(1);
        } else {
            // Dyes are announced to everyone, so only yours count
            Matcher dye = DYE.matcher(plain);
            var player = Minecraft.getInstance().player;
            if (dye.matches() && player != null && dye.group(1).equals(player.getName().getString())) got = dye.group(2);
        }
        if (got == null) return false;
        String id = named(got);
        if (id == null || !s.rouletteDrops.contains(id)) return false;
        Spin spin = won(id, now);
        if (spin == null || !s.rouletteHideMessage) return false;
        Held held = new Held();
        held.spins.add(spin);
        held.lines.add(message);
        holds.add(held);
        return true;
    }

    private static void openBlock(long now, boolean isTree) {
        block = new Held();
        block.open = true;
        block.until = now + 2_000;
        blockUntil = block.until;
        tree = isTree;
        holds.add(block);
    }

    private static boolean blockLine(Component message, String text, long now) {
        Settings s = Settings.get();
        if (tree && block.spins.isEmpty()) {
            Matcher kind = TREE.matcher(text);
            if (kind.find()) {
                for (var source : DropData.find("tree", kind.group() , 0)) block.spins.addAll(begin(source, now));
            }
        }
        String id = named(text);
        if (id != null && s.rouletteDrops.contains(id)) won(id, now);
        boolean end = text.startsWith("▬") && !block.lines.isEmpty();
        boolean hide = s.rouletteHideMessage;
        if (hide) block.lines.add(message);
        if (end) {
            block.open = false;
            blockUntil = 0;
        }
        return hide;
    }

    // The list of items is in the text you see when hovering over the message
    private static void readSacks(Component part, long now) {
        if (part.getStyle().getHoverEvent() instanceof HoverEvent.ShowText(Component hover)) {
            Matcher m = SACK_LINE.matcher(ChatFormatting.stripFormatting(hover.getString()));
            while (m.find()) {
                String id = named(m.group(1));
                if (id == null) continue;
                Spin spin = find(id, now);
                if (spin != null) spin.won = true;
                else arrived(id, now);
            }
        }
        for (Component child : part.getSiblings()) readSacks(child, now);
    }

    // The longest item name in the text, so "Revenant Catalyst" beats "Catalyst"
    static String named(String text) {
        DropData.load();
        String best = null;
        int length = 0;
        for (var item : DropData.items.values()) {
            String name = item.name().endsWith(" Pet") ? item.name().substring(0, item.name().length() - 4) : item.name();
            if (name.length() <= length) continue;
            if (Pattern.compile("(?<![A-Za-z])" + Pattern.quote(name) + "(?![A-Za-z])").matcher(text).find()) {
                best = item.id();
                length = name.length();
            }
        }
        return best;
    }

    // Marks the drop as received, and returns the spin that will show it
    private static Spin won(String id, long now) {
        Spin spin = find(id, now);
        if (spin == null) {
            recent.add(new Seen(id, now));
            // Its kill wasn't noticed, so it gets a spin of its own
            var item = DropData.items.get(id);
            Chance chance = lately.get(id);
            double percent = chance != null && now - chance.at() < FRESH ? chance.percent() : item.best();
            spin = queue(id, percent, mobDrop(item), now);
        }
        lastGot.put(id, now);
        if (spin != null) spin.won = true;
        return spin;
    }

    // A spin for this item that hasn't shown its answer yet
    private static Spin find(String id, long now) {
        for (Spin spin : spins) if (spin.id.equals(id) && now - spin.started < spin.duration) return spin;
        for (Spin spin : waiting) if (spin.id.equals(id)) return spin;
        return null;
    }

    static int odds(double percent, int magicFind) {
        return (int) Math.max(2, Math.round(100 / (percent * (1 + magicFind / 100.0))));
    }

    // "Revenant Horror IV" shares its meter with the other tiers
    static String family(String boss) {
        return boss.replaceFirst(" [IV]+$", "");
    }

    static void stored(String key, double amount) {
        var meter = Settings.get().rouletteMeters.get(key);
        if (meter == null) return;
        meter.stored = amount;
        Settings.save();
    }

    // Up to 3x as likely as the meter for your chosen drop fills up
    static double boost(String key, String id) {
        var meter = Settings.get().rouletteMeters.get(key);
        if (!Settings.get().rouletteMeter || meter == null || !id.equals(meter.item)) return 1;
        double needed = DropData.meter.getOrDefault(key, Map.of()).getOrDefault(id, meter.needed);
        if (needed <= 0) return 1;
        return meter.stored >= needed ? Double.POSITIVE_INFINITY : 1 + 2 * meter.stored / needed;
    }

    static List<Spin> begin(DropData.Source source, long now) {
        Settings s = Settings.get();
        String key = source.kind().equals("slayer") ? family(source.name()) : source.name();
        List<Spin> started = new ArrayList<>();
        source.drops().stream()
                .filter(d -> s.rouletteDrops.contains(d.id()))
                // Per-eye drops need at least one of your eyes
                .filter(d -> !"eye".equals(d.tag()) || eyes > 0)
                // Rarest first, since only a few can show at once
                .sorted((a, b) -> Double.compare(a.percent(), b.percent()))
                .forEach(d -> {
                    Spin spin = find(d.id(), now);
                    double percent = source.chance(d) * ("eye".equals(d.tag()) ? eyes : 1) * boost(key, d.id());
                    if (onlyWhenGot(d.id())) {
                        // Nothing to show until it actually drops
                        lately.put(d.id(), new Chance(Math.min(100, percent), now));
                        return;
                    }
                    if (spin == null) {
                        boolean magicFind = source.kind().equals("kill") || source.kind().equals("slayer")
                                || source.kind().equals("dragon");
                        spin = queue(d.id(), Math.min(100, percent), magicFind, now, source.kind());
                    }
                    if (spin == null) return;
                    started.add(spin);
                    for (Seen seen : recent) {
                        if (seen.id().equals(d.id()) && now - seen.at() < EARLY) spin.won = true;
                    }
                });
        return started;
    }

    // Dyes and things that lots of mobs drop would otherwise spin all the time
    static boolean onlyWhenGot(String id) {
        if (!Settings.get().rouletteQuiet) return false;
        return many.computeIfAbsent(id, key -> {
            DropData.load();
            var item = DropData.items.get(key);
            if (item == null) return false;
            return item.name().endsWith(" Dye") || DropData.sources.stream()
                    .filter(s -> s.kind().equals("kill") && s.drops().stream().anyMatch(d -> d.id().equals(key)))
                    .map(DropData.Source::name).distinct().count() >= MANY;
        });
    }

    // Some of these are never announced, so one turning up soon after a kill counts.
    // Without a kill it was probably taken out of a sack
    private static void arrived(String id, long now) {
        Chance chance = lately.get(id);
        if (chance == null || now - chance.at() > FRESH || !Settings.get().rouletteDrops.contains(id)) return;
        if (!onlyWhenGot(id) || now - lastGot.getOrDefault(id, 0L) < 10_000) return;
        won(id, now);
    }

    private static boolean mobDrop(DropData.Item item) {
        return !item.from().stream().allMatch(name -> name.endsWith("Corpse") || name.endsWith("chest")
                || name.endsWith("Gift") || name.endsWith("Tree"));
    }

    private static Spin queue(String id, double percent, boolean magicFind, long now) {
        return queue(id, percent, magicFind, now, "kill");
    }

    private static Spin queue(String id, double percent, boolean magicFind, long now, String kind) {
        if (waiting.size() >= QUEUE) return null;
        Settings s = Settings.get();
        int magic = magicFind ? s.rouletteMagicFind : 0;
        Spin spin = make(id, odds(percent, magic));
        spin.percent = Math.min(100, percent * (1 + magic / 100.0));
        // Looked up now so it is ready if this one hits
        if (s.rouletteWinCard) Prices.get(Prices.unsure(id));
        spin.dragon = kind.equals("dragon");
        if (spin.dragon) spin.duration = Math.max(spin.duration, DRAGON_WAIT);
        // Sack messages only come about every half minute
        if (s.rouletteSacks && DropData.sacks.contains(id)) spin.duration = Math.max(spin.duration, SACK_WAIT);
        spin.baseline = history.isEmpty() ? count(id) : history.peekFirst().getOrDefault(key(id), 0L);
        if (spins.size() < VISIBLE) start(spin, now);
        else waiting.add(spin);
        return spin;
    }

    private static Spin make(String id, int odds) {
        Spin spin = new Spin();
        spin.id = id;
        spin.name = DropData.items.get(id).name();
        spin.odds = odds;
        spin.duration = Settings.get().rouletteSeconds * 1000L;
        spin.seed = random.nextLong();
        return spin;
    }

    // A reward chest spin: the answer is already known, and the menu stays covered until it lands
    static Spin reveal(String id, double percent, boolean won, long now) {
        if (spins.size() >= CHEST_VISIBLE) return null;
        Spin spin = make(id, odds(percent, 0));
        spin.percent = percent;
        if (Settings.get().rouletteWinCard) Prices.get(Prices.unsure(id));
        spin.won = won;
        spin.chatOnly = true;
        start(spin, now);
        return spin;
    }

    private static void start(Spin spin, long now) {
        spin.started = now;
        spins.add(spin);
    }

    // How many numbers have gone past, slowing to a stop. The same whatever the result
    static int step(long elapsed, long duration) {
        double t = Math.clamp((double) elapsed / duration, 0, 1);
        return (int) (STEPS * (1 - Math.pow(1 - t, 3)));
    }

    static int number(Spin spin, int step) {
        Random r = new Random(spin.seed + step * 7919L);
        if (step < STEPS) return 1 + r.nextInt(spin.odds);
        // Landing on the biggest number is the win
        return spin.won ? spin.odds : 1 + r.nextInt(spin.odds - 1);
    }

    // The SkyBlock id of an item, in the same form as the drop list
    static String id(ItemStack stack) {
        var custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) return null;
        var tag = custom.copyTag();
        String id = tag.getStringOr("id", "");
        if (id.equals("PET")) {
            try {
                var pet = JsonParser.parseString(tag.getStringOr("petInfo", "")).getAsJsonObject();
                int tier = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC")
                        .indexOf(pet.get("tier").getAsString());
                return pet.get("type").getAsString() + ";" + tier;
            } catch (RuntimeException e) {
                return null;
            }
        }
        if (id.equals("ENCHANTED_BOOK") || id.equals("RUNE")) {
            var inside = tag.getCompoundOrEmpty(id.equals("RUNE") ? "runes" : "enchantments");
            for (String key : inside.keySet()) {
                return key.toUpperCase() + (id.equals("RUNE") ? "_RUNE;" : ";") + inside.getIntOr(key, 0);
            }
        }
        return id.isEmpty() ? null : id;
    }

    // Every tier of a pet counts as the same drop
    private static String key(String id) {
        int split = id.indexOf(';');
        if (split < 0) return id;
        DropData.load();
        String type = id.substring(0, split + 1);
        boolean pet = DropData.items.values().stream()
                .anyMatch(item -> item.id().startsWith(type) && item.name().endsWith(" Pet"));
        return pet ? id.substring(0, split) + " pet" : id;
    }

    private static Map<String, Long> inventory() {
        Map<String, Long> found = new HashMap<>();
        var player = Minecraft.getInstance().player;
        if (player == null) return found;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            String id = stack.isEmpty() ? null : id(stack);
            if (id != null) found.merge(key(id), (long) stack.getCount(), Long::sum);
        }
        return found;
    }

    private static long count(String id) {
        return inventory().getOrDefault(key(id), 0L);
    }

    // Remembers that you attacked the mob under this name tag
    private static void hit(Entity entity) {
        long now = System.currentTimeMillis();
        watched.forEach((stand, mob) -> {
            if (Math.abs(stand.getX() - entity.getX()) < 1.5 && Math.abs(stand.getZ() - entity.getZ()) < 1.5) {
                mob.hitAt = now;
            }
        });
    }

    private static void tick(Minecraft client) {
        ticks++;
        if (client.level != level) {
            level = client.level;
            watched.clear();
            recent.clear();
            lately.clear();
            slayerBoss = null;
            eyes = 0;
        }
        if (client.player == null || client.level == null || !enabled()) {
            // Don't swallow messages that were being held back
            if (client.player != null) holds.forEach(held -> release(client, held));
            holds.clear();
            blockUntil = 0;
            spins.clear();
            waiting.clear();
            wins.clear();
            watched.clear();
            history.clear();
            return;
        }
        long now = System.currentTimeMillis();
        recent.removeIf(seen -> now - seen.at() > EARLY);
        // Remember which gift you were holding when you clicked
        if (client.options.keyUse.isDown()) {
            String held = ChatFormatting.stripFormatting(client.player.getMainHandItem().getHoverName().getString());
            if (held.endsWith(" Gift")) {
                giftHeld = held.replaceFirst("^[^A-Za-z]+", "");
                giftHeldAt = now;
            }
        }

        if (ticks % 10 == 0) {
            // The sidebar names your slayer boss while the quest is running
            for (String line : Markers.sidebar()) {
                Matcher m = SLAYER.matcher(line);
                if (m.find()) slayerBoss = m.group();
            }
        }
        if (ticks % 4 == 0) findMobs(client);
        aim(client, now);
        checkMobs(client, now);
        if (client.gui.screen() != null) {
            history.clear();
            spins.forEach(spin -> spin.chatOnly = true);
            waiting.forEach(spin -> spin.chatOnly = true);
        } else if (ticks % 2 == 0) {
            for (Spin spin : spins) {
                if (now - spin.started < spin.duration && !spin.won && !spin.chatOnly
                        && count(spin.id) > spin.baseline) spin.won = true;
            }
            if (ticks % 10 == 0) {
                Map<String, Long> have = inventory();
                Map<String, Long> before = history.peekLast();
                if (before != null) {
                    for (String id : List.copyOf(lately.keySet())) {
                        if (have.getOrDefault(key(id), 0L) > before.getOrDefault(key(id), 0L)) arrived(id, now);
                    }
                }
                history.addLast(have);
                while (history.size() > 5) history.removeFirst();
            }
        }
        // Dragon loot lies on the ground with its name over it
        if (ticks % 10 == 0) findOnGround(client, now);
        advance(client, now);
        var it = holds.iterator();
        while (it.hasNext()) {
            Held held = it.next();
            if (now > held.until) held.open = false;
            if (!held.open && held.spins.stream().allMatch(spin -> spin.landed)) {
                release(client, held);
                it.remove();
            }
        }
    }

    private static void findOnGround(Minecraft client, long now) {
        if (spins.stream().noneMatch(spin -> spin.dragon && !spin.won && now - spin.started < spin.duration)) return;
        for (var entity : client.level.entitiesForRendering()) {
            Component label = entity instanceof ItemEntity item ? item.getItem().getHoverName() : entity.getCustomName();
            if (label == null || entity.distanceToSqr(client.player) > 100 * 100) continue;
            String name = ChatFormatting.stripFormatting(label.getString()).replaceFirst("^\\[Lvl \\d+\\] ", "");
            for (Spin spin : spins) {
                if (spin.dragon && now - spin.started < spin.duration
                        && (name.equals(spin.name) || (name + " Pet").equals(spin.name))) {
                    spin.won = true;
                    if (entity instanceof ItemEntity item) spin.icon = item.getItem().copy();
                }
            }
        }
    }

    private static void findMobs(Minecraft client) {
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || watched.containsKey(stand) || !stand.hasCustomName()
                    || stand.distanceToSqr(client.player) > 40 * 40) continue;
            String tag = ChatFormatting.stripFormatting(stand.getCustomName().getString());
            if (DEAD.matcher(tag).find()) continue;
            Matcher m = TAG.matcher(tag);
            if (!m.matches()) continue;
            String name = MODIFIER.matcher(m.group(2).replaceFirst("[^\\p{L})]+$", "")).replaceFirst("");
            int lv = m.group(1) == null ? 0 : Integer.parseInt(m.group(1).replace(",", ""));
            var sources = DropData.find("kill", name, lv);
            if (sources.isEmpty() || sources.get(0).drops().stream()
                    .noneMatch(d -> Settings.get().rouletteDrops.contains(d.id()))) continue;
            Watched mob = new Watched();
            mob.name = name;
            mob.level = lv;
            watched.put(stand, mob);
        }
    }

    // Bows and wands don't count as attacking, so aiming at a mob while clicking counts too
    private static void aim(Minecraft client, long now) {
        if (!client.options.keyAttack.isDown() && !client.options.keyUse.isDown()) return;
        Vec3 eye = client.player.getEyePosition();
        Vec3 look = client.player.getViewVector(1);
        watched.forEach((stand, mob) -> {
            Vec3 to = stand.position().add(0, -1, 0).subtract(eye);
            double length = to.length();
            if (length < 30 && to.dot(look) > length * (length < 5 ? 0.6 : 0.97)) mob.hitAt = now;
        });
    }

    private static void checkMobs(Minecraft client, long now) {
        var it = watched.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            ArmorStand stand = entry.getKey();
            Watched mob = entry.getValue();
            boolean died = stand.hasCustomName()
                    && DEAD.matcher(ChatFormatting.stripFormatting(stand.getCustomName().getString())).find();
            if (!died && !stand.isRemoved()) {
                mob.distance = stand.distanceToSqr(client.player);
                continue;
            }
            it.remove();
            boolean yours = !Settings.get().rouletteOnlyHit || now - mob.hitAt < 8_000;
            // Vanishing far away just means it left your view
            if (yours && (died || mob.distance < 32 * 32)) {
                for (var source : DropData.find("kill", mob.name, mob.level)) begin(source, now);
            }
        }
    }

    private static void advance(Minecraft client, long now) {
        var it = spins.iterator();
        while (it.hasNext()) {
            Spin spin = it.next();
            long elapsed = now - spin.started;
            float volume = Settings.get().rouletteVolume / 100f;
            int step = step(elapsed, spin.duration);
            if (!spin.landed && step != spin.lastStep && elapsed < spin.duration && volume > 0) {
                spin.lastStep = step;
                client.player.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), volume, 1.4f);
            }
            if (!spin.landed && elapsed >= spin.duration) {
                spin.landed = true;
                if (volume > 0) client.player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), volume, 1);
                if (spin.won && Settings.get().rouletteWinCard) celebrate(spin);
            }
            if (elapsed > spin.duration + SHOW) it.remove();
        }
        while (spins.size() < VISIBLE && !waiting.isEmpty()) start(waiting.remove(0), now);
    }

    private static void celebrate(Spin spin) {
        Win win = new Win();
        win.id = spin.id;
        win.priceId = Prices.unsure(spin.id);
        win.name = DropData.items.get(spin.id).name();
        win.percent = spin.percent;
        win.icon = spin.icon;
        wins.add(win);
    }

    // Finds the dropped item in your inventory, which also tells which rarity a pet came out as
    private static void findIcon(Win win) {
        var player = Minecraft.getInstance().player;
        if (win.icon == null && player != null) {
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                String id = stack.isEmpty() ? null : id(stack);
                if (id != null && key(id).equals(key(win.id))) {
                    win.icon = stack.copy();
                    break;
                }
            }
        }
        if (win.icon != null) {
            String id = id(win.icon);
            if (id != null && key(id).equals(key(win.id))) win.priceId = id;
        }
    }

    private static void drawCard(GuiGraphicsExtractor graphics, long now) {
        if (wins.isEmpty()) return;
        Win win = wins.get(0);
        if (win.shownAt == 0) win.shownAt = now;
        if (now - win.shownAt > CARD) {
            wins.remove(0);
            return;
        }
        findIcon(win);
        var font = Minecraft.getInstance().font;
        double percent = win.percent;
        String decimals = percent >= 1 ? "%.1f" : percent >= 0.01 ? "%.3f" : "%.5f";
        String chance = String.format("Drop chance: 1 in %,d (" + decimals + "%%)",
                Math.max(1, Math.round(100 / percent)), percent);
        Prices.Price price = Prices.get(win.priceId);
        String rarity = Prices.rarity(win.priceId);
        String worth = price == null ? "Price: looking it up..."
                : price.value() < 0 ? "Price: not found"
                : "Price: " + Profit.money(price.value()) + " coins"
                + (rarity != null ? " (" + rarity.charAt(0) + rarity.substring(1).toLowerCase() + ")"
                : Prices.anyRarity(win.priceId) ? " (cheapest rarity)" : "");
        String from = price == null || price.value() < 0 ? ""
                : price.auction() ? "Lowest BIN from SkyCofl" : "Bazaar instant sell";

        int text = 0;
        for (String line : new String[] {win.name, chance, worth, from}) text = Math.max(text, font.width(line));
        int width = text + 50;
        int x = (graphics.guiWidth() - width) / 2;
        int y = graphics.guiHeight() / 5;
        int gold = 0xFFFFCC22;
        graphics.fill(x, y, x + width, y + 58, 0xE0101014);
        graphics.outline(x, y, width, 58, gold);

        ItemStack icon = win.icon != null ? win.icon : new ItemStack(Items.NETHER_STAR);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + 6, y + 13);
        graphics.pose().scale(2, 2);
        graphics.item(icon, 0, 0);
        graphics.pose().popMatrix();

        int left = x + 44;
        graphics.text(font, "RNG DROP!", left, y + 5, gold, true);
        graphics.text(font, win.name, left, y + 16, 0xFFFFFFFF, true);
        graphics.text(font, chance, left, y + 27, 0xFFBBBBBB, false);
        graphics.text(font, worth, left, y + 37, 0xFF55FF55, false);
        graphics.text(font, from, left, y + 47, 0xFF666666, false);
    }

    private static void release(Minecraft client, Held held) {
        // Straight into the chat window, so nothing reads it a second time
        held.lines.forEach(line -> client.gui.hud.getChat().addClientSystemMessage(line));
        held.lines.clear();
    }

    static void test() {
        DropData.load();
        Spin spin = new Spin();
        spin.id = "SCATHA;0";
        spin.name = "Scatha Pet (test)";
        spin.odds = 133;
        spin.percent = 100.0 / 133;
        spin.duration = Settings.get().rouletteSeconds * 1000L;
        spin.seed = random.nextLong();
        spin.won = random.nextBoolean();
        spin.baseline = Long.MAX_VALUE;
        if (Settings.get().rouletteWinCard) Prices.get(Prices.unsure(spin.id));
        start(spin, System.currentTimeMillis());
    }

    // What the three slots show. A win is three stars. The slots all stop together with the
    // number, so nothing about them gives the answer away early
    static int[] faces(long seed, int step, boolean won) {
        boolean last = step >= STEPS;
        if (last && won) return new int[] {0, 0, 0};
        Random r = new Random(seed * 31 + step * 104729L);
        int[] faces = {r.nextInt(FACES), r.nextInt(FACES), r.nextInt(FACES)};
        // Three of a kind only ever means a win
        if (last && faces[0] == faces[1] && faces[1] == faces[2]) faces[2] = (faces[2] + 1) % FACES;
        return faces;
    }

    private static ItemStack face(int index) {
        return new ItemStack(switch (index) {
            case 0 -> Items.NETHER_STAR;
            case 1 -> Items.DIAMOND;
            case 2 -> Items.EMERALD;
            case 3 -> Items.GOLD_INGOT;
            case 4 -> Items.AMETHYST_SHARD;
            case 5 -> Items.REDSTONE;
            default -> Items.LAPIS_LAZULI;
        });
    }

    // How tall one spin is. A big reward chest leaves the slots off so it still fits
    static int rowHeight(int count) {
        return Settings.get().rouletteSlots && count <= VISIBLE ? ROW + REELS : ROW;
    }

    // The three slots, then the usual box underneath
    static void drawSpin(GuiGraphicsExtractor graphics, int x, int y, int height, String name, int odds, int number,
            int color, int[] faces, int border) {
        if (height > ROW) {
            graphics.fill(x, y, x + WIDTH, y + REELS, 0xB0101014);
            int left = x + (WIDTH - 3 * SLOT - 8) / 2;
            for (int i = 0; i < 3; i++) {
                int slot = left + i * (SLOT + 4);
                graphics.fill(slot, y + 2, slot + SLOT, y + 2 + SLOT, 0xFF26262E);
                graphics.outline(slot, y + 2, SLOT, SLOT, border);
                graphics.item(face(faces[i]), slot + 1, y + 3);
            }
            y += REELS;
        }
        drawRow(graphics, x, y, name, odds, number, color);
    }

    static void drawRow(GuiGraphicsExtractor graphics, int x, int y, String name, int odds, int number, int color) {
        var font = Minecraft.getInstance().font;
        graphics.fill(x, y, x + WIDTH, y + ROW - 2, 0xB0101014);
        graphics.text(font, font.plainSubstrByWidth(name, WIDTH - 8), x + 4, y + 2, 0xFFBBBBBB, false);
        graphics.text(font, String.format("%,d", number), x + 4, y + 12, color, true);
        String chance = String.format("1 in %,d", odds);
        graphics.text(font, chance, x + WIDTH - 4 - font.width(chance), y + 12, 0xFF777777, false);
    }

    static void draw(GuiGraphicsExtractor graphics, long now) {
        int x = Math.min(Hud.x("roulette", graphics.guiWidth()),
                graphics.guiWidth() - WIDTH * Hud.percent("roulette") / 100);
        int top = Hud.y("roulette", graphics.guiHeight());
        Hud.scaled(graphics, "roulette", x, top, () -> drawSpins(graphics, now, x, top));
        drawCard(graphics, now);
    }

    private static void drawSpins(GuiGraphicsExtractor graphics, long now, int x, int y) {
        int height = rowHeight(spins.size());
        for (Spin spin : spins) {
            long elapsed = now - spin.started;
            boolean done = elapsed >= spin.duration;
            int step = done ? STEPS : Math.min(STEPS - 1, step(elapsed, spin.duration));
            int color = !done ? 0xFFFFFFFF : spin.won ? 0xFFFFCC22 : 0xFF999999;
            drawSpin(graphics, x, y, height, spin.name, spin.odds, number(spin, step), color,
                    faces(spin.seed, step, spin.won), done && spin.won ? 0xFFFFCC22 : 0xFF55555F);
            y += height;
        }
    }
}
