package bluesskyblockclues.client;

import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;

// Shared drawing for everything highlighted in the world
public class Draw {
    public static void box(AABB area, int color, boolean throughWalls) {
        box(area, color, Settings.get().style, throughWalls);
    }

    // Style: 0 outline, 1 filled, 2 both
    public static void box(AABB area, int color, int lookStyle, boolean throughWalls) {
        // The fill is see-through compared with the outline
        int fill = (color >>> 24) * 0x60 / 255 << 24 | color & 0xFFFFFF;
        GizmoStyle style = switch (lookStyle) {
            case 0 -> GizmoStyle.stroke(color, 3.0f);
            case 1 -> GizmoStyle.fill(fill);
            default -> GizmoStyle.strokeAndFill(color, 3.0f, fill);
        };
        var box = Gizmos.cuboid(area, style);
        if (throughWalls) box.setAlwaysOnTop();
    }

    public static void beam(double x, double y, double z, int color, boolean throughWalls) {
        var beam = Gizmos.cuboid(new AABB(x - 0.15, y, z - 0.15, x + 0.15, y + 200, z + 0.15),
                GizmoStyle.fill(color));
        if (throughWalls) beam.setAlwaysOnTop();
    }
}
