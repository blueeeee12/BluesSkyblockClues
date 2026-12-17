package bluesskyblockclues.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public class PartyCommands {
    private static final Pattern MESSAGE =
            Pattern.compile("^Party > (?:\\[[^\\]]+\\] )?(\\w{1,16})[^:]*: !(\\w+)$");
    private static long lastUsed = 0;
    // Hypixel doesn't say outright, so this is worked out from its party messages
    static boolean inParty;
    private static final Pattern JOINED = Pattern.compile("^(Party > .*|You have joined .+ party!"
            + "|(\\[[^\\]]+\\] )?\\w{1,16} joined the party\\.|You'll be partying with: .*"
            + "|The party was transferred to .*|Party Members \\(\\d+\\))$");
    private static final Pattern LEFT = Pattern.compile("^(You left the party\\."
            + "|You are not (currently )?in a party( right now)?\\.|You have been kicked from the party by .*"
            + "|The party was disbanded .*|(\\[[^\\]]+\\] )?\\w{1,16} has disbanded the party!)$");

    static void read(String message) {
        for (String line : message.split("\n")) {
            String text = line.strip();
            if (LEFT.matcher(text).matches()) inParty = false;
            else if (JOINED.matcher(text).matches()) inParty = true;
        }
    }

    // To the party if you're in one, otherwise only you see it
    static void tell(String text) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        if (inParty) {
            player.connection.sendCommand("pc " + text);
        } else {
            player.sendSystemMessage(Component.literal("[BluesSkyblockClues] " + text).withStyle(ChatFormatting.AQUA));
        }
    }

    public static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> inParty = false);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) read(ChatFormatting.stripFormatting(message.getString()));
        });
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
