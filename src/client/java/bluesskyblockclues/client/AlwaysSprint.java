package bluesskyblockclues.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

// Holds the sprint key for you, so you sprint whenever you walk forward
public class AlwaysSprint {
    private static boolean holding;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var sprint = client.options.keySprint;
            boolean want = Settings.get().alwaysSprint && client.player != null;
            if (want) {
                sprint.setDown(true);
                holding = true;
            } else if (holding) {
                // Let go once when it's turned off
                sprint.setDown(false);
                holding = false;
            }
        });
    }
}
