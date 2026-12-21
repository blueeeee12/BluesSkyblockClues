package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

// Opens in place of Hypixel's Storage menu: every Ender Chest page and backpack laid out at once, from what was in
// them the last time you opened them. Clicking a page's name opens that page; "Hypixel's menu" goes back to Storage
public class StorageScreen extends Screen {
    private static final int CELL = 18;
    private static final int PAGE_W = 9 * CELL + 8;
    private final ContainerScreen storage;
    private EditBox search;
    private int scroll;
    private int contentHeight;
    private List<Runnable> clicks = new ArrayList<>();
    private List<int[]> clickAreas = new ArrayList<>();

    public StorageScreen(ContainerScreen storage) {
        super(Component.literal("Storage"));
        this.storage = storage;
    }

    private int pw() { return Math.min(width - 16, PAGE_W * 3 + 32); }
    private int ph() { return height - 16; }
    private int left() { return (width - pw()) / 2; }
    private int top() { return 8; }

    @Override
    protected void init() {
        String query = search == null ? "" : search.getValue();
        search = new EditBox(font, left() + 10, top() + 30, 140, 12, Component.literal("Search"));
        search.setBordered(false);
        search.setHint(Component.literal("Search..."));
        search.setValue(query);
        addRenderableWidget(search);
    }

    private static String name(int page) {
        return page < 9 ? "Ender Chest " + (page + 1) : "Backpack " + (page - 8);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        clicks.clear();
        clickAreas.clear();
        int x = left(), y = top(), w = pw(), h = ph();
        Ui.panel(g, x, y, w, h, "Storage");
        Ui.field(g, x + 6, y + 27, 150, 16, search.isFocused());
        button(g, x + w - 112, y + 27, 104, 15, "Hypixel's menu", Ui.PLAIN, mouseX, mouseY, () -> {
            StoragePreview.stayOnce = true;
            minecraft.gui.setScreen(storage);
        });
        String query = search.getValue().strip().toLowerCase();
        var pages = StoragePreview.pages();
        int cols = Math.max(1, (w - 12) / (PAGE_W + 6));
        int areaTop = y + 48, areaBottom = y + h - 6;
        g.enableScissor(x + 2, areaTop, x + w - 2, areaBottom);
        int colH[] = new int[cols];
        List<Component> tip = null;
        int shown = 0;
        for (int page = 0; page < 27; page++) {
            List<ItemStack> items = pages.get(String.valueOf(page));
            if (items == null && page >= 9) continue;
            int col = 0;
            for (int c = 1; c < cols; c++) if (colH[c] < colH[col]) col = c;
            int px = x + 6 + col * (PAGE_W + 6);
            int rows = items == null ? 1 : Math.max(1, (lastFilled(items) + 9) / 9);
            int pageH = 16 + rows * CELL + 6;
            int py = areaTop + colH[col] - scroll;
            colH[col] += pageH + 6;
            shown++;
            if (py + pageH < areaTop || py > areaBottom) continue;
            // The whole page is a button that opens it
            boolean overPage = Ui.over(mouseX, mouseY, px, py, PAGE_W, pageH) && mouseY >= areaTop && mouseY < areaBottom;
            Ui.card(g, px, py, PAGE_W, pageH, overPage);
            int p = page;
            g.text(font, name(page), px + 4, py + 4, overPage ? 0xFFFFFF55 : 0xFFFFFFFF, false);
            if (overPage) tip = List.of(Component.literal("Click to open " + name(page)));
            clicks.add(() -> open(p));
            clickAreas.add(new int[] {px, py, PAGE_W, pageH});
            if (items == null) {
                g.text(font, "Open it once to see it here", px + 4, py + 18, 0xFF8A8A8A, false);
                continue;
            }
            for (int i = 0; i < rows * 9 && i < items.size(); i++) {
                ItemStack stack = items.get(i);
                int ix = px + 4 + i % 9 * CELL, iy = py + 16 + i / 9 * CELL;
                g.fill(ix, iy, ix + 16, iy + 16, 0x30000000);
                if (stack.isEmpty()) continue;
                boolean match = query.isEmpty() || stack.getHoverName().getString().toLowerCase().contains(query);
                g.item(stack, ix, iy);
                g.itemDecorations(font, stack, ix, iy);
                if (!match) g.fill(ix, iy, ix + 16, iy + 16, 0xC0101010);
                else if (!query.isEmpty()) g.outline(ix - 1, iy - 1, 18, 18, 0xFF55FF55);
                if (Ui.over(mouseX, mouseY, ix, iy, 16, 16) && mouseY >= areaTop && mouseY < areaBottom) {
                    tip = new ArrayList<>(Screen.getTooltipFromItem(minecraft, stack));
                    tip.add(Component.literal("Click to open " + name(page)).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
                }
            }
        }
        g.disableScissor();
        contentHeight = 0;
        for (int c : colH) contentHeight = Math.max(contentHeight, c);
        if (shown == 0) g.text(font, "Open your Ender Chest pages and backpacks once to fill this in.", x + 8, areaTop + 4, 0xFFAAAAAA, false);
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (tip != null) g.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
    }

    private static int lastFilled(List<ItemStack> items) {
        int last = 0;
        for (int i = 0; i < items.size(); i++) if (!items.get(i).isEmpty()) last = i + 1;
        return last;
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int style, int mx, int my, Runnable run) {
        Ui.button(g, x, y, w, h, label, style, mx, my);
        clicks.add(run);
        clickAreas.add(new int[] {x, y, w, h});
    }

    // Clicks that page's icon in the Storage menu, which opens it
    private void open(int page) {
        int slot = page < 9 ? 9 + page : 27 + (page - 9);
        var menu = storage.getMenu();
        if (minecraft.player == null || minecraft.gameMode == null || slot >= menu.slots.size()) return;
        StoragePreview.stayOnce = true;
        minecraft.gui.setScreen(storage);
        minecraft.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, minecraft.player);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0) {
            for (int i = clickAreas.size() - 1; i >= 0; i--) {
                int[] a = clickAreas.get(i);
                if (Ui.over(event.x(), event.y(), a[0], a[1], a[2], a[3])) {
                    clicks.get(i).run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.clamp(scroll - (int) (scrollY * 24), 0, Math.max(0, contentHeight - (ph() - 54)));
        return true;
    }

    @Override
    public void onClose() {
        if (minecraft.player != null) minecraft.player.closeContainer();
        minecraft.gui.setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
