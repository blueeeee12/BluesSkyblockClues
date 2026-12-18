package bluesskyblockclues.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

// Health and mana bars, read from the numbers in the action bar ("1,234/2,000\u2764 ... 300/800\u270E Mana")
public class StatusBars {
    private static final Pattern HEALTH = Pattern.compile("([\\d,]+)/([\\d,]+)\\u2764");
    private static final Pattern MANA = Pattern.compile("([\\d,]+)/([\\d,]+)\\u270E");
    static final int WIDTH = 100, HEIGHT = 24;

    public static void init() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "bars"), (g, delta) -> {
            if (!Settings.get().statusBars || Hud.editing()) return;
            double[] v = read(Hy.actionBar());
            if (v == null) return;
            int x = Hud.x("bars", g.guiWidth()), y = Hud.y("bars", g.guiHeight());
            Hud.scaled(g, "bars", x, y, () -> drawAt(g, x, y, v));
        });
    }

    // { health, max health, mana, max mana }, a part -1 when the action bar doesn't show it
    static double[] read(String bar) {
        if (bar.isEmpty()) return null;
        double[] out = {-1, -1, -1, -1};
        Matcher h = HEALTH.matcher(bar);
        if (h.find()) { out[0] = Hy.number(h.group(1)); out[1] = Hy.number(h.group(2)); }
        Matcher m = MANA.matcher(bar);
        if (m.find()) { out[2] = Hy.number(m.group(1)); out[3] = Hy.number(m.group(2)); }
        return out[1] < 0 && out[3] < 0 ? null : out;
    }

    static void drawAt(GuiGraphicsExtractor g, int x, int y, double[] v) {
        bar(g, x, y, v[0], v[1], 0xFFDD3333, "\u2764");
        bar(g, x, y + 12, v[2], v[3], 0xFF3366FF, "\u270E");
    }

    private static void bar(GuiGraphicsExtractor g, int x, int y, double now, double most, int color, String icon) {
        if (most <= 0) return;
        var font = Minecraft.getInstance().font;
        g.fill(x, y, x + WIDTH, y + 10, 0xA0000000);
        // Over the top, like absorption or overflow mana, shows as a lighter part
        g.fill(x + 1, y + 1, x + 1 + (int) ((WIDTH - 2) * Math.min(1, now / most)), y + 9, color);
        String text = icon + " " + Prices.coins(now) + "/" + Prices.coins(most);
        g.centeredText(font, text, x + WIDTH / 2, y + 1, 0xFFFFFFFF);
    }
}
