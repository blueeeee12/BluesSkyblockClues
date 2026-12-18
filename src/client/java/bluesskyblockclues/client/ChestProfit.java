package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

// Croesus overlay. In a menu that lists reward chests (Croesus's page for a past run, and the chest picker at the end
// of a dungeon or Kuudra run), each chest's tooltip lists its contents and its cost. This prices every chest from
// that, writes the profit on it and marks the best one
public class ChestProfit {
    private static final List<String> CHESTS = List.of("Wood", "Gold", "Diamond", "Emerald", "Obsidian", "Bedrock", "Free", "Paid");
    private static final Pattern ESSENCE = Pattern.compile("^(\\w+) Essence x([\\d,]+)$");
    private static final Pattern AMOUNT = Pattern.compile("^(.+?) x([\\d,]+)$");
    private static final Pattern BOOK = Pattern.compile("^Enchanted Book \\((.+) ([IVXL]+)\\)$");
    private static final Pattern COINS = Pattern.compile("^([\\d,]+) Coins$");
    private static final Map<String, String> KEYS = Map.of(
            "Dungeon Chest Key", "DUNGEON_CHEST_KEY", "Kuudra Key", "KUUDRA_TIER_KEY", "Hot Kuudra Key", "KUUDRA_HOT_TIER_KEY",
            "Burning Kuudra Key", "KUUDRA_BURNING_TIER_KEY", "Fiery Kuudra Key", "KUUDRA_FIERY_TIER_KEY",
            "Infernal Kuudra Key", "KUUDRA_INFERNAL_TIER_KEY");

    static String lastTitle = "";
    static List<String> lastItems = List.of();

