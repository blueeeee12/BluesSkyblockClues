package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Redirect;

// Cursor memory between menus, and hotbar scroll lock
@Mixin(MouseHandler.class)
public abstract class MouseMixin {
    @Shadow private double xpos;
    @Shadow private double ypos;
    @Shadow private boolean mouseGrabbed;

    @Unique private double savedX;
    @Unique private double savedY;
    @Unique private long savedAt;
    @Unique private boolean wasGrabbed;

    // The menu is closing, so remember where the cursor was
    @Inject(method = "grabMouse", at = @At("HEAD"))
    private void bluesskyblockclues$save(CallbackInfo ci) {
        if (mouseGrabbed) return;
        savedX = xpos;
        savedY = ypos;
        savedAt = System.currentTimeMillis();
    }

    @Inject(method = "releaseMouse", at = @At("HEAD"))
    private void bluesskyblockclues$before(CallbackInfo ci) {
        wasGrabbed = mouseGrabbed;
    }

    // A menu opened soon after, so put it back
    @Inject(method = "releaseMouse", at = @At("TAIL"))
    private void bluesskyblockclues$restore(CallbackInfo ci) {
        if (!wasGrabbed || !Settings.get().noCursorReset || System.currentTimeMillis() - savedAt > 10_000) return;
        xpos = savedX;
        ypos = savedY;
        InputConstants.grabOrReleaseMouse(Minecraft.getInstance().getWindow(),
                InputConstants.CURSOR_NORMAL, savedX, savedY);
    }

    // Stop the hotbar wrapping from one end to the other
    @Redirect(method = "onScroll", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;setSelectedSlot(I)V"))
    private void bluesskyblockclues$scrollLock(Inventory inventory, int slot) {
        if (Settings.get().scrollLock && Math.abs(slot - inventory.getSelectedSlot()) > 4) return;
        inventory.setSelectedSlot(slot);
    }
}
