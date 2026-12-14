package blueminingclues.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

// Counts what you gain and lose, whatever the item is
public class ItemTracker {
    private static final Pattern SACK_CHANGE = Pattern.compile("([+-])([\\d,]+) (.+) \\(.+\\)");
    // The last hotbar slot holds the SkyBlock menu, or your quiver while you hold a bow
    private static final int MENU_SLOT = 8;

    // The difference since you started, by item name
    static final Map<String, Long> counts = new HashMap<>();
    private static Map<String, Long> baseline;
    private static Map<String, Long> beforeMenu;
    private static Object level;
    private static int settle;
    private static int ticks;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) onChat(message);
        });
        ClientReceiveMessageEvents.GAME_CANCELED.register((message, overlay) -> {
            if (!overlay) onChat(message);
        });
        ClientTickEvents.END_CLIENT_TICK.register(ItemTracker::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("blueminingclues", "items"), (graphics, delta) -> {
            if (Settings.get().itemTracker && !Hud.editing() && Minecraft.getInstance().player != null
                    && !Stats.area().isEmpty()) {
                Hud.draw(graphics, "items", lines());
            }
        });
    }

    public static void reset() {
        counts.clear();
        baseline = null;
        beforeMenu = null;
    }

    static void onChat(Component message) {
        if (!Settings.get().itemTracker) return;
        if (ChatFormatting.stripFormatting(message.getString()).startsWith("[Sacks]")) {
            readSacks(message, new HashSet<>());
        }
    }

    // Sack messages list what came and went in their hover text
    private static void readSacks(Component part, Set<String> seen) {
        if (part.getStyle().getHoverEvent() instanceof HoverEvent.ShowText(Component hover)) {
            String text = ChatFormatting.stripFormatting(hover.getString());
            if ((text.startsWith("Added items") || text.startsWith("Removed items")) && seen.add(text)) {
                Matcher m = SACK_CHANGE.matcher(text);
                while (m.find()) {
                    long amount = Long.parseLong(m.group(2).replace(",", ""));
                    change(clean(m.group(3)), m.group(1).equals("-") ? -amount : amount);
                }
            }
        }
        for (Component child : part.getSiblings()) readSacks(child, seen);
    }

    // Something that goes and comes back cancels out
    static void change(String name, long amount) {
        counts.merge(name, amount, Long::sum);
        counts.remove(name, 0L);
    }

    // Removes colors and the little icon in front of some item names
    private static String clean(String name) {
        return ChatFormatting.stripFormatting(name).replaceFirst("^[^A-Za-z]+", "").strip();
    }

    private static Map<String, Long> scan(Minecraft client) {
        Map<String, Long> found = new HashMap<>();
        var inventory = client.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (i == MENU_SLOT || stack.isEmpty()) continue;
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data != null && data.copyTag().getStringOr("id", "").equals("SKYBLOCK_MENU")) continue;
            found.merge(clean(stack.getHoverName().getString()), (long) stack.getCount(), Long::sum);
        }
        return found;
    }

    private static void compare(Map<String, Long> before, Map<String, Long> now) {
        Set<String> names = new HashSet<>(now.keySet());
        names.addAll(before.keySet());
        for (String name : names) {
            long difference = now.getOrDefault(name, 0L) - before.getOrDefault(name, 0L);
            if (difference != 0) change(name, difference);
        }
    }

    private static void tick(Minecraft client) {
        ticks++;
        Settings s = Settings.get();
        if (!s.itemTracker || client.player == null) {
            baseline = null;
            beforeMenu = null;
            return;
        }
        // Changing servers refills your inventory
        if (client.level != level) {
            level = client.level;
            baseline = null;
            beforeMenu = null;
            settle = 60;
        }
        var screen = client.gui.screen();
        if (screen instanceof AbstractContainerScreen<?> && !(screen instanceof InventoryScreen)) {
            if (beforeMenu == null) beforeMenu = baseline;
            baseline = null;
            settle = 10;
        } else if (settle > 0) {
            settle--;
        } else if (ticks % 5 == 0) {
            Map<String, Long> now = scan(client);
            if (baseline != null) compare(baseline, now);
            // Shops and storage look the same from here, so menus only count if you ask
            else if (beforeMenu != null && s.itemMenus) compare(beforeMenu, now);
            beforeMenu = null;
            baseline = now;
        }
    }

    static List<String> lines() {
        long gained = 0;
        long lost = 0;
        for (long amount : counts.values()) {
            if (amount > 0) gained += amount;
            else lost -= amount;
        }
        List<String> lines = new ArrayList<>();
        lines.add(String.format("Items  §a+%,d  §c-%,d", gained, lost));
        var sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(Comparator.comparingLong((Map.Entry<String, Long> e) -> -Math.abs(e.getValue()))
                .thenComparing(Map.Entry::getKey));
        int shown = Math.min(sorted.size(), Settings.get().itemLines);
        for (var entry : sorted.subList(0, shown)) {
            String color = entry.getValue() > 0 ? "§a+" : "§c";
            lines.add(color + String.format("%,d", entry.getValue()) + "§r " + entry.getKey());
        }
        if (shown < sorted.size()) lines.add("+" + (sorted.size() - shown) + " more");
        return lines;
    }
}
