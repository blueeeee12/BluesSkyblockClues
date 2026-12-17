package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

// Shows how much fuel the drill in your hand has left, and warns you when it's low
public class Drill {
    private static final Pattern FUEL = Pattern.compile("Fuel: ([\\d,]+)\\s*/\\s*([\\d,]+)\\S*");
    private static boolean warned;
    private static int ticks;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Drill::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "drill"), (graphics, delta) -> {
            var mc = Minecraft.getInstance();
            if (!Settings.get().drillFuel || Hud.editing() || mc.player == null) return;
            List<String> lines = Cache.lines("drill", () -> lines(mc.player.getMainHandItem()));
            if (!lines.isEmpty()) Hud.draw(graphics, "drill", lines);
        });
    }

    // { fuel left, most it holds }, where the most is 0 if the drill doesn't say. Null if it isn't a drill
    static int[] fuel(List<String> lore, CompoundTag tag) {
        for (String line : lore) {
            Matcher m = FUEL.matcher(line.strip());
            if (m.matches()) return new int[] {number(m.group(1)), number(m.group(2))};
        }
        int stored = tag.getIntOr("drill_fuel", -1);
        return stored >= 0 ? new int[] {stored, 0} : null;
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text.replace(",", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static int[] fuel(ItemStack stack) {
        if (stack.isEmpty()) return null;
        List<String> lore = new ArrayList<>();
        var lines = stack.get(DataComponents.LORE);
        if (lines != null) lines.lines().forEach(line -> lore.add(ChatFormatting.stripFormatting(line.getString())));
        return fuel(lore, Cache.data(stack));
    }

    static boolean low(int[] fuel, int percent) {
        return fuel != null && fuel[1] > 0 && fuel[0] * 100L <= (long) fuel[1] * percent;
    }

    static List<String> lines(ItemStack held) {
        int[] fuel = fuel(held);
        if (fuel == null) return List.of();
        String text = String.format("Drill fuel: %,d", fuel[0]);
        if (fuel[1] > 0) text += String.format("/%,d (%d%%)", fuel[1], Math.round(fuel[0] * 100f / fuel[1]));
        return List.of((low(fuel, Settings.get().drillWarnPercent) ? "LOW  " : "") + text);
    }

    private static void tick(Minecraft client) {
        if (client.player == null || !Settings.get().drillFuel || !Settings.get().drillFuelWarn) return;
        if (++ticks % 20 != 0) return;
        int[] fuel = fuel(client.player.getMainHandItem());
        if (fuel == null || fuel[1] <= 0) return;
        int percent = Settings.get().drillWarnPercent;
        if (low(fuel, percent)) {
            if (warned) return;
            warned = true;
            client.player.connection.setTitlesAnimation(new ClientboundSetTitlesAnimationPacket(5, 40, 10));
            client.player.connection.setTitleText(new ClientboundSetTitleTextPacket(
                    Component.literal("Low drill fuel").withColor(Colors.rgb("popup"))));
            client.player.connection.setSubtitleText(new ClientboundSetSubtitleTextPacket(
                    Component.literal(String.format("%,d fuel left", fuel[0]))));
            client.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f, 0.8f);
        } else if (!low(fuel, percent + 5)) {
            // Refueled, so it can warn again next time
            warned = false;
        }
    }
}
