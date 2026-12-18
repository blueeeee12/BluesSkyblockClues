// Museum item lists from the NotEnoughUpdates repo's museum.json (MIT, Moulberry)
package bluesskyblockclues.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

// Says in an item's tooltip when it can go in the Museum and you haven't donated it. What you've donated is learned
// as you look through your Museum's pages, since that's only shown there
public class Museum {
    // Item id to the Museum entry it counts for (armor pieces count for their set), and the entry to its category
    private static final Map<String, String> entryFor = new HashMap<>();
    private static final Map<String, String> category = new HashMap<>();

    public static void init() {
        try (var in = Museum.class.getResourceAsStream("/assets/bluesskyblockclues/data/museum.json")) {
            JsonObject m = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var cat : m.getAsJsonObject("items").entrySet()) {
                for (JsonElement id : cat.getValue().getAsJsonArray()) {
                    category.put(id.getAsString(), cat.getKey());
                    entryFor.put(id.getAsString(), id.getAsString());
                }
            }
            for (var set : m.getAsJsonObject("sets_to_items").entrySet()) {
                for (JsonElement piece : set.getValue().getAsJsonArray()) entryFor.put(piece.getAsString(), set.getKey());
            }
            for (var mapped : m.getAsJsonObject("mapped_ids").entrySet()) {
                String target = entryFor.get(mapped.getValue().getAsString());
                if (target != null) entryFor.put(mapped.getKey(), target);
            }
        } catch (Exception e) {
            System.out.println("[BluesSkyblockClues] Couldn't read the museum list: " + e);
        }
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (!Settings.get().museumHelper) return;
            String entry = entry(stack);
            if (entry == null) return;
            String cat = category.getOrDefault(entry, "");
            if (Settings.get().museumDonated.isEmpty()) {
                lines.add(Component.literal("Museum item (" + cat + "). Open your Museum's pages to check it").withStyle(ChatFormatting.DARK_GRAY));
            } else if (!Settings.get().museumDonated.contains(entry)) {
                lines.add(Component.literal("Not in your Museum yet (" + cat + ")").withStyle(ChatFormatting.GOLD));
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> chest) || !Ui.title(screen.getTitle()).contains("Museum")) return;
            ScreenEvents.remove(screen).register(closed -> learn(chest));
        });
    }

    static String entry(ItemStack stack) {
        String id = Cache.data(stack).getStringOr("id", "");
        return id.isEmpty() ? null : entryFor.get(id);
    }

    // A real item in a Museum page is one you've donated; the ones you haven't show as placeholders with no item id
    private static void learn(AbstractContainerScreen<?> screen) {
        var slots = screen.getMenu().slots;
        boolean changed = false;
        for (int i = 0; i < Math.max(0, slots.size() - 36); i++) {
            String entry = entry(slots.get(i).getItem());
            if (entry != null) changed |= Settings.get().museumDonated.add(entry);
        }
        if (changed) Settings.save();
    }

    static int count() { return entryFor.size(); }
}
