package bluesskyblockclues.client;

import java.util.Locale;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

// Small shared Hypixel helpers: plain text, where you are, the action bar and the tab list footer
public class Hy {
    private static String actionBar = "";
    private static long actionBarAt;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) {
                actionBar = plain(message.getString());
                actionBarAt = System.currentTimeMillis();
            }
        });
    }

    static String plain(String s) {
        if (s == null) return "";
        String p = ChatFormatting.stripFormatting(s);
        return p == null ? "" : p.strip();
    }

    static String actionBar() {
        return System.currentTimeMillis() - actionBarAt < 5000 ? actionBar : "";
    }

    static boolean sidebarHas(String text) {
        for (String line : Markers.sidebar()) if (line.contains(text)) return true;
        return false;
    }

    static boolean inKuudra() {
        return sidebarHas("Kuudra");
    }

    static boolean onIsland(String name) {
        return Stats.area().toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT));
    }

    private static java.lang.reflect.Field footerField;

    // The text under the tab list, where Hypixel puts your Booster Cookie and God Potion
    static String footer() {
        try {
            Object tab = Minecraft.getInstance().gui.hud.getTabList();
            if (footerField == null) {
                footerField = tab.getClass().getDeclaredField("footer");
                footerField.setAccessible(true);
            }
            Object footer = footerField == null ? null : footerField.get(tab);
            return footer == null ? "" : plain(((Component) footer).getString());
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "";
        }
    }

    static String time(long millis) {
        long s = Math.max(0, millis / 1000);
        return s >= 60 ? s / 60 + "m " + s % 60 + "s" : s + "s";
    }

    static double number(String s) {
        s = s.replace(",", "").trim();
        double mult = 1;
        char last = s.isEmpty() ? ' ' : Character.toLowerCase(s.charAt(s.length() - 1));
        if (last == 'k') mult = 1e3;
        else if (last == 'm') mult = 1e6;
        else if (last == 'b') mult = 1e9;
        if (mult != 1) s = s.substring(0, s.length() - 1);
        try {
            return Double.parseDouble(s) * mult;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
