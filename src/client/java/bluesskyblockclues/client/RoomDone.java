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
            if (!Settings.get().roomDoneNext || age > SHOW_MS) return;
            var mc = Minecraft.getInstance();
            int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
            // Fades out over the last half second
            int alpha = (int) (255 * Math.min(1, (SHOW_MS - age) / 500.0));
            if (alpha < 8) return;
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(w / 2f, h / 2f - 50);
            pose.scale(5, 5);
            g.centeredText(mc.font, "NEXT", 0, -4, alpha << 24 | 0x55FF55);
            pose.popMatrix();
        });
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
