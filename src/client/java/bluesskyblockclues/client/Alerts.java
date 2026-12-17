package bluesskyblockclues.client;

import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

// Big warning text in the middle of the screen, for the slayer and dungeon helpers
public class Alerts {
    private record Alert(String text, int rgb, long until) {}

    private static final Map<String, Alert> active = new LinkedHashMap<>();

    public static void init() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "alerts"),
                (graphics, delta) -> draw(graphics));
    }

    // Showing the same key again replaces its text and restarts its time
    static void show(String key, String text, int rgb, long millis) {
        active.put(key, new Alert(text, rgb, System.currentTimeMillis() + millis));
    }

    static void clear(String key) {
        active.remove(key);
    }

    static void clearAll() {
        active.clear();
    }

    static java.util.List<String> texts() {
        return active.values().stream().map(Alert::text).toList();
    }

    private static void draw(GuiGraphicsExtractor graphics) {
        if (active.isEmpty() || Minecraft.getInstance().player == null) return;
        long now = System.currentTimeMillis();
        active.values().removeIf(alert -> alert.until() < now);
        var font = Minecraft.getInstance().font;
        int y = graphics.guiHeight() / 3;
        int cx = graphics.guiWidth() / 2;
        for (Alert alert : active.values()) {
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(cx, y);
            pose.scale(2.5f, 2.5f);
            graphics.text(font, alert.text(), -font.width(alert.text()) / 2, 0, 0xFF000000 | alert.rgb(), true);
            pose.popMatrix();
            y += 26;
        }
    }
}
