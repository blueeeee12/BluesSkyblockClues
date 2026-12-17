package bluesskyblockclues.client;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

// Custom highlight for the block you're looking at
public class LookOutline {
    public static void init() {
        // Returning false hides the normal black outline
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, state) -> !Settings.get().lookOutline);

        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            Minecraft client = Minecraft.getInstance();
            Settings s = Settings.get();
            if (!s.lookOutline || client.level == null) return;
            if (!(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

            var pos = hit.getBlockPos();
            var shape = client.level.getBlockState(pos).getShape(client.level, pos);
            for (AABB part : shape.toAabbs()) {
                Draw.box(part.move(pos).inflate(0.002), Colors.argb("look"), s.lookStyle, false);
            }
        });
    }
}
