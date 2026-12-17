package bluesskyblockclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

// Your own keys for commands: press the key and the command runs, like /warp garden or /pets
public class CommandBinds {
    // A key and the command it runs (without the slash)
    public static class Bind {
        public int key = -1;
        public String command = "";
    }

    private static final Set<Integer> held = new HashSet<>();

    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(CommandBinds::tick);
    }

    private static void tick(Minecraft client) {
        var binds = Settings.get().commandBinds;
        if (binds.isEmpty()) return;
        for (Bind bind : binds) {
            if (bind.key < 0 || bind.command.isBlank()) continue;
            if (!InputConstants.isKeyDown(client.getWindow(), bind.key)) {
                held.remove(bind.key);
                continue;
            }
            // Once per press, and never while typing in chat or a menu
            if (!held.add(bind.key) || client.player == null || client.gui.screen() != null) continue;
            String command = bind.command.strip();
            if (command.startsWith("/")) command = command.substring(1);
            client.player.connection.sendCommand(command);
        }
    }
}
