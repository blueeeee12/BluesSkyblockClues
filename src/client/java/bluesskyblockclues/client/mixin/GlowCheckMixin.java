package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Glow;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Makes the things the mod outlines glow
@Mixin(Minecraft.class)
public abstract class GlowCheckMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (Glow.color(entity) >= 0) cir.setReturnValue(true);
    }
}
