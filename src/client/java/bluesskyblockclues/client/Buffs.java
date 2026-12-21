package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;

// Booster Cookie and God Potion time left, with a warning when either is about to run out. The tab list footer gives the
// cookie's time; a menu showing the cookie (the SkyBlock Menu) gives it to the second. The time counts down from the
// best reading, shown with days, hours and minutes as needed
public class Buffs {
    private static final Pattern COOKIE = Pattern.compile("Cookie Buff\\s*\\n?\\s*([^\\n]*)");
    private static final Pattern GOD = Pattern.compile("You have a God Potion active! ([\\d:]+)");
    private static final Pattern UNIT = Pattern.compile("(?i)(\\d+)\\s*(days?|d|hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)\\b");
    private static String cookie = "", god = "";
    private static boolean warnedCookie, warnedGod;
    // When the cookie runs out, and how exact that is in seconds; 0 when not known
    private static long cookieEnd;
    private static long cookieExact = Long.MAX_VALUE;
    private static boolean cookieOff;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.player.tickCount % 40 != 0 || !Settings.get().buffs) return;
            if (client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> menu) readMenu(menu);
            read(Hy.footer());
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "buffs"), (g, delta) -> {
            if (!Settings.get().buffs || Hud.editing() || cookie.isEmpty() && god.isEmpty()) return;
            List<String> lines = new ArrayList<>();
            if (!cookie.isEmpty()) lines.add("Cookie: " + cookieText());
            if (!god.isEmpty()) lines.add("God Potion: " + god);
            Hud.draw(g, "buffs", lines);
        });
    }

    // Seconds in a time like "4d 6h 26m" or "3 Days", and the smallest unit it gave; null when it has none
    static long[] seconds(String text) {
        Matcher m = UNIT.matcher(text);
        long total = 0, smallest = 0;
        boolean any = false;
        while (m.find()) {
            any = true;
            long n = Long.parseLong(m.group(1));
            char unit = Character.toLowerCase(m.group(2).charAt(0));
            long size = unit == 'd' ? 86400 : unit == 'h' ? 3600 : unit == 'm' ? 60 : 1;
            total += n * size;
            smallest = smallest == 0 ? size : Math.min(smallest, size);
        }
        return any ? new long[] {total, smallest} : null;
    }

    // A new reading: kept unless what's known already is more exact and still fits it
    private static void reading(long[] time) {
        long now = System.currentTimeMillis();
        long end = now + time[0] * 1000;
        boolean fits = cookieEnd >= end && cookieEnd < end + time[1] * 1000;
        if (time[1] <= cookieExact || !fits) {
            cookieEnd = end;
            cookieExact = time[1];
        }
    }

    static String format(long secs) {
        if (secs <= 0) return "0m";
        long d = secs / 86400, h = secs % 86400 / 3600, m = secs % 3600 / 60, s = secs % 60;
        if (d > 0) return d + "d " + h + "h " + m + "m";
        if (h > 0) return h + "h " + m + "m";
        if (m > 0) return m + "m " + s + "s";
        return s + "s";
    }

    static String cookieText() {
        if (cookieOff || cookieEnd == 0) return cookie;
        return format((cookieEnd - System.currentTimeMillis()) / 1000);
    }

    private static void readMenu(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> menu) {
        for (var slot : menu.getMenu().slots) {
            var stack = slot.getItem();
            if (stack.isEmpty() || !stack.getHoverName().getString().contains("Booster Cookie")) continue;
            var lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
            if (lore == null) continue;
            for (var line : lore.lines()) {
                String text = net.minecraft.ChatFormatting.stripFormatting(line.getString());
                if (!text.matches("(?i).*(duration|time left|expires|remaining).*")) continue;
                long[] time = seconds(text);
                if (time != null) reading(time);
            }
        }
    }

    static void read(String footer) {
        Matcher c = COOKIE.matcher(footer);
        cookie = c.find() ? c.group(1).strip() : "";
        cookieOff = cookie.startsWith("Not active");
        long[] time = cookieOff ? null : seconds(cookie);
        if (time != null) reading(time);
        if (cookie.isEmpty() || cookieOff) cookieEnd = 0;
        long left = cookieEnd == 0 ? -1 : (cookieEnd - System.currentTimeMillis()) / 1000;
        boolean cookieLow = cookieOff || left >= 0 && left < 86400;
        if (cookieLow && !warnedCookie) {
            warnedCookie = true;
            Alerts.show("cookie", cookieOff ? "NO BOOSTER COOKIE" : "COOKIE ENDS SOON: " + cookieText(), 0xFFAA00, 4000);
        } else if (!cookieLow) warnedCookie = false;
        Matcher p = GOD.matcher(footer);
        god = p.find() ? p.group(1) : "";
        boolean godLow = !god.isEmpty() && god.chars().filter(ch -> ch == ':').count() <= 1;
        if (godLow && !warnedGod) {
            warnedGod = true;
            Alerts.show("god", "GOD POTION ENDS SOON: " + god, 0xFFAA00, 4000);
        } else if (!godLow) warnedGod = false;
    }

    static String cookieForTest() { return cookieText(); }
    static String godForTest() { return god; }
}
