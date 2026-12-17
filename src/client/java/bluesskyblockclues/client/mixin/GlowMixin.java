package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Glow;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// The outline color for the mod's tight outlines
@Mixin(Entity.class)
public abstract class GlowMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$color(CallbackInfoReturnable<Integer> cir) {
        int color = Glow.color((Entity) (Object) this);
        if (color >= 0) cir.setReturnValue(color);
    }
}
