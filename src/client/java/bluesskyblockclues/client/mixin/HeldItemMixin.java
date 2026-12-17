package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Outfit;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// First person: your held item drawn with the armor customizer's changes
@Mixin(ItemInHandRenderer.class)
public abstract class HeldItemMixin {
    @ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack bluesskyblockclues$held(ItemStack stack) {
        return Outfit.inHand(stack);
    }
}
