// Drop chances from the NotEnoughUpdates item repository (MIT)
// https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO
package blueminingclues.client;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Which mobs, slayer bosses and corpses can drop each rare item
public class DropData {
    private static class RawSource {
        String name;
        int level;
        String kind;
        double rolls;
        List<List<Object>> drops;
    }

    private static class Raw {
        Map<String, String> items;
        List<RawSource> sources;
        List<String> sacks;
        Map<String, Map<String, Double>> meter;
    }

    // tag is the chest the drop comes from, or "eye" if the chance is for each Summoning Eye
    record Drop(String id, double percent, String tag) {}

    // kind is "kill", "slayer", "corpse", "chest", "dragon", "gift" or "tree"
    record Source(String name, int level, String kind, double rolls, List<Drop> drops) {
        // Percent chance for one kill or one corpse
        double chance(Drop drop) {
            return rolls <= 1 ? drop.percent() : 100 * (1 - Math.pow(1 - drop.percent() / 100, rolls));
        }
    }

    record Item(String id, String name, List<String> from, double best, boolean announced) {}

    static final List<Source> sources = new ArrayList<>();
    static final Map<String, Item> items = new LinkedHashMap<>();
    static final Set<String> sacks = new HashSet<>();
    // What it takes to fill the RNG meter, by slayer or floor, then by item
    static final Map<String, Map<String, Double>> meter = new HashMap<>();

    static synchronized void load() {
        if (!sources.isEmpty()) return;
        var stream = DropData.class.getResourceAsStream("/assets/blueminingclues/drops.json");
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            Raw raw = new Gson().fromJson(reader, Raw.class);
            for (RawSource s : raw.sources) {
                List<Drop> drops = s.drops.stream()
                        .map(d -> new Drop((String) d.get(0), ((Number) d.get(1)).doubleValue(),
                                d.size() > 2 ? (String) d.get(2) : null))
                        .toList();
                sources.add(new Source(s.name, s.level, s.kind, s.rolls, drops));
            }
            raw.items.entrySet().stream().sorted(Map.Entry.comparingByValue()).forEach(e -> {
                List<String> from = new ArrayList<>();
                double best = 0;
                boolean announced = false;
                for (Source source : sources) {
                    for (Drop drop : source.drops()) {
                        if (!drop.id().equals(e.getKey())) continue;
                        String label = source.kind().equals("chest") ? source.name() + " chest" : source.name();
                        if (!from.contains(label)) from.add(label);
                        best = Math.max(best, source.chance(drop));
                        // Hypixel writes these in chat. Others can only be seen arriving in your inventory
                        announced |= drop.percent() <= 1 || !source.kind().equals("kill");
                    }
                }
                if (!from.isEmpty()) items.put(e.getKey(), new Item(e.getKey(), e.getValue(), from, best, announced));
            });
            sacks.addAll(raw.sacks);
            meter.putAll(raw.meter);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // Every source with this name. If one matches the level, only that one
    static List<Source> find(String kind, String name, int level) {
        load();
        List<Source> found = sources.stream()
                .filter(s -> s.kind().equals(kind) && s.name().equalsIgnoreCase(name)).toList();
        List<Source> exact = found.stream().filter(s -> s.level() == level).toList();
        if (!exact.isEmpty()) return List.of(exact.get(0));
        return found.isEmpty() ? found : List.of(found.get(0));
    }
}
