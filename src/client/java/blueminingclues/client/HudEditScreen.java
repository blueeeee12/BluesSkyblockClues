package blueminingclues.client;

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

    public HudEditScreen(Screen parent) {
        super(Component.literal("Move HUD"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Reset positions"), b -> Settings.get().hud.clear())
                .bounds(width / 2 - 105, height - 30, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(width / 2 + 5, height - 30, 100, 20).build());
    }

    private static List<String> sample(String name) {
        return switch (name) {
            case "stats" -> List.of("Mining Speed: 2500", "Mining Fortune: 800", "Pristine: 5");
            case "ping" -> List.of("Ping: 80 ms (1.6 ticks)");
            case "tps" -> List.of("TPS: 20.0");
            case "collections" -> List.of("Coal: 12,655 to tier VII", "");
            case "commissions" -> List.of("Commissions", "Mithril Miner: 120/350", "  Mine Mithril anywhere");
            case "king" -> List.of("King Talisman: 3/7 kings", "Now: King Erren (go talk!), 12m left");
            case "powder" -> List.of("Mithril powder: +12,345", "1,234,567 / 5,000,000  80,000/h");
            case "chests" -> List.of("Treasure chests: 2", "Open now: 14s left, 4 blocks");
            case "minimap" -> java.util.Collections.nCopies((Hollows.mapPixels() + 9) / 10, "");
            case "scatha" -> List.of("Scathas: 12  Stoneworms: 48", "Since last pet: 12  Pets: 0",
                    "Pet odds by now: 8.6%", "Next worm: 17s");
            case "events" -> List.of("Mining events", "Dwarven: Raffle 2m", "Hollows: 2x Powder 11m");
            case "profit" -> List.of("Mining profit: 1.25M  (4.10M/h)", "Gemstones: 900.0k",
                    "  Fine Ruby Gemstone x40  900.0k", "Everything else: 350.0k", "  Enchanted Mithril x250  350.0k");
            case "roulette" -> List.of("", "", "");
            case "splits" -> List.of("Nucleus run 4:32.1", "  Jade  1:02.3 / 1:40.0  -3.2s", "  Amber  2:31.8 / -", "Best 6:10.4");
            default -> List.of("FPS: 144");
        };
    }

    private int boxWidth(String name) {
        if (name.equals("minimap")) return Hollows.mapPixels();
        if (name.equals("roulette")) return DropRoulette.WIDTH;
        return sample(name).stream().mapToInt(font::width).max().orElse(20);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Drag the text where you want it", width / 2, height - 45, 0xFFFFFFFF);
        for (String name : Hud.ELEMENTS) {
            int x = Hud.x(name, width);
            int y = Hud.y(name, height);
            graphics.fill(x - 2, y - 1, x + boxWidth(name) + 2, y + sample(name).size() * 10,
                    0x50000000 | Settings.get().accentColor);
            if (name.equals("collections")) Collections.drawSample(graphics);
            else if (name.equals("minimap")) Hollows.drawMap(graphics);
            else if (name.equals("roulette")) DropRoulette.drawRow(graphics, x, y, "Drop roulette", 1000, 427, 0xFFFFFFFF);
            else Hud.draw(graphics, name, sample(name));
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        for (String name : Hud.ELEMENTS) {
            int x = Hud.x(name, width);
            int y = Hud.y(name, height);
            if (event.x() >= x - 2 && event.x() < x + boxWidth(name) + 2
                    && event.y() >= y - 1 && event.y() < y + sample(name).size() * 10) {
                dragging = name;
                grabX = (int) event.x() - x;
                grabY = (int) event.y() - y;
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (dragging == null) return super.mouseDragged(event, deltaX, deltaY);
        int[] pos = Hud.saved(dragging);
        pos[0] = (int) event.x() - grabX;
        pos[1] = (int) event.y() - grabY;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = null;
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        Settings.save();
        minecraft.gui.setScreen(parent);
    }
}
