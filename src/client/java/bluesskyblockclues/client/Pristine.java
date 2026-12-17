package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

// Counts the "PRISTINE! You found ..." messages so you can see how often it procs and what it gives you
public class Pristine {
    private static final Pattern PROC = Pattern.compile("^PRISTINE! You found\\s+(.+?)\\s+x([\\d,]+)!?$");

    static final Activity activity = new Activity();

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && Settings.get().pristine
                    && onMessage(ChatFormatting.stripFormatting(message.getString()), System.currentTimeMillis())) {
                Settings.save();
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "pristine"), (graphics, delta) -> {
            if (Settings.get().pristine && !Hud.editing() && Minecraft.getInstance().player != null
                    && Settings.get().pristineProcs > 0) {
                Hud.draw(graphics, "pristine", Cache.lines("pristine", () -> lines(System.currentTimeMillis())));
            }
        });
    }

    static boolean onMessage(String text, long now) {
        Matcher m = PROC.matcher(text);
        if (!m.matches()) return false;
        Settings s = Settings.get();
        // The gem's own symbol comes before its name
        String name = m.group(1).replaceFirst("^[^A-Za-z]+", "");
        int amount = Integer.parseInt(m.group(2).replace(",", ""));
        if (s.pristineProcs == 0 || s.pristineStart == 0) s.pristineStart = now;
        s.pristineProcs++;
        activity.gain();
        s.pristineGems.merge(name, amount, Integer::sum);
        return true;
    }

    static List<String> lines(long now) {
        Settings s = Settings.get();
        int gems = s.pristineGems.values().stream().mapToInt(Integer::intValue).sum();
        List<String> lines = new ArrayList<>();
        lines.add(String.format("Pristine: %,d procs, %,d gems", s.pristineProcs, gems));
        if (activity.started()) {
            lines.add(String.format("  %,.0f procs/hr", activity.perHour(s.pristineProcs, now)));
            if (Activity.shown()) lines.add("  " + activity.line(now));
        }
        s.pristineGems.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(3)
                .forEach(e -> lines.add(String.format("  %,d %s", e.getValue(), e.getKey())));
        return lines;
    }

    static void reset() {
        Settings s = Settings.get();
        s.pristineProcs = 0;
        s.pristineStart = 0;
        s.pristineGems.clear();
        activity.reset();
    }
}
