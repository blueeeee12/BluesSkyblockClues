package blueminingclues.client.mixin;

import blueminingclues.client.Hotm;
import blueminingclues.client.ItemLocking;
import blueminingclues.client.ItemSearch;
import blueminingclues.client.RewardChests;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Draws padlocks and search highlights with the slot, so tooltips stay on top of them
@Mixin(AbstractContainerScreen.class)
public class SlotOverlayMixin {
    @Inject(method = "extractSlot", at = @At("RETURN"))
    private void blueminingclues$overlay(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY,
            CallbackInfo ci) {
        Hotm.drawSlot(graphics, slot);
        ItemLocking.drawSlot(graphics, slot);
        ItemSearch.drawSlot(graphics, slot);
        RewardChests.drawSlot(graphics, slot);
    }
}
