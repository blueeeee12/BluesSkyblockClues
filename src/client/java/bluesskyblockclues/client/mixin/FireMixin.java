package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

@Mixin(ScreenEffectRenderer.class)
public abstract class FireMixin {
    @Inject(method = "submitFire", at = @At("HEAD"), cancellable = true)
    private static void bluesskyblockclues$hide(PoseStack pose, SubmitNodeCollector collector,
            TextureAtlasSprite sprite, CallbackInfo ci) {
        if (Settings.get().noFire) ci.cancel();
    }
}
