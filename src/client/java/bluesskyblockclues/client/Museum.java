// Museum item lists from the NotEnoughUpdates repo's museum.json (MIT, Moulberry)
package bluesskyblockclues.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Says in an item's tooltip when it can go in the Museum and you haven't donated it. What you've donated is learned
// as you look through your Museum's pages or walk around your Museum, and when you donate something
public class Museum {
    // Item id to the Museum entry it counts for (armor pieces count for their set), and the entry to its category
    private static final Map<String, String> entryFor = new HashMap<>();
    private static final Map<String, String> category = new HashMap<>();
    // "You donated your Treecapitator to the Museum!" and similar
    private static final Pattern DONATED = Pattern.compile("(?i)\\bdonated (?:your |a |an )?(.+?) to (?:your |the )?museum");
    private static int ticks;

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
            } else {
                lines.add(Component.literal("\u2714 In your Museum (" + cat + ")").withStyle(ChatFormatting.GREEN));
            }
        });
        // Donating something marks it straight away
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay || !Settings.get().museumHelper) return;
            Matcher m = DONATED.matcher(ChatFormatting.stripFormatting(message.getString()));
            if (m.find()) donatedByName(m.group(1));
        });
        ClientTickEvents.END_CLIENT_TICK.register(Museum::tick);
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> chest) || !Ui.title(screen.getTitle()).contains("Museum")) return;
            ScreenEvents.remove(screen).register(closed -> learn(chest));
        });
    }

    static String entry(ItemStack stack) {
        String id = Cache.data(stack).getStringOr("id", "");
        return id.isEmpty() ? null : entryFor.get(id);
    }

    private static void tick(Minecraft client) {
        if (client.player == null || client.level == null || !Settings.get().museumHelper || ++ticks % 10 != 0) return;
        // Pages of the Museum menu, learned while open so donating there shows at once
        if (client.gui.screen() instanceof AbstractContainerScreen<?> chest && Ui.title(chest.getTitle()).contains("Museum")) learn(chest);
        // Walking around your Museum: what's on its stands and in its frames is donated
        if (ticks % 40 == 0 && Stats.area().contains("Museum")) {
            boolean changed = false;
            for (var entity : client.level.entitiesForRendering()) {
                if (entity instanceof ItemFrame frame) {
                    changed |= mark(frame.getItem());
                } else if (entity instanceof LivingEntity living && !(entity instanceof net.minecraft.world.entity.player.Player)) {
                    for (EquipmentSlot slot : EquipmentSlot.values()) {
                        if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR || slot.getType() == EquipmentSlot.Type.HAND) {
                            changed |= mark(living.getItemBySlot(slot));
                        }
                    }
                }
            }
            if (changed) Settings.save();
        }
    }

    private static boolean mark(ItemStack stack) {
        if (stack.isEmpty()) return false;
        String entry = entry(stack);
        return entry != null && Settings.get().museumDonated.add(entry);
    }

    // The item named in a donation message, matched to its Museum entry
    private static void donatedByName(String name) {
        String wanted = name.replaceAll("[^A-Za-z0-9' ]", " ").replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
        String found = null;
        int best = 0;
        for (var item : Recipes.items().values()) {
            if (item.name() == null || !entryFor.containsKey(item.id())) continue;
            String n = item.name().replaceAll("[^A-Za-z0-9' ]", " ").replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
            if (n.isEmpty()) continue;
            if (n.equals(wanted)) {
                found = item.id();
                break;
            }
            // Reforges and stars around the name: the longest name inside it wins
            if (wanted.contains(n) && n.length() > best) {
                best = n.length();
                found = item.id();
            }
        }
        if (found != null && Settings.get().museumDonated.add(entryFor.get(found))) Settings.save();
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
