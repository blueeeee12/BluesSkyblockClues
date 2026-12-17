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
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;

// Try on any SkyBlock armor, helmet skin and dye color on a copy of yourself before you buy anything. It's only a
// preview: nothing you wear changes
public class ArmorScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable run) {}

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
    private static final String[] NAMES = {"Helmet or skin", "Chestplate", "Leggings", "Boots", "Held item"};
    private static final int ROW = 30;
    private static final int CELL = 18;
    // Kept while the game runs, so you can come back to an outfit
    private static final String[] chosen = new String[5];
    private static final Integer[] dyes = new Integer[5];
    private static final boolean[] glints = new boolean[5];

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private final EditBox[] hex = new EditBox[5];
    private EditBox search;
    private RemotePlayer model;
    private int picking = -1;
    private int scroll;
    private String shownFor;
    private List<Recipes.Item> shown = List.of();
    private List<Component> tip;
    private int mouseX;
    private int mouseY;

    public ArmorScreen(Screen parent) {
        super(Component.literal("Armor customizer"));
        this.parent = parent;
    }

    private int pw() { return Math.min(400, width - 16); }
    private int ph() { return Math.min(250, height - 16); }
    private int left() { return (width - pw()) / 2; }
    private int top() { return (height - ph()) / 2; }
    private int listX() { return left() + 124; }

    @Override
    protected void init() {
        Recipes.ensure();
        if (minecraft.level != null && minecraft.player != null && model == null) {
            model = new RemotePlayer(minecraft.level, minecraft.player.getGameProfile());
            // Never added to the world, but rendering still asks for an id
            model.setId(-1_000_001);
            model.setSilent(true);
        }
        int rx = listX();
        for (int i = 0; i < 5; i++) {
            int slot = i;
            hex[i] = new EditBox(font, rx + pw() - 124 - 8 - 132 + 3, top() + 34 + i * ROW + 10, 52, 12, Component.literal("Dye"));
            hex[i].setBordered(false);
            hex[i].setMaxLength(7);
            hex[i].setHint(Component.literal("#hex dye"));
            hex[i].setValue(dyes[i] == null ? "" : String.format("#%06X", dyes[i]));
            hex[i].setResponder(text -> {
                dyes[slot] = parse(text);
                dress();
            });
            hex[i].visible = picking < 0;
            addRenderableWidget(hex[i]);
        }
        String query = search == null ? "" : search.getValue();
        search = new EditBox(font, rx + 7, top() + 36, pw() - 124 - 8 - 72, 12, Component.literal("Search"));
        search.setBordered(false);
        search.setHint(Component.literal("Search..."));
        search.setValue(query);
        search.setResponder(text -> scroll = 0);
        search.visible = picking >= 0;
        addRenderableWidget(search);
        dress();
    }

    private static Integer parse(String text) {
        String digits = text.strip().replace("#", "");
        if (!digits.matches("[0-9a-fA-F]{6}")) return null;
        return Integer.parseInt(digits, 16);
    }

    // The item for a slot, with its dye and glint
    private static ItemStack stack(int i) {
        if (chosen[i] == null) return ItemStack.EMPTY;
        ItemStack stack = Icons.of(Recipes.lookup(chosen[i])).copy();
        if (dyes[i] != null) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(dyes[i]));
        if (glints[i]) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return stack;
    }

    private void dress() {
        if (model == null) return;
        for (int i = 0; i < 5; i++) model.setItemSlot(SLOTS[i], stack(i));
    }

    // Things that go in a slot: armor for that part of the body, any head for the helmet, anything in the hand
    private List<Recipes.Item> choices() {
        String query = search.getValue().strip().toLowerCase();
        String key = picking + "|" + query + "|" + System.identityHashCode(Recipes.items());
        if (key.equals(shownFor)) return shown;
        shownFor = key;
        EquipmentSlot slot = SLOTS[picking];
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

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int style, Runnable run) {
        Ui.button(g, x, y, w, h, label, style, mouseX, mouseY);
        areas.add(new Area(x, y, w, h, run));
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
        button(g, x + w - 22, y + 6, 16, 14, "x", Ui.PLAIN, this::onClose);

        // You, wearing the outfit; it turns to follow the mouse
        Ui.card(g, x + 8, y + 32, 108, h - 40, false);
        if (model != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(g, x + 10, y + 36, x + 114, y + h - 12, 55, 0.0625f,
                    mouseX, mouseY, model);
        } else {
            g.centeredText(font, "Join a world", x + 62, y + h / 2, 0xFFAAAAAA);
        }

        if (picking < 0) drawSlots(g, x, y, w); else drawPicker(g, x, y, w, h);
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (tip != null) g.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
    }

    private void drawSlots(GuiGraphicsExtractor g, int x, int y, int w) {
        int rx = listX();
        int rw = w - 124 - 8;
        for (int i = 0; i < 5; i++) {
            int slot = i;
            int ry = y + 34 + i * ROW;
            Ui.card(g, rx, ry, rw, ROW - 3, false);
            ItemStack stack = stack(i);
            Recipes.Item item = chosen[i] == null ? null : Recipes.lookup(chosen[i]);
            if (!stack.isEmpty()) g.item(stack, rx + 4, ry + 5);
            g.text(font, NAMES[i], rx + 24, ry + 4, 0xFF8A8A8A, false);
            String name = item == null ? "Nothing" : item.name();
            g.text(font, font.plainSubstrByWidth(name, rw - 160), rx + 24, ry + 15, 0xFFFFFFFF, true);
            int bx = rx + rw - 132;
            Ui.field(g, bx, ry + 7, 56, 14, hex[i].isFocused());
            button(g, bx + 60, ry + 7, 34, 14, "Glint", glints[i] ? Ui.ON : Ui.PLAIN, () -> {
                glints[slot] = !glints[slot];
                dress();
            });
            button(g, bx + 98, ry + 7, 16, 14, "+", Ui.PLAIN, () -> {
                picking = slot;
                scroll = 0;
                rebuildWidgets();
            });
            button(g, bx + 118, ry + 7, 14, 14, "x", Ui.DANGER, () -> {
                chosen[slot] = null;
                dyes[slot] = null;
                glints[slot] = false;
                rebuildWidgets();
            });
        }
        g.text(font, "+ picks an item. Dye works on leather armor;", rx, y + 34 + 5 * ROW + 2, 0xFF8A8A8A, false);
        g.text(font, "pick a skin's head for the helmet slot.", rx, y + 34 + 5 * ROW + 12, 0xFF8A8A8A, false);
    }

    private void drawPicker(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int rx = listX();
        int rw = w - 124 - 8;
        Ui.field(g, rx + 4, y + 32, rw - 66, 16, search.isFocused());
        button(g, rx + rw - 58, y + 33, 56, 14, "Back", Ui.PLAIN, () -> {
            picking = -1;
            rebuildWidgets();
        });
        g.text(font, NAMES[picking], rx + 4, y + 52, 0xFF8A8A8A, false);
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
                chosen[slot] = item.id();
                picking = -1;
                rebuildWidgets();
            }));
            if (over) tip = List.of(Component.literal(item.name()), Component.literal("Click to try it on").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (items.isEmpty()) g.text(font, "Nothing matches.", rx + 4, y + 66, 0xFFAAAAAA, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0) {
            for (int i = areas.size() - 1; i >= 0; i--) {
                Area a = areas.get(i);
                if (Ui.over(event.x(), event.y(), a.x(), a.y(), a.w(), a.h())) {
                    a.run().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (picking >= 0) scroll -= (int) Math.signum(scrollY) * 2;
        return true;
    }

    @Override
    public void onClose() {
        if (picking >= 0) {
            picking = -1;
            rebuildWidgets();
            return;
        }
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // For testing
    static void set(int slot, String id, Integer dye, boolean glint) {
        chosen[slot] = id;
        dyes[slot] = dye;
        glints[slot] = glint;
    }
}
