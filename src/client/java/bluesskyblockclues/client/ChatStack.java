package bluesskyblockclues.client;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;

// Identical messages in a row become one line with a count, like "Your Implosion hit 3 enemies (x5)"
public class ChatStack {
    private static String lastText;
    private static Component lastShown;
    private static int count;

    // Called as each message is added; removes the copy above it and returns the line to show
    public static Component stack(Component message, List<GuiMessage> all, List<GuiMessage.Line> lines) {
        if (!Settings.get().chatStack) return message;
        String text = message.getString();
        // Blank lines and dividers are part of bigger messages, so they're left alone
        if (text.isBlank() || text.chars().distinct().count() <= 2) {
            lastText = null;
            return message;
        }
        GuiMessage newest = all.isEmpty() ? null : all.get(0);
        if (newest != null && text.equals(lastText) && newest.content() == lastShown) {
            all.remove(0);
            lines.removeIf(line -> line.parent() == newest);
            count++;
            lastShown = message.copy().append(Component.literal(" (x" + count + ")").withStyle(ChatFormatting.GRAY));
            return lastShown;
        }
        lastText = text;
        count = 1;
        lastShown = message;
        return message;
    }
}
