package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.Identifier;

// Foraging rates from what Hypixel already tells you: the Tree Gift messages and the Foraging XP in the action bar.
// It only listens to chat, so it costs nothing while you aren't foraging
public class Foraging {
    private static final Pattern XP = Pattern.compile("\\+([\\d,.]+) Foraging \\(");
    private static final long SHOWN = 300_000;

    private static int gifts;
    private static double xp;
    private static long last;
    static final Activity activity = new Activity();

    static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!Settings.get().foraging) return;
            onMessage(ChatFormatting.stripFormatting(message.getString()).trim(), overlay);
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "foraging"), (graphics, delta) -> {
            if (Settings.get().foraging && !Hud.editing() && System.currentTimeMillis() - last < SHOWN) {
                Hud.draw(graphics, "foraging", Cache.lines("foraging", Foraging::lines));
            }
        });
    }

    static void onMessage(String text, boolean overlay) {
        if (overlay) {
            Matcher m = XP.matcher(text);
            if (m.find()) {
                try {
                    gained(Double.parseDouble(m.group(1).replace(",", "")), 0);
                } catch (NumberFormatException e) {
                    // Not a number after all
                }
            }
        } else if (text.toUpperCase(Locale.ROOT).contains("TREE GIFT") && !text.contains(": ")) {
            // Player chat has "name: message", Hypixel's own messages don't
            gained(0, 1);
        }
    }

    private static void gained(double addXp, int addGifts) {
        last = System.currentTimeMillis();
        activity.gain();
        xp += addXp;
        gifts += addGifts;
    }

    private static List<String> lines() {
        List<String> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        out.add("Tree gifts: " + gifts + (gifts > 0 ? " (" + Math.round(activity.perHour(gifts, now)) + "/h)" : ""));
        out.add("Foraging XP: " + Prices.coins(xp) + (xp > 0 ? " (" + Prices.coins(activity.perHour(xp, now)) + "/h)" : ""));
        if (Activity.shown()) out.add(activity.line(now));
        return out;
    }

    static void reset() {
        gifts = 0;
        xp = 0;
        activity.reset();
        last = 0;
    }

    static List<String> sample() {
        return List.of("Tree gifts: 37 (210/h)", "Foraging XP: 123,456 (45,000/h)", "Time: 10:34");
    }

    // For testing
    static int gifts() { return gifts; }
    static double xp() { return xp; }
}
