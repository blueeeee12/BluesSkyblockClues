package bluesskyblockclues.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

// The look shared by the pop-up menus, following the main menu's colors and shape
public class Ui {
    public static final int HEADER = 26;
    public static final int PLAIN = 0;
    public static final int ON = 1;
    public static final int DANGER = 2;

    public static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    public static void box(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        SettingsScreen.rounded(graphics, x, y, w, h, color);
    }

    public static void panel(GuiGraphicsExtractor graphics, int x, int y, int w, int h, String title) {
        Settings s = Settings.get();
        Font font = Minecraft.getInstance().font;
        frame(graphics, x, y, w, h, s.menuOpacity * 255 / 100 << 24 | s.panelColor);
        graphics.fillGradient(x + 1, y + 4, x + w - 1, y + HEADER - 2, 0x38000000 | s.accentColor, s.accentColor);
        graphics.fill(x + 8, y + HEADER - 2, x + w - 8, y + HEADER - 1, 0x60000000 | s.accentColor);
        box(graphics, x + 9, y + 8, 10, 10, 0xFF000000 | s.accentColor);
        box(graphics, x + 12, y + 11, 4, 4, 0xFF000000 | s.panelColor);
        graphics.text(font, title, x + 24, y + 9, 0xFF000000 | s.textColor, true);
    }

    // A menu's body: a soft shadow that fades out, a one-pixel border, then the panel
    public static void frame(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        Settings s = Settings.get();
        if (s.menuShadow) {
            int step = Math.max(1, (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale()));
            for (int i = 6; i >= 1; i--) SettingsScreen.rounded(graphics, x, y + 2, w, h, (0x0C - i) << 24, i * step);
        }
        if (s.menuBorder) SettingsScreen.rounded(graphics, x, y, w, h, 0x90000000 | Colors.rgb("menuBorder"), 1);
        box(graphics, x, y, w, h, color);
    }

    // A card behind a row or a slot
    public static void card(GuiGraphicsExtractor graphics, int x, int y, int w, int h, boolean lit) {
        box(graphics, x, y, w, h, (lit ? 0x24000000 : 0x10000000) | Colors.rgb("menuRow"));
    }

    public static void button(GuiGraphicsExtractor graphics, int x, int y, int w, int h, String label,
                              int style, int mouseX, int mouseY) {
        Settings s = Settings.get();
        Font font = Minecraft.getInstance().font;
        boolean hover = over(mouseX, mouseY, x, y, w, h);
        int color = style == ON ? 0xFF000000 | s.accentColor
                : style == DANGER ? 0xFFB03A48
                : 0xFF000000 | Colors.rgb("menuOff");
        box(graphics, x, y, w, h, color);
        if (hover) box(graphics, x, y, w, h, 0x28FFFFFF);
        graphics.centeredText(font, font.plainSubstrByWidth(label, w - 4), x + w / 2, y + (h - 8) / 2,
                0xFF000000 | s.textColor);
    }

    // The background for a text box that has its own border turned off
    public static void field(GuiGraphicsExtractor graphics, int x, int y, int w, int h, boolean focused) {
        Settings s = Settings.get();
        if (focused) box(graphics, x - 1, y - 1, w + 2, h + 2, 0xC0000000 | s.accentColor);
        box(graphics, x, y, w, h, 0xFF000000 | Colors.rgb("menuBox"));
    }

    // A menu's title as text you can match: no color codes, and none of the private-use characters Hypixel puts in
    // titles to draw its own menu backgrounds with a resource pack font
    public static String title(net.minecraft.network.chat.Component title) {
        String plain = net.minecraft.ChatFormatting.stripFormatting(title.getString());
        if (plain == null) return "";
        StringBuilder out = new StringBuilder(plain.length());
        plain.codePoints().forEach(c -> {
            int type = Character.getType(c);
            if (type != Character.PRIVATE_USE && type != Character.UNASSIGNED && type != Character.FORMAT
                    && type != Character.SURROGATE) out.appendCodePoint(c);
        });
        return out.toString().replaceAll("\\s+", " ").trim();
    }
}
