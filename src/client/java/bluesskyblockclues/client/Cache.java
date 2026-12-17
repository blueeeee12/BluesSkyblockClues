package bluesskyblockclues.client;

import com.google.common.collect.MapMaker;
import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

// Things several features ask for over and over, worked out once and kept for a moment
public class Cache {
    // One connection pool for every request
    static final HttpClient HTTP = HttpClient.newHttpClient();

    // Item data never changes once made, so one copy of each is enough. Weak keys compare by identity
    private static final ConcurrentMap<CustomData, CompoundTag> tags = new MapMaker().weakKeys().makeMap();
    private static final CompoundTag EMPTY = new CompoundTag();

    // The item's SkyBlock data. Only read it, the same copy is handed to everyone
    static CompoundTag data(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? EMPTY : tags.computeIfAbsent(data, CustomData::copyTag);
    }

    private static List<String> tab = List.of();
    private static Object tabFrom;
    private static long tabAt;

    private static final Comparator<PlayerInfo> TAB_ORDER = Comparator
            .<PlayerInfo>comparingInt(entry -> -entry.getTabListOrder())
            .thenComparing(entry -> entry.getTeam() == null ? "" : entry.getTeam().getName())
            .thenComparing(entry -> entry.getProfile().name(), String::compareToIgnoreCase);

    // The tab list without colors, read at most once a tick
    static List<String> tab(ClientPacketListener connection) {
        long now = System.nanoTime();
        if (connection != tabFrom || now - tabAt > 40_000_000) {
            List<String> lines = new ArrayList<>();
            // In the order the tab list shows them, so a section reads as one block
            var shown = connection.getListedOnlinePlayers().stream().sorted(TAB_ORDER).toList();
            for (var entry : shown) {
                var name = entry.getTabListDisplayName();
                if (name != null) lines.add(ChatFormatting.stripFormatting(name.getString()));
            }
            tab = lines;
            tabFrom = connection;
            tabAt = now;
        }
        return tab;
    }

    private record Lines(List<String> lines, long at) {}

    private static final Map<String, Lines> hud = new HashMap<>();

    // Text on screen is rebuilt ten times a second instead of every frame
    static List<String> lines(String name, Supplier<List<String>> build) {
        long now = System.nanoTime();
        Lines last = hud.get(name);
        if (last == null || now - last.at() > 100_000_000) {
            last = new Lines(build.get(), now);
            hud.put(name, last);
        }
        return last.lines();
    }
}
