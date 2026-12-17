package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Stats;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The server sends its clock regularly, which shows how fast it is ticking
@Mixin(ClientPacketListener.class)
public class TimeMixin {
    @Inject(method = "handleSetTime", at = @At("RETURN"))
    private void bluesskyblockclues$onTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
        Stats.onServerTime(packet.gameTime());
    }
}
