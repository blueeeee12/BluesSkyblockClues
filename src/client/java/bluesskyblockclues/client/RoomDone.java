package bluesskyblockclues.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

// A big NEXT in the middle of the screen when the last secret of a dungeon room is found
public class RoomDone {
    private static final Pattern SECRETS = Pattern.compile("(\\d+)/(\\d+) Secrets");
    private static final long SHOW_MS = 1500;
    private static int lastFound = -1, lastTotal = -1;
    private static long shownAt;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) return;
            Matcher m = SECRETS.matcher(ChatFormatting.stripFormatting(message.getString()));
            if (!m.find()) return;
            seen(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "room_done"), (g, delta) -> {
            long age = System.currentTimeMillis() - shownAt;
            if (!Settings.get().roomDoneNext || Hud.editing() || age > SHOW_MS) return;
            // Fades out over the last half second
            int alpha = (int) (255 * Math.min(1, (SHOW_MS - age) / 500.0));
            if (alpha < 8) return;
            int x = Hud.x("roomnext", g.guiWidth());
            int y = Hud.y("roomnext", g.guiHeight());
            Hud.scaled(g, "roomnext", x, y, () -> drawAt(g, x, y, alpha));
        });
    }

    // The word is drawn 4 times its normal size; the HUD mover's size goes on top of that
    static final int SCALE = 4;
    static final int WIDTH = 23 * SCALE;
    static final int HEIGHT = 8 * SCALE;

    static void drawAt(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int alpha) {
        var font = Minecraft.getInstance().font;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(SCALE, SCALE);
        g.text(font, "NEXT", (WIDTH / SCALE - font.width("NEXT")) / 2, 0, alpha << 24 | 0x55FF55, true);
        pose.popMatrix();
    }

    // Only the moment the count reaches the total, not rooms that were already done
    static void seen(int found, int total) {
        if (total > 0 && found >= total && total == lastTotal && lastFound >= 0 && lastFound < total) {
            shownAt = System.currentTimeMillis();
        }
        lastFound = found;
        lastTotal = total;
    }
}
