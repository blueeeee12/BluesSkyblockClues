// Labels, boxes and guide lines shared by the location waypoints
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

public class Markers {
    private static final double LABEL_REACH = 60;

    public static void mark(BlockPos pos, String label, int color, boolean box) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (box) Draw.box(new AABB(pos), color, 0, true);

        Vec3 eye = mc.gameRenderer.mainCamera().position();
        Vec3 target = Vec3.atCenterOf(pos).add(0, 1.3, 0);
        double distance = eye.distanceTo(target);
        // Far labels are pulled closer so they aren't cut off, and grown so they stay readable
        double shown = Math.min(distance, LABEL_REACH);
        Vec3 at = distance <= LABEL_REACH ? target : eye.add(target.subtract(eye).scale(shown / distance));
        float scale = TextGizmo.Style.DEFAULT_SCALE * (float) Math.max(1.6, shown / 6);
        Gizmos.billboardText(label + " (" + Math.round(distance) + "m)", at,
                TextGizmo.Style.forColorAndCentered(color).withScale(scale)).setAlwaysOnTop();
    }

    // Starts at the camera so it stays on the crosshair when you crouch
    public static void line(BlockPos pos, int color) {
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        var look = camera.forwardVector();
        Vec3 start = camera.position().add(look.x(), look.y(), look.z());
        Gizmos.line(start, Vec3.atCenterOf(pos), color, 2.0f).setAlwaysOnTop();
    }

    // The scoreboard on the right, without colour codes
    // Several features read it, so it's worked out at most once every 50 ms and each gets a copy
    private static List<String> sidebar = List.of();
    private static Object sidebarLevel;
    private static long sidebarAt;

    public static List<String> sidebar() {
        var level = Minecraft.getInstance().level;
        if (level == null) return new ArrayList<>();
        long now = System.nanoTime();
        if (level != sidebarLevel || now - sidebarAt > 50_000_000) {
            List<String> lines = new ArrayList<>();
            for (PlayerTeam team : level.getScoreboard().getPlayerTeams()) {
                lines.add(ChatFormatting.stripFormatting(
                        team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString()));
            }
            sidebar = lines;
            sidebarLevel = level;
            sidebarAt = now;
        }
        return new ArrayList<>(sidebar);
    }
}
