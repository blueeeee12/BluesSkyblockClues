// From Waypointer by ethanrjs (GPL-3.0), https://github.com/ethanrjs/waypointer
// Copied to read and write its route codes. The package name is changed
package bluesskyblockclues.client.waypointer.dungeon.data;

import java.util.Locale;
import java.util.Objects;

public record DungeonRoomFingerprint(int x, int y, int z, String blockId) {

    public DungeonRoomFingerprint {
        Objects.requireNonNull(blockId, "blockId");
        blockId = normalizeBlockId(blockId);
    }

    public static String normalizeBlockId(String id) {
        if (id == null || id.isBlank()) return "minecraft:air";
        String norm = id.trim().toLowerCase(Locale.ROOT);
        return norm.indexOf(':') >= 0 ? norm : "minecraft:" + norm;
    }
}
