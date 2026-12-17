package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Next to a dungeon reward chest (Wood to Bedrock) or a Kuudra chest: what each item in it sells for, what the chest
// costs to open, and the profit
public class ChestProfit {
    private static final List<String> CHESTS = List.of("Wood Chest", "Gold Chest", "Diamond Chest", "Emerald Chest",
            "Obsidian Chest", "Bedrock Chest", "Free Chest", "Paid Chest");
    private static final Pattern ESSENCE = Pattern.compile("^(\\w+) Essence x([\\d,]+)$");
    private static final Pattern AMOUNT = Pattern.compile("^(.+?) x([\\d,]+)$");
    private static final Pattern COINS = Pattern.compile("^([\\d,]+) Coins$");
    // The keys a chest can ask for, by the bazaar or auction name
    private static final Map<String, String> KEYS = Map.of(
            "Dungeon Chest Key", "DUNGEON_CHEST_KEY", "Kuudra Key", "KUUDRA_TIER_KEY", "Hot Kuudra Key", "KUUDRA_HOT_TIER_KEY",
            "Burning Kuudra Key", "KUUDRA_BURNING_TIER_KEY", "Fiery Kuudra Key", "KUUDRA_FIERY_TIER_KEY",
            "Infernal Kuudra Key", "KUUDRA_INFERNAL_TIER_KEY");

    record Line(String name, double value) {}
    record Result(List<Line> items, double cost, boolean costKnown, double total) {}

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> chest)) return;
            String title = plain(screen.getTitle().getString()).trim();
            if (!CHESTS.contains(title)) return;
            ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
                if (Settings.get().chestProfit) draw(chest, g);
            });
        });
    }

    private static String plain(String s) {
        String p = ChatFormatting.stripFormatting(s);
        return p == null ? "" : p;
    }

    static Result work(List<ItemStack> top) {
        List<Line> items = new ArrayList<>();
        double cost = 0;
        boolean known = true;
        double total = 0;
        for (ItemStack stack : top) {
            if (stack.isEmpty() || stack.is(Items.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.BLACK))
                    || stack.is(Items.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.GRAY))) continue;
            String name = plain(stack.getHoverName().getString()).trim();
            // The button that opens the chest says what it costs
            List<String> lore = lore(stack);
            int at = lore.indexOf("Cost");
            if (at >= 0) {
                for (int i = at + 1; i < lore.size() && !lore.get(i).isBlank(); i++) {
                    String line = lore.get(i).trim();
                    Matcher coins = COINS.matcher(line);
                    if (coins.matches()) {
                        cost += Double.parseDouble(coins.group(1).replace(",", ""));
                    } else if (line.equalsIgnoreCase("FREE")) {
                        // nothing to pay
                    } else {
                        String key = KEYS.get(line);
                        double each = key == null ? -1 : Prices.worth(new Prices.Key(key, ""));
                        if (each > 0) cost += each;
                        else known = false;
                    }
                }
                continue;
            }
            double value = value(stack, name);
            if (value < 0) continue;
            items.add(new Line(name, value));
            total += value;
        }
        return new Result(items, cost, known, total);
    }

    // What the item sells for: bazaar sell price, or the lowest BIN. Essence shows as a name with an amount
    static double value(ItemStack stack, String name) {
        Matcher essence = ESSENCE.matcher(name);
        if (essence.matches()) {
            double[] market = Prices.bazaar.get("ESSENCE_" + essence.group(1).toUpperCase());
            int amount = Integer.parseInt(essence.group(2).replace(",", ""));
            return market == null ? 0 : sell(market) * amount;
        }
        var tag = Prices.data(stack);
        Prices.Key key = tag == null ? null : Prices.key(tag);
        if (key == null) return -1;
        int count = stack.getCount();
        Matcher amount = AMOUNT.matcher(name);
        if (count == 1 && amount.matches()) count = Integer.parseInt(amount.group(2).replace(",", ""));
        double[] market = Prices.bazaar.get(key.id());
        if (market != null) return sell(market) * count;
        double each = Prices.worth(key);
        return each > 0 ? each * count : 0;
    }

    private static double sell(double[] market) {
        return market[1] > 0 ? market[1] : Math.max(0, market[0]);
    }

    private static List<String> lore(ItemStack stack) {
        List<String> out = new ArrayList<>();
        var lore = stack.get(DataComponents.LORE);
        if (lore != null) for (var line : lore.lines()) out.add(plain(line.getString()).trim());
        return out;
    }

    private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        Prices.refresh();
        var menu = screen.getMenu();
        int topSize = Math.max(0, menu.slots.size() - 36);
        List<ItemStack> top = new ArrayList<>();
        for (int i = 0; i < topSize; i++) top.add(menu.slots.get(i).getItem());
        Result r = work(top);
        var font = Minecraft.getInstance().font;
        // Each line is a name on the left and coins on the right
        List<String[]> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (Line line : r.items()) {
            lines.add(new String[] {font.plainSubstrByWidth(line.name(), 110), Prices.coins(line.value())});
            colors.add(line.value() > 0 ? 0xFFFFFFFF : 0xFF888888);
        }
        lines.add(new String[] {"Loot", Prices.coins(r.total())});
        colors.add(0xFFFFFF55);
        lines.add(new String[] {"Cost", Prices.coins(r.cost()) + (r.costKnown() ? "" : " + key")});
        colors.add(0xFFFF8855);
        double profit = r.total() - r.cost();
        lines.add(new String[] {"Profit", (profit >= 0 ? "+" : "-") + Prices.coins(Math.abs(profit))});
        colors.add(profit >= 0 ? 0xFF55FF55 : 0xFFFF5555);
        int left = 0, right = 0;
        for (String[] l : lines) {
            left = Math.max(left, font.width(l[0]));
            right = Math.max(right, font.width(l[1]));
        }
        int w = left + 10 + right + 8;
        int h = lines.size() * 10 + 6;
        int x = ScreenPos.get(screen, "leftPos") + ScreenPos.get(screen, "imageWidth") + 4;
        // Not enough room on the right: go on the left of the chest instead
        if (x + w > g.guiWidth()) x = Math.max(0, ScreenPos.get(screen, "leftPos") - w - 4);
        int y = ScreenPos.get(screen, "topPos");
        g.fill(x, y, x + w, y + h, 0xF0101018);
        for (int i = 0; i < lines.size(); i++) {
            String[] l = lines.get(i);
            int ly = y + 4 + i * 10;
            // A gap before the totals
            if (i >= lines.size() - 3) g.fill(x + 4, y + 2 + (lines.size() - 3) * 10, x + w - 4, y + 3 + (lines.size() - 3) * 10, 0x40FFFFFF);
            g.text(font, l[0], x + 4, ly, colors.get(i), true);
            g.text(font, l[1], x + w - 4 - font.width(l[1]), ly, colors.get(i), true);
        }
    }
}
