package blueminingclues.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.core.component.DataComponents;

// A searchable grid of everything you own
public class ItemSearchScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable click) {}

    private static final String[] CATEGORIES = {"All", "Inventory", "Storage", "Chests", "Sacks", "Other"};
    private static final int SLOT = 20;
    private static String category = "All";
    private static boolean byName;

    private final String startText;
    private final List<Area> areas = new ArrayList<>();
    private List<ItemSearch.Result> all = List.of();
    private EditBox box;
    private ItemSearch.Result hovered;
    private int scroll;
    private int version;

    public ItemSearchScreen(String query) {
        super(Component.literal("Item search"));
        startText = query;
    }

    private int panelWidth() {
        return Math.min(316, width - 8);
    }

    private int columns() {
        return (panelWidth() - 16) / SLOT;
    }

    private int rows() {
        return Math.max(1, (Math.min(height - 8, 236) - 72) / SLOT);
    }

    private int left() {
        return (width - panelWidth()) / 2;
    }

    private int top() {
        return (height - (72 + rows() * SLOT)) / 2;
    }

    @Override
    protected void init() {
        version = ItemSearch.version;
        all = ItemSearch.results();
        String text = box == null ? startText : box.getValue();
        box = new EditBox(font, left() + 8, top() + 20, panelWidth() - 76, 16, Component.literal("Search"));
        box.setMaxLength(60);
        box.setValue(text);
        box.setResponder(value -> scroll = 0);
        addRenderableWidget(box);
        setInitialFocus(box);
    }

    // Names are checked first, then the item's description
    private List<ItemSearch.Result> shown() {
        String query = box.getValue().trim().toLowerCase();
        Comparator<ItemSearch.Result> order = byName
                ? Comparator.comparing(r -> r.name().toLowerCase())
                : Comparator.comparingLong((ItemSearch.Result r) -> r.count()).reversed()
                        .thenComparing(r -> r.name().toLowerCase());
        return all.stream()
                .filter(r -> category.equals("All")
                        || r.spots().stream().anyMatch(s -> ItemSearch.category(s.place()).equals(category)))
                .filter(r -> query.isEmpty() || r.name().toLowerCase().contains(query) || lore(r).contains(query))
                .sorted(Comparator.<ItemSearch.Result, Boolean>comparing(r -> !r.name().toLowerCase().contains(query))
                        .thenComparing(order))
                .toList();
    }

    private static String lore(ItemSearch.Result result) {
        ItemLore lore = result.icon().get(DataComponents.LORE);
        if (lore == null) return "";
        StringBuilder text = new StringBuilder();
        for (Component line : lore.lines()) text.append(ChatFormatting.stripFormatting(line.getString())).append('\n');
        return text.toString().toLowerCase();
    }

    private static String shortCount(long count) {
        if (count == 1) return "";
        if (count < 1000) return String.valueOf(count);
        if (count < 1_000_000) return count / 1000 + "k";
        return count / 1_000_000 + "M";
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, int w, String label, boolean on, Runnable click) {
        graphics.fill(x, y, x + w, y + 14, on ? 0xFF000000 | Settings.get().accentColor : 0xFF33323D);
        graphics.centeredText(font, label, x + w / 2, y + 3, 0xFF000000 | Settings.get().textColor);
        areas.add(new Area(x, y, w, 14, click));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Settings s = Settings.get();
        int text = 0xFF000000 | s.textColor;
        int x = left();
        int y = top();
        int bottom = y + 72 + rows() * SLOT;
        areas.clear();
        hovered = null;
        if (version != ItemSearch.version) {
            version = ItemSearch.version;
            all = ItemSearch.results();
        }

        graphics.fill(x - 1, y - 1, x + panelWidth() + 1, bottom + 1, 0xFF000000 | s.accentColor);
        graphics.fill(x, y, x + panelWidth(), bottom, 0xFF000000 | s.panelColor);
        graphics.text(font, title, x + 8, y + 7, text, false);
        button(graphics, x + panelWidth() - 22, y + 3, 18, "X", false, this::onClose);
        button(graphics, x + panelWidth() - 64, y + 21, 56, byName ? "A to Z" : "Amount", false, () -> byName = !byName);

        int tabWidth = (panelWidth() - 16) / CATEGORIES.length;
        for (int i = 0; i < CATEGORIES.length; i++) {
            String name = CATEGORIES[i];
            button(graphics, x + 8 + i * tabWidth, y + 40, tabWidth - 2, name, name.equals(category), () -> {
                category = name;
                scroll = 0;
            });
        }

        List<ItemSearch.Result> shown = shown();
        int columns = columns();
        int lines = (shown.size() + columns - 1) / columns;
        scroll = Math.clamp(scroll, 0, Math.max(0, lines - rows()));
        int gridX = x + (panelWidth() - columns * SLOT) / 2;
        for (int i = 0; i < rows() * columns; i++) {
            int slotX = gridX + i % columns * SLOT;
            int slotY = y + 58 + i / columns * SLOT;
            graphics.fill(slotX + 1, slotY + 1, slotX + SLOT - 1, slotY + SLOT - 1, 0xFF23222B);
            int index = scroll * columns + i;
            if (index >= shown.size()) continue;

            ItemSearch.Result result = shown.get(index);
            graphics.item(result.icon(), slotX + 2, slotY + 2);
            graphics.itemDecorations(font, result.icon(), slotX + 2, slotY + 2, shortCount(result.count()));
            if (mouseX >= slotX && mouseX < slotX + SLOT && mouseY >= slotY && mouseY < slotY + SLOT) {
                hovered = result;
                graphics.fill(slotX + 1, slotY + 1, slotX + SLOT - 1, slotY + SLOT - 1, 0x40FFFFFF);
            }
        }
        String footer = all.isEmpty() ? "Open your storage, sacks and chests to add them"
                : shown.size() + (shown.size() == 1 ? " item" : " items") + ". Click to go to one";
        graphics.centeredText(font, footer, x + panelWidth() / 2, bottom - 11, 0xFFAAAAAA);
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        if (hovered != null) graphics.setComponentTooltipForNextFrame(font, tooltip(hovered), mouseX, mouseY);
    }

    private List<Component> tooltip(ItemSearch.Result result) {
        List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, result.icon()));
        // Long descriptions would push the locations off the screen
        if (lines.size() > 8) lines.subList(8, lines.size()).clear();
        lines.add(Component.empty());
        lines.add(Component.literal("Total: " + String.format("%,d", result.count())).withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < Math.min(6, result.spots().size()); i++) {
            ItemSearch.Spot spot = result.spots().get(i);
            lines.add(Component.literal(String.format("%,d", spot.count()) + " in " + ItemSearch.describe(spot.place()))
                    .withStyle(ChatFormatting.AQUA));
        }
        if (result.spots().size() > 6) {
            lines.add(Component.literal("and " + (result.spots().size() - 6) + " more places").withStyle(ChatFormatting.GRAY));
        }
        if (result.spots().stream().anyMatch(s -> s.place().startsWith("forge"))) {
            lines.add(Component.literal("Forge timers are from when you last looked").withStyle(ChatFormatting.GRAY));
        }
        if (result.spots().stream().anyMatch(s -> s.place().startsWith("sack"))) {
            lines.add(Component.literal("Right click to get from sacks").withStyle(ChatFormatting.YELLOW));
        }
        return lines;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x();
        double my = event.y();
        for (Area a : areas) {
            if (event.button() == 0 && mx >= a.x() && mx < a.x() + a.w() && my >= a.y() && my < a.y() + a.h()) {
                a.click().run();
                return true;
            }
        }
        if (hovered != null) {
            if (event.button() == 1 && hovered.spots().stream().anyMatch(s -> s.place().startsWith("sack"))) {
                ItemSearch.fromSack(hovered);
                return true;
            }
            if (event.button() == 0) {
                // Prefer a place matching the filter you're on
                ItemSearch.Spot spot = hovered.spots().stream()
                        .filter(s -> ItemSearch.category(s.place()).equals(category))
                        .findFirst().orElse(hovered.spots().get(0));
                ItemSearch.goTo(hovered, spot);
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= (int) Math.signum(scrollY);
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
