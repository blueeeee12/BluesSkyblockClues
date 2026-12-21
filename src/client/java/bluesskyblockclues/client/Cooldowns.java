package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

// Item ability cooldowns. An item's abilities are read from its lore ("Ability: Ice Spray  RIGHT CLICK" and the
// "Cooldown: 5s" under it). A use is noticed from the action bar ("-50 Mana (Ice Spray)") or, for abilities that cost
// no mana, from the click. Cooldowns show on the item's hotbar slot, dark from the top like vanilla's, with a thin bar
// for a second ability such as the Hyperion's Wither Shield, and as a list on screen
public class Cooldowns {
    private static final Pattern COOLDOWN = Pattern.compile("^Cooldown: ([\\d.]+)s$");
    private static final Pattern ABILITY = Pattern.compile("^(?:Item )?Ability: (.+?)\\s+(RIGHT CLICK|LEFT CLICK|SNEAK RIGHT CLICK|SNEAK LEFT CLICK|SNEAK)$");
    private static final Pattern USED = Pattern.compile("-[\\d,]+ Mana \\((.+?)\\)");

    record Ability(String name, String click, double seconds) {}
    // When it was used and when it's ready again
    record Timer(String name, long start, long end) {}

    // By item (its uuid, or its name), then by ability name
    private static final Map<String, Map<String, Timer>> timers = new HashMap<>();
    private static boolean useDown, attackDown;

