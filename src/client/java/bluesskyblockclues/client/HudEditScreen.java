package bluesskyblockclues.client;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class HudEditScreen extends Screen {
    private final Screen parent;
    private String dragging;
    private int grabX;
    private int grabY;
    // The element being resized by its corner
    private String resizing;
    private static final int HANDLE = 6;
    private static final List<Commissions.Active> SAMPLE = List.of(new Commissions.Active("Mithril Miner", 34));

    public HudEditScreen(Screen parent) {
        super(Component.literal("Move HUD"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Reset layout"), b -> {
            Settings.get().hud.clear();
            Settings.get().hudScale.clear();
            Settings.get().mapSize = new Settings().mapSize;
        })
                .bounds(width / 2 - 105, height - 30, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(width / 2 + 5, height - 30, 100, 20).build());
    }

    private static List<String> sample(String name) {
        return switch (name) {
            case "stats" -> List.of("Mining Speed: 2500", "Mining Fortune: 800", "Pristine: 5");
            case "sweep" -> List.of("Sweep: 42");
            case "ping" -> List.of("Ping: 80 ms (1.6 ticks)");
            case "tps" -> List.of("TPS: 20.0");
            case "collections" -> List.of("Coal: 12,655 to tier VII", "");
            case "commissions" -> List.of("Commissions", "Mithril Miner: 120/350", "  Mine Mithril anywhere");
            case "king" -> List.of("King Talisman: 3/7 kings", "Now: King Erren (go talk!), 12m left");
            case "powder" -> List.of("Mithril powder: +12,345", "1,234,567 / 5,000,000  80,000/h");
            case "chests" -> List.of("Treasure chests: 2", "Open now: 14s left, 4 blocks");
            case "minimap" -> java.util.Collections.nCopies((Hollows.mapPixels() + 9) / 10, "");
            case "fishing" -> Fishing.sample();
            case "foraging" -> Foraging.sample();
            case "scatha" -> List.of("Scathas: 12  Stoneworms: 48", "Since last pet: 12  Pets: 0",
                    "Pet odds by now: 8.6%", "Next worm: 17s");
            case "drill" -> List.of("Drill fuel: 1,840/3,000 (61%)");
            case "mayor" -> Settings.get().mayorPerks ? List.of("Mayor: Cole", "  Prospection", "  Mining Fiesta", "Minister: Diana (Lucky!)") : List.of("Mayor: Cole", "Minister: Diana");
            case "pet" -> List.of("Pet: Golden Dragon");
            case "fetchur" -> List.of("Fetchur: 20x Mithril");
            case "skymall" -> List.of("Sky Mall: +50\u26CF Mining Fortune");
            case "secrets" -> List.of("Room: Altar-6", "Secret 2/6: Chest / lever");
            case "blaze" -> List.of("Hellion shield: ASHEN", "Use a Firedust, Kindlebane or Pyrochaos dagger", "In hand: ASHEN  OK");
            case "dungeonmap" -> List.of("Dungeon map");
            case "roomnext" -> List.of("");
            case "score" -> List.of("Score: 287 (S)", "  Skill 96  Explore 88  Speed 100  Bonus 3", "  Crypts 3/5  Secrets 92%/100%", "  Deaths: Steve 1");
            case "kuudrahp" -> List.of("Kuudra: 62.5%");
            case "bosshp" -> List.of("", "");
            case "dps" -> List.of("DPS: 1,234,567");
            case "cooldowns" -> List.of("Spirit Sceptre: 2.4s", "Wither Shield: READY");
            case "buffs" -> List.of("Cookie: 3d 4h", "God Potion: 12:34:56");
            case "slayerprofit", "foragingprofit", "fishingprofit", "farmingprofit" -> ActivityProfit.sample(name);
            case "seacreatures" -> List.of("Sea creatures: 212  (640/h)", "  Squid: 80 (37.7%)", "  Thunder: 2 (0.9%)", "Double hooks: 31 (14.6%)", "  Since last Thunder: 44");
            case "fishextra" -> List.of("Nearby: 2 players, 3 hooks", "Bait: Hot Bait x48", "Thunder 12.4M/35M\u2764");
            case "shopping" -> List.of("Visitor shopping list (2)", "  160x Enchanted Carrot  51.2k", "  2x Box of Seeds  1.1M", "Cost: 1.2M");
            case "garden" -> List.of("Pests: 3", "  in plots 4, 7", "Jacob's contest in 12m 30s");
            case "pristine" -> List.of("Pristine: 12 procs, 340 gems", "  96 procs/hr", "  210 Flawed Sapphire Gemstone");
            case "events" -> List.of("Mining events", "Dwarven: Raffle 2m", "Hollows: 2x Powder 11m");
            case "profit" -> List.of("Mining profit: 1.25M  (4.10M/h)", "Gemstones: 900.0k",
                    "  Fine Ruby Gemstone x40  900.0k", "Everything else: 350.0k", "  Enchanted Mithril x250  350.0k");
            case "music" -> List.of("");
            case "inventory" -> List.of("");
            case "items" -> List.of("Items  +64  -2", "+64 Mithril", "-2 Torch");
            case "splits" -> List.of("Nucleus run 4:32.1", "  Jade  1:02.3 / 1:40.0  -3.2s", "  Amber  2:31.8 / -", "Best 6:10.4");
            default -> List.of("FPS: 144");
        };
    }

    private int boxWidth(String name) {
        if (name.equals("minimap")) return Hollows.mapPixels();
        if (name.equals("music")) return Music.WIDTH;
        if (name.equals("inventory")) return InventoryHud.WIDTH;
        if (name.equals("dungeonmap")) return DungeonMap.SIZE;
        if (name.equals("roomnext")) return RoomDone.WIDTH;
        if (name.equals("bosshp")) return BossBar.WIDTH;
        return sample(name).stream().mapToInt(font::width).max().orElse(20);
    }

    // Where an element is on screen as { left, top, width, height }
    private int[] box(String name) {
        // The minimap's width already includes its size
        float scale = name.equals("minimap") ? 1 : Hud.percent(name) / 100f;
        int w = Math.round(boxWidth(name) * scale);
        // The commission bar makes that one a little taller than its lines
        int tall = name.equals("commissions") ? Commissions.height(SAMPLE, "Dwarven Mines") 
                : name.equals("music") ? Music.HEIGHT
                : name.equals("inventory") ? InventoryHud.height()
                : name.equals("dungeonmap") ? DungeonMap.SIZE
                : name.equals("roomnext") ? RoomDone.HEIGHT
                : name.equals("bosshp") ? BossBar.HEIGHT : sample(name).size() * 10;
        int h = Math.round(tall * scale);
        int x = Hud.x(name, width);
        return new int[] {x, Hud.y(name, height), w, h};
    }

    // The topmost element under the mouse, or null
    private String at(double mx, double my) {
        for (String name : Hud.ELEMENTS.reversed()) {
            int[] box = box(name);
            if (mx >= box[0] - 2 && mx < box[0] + box[2] + 2 && my >= box[1] - 1 && my < box[1] + box[3]) return name;
        }
        return null;
    }

    // The element whose resize corner is under the mouse, or null
    private String cornerAt(double mx, double my) {
        for (String name : Hud.ELEMENTS.reversed()) {
            int[] box = box(name);
            int right = box[0] + box[2] + 2;
            int bottom = box[1] + box[3];
            if (mx >= right - HANDLE && mx < right + 2 && my >= bottom - HANDLE && my < bottom + 2) return name;
        }
        return null;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Drag to move. Scroll or drag a corner to resize.", width / 2, height - 52, 0xFFFFFFFF);
        graphics.centeredText(font, "Right-click to open its settings.", width / 2, height - 42, 0xFFFFFFFF);
        String active = resizing != null ? resizing : dragging != null ? dragging : at(mouseX, mouseY);
        for (String name : Hud.ELEMENTS) {
            int[] box = box(name);
            int x = box[0];
            int y = box[1];
            graphics.fill(x - 2, y - 1, x + box[2] + 2, y + box[3], 0x50000000 | Settings.get().accentColor);
            if (name.equals("collections")) {
                Hud.scaled(graphics, name, x, y, () -> Collections.drawSample(graphics));
            } else if (name.equals("commissions")) {
                Commissions.draw(graphics, SAMPLE, "Dwarven Mines");
            } else if (name.equals("music")) {
                Hud.scaled(graphics, name, x, y, () -> Music.draw(graphics, x, y, Music.state));
            } else if (name.equals("inventory")) {
                Hud.scaled(graphics, name, x, y, () -> InventoryHud.draw(graphics, x, y));
            } else if (name.equals("dungeonmap")) {
                Hud.scaled(graphics, name, x, y, () -> {
                    graphics.fill(x, y, x + DungeonMap.SIZE, y + DungeonMap.SIZE, 0xA0000000);
                    graphics.centeredText(font, "Dungeon map", x + DungeonMap.SIZE / 2, y + DungeonMap.SIZE / 2 - 4, 0xFFFFFFFF);
                });
            } else if (name.equals("bosshp")) {
                Hud.scaled(graphics, name, x, y, () -> BossBar.drawAt(graphics, x, y, "Necron", 600_000_000, 1_000_000_000));
            } else if (name.equals("roomnext")) {
                Hud.scaled(graphics, name, x, y, () -> RoomDone.drawAt(graphics, x, y, 255));
            } else if (name.equals("minimap")) {
                Hollows.drawMap(graphics);
            } else {
                Hud.draw(graphics, name, sample(name));
            }
            graphics.fill(x + box[2] + 2 - HANDLE, y + box[3] - HANDLE, x + box[2] + 2, y + box[3], 0xC0FFFFFF);
            Hud.Toggle toggle = Hud.toggle(name);
            if (toggle != null) {
                boolean on = toggle.on().getAsBoolean();
                if (!on) graphics.fill(x - 2, y - 1, x + box[2] + 2, y + box[3], 0xA0202020);
                int[] pill = pill(name);
                graphics.fill(pill[0], pill[1], pill[0] + pill[2], pill[1] + pill[3], on ? 0xE0228833 : 0xE0883333);
                graphics.centeredText(font, on ? "ON" : "OFF", pill[0] + pill[2] / 2, pill[1] + 2, 0xFFFFFFFF);
            }
        }
        if (active != null) {
            int[] box = box(active);
            String size = Hud.percent(active) + "%";
            int y = box[1] >= 12 ? box[1] - 11 : box[1] + box[3] + 2;
            graphics.fill(box[0] - 2, y - 1, box[0] + font.width(size) + 2, y + 9, 0xD0000000);
            graphics.text(font, size, box[0], y, 0xFFFFFFFF, true);
        }
    }

    // The ON / OFF switch on an element's top right corner
    private int[] pill(String name) {
        int[] box = box(name);
        int w = 22;
        return new int[] {box[0] + box[2] + 2 - w, box[1] - 1, w, 11};
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0) {
            for (String name : Hud.ELEMENTS.reversed()) {
                Hud.Toggle toggle = Hud.toggle(name);
                if (toggle == null) continue;
                int[] p = pill(name);
                if (event.x() >= p[0] && event.x() < p[0] + p[2] && event.y() >= p[1] && event.y() < p[1] + p[3]) {
                    toggle.flip().run();
                    Settings.save();
                    return true;
                }
            }
        }
        if (event.button() == 1) {
            String name = at(event.x(), event.y());
            if (name != null) {
                openSettings(name);
                return true;
            }
        } else if (event.button() == 0) {
            resizing = cornerAt(event.x(), event.y());
            if (resizing != null) return true;
            dragging = at(event.x(), event.y());
            if (dragging != null) {
                int[] box = box(dragging);
                grabX = (int) event.x() - box[0];
                grabY = (int) event.y() - box[1];
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    private void openSettings(String name) {
        Settings.save();
        minecraft.gui.setScreen(switch (name) {
            case "stats", "ping", "tps", "fps" -> SettingsScreen.at("HUD", "On-screen text", this);
            case "profit" -> SettingsScreen.at("Trackers", "Profit tracker", this);
            case "collections" -> SettingsScreen.at("Collections", "Collection tracker", this);
            case "commissions" -> SettingsScreen.at("Trackers", "Commissions", this);
            case "king" -> SettingsScreen.at("Trackers", "King Talisman", this);
            case "powder" -> SettingsScreen.at("Trackers", "Powder tracker", this);
            case "chests" -> SettingsScreen.at("Locations", "Treasure chests", this);
            case "events" -> SettingsScreen.at("Locations", "Mining events", this);
            case "drill" -> SettingsScreen.at("Locations", "Drill fuel", this);
            case "mayor" -> SettingsScreen.at("Utilities", "Mayor", this);
            case "pet" -> SettingsScreen.at("Utilities", "Pet", this);
            case "fetchur" -> SettingsScreen.at("Locations", "Fetchur and Puzzler", this);
            case "skymall" -> SettingsScreen.at("Locations", "Sky Mall", this);
            case "pristine" -> SettingsScreen.at("Locations", "Pristine tracker", this);
            case "secrets" -> SettingsScreen.at("Dungeons", "Secret routes", this);
            case "blaze" -> SettingsScreen.at("Slayers", "Blaze", this);
            case "dungeonmap" -> SettingsScreen.at("Dungeons", "Dungeon map", this);
            case "roomnext" -> SettingsScreen.at("Dungeons", "Secret routes", this);
            case "score" -> SettingsScreen.at("Dungeons", "Score", this);
            case "kuudrahp" -> SettingsScreen.at("Dungeons", "Kuudra", this);
            case "bosshp", "dps", "cooldowns", "buffs" -> SettingsScreen.at("Utilities", "Combat HUD", this);
            case "garden" -> SettingsScreen.at("Garden", "Garden", this);
            case "shopping" -> SettingsScreen.at("Garden", "Visitors", this);
            case "seacreatures" -> SettingsScreen.at("Fishing", "Overlays", this);
            case "fishextra" -> SettingsScreen.at("Fishing", "Overlays", this);
            case "slayerprofit" -> SettingsScreen.at("Slayers", "Profit tracker", this);
            case "foragingprofit" -> SettingsScreen.at("Foraging", "Profit tracker", this);
            case "fishingprofit" -> SettingsScreen.at("Fishing", "Profit tracker", this);
            case "farmingprofit" -> SettingsScreen.at("Garden", "Profit tracker", this);
            case "splits" -> SettingsScreen.at("Locations", "Nucleus run splits", this);
            case "music" -> SettingsScreen.at("Media", "Spotify player", this);
            case "inventory" -> SettingsScreen.at("HUD", "Inventory HUD", this);
            case "fishing" -> SettingsScreen.at("Fishing", "Fishing tracker", this);
            case "foraging" -> SettingsScreen.at("Foraging", "Foraging tracker", this);
            case "sweep" -> SettingsScreen.at("Foraging", "Sweep", this);
            case "scatha" -> SettingsScreen.at("Scatha", "Scatha tracker", this);
            case "minimap" -> SettingsScreen.at("Locations", "Crystal Hollows", this);
            default -> SettingsScreen.at("HUD", "On-screen text", this);
        });
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (resizing != null) {
            // The corner follows the mouse across
            int[] box = box(resizing);
            double wanted = Math.max(1, event.x() - box[0]);
            Hud.setPercent(resizing, (int) Math.round(wanted * Hud.percent(resizing) / Math.max(1, box[2])));
            return true;
        }
        if (dragging == null) return super.mouseDragged(event, deltaX, deltaY);
        int[] pos = Hud.saved(dragging);
        pos[0] = (int) event.x() - grabX;
        pos[1] = (int) event.y() - grabY;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        String name = at(mouseX, mouseY);
        if (name == null || scrollY == 0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        Hud.setPercent(name, Hud.percent(name) + (scrollY > 0 ? 10 : -10));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = null;
        resizing = null;
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        Settings.save();
        minecraft.gui.setScreen(parent);
    }
}
