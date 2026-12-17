package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Crosshair;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class HiddenCrosshairMixin {
    @Shadow private boolean isHidden;

    // With the HUD hidden (F1) the game never gets as far as the crosshair
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void bluesskyblockclues$crosshair(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (isHidden) Crosshair.drawHidden(graphics);
    }
}