    // Abilities whose cooldown isn't in the lore, by ability name: { name of the timer, seconds }
    private static final Map<String, Object[]> EXTRA = Map.of(
            "Wither Impact", new Object[] {"Wither Shield", 10.0},
            "Implosion", new Object[] {"Wither Shield", 10.0},
            "Shadow Warp", new Object[] {"Wither Shield", 10.0});

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay || !Settings.get().cooldowns) return;
            Matcher m = USED.matcher(ChatFormatting.stripFormatting(message.getString()));
            var player = Minecraft.getInstance().player;
            if (player != null && m.find()) usedByName(player.getMainHandItem(), m.group(1));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.gui.screen() != null || !Settings.get().cooldowns) {
                useDown = attackDown = false;
                return;
            }
            boolean use = client.options.keyUse.isDown(), attack = client.options.keyAttack.isDown();
            boolean sneak = client.player.isShiftKeyDown();
            if (use && !useDown) clicked(client.player.getMainHandItem(), sneak ? "SNEAK RIGHT CLICK" : "RIGHT CLICK");
            if (attack && !attackDown) clicked(client.player.getMainHandItem(), sneak ? "SNEAK LEFT CLICK" : "LEFT CLICK");
            useDown = use;
            attackDown = attack;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "cooldowns"), (g, delta) -> {
            if (!Settings.get().cooldowns || Hud.editing()) return;
            drawHotbar(g);
            List<String> lines = lines();
            if (!lines.isEmpty()) Hud.draw(g, "cooldowns", lines);
        });
    }

    static String key(ItemStack stack) {
        String uuid = Outfit.uuid(stack);
        return uuid.isEmpty() ? Hy.plain(stack.getHoverName().getString()) : uuid;
    }

    // Every ability in an item's lore with its cooldown (abilities without one are left out)
    static List<Ability> abilities(ItemStack stack) {
        List<Ability> out = new ArrayList<>();
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return out;
        String name = null, click = null;
        for (var line : lore.lines()) {
            String text = Hy.plain(line.getString()).strip();
            Matcher a = ABILITY.matcher(text);
            if (a.matches()) {
                name = a.group(1).strip();
                click = a.group(2);
                continue;
            }
            Matcher c = COOLDOWN.matcher(text);
            if (c.matches() && name != null) {
                out.add(new Ability(name, click, Double.parseDouble(c.group(1))));
                name = null;
            }
        }
        return out;
    }

    private static void start(ItemStack stack, String name, double seconds) {
        long now = System.currentTimeMillis();
        var mine = timers.computeIfAbsent(key(stack), k -> new HashMap<>());
        Timer old = mine.get(name);
        if (old != null && old.end() > now) return;
        mine.put(name, new Timer(name, now, now + (long) (seconds * 1000)));
    }

    private static void extra(ItemStack stack, String ability) {
        Object[] extra = EXTRA.get(ability);
        if (extra == null) return;
        // Wither Shield comes with the scrolls, and its cooldown counts from the first use
        if (ability.equals("Wither Impact") || ability.equals("Implosion") || ability.equals("Shadow Warp")) {
            String all = String.valueOf(stack.get(DataComponents.LORE));
            if (!all.contains("Wither Impact")) return;
        }
        start(stack, (String) extra[0], (Double) extra[1]);
    }

    // The action bar named an ability: start its cooldown (and any that come with it)
    static void usedByName(ItemStack stack, String ability) {
        if (stack.isEmpty()) return;
        for (Ability a : abilities(stack)) if (a.name().equalsIgnoreCase(ability)) start(stack, a.name(), a.seconds());
        extra(stack, ability);
    }

    // A click with an item whose ability for that click costs no mana (mana ones wait for the action bar)
    private static void clicked(ItemStack stack, String click) {
        if (stack.isEmpty()) return;
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return;
        for (Ability a : abilities(stack)) {
            if (!a.click().equals(click) && !(click.startsWith("SNEAK ") && a.click().equals(click.substring(6)))) continue;
            if (!costsMana(stack, a.name())) start(stack, a.name(), a.seconds());
        }
    }

    private static boolean costsMana(ItemStack stack, String ability) {
        var lore = stack.get(DataComponents.LORE);
        boolean in = false;
        for (var line : lore.lines()) {
            String text = Hy.plain(line.getString()).strip();
            if (text.startsWith("Ability: ") || text.startsWith("Item Ability: ")) in = text.contains(ability);
            else if (in && text.startsWith("Mana Cost:")) return true;
            else if (in && text.startsWith("Cooldown:")) in = false;
        }
        return false;
    }

    // Kept for anything that tells a use directly
    static void used(ItemStack stack) {
        clicked(stack, "RIGHT CLICK");
    }

    private static void drawHotbar(GuiGraphicsExtractor g) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || timers.isEmpty()) return;
        long now = System.currentTimeMillis();
        int w = g.guiWidth(), h = g.guiHeight();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            var mine = timers.get(key(stack));
            if (mine == null) continue;
            List<Timer> active = new ArrayList<>();
            for (Timer t : mine.values()) if (t.end() > now) active.add(t);
            if (active.isEmpty()) continue;
            active.sort((a, b) -> Long.compare(b.end(), a.end()));
            int x = w / 2 - 90 + i * 20 + 2, y = h - 16 - 3;
            Timer main = active.get(0);
            float left = (main.end() - now) / (float) Math.max(1, main.end() - main.start());
            int cover = Math.round(16 * left);
            g.fill(x, y + 16 - cover, x + 16, y + 16, 0x7FFFFFFF);
            String secs = (main.end() - now) >= 10000 ? String.valueOf((main.end() - now) / 1000) : String.format(Locale.ROOT, "%.1f", (main.end() - now) / 1000.0);
            var font = mc.font;
            g.text(font, secs, x + 17 - font.width(secs), y + 9, 0xFFFFFFFF, true);
            // A second ability on the same item: a thin bar along the bottom
            if (active.size() > 1) {
                Timer second = active.get(1);
                float l2 = (second.end() - now) / (float) Math.max(1, second.end() - second.start());
                g.fill(x, y + 15, x + 16, y + 17, 0xFF202020);
                g.fill(x, y + 15, x + Math.round(16 * l2), y + 17, 0xFF55FFFF);
            }
        }
    }

    static List<String> lines() {
        long now = System.currentTimeMillis();
        List<String> out = new ArrayList<>();
        for (var mine : timers.values()) {
            mine.values().removeIf(t -> t.end() < now - 1500);
            for (Timer t : mine.values()) out.add(t.end() <= now ? t.name() + ": READY" : t.name() + ": " + String.format(Locale.ROOT, "%.1fs", (t.end() - now) / 1000.0));
        }
        timers.values().removeIf(Map::isEmpty);
        return out;
    }
}
