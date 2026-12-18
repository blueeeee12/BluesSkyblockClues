package bluesskyblockclues.client;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.ArmorStand;

// A health bar for the strongest mob near you, read from its name tag, and your damage per second from the
// damage numbers Hypixel floats when you hit something
public class BossBar {
    private static final Pattern HP = Pattern.compile("(?:^|\\s)([\\d.,]+[kKmMbB]?)(?:/([\\d.,]+[kKmMbB]?))?\\u2764");
    private static final Pattern DAMAGE = Pattern.compile("^[\\u2727\\u2728\\u272F\\u2764\\u2694\\u2620\\u262C\\u2E15\\u273A\\u2741\\u2742\\u00B7+\\-\\s]*([\\d,]{1,15})[\\u2727\\u2728\\u272F\\u2764\\u2694\\u2620\\u262C\\u2E15\\u273A\\u2741\\u2742\\u00B7+\\-\\s]*$");
    static final int WIDTH = 140, HEIGHT = 18;

    private static String name = "";
    private static double hp, max;
    private record Hit(long at, double amount) {}
    private static final Deque<Hit> hits = new ArrayDeque<>();
    private static final Set<Integer> counted = new HashSet<>();

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(BossBar::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "bosshp"), (g, delta) -> {
            if (Hud.editing()) return;
            Settings s = Settings.get();
            int x = Hud.x("bosshp", g.guiWidth()), y = Hud.y("bosshp", g.guiHeight());
            if (s.bossHp && !name.isEmpty()) Hud.scaled(g, "bosshp", x, y, () -> drawAt(g, x, y, name, hp, max));
            if (s.dps && !hits.isEmpty()) Hud.draw(g, "dps", List.of("DPS: " + Prices.coins(dps())));
        });
    }

    static void drawAt(GuiGraphicsExtractor g, int x, int y, String label, double now, double most) {
        var font = Minecraft.getInstance().font;
        g.fill(x, y, x + WIDTH, y + HEIGHT, 0xA0000000);
        double pct = most > 0 ? Math.clamp(now / most, 0, 1) : 1;
        g.fill(x + 2, y + 11, x + 2 + (int) ((WIDTH - 4) * pct), y + 16, 0xFFDD3333);
        String text = label + "  " + compact(now) + (most > 0 ? "/" + compact(most) : "");
        g.text(font, font.plainSubstrByWidth(text, WIDTH - 4), x + 2, y + 2, 0xFFFFFFFF, true);
    }

    private static String compact(double v) {
        if (v >= 1e9) return String.format("%.1fB", v / 1e9);
        if (v >= 1e6) return String.format("%.1fM", v / 1e6);
        if (v >= 1e3) return String.format("%.0fk", v / 1e3);
        return String.valueOf(Math.round(v));
    }

    static double dps() {
        long now = System.currentTimeMillis();
        while (!hits.isEmpty() && now - hits.peekFirst().at() > 5000) hits.pollFirst();
        return hits.stream().mapToDouble(Hit::amount).sum() / 5.0;
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null) return;
        Settings s = Settings.get();
        if (!s.bossHp && !s.dps) return;
        String bestName = "";
        double bestMax = 0, bestHp = 0;
        long now = System.currentTimeMillis();
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || stand.getCustomName() == null) continue;
            String text = Hy.plain(stand.getCustomName().getString());
            if (s.dps && !counted.contains(stand.getId()) && stand.distanceToSqr(client.player) < 20 * 20) {
                Matcher d = DAMAGE.matcher(text);
                if (d.matches() && stand.tickCount < 5) {
                    counted.add(stand.getId());
                    hits.add(new Hit(now, Hy.number(d.group(1))));
                }
            }
            if (!s.bossHp || stand.distanceToSqr(client.player) > 30 * 30) continue;
            Matcher m = HP.matcher(text);
            if (!m.find()) continue;
            double cur = Hy.number(m.group(1));
            double most = m.group(2) == null ? cur : Hy.number(m.group(2));
            if (most > bestMax && most >= 1_000_000) {
                bestMax = most;
                bestHp = cur;
                bestName = MobGlow.baseName(text).isEmpty() ? text.substring(0, Math.max(0, m.start())).strip() : MobGlow.baseName(text);
            }
        }
        name = bestName;
        hp = bestHp;
        max = bestMax == bestHp && bestName.isEmpty() ? 0 : bestMax;
        if (counted.size() > 500) counted.clear();
    }

    static boolean damageForTest(String text) {
        return DAMAGE.matcher(text).matches();
    }
}
