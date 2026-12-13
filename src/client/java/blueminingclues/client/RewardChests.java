package blueminingclues.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

// Dungeon and Kuudra reward chests show their loot as soon as they open,
// so it stays covered while the numbers spin. Also reads your RNG meter
public class RewardChests {
    public static class Meter {
        String item;
        double stored;
        double needed;
    }

    private static final Pattern DUNGEON_CHEST = Pattern.compile("(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock)(?: Chest)?");
    private static final Pattern KUUDRA_CHEST = Pattern.compile("Paid(?: Chest){1,2}");
    // The list of a whole run's chests, from Croesus
    private static final Pattern DUNGEON_RUN = Pattern.compile(".*Catacombs - Flo\\w* ?([IV]+)?");
    private static final Pattern KUUDRA_RUN = Pattern.compile("Kuudra - (Basic|Hot|Burning|Fiery|Infernal)");
    private static final Pattern FLOOR = Pattern.compile("The Catacombs \\(([FM][1-7])\\)");
    private static final Pattern TIER = Pattern.compile("Kuudra's Hollow \\(T([1-5])\\)");
    private static final Pattern BOOK = Pattern.compile("Enchanted Book \\((.+)\\)");
    private static final Pattern PROGRESS = Pattern.compile("([\\d,]+)\\s*/\\s*([\\d,.]+)([kKmM]?)\\s*$");

