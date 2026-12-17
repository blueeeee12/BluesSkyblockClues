package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Sounds;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
public class SoundMuteMixin {
    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$mute(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> result) {
        if (Sounds.muted(sound.getIdentifier().toString())) {
            result.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
        }
    }
}
