// Tab list commission format adapted from SkyHanni and Skyblocker (LGPL)
// https://github.com/hannibal002/SkyHanni  https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

// Lists your active commissions and what each one wants
public class Commissions {
    public static final String[] FORMATS = {"Percent", "Count"};

    record Task(String text, int total) {}

    record Active(String name, double percent) {}

    private static final Pattern LINE = Pattern.compile("^\\s*([A-Za-z0-9' ]+?): (\\d+(?:\\.\\d+)?%|DONE)\\s*$");
    private static final Pattern AREA = Pattern.compile(
            "(Royal Mines|Upper Mines|Lava Springs|Cliffside Veins|Rampart's Quarry) (Mithril|Titanium)");
    private static final Pattern NUMBER = Pattern.compile(
            "^(?:Mine|Slay|Kill|Collect|Damage|Punch|Open|Loot|Deposit|Discover|Obtain)\\D*?([\\d,]+)");
    private static final Map<String, Task> TASKS = new HashMap<>();
    // The ones that can only be done while a mining event is on
    static final Set<String> EVENT_ONLY = Set.of("Goblin Raid", "Goblin Raid Slayer", "Raffle", "Lucky Raffle",
            "2x Mithril Powder Collector", "First Event");
    // Amounts read from the Commissions menu, which are right even when yours differ
    private static final Map<String, Integer> seen = new HashMap<>();
    private static final List<Active> active = new ArrayList<>();
    private static int ticks;

    private static void task(String name, int total, String text) {
        TASKS.put(name, new Task(text, total));
    }

