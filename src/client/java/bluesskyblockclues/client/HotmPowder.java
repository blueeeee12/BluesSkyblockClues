// Perk costs are the wiki's formulas, with names and maximums as listed by SkyHanni (LGPL-2.1)
// https://github.com/hannibal002/SkyHanni
package bluesskyblockclues.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

// How much powder a perk has had and how much it takes to max it
public class HotmPowder {
    // "type" is 0 mithril, 1 gemstone, 2 glacite, the same order as the powder tracker
    record Perk(int type, int max, double power, int shift) {}

    static final Map<String, Perk> PERKS = new LinkedHashMap<>();
    private static final Pattern LEVEL = Pattern.compile("^Level (\\d+).*");

    private static void perk(int type, String name, int max, double power) {
        PERKS.put(name, new Perk(type, max, power, 1));
    }

    static {
        perk(0, "Mining Speed", 50, 3);
        perk(0, "Mining Fortune", 50, 3.05);
        perk(0, "Titanium Insanium", 50, 3.1);
        perk(0, "Luck of the Cave", 45, 3.07);
        perk(0, "Efficient Miner", 100, 2.6);
        perk(0, "Quick Forge", 20, 3.2);
        perk(1, "Old-School", 20, 4);
        perk(1, "Professional", 140, 2.3);
        perk(1, "Mole", 200, 2.17883);
        perk(1, "Gem Lover", 20, 4);
        perk(1, "Seasoned Mineman", 100, 2.3);
        perk(1, "Fortunate Mineman", 50, 3.2);
        perk(1, "Blockhead", 20, 4);
        perk(1, "Keep It Cool", 50, 3.07);
        perk(1, "Lonesome Miner", 45, 3.07);
        perk(1, "Great Explorer", 20, 4);
        perk(1, "Powder Buff", 50, 3.2);
        perk(1, "Speedy Mineman", 50, 3.2);
        perk(1, "Subterranean Fisher", 40, 3.07);
        perk(2, "No Stone Unturned", 50, 3.05);
        perk(2, "Strong Arm", 100, 2.3);
        perk(2, "Steady Hand", 100, 2.6);
        perk(2, "Warm Heart", 50, 3.1);
        perk(2, "Surveyor", 20, 4);
        perk(2, "Metal Head", 20, 4);
        perk(2, "Rags to Riches", 50, 3.05);
        perk(2, "Eager Adventurer", 100, 2.3);
        perk(2, "Crystalline", 50, 3.3);
        perk(2, "Gifts from the Departed", 100, 2.45);
        perk(2, "Dead Man's Chest", 50, 3.2);
        perk(2, "Vanguard Seeker", 50, 3.1);
        // Its formula starts from a different number
        PERKS.put("Mining Master", new Perk(2, 10, 5, 7));
    }

    // Powder to go from this level to the next
    static long cost(Perk perk, int level) {
        return (long) Math.pow(level + 1 + perk.shift(), perk.power());
    }

    // Powder it takes to get from unlocked to this level. Bonus levels from items are free
    static long spent(Perk perk, int level) {
        long[] totals = TOTALS.computeIfAbsent(perk, p -> {
            long[] table = new long[p.max() + 1];
            for (int i = 2; i <= p.max(); i++) table[i] = table[i - 1] + cost(p, i - 1);
            return table;
        });
        return totals[Math.clamp(level, 0, perk.max())];
    }

    private static final Map<Perk, long[]> TOTALS = new java.util.HashMap<>();

    static long spentTotal(int type, Map<String, Integer> levels) {
        long total = 0;
        for (var entry : levels.entrySet()) {
            Perk perk = PERKS.get(entry.getKey());
            if (perk != null && perk.type() == type) total += spent(perk, entry.getValue());
        }
        return total;
    }

    private static String number(long value) {
        return String.format("%,d", value);
    }

    // The lines for one perk. "level" is 0 for one you haven't unlocked, "held" is null if it isn't known
    static List<Component> lines(Perk perk, int level, Long held) {
        String type = Powder.TYPES[perk.type()];
        var color = perk.type() == 0 ? ChatFormatting.DARK_GREEN
                : perk.type() == 1 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.AQUA;
        Component max = Component.literal(type + " powder: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(number(spent(perk, level)) + " / " + number(spent(perk, perk.max())))
                        .withStyle(color));
        if (level <= 0 || level >= perk.max()) return List.of(max);
        String next = (held == null ? "" : number(held) + " / ") + number(cost(perk, level));
        return List.of(max, Component.literal("Next level: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(next).withStyle(color)));
    }

    public static void init() {
        ItemTooltipCallback.EVENT.register((stack, context, type, tooltip) -> {
            var screen = Minecraft.getInstance().gui.screen();
            if (!Settings.get().hotmPowderTooltip || screen == null || !Hotm.isHotm(screen)) return;
            add(stack, tooltip);
        });
    }

    static void add(ItemStack stack, List<Component> tooltip) {
        String name = ChatFormatting.stripFormatting(stack.getHoverName().getString());
        Perk perk = PERKS.get(name);
        var lore = stack.get(DataComponents.LORE);
        if (perk == null || lore == null) return;
        List<String> lines = lore.lines().stream().map(l -> ChatFormatting.stripFormatting(l.getString())).toList();
        int level = 0;
        // Locked perks show a level too, so only count one you actually own
        if (Hotm.parse(name, lines) != null) {
            for (String line : lines) {
                Matcher m = LEVEL.matcher(line);
                if (m.matches()) level = Integer.parseInt(m.group(1));
            }
        }
        tooltip.add(Component.empty());
        tooltip.addAll(lines(perk, level, Powder.total(perk.type())));
    }
}
