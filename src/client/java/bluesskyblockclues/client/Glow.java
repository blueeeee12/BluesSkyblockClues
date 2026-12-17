package bluesskyblockclues.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

// Outlines that follow a mob's shape, like SkyHanni's, using the game's own glowing effect. Features mark what to
// outline as they draw; a mark lasts a quarter of a second, so it goes away by itself once a feature stops
public class Glow {
    private record Mark(int rgb, long at) {}

    private static final Map<Integer, Mark> marks = new HashMap<>();

    static void mark(Entity entity, int argb) {
        marks.put(entity.getId(), new Mark(argb & 0xFFFFFF, System.currentTimeMillis()));
    }

    // The color to glow in, or -1 for none
    public static int color(Entity entity) {
        if (marks.isEmpty()) return -1;
        Mark mark = marks.get(entity.getId());
        if (mark == null) return -1;
        if (System.currentTimeMillis() - mark.at() > 250) {
            marks.remove(entity.getId());
            return -1;
        }
        return mark.rgb();
    }

    // Outlines a thing tightly when that's on, or with a box around it when it's off
    static void outline(Entity entity, AABB box, int argb, boolean throughWalls) {
        if (Settings.get().tightOutlines) mark(entity, argb);
        else Draw.box(box, argb, throughWalls);
    }
}
