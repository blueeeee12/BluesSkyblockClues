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
// shown and color the slot to click next; they never click for you. Chronomatron reads the notes as they light up
// (a lit note turns into terracotta of its color) and keeps the sequence across rounds. Superpairs keeps every card
// you've turned over showing. When an add-on has given all the extra Superpairs clicks it can, you're told (the
// rounds needed are read from the "Stakes" menu, the way SkyHanni does it, LGPL-2.1)
public class ExpSolvers {
    private static final java.util.regex.Pattern ROUNDS_NEEDED = java.util.regex.Pattern.compile("(?:Chain|Series) of (\\d+):");
    private static final java.util.regex.Pattern ROUND = java.util.regex.Pattern.compile("Round: (\\d+)");
    private static int roundsNeeded = -1;
    private static boolean maxTold;
    // Chronomatron: the notes in order, by color, and the colors lit right now
    private static final List<String> notes = new ArrayList<>();
    private static final List<String> heard = new ArrayList<>();
    private static String litBefore = "";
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
            if (title.endsWith("Stakes")) client.execute(() -> readStakes(chest));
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
            notes.clear();
            heard.clear();
            litBefore = "";
            maxTold = false;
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
            if (nowShowing && !showing) heard.clear();
            if (nowShowing) {
                // A lit note: the color whose blocks have turned to terracotta. Each new light is one note
                String lit = "";
                for (int i = 0; i < 45; i++) {
                    String id = BuiltInRegistries.ITEM.getKey(slots.get(i).getItem().getItem()).getPath();
                    if (id.endsWith("_terracotta")) {
                        lit = id.substring(0, id.length() - "_terracotta".length());
                        break;
                    }
                }
                if (!lit.isEmpty() && !lit.equals(litBefore)) heard.add(lit);
                litBefore = lit;
            }
            if (!nowShowing && showing) {
                // The whole sequence is played each round, one note longer than the last
                if (heard.size() >= notes.size() + 1 || notes.isEmpty()) {
                    notes.clear();
                    notes.addAll(heard);
                } else if (!heard.isEmpty()) {
                    notes.add(heard.getLast());
                }
                clicks = 0;
                litBefore = "";
            }
            checkMax(slots, notes.size(), false);
        } else if (kind.equals("ultra")) {
            if (nowShowing) {
                if (!showing) numbers.clear();
                for (int i = 0; i < 45; i++) {
                    ItemStack s = slots.get(i).getItem();
                    if (s.isEmpty() || BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().contains("glass")) continue;
                    int n = s.getCount();
                    try {
                        n = Integer.parseInt(Hy.plain(s.getHoverName().getString()).strip());
                    } catch (NumberFormatException ignored) {
                    }
                    numbers.put(n, i);
                }
            }
            if (!nowShowing && showing) clicks = 0;
            int most = 0;
            for (int k : numbers.keySet()) most = Math.max(most, k);
            // A Hypixel quirk: Ultrasequencer needs one round fewer than it says
            checkMax(slots, most, true);
        } else {
            for (int i = 0; i < 45; i++) {
                ItemStack s = slots.get(i).getItem();
                String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
                // Face-down cards are glass; anything else is a card you've turned over, so it's remembered
                if (!s.isEmpty() && !id.contains("glass")) pairs.put(i, s.copy());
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
                if (showing || i < 0 || i >= 45) return;
                String id = BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).getPath();
                if (clicks < notes.size() && id.startsWith(notes.get(clicks) + "_")) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, green);
                else if (clicks + 1 < notes.size() && id.startsWith(notes.get(clicks + 1) + "_")) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, next);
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
                if (known == null || !slot.getItem().isEmpty() && !BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).getPath().contains("glass")) return;
                boolean matched = false;
                for (var e : pairs.entrySet()) {
                    if (e.getKey() != i && e.getValue().getHoverName().getString().equals(known.getHoverName().getString())) matched = true;
                }
                g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, matched ? green : 0x60000000);
                g.item(known, slot.x, slot.y);
            }
        }
    }

    // The "Stakes" menu: how many rounds give all the extra clicks (Metaphysical Serums lower it)
    private static void readStakes(AbstractContainerScreen<?> screen) {
        var slots = screen.getMenu().slots;
        roundsNeeded = -1;
        for (int i = 24; i >= 20 && i < slots.size(); i--) {
            var lore = slots.get(i).getItem().get(net.minecraft.core.component.DataComponents.LORE);
            if (lore == null) continue;
            List<String> lines = new ArrayList<>();
            for (var l : lore.lines()) lines.add(Hy.plain(l.getString()));
            if (lines.stream().anyMatch(l -> l.contains("Practice mode has no rewards"))) return;
            if (lines.stream().anyMatch(l -> l.contains("Enchanting level too low!") || l.contains("Not enough experience!"))) continue;
            for (String line : lines.reversed()) {
                var m = ROUNDS_NEEDED.matcher(line);
                if (m.find()) {
                    roundsNeeded = Integer.parseInt(m.group(1));
                    return;
                }
            }
        }
    }

    // Says once when the round you're on is past the rounds that give extra clicks
    private static void checkMax(List<net.minecraft.world.inventory.Slot> slots, int roundFromBoard, boolean ultra) {
        if (roundsNeeded < 0 || maxTold || !Settings.get().expSolvers) return;
        int round = roundFromBoard;
        if (slots.size() > 4) {
            var m = ROUND.matcher(Hy.plain(slots.get(4).getItem().getHoverName().getString()));
            if (m.find()) round = Integer.parseInt(m.group(1));
        }
        if (ultra) round++;
        if (round <= roundsNeeded) return;
        maxTold = true;
        Alerts.show("expmax", "MAX SUPERPAIRS CLICKS REACHED", 0x55FF55, 4000);
        var player = Minecraft.getInstance().player;
        if (player != null) player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "[BluesSkyblockClues] You've got every extra Superpairs click this add-on gives. You can stop here.")
                .withStyle(net.minecraft.ChatFormatting.GREEN));
    }

    // For tests: feed a menu's items without a screen
    static int pairsKnown() { return pairs.size(); }
}
