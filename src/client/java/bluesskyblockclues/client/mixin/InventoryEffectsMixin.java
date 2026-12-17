package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Collection;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import net.minecraft.world.effect.MobEffectInstance;

@Mixin(EffectsInInventory.class)
public abstract class InventoryEffectsMixin {
    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$hide(GuiGraphicsExtractor graphics, Collection<MobEffectInstance> effects,
            int a, int b, int c, int d, int e, CallbackInfo ci) {
        if (Settings.get().noEffects) ci.cancel();
    }
}