    static {
        task("Mithril Miner", 350, "Mine Mithril anywhere");
        task("Titanium Miner", 15, "Mine Titanium (the white blocks in Mithril veins)");
        task("Goblin Slayer", 100, "Kill Goblins");
        task("Golden Goblin Slayer", 1, "Kill a Golden or Diamond Goblin");
        task("Glacite Walker Slayer", 50, "Kill Glacite Walkers (Great Ice Wall)");
        task("Star Sentry Puncher", 10, "Punch Star Sentries");
        task("Treasure Hoarder Puncher", 10, "Hit Treasure Hoarders");
        task("Goblin Raid", 1, "Join the Goblin Raid event");
        task("Goblin Raid Slayer", 20, "Kill Goblins during a Goblin Raid");
        task("Raffle", 1, "Join the Raffle event");
        task("Lucky Raffle", 20, "Deposit tickets during the Raffle");
        task("2x Mithril Powder Collector", 500, "Get Mithril Powder during 2x Powder");
        task("First Event", 1, "Join any mining event");
        task("Mines Slayer", 50, "Kill creatures in the mines");
        task("Hard Stone Miner", 1000, "Mine Hard Stone");
        task("Chest Looter", 3, "Open treasure chests");
        task("Automaton Slayer", 13, "Kill Automatons (Precursor Remnants)");
        task("Sludge Slayer", 25, "Kill Sludges (Jungle)");
        task("Thyst Slayer", 5, "Kill Thysts (Jungle)");
        task("Yog Slayer", 13, "Kill Yogs (Magma Fields)");
        task("Team Treasurite Member Slayer", 13, "Kill Team Treasurite (Mithril Deposits)");
        task("Boss Corleone Slayer", 1, "Kill Boss Corleone (Mithril Deposits)");
        task("Glacite Collector", 1500, "Mine Glacite in the Glacite Tunnels");
        task("Umber Collector", 1500, "Mine Umber in the Glacite Tunnels");
        task("Tungsten Collector", 1500, "Mine Tungsten in the Glacite Tunnels");
        task("Mineshaft Explorer", 1, "Find a Mineshaft in the Glacite Tunnels");
        task("Corpse Looter", 2, "Loot Frozen Corpses in a Mineshaft");
        task("Scrap Collector", 1, "Get a Suspicious Scrap");
        task("Maniac Slayer", 10, "Kill Maniacs in a Mineshaft");
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Commissions::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "commissions"), (graphics, delta) -> {
            if (Settings.get().commissions && !active.isEmpty() && !Hud.editing()
                    && Minecraft.getInstance().player != null) {
                draw(graphics, active, Stats.area());
            }
        });
    }

    // What a commission asks for, or null if this isn't one
    static Task task(String name, String area) {
        Task task = TASKS.get(name);
        Matcher place = AREA.matcher(name);
        if (place.matches()) {
            boolean mithril = place.group(2).equals("Mithril");
            task = new Task("Mine " + place.group(2) + " in " + place.group(1), mithril ? 250 : 10);
        } else if (name.endsWith(" Gemstone Collector")) {
            task = new Task("Mine " + name.replace(" Gemstone Collector", "") + " gemstones", 1000);
        } else if (name.endsWith(" Crystal Hunter")) {
            task = new Task("Find the " + name.replace(" Hunter", "") + " in the Crystal Hollows", 1);
        } else if (name.equals("Goblin Slayer") && area.equals("Crystal Hollows")) {
            task = new Task("Kill Goblins (Goblin Holdout)", 13);
        }
        if (task == null) return null;
        Integer total = seen.get(name);
        return total == null ? task : new Task(task.text(), total);
    }

    static Active parse(String line, String area) {
        Matcher m = LINE.matcher(line);
        return m.matches() && task(m.group(1), area) != null ? active(m) : null;
    }

    private static Active active(Matcher m) {
        String progress = m.group(2);
        return new Active(m.group(1), progress.equals("DONE") ? 100
                : Double.parseDouble(progress.substring(0, progress.length() - 1)));
    }

    // Everything under the tab list's Commissions heading, whether or not it's one we know.
    // Ones we know are picked up anywhere, in case the heading changes
    static List<Active> read(List<String> tab, String area) {
        List<Active> found = new ArrayList<>();
        boolean listed = false;
        for (String line : tab) {
            if (line.strip().equals("Commissions:")) {
                listed = true;
                continue;
            }
            Matcher m = LINE.matcher(line);
            if (!m.matches()) {
                listed = false;
                continue;
            }
            if (!listed && task(m.group(1), area) == null) continue;
            if (Settings.get().hideEventCommissions && EVENT_ONLY.contains(m.group(1))) continue;
            found.add(active(m));
        }
        return found;
    }

    static List<String> lines(List<Active> list, String area) {
        Settings s = Settings.get();
        List<String> lines = new ArrayList<>();
        lines.add("Commissions");
        for (Active commission : list) {
            Task task = task(commission.name(), area);
            String progress;
            if (commission.percent() >= 100) progress = "DONE, claim it";
            else if (s.commissionFormat == 1 && task != null) {
                progress = String.format("%,d/%,d", Math.round(commission.percent() / 100 * task.total()), task.total());
            } else {
                progress = (commission.percent() == Math.floor(commission.percent())
                        ? String.valueOf((int) commission.percent()) : String.valueOf(commission.percent())) + "%";
            }
            lines.add(commission.name() + ": " + progress);
            if (s.commissionHelp && task != null && commission.percent() < 100) lines.add("  " + task.text());
        }
        return lines;
    }

    // The text, with a bar under each commission when that's on
    static void draw(GuiGraphicsExtractor graphics, List<Active> list, String area) {
        int x = Hud.x("commissions", graphics.guiWidth());
        int top = Hud.y("commissions", graphics.guiHeight());
        boolean bars = Settings.get().commissionBar;
        var font = Minecraft.getInstance().font;
        Hud.scaled(graphics, "commissions", x, top, () -> {
            int color = Colors.argb("commissions");
            graphics.text(font, "Commissions", x, top, color, true);
            int y = top + 10;
            for (Active commission : list) {
                // Its own lines, without the title
                List<String> own = lines(List.of(commission), area);
                for (String line : own.subList(1, own.size())) {
                    graphics.text(font, line, x, y, color, true);
                    y += 10;
                }
                if (bars && own.size() > 1) {
                    boolean done = commission.percent() >= 100;
                    int filled = (int) Math.round(100 * Math.clamp(commission.percent(), 0, 100) / 100);
                    graphics.fill(x, y, x + 102, y + 5, 0xC0000000);
                    graphics.fill(x + 1, y + 1, x + 1 + filled, y + 4,
                            Colors.argb(done ? "barDone" : "commissionBar"));
                    y += 8;
                }
            }
        });
    }

    // How tall that is, before any resizing
    static int height(List<Active> list, String area) {
        int lines = lines(list, area).size();
        return lines * 10 + (Settings.get().commissionBar ? (list.size()) * 8 : 0);
    }

    // A commission's description, as shown in the Commissions menu
    static void readEntry(List<String> lore) {
        String name = null;
        for (String line : lore) {
            String text = line.strip();
            if (task(text, Stats.area()) != null) name = text;
            Matcher m = NUMBER.matcher(text);
            if (name != null && m.find()) {
                seen.put(name, Integer.parseInt(m.group(1).replace(",", "")));
                return;
            }
        }
    }

    private static void tick(Minecraft client) {
        if (client.player == null || client.getConnection() == null) {
            active.clear();
            return;
        }
        if (++ticks % 10 != 0 || !Settings.get().commissions) return;

        if (client.gui.screen() instanceof AbstractContainerScreen<?> screen
                && ChatFormatting.stripFormatting(screen.getTitle().getString()).equals("Commissions")) {
            for (Slot slot : screen.getMenu().slots) {
                if (slot.container instanceof Inventory || !slot.hasItem()) continue;
                var lore = slot.getItem().get(DataComponents.LORE);
                if (lore != null) readEntry(lore.lines().stream()
                        .map(line -> ChatFormatting.stripFormatting(line.getString())).toList());
            }
        }

        String area = Stats.area();
        active.clear();
        active.addAll(read(Cache.tab(client.getConnection()), area));
        // Kept by name, so they don't move around as the game updates the list
        active.sort(Comparator.comparing(Active::name));
    }
}
