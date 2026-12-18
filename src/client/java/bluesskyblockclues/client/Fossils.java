// Fossil Excavator solver, adapted from Skyblocker's FossilSolver and FossilMuncher
// (https://github.com/SkyblockerMod/Skyblocker, LGPL-3.0). Claw and Helix are left out there too
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Colors each dirt tile by how likely it is to hide fossil, the likeliest in green, from every place each fossil
// shape could still fit
public class Fossils {
    private record Shape(String name, String[] rows, String[] turns, String percent) {}
    private static final List<Shape> SHAPES = List.of(
            new Shape("Tusk", new String[] {"....#", ".#..#", "#...#", ".#.#.", "..#.."}, new String[] {"ROTATED_0", "ROTATED_90", "ROTATED_180", "FLIP_ROTATED_270"}, "12.5"),
            new Shape("Ugly", new String[] {"..##..", ".####.", "######", ".####."}, new String[] {"ROTATED_0", "ROTATED_90", "ROTATED_180", "ROTATED_270"}, "6.2"),
            new Shape("Webbed", new String[] {"...#...", "#..#..#", ".#.#.#.", "..###.."}, new String[] {"ROTATED_0", "FLIP_ROTATED_0"}, "10"),
            new Shape("Footprint", new String[] {"#.#.#", "#.#.#", ".###.", ".###.", "..#.."}, new String[] {"ROTATED_0", "ROTATED_90", "ROTATED_180", "ROTATED_270"}, "7.7"),
            new Shape("Clubbed", new String[] {"......##", ".#....##", "#....#..", ".####..."}, new String[] {"ROTATED_0", "ROTATED_180", "FLIP_ROTATED_0", "FLIP_ROTATED_180"}, "9.1"),
            new Shape("Spine", new String[] {"..##..", ".####.", "######"}, new String[] {"ROTATED_0", "ROTATED_90", "ROTATED_180", "ROTATED_270"}, "8.3")
    );
    private record Placement(String name, String percent, boolean[][] cells, int ox, int oy) {
        boolean fossil(int x, int y) {
            int gx = x - ox, gy = y - oy;
            return gy >= 0 && gy < cells.length && gx >= 0 && gx < cells[0].length && cells[gy][gx];
        }
        boolean inside(int x, int y) {
            int gx = x - ox, gy = y - oy;
            return gy >= 0 && gy < cells.length && gx >= 0 && gx < cells[0].length;
        }
    }
    private static final int W = 9, H = 6;
    private static final List<Placement> ALL = new ArrayList<>();
    private static final Pattern PERCENT = Pattern.compile("Fossil Excavation Progress: (\\d{1,2}.\\d)%");
    private static final Map<String, String> MUNCHER = Map.of(
            "lived underground and dug tunnels", "Claw Fossil", "had a really fancy tail", "Clubbed Fossil",
            "was the king of his kind", "Footprint Fossil", "lived underwater", "Helix Fossil",
            "was kinda spiny u know", "Spine Fossil", "lived in herds and was quite woolly", "Tusk Fossil",
            "is pretty rough to look at", "Ugly Fossil", "had a really pointy beak", "Webbed Fossil");
    private static final Pattern RIDDLE = Pattern.compile("^\\[NPC] Fossil Muncher: the fossil i want ([a-zA-Z, \\-]*)$");

    static {
        for (Shape s : SHAPES) {
            boolean[][] base = new boolean[s.rows().length][];
            for (int y = 0; y < base.length; y++) {
                base[y] = new boolean[s.rows()[y].length()];
                for (int x = 0; x < base[y].length; x++) base[y][x] = s.rows()[y].charAt(x) == '#';
            }
            for (String turn : s.turns()) {
                boolean[][] g = turn.startsWith("FLIP") ? flip(base) : base;
                int deg = Integer.parseInt(turn.replaceAll("\\D", ""));
                for (int r = 0; r < deg / 90; r++) g = rotate(g);
                for (int ox = 0; ox <= W - g[0].length; ox++)
                    for (int oy = 0; oy <= H - g.length; oy++) ALL.add(new Placement(s.name(), s.percent(), g, ox, oy));
            }
        }
    }

