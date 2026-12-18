package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;

// Booster Cookie and God Potion time left, from the tab list footer, with a warning when either is about to run out
public class Buffs {
    private static final Pattern COOKIE = Pattern.compile("Cookie Buff\\s+(.+?)(?:\\s{2,}|\\n|$)");
    private static final Pattern GOD = Pattern.compile("You have a God Potion active! ([\\d:]+)");
    private static String cookie = "", god = "";
    private static boolean warnedCookie, warnedGod;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.player.tickCount % 40 != 0 || !Settings.get().buffs) return;
            read(Hy.footer());
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "buffs"), (g, delta) -> {
            if (!Settings.get().buffs || Hud.editing() || cookie.isEmpty() && god.isEmpty()) return;
            List<String> lines = new ArrayList<>();
            if (!cookie.isEmpty()) lines.add("Cookie: " + cookie);
            if (!god.isEmpty()) lines.add("God Potion: " + god);
            Hud.draw(g, "buffs", lines);
        });
    }

    static void read(String footer) {
        Matcher c = COOKIE.matcher(footer);
        cookie = c.find() ? c.group(1).strip() : "";
        Matcher p = GOD.matcher(footer);
        god = p.find() ? p.group(1) : "";
        boolean cookieLow = cookie.startsWith("Not active") || !cookie.contains("d") && !cookie.isEmpty();
        if (cookieLow && !warnedCookie) {
            warnedCookie = true;
            Alerts.show("cookie", cookie.startsWith("Not") ? "NO BOOSTER COOKIE" : "COOKIE ENDS SOON: " + cookie, 0xFFAA00, 4000);
        } else if (!cookieLow) warnedCookie = false;
        boolean godLow = !god.isEmpty() && god.chars().filter(ch -> ch == ':').count() <= 1;
        if (godLow && !warnedGod) {
            warnedGod = true;
            Alerts.show("god", "GOD POTION ENDS SOON: " + god, 0xFFAA00, 4000);
        } else if (!godLow) warnedGod = false;
    }

    static String cookieForTest() { return cookie; }
    static String godForTest() { return god; }
}
