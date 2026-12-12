// Bestiary menu formats adapted from SkyHanni (LGPL-2.1)
// https://github.com/hannibal002/SkyHanni
package blueminingclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

// Bestiary progress, shown under the collection tracker
public class Bestiary {
    public static class Mob {
        int tier;
        long current;
        long needed;
        boolean maxed;
    }

    private static final Pattern NAME = Pattern.compile("^(.+?)(?: ([IVXL]+|\\d+))?$");
    private static final Pattern BAR = Pattern.compile("([\\d,.]+[kKmMbB]?)/([\\d,.]+[kKmMbB]?)\\s*$");
    // A line of the Bestiary widget in the tab list, like " Scatha 5: 12/25"
    private static final Pattern TAB = Pattern.compile(
            "^\\s+([A-Z][A-Za-z' -]+?) (\\d+|[IVXL]+): (?:([\\d,.]+[kKmM]?)/([\\d,.]+[kKmM]?)|(MAX).*)\\s*$");
    private static int ticks;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (++ticks % 10 != 0 || client.player == null || client.getConnection() == null
                    || !Settings.get().bestiary || Stats.area().isEmpty()) return;
            for (var entry : client.getConnection().getListedOnlinePlayers()) {
                var name = entry.getTabListDisplayName();
                if (name != null) readTabLine(ChatFormatting.stripFormatting(name.getString()));
            }
            if (client.gui.screen() instanceof AbstractContainerScreen<?> screen) readMenu(screen);
        });
    }

    private static long number(String text) {
        double scale = 1;
        char last = Character.toLowerCase(text.charAt(text.length() - 1));
        if (last == 'k') scale = 1_000;
        else if (last == 'm') scale = 1_000_000;
        else if (last == 'b') scale = 1_000_000_000;
        if (scale > 1) text = text.substring(0, text.length() - 1);
        return Math.round(Double.parseDouble(text.replace(",", "")) * scale);
    }

    private static int level(String text) {
        if (text == null) return 0;
        if (Character.isDigit(text.charAt(0))) return Integer.parseInt(text);
        int total = 0;
        int previous = 0;
        for (int i = text.length() - 1; i >= 0; i--) {
            int value = switch (text.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                default -> 50;
            };
            total += value < previous ? -value : value;
            previous = value;
        }
        return total;
    }

    private static Mob mob(String name) {
        return Settings.get().bestiaryProgress.computeIfAbsent(name, key -> new Mob());
    }

    static void readTabLine(String line) {
        Matcher m = TAB.matcher(line);
        if (!m.matches()) return;
        try {
            Mob mob = mob(m.group(1));
            mob.tier = level(m.group(2));
            mob.maxed = m.group(5) != null;
            if (!mob.maxed) {
                mob.current = number(m.group(3));
                mob.needed = number(m.group(4));
            }
        } catch (NumberFormatException e) {
            // Not a bestiary line after all
        }
    }

    // One family in a /bestiary menu
    static void readItem(String title, List<String> lore) {
        if (lore.stream().noneMatch(line -> line.startsWith("Kills: "))) return;
        Matcher name = NAME.matcher(title);
        if (!name.matches()) return;
        for (int i = 0; i + 1 < lore.size(); i++) {
            if (!lore.get(i).startsWith("Progress to Tier ")) continue;
            Matcher bar = BAR.matcher(lore.get(i + 1));
            if (!bar.find()) continue;
            Mob mob = mob(name.group(1));
            mob.tier = level(name.group(2));
            mob.current = number(bar.group(1));
            mob.needed = number(bar.group(2));
            mob.maxed = false;
            return;
        }
        if (lore.stream().anyMatch(line -> line.startsWith("Overall Progress:") && line.contains("MAX"))) {
            Mob mob = mob(name.group(1));
            mob.tier = level(name.group(2));
            mob.maxed = true;
        }
    }

    private static void readMenu(AbstractContainerScreen<?> screen) {
        String title = ChatFormatting.stripFormatting(screen.getTitle().getString());
        if (!title.contains("Bestiary") && !title.contains("➜") && !title.equals("Search Results")) return;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory || !slot.hasItem()) continue;
            var lore = slot.getItem().get(DataComponents.LORE);
            if (lore == null) continue;
            readItem(ChatFormatting.stripFormatting(slot.getItem().getHoverName().getString()),
                    lore.lines().stream().map(line -> ChatFormatting.stripFormatting(line.getString())).toList());
        }
        Settings.save();
    }

    static String describe(String name) {
        Mob mob = Settings.get().bestiaryProgress.get(name);
        if (mob == null) return name + ": open /bestiary to sync";
        if (mob.maxed) return name + " " + mob.tier + ": maxed!";
        return String.format("%s %d: %,d to tier %d", name, mob.tier, Math.max(0, mob.needed - mob.current), mob.tier + 1);
    }

    // Draws the tracked families starting at y, in the collection tracker's style
    static void draw(GuiGraphicsExtractor graphics, int x, int y) {
        Settings s = Settings.get();
        var font = Minecraft.getInstance().font;
        for (String name : s.trackedBestiary) {
            Mob mob = s.bestiaryProgress.get(name);
            boolean done = mob != null && mob.maxed;
            int color = done ? Colors.argb("barDone") : Colors.argb("collections");
            graphics.text(font, describe(name), x, y, color, true);
            y += 10;
            if (mob == null) continue;
            if (s.collectionNumbers && !done) {
                graphics.text(font, String.format("%,d / %,d", mob.current, mob.needed), x, y, color, true);
                y += 10;
            }
            if (s.collectionBar) {
                double part = done || mob.needed <= 0 ? 1 : (double) mob.current / mob.needed;
                graphics.fill(x, y, x + 122, y + 6, 0xC0000000);
                graphics.fill(x + 1, y + 1, x + 1 + (int) (120 * Math.clamp(part, 0, 1)), y + 5,
                        Colors.argb(done ? "barDone" : "bar"));
                y += 9;
            }
        }
    }
}
