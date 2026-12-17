package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

// Your open Bazaar orders, kept from the messages Hypixel sends when you place, fill and claim them.
// Orders from before the mod saw them aren't known
public class BazaarOrders {
    private static final Pattern SETUP = Pattern.compile("^\\[Bazaar\\] (Buy Order|Sell Offer) Setup! ([\\d,]+)x (.+) for [\\d,.]+ coins\\.?$");
    private static final Pattern FILLED = Pattern.compile("^\\[Bazaar\\] Your (Buy Order|Sell Offer) for ([\\d,]+)x (.+) was filled!.*$");
    private static final Pattern CLAIMED = Pattern.compile("^\\[Bazaar\\] Claimed (.+)$");
    private static final Pattern CANCELLED = Pattern.compile("^\\[Bazaar\\] Cancelled!(.*)$");
    // Each is "type|amount|item|filled" so they can be saved as they are
    private static final int MOST = 28;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && Settings.get().bazaar) {
                if (onMessage(ChatFormatting.stripFormatting(message.getString()))) Settings.save();
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "bazaar"), (graphics, delta) -> {
            if (Settings.get().bazaar && !Hud.editing() && Minecraft.getInstance().player != null
                    && !Settings.get().bazaarOrders.isEmpty()) {
                Hud.draw(graphics, "bazaar", Cache.lines("bazaar", BazaarOrders::lines));
            }
        });
    }

    static List<String> lines() {
        List<String> lines = new ArrayList<>();
        lines.add("Bazaar orders (" + Settings.get().bazaarOrders.size() + ")");
        for (String order : Settings.get().bazaarOrders) {
            String[] part = order.split("\\|", 4);
            boolean buy = part[0].equals("Buy Order");
            lines.add((part[3].equals("1") ? "DONE " : "") + (buy ? "Buy " : "Sell ") + part[1] + "x " + part[2]
                    + (part[3].equals("1") ? "  claim it" : ""));
        }
        return lines;
    }

    // Returns true if the orders changed
    static boolean onMessage(String text) {
        List<String> orders = Settings.get().bazaarOrders;
        Matcher m = SETUP.matcher(text);
        if (m.matches()) {
            orders.add(m.group(1) + "|" + m.group(2).replace(",", "") + "|" + m.group(3) + "|0");
            while (orders.size() > MOST) orders.removeFirst();
            return true;
        }
        m = FILLED.matcher(text);
        if (m.matches()) {
            int at = find(orders, m.group(1), m.group(3), "0");
            if (at >= 0) orders.set(at, mark(orders.get(at)));
            else orders.add(m.group(1) + "|" + m.group(2).replace(",", "") + "|" + m.group(3) + "|1");
            var player = Minecraft.getInstance().player;
            if (player != null && Settings.get().bazaarSound) player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0f, 1.2f);
            return true;
        }
        m = CLAIMED.matcher(text);
        if (m.matches()) return remove(orders, m.group(1), "1");
        m = CANCELLED.matcher(text);
        return m.matches() && remove(orders, m.group(1), "0");
    }

    private static String mark(String order) {
        return order.substring(0, order.length() - 1) + "1";
    }

    private static int find(List<String> orders, String type, String item, String filled) {
        for (int i = 0; i < orders.size(); i++) {
            String[] part = orders.get(i).split("\\|", 4);
            if (part[0].equals(type) && part[2].equals(item) && part[3].equals(filled)) return i;
        }
        return -1;
    }

    // Takes off the first order of that state whose item is named in the message
    private static boolean remove(List<String> orders, String text, String filled) {
        for (int i = 0; i < orders.size(); i++) {
            String[] part = orders.get(i).split("\\|", 4);
            if (part[3].equals(filled) && text.contains(part[2])) {
                orders.remove(i);
                return true;
            }
        }
        return false;
    }
}
