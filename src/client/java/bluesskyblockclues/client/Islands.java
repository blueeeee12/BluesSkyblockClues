package bluesskyblockclues.client;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Island helpers: Garden visitors (what their request costs against the copper), pests and Jacob's contests,
// the Rift timer, and the Carnival's Zombie Shootout
public class Islands {
    private static final Pattern ALIVE = Pattern.compile("Alive: (\\d+)");
    private static final Pattern PLOTS = Pattern.compile("Plots: (.+)");
    private static final Pattern COPPER = Pattern.compile("\\+([\\d,]+) Copper");
    private static final Pattern RIFT = Pattern.compile("(?:(\\d+)m\\s*)?(?:(\\d+)s\\s*)?\\u0444 Left");
    private static final List<Entity> pests = new ArrayList<>();
    private static final List<Zombie> zombies = new ArrayList<>();
    private static boolean riftWarned;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Islands::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(c -> draw());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "garden"), (g, delta) -> {
            if (!Settings.get().gardenHud || Hud.editing() || !Hy.onIsland("Garden")) return;
            Hud.draw(g, "garden", gardenLines());
        });
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?> chest) {
                ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
                    if (Settings.get().gardenVisitors) visitor(chest, g);
                });
            }
        });
    }

    static String jacob(ZonedDateTime now) {
        int minute = now.getMinute(), second = now.getSecond();
        int intoHour = minute * 60 + second;
        int start = 15 * 60, end = 35 * 60;
        if (intoHour >= start && intoHour < end) return "Jacob's contest: on, " + Hy.time((end - intoHour) * 1000L) + " left";
        int until = intoHour < start ? start - intoHour : 3600 - intoHour + start;
        return "Jacob's contest in " + Hy.time(until * 1000L);
    }

    static List<String> gardenLines() {
        List<String> out = new ArrayList<>();
        var mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            for (String line : Cache.tab(mc.getConnection())) {
                Matcher a = ALIVE.matcher(line);
                if (a.find()) out.add("Pests: " + a.group(1));
                Matcher p = PLOTS.matcher(line);
                if (p.find()) out.add("  in plots " + p.group(1).strip());
            }
        }
        out.add(jacob(ZonedDateTime.now()));
        return out;
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null || client.player.tickCount % 10 != 0) return;
        Settings s = Settings.get();
        pests.clear();
        zombies.clear();
        if (s.pestOutline && Hy.onIsland("Garden")) {
            for (var e : client.level.entitiesForRendering()) {
                if (e instanceof ArmorStand stand && stand.getCustomName() != null && stand.getCustomName().getString().contains("\u0D60")) {
                    Entity mob = MobGlow.mobUnder(client, stand);
                    if (mob != null) pests.add(mob);
                }
            }
        }
        if (s.riftWarn && Hy.onIsland("Rift")) {
            for (String line : Markers.sidebar()) {
                Matcher m = RIFT.matcher(line);
                if (!m.find() || m.group(1) == null && m.group(2) == null) continue;
                int left = (m.group(1) == null ? 0 : Integer.parseInt(m.group(1)) * 60) + (m.group(2) == null ? 0 : Integer.parseInt(m.group(2)));
                if (left <= 60 && !riftWarned) {
                    riftWarned = true;
                    Alerts.show("rift", "RIFT TIME: " + left + "s LEFT", 0xFF55FF, 4000);
                } else if (left > 90) riftWarned = false;
            }
        }
        if (s.carnival && (Hy.sidebarHas("Zombie Shootout") || Hy.plain(client.player.getMainHandItem().getHoverName().getString()).contains("Carnival"))) {
            for (var e : client.level.entitiesForRendering()) {
                if (e instanceof Zombie z && z.isAlive() && z.distanceToSqr(client.player) < 50 * 50) zombies.add(z);
            }
        }
    }

    private static void draw() {
        for (Entity pest : pests) if (!pest.isRemoved()) Glow.outline(pest, pest.getBoundingBox().inflate(0.1), 0xFF55FF55, true);
        for (Zombie z : zombies) {
            ItemStack helmet = z.getItemBySlot(EquipmentSlot.HEAD);
            int color = helmet.is(Items.DIAMOND_HELMET) ? 0xFF55FFFF : helmet.is(Items.GOLDEN_HELMET) ? 0xFFFFAA00
                    : helmet.is(Items.IRON_HELMET) ? 0xFFFFFFFF : 0xFFAA7744;
            if (!z.isRemoved()) Glow.outline(z, z.getBoundingBox().inflate(0.05), color, true);
        }
    }

    // A Garden visitor's offer: what the items they want cost to buy, against the copper you get
    private static void visitor(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        var slots = screen.getMenu().slots;
        for (int i = 0; i < Math.max(0, slots.size() - 36); i++) {
            ItemStack stack = slots.get(i).getItem();
            if (!Hy.plain(stack.getHoverName().getString()).equals("Accept Offer")) continue;
            var lore = stack.get(DataComponents.LORE);
            if (lore == null) return;
            List<String> lines = new ArrayList<>();
            for (var l : lore.lines()) lines.add(Hy.plain(l.getString()));
            double[] r = offer(lines);
            List<String> out = new ArrayList<>();
            out.add("Cost to buy: " + Prices.coins(r[0]) + (r[2] > 0 ? " (" + (int) r[2] + " unpriced)" : ""));
            if (r[1] > 0) out.add("Copper: " + (int) r[1] + "  (" + Prices.coins(r[0] / r[1]) + " coins each)");
            var font = Minecraft.getInstance().font;
            int w = 0;
            for (String l : out) w = Math.max(w, font.width(l));
            int x = ScreenPos.get(screen, "leftPos") + ScreenPos.get(screen, "imageWidth") + 4;
            if (x + w + 8 > g.guiWidth()) x = Math.max(0, ScreenPos.get(screen, "leftPos") - w - 12);
            int y = ScreenPos.get(screen, "topPos");
            g.fill(x, y, x + w + 8, y + out.size() * 10 + 6, 0xF0101018);
            for (int k = 0; k < out.size(); k++) g.text(font, out.get(k), x + 4, y + 4 + k * 10, 0xFFFFFFFF, true);
            return;
        }
    }

    // { coins to buy what's asked, copper given, items that couldn't be priced }
    static double[] offer(List<String> lore) {
        double cost = 0, copper = 0, unknown = 0;
        int at = lore.indexOf("Items Required:");
        for (int i = at + 1; at >= 0 && i < lore.size() && !lore.get(i).isBlank(); i++) {
            String line = lore.get(i).strip();
            Matcher m = Pattern.compile("^(.+?)(?: x([\\d,]+))?$").matcher(line);
            if (!m.matches()) continue;
            String id = ChestProfit.idFor(m.group(1).strip());
            int count = m.group(2) == null ? 1 : Integer.parseInt(m.group(2).replace(",", ""));
            double[] market = id == null ? null : Prices.bazaar.get(id);
            if (market == null || market[0] <= 0) unknown++;
            else cost += market[0] * count;
        }
        for (String line : lore) {
            Matcher c = COPPER.matcher(line);
            if (c.find()) copper += Hy.number(c.group(1));
        }
        return new double[] {cost, copper, unknown};
    }
}
