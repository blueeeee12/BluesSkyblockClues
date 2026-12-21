package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.GardenPlus;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The Garden's mouse lock: while it's on, moving the mouse doesn't turn you
@Mixin(MouseHandler.class)
public abstract class MouseLockMixin {
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$lock(double delta, CallbackInfo ci) {
        if (GardenPlus.mouseLocked) ci.cancel();
    }
}
