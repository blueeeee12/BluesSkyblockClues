package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityHideMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$hide(Entity entity, Frustum frustum, double x, double y, double z,
            CallbackInfoReturnable<Boolean> cir) {
        Settings s = Settings.get();
        // x, y and z are the camera's position
        boolean tooFar = s.entityRange > 0 && entity instanceof LivingEntity
                && entity != Minecraft.getInstance().player
                && entity.distanceToSqr(x, y, z) > (double) s.entityRange * s.entityRange;
        if (bluesskyblockclues.client.ChatTools.hidden(entity, x, y, z)) {
            cir.setReturnValue(false);
            return;
        }
        if (tooFar || s.noLightning && entity instanceof LightningBolt
                || s.noFallingBlocks && entity instanceof FallingBlockEntity
                || s.noXpOrbs && entity instanceof ExperienceOrb
                || s.noDeadEntities && entity instanceof LivingEntity living && living.deathTime > 0) {
            cir.setReturnValue(false);
        }
    }
}
