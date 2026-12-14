// Menu formats adapted from SkyHanni (LGPL-2.1)
// https://github.com/hannibal002/SkyHanni
package blueminingclues.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

// Saves your Heart of the Mountain setup on your computer and shows what to click to get it back.
// It never clicks anything for you
public class Hotm {
    public static class Perk {
        int level;
        boolean on;
        boolean ability;
    }

    public static class Preset {
        String name;
        Map<String, Perk> perks = new LinkedHashMap<>();
        // Only a preset that saw every tier can say a perk should be off
        boolean complete;
    }

    static final int TIERS = 10;
    private static final Pattern LEVEL = Pattern.compile("^Level (\\d+).*");
    private static final Pattern TIER = Pattern.compile("^Tier (\\d+)$");

    // What has been on screen since the menu was opened. It scrolls, so this builds up
    static final Map<String, Perk> seen = new LinkedHashMap<>();
    static final TreeSet<Integer> tiers = new TreeSet<>();
    static int selected = -1;
    private static int closedFor = 100;

    private record Button(int x, int y, int w, Runnable click) {}

    private static final List<Button> buttons = new ArrayList<>();

    static boolean isHotm(net.minecraft.client.gui.screens.Screen screen) {
        return screen instanceof AbstractContainerScreen<?>
                && ChatFormatting.stripFormatting(screen.getTitle().getString()).equals("Heart of the Mountain");
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!(client.gui.screen() instanceof AbstractContainerScreen<?> menu) || !isHotm(menu)) {
                closedFor++;
                return;
            }
            // Reopened after a while, so forget what was read before
            if (closedFor > 30) {
                seen.clear();
                tiers.clear();
            }
            closedFor = 0;
            for (Slot slot : menu.getMenu().slots) {
                if (slot.container instanceof Inventory || !slot.hasItem()) continue;
                String name = name(slot.getItem());
                List<String> lore = lore(slot.getItem());
                read(name, lore);
                // Perk items list costs, only this one lists what you hold
                if (name.equals("Heart of the Mountain")) lore.forEach(Powder::readMenu);
            }
            // The powder goal needs these after the menu is closed
            Settings s = Settings.get();
            boolean changed = false;
            for (var entry : seen.entrySet()) {
                Integer before = s.hotmLevels.put(entry.getKey(), entry.getValue().level);
                if (before == null || before != entry.getValue().level) changed = true;
            }
            if (changed) Settings.save();
        });

        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> menu)) return;
            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> {
                buttons.clear();
                if (Settings.get().hotmPresets && isHotm(menu)) panel(graphics, menu);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (!Settings.get().hotmPresets || !isHotm(menu) || event.button() != 0) return true;
                for (Button b : buttons) {
                    if (event.x() >= b.x() && event.x() < b.x() + b.w() && event.y() >= b.y() && event.y() < b.y() + 13) {
                        b.click().run();
                        return false;
                    }
                }
                return true;
            });
        });
    }

    private static String name(ItemStack stack) {
        return ChatFormatting.stripFormatting(stack.getHoverName().getString());
    }

    private static List<String> lore(ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return List.of();
        return lore.lines().stream().map(line -> ChatFormatting.stripFormatting(line.getString())).toList();
    }

    // Returns null for items that aren't perks you own
    static Perk parse(String name, List<String> lore) {
        if (name.equals("Heart of the Mountain") || name.equals("Reset Heart of the Mountain")
                || TIER.matcher(name).matches()) return null;
        Perk perk = new Perk();
        boolean found = false;
        for (String line : lore) {
            Matcher level = LEVEL.matcher(line);
            if (level.matches()) {
                perk.level = Integer.parseInt(level.group(1));
                found = true;
            }
            switch (line.strip()) {
                case "ENABLED" -> {
                    perk.on = true;
                    found = true;
                }
                case "DISABLED" -> found = true;
                case "SELECTED" -> {
                    perk.on = true;
                    perk.ability = true;
                    found = true;
                }
                case "Click to select!" -> {
                    perk.ability = true;
                    found = true;
                }
                default -> {}
            }
        }
        // Locked perks can show a level before you own them
        if (lore.stream().anyMatch(line -> line.startsWith("Requires ") || line.equals("Click to unlock!"))
                && !perk.on) return null;
        return found ? perk : null;
    }

    static void read(String name, List<String> lore) {
        Matcher tier = TIER.matcher(name);
        if (tier.matches()) {
            tiers.add(Integer.parseInt(tier.group(1)));
            return;
        }
        Perk perk = parse(name, lore);
        if (perk != null) seen.put(name, perk);
        else seen.remove(name);
    }

    static void save() {
        if (seen.isEmpty()) return;
        Settings s = Settings.get();
        Preset preset = new Preset();
        int number = s.hotmSaved.size() + 1;
        while (taken("Preset " + number)) number++;
        preset.name = "Preset " + number;
        preset.perks.putAll(seen);
        preset.complete = tiers.size() >= TIERS;
        s.hotmSaved.add(preset);
        selected = s.hotmSaved.size() - 1;
        Settings.save();
    }

    private static boolean taken(String name) {
        return Settings.get().hotmSaved.stream().anyMatch(p -> p.name.equals(name));
    }

    static Preset selected() {
        var saved = Settings.get().hotmSaved;
        return selected >= 0 && selected < saved.size() ? saved.get(selected) : null;
    }

    // What to do with a perk: 0 nothing, otherwise the color to shade it
    enum Advice {
        MATCH(0x6033CC55), LEVEL_UP(0x90FFCC00), TOO_HIGH(0x90FF8800), TURN_ON(0x903399FF), TURN_OFF(0x90FF3333);

        final int color;

        Advice(int color) {
            this.color = color;
        }
    }

    static Advice advice(Preset preset, String name, Perk now) {
        Perk want = preset.perks.get(name);
        if (want == null) {
            return preset.complete && now != null && now.on && !now.ability ? Advice.TURN_OFF : null;
        }
        int level = now == null ? 0 : now.level;
        boolean on = now != null && now.on;
        if (level < want.level) return Advice.LEVEL_UP;
        if (want.on && !on) return Advice.TURN_ON;
        // Picking another ability switches the old one off by itself
        if (!want.on && on && !want.ability) return Advice.TURN_OFF;
        if (level > want.level) return Advice.TOO_HIGH;
        return Advice.MATCH;
    }

    // Called for every slot as it's drawn
    public static void drawSlot(GuiGraphicsExtractor graphics, Slot slot) {
        Preset preset = selected();
        if (preset == null || !Settings.get().hotmPresets || slot.container instanceof Inventory || !slot.hasItem()
                || !isHotm(Minecraft.getInstance().gui.screen())) return;
        String name = name(slot.getItem());
        Advice advice = advice(preset, name, parse(name, lore(slot.getItem())));
        if (advice == null) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, advice.color);
        if (advice == Advice.LEVEL_UP || advice == Advice.TOO_HIGH) {
            var font = Minecraft.getInstance().font;
            String level = String.valueOf(preset.perks.get(name).level);
            graphics.text(font, level, slot.x + 16 - font.width(level), slot.y + 8, 0xFFFFFFFF, true);
        }
    }

    private static void button(GuiGraphicsExtractor graphics, int x, int y, int w, String label, boolean active,
            Runnable click) {
        var font = Minecraft.getInstance().font;
        Settings s = Settings.get();
        graphics.fill(x, y, x + w, y + 13, active ? 0xFF000000 | s.accentColor : 0xF0302F3A);
        graphics.text(font, font.plainSubstrByWidth(label, w - 6), x + 3, y + 3, 0xFF000000 | s.textColor, false);
        buttons.add(new Button(x, y, w, click));
    }

    // The list beside the menu
    static void panel(GuiGraphicsExtractor graphics, AbstractContainerScreen<?> menu) {
        var font = Minecraft.getInstance().font;
        Settings s = Settings.get();
        int w = 108;
        int x = Math.max(2, ScreenPos.get(menu, "leftPos") - w - 6);
        int y = ScreenPos.get(menu, "topPos");

        // Backing so the HUD text behind doesn't run into the list
        int height = 55 + Math.min(6, s.hotmSaved.size()) * 15 + (selected() == null ? 0 : 52);
        graphics.fill(x - 2, y - 2, x + w + 2, y + height, 0xF4000000 | s.panelColor);
        button(graphics, x, y, w, "Save this setup", false, Hotm::save);
        graphics.text(font, tiers.size() >= TIERS ? "All tiers read" : "Tiers read: " + tiers.size() + "/" + TIERS,
                x, y + 16, 0xFFFFFFFF, true);
        if (tiers.size() < TIERS) graphics.text(font, "Scroll to read all", x, y + 26, 0xFFAAAAAA, true);
        y += 38;
        for (int i = 0; i < s.hotmSaved.size() && i < 6; i++) {
            int index = i;
            button(graphics, x, y, w, s.hotmSaved.get(i).name, i == selected,
                    () -> selected = selected == index ? -1 : index);
            y += 15;
        }
        button(graphics, x, y, w, "Manage presets", false,
                () -> Minecraft.getInstance().gui.setScreen(new HotmScreen(null)));
        y += 17;
        if (selected() == null) return;
        String[] legend = {"Green: matches", "Yellow: level up", "Orange: too high", "Blue: turn on", "Red: turn off"};
        int[] colors = {0xFF55DD77, 0xFFFFCC00, 0xFFFF8800, 0xFF55AAFF, 0xFFFF5555};
        for (int i = 0; i < legend.length; i++) graphics.text(font, legend[i], x, y + i * 10, colors[i], true);
    }
}
