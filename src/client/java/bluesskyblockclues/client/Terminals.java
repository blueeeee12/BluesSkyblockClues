// Floor 7 terminal helper: highlights what to click. The way each terminal is read is adapted from Odin
// (https://github.com/odtheking/Odin, BSD-3-Clause, notice in Puzzles.java). It only colours slots and never clicks
// for you.
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.StainedGlassPaneBlock;

public class Terminals {
    private static final Pattern STARTS = Pattern.compile("^What starts with: '(\\w)'\\?$");
    private static final Pattern SELECT = Pattern.compile("^Select all the ([\\w ]+) items!$");
    private static final DyeColor[] RUBIX = {DyeColor.ORANGE, DyeColor.YELLOW, DyeColor.GREEN, DyeColor.BLUE, DyeColor.RED};

    // What to show on each slot: a colour and an optional number
    record Mark(int color, String text) {}

    private static Object lastScreen;
    private static long lastFrame;
    private static DyeColor rubixGoal;
    private static Map<Integer, Mark> marks = Map.of();

    public static void drawSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (!Settings.get().terminals) return;
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        if (slot.container instanceof Inventory) return;
        long frame = System.nanoTime() / 50_000_000L;
        if (screen != lastScreen || frame != lastFrame) {
            if (screen != lastScreen) rubixGoal = null;
            lastScreen = screen;
            lastFrame = frame;
            marks = solve(screen.getTitle().getString(), screen.getMenu().slots);
        }
        Mark mark = marks.get(screen.getMenu().slots.indexOf(slot));
        if (mark == null) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, mark.color);
        if (mark.text != null) {
            var font = Minecraft.getInstance().font;
            graphics.text(font, mark.text, slot.x + 8 - font.width(mark.text) / 2, slot.y + 4, 0xFFFFFFFF, true);
        }
    }

    static Map<Integer, Mark> solve(String title, List<Slot> all) {
        int size = title.equals("Correct all the panes!") || title.equals("Change all to same color!")
                || STARTS.matcher(title).matches() ? 45 : title.equals("Click in order!") ? 36
                : SELECT.matcher(title).matches() || title.equals("Click the button on time!") ? 54 : 0;
        if (size == 0 || all.size() < size) return Map.of();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < size - 9; i++) items.add(all.get(i).getItem());
        Map<Integer, Mark> out = new HashMap<>();
        int good = Colors.argb("terminal") & 0x00FFFFFF | 0xB0000000;

        if (title.equals("Correct all the panes!")) {
            for (int i = 0; i < items.size(); i++) if (items.get(i).is(Items.STAINED_GLASS_PANE.pick(DyeColor.RED))) out.put(i, new Mark(good, null));
        } else if (title.equals("Click in order!")) {
            List<Integer> red = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) if (items.get(i).is(Items.STAINED_GLASS_PANE.pick(DyeColor.RED))) red.add(i);
            red.sort((a, b) -> Integer.compare(items.get(a).getCount(), items.get(b).getCount()));
            int[] shades = {good, 0xB0FFAA00, 0xB0FF5555};
            for (int k = 0; k < red.size() && k < 3; k++) {
                out.put(red.get(k), new Mark(shades[k], String.valueOf(items.get(red.get(k)).getCount())));
            }
        } else if (title.equals("Change all to same color!")) {
            Map<Integer, DyeColor> panes = new HashMap<>();
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).getItem() instanceof BlockItem block && block.getBlock() instanceof StainedGlassPaneBlock pane
                        && pane.getColor() != DyeColor.BLACK) panes.put(i, pane.getColor());
            }
            if (panes.isEmpty()) return out;
            if (rubixGoal == null) {
                int bestTotal = Integer.MAX_VALUE;
                for (DyeColor goal : RUBIX) {
                    int total = 0;
                    for (int clicks : rubixClicks(goal, panes).values()) total += Math.abs(clicks);
                    if (total < bestTotal) { bestTotal = total; rubixGoal = goal; }
                }
            }
            rubixClicks(rubixGoal, panes).forEach((slot, clicks) -> out.put(slot, new Mark(clicks > 0 ? good : 0xB05555FF,
                    clicks > 0 ? String.valueOf(clicks) : clicks + "")));
        } else if (title.equals("Click the button on time!")) {
            int magenta = -1, green = -1;
            for (int i = 0; i < items.size(); i++) {
                if (magenta < 0 && items.get(i).is(Items.STAINED_GLASS_PANE.pick(DyeColor.MAGENTA))) magenta = i;
                if (items.get(i).is(Items.STAINED_GLASS_PANE.pick(DyeColor.LIME))) green = i;
            }
            if (magenta >= 0) out.put(magenta, new Mark(0xB0FF55FF, null));
            if (green >= 0) out.put(green, new Mark(green % 9 == magenta % 9 ? good : 0xB0FFFFFF, green % 9 == magenta % 9 ? "NOW" : null));
        } else {
            Matcher starts = STARTS.matcher(title);
            Matcher select = SELECT.matcher(title);
            for (int i = 0; i < items.size(); i++) {
                ItemStack stack = items.get(i);
                if (stack.isEmpty() || stack.hasFoil() || stack.is(Items.STAINED_GLASS_PANE.pick(DyeColor.BLACK))) continue;
                String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
                boolean match = starts.matches() ? name.startsWith(starts.group(1).toLowerCase(Locale.ROOT))
                        : select.matches() && selectMatches(select.group(1), name);
                if (match) out.put(i, new Mark(good, null));
            }
        }
        return out;
    }

    private static boolean selectMatches(String colorName, String itemName) {
        String color = colorName.toLowerCase(Locale.ROOT).replace("silver", "light gray");
        Set<String> prefixes = switch (color) {
            case "black" -> Set.of("black", "ink");
            case "blue" -> Set.of("blue", "lapis");
            case "brown" -> Set.of("brown", "cocoa");
            case "white" -> Set.of("white", "bone", "wool");
            case "green" -> Set.of("green", "cactus");
            case "red" -> Set.of("red", "rose");
            case "yellow" -> Set.of("yellow", "dandelion");
            case "light gray" -> Set.of("silver", "light gray");
            default -> Set.of(color);
        };
        for (String prefix : prefixes) if (itemName.startsWith(prefix)) return true;
        return false;
    }

    // Left clicks move a pane one colour forward, right clicks one back
    private static Map<Integer, Integer> rubixClicks(DyeColor goal, Map<Integer, DyeColor> panes) {
        int target = java.util.Arrays.asList(RUBIX).indexOf(goal);
        Map<Integer, Integer> out = new HashMap<>();
        panes.forEach((slot, color) -> {
            int from = java.util.Arrays.asList(RUBIX).indexOf(color);
            if (from < 0) return;
            int forward = from > target ? target + RUBIX.length - from : target - from;
            int clicks = forward > 2 ? forward - RUBIX.length : forward;
            if (clicks != 0) out.put(slot, clicks);
        });
        return out;
    }
}
