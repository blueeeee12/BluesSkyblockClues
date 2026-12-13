// Behaviour adapted from Skyblocker's slot locking and item protection (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package blueminingclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public class ItemLocking {
    static KeyMapping lockSlot;
    static KeyMapping protectItem;
    private static int lastMouseX;
    private static int lastMouseY;

    public static void init(KeyMapping.Category category) {
        lockSlot = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("Lock slot", InputConstants.KEY_H, category));
        protectItem = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("Protect item", InputConstants.KEY_V, category));

        // Outside of menus
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            var player = client.player;
            if (player == null || client.gui.screen() != null) return;

            int selected = player.getInventory().getSelectedSlot();
            while (lockSlot.consumeClick()) {
                if (Hotkeys.enabled(Hotkeys.LOCK)) toggleSlot(selected);
            }
            while (protectItem.consumeClick()) {
                if (Hotkeys.enabled(Hotkeys.PROTECT)) toggleItem(player.getMainHandItem());
            }
            if (!Settings.get().locking) return;

            boolean locked = Settings.get().lockedSlots.contains(selected);
            if (locked || isProtected(player.getMainHandItem())) {
                while (client.options.keyDrop.consumeClick()) warn();
            }
            if (locked) {
                while (client.options.keySwapOffhand.consumeClick()) warn();
            }
        });

        // Inside menus
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> menu)) return;

            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> {
                lastMouseX = mouseX;
                lastMouseY = mouseY;
            });

            // Dragging an item out drops it when the mouse is released
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
                if (Settings.get().locking && wouldDrop(menu, event.x(), event.y())) return block();
                return true;
            });

            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> allowKey(menu, event));

            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (!Settings.get().locking) return true;
                Slot slot = slotAt(menu, event.x(), event.y());

                if (slot != null) {
                    if (isLocked(slot)) return block();
                    // Stops selling, salvaging or trading protected items
                    if (!isSafe(menu) && isProtected(slot.getItem())) return block();
                } else if (wouldDrop(menu, event.x(), event.y())) {
                    return block();
                }
                return true;
            });
        });
    }

    // Called for each slot as it's drawn
    public static void drawSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (!Settings.get().locking) return;
        // Red lock = locked slot, gold lock = protected item
        int color = isLocked(slot) ? Colors.argb("lock")
                : isProtected(slot.getItem()) ? Colors.argb("protect") : 0;
        if (color != 0) drawLock(graphics, slot.x, slot.y, color);
    }

    private static void drawLock(GuiGraphicsExtractor g, int x, int y, int color) {
        // Shackle
        g.fill(x + 1, y, x + 6, y + 1, color);
        g.fill(x + 1, y + 1, x + 2, y + 3, color);
        g.fill(x + 5, y + 1, x + 6, y + 3, color);
        // Body and keyhole
        g.fill(x, y + 3, x + 7, y + 8, color);
        g.fill(x + 3, y + 4, x + 4, y + 7, 0xFF202020);
    }

    // Holding a protected item outside the window
    private static boolean wouldDrop(AbstractContainerScreen<?> menu, double x, double y) {
        if (!isProtected(menu.getMenu().getCarried())) return false;
        int left = ScreenPos.get(menu, "leftPos");
        int top = ScreenPos.get(menu, "topPos");
        return x < left || y < top
                || x >= left + ScreenPos.get(menu, "imageWidth")
                || y >= top + ScreenPos.get(menu, "imageHeight");
    }

    private static boolean allowKey(AbstractContainerScreen<?> menu, KeyEvent event) {
        Minecraft mc = Minecraft.getInstance();
        Slot slot = slotAt(menu, lastMouseX, lastMouseY);

        if (lockSlot.matches(event) && Hotkeys.enabled(Hotkeys.LOCK)) {
            if (slot != null && slot.container instanceof Inventory) toggleSlot(slot.getContainerSlot());
            return false;
        }
        if (protectItem.matches(event) && Hotkeys.enabled(Hotkeys.PROTECT)) {
            if (slot != null) toggleItem(slot.getItem());
            return false;
        }
        // A set's key in the wardrobe menus is handled there, not as a hotbar swap
        if (!Settings.get().locking || GearKeys.setFor(menu, event.key()) >= 0) return true;

        boolean drop = mc.options.keyDrop.matches(event);
        boolean swap = mc.options.keySwapOffhand.matches(event);
        for (int i = 0; i < 9; i++) {
            if (!mc.options.keyHotbarSlots[i].matches(event)) continue;
            swap = true;
            if (Settings.get().lockedSlots.contains(i)) return block();
            if (!isSafe(menu) && isProtected(mc.player.getInventory().getItem(i))) return block();
        }
        if ((drop || swap) && slot != null) {
            if (isLocked(slot)) return block();
            if (isProtected(slot.getItem()) && (drop || !isSafe(menu))) return block();
        }
        return true;
    }

    // Your own inventory and storage, where moving a protected item is fine
    private static boolean isSafe(AbstractContainerScreen<?> menu) {
        if (menu instanceof InventoryScreen) return true;
        String title = menu.getTitle().getString();
        return title.startsWith("Storage") || title.startsWith("Ender Chest") || title.contains("Backpack");
    }

    private static boolean isLocked(Slot slot) {
        return slot.container instanceof Inventory
                && Settings.get().lockedSlots.contains(slot.getContainerSlot());
    }

    static Slot slotUnderMouse(AbstractContainerScreen<?> menu) {
        var mc = Minecraft.getInstance();
        double x = mc.mouseHandler.getScaledXPos(mc.getWindow());
        double y = mc.mouseHandler.getScaledYPos(mc.getWindow());
        return slotAt(menu, x, y);
    }

    private static Slot slotAt(AbstractContainerScreen<?> menu, double mouseX, double mouseY) {
        int left = ScreenPos.get(menu, "leftPos");
        int top = ScreenPos.get(menu, "topPos");
        for (Slot slot : menu.getMenu().slots) {
            int x = left + slot.x;
            int y = top + slot.y;
            if (mouseX >= x - 1 && mouseX < x + 17 && mouseY >= y - 1 && mouseY < y + 17) return slot;
        }
        return null;
    }

    // Every non-stackable SkyBlock item has its own ID
    private static String uuid(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr("uuid", "");
    }

    private static boolean isProtected(ItemStack stack) {
        String id = uuid(stack);
        return !id.isEmpty() && Settings.get().protectedItems.contains(id);
    }

    private static void toggleSlot(int slot) {
        var slots = Settings.get().lockedSlots;
        boolean locked = !slots.remove(slot) && slots.add(slot);
        Settings.save();
        say(locked ? "Slot locked" : "Slot unlocked");
    }

    private static void toggleItem(ItemStack stack) {
        String id = uuid(stack);
        if (id.isEmpty()) {
            say("This item can't be protected");
            return;
        }
        var items = Settings.get().protectedItems;
        boolean added = !items.remove(id) && items.add(id);
        Settings.save();
        say(added ? "Item protected" : "Protection removed");
    }

    private static boolean block() {
        warn();
        return false;
    }

    private static void warn() {
        say("That's locked");
    }

    private static void say(String text) {
        Minecraft.getInstance().player.sendSystemMessage(
                Component.literal("[blueminingclues] " + text).withStyle(ChatFormatting.YELLOW));
    }
}
