package bluesskyblockclues.client;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

// Which pet you have out, read from the messages Hypixel sends when it changes, and a nudge to
// bring one out when you start mining without it
public class PetInfo {
    private static final Pattern SUMMONED = Pattern.compile("^You summoned your (.+)!$");
    private static final Pattern AUTOPET = Pattern.compile("^Autopet equipped your \\[Lvl \\d+\\] (.+?)!.*$");
    private static final Pattern DESPAWNED = Pattern.compile("^You despawned your (.+)!$");
    private static boolean reminded;
    private static int ticks;

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) onMessage(ChatFormatting.stripFormatting(message.getString()));
        });
        ClientTickEvents.END_CLIENT_TICK.register(PetInfo::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "pet"), (graphics, delta) -> {
            if (Settings.get().pet && !Hud.editing() && Minecraft.getInstance().player != null
                    && !Stats.area().isEmpty()) {
                Hud.draw(graphics, "pet", lines());
            }
        });
    }

    static List<String> lines() {
        String out = Settings.get().petOut;
        return List.of(out.isEmpty() ? "Pet: none out" : "Pet: " + out);
    }

    // Returns true if the message was about your pet
    static boolean onMessage(String text) {
        Settings s = Settings.get();
        Matcher m;
        if ((m = SUMMONED.matcher(text)).matches() || (m = AUTOPET.matcher(text)).matches()) {
            s.petOut = m.group(1).strip();
            return true;
        }
        if (DESPAWNED.matcher(text).matches()) {
            s.petOut = "";
            return true;
        }
        return false;
    }

    private static void tick(Minecraft client) {
        if (client.player == null || ++ticks % 40 != 0) return;
        Settings s = Settings.get();
        if (!s.pet || !s.petReminder) return;
        if (!Powder.onMiningIsland()) {
            reminded = false;
        } else if (!reminded && s.petOut.isEmpty()) {
            reminded = true;
            client.player.sendSystemMessage(Component.literal("[BluesSkyblockClues] You don't have a pet out.")
                    .withStyle(ChatFormatting.YELLOW));
        }
    }
}
