package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.CompassSolver;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Reads the Wishing Compass trail as it arrives, even with particles hidden
@Mixin(ClientPacketListener.class)
public abstract class CompassMixin {
    @Inject(method = "handleParticleEvent", at = @At("HEAD"))
    private void bluesskyblockclues$compass(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        // This runs once on the network thread and again on the game's own
        if (!Minecraft.getInstance().isSameThread()) return;
        bluesskyblockclues.client.MiningHelpers.particle(packet.getParticle().getType(),
                packet.getX(), packet.getY(), packet.getZ());
        if (packet.getParticle().getType() == ParticleTypes.HAPPY_VILLAGER) {
            CompassSolver.particle(packet.getX(), packet.getY(), packet.getZ());
        }
    }
}