    // Skyblocker's flip: top to bottom
    private static boolean[][] flip(boolean[][] g) {
        boolean[][] o = new boolean[g.length][];
        for (int y = 0; y < g.length; y++) o[y] = g[g.length - 1 - y].clone();
        return o;
    }

    // 90 degrees clockwise, the same way Skyblocker turns them
    private static boolean[][] rotate(boolean[][] g) {
        int h = g.length, w = g[0].length;
        boolean[][] o = new boolean[w][h];
        for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) o[x][h - 1 - y] = g[y][x];
        return o;
    }

    private static Object seenScreen;
    private static long seenFrame;
    private static double[] chance = new double[0];
    private static int placements;
    private static String only;
    private static String percent;

    public static void init() {
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (overlay || !Settings.get().fossils) return true;
            Matcher m = RIDDLE.matcher(Hy.plain(message.getString()));
            if (!m.matches()) return true;
            var player = Minecraft.getInstance().player;
            if (player != null) player.sendSystemMessage(Component.literal("[NPC] Fossil Muncher: ").withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(MUNCHER.getOrDefault(m.group(1), m.group(1))).withStyle(ChatFormatting.GOLD)));
            return false;
        });
    }

    // 'U' dirt still covering, '#' fossil found, '.' nothing there
    static double[] solve(char[] tiles, String progress) {
        List<Placement> valid = new ArrayList<>();
        for (Placement p : ALL) {
            if (progress != null && Math.abs(Double.parseDouble(progress) - Double.parseDouble(p.percent())) > 0.05) continue;
            boolean ok = true;
            for (int i = 0; i < W * H && ok; i++) {
                int x = i % W, y = i / W;
                if (tiles[i] == '#' && !p.fossil(x, y)) ok = false;
                if (tiles[i] == '.' && p.inside(x, y) && p.fossil(x, y)) ok = false;
            }
            if (ok) valid.add(p);
        }
        placements = valid.size();
        only = valid.isEmpty() ? null : valid.getFirst().name();
        for (Placement p : valid) if (!p.name().equals(only)) { only = null; break; }
        double[] out = new double[W * H];
        for (int i = 0; i < W * H; i++) {
            if (tiles[i] != 'U' || valid.isEmpty()) continue;
            int hits = 0;
            for (Placement p : valid) if (p.fossil(i % W, i / W)) hits++;
            out[i] = (double) hits / valid.size();
        }
        return out;
    }

    private static void refresh(AbstractContainerScreen<?> screen) {
        long frame = System.nanoTime() / 100_000_000L;
        if (screen == seenScreen && frame == seenFrame) return;
        if (screen != seenScreen) percent = null;
        seenScreen = screen;
        seenFrame = frame;
        var slots = screen.getMenu().slots;
        if (!Ui.title(screen.getTitle()).contains("Fossil Excavator") || slots.size() < 54) {
            chance = new double[0];
            return;
        }
        char[] tiles = new char[W * H];
        for (int i = 0; i < W * H; i++) {
            ItemStack s = slots.get(i).getItem();
            tiles[i] = s.is(Items.STAINED_GLASS_PANE.white()) ? '#' : s.is(Items.STAINED_GLASS_PANE.brown()) ? 'U' : '.';
            if (percent == null) {
                var lore = s.get(DataComponents.LORE);
                if (lore != null) for (var line : lore.lines()) {
                    Matcher m = PERCENT.matcher(Hy.plain(line.getString()));
                    if (m.matches()) percent = m.group(1);
                }
            }
        }
        chance = solve(tiles, percent);
    }

    public static void drawSlot(GuiGraphicsExtractor g, Slot slot) {
        if (!Settings.get().fossils || slot.container instanceof Inventory) return;
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        refresh(screen);
        int i = screen.getMenu().slots.indexOf(slot);
        if (i < 0 || i >= chance.length || chance[i] <= 0) return;
        double best = 0;
        for (double c : chance) best = Math.max(best, c);
        int color = chance[i] == best ? 0xA055FF55 : ((int) (chance[i] * 200) + 30) << 24 | 0x3366FF;
        g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color);
    }

    static String status() {
        return placements + " possible" + (only != null ? ", it's " + only : "");
    }
}
