package bluesskyblockclues.client;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Mth;

// Turns a typed name into styled text. Codes start with &: &0 to &f are the Minecraft colors, &l bold, &o italic,
// &n underline, &m strikethrough, &k scrambled, &z a rainbow that moves, &#ff8800 any color, and &r back to plain
public class NameFormat {
    public static final String HELP = "&l bold  &o italic  &n underline  &m strike  &k scramble  &z rainbow  &#ff8800 any color  &r plain";

    public static Component parse(String text) {
        MutableComponent out = Component.empty();
        Style style = Style.EMPTY.withItalic(false);
        boolean rainbow = false;
        StringBuilder run = new StringBuilder();
        int letter = 0;
        long now = System.currentTimeMillis();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '&' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                Style next = style;
                boolean known = true;
                if (code == '#' && i + 8 <= text.length() && text.substring(i + 2, i + 8).matches("[0-9a-fA-F]{6}")) {
                    next = plain(style).withColor(TextColor.fromRgb(Integer.parseInt(text.substring(i + 2, i + 8), 16)));
                    rainbow = false;
                    flush(out, run, style);
                    style = next;
                    i += 7;
                    continue;
                }
                net.minecraft.ChatFormatting format = net.minecraft.ChatFormatting.getByCode(code);
                if (format != null && TextColor.fromLegacyFormat(format) != null) {
                    next = plain(style).withColor(format);
                    rainbow = false;
                } else if (code == 'l') next = style.withBold(true);
                else if (code == 'o') next = style.withItalic(true);
                else if (code == 'n') next = style.withUnderlined(true);
                else if (code == 'm') next = style.withStrikethrough(true);
                else if (code == 'k') next = style.withObfuscated(true);
                else if (code == 'r') {
                    next = Style.EMPTY.withItalic(false);
                    rainbow = false;
                } else if (code == 'z') {
                    flush(out, run, style);
                    rainbow = true;
                    i++;
                    continue;
                } else known = false;
                if (known) {
                    flush(out, run, style);
                    style = next;
                    i++;
                    continue;
                }
            }
            if (rainbow) {
                // Each letter a step along the rainbow, and the whole thing drifts over time
                float hue = ((letter * 0.07f - (now % 2500) / 2500f) % 1 + 1) % 1;
                out.append(Component.literal(String.valueOf(c)).setStyle(style.withColor(Mth.hsvToRgb(hue, 0.8f, 1) & 0xFFFFFF)));
                letter++;
            } else {
                run.append(c);
            }
        }
        flush(out, run, style);
        return out;
    }

    // A new color clears bold and the rest, like it does in Minecraft
    private static Style plain(Style style) {
        return Style.EMPTY.withItalic(false);
    }

    private static void flush(MutableComponent out, StringBuilder run, Style style) {
        if (run.isEmpty()) return;
        out.append(Component.literal(run.toString()).setStyle(style));
        run.setLength(0);
    }
}
