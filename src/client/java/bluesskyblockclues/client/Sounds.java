// Mutes sounds you don't want. The corpse ping sound was identified from SkyHanni
// https://github.com/hannibal002/SkyHanni
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Sounds {
    // Sound names starting with the prefix are muted when the group is switched off
    record Group(String name, List<String> prefixes) {}

    static final String CORPSE_PING = "Corpse ping";
    static final List<Group> GROUPS = List.of(
            new Group(CORPSE_PING, List.of("minecraft:block.note_block.harp")),
            new Group("Explosions", List.of("minecraft:entity.generic.explode")),
            new Group("Endermen", List.of("minecraft:entity.enderman.")),
            new Group("Ghasts", List.of("minecraft:entity.ghast.")),
            new Group("Withers and dragons", List.of("minecraft:entity.wither.", "minecraft:entity.ender_dragon.")),
            new Group("Thunder", List.of("minecraft:entity.lightning_bolt.")),
            new Group("Anvils", List.of("minecraft:block.anvil.")),
            new Group("XP orbs", List.of("minecraft:entity.experience_orb.")),
            new Group("Villagers", List.of("minecraft:entity.villager.")),
            new Group("Wolves", List.of("minecraft:entity.wolf")),
            new Group("Totems (Reindrake gifts)", List.of("minecraft:item.totem.use")),
            new Group("Dolphins", List.of("minecraft:entity.dolphin.")));

    // Newest last, so you can find whatever just annoyed you
    private static final Set<String> recent = new LinkedHashSet<>();

    public static List<String> recent() {
        List<String> list;
        synchronized (recent) {
            list = new ArrayList<>(recent);
        }
        Collections.reverse(list);
        return list;
    }

    // Called for every sound just before it plays
    public static boolean muted(String id) {
        synchronized (recent) {
            recent.remove(id);
            recent.add(id);
            if (recent.size() > 40) recent.remove(recent.iterator().next());
        }
        Settings s = Settings.get();
        if (s.mutedSounds.contains(id)) return true;
        for (Group group : GROUPS) {
            if (!s.mutedGroups.contains(group.name())) continue;
            // Other things use the harp too, so only silence it where the ping happens
            if (group.name().equals(CORPSE_PING) && !Stats.area().equals("Mineshaft")) continue;
            for (String prefix : group.prefixes()) {
                if (id.startsWith(prefix)) return true;
            }
        }
        return false;
    }

    static void toggleGroup(String name) {
        var groups = Settings.get().mutedGroups;
        if (!groups.remove(name)) groups.add(name);
    }

    static void toggle(String id) {
        var sounds = Settings.get().mutedSounds;
        if (!sounds.remove(id)) sounds.add(id);
        Settings.save();
    }
}
