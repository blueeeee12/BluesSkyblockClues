package blueminingclues.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;

public class PartyCommands {
    private static final Pattern MESSAGE =
            Pattern.compile("^Party > (?:\\[[^\\]]+\\] )?(\\w{1,16})[^:]*: !(\\w+)$");
    private static long lastUsed = 0;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            Settings s = Settings.get();
            var player = Minecraft.getInstance().player;
            if (overlay || !s.party || player == null) return;

            Matcher m = MESSAGE.matcher(ChatFormatting.stripFormatting(message.getString()));
            if (!m.find() || System.currentTimeMillis() - lastUsed < 3000) return;

            String command = switch (m.group(2).toLowerCase()) {
                case "warp" -> s.partyWarp ? "p warp" : null;
                case "allinv" -> s.partyAllInvite ? "p settings allinvite" : null;
                case "pt" -> s.partyTransfer ? "p transfer " + m.group(1) : null;
                case "coords" -> s.partyCoords ? "pc x: " + player.getBlockX()
                        + ", y: " + player.getBlockY() + ", z: " + player.getBlockZ() : null;
                default -> null;
            };
            if (command == null) return;
            lastUsed = System.currentTimeMillis();
            player.connection.sendCommand(command);
        });
    }
}
