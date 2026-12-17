package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.particle.FireworkParticles;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

@Mixin(ParticleEngine.class)
public abstract class ParticleMixin {
    // A firework is one invisible starter that makes the sparks itself, and it can't cope with
    // being handed none. So the whole firework is dropped here, and its sparks are never asked for
    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$fireworks(Particle particle, CallbackInfo ci) {
        if (Settings.get().noParticles && particle instanceof FireworkParticles.Starter) ci.cancel();
    }

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$explosions(ParticleOptions options, double x, double y, double z,
            double dx, double dy, double dz, CallbackInfoReturnable<Particle> cir) {
        if (Settings.get().noParticles) {
            cir.setReturnValue(null);
            return;
        }
        var type = options.getType();
        if (Settings.get().noExplosions
                && (type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER)) {
            cir.setReturnValue(null);
        }
    }
}
