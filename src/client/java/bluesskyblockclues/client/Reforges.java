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
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

// In the reforge menus: every reforge that fits the item you're reforging, what it gives at the item's rarity, and
// for reforge stones what the stone costs, best total stats first. Click a blacksmith reforge to make it your target:
// once the item has it, the Reforge button stops working (so you don't roll past it) until you pick another target or
// hold shift. Each roll is still your own click; nothing is clicked for you
public class Reforges {
    // A row in the panel: { reforge name, stats text, cost text, total, stone? }, and where it was drawn
    private record Row(String name, String stats, String cost, double total, boolean stone) {}
    private static final List<int[]> rowAreas = new ArrayList<>();
    private static final List<Row> drawnRows = new ArrayList<>();
    static String target = "";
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
                if (Settings.get().reforgeHelper) draw(chest, g, mx, my);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (!Settings.get().reforgeHelper) return true;
                for (int i = 0; i < rowAreas.size(); i++) {
                    int[] a = rowAreas.get(i);
                    if (!Ui.over(event.x(), event.y(), a[0], a[1], a[2], a[3])) continue;
                    Row row = drawnRows.get(i);
                    if (!row.stone()) target = target.equals(row.name()) ? "" : row.name();
                    return false;
                }
                // The Reforge button, once the item already has your target
                if (target.isEmpty() || Minecraft.getInstance().hasShiftDown()) return true;
                var slot = slotAt(chest, event.x(), event.y());
                if (slot == null || !Hy.plain(slot.getItem().getHoverName().getString()).startsWith("Reforge")) return true;
                ItemStack item = reforging(chest);
                if (item != null && same(Cache.data(item).getStringOr("modifier", ""), target)) {
                    Alerts.show("reforge", "Already " + target + "! (shift to reforge anyway)", 0x55FF55, 1500);
                    return false;
                }
                return true;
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
        List<String> out = new ArrayList<>();
        for (Row r : rows(id, rarity, type)) out.add(r.name() + (r.stone() ? " [stone]" : "") + ": " + r.stats() + r.cost());
        return out;
    }

    private static boolean same(String modifier, String name) {
        return modifier.replaceAll("[^A-Za-z]", "").equalsIgnoreCase(name.replaceAll("[^A-Za-z]", ""));
    }

    private static net.minecraft.world.inventory.Slot slotAt(AbstractContainerScreen<?> screen, double mx, double my) {
        int left = ScreenPos.get(screen, "leftPos"), top = ScreenPos.get(screen, "topPos");
        for (var slot : screen.getMenu().slots) {
            if (mx >= left + slot.x && mx < left + slot.x + 16 && my >= top + slot.y && my < top + slot.y + 16) return slot;
        }
        return null;
    }

    // The item being reforged: the first item with a SkyBlock id and a rarity line in the menu (not your inventory)
    private static ItemStack reforging(AbstractContainerScreen<?> screen) {
        var slots = screen.getMenu().slots;
        for (int i = 0; i < Math.max(0, slots.size() - 36); i++) {
            ItemStack s = slots.get(i).getItem();
            var lore = s.get(DataComponents.LORE);
            if (lore == null || Cache.data(s).getStringOr("id", "").isEmpty()) continue;
            List<String> lines = new ArrayList<>();
            for (var l : lore.lines()) lines.add(Hy.plain(l.getString()));
            if (kind(lines) != null) return s;
        }
        return null;
    }

    private static List<Row> rows(String id, String rarity, String type) {
        List<Row> scored = new ArrayList<>();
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
            scored.add(new Row(r.name(), b.toString(), cost, total, !r.stone().isEmpty()));
        }
        scored.sort((a, b) -> Double.compare(b.total(), a.total()));
        return scored;
    }

    private static String trim(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static String statName(String key) {
        String s = key.replace('_', ' ');
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
        rowAreas.clear();
        drawnRows.clear();
        ItemStack item = reforging(screen);
        if (item == null) return;
        List<String> loreLines = new ArrayList<>();
        for (var l : item.get(DataComponents.LORE).lines()) loreLines.add(Hy.plain(l.getString()));
        String[] kind = kind(loreLines);
        List<Row> rows = rows(Cache.data(item).getStringOr("id", ""), kind[0], kind[1]);
        if (rows.isEmpty()) return;
        String current = Cache.data(item).getStringOr("modifier", "");
        var font = Minecraft.getInstance().font;
        int w = 230;
        int rowH = 22;
        int shown = Math.min(rows.size(), Math.max(3, (g.guiHeight() - 50) / rowH));
        int h = 34 + shown * rowH + 4;
        int x = ScreenPos.get(screen, "leftPos") + ScreenPos.get(screen, "imageWidth") + 4;
        if (x + w > g.guiWidth()) x = Math.max(0, ScreenPos.get(screen, "leftPos") - w - 4);
        int y = Math.max(2, Math.min(ScreenPos.get(screen, "topPos"), g.guiHeight() - h - 2));
        Ui.panel(g, x, y, w, h, "Reforges");
        String sub = cap(kind[0]) + " " + kind[1].toLowerCase(Locale.ROOT) + (current.isEmpty() ? "" : "  now: " + cap(current));
        g.text(font, font.plainSubstrByWidth(sub, w - 12), x + 6, y + 22, 0xFFAAAAAA, false);
        for (int i = 0; i < shown; i++) {
            Row r = rows.get(i);
            int ry = y + 34 + i * rowH;
            boolean isTarget = !r.stone() && r.name().equals(target);
            boolean has = same(current, r.name());
            boolean over = Ui.over(mx, my, x + 4, ry, w - 8, rowH - 2);
            Ui.card(g, x + 4, ry, w - 8, rowH - 2, over);
            if (isTarget) g.outline(x + 4, ry, w - 8, rowH - 2, 0xFF55FF55);
            int color = has ? 0xFF55FF55 : r.stone() ? 0xFFFFAA00 : 0xFFFFFFFF;
            g.text(font, r.name() + (has ? "  \u2714" : "") + (isTarget ? "  (target)" : ""), x + 8, ry + 2, color, false);
            String right = r.stone() ? r.cost().strip() : "";
            if (!right.isEmpty()) g.text(font, right, x + w - 8 - font.width(right), ry + 2, 0xFFFFAA00, false);
            g.text(font, font.plainSubstrByWidth(r.stats(), w - 16), x + 8, ry + 11, 0xFF9ECBFF, false);
            rowAreas.add(new int[] {x + 4, ry, w - 8, rowH - 2});
            drawnRows.add(r);
        }
        if (!target.isEmpty() && same(current, target)) {
            g.text(font, "Got " + target + "! Reforge button is off", x + 6, y + h + 2, 0xFF55FF55, true);
        } else if (!target.isEmpty()) {
            g.text(font, "Target: " + target + "  (click it again to clear)", x + 6, y + h + 2, 0xFFFFFF55, true);
        } else {
            g.text(font, "Click a reforge to make it your target", x + 6, y + h + 2, 0xFF8A8A8A, true);
        }
    }

    private static String cap(String s) {
        String l = s.replace('_', ' ').toLowerCase(Locale.ROOT);
        return l.isEmpty() ? l : Character.toUpperCase(l.charAt(0)) + l.substring(1);
    }

    static int count() { return ALL.size(); }
}
