package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Hotm;
import bluesskyblockclues.client.ItemLocking;
import bluesskyblockclues.client.ItemSearch;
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
    // Terminal slots you don't need are skipped, item, count and all
    @Inject(method = "extractSlot", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$hide(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY,
            CallbackInfo ci) {
        if (bluesskyblockclues.client.Terminals.hides(slot)) ci.cancel();
    }

    @Inject(method = "extractSlot", at = @At("RETURN"))
    private void bluesskyblockclues$overlay(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY,
            CallbackInfo ci) {
        Hotm.drawSlot(graphics, slot);
        ItemLocking.drawSlot(graphics, slot);
        bluesskyblockclues.client.GearKeys.drawSlot(graphics, slot);
        ItemSearch.drawSlot(graphics, slot);
        bluesskyblockclues.client.Terminals.drawSlot(graphics, slot);
        bluesskyblockclues.client.ExpSolvers.drawSlot(graphics, slot);
        bluesskyblockclues.client.Fossils.drawSlot(graphics, slot);
        bluesskyblockclues.client.FishingPlus.drawSlot(graphics, slot);
    }
}
