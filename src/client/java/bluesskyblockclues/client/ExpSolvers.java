package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// The Experimentation Table (Chronomatron, Ultrasequencer, Superpairs) and Melody's Harp. They remember what was
// shown and color the slot to click next; they never click for you
public class ExpSolvers {
    private static Object screenSeen;
    private static long frameSeen;
    private static String kind = "";
    private static boolean showing;
    private static final List<Integer> recorded = new ArrayList<>();
    private static List<Integer> order = List.of();
    private static final Map<Integer, Integer> numbers = new HashMap<>();
    private static final Map<Integer, ItemStack> pairs = new HashMap<>();
    private static int clicks;
    private static final List<Integer> harp = new ArrayList<>();

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> chest)) return;
            String title = Ui.title(screen.getTitle());
            if (!title.startsWith("Chronomatron") && !title.startsWith("Ultrasequencer") && !title.startsWith("Superpairs")) return;
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                int top = ScreenPos.get(chest, "topPos") + 18, left = ScreenPos.get(chest, "leftPos") + 8;
                if (!showing && event.x() >= left && event.x() < left + 162 && event.y() >= top && event.y() < top + 90) clicks++;
                return true;
            });
        });
    }

    private static void refresh(AbstractContainerScreen<?> screen) {
        long frame = System.nanoTime() / 50_000_000L;
        if (screen == screenSeen && frame == frameSeen) return;
        if (screen != screenSeen) {
            recorded.clear();
            order = List.of();
            numbers.clear();
            pairs.clear();
            clicks = 0;
        }
        screenSeen = screen;
        frameSeen = frame;
        String title = Ui.title(screen.getTitle());
        kind = title.startsWith("Chronomatron") ? "chrono" : title.startsWith("Ultrasequencer") ? "ultra"
                : title.startsWith("Superpairs") ? "pairs" : title.startsWith("Harp") ? "harp" : "";
        var slots = screen.getMenu().slots;
        if (kind.isEmpty() || slots.size() < 54) return;
        if (kind.equals("harp")) {
            harp.clear();
            for (int c = 0; c < 9; c++) {
                String id = BuiltInRegistries.ITEM.getKey(slots.get(36 + c).getItem().getItem()).getPath();
                if (id.endsWith("_wool")) harp.add(45 + c);
            }
            return;
        }
        boolean nowShowing = slots.get(49).getItem().is(Items.GLOWSTONE);
        if (kind.equals("chrono")) {
            if (nowShowing && !showing) recorded.clear();
            if (nowShowing) {
                for (int i = 0; i < 45; i++) {
                    if (slots.get(i).getItem().hasFoil() && (recorded.isEmpty() || recorded.getLast() != i)) recorded.add(i);
                }
            }
            if (!nowShowing && showing) {
                order = new ArrayList<>(recorded);
                clicks = 0;
            }
        } else if (kind.equals("ultra")) {
            if (nowShowing) {
                if (!showing) numbers.clear();
                for (int i = 0; i < 45; i++) {
                    ItemStack s = slots.get(i).getItem();
                    if (!s.isEmpty() && !s.is(Items.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.BLACK))
                            && !BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().contains("glass_pane")) numbers.put(s.getCount(), i);
                }
            }
            if (!nowShowing && showing) clicks = 0;
        } else {
            for (int i = 0; i < 45; i++) {
                ItemStack s = slots.get(i).getItem();
                String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
                if (!s.isEmpty() && !id.contains("glass_pane")) pairs.put(i, s.copy());
            }
        }
        showing = nowShowing;
    }

    public static void drawSlot(GuiGraphicsExtractor g, Slot slot) {
        if (slot.container instanceof Inventory) return;
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        refresh(screen);
        if (kind.isEmpty()) return;
        Settings s = Settings.get();
        if (kind.equals("harp") ? !s.harpSolver : !s.expSolvers) return;
        int i = screen.getMenu().slots.indexOf(slot);
        int green = 0xA055FF55, next = 0x80FFAA00;
        switch (kind) {
            case "harp" -> { if (harp.contains(i)) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, green); }
            case "chrono" -> {
                if (showing) return;
                if (clicks < order.size() && order.get(clicks) == i) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, green);
                else if (clicks + 1 < order.size() && order.get(clicks + 1) == i) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, next);
            }
            case "ultra" -> {
                if (showing) return;
                Integer at = numbers.get(clicks + 1);
                if (at != null && at == i) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, green);
                for (var e : numbers.entrySet()) {
                    if (e.getValue() == i && e.getKey() > clicks) {
                        g.text(Minecraft.getInstance().font, String.valueOf(e.getKey()), slot.x + 2, slot.y + 4, 0xFFFFFFFF, true);
                    }
                }
            }
            default -> {
                ItemStack known = pairs.get(i);
                if (known == null || !slot.getItem().isEmpty() && !BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).getPath().contains("glass_pane")) return;
                boolean matched = false;
                for (var e : pairs.entrySet()) {
                    if (e.getKey() != i && e.getValue().getHoverName().getString().equals(known.getHoverName().getString())) matched = true;
                }
                g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, matched ? green : 0x60000000);
                g.item(known, slot.x, slot.y);
            }
        }
    }

    // For tests: feed a menu's items without a screen
    static int pairsKnown() { return pairs.size(); }
}
