package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Outfit;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Your own name for your held item, in its tooltip and above the hotbar. Only you see it
@Mixin(ItemStack.class)
public abstract class ItemNameMixin {
    @Inject(method = {"getHoverName", "getStyledHoverName"}, at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$name(CallbackInfoReturnable<Component> cir) {
        Component name = Outfit.nameFor((ItemStack) (Object) this);
        if (name != null) cir.setReturnValue(name);
    }
}
