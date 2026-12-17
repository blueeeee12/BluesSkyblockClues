package bluesskyblockclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Look up any SkyBlock item, laid out like REI: the item's page in the middle with Info, Obtain and Uses tabs, and
// every item in a grid on the right with a search box. Hover an item in your inventory and press R for how to get
// it or U for what it's used in. Click an item anywhere to open it, right click for its uses
public class RecipeScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable left, Runnable right) {}

    // One page of a sub-tab, drawn into the content box
    private interface Page {
        void draw(GuiGraphicsExtractor graphics, int x, int y, int w, int h);
    }

    private record Sub(String name, List<Page> pages) {}

    private static final String[] TABS = {"Info", "Obtain", "Uses"};
    private static final int SLOT = 20;
    private static final int ROW = 22;
    private static final int CELL = 18;
    static String lastSelected = "";
    static int lastTab = 1;

    // Keys that work in any inventory
    private static KeyMapping recipeKey;
    private static KeyMapping usesKey;
    private static String pendingId;
    private static int pendingTab;

    private final List<Area> areas = new ArrayList<>();
    private final Deque<String> back = new ArrayDeque<>();
    private final Deque<String> forward = new ArrayDeque<>();
    private final boolean fromInventory;
    private EditBox box;
    private String selected;
    private int tab;
    private String sub = "";
    private int page;
    private int listScroll;
    private String builtFor = null;
    private Object builtFrom;
    private List<List<Sub>> subs = List.of();
    private String shownQuery = null;
    private Object shownFrom;
    private List<Recipes.Item> results = List.of();
    private List<Component> tip;
    private int mouseX;
    private int mouseY;

    public RecipeScreen() {
        this(lastSelected, lastTab, false);
    }

    public RecipeScreen(String id, int tab, boolean fromInventory) {
        super(Component.literal("Recipes"));
        this.selected = id == null ? "" : id;
        this.tab = tab;
        this.fromInventory = fromInventory;
    }

    public static void init(KeyMapping.Category category) {
        recipeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("Show how to get the item", InputConstants.KEY_R, category));
        usesKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("Show what the item is used for", InputConstants.KEY_U, category));
        // Minecraft's item id upgrader takes a second to start, so start it now instead of when the menu opens
        Thread warm = new Thread(Icons::warm, "BluesSkyblockClues icons");
        warm.setDaemon(true);
        warm.start();
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> menu)) return;
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
                boolean recipe = recipeKey.matches(event);
                if (!recipe && !usesKey.matches(event) || !Settings.get().recipes) return true;
                // Typing in a text box, like a sign or the anvil, isn't asking for a recipe
                if (s.getFocused() instanceof EditBox) return true;
                Slot slot = ItemLocking.slotUnderMouse(menu);
                if (slot == null || !slot.hasItem()) return true;
                String id = ItemSearch.skyblockId(slot.getItem());
                if (id.isEmpty()) return true;
                int which = recipe ? 1 : 2;
                if (s instanceof InventoryScreen) {
                    client.gui.setScreen(new RecipeScreen(id, which, true));
                } else {
                    // A chest has to close first, then the recipe opens
                    pendingId = id;
                    pendingTab = which;
                    client.player.closeContainer();
                }
                return false;
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (pendingId != null && client.gui.screen() == null) {
                client.gui.setScreen(new RecipeScreen(pendingId, pendingTab, false));
                pendingId = null;
            }
        });
    }

    // ---- Layout ----

    private int listW() {
        int cols = Math.max(3, Math.min(10, (width - 300 - 24) / CELL));
        return cols * CELL + 10;
    }
    private int listX() { return width - listW() - 4; }
    private int pw() { return Math.min(300, width - listW() - 20); }
    private int ph() { return Math.min(250, height - 8); }
    private int left() { return Math.max(4, (listX() - 4 - pw()) / 2); }
    private int top() { return (height - ph()) / 2; }

    @Override
    protected void init() {
        Recipes.ensure();
        String text = box == null ? "" : box.getValue();
        box = new EditBox(font, listX() + 8, height - 19, listW() - 14, 12, Component.literal("Search"));
        box.setBordered(false);
        box.setHint(Component.literal("Search..."));
        box.setMaxLength(40);
        box.setValue(text);
        box.setResponder(value -> listScroll = 0);
        addRenderableWidget(box);
    }

    static ItemStack icon(Recipes.Item item) {
        return Icons.of(item);
    }

    static ItemStack icon(String id) {
        return Icons.legacy(id, 0).getDefaultInstance();
    }

    private static int color(Recipes.Item item) {
        ChatFormatting format = item == null || item.color() == null || item.color().isEmpty() ? null
                : ChatFormatting.getByCode(item.color().charAt(0));
        net.minecraft.network.chat.TextColor rgb = format == null ? null : net.minecraft.network.chat.TextColor.fromLegacyFormat(format);
        return 0xFF000000 | (rgb == null ? 0xFFFFFF : rgb.getValue());
    }

    private void select(String id, int newTab) {
        if (id == null || id.isEmpty()) return;
        if (!id.equals(selected)) {
            if (!selected.isEmpty()) back.push(selected);
            forward.clear();
        }
        selected = id;
        tab = newTab;
        sub = "";
        page = 0;
        lastSelected = id;
        lastTab = newTab;
    }

    private void goBack() {
        if (back.isEmpty()) return;
        forward.push(selected);
        selected = back.pop();
        sub = "";
        page = 0;
        lastSelected = selected;
    }

    private void goForward() {
        if (forward.isEmpty()) return;
        back.push(selected);
        selected = forward.pop();
        sub = "";
        page = 0;
        lastSelected = selected;
    }

    private void favorite(String id) {
        List<String> favorites = Settings.get().recipeFavorites;
        if (!favorites.remove(id)) favorites.add(0, id);
        Settings.save();
        shownQuery = null;
    }

    private void command(String command) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        minecraft.gui.setScreen(null);
        player.connection.sendCommand(command);
    }

    // ---- What each tab holds ----

    private void build(Recipes.Item item) {
        if (selected.equals(builtFor) && builtFrom == Recipes.items()) return;
        builtFor = selected;
        builtFrom = Recipes.items();
        List<Sub> info = new ArrayList<>();
        List<Sub> obtain = new ArrayList<>();
        List<Sub> uses = new ArrayList<>();

        info.add(new Sub("Description", textPages(description(item))));
        if (item.pos() != null) info.add(new Sub("Location", List.of(this::location)));

        if (!item.grid().isEmpty()) obtain.add(new Sub("Crafting", List.of((g, x, y, w, h) -> grid(g, item, x, y, w, h, false))));
        if (!item.inputs().isEmpty()) obtain.add(new Sub("Forge", List.of((g, x, y, w, h) -> forge(g, item, x, y, w, h, false))));
        List<Recipes.Source> drops = Recipes.droppedBy(item.id());
        if (!drops.isEmpty()) obtain.add(new Sub("Mob drops", rows(drops, "Drops it")));
        List<Recipes.Source> sold = Recipes.soldBy(item.id());
        if (!sold.isEmpty()) obtain.add(new Sub("NPC shops", rows(sold, "Sells it")));
        if (item.thing()) {
            boolean bazaar = Prices.bazaar.containsKey(item.id());
            obtain.add(new Sub(bazaar ? "Bazaar" : "Auction House", List.of((g, x, y, w, h) -> market(g, item, bazaar, x, y, w, h))));
        }
        if (!item.other().isEmpty()) obtain.add(new Sub("Other", textPages(item.other())));

        List<Page> crafts = new ArrayList<>();
        for (Recipes.Item made : Recipes.usedIn(item.id(), false)) crafts.add((g, x, y, w, h) -> grid(g, made, x, y, w, h, true));
        if (!crafts.isEmpty()) uses.add(new Sub("Crafting", crafts));
        List<Page> forges = new ArrayList<>();
        for (Recipes.Item made : Recipes.usedIn(item.id(), true)) forges.add((g, x, y, w, h) -> forge(g, made, x, y, w, h, true));
        if (!forges.isEmpty()) uses.add(new Sub("Forge", forges));
        if (!item.dropList().isEmpty()) {
            List<Recipes.Source> list = new ArrayList<>();
            for (Recipes.Drop drop : item.dropList()) list.add(new Recipes.Source(Recipes.lookup(Recipes.ingredient(drop.id())), drop.chance(), drop.id()));
            uses.add(new Sub("Drops", rows(list, "")));
        }
        if (!item.shopList().isEmpty()) {
            List<Recipes.Source> list = new ArrayList<>();
            for (Recipes.Shop shop : item.shopList()) list.add(new Recipes.Source(Recipes.lookup(Recipes.ingredient(shop.result())), Recipes.price(shop.cost()), shop.result()));
            uses.add(new Sub("Sells", rows(list, "")));
        }
        List<Recipes.Source> pays = Recipes.paidWith(item.id());
        if (!pays.isEmpty()) {
            List<Recipes.Source> list = new ArrayList<>();
            for (Recipes.Source pay : pays) list.add(new Recipes.Source(Recipes.lookup(Recipes.ingredient(pay.what())), pay.detail() + " at " + pay.from().name().replace(" (NPC)", ""), pay.what()));
            uses.add(new Sub("NPC trades", rows(list, "")));
        }
        subs = List.of(info, obtain, uses);
        // Open where there's something to see
        if (subs.get(tab).isEmpty()) {
            for (int i : new int[] {1, 2, 0}) {
                if (!subs.get(i).isEmpty()) {
                    tab = i;
                    break;
                }
            }
        }
    }

    private List<String> description(Recipes.Item item) {
        List<String> lines = new ArrayList<>();
        if (item.mob() != null && !item.mob().isEmpty()) {
            lines.add("\u00a7e" + item.mob());
            lines.add("");
        }
        if (item.lines().stream().anyMatch(l -> !l.replaceAll("\u00a7.", "").isBlank())) lines.addAll(item.lines());
        if (!item.shopList().isEmpty()) {
            lines.add("\u00a77Sells " + item.shopList().size() + " things. See them on the Uses tab.");
        }
        if (item.pos() != null) {
            String island = item.island() == null ? "" : item.island();
            lines.add("\u00a77Found in " + NAMES.getOrDefault(island, island.isEmpty() ? "an unknown place" : island)
                    + " at " + item.pos()[0] + ", " + item.pos()[1] + ", " + item.pos()[2] + ".");
        }
        if (item.req() != null && !item.req().isEmpty()) {
            lines.add("");
            lines.add("\u00a76Crafting needs " + item.req().replace("Requires: ", ""));
        }
        if (lines.isEmpty()) lines.add("\u00a77No description.");
        return lines;
    }

    private List<Page> textPages(List<String> source) {
        List<Page> pages = new ArrayList<>();
        // Wrapped when drawn, so split into pages by how many lines fit
        int perPage = Math.max(4, (ph() - 108) / 10);
        int cw = pw() - 20;
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (String line : source) {
            if (line.isEmpty()) {
                wrapped.add(FormattedCharSequence.EMPTY);
                continue;
            }
            wrapped.addAll(font.split(Component.literal(line), cw));
        }
        for (int start = 0; start < wrapped.size(); start += perPage) {
            List<FormattedCharSequence> part = wrapped.subList(start, Math.min(wrapped.size(), start + perPage));
            pages.add((g, x, y, w, h) -> {
                int ly = y;
                for (FormattedCharSequence line : part) {
                    g.text(font, line, x + 2, ly, 0xFFFFFFFF, true);
                    ly += 10;
                }
            });
        }
        if (pages.isEmpty()) pages.add((g, x, y, w, h) -> {});
        return pages;
    }

    // Rows of mobs, NPCs or items, as many as fit on a page
    private List<Page> rows(List<Recipes.Source> list, String verb) {
        List<Page> pages = new ArrayList<>();
        int perPage = Math.max(1, (ph() - 104) / ROW);
        for (int start = 0; start < list.size(); start += perPage) {
            List<Recipes.Source> part = list.subList(start, Math.min(list.size(), start + perPage));
            pages.add((g, x, y, w, h) -> {
                int ry = y;
                for (Recipes.Source source : part) {
                    row(g, source, x, ry, w);
                    ry += ROW;
                }
            });
        }
        return pages;
    }

    private void row(GuiGraphicsExtractor g, Recipes.Source source, int x, int y, int w) {
        Recipes.Item item = source.from();
        boolean hover = Ui.over(mouseX, mouseY, x, y, w, ROW - 2);
        Ui.card(g, x, y, w, ROW - 2, hover);
        int amount = Recipes.amount(source.what());
        ItemStack stack = icon(item);
        g.item(stack, x + 2, y + 2);
        if (amount > 1) g.itemDecorations(font, stack, x + 2, y + 2, Recipes.compact(amount));
        String name = item == null ? Recipes.ingredient(source.what()) : item.name().replace(" (NPC)", "").replace(" (Monster)", "");
        String detail = source.detail() == null ? "" : source.detail();
        int detailW = Math.min(font.width(detail), w / 2);
        g.text(font, font.plainSubstrByWidth(name, w - 30 - detailW), x + 22, y + 6, color(item), true);
        if (!detail.isEmpty()) {
            g.text(font, font.plainSubstrByWidth(detail, detailW), x + w - detailW - 4, y + 6, 0xFFAAAAAA, true);
        }
        if (item != null) {
            areas.add(new Area(x, y, w, ROW - 2, () -> select(item.id(), item.thing() ? 1 : 0), () -> select(item.id(), 2)));
            if (hover) tip = tooltip(item, amount, detail);
        }
    }

    private void slot(GuiGraphicsExtractor g, int x, int y, String ingredient, boolean lit) {
        Ui.card(g, x, y, SLOT - 2, SLOT - 2, lit);
        if (ingredient == null || ingredient.isEmpty()) return;
        String id = Recipes.ingredient(ingredient);
        int amount = Recipes.amount(ingredient);
        Recipes.Item item = Recipes.lookup(id);
        boolean coins = item == null && id.equals("SKYBLOCK_COIN");
        ItemStack stack = coins ? new ItemStack(Items.GOLD_NUGGET) : icon(item);
        g.item(stack, x + 1, y + 1);
        if (amount > 1) g.itemDecorations(font, stack, x + 1, y + 1, Recipes.compact(amount));
        if (item != null && !item.id().equals(selected)) {
            areas.add(new Area(x, y, SLOT - 2, SLOT - 2, () -> select(item.id(), 1), () -> select(item.id(), 2)));
        }
        if (Ui.over(mouseX, mouseY, x, y, SLOT - 2, SLOT - 2)) {
            g.outline(x, y, SLOT - 2, SLOT - 2, 0xFF000000 | Settings.get().accentColor);
            tip = coins ? List.of(Component.literal(String.format("%,d", amount) + " coins").withStyle(ChatFormatting.GOLD))
                    : item == null ? List.of(Component.literal(id)) : tooltip(item, amount, "");
        }
    }

    private List<Component> tooltip(Recipes.Item item, int amount, String detail) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(item.name() + (amount > 1 ? " x" + String.format("%,d", amount) : "")).withColor(color(item) & 0xFFFFFF));
        if (!detail.isEmpty()) lines.add(Component.literal(detail).withStyle(ChatFormatting.GRAY));
        if (!item.id().equals(selected)) {
            lines.add(Component.literal("Click: how to get it   Right click: uses").withStyle(ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    // A 3 by 3 crafting grid, then an arrow and what it makes. On the Uses tab the name goes above it
    private void grid(GuiGraphicsExtractor g, Recipes.Item item, int x, int y, int w, int h, boolean named) {
        int total = 3 * SLOT + 28 + SLOT;
        int gx = x + (w - total) / 2;
        int gy = y + Math.max(named ? 14 : 0, (h - 3 * SLOT - 14) / 2);
        if (named) g.centeredText(font, font.plainSubstrByWidth(item.name(), w), x + w / 2, gy - 13, color(item));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                String key = "" + (char) ('A' + row) + (col + 1);
                slot(g, gx + col * SLOT, gy + row * SLOT, item.grid().get(key), false);
            }
        }
        arrow(g, gx + 3 * SLOT + 6, gy + SLOT + 5);
        result(g, item, gx + 3 * SLOT + 28, gy + SLOT);
        if (item.req() != null && !item.req().isEmpty()) {
            String req = item.req().replace("Requires: ", "") + " Collection";
            g.centeredText(font, font.plainSubstrByWidth(req, w), x + w / 2, gy + 3 * SLOT + 6, 0xFFFFFFFF);
        }
    }

    // Forge inputs, the time it takes, and what comes out
    private void forge(GuiGraphicsExtractor g, Recipes.Item item, int x, int y, int w, int h, boolean named) {
        List<String> in = item.inputs();
        int rows = Math.max(1, (in.size() + 2) / 3);
        int total = 3 * SLOT + 28 + SLOT;
        int gx = x + (w - total) / 2;
        int gy = y + Math.max(named ? 14 : 0, (h - rows * SLOT - 14) / 2);
        if (named) g.centeredText(font, font.plainSubstrByWidth(item.name(), w), x + w / 2, gy - 13, color(item));
        for (int i = 0; i < in.size(); i++) slot(g, gx + i % 3 * SLOT, gy + i / 3 * SLOT, in.get(i), false);
        int mid = gy + (rows - 1) * SLOT / 2;
        arrow(g, gx + 3 * SLOT + 6, mid + 5);
        result(g, item, gx + 3 * SLOT + 28, mid);
        String took = Recipes.time(item.d());
        g.centeredText(font, "The Forge" + (took.isEmpty() ? "" : ", takes " + took), x + w / 2, gy + rows * SLOT + 6, 0xFFFFFFFF);
    }

    private void arrow(GuiGraphicsExtractor g, int x, int y) {
        g.text(font, "->", x, y, 0xFFCCCCCC, true);
    }

    private void result(GuiGraphicsExtractor g, Recipes.Item item, int x, int y) {
        Ui.card(g, x, y, SLOT - 2, SLOT - 2, true);
        ItemStack stack = icon(item);
        g.item(stack, x + 1, y + 1);
        if (item.count() > 1) g.itemDecorations(font, stack, x + 1, y + 1, String.valueOf(item.count()));
        if (!item.id().equals(selected)) areas.add(new Area(x, y, SLOT - 2, SLOT - 2, () -> select(item.id(), 1), () -> select(item.id(), 2)));
        if (Ui.over(mouseX, mouseY, x, y, SLOT - 2, SLOT - 2)) tip = tooltip(item, item.count(), "");
    }

    // Prices, and a button to go and buy it
    private void market(GuiGraphicsExtractor g, Recipes.Item item, boolean bazaar, int x, int y, int w, int h) {
        int ly = y + 4;
        double[] market = Prices.bazaar.get(item.id());
        if (market != null) {
            g.text(font, "Buy: " + Prices.coins(market[0]) + " coins each", x + 4, ly, 0xFFFFAA00, true);
            ly += 12;
            g.text(font, "Sell: " + Prices.coins(market[1]) + " coins each", x + 4, ly, 0xFFFFAA00, true);
        } else {
            double lowest = Prices.worth(new Prices.Key(item.id(), null));
            g.text(font, lowest > 0 ? "Lowest BIN: " + Prices.coins(lowest) + " coins" : "No auction price yet",
                    x + 4, ly, 0xFFFFAA00, true);
        }
        ly += 12;
        Double npc = Prices.npc.get(item.id());
        if (npc != null && npc > 0) {
            g.text(font, "Sells to NPCs for " + Prices.coins(npc) + " coins", x + 4, ly, 0xFFAAAAAA, true);
            ly += 12;
        }
        String name = item.name();
        button(g, x + 4, ly + 8, Math.min(160, w - 8), 16, bazaar ? "Open it in the Bazaar" : "Search the Auction House",
                false, () -> command((bazaar ? "bz " : "ahs ") + name));
    }

    // Where an NPC or mob is, and a warp there when there is one
    private void location(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        Recipes.Item item = Recipes.lookup(selected);
        if (item == null || item.pos() == null) return;
        String island = item.island() == null ? "" : item.island();
        String warp = WARPS.get(island);
        g.text(font, "Island: " + NAMES.getOrDefault(island, island.isEmpty() ? "Unknown" : island), x + 4, y + 4, 0xFFFFFFFF, true);
        g.text(font, "At " + item.pos()[0] + ", " + item.pos()[1] + ", " + item.pos()[2], x + 4, y + 16, 0xFFAAAAAA, true);
        if (warp != null) button(g, x + 4, y + 34, Math.min(140, w - 8), 16, "Warp there (/warp " + warp + ")", false, () -> command("warp " + warp));
    }

    // Hypixel's island ids, and the /warp that gets you there
    private static final Map<String, String> WARPS = Map.ofEntries(
            Map.entry("hub", "hub"), Map.entry("dynamic", "home"), Map.entry("garden", "garden"), Map.entry("farming_1", "barn"),
            Map.entry("foraging_1", "park"), Map.entry("mining_1", "gold"), Map.entry("mining_2", "deep"), Map.entry("mining_3", "mines"),
            Map.entry("crystal_hollows", "ch"), Map.entry("combat_1", "spider"), Map.entry("combat_3", "end"),
            Map.entry("crimson_isle", "isle"), Map.entry("dungeon_hub", "dungeon_hub"), Map.entry("rift", "rift"),
            Map.entry("fishing_1", "bayou"));
    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("hub", "Hub"), Map.entry("dynamic", "Private Island"), Map.entry("garden", "Garden"),
            Map.entry("farming_1", "The Farming Islands"), Map.entry("foraging_1", "The Park"), Map.entry("mining_1", "Gold Mine"),
            Map.entry("mining_2", "Deep Caverns"), Map.entry("mining_3", "Dwarven Mines"), Map.entry("crystal_hollows", "Crystal Hollows"),
            Map.entry("combat_1", "Spider's Den"), Map.entry("combat_3", "The End"), Map.entry("crimson_isle", "Crimson Isle"),
            Map.entry("dungeon_hub", "Dungeon Hub"), Map.entry("rift", "The Rift"), Map.entry("fishing_1", "Backwater Bayou"),
            Map.entry("winter", "Jerry's Workshop"), Map.entry("mineshaft", "Glacite Mineshaft"), Map.entry("foraging_2", "Galatea"));

    // ---- Drawing ----

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean on, Runnable click) {
        Ui.button(g, x, y, w, h, label, on ? Ui.ON : Ui.PLAIN, mouseX, mouseY);
        areas.add(new Area(x, y, w, h, click, null));
    }

    private void frame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        Settings s = Settings.get();
        Ui.frame(g, x, y, w, h, s.menuOpacity * 255 / 100 << 24 | s.panelColor);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        areas.clear();
        tip = null;
        Settings s = Settings.get();
        drawList(g);

        int x = left();
        int y = top();
        int w = pw();
        int h = ph();
        frame(g, x, y, w, h);
        g.fillGradient(x + 1, y + 4, x + w - 1, y + 32, 0x38000000 | s.accentColor, s.accentColor);
        g.fill(x + 8, y + 33, x + w - 8, y + 34, 0x60000000 | s.accentColor);
        button(g, x + w - 22, y + 9, 16, 14, "x", false, this::onClose);

        Recipes.Item item = Recipes.lookup(selected);
        if (Recipes.items().isEmpty() || item == null) {
            g.text(font, "Recipes", x + 10, y + 13, 0xFF000000 | s.textColor, true);
            String message = Recipes.items().isEmpty() ? (Recipes.status().isEmpty() ? "Loading..." : Recipes.status())
                    : "Pick an item on the right, or hover one in your inventory and press R or U.";
            int ly = y + h / 2 - 10;
            for (var line : font.split(Component.literal(message), w - 30)) {
                g.centeredText(font, line, x + w / 2, ly, 0xFF000000 | s.textColor);
                ly += 10;
            }
            super.extractRenderState(g, mouseX, mouseY, delta);
            if (tip != null) g.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
            return;
        }
        build(item);

        // Header: the item, its rarity, and back, forward and favorite
        Ui.card(g, x + 8, y + 7, 20, 20, true);
        g.item(icon(item), x + 10, y + 9);
        boolean favorite = s.recipeFavorites.contains(item.id());
        // Hypixel's own recipe menu for the item, which has its Supercraft button
        boolean craftable = item.g() != null && !item.g().isEmpty();
        int nameRoom = w - 120 - (craftable ? 76 : 0);
        g.text(font, font.plainSubstrByWidth(item.name(), nameRoom), x + 33, y + 8, color(item), true);
        g.text(font, font.plainSubstrByWidth(subtitle(item), nameRoom), x + 33, y + 19, 0xFF8A8A8A, false);
        if (craftable) {
            button(g, x + w - 148, y + 9, 68, 14, "Supercraft", false, () -> command("viewrecipe " + item.id()));
            if (mouseX >= x + w - 148 && mouseX < x + w - 80 && mouseY >= y + 9 && mouseY < y + 23) {
                tip = List.of(Component.literal("Opens Hypixel's recipe for this item (/viewrecipe " + item.id() + ")"),
                        Component.literal("Click Supercraft there to craft it from your sacks and inventory")
                                .withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
        button(g, x + w - 40, y + 9, 16, 14, "\u2764", favorite, () -> favorite(item.id()));
        button(g, x + w - 58, y + 9, 16, 14, ">", false, this::goForward);
        button(g, x + w - 76, y + 9, 16, 14, "<", false, this::goBack);

        // Tabs, then the kinds of recipe in the tab
        int tw = (w - 16 - 8) / 3;
        for (int i = 0; i < 3; i++) {
            int which = i;
            boolean empty = subs.get(i).isEmpty();
            button(g, x + 8 + i * (tw + 4), y + 40, tw, 14, TABS[i] + (empty ? " (none)" : ""), tab == i, () -> {
                tab = which;
                lastTab = which;
                sub = "";
                page = 0;
            });
        }
        List<Sub> list = subs.get(tab);
        Sub current = null;
        for (Sub candidate : list) if (candidate.name().equals(sub)) current = candidate;
        if (current == null && !list.isEmpty()) {
            current = list.get(0);
            sub = current.name();
            page = 0;
        }
        int sx = x + 8;
        int room = w - 16 - (tab == 0 && !item.links().isEmpty() ? 44 : 0);
        int each = list.isEmpty() ? 0 : Math.min(110, (room - (list.size() - 1) * 4) / list.size());
        for (Sub candidate : list) {
            int bw = Math.min(each, font.width(candidate.name()) + 14);
            button(g, sx, y + 58, bw, 14, candidate.name(), candidate == current, () -> {
                sub = candidate.name();
                page = 0;
            });
            sx += bw + 4;
        }
        if (tab == 0 && !item.links().isEmpty()) {
            String link = item.links().get(0);
            button(g, x + w - 48, y + 58, 40, 14, "Wiki", false, () -> ConfirmLinkScreen.confirmLinkNow(this, link));
        }

        int cx = x + 8;
        int cy = y + 80;
        int cw = w - 16;
        int ch = h - 80 - 26;
        if (current == null) {
            g.centeredText(font, tab == 2 ? "Nothing uses this." : "Nothing here.", x + w / 2, cy + ch / 2, 0x99000000 | s.textColor);
        } else {
            page = Math.clamp(page, 0, current.pages().size() - 1);
            current.pages().get(page).draw(g, cx, cy, cw, ch);
            int pages = current.pages().size();
            if (pages > 1) {
                button(g, x + 8, y + h - 21, 22, 14, "<", false, () -> page = Math.max(0, page - 1));
                button(g, x + w - 30, y + h - 21, 22, 14, ">", false, () -> page++);
            }
            g.centeredText(font, (page + 1) + " / " + pages, x + w / 2, y + h - 18, 0xFF000000 | s.textColor);
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (tip != null) g.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
    }

    // The rarity line from the bottom of the description, or the item's id
    private static String subtitle(Recipes.Item item) {
        List<String> lines = item.lines();
        for (int i = lines.size() - 1; i >= 0; i--) {
            String plain = lines.get(i).replaceAll("\u00a7.", "").trim();
            if (plain.matches("^(VERY SPECIAL|SPECIAL|COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|ULTIMATE|ADMIN).*")) return plain;
        }
        if (!item.shopList().isEmpty() || item.id().endsWith("_NPC")) return "NPC";
        if (!item.dropList().isEmpty()) return "Mob";
        return item.id();
    }

    // REI's item list: every item in a grid, favorites first, with the search box under it
    private void drawList(GuiGraphicsExtractor g) {
        Settings s = Settings.get();
        int lx = listX();
        int lw = listW();
        frame(g, lx, 4, lw, height - 8);
        Ui.field(g, lx + 5, height - 22, lw - 10, 14, box.isFocused());
        if (Recipes.items().isEmpty()) return;
        List<Recipes.Item> items = search();
        int cols = (lw - 10) / CELL;
        int rows = (height - 8 - 34) / CELL;
        int total = (items.size() + cols - 1) / cols;
        listScroll = Math.clamp(listScroll, 0, Math.max(0, total - rows));
        g.text(font, items.size() + " items", lx + 6, 8, 0x99000000 | s.textColor, false);
        for (int i = 0; i < rows * cols; i++) {
            int index = listScroll * cols + i;
            if (index >= items.size()) break;
            Recipes.Item item = items.get(index);
            int ix = lx + 5 + i % cols * CELL;
            int iy = 20 + i / cols * CELL;
            boolean over = Ui.over(mouseX, mouseY, ix, iy, CELL, CELL);
            if (over || item.id().equals(selected)) g.fill(ix, iy, ix + CELL, iy + CELL, 0x40FFFFFF);
            g.item(icon(item), ix + 1, iy + 1);
            if (s.recipeFavorites.contains(item.id())) g.text(font, "\u2764", ix + 11, iy, 0xFFFF5577, true);
            areas.add(new Area(ix, iy, CELL, CELL, () -> select(item.id(), item.thing() ? 1 : 0), () -> select(item.id(), 2)));
            if (over) tip = tooltip(item, 1, "");
        }
    }

    private List<Recipes.Item> search() {
        String query = box.getValue().trim().toLowerCase();
        if (query.equals(shownQuery) && shownFrom == Recipes.items()) return results;
        shownQuery = query;
        shownFrom = Recipes.items();
        List<String> favorites = Settings.get().recipeFavorites;
        results = Recipes.items().values().stream()
                .filter(i -> query.isEmpty() ? i.thing() : i.lower().contains(query))
                .sorted(Comparator.<Recipes.Item, Boolean>comparing(i -> !favorites.contains(i.id()))
                        .thenComparing(i -> !query.isEmpty() && !i.name().toLowerCase().startsWith(query))
                        .thenComparing(i -> i.name().toLowerCase()))
                .toList();
        return results;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0 || event.button() == 1) {
            // Later areas sit on top of earlier ones
            for (int i = areas.size() - 1; i >= 0; i--) {
                Area a = areas.get(i);
                if (Ui.over(event.x(), event.y(), a.x(), a.y(), a.w(), a.h())) {
                    Runnable run = event.button() == 0 ? a.left() : a.right();
                    if (run == null) continue;
                    run.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= listX()) {
            listScroll -= (int) Math.signum(scrollY) * 2;
        } else {
            page -= (int) Math.signum(scrollY);
            if (page < 0) page = 0;
        }
        return true;
    }

    @Override
    public void onClose() {
        if (fromInventory && minecraft.player != null) minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
        else super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
