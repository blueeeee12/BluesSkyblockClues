// Floor 7 terminals. How each terminal is solved and which clicks count as right is ported from Odin's terminal
// handlers (https://github.com/odtheking/Odin, BSD-3-Clause, notice in Puzzles.java). It colours what to click and can
// stop clicks on the wrong slot; it never clicks for you
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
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
    enum Kind { NONE, PANES, RUBIX, NUMBERS, STARTS, SELECT, MELODY }

    record Mark(int color, String text) {}

    private static Object lastScreen;
    private static long lastFrame;
    private static Kind kind = Kind.NONE;
    private static DyeColor rubixGoal;
    private static Map<Integer, Mark> marks = Map.of();
    // Rubix: how many clicks each pane needs, negative for right clicks
    private static Map<Integer, Integer> rubixClicks = Map.of();
    private static List<Integer> numbers = List.of();
    private static int melodyButton = -1;
    private static boolean melodyNow;
    // Starts With: slots already clicked, since some items always shine and can't be told apart by that
    private static final Set<Integer> clicked = new HashSet<>();
    private static int area;

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> chest)) return;
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> allow(chest, event.x(), event.y(), event.button()));
        });
    }

    // Lets a click through only if it's one the terminal wants. Holding shift lets anything through
    static boolean allow(AbstractContainerScreen<?> screen, double mx, double my, int button) {
        if (!Settings.get().terminals || !Settings.get().terminalsBlockWrong) return true;
        if (refresh() != screen || kind == Kind.NONE) return true;
        if (Minecraft.getInstance().hasShiftDown()) return true;
        int left = ScreenPos.get(screen, "leftPos"), top = ScreenPos.get(screen, "topPos");
        var slots = screen.getMenu().slots;
        for (int i = 0; i < Math.min(area, slots.size()); i++) {
            Slot slot = slots.get(i);
            if (mx < left + slot.x || mx >= left + slot.x + 16 || my < top + slot.y || my >= top + slot.y + 16) continue;
            boolean ok = canClick(i, button);
            if (ok && kind == Kind.STARTS) clicked.add(i);
            return ok;
        }
        return true;
    }

    static boolean canClick(int i, int button) {
        return switch (kind) {
            case NUMBERS -> !numbers.isEmpty() && numbers.getFirst() == i;
            case RUBIX -> rubixClicks.containsKey(i) && (button == 1) == (rubixClicks.get(i) < 0);
            case MELODY -> melodyNow && i == melodyButton;
            default -> marks.containsKey(i);
        };
    }

    private static AbstractContainerScreen<?> refresh() {
        if (!Settings.get().terminals) return null;
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return null;
        long frame = System.nanoTime() / 50_000_000L;
        if (screen != lastScreen || frame != lastFrame) {
            if (screen != lastScreen) {
                rubixGoal = null;
                clicked.clear();
            }
            lastScreen = screen;
            lastFrame = frame;
            marks = solve(Ui.title(screen.getTitle()), screen.getMenu().slots);
        }
        return screen;
    }

    public static boolean hides(Slot slot) {
        if (!Settings.get().terminalsOnlyNeeded || slot.container instanceof Inventory) return false;
        AbstractContainerScreen<?> screen = refresh();
        if (screen == null || area == 0) return false;
        int index = screen.getMenu().slots.indexOf(slot);
        return index >= 0 && index < area && !marks.containsKey(index);
    }

    public static void drawSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (slot.container instanceof Inventory) return;
        AbstractContainerScreen<?> screen = refresh();
        if (screen == null) return;
        Mark mark = marks.get(screen.getMenu().slots.indexOf(slot));
        if (mark == null) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, mark.color);
        if (mark.text != null) {
            var font = Minecraft.getInstance().font;
            graphics.text(font, mark.text, slot.x + 8 - font.width(mark.text) / 2, slot.y + 4, 0xFFFFFFFF, true);
        }
    }

    private static DyeColor paneColor(ItemStack stack) {
        return stack.getItem() instanceof BlockItem block && block.getBlock() instanceof StainedGlassPaneBlock pane ? pane.getColor() : null;
    }

    static Map<Integer, Mark> solve(String title, List<Slot> all) {
        Matcher starts = STARTS.matcher(title);
        Matcher select = SELECT.matcher(title);
        kind = title.equals("Correct all the panes!") ? Kind.PANES : title.equals("Change all to same color!") ? Kind.RUBIX
                : title.equals("Click in order!") ? Kind.NUMBERS : starts.matches() ? Kind.STARTS : select.matches() ? Kind.SELECT
                : title.equals("Click the button on time!") ? Kind.MELODY : Kind.NONE;
        int size = switch (kind) { case PANES, RUBIX, STARTS -> 45; case NUMBERS -> 36; case SELECT, MELODY -> 54; default -> 0; };
        area = 0;
        if (size == 0 || all.size() < size) {
            kind = Kind.NONE;
            return Map.of();
        }
        area = size - 9;
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < area; i++) items.add(all.get(i).getItem());
        Map<Integer, Mark> out = new HashMap<>();
        int good = Colors.argb("terminal") & 0x00FFFFFF | 0xB0000000;
        boolean only = Settings.get().terminalsOnlyNeeded;

        switch (kind) {
            case PANES -> {
                for (int i = 0; i < items.size(); i++) if (paneColor(items.get(i)) == DyeColor.RED) out.put(i, new Mark(good, null));
            }
            case NUMBERS -> {
                List<Integer> red = new ArrayList<>();
                for (int i = 0; i < items.size(); i++) if (paneColor(items.get(i)) == DyeColor.RED) red.add(i);
                red.sort((a, b) -> Integer.compare(items.get(a).getCount(), items.get(b).getCount()));
                numbers = red;
                int[] shades = {good, 0xB0FFAA00, 0xB0FF5555, 0x80AA5555};
                for (int k = 0; k < red.size() && k < (only ? 1 : 4); k++) {
                    out.put(red.get(k), new Mark(shades[k], String.valueOf(items.get(red.get(k)).getCount())));
                }
            }
            case RUBIX -> {
                Map<Integer, DyeColor> panes = new HashMap<>();
                for (int i = 0; i < items.size(); i++) {
                    DyeColor c = paneColor(items.get(i));
                    if (c != null && c != DyeColor.BLACK) panes.put(i, c);
                }
                if (panes.isEmpty()) return out;
                // Odin picks the colour once, when the last pane has loaded, and keeps it
                if (rubixGoal == null && panes.size() >= 9) {
                    int bestTotal = Integer.MAX_VALUE;
                    for (DyeColor goal : RUBIX) {
                        int total = 0;
                        for (int clicks : rubixClicks(goal, panes).values()) total += Math.abs(clicks);
                        if (total < bestTotal) { bestTotal = total; rubixGoal = goal; }
                    }
                }
                rubixClicks = rubixGoal == null ? Map.of() : rubixClicks(rubixGoal, panes);
                rubixClicks.forEach((slot, n) -> out.put(slot, new Mark(n == 1 ? good : n == 2 ? 0xB000AA00 : n == -1 ? 0xB05555FF : 0xB00000AA, String.valueOf(n))));
            }
            case MELODY -> {
                // The magenta pane in the top row marks the column; a lime pane runs along; the lit lime clay is the button
                int magenta = -1, green = -1;
                melodyButton = -1;
                for (int i = 0; i < items.size(); i++) {
                    if (magenta < 0 && paneColor(items.get(i)) == DyeColor.MAGENTA) magenta = i;
                    if (paneColor(items.get(i)) == DyeColor.LIME) green = i;
                    if (items.get(i).is(Items.DYED_TERRACOTTA.lime())) melodyButton = i;
                }
                melodyNow = magenta >= 0 && green >= 0 && green % 9 == magenta % 9;
                if (magenta >= 0) out.put(magenta, new Mark(0xB0FF55FF, null));
                if (!only && magenta >= 0 && magenta + 36 < area) out.put(magenta + 36, new Mark(0xB0FF55FF, null));
                if (!only && green >= 0) out.put(green, new Mark(0xB0FFFFFF, null));
                if (melodyButton >= 0) out.put(melodyButton, new Mark(melodyNow ? good : 0xB0555555, melodyNow ? "NOW" : null));
            }
            default -> {
                String letter = starts.matches() ? starts.group(1).toLowerCase(Locale.ROOT) : null;
                for (int i = 0; i < items.size(); i++) {
                    ItemStack stack = items.get(i);
                    if (stack.isEmpty() || paneColor(stack) == DyeColor.BLACK) continue;
                    String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
                    boolean match;
                    if (letter != null) {
                        boolean alwaysShines = stack.getItem().components().has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE) || stack.is(Items.GOLDEN_APPLE);
                        match = name.startsWith(letter) && !clicked.contains(i) && (!stack.hasFoil() || alwaysShines);
                    } else {
                        match = !stack.hasFoil() && selectMatches(select.group(1), name);
                    }
                    if (match) out.put(i, new Mark(good, null));
                }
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

    static Kind kindForTest() { return kind; }
}
