package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

// In a minion's menu: what the items it has stored sell for, and what the next tier costs to craft
public class Minions {
    private static final Pattern TITLE = Pattern.compile("^(.+ Minion) ([IVX]+)$");
    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"};
    // The 15 storage slots on the right of the menu
    private static final int[] STORAGE = {21, 22, 23, 24, 25, 30, 31, 32, 33, 34, 39, 40, 41, 42, 43};

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> chest) || !TITLE.matcher(Ui.title(screen.getTitle())).matches()) return;
            ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
                if (Settings.get().minionHelper) draw(chest, g);
            });
        });
    }

    static int tier(String roman) {
        for (int i = 1; i < ROMAN.length; i++) if (ROMAN[i].equals(roman)) return i;
        return 0;
    }

    // { coins, ingredients that couldn't be priced }, or null when the next tier isn't known
    static double[] upgradeCost(String minion, int tier) {
        if (tier + 1 >= ROMAN.length) return null;
        String id = ChestProfit.idFor(minion + " " + ROMAN[tier + 1]);
        Recipes.Item item = id == null ? null : Recipes.lookup(id);
        if (item == null || item.g() == null || item.g().isEmpty()) return null;
        double cost = 0, unknown = 0;
        for (String part : item.g().values()) {
            String[] p = part.split(":");
            // The minion you put in the middle isn't bought
            if (p[0].contains("_GENERATOR_")) continue;
            int count = p.length > 1 ? Integer.parseInt(p[1]) : 1;
            double each = Prices.worth(new Prices.Key(p[0], ""));
            if (each > 0) cost += each * count;
            else unknown++;
        }
        return new double[] {cost, unknown};
    }

    private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        Matcher m = TITLE.matcher(Ui.title(screen.getTitle()));
        if (!m.matches()) return;
        Prices.refresh();
        Recipes.ensure();
        var slots = screen.getMenu().slots;
        double stored = 0;
        for (int i : STORAGE) {
            if (i >= slots.size() - 36) continue;
            ItemStack s = slots.get(i).getItem();
            Prices.Key key = s.isEmpty() ? null : Prices.key(Cache.data(s));
            if (key == null) continue;
            double[] market = Prices.bazaar.get(key.id());
            double each = market != null ? (market[1] > 0 ? market[1] : market[0]) : Prices.npc.getOrDefault(key.id(), 0.0);
            stored += each * s.getCount();
        }
        List<String> lines = new ArrayList<>();
        lines.add("Stored: " + Prices.coins(stored));
        int tier = tier(m.group(2));
        double[] up = upgradeCost(m.group(1), tier);
        if (up != null) lines.add("Tier " + ROMAN[tier + 1] + " costs " + Prices.coins(up[0]) + (up[1] > 0 ? " + " + (int) up[1] + " unpriced" : ""));
        else if (tier + 1 < ROMAN.length) lines.add("Next tier: not in the recipe list");
        var font = Minecraft.getInstance().font;
        int w = 0;
        for (String l : lines) w = Math.max(w, font.width(l));
        int x = ScreenPos.get(screen, "leftPos") + ScreenPos.get(screen, "imageWidth") + 4;
        if (x + w + 8 > g.guiWidth()) x = Math.max(0, ScreenPos.get(screen, "leftPos") - w - 12);
        int y = ScreenPos.get(screen, "topPos");
        g.fill(x, y, x + w + 8, y + lines.size() * 10 + 6, 0xF0101018);
        for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x + 4, y + 4 + i * 10, 0xFFFFFFFF, true);
    }
}