    private static final Set<String> seen = new HashSet<>();
    private static final Set<ItemStack> covered = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<DropRoulette.Spin> spins = new ArrayList<>();
    private static AbstractContainerScreen<?> menu;
    private static int age;
    private static Object level;
    private static boolean decided;
    // The last dungeon floor or Kuudra tier you were in or looked at
    private static String floor;
    private static String tier;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(RewardChests::tick);
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container)) return;
            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> {
                // Menus dim the HUD, so the numbers are drawn again on top
                if (menu == container && !spins.isEmpty()) DropRoulette.draw(graphics, System.currentTimeMillis());
            });
            // No buying from a chest you can't see
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> menu != container || !covering());
            // Cover it before the first frame
            open(container);
        });
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (covered.contains(stack) && covering()) {
                lines.clear();
                lines.add(Component.literal("Still rolling..."));
            }
        });
    }

    static boolean covering() {
        return menu != null && Settings.get().rouletteHideMessage
                && (!decided || spins.stream().anyMatch(spin -> !spin.landed));
    }

    public static void drawSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (!covering() || slot.container instanceof Inventory || Minecraft.getInstance().gui.screen() != menu) return;
        graphics.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y + 17, 0xFF2A2933);
    }

    // "F7" or "K1" style name of the loot table for this menu, or null if it isn't a reward menu
    static String source(String title) {
        Settings s = Settings.get();
        Matcher run = DUNGEON_RUN.matcher(title);
        if (run.matches()) {
            if (run.group(1) != null) {
                int number = List.of("I", "II", "III", "IV", "V", "VI", "VII").indexOf(run.group(1)) + 1;
                boolean master = title.contains("Master") || title.startsWith("MM");
                if (number > 0) floor = (master ? "M" : "F") + number;
            }
            return s.rouletteDungeon ? floor : null;
        }
        run = KUUDRA_RUN.matcher(title);
        if (run.matches()) {
            tier = "K" + (List.of("Basic", "Hot", "Burning", "Fiery", "Infernal").indexOf(run.group(1)) + 1);
            return s.rouletteKuudra ? tier : null;
        }
        if (DUNGEON_CHEST.matcher(title).matches()) return s.rouletteDungeon ? floor : null;
        if (KUUDRA_CHEST.matcher(title).matches()) return s.rouletteKuudra ? tier : null;
        return null;
    }

    private static List<DropData.Drop> wanted(String title, String source) {
        Settings s = Settings.get();
        Matcher chest = DUNGEON_CHEST.matcher(title);
        String kind = chest.matches() ? chest.group(1) : null;
        return DropData.find("chest", source, 0).stream()
                .flatMap(found -> found.drops().stream())
                .filter(d -> s.rouletteDrops.contains(d.id()))
                // A drop that only comes in one chest doesn't spin for the others
                .filter(d -> kind == null || d.tag() == null || d.tag().equals(kind))
                .sorted((a, b) -> Double.compare(a.percent(), b.percent()))
                .toList();
    }

    private static String strip(Component text) {
        return ChatFormatting.stripFormatting(text.getString()).strip();
    }

    private static List<String> lines(ItemStack stack) {
        List<String> lines = new ArrayList<>();
        lines.add(strip(stack.getHoverName()));
        var lore = stack.get(DataComponents.LORE);
        if (lore != null) lore.lines().forEach(line -> lines.add(strip(line)));
        return lines;
    }

    // Whether this line of a chest is the item itself
    static boolean matches(String line, String name) {
        Matcher book = BOOK.matcher(line);
        // Ultimate enchants are listed without that word in the drop list
        String text = book.find() ? book.group(1).replaceFirst("^Ultimate ", "") : line;
        text = text.replaceFirst("^\\[Lvl \\d+\\] ", "").replaceFirst("^(Hot|Burning|Fiery|Infernal) (?=\\w+ (Helmet|Chestplate|Leggings|Boots))", "")
                .replaceFirst(" x\\d+$", "").strip();
        return text.equals(name) || (text + " Pet").equals(name);
    }

    private static void open(AbstractContainerScreen<?> screen) {
        if (screen == menu) return;
        menu = null;
        covered.clear();
        spins.clear();
        String title = strip(screen.getTitle());
        String source = Settings.get().roulette ? source(title) : null;
        if (source == null || wanted(title, source).isEmpty()) return;
        menu = screen;
        age = 0;
        decided = false;
    }

    private static void tick(Minecraft client) {
        // A new run can have a chest that looks just like an old one
        if (client.level != level) {
            level = client.level;
            seen.clear();
        }
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen) || client.player == null) {
            menu = null;
            covered.clear();
            spins.clear();
            if (client.level != null) {
                for (String line : Markers.sidebar()) {
                    Matcher m = FLOOR.matcher(line);
                    if (m.find()) floor = m.group(1);
                    m = TIER.matcher(line);
                    if (m.find()) tier = "K" + m.group(1);
                }
            }
            return;
        }
        String title = strip(screen.getTitle());
        if (title.endsWith("RNG Meter")) readMeter(screen, title);
        if (screen != menu) open(screen);
        if (menu == null) return;
        for (Slot slot : screen.getMenu().slots) {
            if (!(slot.container instanceof Inventory) && slot.hasItem()) covered.add(slot.getItem());
        }
        // The items arrive a moment after the menu opens
        if (!decided && ++age >= 6) {
            decided = true;
            reveal(screen, title, System.currentTimeMillis());
        }
    }

    private static void reveal(AbstractContainerScreen<?> screen, String title, long now) {
        String source = source(title);
        if (source == null) return;
        List<ItemStack> loot = screen.getMenu().slots.stream()
                .filter(slot -> !(slot.container instanceof Inventory) && slot.hasItem())
                .map(Slot::getItem)
                .toList();
        List<String> text = loot.stream().flatMap(stack -> lines(stack).stream()).toList();
        // The same chest again has nothing new to show
        if (!seen.add(title + text)) return;
        for (var drop : wanted(title, source)) {
            String name = DropData.items.get(drop.id()).name();
            boolean won = loot.stream().anyMatch(stack -> drop.id().equals(DropRoulette.id(stack)))
                    || text.stream().anyMatch(line -> matches(line, name));
            double percent = Math.min(100, drop.percent() * DropRoulette.boost(source, drop.id()));
            if (!won && DropRoulette.onlyWhenGot(drop.id())) continue;
            var spin = DropRoulette.reveal(drop.id(), percent, won, now);
            if (spin != null) {
                loot.stream().filter(stack -> drop.id().equals(DropRoulette.id(stack))).findFirst()
                        .ifPresent(stack -> spin.icon = stack.copy());
                spins.add(spin);
            }
        }
    }

    private static void readMeter(AbstractContainerScreen<?> screen, String title) {
        DropData.load();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory || !slot.hasItem()) continue;
            List<String> lines = lines(slot.getItem());
            if (lines.stream().noneMatch(line -> line.equals("SELECTED"))) continue;
            String id = DropRoulette.id(slot.getItem());
            for (String line : lines) {
                if (id == null || !DropData.items.containsKey(id)) id = DropRoulette.named(line);
                Matcher m = PROGRESS.matcher(line);
                String key = key(title);
                if (!m.find() || id == null || key == null) continue;
                Meter meter = new Meter();
                meter.item = id;
                meter.stored = Double.parseDouble(m.group(1).replace(",", ""));
                double scale = m.group(3).equalsIgnoreCase("k") ? 1_000 : m.group(3).equalsIgnoreCase("m") ? 1_000_000 : 1;
                meter.needed = Double.parseDouble(m.group(2).replace(",", "")) * scale;
                Meter old = Settings.get().rouletteMeters.put(key, meter);
                if (old == null || !old.item.equals(id) || old.stored != meter.stored) Settings.save();
            }
        }
    }

    // Which slayer or floor a meter menu is for
    static String key(String title) {
        String name = title.replace("RNG Meter", "").strip();
        if (DropData.meter.containsKey(name)) return name;
        Matcher m = Pattern.compile("Floor ([IV]+)").matcher(name);
        if (!m.find()) return null;
        int number = List.of("I", "II", "III", "IV", "V", "VI", "VII").indexOf(m.group(1)) + 1;
        return (name.contains("Master") || name.startsWith("MM") ? "M" : "F") + number;
    }

    static String meters() {
        var meters = Settings.get().rouletteMeters;
        return meters.isEmpty() ? "Open /rng to read" : String.join(", ", meters.keySet().stream().sorted().toList());
    }
}
