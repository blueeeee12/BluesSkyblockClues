package bluesskyblockclues.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Look up any SkyBlock item and see how to make it, and what it makes. Click an ingredient to go to it
public class RecipeScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable click) {}

    private static final int ROW = 18;
    private static final int SLOT = 22;
    static String lastSelected = "";

    private final List<Area> areas = new ArrayList<>();
    private final Deque<String> history = new ArrayDeque<>();
    private EditBox box;
    private String selected = lastSelected;
    private boolean usedIn;
    private int scroll;
    private int rightScroll;
    private String shownQuery = null;
    private Object shownFrom;
    private List<Recipes.Item> results = List.of();
    private List<Recipes.Item> uses = List.of();
    private String usesFor = "";
    private String hoverTip;
    private int mouseX;
    private int mouseY;

    public RecipeScreen() {
        super(Component.literal("Recipes"));
    }

    private int pw() { return Math.min(400, width - 8); }
    private int ph() { return Math.min(260, height - 8); }
    private int left() { return (width - pw()) / 2; }
    private int top() { return (height - ph()) / 2; }
    private int listWidth() { return Math.min(170, pw() / 2 - 10); }
    private int listRows() { return (ph() - 64) / ROW; }

    @Override
    protected void init() {
        Recipes.ensure();
        String text = box == null ? "" : box.getValue();
        box = new EditBox(font, left() + 14, top() + 34, listWidth() - 12, 12, Component.literal("Search"));
        box.setBordered(false);
        box.setHint(Component.literal("Search items..."));
        box.setMaxLength(40);
        box.setValue(text);
        box.setResponder(value -> scroll = 0);
        addRenderableWidget(box);
        setInitialFocus(box);
    }

    static ItemStack icon(Recipes.Item item) {
        return icon(item == null ? "" : item.icon());
    }

    static ItemStack icon(String registryId) {
        String id = registryId.contains(":") ? registryId : "minecraft:" + registryId;
        if (id.equals("minecraft:skull")) id = "minecraft:player_head";
        Identifier key = Identifier.tryParse(id);
        var found = key == null ? java.util.Optional.<net.minecraft.world.item.Item>empty() : BuiltInRegistries.ITEM.getOptional(key);
        return new ItemStack(found.orElse(Items.PAPER));
    }

    private List<Recipes.Item> search() {
        String query = box.getValue().trim().toLowerCase();
        if (query.equals(shownQuery) && shownFrom == Recipes.items()) return results;
        shownQuery = query;
        shownFrom = Recipes.items();
        var all = Recipes.items().values();
        // Mobs and NPCs are in the data too, but they aren't things you can make
        results = all.stream().filter(i -> !i.id().endsWith("_NPC") && !i.name().startsWith("[Lvl") && !(i.g().isEmpty() && i.x().stream().anyMatch(l -> l.startsWith("drops"))))
                .filter(i -> query.isEmpty() || i.lower().contains(query))
                .sorted(Comparator.<Recipes.Item, Boolean>comparing(i -> !i.name().toLowerCase().startsWith(query))
                        .thenComparing(i -> i.name().toLowerCase()))
                .limit(400).toList();
        return results;
    }

    private void select(String id) {
        if (!selected.isEmpty() && !selected.equals(id)) history.push(selected);
        selected = id;
        lastSelected = id;
        rightScroll = 0;
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, int w, int h, String label, boolean on, Runnable click) {
        Ui.button(graphics, x, y, w, h, label, on ? Ui.ON : Ui.PLAIN, mouseX, mouseY);
        areas.add(new Area(x, y, w, h, click));
    }

    private void slot(GuiGraphicsExtractor graphics, int x, int y, String ingredient) {
        Ui.card(graphics, x, y, SLOT - 2, SLOT - 2, false);
        if (ingredient == null || ingredient.isEmpty()) return;
        String id = Recipes.ingredient(ingredient);
        int amount = Recipes.amount(ingredient);
        Recipes.Item item = Recipes.lookup(id);
        boolean coins = item == null && id.equals("SKYBLOCK_COIN");
        ItemStack stack = coins ? new ItemStack(Items.GOLD_NUGGET) : icon(item);
        graphics.item(stack, x + 1, y + 1);
        if (amount > 1) graphics.itemDecorations(font, stack, x + 1, y + 1, Recipes.compact(amount));
        boolean link = item != null && !item.id().equals(selected);
        if (link) areas.add(new Area(x, y, SLOT - 2, SLOT - 2, () -> select(item.id())));
        if (Ui.over(mouseX, mouseY, x, y, SLOT - 2, SLOT - 2)) {
            graphics.outline(x, y, SLOT - 2, SLOT - 2, 0xFF000000 | Settings.get().accentColor);
            hoverTip = (coins ? "Coins" : item == null ? id : item.name()) + (amount > 1 ? " x" + String.format("%,d", amount) : "")
                    + (link ? "  (click to open)" : "");
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        Settings s = Settings.get();
        int x = left();
        int y = top();
        areas.clear();
        hoverTip = null;
        Ui.panel(graphics, x, y, pw(), ph(), "Recipes");
        button(graphics, x + pw() - 24, y + 6, 16, 14, "x", false, this::onClose);
        int text = 0xFF000000 | s.textColor;

        Ui.field(graphics, x + 8, y + 30, listWidth() - 4, 18, box.isFocused());
        int ly = y + 54;
        Recipes.Item picked = Recipes.items().get(selected);
        if (Recipes.items().isEmpty()) {
            String status = Recipes.status().isEmpty() ? "Loading..." : Recipes.status();
            graphics.centeredText(font, status, x + pw() / 2, y + ph() / 2, text);
        } else {
            List<Recipes.Item> list = search();
            int rows = listRows();
            scroll = Math.clamp(scroll, 0, Math.max(0, list.size() - rows));
            for (int i = 0; i < rows && scroll + i < list.size(); i++) {
                Recipes.Item item = list.get(scroll + i);
                int ry = ly + i * ROW;
                boolean lit = item.id().equals(selected);
                Ui.card(graphics, x + 8, ry, listWidth() - 4, ROW - 2, lit);
                graphics.item(icon(item), x + 9, ry);
                graphics.text(font, font.plainSubstrByWidth(item.name(), listWidth() - 34), x + 28, ry + 5, text, true);
                areas.add(new Area(x + 8, ry, listWidth() - 4, ROW - 2, () -> select(item.id())));
            }
            if (list.size() >= 400) graphics.text(font, "Type to narrow it down", x + 10, y + ph() - 12, 0x99000000 | s.textColor, true);
        }

        int rx = x + listWidth() + 16;
        int rw = pw() - listWidth() - 24;
        if (picked != null) {
            graphics.item(icon(picked), rx, y + 30);
            graphics.text(font, font.plainSubstrByWidth(picked.name(), rw - 24), rx + 22, y + 34, text, true);
            button(graphics, rx, y + 52, 64, 14, "Recipe", !usedIn, () -> usedIn = false);
            button(graphics, rx + 68, y + 52, 64, 14, "Used in", usedIn, () -> usedIn = true);
            if (!history.isEmpty()) button(graphics, rx + 136, y + 52, 40, 14, "Back", false, () -> {
                selected = history.pop();
                lastSelected = selected;
            });
            int cy = y + 74;
            if (!usedIn) {
                if (picked.g().isEmpty() && picked.x().isEmpty() && picked.inputs().isEmpty()) {
                    graphics.text(font, "No recipe. It drops or is bought.", rx, cy, 0x99000000 | s.textColor, true);
                }
                if (!picked.g().isEmpty()) {
                    for (int row = 0; row < 3; row++) {
                        for (int col = 0; col < 3; col++) {
                            String key = "" + (char) ('A' + row) + (col + 1);
                            slot(graphics, rx + col * SLOT, cy + row * SLOT, picked.g().get(key));
                        }
                    }
                    graphics.text(font, "->", rx + 3 * SLOT + 6, cy + SLOT + 6, text, true);
                    Ui.card(graphics, rx + 3 * SLOT + 24, cy + SLOT, SLOT - 2, SLOT - 2, true);
                    graphics.item(icon(picked), rx + 3 * SLOT + 25, cy + SLOT + 1);
                    if (picked.count() > 1) graphics.itemDecorations(font, icon(picked), rx + 3 * SLOT + 25, cy + SLOT + 1, String.valueOf(picked.count()));
                    cy += 3 * SLOT + 6;
                }
                if (!picked.inputs().isEmpty()) {
                    var in = picked.inputs();
                    int rowsUsed = (in.size() + 2) / 3;
                    String took = Recipes.time(picked.d());
                    graphics.text(font, "Forge" + (took.isEmpty() ? "" : "  takes " + took), rx, cy, text, true);
                    cy += 12;
                    for (int i = 0; i < in.size(); i++) slot(graphics, rx + i % 3 * SLOT, cy + i / 3 * SLOT, in.get(i));
                    int mid = cy + (rowsUsed - 1) * SLOT / 2;
                    graphics.text(font, "->", rx + 3 * SLOT + 6, mid + 6, text, true);
                    Ui.card(graphics, rx + 3 * SLOT + 24, mid, SLOT - 2, SLOT - 2, true);
                    graphics.item(icon(picked), rx + 3 * SLOT + 25, mid + 1);
                    if (picked.count() > 1) graphics.itemDecorations(font, icon(picked), rx + 3 * SLOT + 25, mid + 1, String.valueOf(picked.count()));
                    cy += rowsUsed * SLOT + 6;
                }
                for (String line : picked.x()) {
                    for (var wrapped : font.split(Component.literal(line), rw)) {
                        graphics.text(font, wrapped, rx, cy, 0xCCFFFFFF, true);
                        cy += 10;
                    }
                    cy += 4;
                }
            } else {
                if (!usesFor.equals(selected)) {
                    uses = Recipes.usedIn(selected);
                    usesFor = selected;
                }
                int rows = Math.max(1, (ph() - 100) / ROW);
                rightScroll = Math.clamp(rightScroll, 0, Math.max(0, uses.size() - rows));
                if (uses.isEmpty()) graphics.text(font, "Nothing is crafted from this.", rx, cy, 0x99000000 | s.textColor, true);
                for (int i = 0; i < rows && rightScroll + i < uses.size(); i++) {
                    Recipes.Item item = uses.get(rightScroll + i);
                    int ry = cy + i * ROW;
                    Ui.card(graphics, rx, ry, rw, ROW - 2, false);
                    graphics.item(icon(item), rx + 1, ry);
                    graphics.text(font, font.plainSubstrByWidth(item.name(), rw - 26), rx + 20, ry + 5, text, true);
                    areas.add(new Area(rx, ry, rw, ROW - 2, () -> select(item.id())));
                }
            }
        } else if (!Recipes.items().isEmpty()) {
            graphics.text(font, "Pick an item on the left", rx, y + 40, 0x99000000 | s.textColor, true);
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        if (hoverTip != null) graphics.setTooltipForNextFrame(font, Component.literal(hoverTip), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0) {
            // Later areas sit on top of earlier ones
            for (int i = areas.size() - 1; i >= 0; i--) {
                Area a = areas.get(i);
                if (Ui.over(event.x(), event.y(), a.x(), a.y(), a.w(), a.h())) {
                    a.click().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < left() + listWidth() + 12) scroll -= (int) Math.signum(scrollY) * 2;
        else rightScroll -= (int) Math.signum(scrollY);
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
