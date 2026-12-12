package blueminingclues.client.mixin;

import blueminingclues.client.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
public abstract class EntityFireMixin {
    @Inject(method = "displayFireAnimation", at = @At("HEAD"), cancellable = true)
    private void blueminingclues$hide(CallbackInfoReturnable<Boolean> cir) {
        if (Settings.get().noEntityFire) cir.setReturnValue(false);
    }
}
