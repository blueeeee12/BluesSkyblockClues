package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Try on any SkyBlock armor, skin, armor material, trim, dye and glint on a copy of yourself, rename your held item,
// and wear it all on your own character. Only your screen shows any of it
public class ArmorScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable left, Runnable right) {}

    private static final String[] NAMES = {"Helmet or skin", "Chestplate", "Leggings", "Boots", "Held item"};
    private static final int ROW = 36;
    private static final int CELL = 18;
    private static final int SV_W = 120;
    private static final int SV_H = 64;

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private EditBox search;
    private EditBox hex;
    private EditBox name;
    private RemotePlayer model;
    private int picking = -1;
    private int coloring = -1;
    // The color being picked, as hue, saturation, brightness
    private float hue;
    private float sat = 1;
    private float val = 1;
    private int dragging;
    private int scroll;
    private String shownFor;
    private List<Recipes.Item> shown = List.of();
    private List<String> patterns = List.of();
    private List<String> trimColors = List.of();
    private List<Component> tip;
    private int mouseX;
    private int mouseY;

    public ArmorScreen(Screen parent) {
        super(Component.literal("Armor customizer"));
        this.parent = parent;
    }

    private int pw() { return Math.min(430, width - 16); }
    private int ph() { return Math.min(262, height - 8); }
    private int left() { return (width - pw()) / 2; }
    private int top() { return (height - ph()) / 2; }
    private int listX() { return left() + 124; }
    private int listW() { return pw() - 124 - 8; }

    @Override
    protected void init() {
        Recipes.ensure();
        if (minecraft.level != null && minecraft.player != null && model == null) {
            model = new RemotePlayer(minecraft.level, minecraft.player.getGameProfile());
            // Never added to the world, but drawing it still asks for an id
            model.setId(-1_000_001);
            model.setSilent(true);
        }
        patterns = Outfit.choices(Registries.TRIM_PATTERN);
        trimColors = Outfit.choices(Registries.TRIM_MATERIAL);
        Settings s = Settings.get();
        int rx = listX();

        String query = search == null ? "" : search.getValue();
        search = new EditBox(font, rx + 7, top() + 36, listW() - 72, 12, Component.literal("Search"));
        search.setBordered(false);
        search.setHint(Component.literal("Search..."));
        search.setValue(query);
        search.setResponder(text -> scroll = 0);
        search.visible = picking >= 0;
        addRenderableWidget(search);

        hex = new EditBox(font, rx + 4 + SV_W + 10 + 25, top() + 54, 52, 12, Component.literal("Hex"));
        hex.setBordered(false);
        hex.setMaxLength(7);
        hex.setHint(Component.literal("#hex"));
        hex.setValue(coloring >= 0 && s.outfitDyes[coloring] != null ? String.format("#%06X", s.outfitDyes[coloring]) : "");
        hex.setResponder(text -> {
            Integer rgb = parse(text);
            if (rgb != null && coloring >= 0) {
                setHsv(rgb);
                dye(rgb, false);
            }
        });
        hex.visible = coloring >= 0;
        addRenderableWidget(hex);

        name = new EditBox(font, rx + 7, top() + 32 + 4 * ROW + 22, listW() - 146, 12, Component.literal("Name"));
        name.setBordered(false);
        name.setMaxLength(60);
        name.setHint(Component.literal("Rename your held item (&6 colors)"));
        name.setValue(s.heldName);
        name.setResponder(text -> {
            Settings.get().heldName = text;
            Outfit.changed();
            dress();
        });
        name.visible = picking < 0 && coloring < 0;
        addRenderableWidget(name);
        dress();
    }

    private static Integer parse(String text) {
        String digits = text.strip().replace("#", "");
        if (!digits.matches("[0-9a-fA-F]{6}")) return null;
        return Integer.parseInt(digits, 16);
    }

    private void setHsv(int rgb) {
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        val = max;
        sat = max == 0 ? 0 : (max - min) / max;
        if (max == min) return;
        float h;
        if (max == r) h = (g - b) / (max - min);
        else if (max == g) h = 2 + (b - r) / (max - min);
        else h = 4 + (r - g) / (max - min);
        hue = ((h / 6) % 1 + 1) % 1;
    }

    private void dye(Integer rgb, boolean updateBox) {
        if (coloring < 0) return;
        Settings.get().outfitDyes[coloring] = rgb;
        Outfit.changed();
        dress();
        if (updateBox && rgb != null) hex.setValue(String.format("#%06X", rgb));
    }

    // The copy of you in the preview wears the outfit, and whatever you're holding with your changes
    private void dress() {
        if (model == null) return;
        for (int i = 0; i < 4; i++) model.setItemSlot(Outfit.SLOTS[i], Outfit.stack(i));
        ItemStack hand = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getMainHandItem();
        ItemStack held = Outfit.heldChanged() ? Outfit.held(hand) : hand;
        if (held.isEmpty() && Settings.get().outfitItems[4] != null) held = Outfit.stack(4);
        model.setItemSlot(EquipmentSlot.MAINHAND, held);
    }

    private List<Recipes.Item> choices() {
        String query = search.getValue().strip().toLowerCase();
        String key = picking + "|" + query + "|" + System.identityHashCode(Recipes.items());
        if (key.equals(shownFor)) return shown;
        shownFor = key;
        EquipmentSlot slot = Outfit.SLOTS[picking];
        List<Recipes.Item> out = new ArrayList<>();
        for (Recipes.Item item : Recipes.items().values()) {
            if (!item.thing() || !query.isEmpty() && !item.lower().contains(query)) continue;
            if (slot != EquipmentSlot.MAINHAND) {
                ItemStack stack = Icons.of(item);
                var equippable = stack.get(DataComponents.EQUIPPABLE);
                boolean fits = equippable != null && equippable.slot() == slot
                        || slot == EquipmentSlot.HEAD && stack.is(Items.PLAYER_HEAD);
                if (!fits) continue;
            }
            out.add(item);
        }
        out.sort(java.util.Comparator.comparing(i -> i.name().toLowerCase()));
        shown = out;
        return out;
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int style, Runnable left, Runnable right) {
        Ui.button(g, x, y, w, h, label, style, mouseX, mouseY);
        areas.add(new Area(x, y, w, h, left, right));
    }

    private void mode(int newPicking, int newColoring) {
        picking = newPicking;
        coloring = newColoring;
        scroll = 0;
        if (coloring >= 0) {
            Integer rgb = Settings.get().outfitDyes[coloring];
            setHsv(rgb == null ? 0xA06540 : rgb);
        }
        rebuildWidgets();
    }

    private static String cycle(List<String> list, String current, int by) {
        // "" is none, then every choice
        int at = current == null || current.isEmpty() ? -1 : list.indexOf(current);
        int next = Math.floorMod(at + 1 + by, list.size() + 1) - 1;
        return next < 0 ? "" : list.get(next);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        areas.clear();
        tip = null;
        int x = left();
        int y = top();
        int w = pw();
        int h = ph();
        Ui.panel(g, x, y, w, h, "Armor customizer");
        button(g, x + w - 22, y + 6, 16, 14, "x", Ui.PLAIN, this::onClose, null);

        Ui.card(g, x + 8, y + 32, 108, h - 64, false);
        if (model != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(g, x + 10, y + 36, x + 114, y + h - 36, 52, 0.0625f,
                    mouseX, mouseY, model);
        } else {
            g.centeredText(font, "Join a world", x + 62, y + h / 2, 0xFFAAAAAA);
        }
        Settings s = Settings.get();
        button(g, x + 8, y + h - 28, 108, 16, s.wearOutfit ? "Wearing it: ON" : "Wear it on me: OFF",
                s.wearOutfit ? Ui.ON : Ui.PLAIN, () -> {
                    s.wearOutfit = !s.wearOutfit;
                    Outfit.changed();
                }, null);

        if (picking >= 0) drawPicker(g, x, y, w, h);
        else if (coloring >= 0) drawColor(g, x, y);
        else drawSlots(g, x, y, h);
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (tip != null) g.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
    }

    private void drawSlots(GuiGraphicsExtractor g, int x, int y, int h) {
        Settings s = Settings.get();
        int rx = listX();
        int rw = listW();
        for (int i = 0; i < 5; i++) {
            int slot = i;
            int ry = y + 32 + i * ROW;
            Ui.card(g, rx, ry, rw, ROW - 3, false);
            ItemStack stack = i < 4 ? Outfit.stack(i) : Outfit.stack(4);
            if (!stack.isEmpty()) g.item(stack, rx + 4, ry + 4);
            g.text(font, NAMES[i], rx + 24, ry + 3, 0xFF8A8A8A, false);
            Recipes.Item item = s.outfitItems[i] == null ? null : Recipes.lookup(s.outfitItems[i]);
            String label = i < 4 && Outfit.vanilla(s.outfitMaterials[i], i) != null
                    ? Outfit.MATERIALS[s.outfitMaterials[i]] + " armor" : item == null ? (i == 4 ? "What you're holding" : "Nothing") : item.name();
            g.text(font, font.plainSubstrByWidth(label, rw - 70), rx + 24, ry + 12, 0xFFFFFFFF, true);
            button(g, rx + rw - 38, ry + 4, 16, 13, "+", Ui.PLAIN, () -> mode(slot, -1), null);
            button(g, rx + rw - 19, ry + 4, 15, 13, "x", Ui.DANGER, () -> {
                s.outfitItems[slot] = null;
                s.outfitDyes[slot] = null;
                s.outfitGlint[slot] = 0;
                s.outfitMaterials[slot] = 0;
                s.outfitTrims[slot] = null;
                s.outfitTrimColors[slot] = null;
                if (slot == 4) {
                    s.heldName = "";
                    name.setValue("");
                }
                Outfit.changed();
                dress();
            }, null);

            int by = ry + 21;
            int bx = rx + 4;
            if (i < 4) {
                bx = cycler(g, bx, by, 66, Outfit.MATERIALS[s.outfitMaterials[i]], by2 -> {
                    s.outfitMaterials[slot] = Math.floorMod(s.outfitMaterials[slot] + by2, Outfit.MATERIALS.length);
                    Outfit.changed();
                    dress();
                }, "Armor type: turns it into this kind of armor");
                bx = cycler(g, bx, by, 58, "Trim: " + Outfit.nameOf(s.outfitTrims[i]), by2 -> {
                    s.outfitTrims[slot] = cycle(patterns, s.outfitTrims[slot], by2);
                    if (s.outfitTrimColors[slot] == null && !trimColors.isEmpty()) s.outfitTrimColors[slot] = trimColors.get(0);
                    Outfit.changed();
                    dress();
                }, "Trim pattern (right click goes back)");
                bx = cycler(g, bx, by, 52, Outfit.nameOf(s.outfitTrimColors[i]), by2 -> {
                    String next = cycle(trimColors, s.outfitTrimColors[slot], by2);
                    s.outfitTrimColors[slot] = next.isEmpty() ? cycle(trimColors, next, by2) : next;
                    Outfit.changed();
                    dress();
                }, "Trim color");
            } else {
                Ui.field(g, bx, by - 2, rw - 140, 14, name.isFocused());
                bx += rw - 136;
            }
            // The dye swatch opens the color picker
            Integer dye = s.outfitDyes[i];
            Ui.box(g, bx, by, 18, 11, dye == null ? 0xFF404040 : 0xFF000000 | dye);
            if (dye == null) g.centeredText(font, "?", bx + 9, by + 2, 0xFFAAAAAA);
            areas.add(new Area(bx, by, 18, 11, () -> mode(-1, slot), null));
            if (Ui.over(mouseX, mouseY, bx, by, 18, 11)) tip = List.of(Component.literal("Dye color (works on leather)"));
            bx += 21;
            button(g, bx, by, 64, 11, Outfit.GLINTS[s.outfitGlint[i]], s.outfitGlint[i] == 1 ? Ui.ON : Ui.PLAIN, () -> {
                s.outfitGlint[slot] = (s.outfitGlint[slot] + 1) % 3;
                Outfit.changed();
                dress();
            }, null);
        }
        g.text(font, "Click to change, right click to go back. Only you see it.", rx, y + 32 + 5 * ROW + 2, 0xFF8A8A8A, false);
    }

    private interface Step {
        void by(int amount);
    }

    private int cycler(GuiGraphicsExtractor g, int x, int y, int w, String label, Step step, String help) {
        button(g, x, y, w, 11, label, Ui.PLAIN, () -> step.by(1), () -> step.by(-1));
        if (Ui.over(mouseX, mouseY, x, y, w, 11)) tip = List.of(Component.literal(help));
        return x + w + 3;
    }

    private void drawColor(GuiGraphicsExtractor g, int x, int y) {
        int rx = listX() + 4;
        int ry = y + 34;
        g.text(font, "Dye for " + NAMES[coloring].toLowerCase(), rx, ry, 0xFFFFFFFF, true);
        int sx = rx;
        int sy = ry + 14;
        // Saturation across, brightness down
        for (int col = 0; col < SV_W; col++) {
            int top = Mth.hsvToRgb(hue, col / (float) (SV_W - 1), 1);
            g.fillGradient(sx + col, sy, sx + col + 1, sy + SV_H, 0xFF000000 | top, 0xFF000000);
        }
        int cx = sx + Math.round(sat * (SV_W - 1));
        int cy = sy + Math.round((1 - val) * (SV_H - 1));
        g.outline(cx - 2, cy - 2, 5, 5, 0xFFFFFFFF);
        int hy = sy + SV_H + 4;
        for (int col = 0; col < SV_W; col++) g.fill(sx + col, hy, sx + col + 1, hy + 8, 0xFF000000 | Mth.hsvToRgb(col / (float) SV_W, 1, 1));
        int hx = sx + Math.round(hue * (SV_W - 1));
        g.fill(hx - 1, hy - 1, hx + 2, hy + 9, 0xFFFFFFFF);
        areas.add(new Area(sx, sy, SV_W, SV_H, () -> dragging = 1, null));
        areas.add(new Area(sx, hy, SV_W, 8, () -> dragging = 2, null));

        int px = sx + SV_W + 10;
        int rgb = Mth.hsvToRgb(hue, sat, val) & 0xFFFFFF;
        Ui.box(g, px, sy, 20, 20, 0xFF000000 | rgb);
        Ui.field(g, px + 22, sy + 3, 58, 14, hex.isFocused());
        // A few common dye colors
        int[] presets = {0x000000, 0xFFFFFF, 0xB02E26, 0xF9801D, 0xFED83D, 0x80C71F, 0x3AB3DA, 0x3C44AA, 0x8932B8, 0xF38BAA, 0x835432, 0x9D9D97};
        for (int i = 0; i < presets.length; i++) {
            int color = presets[i];
            int bx = px + i % 6 * 13;
            int by = sy + 26 + i / 6 * 13;
            Ui.box(g, bx, by, 11, 11, 0xFF000000 | color);
            areas.add(new Area(bx, by, 11, 11, () -> {
                setHsv(color);
                dye(color, true);
            }, null));
        }
        int by = hy + 16;
        button(g, sx, by, 60, 16, "No dye", Ui.PLAIN, () -> {
            dye(null, false);
            hex.setValue("");
        }, null);
        button(g, sx + 64, by, 60, 16, "Done", Ui.ON, () -> mode(-1, -1), null);
    }

    private void pickColor(double mx, double my) {
        int sx = listX() + 4;
        int sy = top() + 48;
        if (dragging == 1) {
            sat = (float) Math.clamp((mx - sx) / (SV_W - 1), 0, 1);
            val = 1 - (float) Math.clamp((my - sy) / (SV_H - 1), 0, 1);
        } else if (dragging == 2) {
            hue = (float) Math.clamp((mx - sx) / SV_W, 0, 0.999);
        } else {
            return;
        }
        dye(Mth.hsvToRgb(hue, sat, val) & 0xFFFFFF, true);
    }

    private void drawPicker(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int rx = listX();
        int rw = listW();
        Ui.field(g, rx + 4, y + 32, rw - 66, 16, search.isFocused());
        button(g, rx + rw - 58, y + 33, 56, 14, "Back", Ui.PLAIN, () -> mode(-1, -1), null);
        g.text(font, NAMES[picking] + (picking == 4 ? ": pick a look for your held item" : ""), rx + 4, y + 52, 0xFF8A8A8A, false);
        if (Recipes.items().isEmpty()) {
            g.text(font, Recipes.status().isEmpty() ? "Loading items..." : Recipes.status(), rx + 4, y + 66, 0xFFAAAAAA, false);
            return;
        }
        List<Recipes.Item> items = choices();
        int cols = rw / CELL;
        int rows = (h - 72) / CELL;
        int total = (items.size() + cols - 1) / cols;
        scroll = Math.clamp(scroll, 0, Math.max(0, total - rows));
        for (int i = 0; i < rows * cols; i++) {
            int index = scroll * cols + i;
            if (index >= items.size()) break;
            Recipes.Item item = items.get(index);
            int ix = rx + i % cols * CELL;
            int iy = y + 64 + i / cols * CELL;
            boolean over = Ui.over(mouseX, mouseY, ix, iy, CELL, CELL);
            if (over) g.fill(ix, iy, ix + CELL, iy + CELL, 0x40FFFFFF);
            g.item(Icons.of(item), ix + 1, iy + 1);
            int slot = picking;
            areas.add(new Area(ix, iy, CELL, CELL, () -> {
                Settings.get().outfitItems[slot] = item.id();
                if (slot < 4) Settings.get().outfitMaterials[slot] = 0;
                Outfit.changed();
                dress();
                mode(-1, -1);
            }, null));
            if (over) tip = List.of(Component.literal(item.name()), Component.literal("Click to try it on").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (items.isEmpty()) g.text(font, "Nothing matches.", rx + 4, y + 66, 0xFFAAAAAA, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0 || event.button() == 1) {
            for (int i = areas.size() - 1; i >= 0; i--) {
                Area a = areas.get(i);
                if (Ui.over(event.x(), event.y(), a.x(), a.y(), a.w(), a.h())) {
                    Runnable run = event.button() == 0 ? a.left() : a.right();
                    if (run == null) continue;
                    run.run();
                    if (dragging != 0) pickColor(event.x(), event.y());
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (dragging != 0) {
            pickColor(event.x(), event.y());
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = 0;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (picking >= 0) scroll -= (int) Math.signum(scrollY) * 2;
        return true;
    }

    @Override
    public void onClose() {
        if (picking >= 0 || coloring >= 0) {
            mode(-1, -1);
            return;
        }
        Settings.save();
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
