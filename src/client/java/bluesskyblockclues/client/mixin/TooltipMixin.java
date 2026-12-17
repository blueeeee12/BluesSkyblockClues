package bluesskyblockclues.client.mixin;

import bluesskyblockclues.client.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import bluesskyblockclues.client.Tooltips;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.resources.Identifier;

@Mixin(GuiGraphicsExtractor.class)
public abstract class TooltipMixin {
    @Inject(method = "tooltip", at = @At("HEAD"))
    private void bluesskyblockclues$move(Font font, List<ClientTooltipComponent> lines, int x, int y,
            ClientTooltipPositioner positioner, Identifier style, CallbackInfo ci) {
        var pose = ((GuiGraphicsExtractor) (Object) this).pose();
        pose.pushMatrix();
        Tooltips.shown(font, lines);
        pose.translate(Tooltips.x(), Tooltips.y());
    }

    @Inject(method = "tooltip", at = @At("RETURN"))
    private void bluesskyblockclues$restore(Font font, List<ClientTooltipComponent> lines, int x, int y,
            ClientTooltipPositioner positioner, Identifier style, CallbackInfo ci) {
        ((GuiGraphicsExtractor) (Object) this).pose().popMatrix();
    }
}
