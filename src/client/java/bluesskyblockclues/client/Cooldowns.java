package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

// Item ability cooldowns: when you right-click an item whose lore says "Cooldown: 10s", a timer for it goes on screen
public class Cooldowns {
    private static final Pattern COOLDOWN = Pattern.compile("^Cooldown: ([\\d.]+)s$");
    private static final Map<String, Long> ready = new LinkedHashMap<>();

    public static void init() {
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide() && Settings.get().cooldowns) used(player.getItemInHand(hand));
            return InteractionResult.PASS;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "cooldowns"), (g, delta) -> {
            if (!Settings.get().cooldowns || Hud.editing()) return;
            List<String> lines = lines();
            if (!lines.isEmpty()) Hud.draw(g, "cooldowns", lines);
        });
    }

    static void used(ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return;
        String name = Hy.plain(stack.getHoverName().getString());
        long now = System.currentTimeMillis();
        if (ready.getOrDefault(name, 0L) > now) return;
        for (var line : lore.lines()) {
            Matcher m = COOLDOWN.matcher(Hy.plain(line.getString()));
            if (m.matches()) {
                ready.put(name, now + (long) (Double.parseDouble(m.group(1)) * 1000));
                return;
            }
        }
    }

    static List<String> lines() {
        long now = System.currentTimeMillis();
        ready.values().removeIf(t -> t < now - 1500);
        List<String> out = new ArrayList<>();
        ready.forEach((name, t) -> out.add(t <= now ? name + ": READY" : name + ": " + String.format("%.1fs", (t - now) / 1000.0)));
        return out;
    }
}
