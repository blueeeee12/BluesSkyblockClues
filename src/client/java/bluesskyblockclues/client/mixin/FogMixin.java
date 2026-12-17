package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;

@Mixin(FogRenderer.class)
public abstract class FogMixin {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void bluesskyblockclues$clear(Camera camera, int distance, DeltaTracker delta, float darken,
            ClientLevel level, CallbackInfoReturnable<FogData> cir) {
        if (!Settings.get().noFog) return;
        FogData fog = cir.getReturnValue();
        fog.environmentalStart = fog.renderDistanceStart = 1_000_000;
        fog.environmentalEnd = fog.renderDistanceEnd = 1_000_001;
    }
}
