// From Custom Hand Model by j4top (MIT License)
// https://github.com/j4top/chm
package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Settings;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class SwingSpeedMixin {
    @Inject(method = "getCurrentSwingDuration", at = @At("RETURN"), cancellable = true)
    private void bluesskyblockclues$modifySwingDuration(CallbackInfoReturnable<Integer> cir) {
        if (!((Object) this instanceof LocalPlayer)) {
            return;
        }
        float speed = Settings.get().hand.animations.swingSpeed;
        boolean constant = Settings.get().hand.animations.constantSwingSpeed;
        if (speed == 1.0f && !constant) {
            return;
        }
        int originalDuration = cir.getReturnValue();
        int baseDuration = constant ? 6 : originalDuration;
        int customDuration = Math.max(1, Math.round((float) baseDuration / speed));
        cir.setReturnValue(customDuration);
    }
}