    record Chest(int slot, String name, double loot, double cost, int unknown) {
        double profit() { return loot - cost; }
    }

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> chest)) return;
            // Kept for the debug file: the last menu you closed, its title as Hypixel sent it and what was in it
            ScreenEvents.remove(screen).register(closed -> {
                lastTitle = screen.getTitle().getString();
                List<String> items = new ArrayList<>();
                var slots = chest.getMenu().slots;
                for (int i = 0; i < Math.max(0, slots.size() - 36); i++) {
                    ItemStack stack = slots.get(i).getItem();
                    if (stack.isEmpty()) continue;
                    var tag = Prices.data(stack);
                    StringBuilder b = new StringBuilder("  slot " + i + ": " + plain(stack.getHoverName().getString())
                            + " x" + stack.getCount() + "  id " + (tag == null ? "" : tag.getStringOr("id", "")));
                    for (String line : lore(stack)) if (!line.isBlank()) b.append(" | ").append(line);
                    items.add(b.toString());
                }
                lastItems = items;
            });
            ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
                if (Settings.get().chestProfit) draw(chest, g);
            });
        });
    }

    private static String plain(String s) {
        String p = ChatFormatting.stripFormatting(s);
        return p == null ? "" : p.trim();
    }

    private static List<String> lore(ItemStack stack) {
        List<String> out = new ArrayList<>();
        var lore = stack.get(DataComponents.LORE);
        if (lore != null) for (var line : lore.lines()) out.add(plain(line.getString()));
        return out;
    }

    // SkyBlock item names to their ids, from the recipe data
    private static Map<String, String> names = Map.of();
    private static int namesFrom;

    static String idFor(String name) {
        var items = Recipes.items();
        if (items.size() != namesFrom) {
            Map<String, String> built = new HashMap<>();
            for (var item : items.values()) {
                if (item.name() != null) built.putIfAbsent(item.name().toLowerCase(Locale.ROOT).trim(), item.id());
            }
            names = built;
            namesFrom = items.size();
        }
        return names.get(name.toLowerCase(Locale.ROOT));
    }

    private static int roman(String s) {
        int total = 0, last = 0;
        for (int i = s.length() - 1; i >= 0; i--) {
            int v = switch (s.charAt(i)) { case 'I' -> 1; case 'V' -> 5; case 'X' -> 10; case 'L' -> 50; default -> 0; };
            total += v < last ? -v : v;
            last = Math.max(last, v);
        }
        return total;
    }

    private static double sell(String id) {
        double[] market = Prices.bazaar.get(id);
        if (market != null) return market[1] > 0 ? market[1] : Math.max(0, market[0]);
        double each = Prices.worth(new Prices.Key(id, ""));
        return each > 0 ? each : -1;
    }

    // What one line of a chest's contents sells for, or -1 when it can't be priced
    static double value(String line) {
        Matcher essence = ESSENCE.matcher(line);
        if (essence.matches()) {
            double each = sell("ESSENCE_" + essence.group(1).toUpperCase(Locale.ROOT));
            return each < 0 ? -1 : each * Integer.parseInt(essence.group(2).replace(",", ""));
        }
        Matcher book = BOOK.matcher(line);
        if (book.matches()) {
            String enchant = book.group(1).toUpperCase(Locale.ROOT).replace(' ', '_').replace("-", "_");
            int level = roman(book.group(2));
            for (String id : new String[] {"ENCHANTMENT_" + enchant + "_" + level, "ENCHANTMENT_ULTIMATE_" + enchant + "_" + level}) {
                if (Prices.bazaar.containsKey(id)) return sell(id);
            }
            return -1;
        }
        int count = 1;
        String name = line;
        Matcher amount = AMOUNT.matcher(line);
        if (amount.matches()) {
            name = amount.group(1);
            count = Integer.parseInt(amount.group(2).replace(",", ""));
        }
        String id = idFor(name);
        if (id == null) return -1;
        double each = sell(id);
        return each < 0 ? -1 : each * count;
    }

    // A chest from its tooltip: the lines under Contents and under Cost. Null when the item isn't a reward chest
    static Chest read(int slot, String name, List<String> lore) {
        boolean isChest = false;
        for (String kind : CHESTS) if (name.equals(kind + " Chest") || name.equals(kind)) isChest = true;
        int contents = lore.indexOf("Contents");
        if (!isChest || contents < 0) return null;
        double loot = 0, cost = 0;
        int unknown = 0;
        for (int i = contents + 1; i < lore.size() && !lore.get(i).isBlank(); i++) {
            double v = value(lore.get(i));
            if (v < 0) unknown++;
            else loot += v;
        }
        int at = lore.indexOf("Cost");
        for (int i = at + 1; at >= 0 && i < lore.size() && !lore.get(i).isBlank(); i++) {
            String line = lore.get(i);
            Matcher coins = COINS.matcher(line);
            if (coins.matches()) cost += Double.parseDouble(coins.group(1).replace(",", ""));
            else if (KEYS.containsKey(line)) cost += Math.max(0, sell(KEYS.get(line)));
        }
        return new Chest(slot, name, loot, cost, unknown);
    }

    static String compact(double coins) {
        double a = Math.abs(coins);
        String sign = coins < 0 ? "-" : "+";
        if (a >= 1_000_000) return sign + String.format(Locale.ROOT, "%.1fM", a / 1_000_000);
        if (a >= 1_000) return sign + Math.round(a / 1_000) + "k";
        return sign + Math.round(a);
    }

    private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        var slots = screen.getMenu().slots;
        int top = Math.max(0, slots.size() - 36);
        List<Chest> chests = new ArrayList<>();
        for (int i = 0; i < top; i++) {
            ItemStack stack = slots.get(i).getItem();
            if (stack.isEmpty()) continue;
            Chest chest = read(i, plain(stack.getHoverName().getString()), lore(stack));
            if (chest != null) chests.add(chest);
        }
        if (chests.isEmpty()) return;
        Prices.refresh();
        Recipes.ensure();
        Chest best = null;
        for (Chest chest : chests) if (best == null || chest.profit() > best.profit()) best = chest;
        var font = Minecraft.getInstance().font;
        int left = ScreenPos.get(screen, "leftPos"), topPos = ScreenPos.get(screen, "topPos");
        for (Chest chest : chests) {
            Slot slot = slots.get(chest.slot());
            int x = left + slot.x, y = topPos + slot.y;
            boolean good = chest.profit() > 0;
            if (chest == best && good) g.outline(x - 1, y - 1, 18, 18, 0xFF55FF55);
            String text = compact(chest.profit());
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(x + 8, y + 17);
            pose.scale(0.6f, 0.6f);
            g.fill(-font.width(text) / 2 - 1, -1, font.width(text) / 2 + 1, 9, 0xC0000000);
            g.centeredText(font, text, 0, 0, good ? 0xFF55FF55 : 0xFFFF5555);
            pose.popMatrix();
        }
        // The same thing as a list, best first
        chests.sort((a, b) -> Double.compare(b.profit(), a.profit()));
        List<String[]> lines = new ArrayList<>();
        for (Chest chest : chests) {
            lines.add(new String[] {chest.name() + (chest.unknown() > 0 ? " (" + chest.unknown() + " unpriced)" : ""), compact(chest.profit())});
        }
        int lw = 0, rw = 0;
        for (String[] l : lines) {
            lw = Math.max(lw, font.width(l[0]));
            rw = Math.max(rw, font.width(l[1]));
        }
        int w = lw + 10 + rw + 8, h = lines.size() * 10 + 6;
        int px = left + ScreenPos.get(screen, "imageWidth") + 4;
        if (px + w > g.guiWidth()) px = Math.max(0, left - w - 4);
        g.fill(px, topPos, px + w, topPos + h, 0xF0101018);
        for (int i = 0; i < lines.size(); i++) {
            String[] l = lines.get(i);
            boolean good = chests.get(i).profit() > 0;
            int color = i == 0 && good ? 0xFF55FF55 : good ? 0xFFFFFFFF : 0xFFFF5555;
            g.text(font, l[0], px + 4, topPos + 4 + i * 10, color, true);
            g.text(font, l[1], px + w - 4 - font.width(l[1]), topPos + 4 + i * 10, color, true);
        }
    }
}
