package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;

// Remembers when each item in The Forge will be done, and tells you when it is. The times come
// from the Forge menu, so open it after putting something in
public class Forge {
    private static final String MENU = "The Forge";
    // The slots in the menu where the items being forged are shown
    private static final int FIRST_SLOT = 10, LAST_SLOT = 16;
    private static final Pattern REMAINING = Pattern.compile("Time Remaining: (.+)");
    private static final Pattern PART = Pattern.compile("(\\d+)\\s*([dhms])");
    private static int ticks;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Forge::tick);
    }

    // "1d 2h 30m 5s" as milliseconds, or -1 if the lines don't have a time left on them
    static long remaining(List<String> lore) {
        for (String line : lore) {
            Matcher m = REMAINING.matcher(line.strip());
            if (!m.matches()) continue;
            long total = 0;
            boolean any = false;
            Matcher part = PART.matcher(m.group(1));
            while (part.find()) {
                any = true;
                long amount = Long.parseLong(part.group(1));
                total += amount * switch (part.group(2)) {
                    case "d" -> 86_400_000L;
                    case "h" -> 3_600_000L;
                    case "m" -> 60_000L;
                    default -> 1000L;
                };
            }
            if (any) return total;
        }
        return -1;
    }

    // Notes what the menu says about one slot. A slot with nothing left to wait for is forgotten,
    // because it was either picked up or is empty
    static void track(int slot, String name, List<String> lore, long now) {
        Settings s = Settings.get();
        String key = String.valueOf(slot);
        long left = remaining(lore);
        if (left < 0) {
            if (s.forgeEnds.remove(key) != null) s.forgeNames.remove(key);
            return;
        }
        s.forgeEnds.put(key, now + left);
        s.forgeNames.put(key, name);
    }

    // The names of what's done by now, which are then forgotten
    static List<String> due(long now) {
        Settings s = Settings.get();
        List<String> done = new ArrayList<>();
        for (var entry : List.copyOf(s.forgeEnds.entrySet())) {
            if (entry.getValue() > now) continue;
            s.forgeEnds.remove(entry.getKey());
            done.add(s.forgeNames.getOrDefault(entry.getKey(), "An item"));
        }
        for (String key : List.copyOf(s.forgeNames.keySet())) {
            if (!s.forgeEnds.containsKey(key)) s.forgeNames.remove(key);
        }
        return done;
    }

    static void announce(List<String> names) {
        Settings s = Settings.get();
        var player = Minecraft.getInstance().player;
        if (player == null || names.isEmpty()) return;
        String list = String.join(", ", names);
        String what = names.size() == 1 ? list + " is done forging" : names.size() + " items are done forging";
        player.sendSystemMessage(Component.literal("[BluesSkyblockClues] Forge: " + what
                + (names.size() == 1 ? "." : " (" + list + ").")).withStyle(ChatFormatting.GOLD));
        if (s.forgePopup) {
            player.connection.setTitlesAnimation(new ClientboundSetTitlesAnimationPacket(5, 50, 10));
            player.connection.setTitleText(new ClientboundSetTitleTextPacket(
                    Component.literal("Forge done").withColor(Colors.rgb("popup"))));
            player.connection.setSubtitleText(new ClientboundSetSubtitleTextPacket(Component.literal(list)));
        }
        if (s.forgeSound) player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0f, 1.0f);
    }

    private static void tick(Minecraft client) {
        if (client.player == null || !Settings.get().forgeReminder) return;
        ticks++;
        if (ticks % 10 == 0 && client.gui.screen() instanceof AbstractContainerScreen<?> screen
                && ChatFormatting.stripFormatting(screen.getTitle().getString()).equals(MENU)) read(screen);
        if (ticks % 20 == 0) {
            List<String> done = due(System.currentTimeMillis());
            if (!done.isEmpty()) {
                announce(done);
                Settings.save();
            }
        }
    }

    private static void read(AbstractContainerScreen<?> screen) {
        List<Slot> slots = screen.getMenu().slots;
        if (slots.size() <= LAST_SLOT) return;
        long now = System.currentTimeMillis();
        // The menu fills in all at once, so nothing there yet means it hasn't loaded
        boolean loaded = false;
        for (int i = FIRST_SLOT; i <= LAST_SLOT; i++) loaded |= slots.get(i).hasItem();
        if (!loaded) return;
        Map<String, Long> before = Map.copyOf(Settings.get().forgeEnds);
        for (int i = FIRST_SLOT; i <= LAST_SLOT; i++) {
            Slot slot = slots.get(i);
            List<String> lore = new ArrayList<>();
            String name = "";
            if (slot.hasItem()) {
                var lines = slot.getItem().get(DataComponents.LORE);
                if (lines != null) lines.lines().forEach(line -> lore.add(ChatFormatting.stripFormatting(line.getString())));
                name = ChatFormatting.stripFormatting(slot.getItem().getHoverName().getString());
            }
            track(i, name, lore, now);
        }
        if (!before.equals(Settings.get().forgeEnds)) Settings.save();
    }
}
