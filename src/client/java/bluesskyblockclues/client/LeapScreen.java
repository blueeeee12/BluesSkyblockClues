package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

// Takes the place of Hypixel's Spirit Leap menu: the dungeon map in the middle of the screen, with each
// teammate's head where they are. Clicking a head clicks that teammate in Hypixel's menu, which stays open
// underneath, so the leap itself is Hypixel's own
public class LeapScreen extends Screen {
    private final AbstractContainerMenu menu;
    private record Target(int slot, ItemStack head, String name) {}
    private record Spot(Target target, int x, int y, int w, int h) {}
    private final List<Spot> spots = new ArrayList<>();

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!Settings.get().leapMenu || !(screen instanceof AbstractContainerScreen<?> chest)) return;
            String title = ChatFormatting.stripFormatting(screen.getTitle().getString());
            if (!title.contains("Spirit Leap") && !title.contains("Infinileap")) return;
            AbstractContainerMenu menu = chest.getMenu();
            // Swapped on the next tick, not while Minecraft is still setting the menu up
            client.execute(() -> {
                if (client.gui.screen() == screen) client.gui.setScreen(new LeapScreen(menu, screen.getTitle()));
            });
        });
    }

    LeapScreen(AbstractContainerMenu menu, Component title) {
        super(title);
        this.menu = menu;
    }

    // The heads in Hypixel's menu, not counting your own inventory below it
    private List<Target> targets() {
        List<Target> out = new ArrayList<>();
        int top = Math.max(0, menu.slots.size() - 36);
        for (int i = 0; i < top; i++) {
            ItemStack stack = menu.slots.get(i).getItem();
            if (!stack.is(Items.PLAYER_HEAD)) continue;
            String name = ChatFormatting.stripFormatting(stack.getHoverName().getString()).trim();
            if (!name.isEmpty()) out.add(new Target(i, stack, name));
        }
        return out;
    }

    private Player player(String name) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        // The head's name can have a class or rank around it, so match the word that is a player's name
        String lower = name.toLowerCase(Locale.ROOT);
        for (Player p : level.players()) {
            String n = p.getName().getString().toLowerCase(Locale.ROOT);
            if (lower.equals(n) || lower.matches(".*\\b" + java.util.regex.Pattern.quote(n) + "\\b.*")) return p;
        }
        return null;
    }

    @Override
    public void tick() {
        // Hypixel closed its menu, after a leap for example
        var player = Minecraft.getInstance().player;
        if (player == null || player.containerMenu != menu) Minecraft.getInstance().gui.setScreen(null);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Settings s = Settings.get();
        g.fill(0, 0, width, height, 0xB0101018);
        g.centeredText(font, "Spirit Leap", width / 2, 8, 0xFF000000 | s.accentColor);
        spots.clear();
        List<Target> targets = targets();
        Target hovered = null;

        // The map, as big as fits above the row of names
        int size = Math.max(64, Math.min(height - 80, Math.min(width - 40, DungeonMap.SIZE * 3)));
        float scale = size / (float) DungeonMap.SIZE;
        int mapX = (width - size) / 2;
        int mapY = 24;
        MapItemSavedData data = DungeonMap.find(Minecraft.getInstance());
        if (data != null) {
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(mapX, mapY);
            pose.scale(scale, scale);
            DungeonMap.paint(g, data, 0, 0, true);
            pose.popMatrix();
        } else {
            g.fill(mapX, mapY, mapX + size, mapY + size, 0x60000000);
            g.centeredText(font, "No dungeon map in your hotbar", width / 2, mapY + size / 2 - 4, 0xFFAAAAAA);
        }

        // Each teammate's head where they are on the map
        for (Target t : targets) {
            Player p = player(t.name());
            float[] at = p == null ? null : DungeonMap.toMap(p.getX(), p.getZ());
            if (at == null || data == null) continue;
            int hx = mapX + Math.round(at[0] * scale) - 10;
            int hy = mapY + Math.round(at[1] * scale) - 10;
            Spot spot = new Spot(t, hx, hy, 20, 20);
            spots.add(spot);
            boolean over = Ui.over(mouseX, mouseY, hx, hy, 20, 20);
            if (over) hovered = t;
            g.fill(hx, hy, hx + 20, hy + 20, over ? 0xE0FFFFFF : 0xC0000000);
            g.item(t.head(), hx + 2, hy + 2);
            g.centeredText(font, t.name(), hx + 10, hy + 21, 0xFFFFFFFF);
        }

        // Every teammate in a row below, so you can leap even when they aren't on the map yet
        int each = 96;
        int rowW = targets.size() * each + Math.max(0, targets.size() - 1) * 6;
        int rx = (width - rowW) / 2;
        int ry = mapY + size + 10;
        for (Target t : targets) {
            boolean over = Ui.over(mouseX, mouseY, rx, ry, each, 24);
            if (over) hovered = t;
            Ui.card(g, rx, ry, each, 24, over);
            g.item(t.head(), rx + 4, ry + 4);
            g.text(font, font.plainSubstrByWidth(t.name(), each - 28), rx + 24, ry + 8, 0xFFFFFFFF, true);
            spots.add(new Spot(t, rx, ry, each, 24));
            rx += each + 6;
        }
        if (targets.isEmpty()) {
            g.centeredText(font, "Waiting for Hypixel's menu...", width / 2, ry + 8, 0xFFAAAAAA);
        }
        g.centeredText(font, "Click a teammate to leap to them. Esc to close.", width / 2, height - 12, 0xFF8A8A8A);
        if (hovered != null) g.setTooltipForNextFrame(font, hovered.head(), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0) {
            for (Spot spot : spots) {
                if (!Ui.over(event.x(), event.y(), spot.x(), spot.y(), spot.w(), spot.h())) continue;
                var mc = Minecraft.getInstance();
                if (mc.gameMode != null && mc.player != null) {
                    mc.gameMode.handleContainerInput(menu.containerId, spot.target().slot(), 0, ContainerInput.PICKUP, mc.player);
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public void onClose() {
        var player = Minecraft.getInstance().player;
        if (player != null) player.closeContainer();
        else super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
