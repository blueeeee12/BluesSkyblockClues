// Menu layouts adapted from Skyblocker's wardrobe and loadout keybinds (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// One key press clicks one set in the wardrobe, equipment or loadouts menu, the same as clicking it
public class GearKeys {
    public static final int COUNT = 12;
    private static final Pattern TITLE = Pattern.compile("^(?:\\(\\d+/\\d+\\) )?(Armor Sets|Equipment Sets|Loadouts)$");
    // The dye under each set
    private static final int[] WARDROBE = {36, 37, 38, 39, 40, 41, 42, 43, 44};
    private static final int[] LOADOUTS = {14, 15, 16, 23, 24, 25, 32, 33, 34, 41, 42, 43};
    private static long pressedAt;
    private static int pressed = -1;

    public static String name(int set) {
        return "Gear menus: set " + (set + 1);
    }

    static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> menu) || slots(menu) == null) return;
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> !press(menu, event.key()));
        });
    }

    // The slot for each set in this menu, or null if it isn't one of these menus
    private static int[] slots(AbstractContainerScreen<?> menu) {
        Matcher m = TITLE.matcher(ChatFormatting.stripFormatting(menu.getTitle().getString()));
        if (!m.matches()) return null;
        return m.group(1).equals("Loadouts") ? LOADOUTS : WARDROBE;
    }

    // Which set a key picks in this menu, or -1
    static int setFor(AbstractContainerScreen<?> menu, int key) {
        Settings s = Settings.get();
        int[] slots = s.gearKeys ? slots(menu) : null;
        if (slots == null) return -1;
        for (int i = 0; i < slots.length; i++) {
            if (s.gearBinds[i] == key && Hotkeys.enabled(name(i))) return i;
        }
        return -1;
    }

    // True if the key was one of ours, so nothing else should act on it
    static boolean press(AbstractContainerScreen<?> menu, int key) {
        int set = setFor(menu, key);
        if (set < 0) return false;
        Minecraft mc = Minecraft.getInstance();
        int slot = slots(menu)[set];
        if (mc.gameMode == null || mc.player == null || slot >= menu.getMenu().slots.size()) return true;
        // Holding the key down shouldn't swap back and forth
        long now = System.currentTimeMillis();
        boolean repeat = set == pressed && now - pressedAt < 300;
        pressed = set;
        pressedAt = now;
        if (repeat || !clickable(menu, menu.getMenu().getSlot(slot).getItem())) return true;
        mc.gameMode.handleContainerInput(menu.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
        return true;
    }

    private static boolean clickable(AbstractContainerScreen<?> menu, ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (slots(menu) == LOADOUTS) {
            // Loadouts that are empty or locked
            return !stack.is(Items.DYE.gray()) && !stack.is(Items.DYE.red()) && !stack.is(Items.STAINED_GLASS_PANE.black());
        }
        // Lime is the set you're wearing, and clicking it takes it off
        if (stack.is(Items.DYE.lime())) return !Settings.get().gearKeepOn;
        return stack.is(Items.DYE.gray());
    }

    // Writes each set's key on its slot
    public static void drawSlot(GuiGraphicsExtractor graphics, Slot slot) {
        Settings s = Settings.get();
        var screen = Minecraft.getInstance().gui.screen();
        if (!s.gearKeys || !(screen instanceof AbstractContainerScreen<?> menu)) return;
        int[] slots = slots(menu);
        if (slots == null) return;
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != slot.index || s.gearBinds[i] < 0 || !Hotkeys.enabled(name(i))) continue;
            ItemStack stack = slot.getItem();
            // Label the set you're wearing too, even if its key is set to do nothing
            if (!clickable(menu, stack) && !stack.is(Items.DYE.lime())) return;
            String label = InputConstants.Type.KEYSYM.getOrCreate(s.gearBinds[i]).getDisplayName().getString();
            var font = Minecraft.getInstance().font;
            graphics.text(font, font.plainSubstrByWidth(label, 16), slot.x, slot.y + 9, 0xFFFFFFFF, true);
        }
    }
}
