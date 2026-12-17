package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.renderer.entity.layers.ArrowLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

@Mixin(ArrowLayer.class)
public abstract class StuckArrowMixin {
    @Inject(method = "numStuck", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$hide(AvatarRenderState state, CallbackInfoReturnable<Integer> cir) {
        if (Settings.get().noStuckArrows) cir.setReturnValue(0);
    }
}
