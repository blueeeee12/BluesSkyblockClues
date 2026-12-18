// Reforge stats from the NotEnoughUpdates repo's reforges.json and reforgestones.json (MIT, Moulberry)
package bluesskyblockclues.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

// In the reforge menus: every reforge that fits the item you're reforging, what it gives at the item's rarity, and
// for reforge stones what the stone costs, best total stats first
public class Reforges {
    private record Reforge(String name, String stone, String types, List<String> ids, JsonObject stats, JsonObject costs) {}
    private static final List<Reforge> ALL = new ArrayList<>();
    private static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE", "SPECIAL", "VERY SPECIAL");

    public static void init() {
        for (String file : new String[] {"reforges.json", "reforgestones.json"}) {
            try (var in = Reforges.class.getResourceAsStream("/assets/bluesskyblockclues/data/" + file)) {
                for (var e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().entrySet()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    JsonElement t = o.get("itemTypes");
                    String types = t != null && t.isJsonPrimitive() ? t.getAsString() : "";
                    List<String> ids = new ArrayList<>();
                    if (t != null && t.isJsonObject() && t.getAsJsonObject().has("internalName")) {
                        for (JsonElement id : t.getAsJsonObject().getAsJsonArray("internalName")) ids.add(id.getAsString());
                    }
                    ALL.add(new Reforge(o.get("reforgeName").getAsString(), o.has("internalName") ? o.get("internalName").getAsString() : "",
                            types, ids, o.has("reforgeStats") ? o.getAsJsonObject("reforgeStats") : new JsonObject(),
                            o.has("reforgeCosts") ? o.getAsJsonObject("reforgeCosts") : new JsonObject()));
                }
            } catch (Exception ex) {
                System.out.println("[BluesSkyblockClues] Couldn't read " + file + ": " + ex);
            }
        }
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> chest) || !Ui.title(screen.getTitle()).contains("Reforge")) return;
            ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
                if (Settings.get().reforgeHelper) draw(chest, g);
            });
        });
    }

    // The type Hypixel prints at the bottom of the lore, like "LEGENDARY DUNGEON SWORD", made into the repo's kinds
    static String[] kind(List<String> lore) {
        for (int i = lore.size() - 1; i >= 0; i--) {
            // Recombobulated items have a scrambled letter on each side of the rarity
            String line = lore.get(i).trim().replaceAll("^\\S\\s+(?=[A-Z]{4})", "").replaceAll("\\s+\\S$", "").trim();
            for (String r : RARITIES.reversed()) {
                if (!line.startsWith(r + " ") && !line.equals(r)) continue;
                String rest = line.substring(r.length()).trim().replace("DUNGEON ", "").replace("SHINY ", "");
                String type = switch (rest) {
                    case "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS" -> "ARMOR " + rest;
                    case "NECKLACE", "CLOAK", "BELT", "GLOVES", "BRACELET" -> "EQUIPMENT " + rest;
                    case "FISHING ROD", "FISHING WEAPON" -> "ROD";
                    case "DRILL", "GAUNTLET" -> "PICKAXE";
                    case "HOE" -> "FARMING_TOOL";
                    default -> rest;
                };
                return new String[] {r.equals("VERY SPECIAL") ? "SPECIAL" : r, type};
            }
        }
        return null;
    }

    static List<String> fits(String id, String rarity, String type) {
        List<Object[]> scored = new ArrayList<>();
        for (Reforge r : ALL) {
            boolean ok = r.ids().contains(id);
            if (!ok && !r.types().isEmpty()) {
                for (String part : r.types().split("/")) {
                    for (String word : type.split(" ")) if (part.equals(word)) ok = true;
                }
            }
            if (!ok || !r.stats().has(rarity)) continue;
            JsonObject stats = r.stats().getAsJsonObject(rarity);
            double total = 0;
            StringBuilder b = new StringBuilder();
            for (var s : stats.entrySet()) {
                double v = s.getValue().getAsDouble();
                total += v;
                b.append(b.isEmpty() ? "" : " ").append(v >= 0 ? "+" : "").append(trim(v)).append(' ').append(statName(s.getKey()));
            }
            String cost = "";
            if (!r.stone().isEmpty()) {
                double stone = Prices.worth(new Prices.Key(r.stone(), ""));
                double apply = r.costs().has(rarity) ? r.costs().get(rarity).getAsDouble() : 0;
                cost = "  (" + (stone > 0 ? Prices.coins(stone + apply) : "stone + " + Prices.coins(apply)) + ")";
            }
            scored.add(new Object[] {total, r.name() + (r.stone().isEmpty() ? "" : " [stone]") + ": " + b + cost});
        }
        scored.sort((a, b) -> Double.compare((double) b[0], (double) a[0]));
        List<String> out = new ArrayList<>();
        for (Object[] o : scored) out.add((String) o[1]);
        return out;
    }

    private static String trim(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static String statName(String key) {
        String s = key.replace('_', ' ');
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        var slots = screen.getMenu().slots;
        ItemStack item = ItemStack.EMPTY;
        String[] kind = null;
        for (int i = 0; i < Math.max(0, slots.size() - 36) && kind == null; i++) {
            ItemStack s = slots.get(i).getItem();
            var lore = s.get(DataComponents.LORE);
            if (lore == null || Cache.data(s).getStringOr("id", "").isEmpty()) continue;
            List<String> lines = new ArrayList<>();
            for (var l : lore.lines()) lines.add(Hy.plain(l.getString()));
            kind = kind(lines);
            item = s;
        }
        if (kind == null) return;
        List<String> lines = fits(Cache.data(item).getStringOr("id", ""), kind[0], kind[1]);
        if (lines.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        List<String> shown = new ArrayList<>();
        shown.add("Reforges for " + kind[0].toLowerCase(Locale.ROOT) + " " + kind[1].toLowerCase(Locale.ROOT));
        shown.addAll(lines.subList(0, Math.min(14, lines.size())));
        int w = 0;
        for (String l : shown) w = Math.max(w, Math.min(260, font.width(l)));
        int x = ScreenPos.get(screen, "leftPos") + ScreenPos.get(screen, "imageWidth") + 4;
        if (x + w + 8 > g.guiWidth()) x = Math.max(0, ScreenPos.get(screen, "leftPos") - w - 12);
        int y = ScreenPos.get(screen, "topPos");
        g.fill(x, y, x + w + 8, y + shown.size() * 10 + 6, 0xF0101018);
        for (int i = 0; i < shown.size(); i++) {
            g.text(font, font.plainSubstrByWidth(shown.get(i), 260), x + 4, y + 4 + i * 10, i == 0 ? 0xFFFFFF55 : 0xFFFFFFFF, true);
        }
    }

    static int count() { return ALL.size(); }
}
