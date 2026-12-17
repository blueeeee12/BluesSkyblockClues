package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;

@Mixin(Hud.class)
public abstract class NauseaMixin {
    @Inject(method = "extractConfusionOverlay", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$hide(GuiGraphicsExtractor graphics, float strength, CallbackInfo ci) {
        if (Settings.get().noNausea) ci.cancel();
    }
}
