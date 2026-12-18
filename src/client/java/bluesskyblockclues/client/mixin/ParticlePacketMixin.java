package bluesskyblockclues.client.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Particles the server sends, for the Diana burrow finder (same hook as Skyblocker's)
@Mixin(ClientPacketListener.class)
public class ParticlePacketMixin {
    @Inject(method = "handleParticleEvent", at = @At("RETURN"))
    private void bluesskyblockclues$particle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        bluesskyblockclues.client.Diana.onParticle(packet);
    }
}
