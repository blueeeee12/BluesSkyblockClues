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

// Give the armor you're wearing and the item you're holding a custom look: another item's look, an armor type, trim,
// dye, glint and a styled name. Each look belongs to that one item, so every set keeps its own look and swapping
// sets (in the wardrobe, say) swaps the look. Only your screen shows any of it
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
    private static final String SYMBOLS = "\u2605\u272A\u269A\u2764\u2726\u2694\u2620\u273F\u2666\u27A4\u272F\u26A1\u2742\u2727\u2618\u2600\u263D\u2744\u266B\u2726\u25C6\u2B50\u2716\u2713\u2622\u2721";
    private RemotePlayer model;
    private int picking = -1;
    // True when the picker is choosing a color variant of a head skin
    private boolean variantPick;
    private int coloring = -1;
    private int renaming = -1;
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
        Settings.Look editing = coloring >= 0 ? Outfit.peek(coloring) : null;
        hex.setValue(editing != null && editing.dye != null ? String.format("#%06X", editing.dye) : "");
        hex.setResponder(text -> {
            Integer rgb = parse(text);
            if (rgb != null && coloring >= 0) {
                setHsv(rgb);
                dye(rgb, false);
            }
        });
        hex.visible = coloring >= 0;
        addRenderableWidget(hex);

        name = new EditBox(font, rx + 7, top() + 51, listW() - 14, 12, Component.literal("Name"));
        name.setBordered(false);
        name.setMaxLength(160);
        name.setHint(Component.literal("Type a name, like &6&lMy Sword"));
        Settings.Look named = renaming >= 0 ? Outfit.peek(renaming) : null;
        name.setValue(named == null || named.name == null ? "" : named.name);
        name.setResponder(text -> {
            if (renaming < 0) return;
            Outfit.edit(renaming).name = text;
            Outfit.changed();
            dress();
        });
        name.visible = renaming >= 0;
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
        Outfit.edit(coloring).dye = rgb;
        Outfit.changed();
        dress();
        if (updateBox && rgb != null) hex.setValue(String.format("#%06X", rgb));
    }

    // The copy of you in the preview wears what you're wearing now, with each item's look
    private void dress() {
        if (model == null) return;
        for (int i = 0; i < 5; i++) model.setItemSlot(Outfit.SLOTS[i], Outfit.shown(Outfit.worn(i), i));
    }

    private List<Recipes.Item> choices() {
        String query = search.getValue().strip().toLowerCase();
        String key = picking + "|" + query + "|" + System.identityHashCode(Recipes.items())
                + "|" + System.identityHashCode(Outfit.worn(picking));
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
        mode(newPicking, newColoring, -1);
    }

    void pickVariant(int slot) {
        mode(slot, -1);
        variantPick = true;
    }

    private void mode(int newPicking, int newColoring, int newRenaming) {
        variantPick = false;
        picking = newPicking;
        coloring = newColoring;
        renaming = newRenaming;
        scroll = 0;
        if (coloring >= 0) {
            Settings.Look look = Outfit.peek(coloring);
            setHsv(look == null || look.dye == null ? 0xA06540 : look.dye);
        }
        rebuildWidgets();
        if (renaming >= 0) setFocused(name);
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
        button(g, x + 8, y + h - 28, 108, 16, s.wearOutfit ? "Showing looks: ON" : "Show looks: OFF",
                s.wearOutfit ? Ui.ON : Ui.PLAIN, () -> {
                    s.wearOutfit = !s.wearOutfit;
                    Outfit.changed();
                }, null);

        if (picking >= 0) drawPicker(g, x, y, w, h);
        else if (coloring >= 0) drawColor(g, x, y);
        else if (renaming >= 0) drawName(g, x, y);
        else drawSlots(g, x, y, h);
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (tip != null) g.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
    }

    private void drawSlots(GuiGraphicsExtractor g, int x, int y, int h) {
        int rx = listX();
        int rw = listW();
        for (int i = 0; i < 5; i++) {
            int slot = i;
            int ry = y + 32 + i * ROW;
            Ui.card(g, rx, ry, rw, ROW - 3, false);
            ItemStack real = Outfit.worn(i);
            ItemStack shown = Outfit.shown(real, i);
            if (!shown.isEmpty()) g.item(shown, rx + 4, ry + 4);
            Settings.Look look = Outfit.peek(i);
            String status = real.isEmpty() ? "empty slot" : Outfit.linked(i) ? "look saved to this item" : "look for this slot";
            g.text(font, NAMES[i] + ": " + status, rx + 24, ry + 3, 0xFF8A8A8A, false);
            Component label = shown.isEmpty() ? Component.literal("Nothing") : shown.getHoverName();
            var labelLines = font.split(label, rw - 70);
            if (!labelLines.isEmpty()) g.text(font, labelLines.get(0), rx + 24, ry + 12, 0xFFFFFFFF, true);
            button(g, rx + rw - 38, ry + 4, 16, 13, "+", Ui.PLAIN, () -> mode(slot, -1), null);
            if (Ui.over(mouseX, mouseY, rx + rw - 38, ry + 4, 16, 13)) tip = List.of(Component.literal("Use another item's look"));
            button(g, rx + rw - 19, ry + 4, 15, 13, "x", Ui.DANGER, () -> {
                Outfit.clear(slot);
                dress();
            }, null);
            if (Ui.over(mouseX, mouseY, rx + rw - 19, ry + 4, 15, 13)) tip = List.of(Component.literal("Remove this look"));

            int by = ry + 21;
            int bx = rx + 4;
            int material = look == null ? 0 : look.material;
            if (i < 4) {
                bx = cycler(g, bx, by, 62, Outfit.MATERIALS[material], step -> {
                    Settings.Look l = Outfit.edit(slot);
                    l.material = Math.floorMod(l.material + step, Outfit.MATERIALS.length);
                    Outfit.changed();
                    dress();
                }, "Armor type: turns it into this kind of armor");
                bx = cycler(g, bx, by, 54, "Trim: " + Outfit.nameOf(look == null ? null : look.trim), step -> {
                    Settings.Look l = Outfit.edit(slot);
                    l.trim = cycle(patterns, l.trim, step);
                    if (l.trimColor == null && !trimColors.isEmpty()) l.trimColor = trimColors.get(0);
                    Outfit.changed();
                    dress();
                }, "Trim pattern (right click goes back)");
                bx = cycler(g, bx, by, 46, Outfit.nameOf(look == null ? null : look.trimColor), step -> {
                    Settings.Look l = Outfit.edit(slot);
                    String next = cycle(trimColors, l.trimColor, step);
                    l.trimColor = next.isEmpty() ? cycle(trimColors, next, step) : next;
                    Outfit.changed();
                    dress();
                }, "Trim color");
            }
            String family = SkinVariants.familyFor(look, real);
            if (family != null || Outfit.isHead(shown)) {
                // Head skins: the swatch opens the skin's own color variants
                var known = SkinVariants.family(family);
                Ui.box(g, bx, by, 16, 11, known == null ? 0xFF303030 : 0xFF6A4BA8);
                g.centeredText(font, known == null ? "-" : "\u25C6", bx + 8, by + 2, known == null ? 0xFF777777 : 0xFFFFFFFF);
                areas.add(new Area(bx, by, 16, 11, known == null ? null : () -> pickVariant(slot), null));
                if (Ui.over(mouseX, mouseY, bx, by, 16, 11)) {
                    var now = SkinVariants.variant(look == null ? null : look.variant);
                    tip = known == null ? List.of(Component.literal("This skin has no color variants"))
                            : List.of(Component.literal("Color: pick one of this skin's " + known.variants().size() + " colors"),
                            Component.literal(now == null ? "Now: its own color" : "Now: " + now.name()).withStyle(ChatFormatting.DARK_GRAY));
                }
            } else {
                // The dye swatch opens the color picker
                Integer dye = look == null ? null : look.dye;
                Ui.box(g, bx, by, 16, 11, dye == null ? 0xFF404040 : 0xFF000000 | dye);
                if (dye == null) g.centeredText(font, "?", bx + 8, by + 2, 0xFFAAAAAA);
                areas.add(new Area(bx, by, 16, 11, () -> mode(-1, slot), null));
                if (Ui.over(mouseX, mouseY, bx, by, 16, 11)) tip = List.of(Component.literal("Dye color (works on leather)"));
            }
            bx += 19;
            int glint = look == null ? 0 : look.glint;
            button(g, bx, by, 56, 11, Outfit.GLINTS[glint], glint == 1 ? Ui.ON : Ui.PLAIN, () -> {
                Settings.Look l = Outfit.edit(slot);
                l.glint = (l.glint + 1) % 3;
                Outfit.changed();
                dress();
            }, null);
            bx += 59;
            button(g, bx, by, Math.max(20, rx + rw - 4 - bx), 11, i == 4 ? "Rename" : "Aa", Ui.PLAIN, () -> mode(-1, -1, slot), null);
            if (Ui.over(mouseX, mouseY, bx, by, Math.max(20, rx + rw - 4 - bx), 11)) tip = List.of(Component.literal("Rename it, with colors, rainbow and symbols"));
        }
        g.text(font, "Looks stay with each item, so switching sets switches looks.", rx, y + 32 + 5 * ROW + 2, 0xFF8A8A8A, false);
    }

    // The name editor: the name with a live preview, buttons for styles and colors, and symbols
    private void drawName(GuiGraphicsExtractor g, int x, int y) {
        int rx = listX();
        int rw = listW();
        g.text(font, "Name for your " + NAMES[renaming].toLowerCase(), rx + 4, y + 34, 0xFFFFFFFF, true);
        Ui.field(g, rx + 4, y + 48, rw - 8, 16, name.isFocused());
        Ui.card(g, rx + 4, y + 68, rw - 8, 16, false);
        Component preview = name.getValue().isBlank() ? Component.literal("(the item's own name)").withStyle(ChatFormatting.DARK_GRAY)
                : NameFormat.parse(name.getValue());
        var previewLines = font.split(preview, rw - 16);
        if (!previewLines.isEmpty()) g.text(font, previewLines.get(0), rx + 8, y + 72, 0xFFFFFFFF, true);

        String[][] styles = {{"Bold", "&l"}, {"Italic", "&o"}, {"Under", "&n"}, {"Strike", "&m"}, {"Scramble", "&k"},
                {"Rainbow", "&z"}, {"Plain", "&r"}};
        int bx = rx + 4;
        int by = y + 90;
        for (String[] style : styles) {
            int bw = font.width(style[0]) + 8;
            if (bx + bw > rx + rw - 4) {
                bx = rx + 4;
                by += 15;
            }
            String code = style[1];
            button(g, bx, by, bw, 13, style[0], code.equals("&z") ? Ui.ON : Ui.PLAIN, () -> insert(code), null);
            bx += bw + 3;
        }
        by += 17;
        // The 16 Minecraft colors
        for (int i = 0; i < 16; i++) {
            char letter = "0123456789abcdef".charAt(i);
            var rgb = net.minecraft.network.chat.TextColor.fromLegacyFormat(ChatFormatting.getByCode(letter));
            int cx = rx + 4 + i * 15;
            Ui.box(g, cx, by, 13, 13, 0xFF000000 | (rgb == null ? 0xFFFFFF : rgb.getValue()));
            String code = "&" + letter;
            areas.add(new Area(cx, by, 13, 13, () -> insert(code), null));
            if (Ui.over(mouseX, mouseY, cx, by, 13, 13)) tip = List.of(Component.literal(code));
        }
        by += 17;
        // Symbols
        int per = Math.max(1, (rw - 8) / 14);
        for (int i = 0; i < SYMBOLS.length(); i++) {
            String symbol = String.valueOf(SYMBOLS.charAt(i));
            int sx = rx + 4 + i % per * 14;
            int sy = by + i / per * 14;
            boolean over = Ui.over(mouseX, mouseY, sx, sy, 13, 13);
            Ui.box(g, sx, sy, 13, 13, over ? 0x60FFFFFF : 0x30FFFFFF);
            g.centeredText(font, symbol, sx + 7, sy + 3, 0xFFFFFFFF);
            areas.add(new Area(sx, sy, 13, 13, () -> insert(symbol), null));
        }
        by += ((SYMBOLS.length() + per - 1) / per) * 14 + 4;
        for (var line : font.split(Component.literal(NameFormat.HELP), rw - 8)) {
            g.text(font, line, rx + 4, by, 0xFF8A8A8A, false);
            by += 10;
        }
        int bottom = y + ph() - 24;
        button(g, rx + 4, bottom, 70, 16, "Clear name", Ui.PLAIN, () -> name.setValue(""), null);
        button(g, rx + 78, bottom, 60, 16, "Done", Ui.ON, () -> mode(-1, -1, -1), null);
    }

    private void insert(String text) {
        name.insertText(text);
        setFocused(name);
        name.setFocused(true);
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
        if (variantPick) {
            drawVariants(g, rx, rw, y, h);
            return;
        }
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
                Settings.Look l = Outfit.edit(slot);
                l.item = item.id();
                l.material = 0;
                Outfit.changed();
                dress();
                mode(-1, -1);
            }, null));
            if (over) tip = List.of(Component.literal(item.name()), Component.literal("Click to try it on").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (items.isEmpty()) g.text(font, "Nothing matches.", rx + 4, y + 66, 0xFFAAAAAA, false);
    }

    // Every color of the skin in this slot, as heads to click
    private void drawVariants(GuiGraphicsExtractor g, int rx, int rw, int y, int h) {
        int slot = picking;
        Settings.Look look = Outfit.peek(slot);
        var family = SkinVariants.family(SkinVariants.familyFor(look, Outfit.worn(slot)));
        if (family == null) {
            g.text(font, "This skin has no color variants.", rx + 4, y + 52, 0xFFAAAAAA, false);
            return;
        }
        g.text(font, family.name() + ": pick a color", rx + 4, y + 52, 0xFF8A8A8A, false);
        button(g, rx + rw - 58, y + 50, 56, 12, "Its own", Ui.PLAIN, () -> {
            Outfit.edit(slot).variant = null;
            Outfit.changed();
            dress();
            mode(-1, -1);
        }, null);
        String query = search.getValue().strip().toLowerCase();
        List<SkinVariants.Variant> list = new ArrayList<>();
        for (var v : family.variants()) if (query.isEmpty() || v.name().toLowerCase().contains(query)) list.add(v);
        int cols = rw / CELL;
        int rows = (h - 72) / CELL;
        int total = (list.size() + cols - 1) / cols;
        scroll = Math.clamp(scroll, 0, Math.max(0, total - rows));
        for (int i = 0; i < rows * cols; i++) {
            int index = scroll * cols + i;
            if (index >= list.size()) break;
            var v = list.get(index);
            int ix = rx + i % cols * CELL;
            int iy = y + 64 + i / cols * CELL;
            boolean over = Ui.over(mouseX, mouseY, ix, iy, CELL, CELL);
            if (over) g.fill(ix, iy, ix + CELL, iy + CELL, 0x40FFFFFF);
            g.item(SkinVariants.icon(family, v), ix + 1, iy + 1);
            if (look != null && v.id().equals(look.variant)) g.outline(ix, iy, CELL, CELL, 0xFF55FF55);
            areas.add(new Area(ix, iy, CELL, CELL, () -> {
                Outfit.edit(slot).variant = v.id();
                Outfit.changed();
                dress();
                mode(-1, -1);
            }, null));
            if (over) tip = List.of(Component.literal(v.name()), Component.literal("Click to wear this color").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (list.isEmpty()) g.text(font, "Nothing matches.", rx + 4, y + 66, 0xFFAAAAAA, false);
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
        if (picking >= 0 || coloring >= 0 || renaming >= 0) {
            mode(-1, -1, -1);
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
