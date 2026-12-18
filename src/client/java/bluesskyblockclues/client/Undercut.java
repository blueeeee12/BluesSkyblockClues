package bluesskyblockclues.client;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

// Tells you when someone beats one of your Bazaar orders: a higher buy order, or a cheaper sell offer
public class Undercut {
    private static final Pattern SETUP = Pattern.compile("^\\[Bazaar\\] (Buy Order|Sell Offer) Setup! ([\\d,]+)x (.+) for ([\\d,.]+) coins\\.?$");
    private static final Set<String> told = new HashSet<>();

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            Matcher m = SETUP.matcher(Hy.plain(message.getString()));
            if (m.matches()) {
                double each = Hy.number(m.group(4)) / Math.max(1, Hy.number(m.group(2)));
                Settings.get().bazaarPrices.put(m.group(1) + "|" + m.group(3), each);
                told.remove(m.group(1) + "|" + m.group(3));
                Settings.save();
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.player.tickCount % 200 != 0 || !Settings.get().bazaarUndercut) return;
            Prices.refresh();
            check();
        });
    }

    static void check() {
        Settings s = Settings.get();
        for (String order : s.bazaarOrders) {
            String[] part = order.split("\\|", 4);
            if (part.length < 4 || part[3].equals("1")) continue;
            String key = part[0] + "|" + part[2];
            Double mine = s.bazaarPrices.get(key);
            String id = ChestProfit.idFor(part[2]);
            double[] market = id == null ? null : Prices.bazaar.get(id);
            if (mine == null || market == null) continue;
            boolean buy = part[0].equals("Buy Order");
            // market[1] is the best buy order, market[0] the cheapest sell offer
            boolean beaten = buy ? market[1] > mine + 0.05 : market[0] > 0 && market[0] < mine - 0.05;
            if (beaten && told.add(key)) {
                String text = (buy ? "Outbid on " : "Undercut on ") + part[2] + ": " + Prices.coins(mine) + " vs " + Prices.coins(buy ? market[1] : market[0]);
                Alerts.show("undercut", text.toUpperCase(), 0xFFAA00, 3000);
                var player = Minecraft.getInstance().player;
                if (player != null) player.sendSystemMessage(Component.literal("[BluesSkyblockClues] " + text).withStyle(ChatFormatting.GOLD));
            } else if (!beaten) {
                told.remove(key);
            }
        }
    }
}
