// From Custom Hand Model by j4top (MIT License)
// https://github.com/j4top/chm
package bluesskyblockclues.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import bluesskyblockclues.client.Settings;
import bluesskyblockclues.client.HandModelConfig;
import bluesskyblockclues.client.HandTransformHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class HandMixin {
    @Shadow
    protected abstract void applyItemArmTransform(PoseStack poseStack, HumanoidArm arm, float equipProgress);

    @Shadow
    protected abstract void applyItemArmAttackTransform(PoseStack poseStack, HumanoidArm arm, float attackProgress);

    @Inject(method = "renderItem", at = @At("HEAD"))
    private void bluesskyblockclues$preRenderItem(LivingEntity entity, ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack, SubmitNodeCollector collector, int packedLight, CallbackInfo ci) {
        poseStack.pushPose();
        boolean isOffhand = displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        HandTransformHelper.applyTransforms(poseStack, Settings.get().hand.offhand.affectItem, isOffhand);
    }

    @Inject(method = "renderItem", at = @At("RETURN"))
    private void bluesskyblockclues$postRenderItem(LivingEntity entity, ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack, SubmitNodeCollector collector, int packedLight, CallbackInfo ci) {
        poseStack.popPose();
    }

    @Inject(method = "renderPlayerArm", at = @At("HEAD"))
    private void bluesskyblockclues$preRenderArm(PoseStack poseStack, SubmitNodeCollector collector, int packedLight, float equipProgress, float swingProgress, HumanoidArm arm, CallbackInfo ci) {
        poseStack.pushPose();
        boolean isOffhand = false;
        boolean hasItemInHand = false;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            isOffhand = arm != player.getMainArm();
            ItemStack handStack = isOffhand ? player.getOffhandItem() : player.getMainHandItem();
            hasItemInHand = !handStack.isEmpty();
        }

        HandModelConfig config = Settings.get().hand;
        boolean shouldApply = config.offhand.affectArm;
        if (config.position.onlyIfItem && !hasItemInHand) {
            shouldApply = false;
        }

        HandTransformHelper.applyTransforms(poseStack, shouldApply, isOffhand);
    }

    @Inject(method = "renderPlayerArm", at = @At("RETURN"))
    private void bluesskyblockclues$postRenderArm(PoseStack poseStack, SubmitNodeCollector collector, int packedLight, float equipProgress, float swingProgress, HumanoidArm arm, CallbackInfo ci) {
        poseStack.popPose();
    }

    @Inject(method = "applyItemArmTransform", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$onApplyEquipOffset(PoseStack poseStack, HumanoidArm humanoidArm, float f, CallbackInfo ci) {
        if (Settings.get().hand.offhand.cancelReEquip) {
            int i = humanoidArm == HumanoidArm.RIGHT ? 1 : -1;
            poseStack.translate((float) i * 0.56f, -0.52f, -0.72f);
            ci.cancel();
        }
    }

    @Inject(method = "applyEatTransform", at = @At(value = "INVOKE", target = "Ljava/lang/Math;pow(DD)D", shift = At.Shift.BEFORE), cancellable = true)
    private void bluesskyblockclues$onDrink(PoseStack poseStack, float f, HumanoidArm humanoidArm, ItemStack itemStack, Player player, CallbackInfo ci) {
        if (Settings.get().hand.offhand.rotationlessDrink) {
            ci.cancel();
        }
    }

    @Inject(method = "swingArm", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$overrideSwingDrift(float attackProgress, PoseStack poseStack, int handSide, HumanoidArm arm, CallbackInfo ci) {
        if (HandTransformHelper.applySwingDrift(poseStack, attackProgress, handSide)) {
            ci.cancel();
            this.applyItemArmAttackTransform(poseStack, arm, attackProgress);
        }
    }

    @Inject(method = "applyItemArmAttackTransform", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$overrideSwingArc(PoseStack poseStack, HumanoidArm arm, float attackProgress, CallbackInfo ci) {
        if (HandTransformHelper.applySwingArc(poseStack, arm, attackProgress)) {
            ci.cancel();
        }
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void bluesskyblockclues$applySwordBlockPose(AbstractClientPlayer player, float tickDelta, float pitch, InteractionHand hand, float swingProgress, ItemStack heldItem, float equipProgress, PoseStack poseStack, SubmitNodeCollector collector, int packedLight, CallbackInfo ci) {
        HandModelConfig config = Settings.get().hand;
        if (!config.animations.blockHitting || hand != InteractionHand.MAIN_HAND || !heldItem.is(ItemTags.SWORDS)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.keyUse.isDown()) {
            return;
        }

        ci.cancel();
        poseStack.pushPose();
        HumanoidArm arm = player.getMainArm();
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        this.applyItemArmTransform(poseStack, arm, equipProgress);
        poseStack.translate((float) side * -0.14142136f, 0.08f, 0.14142136f);
        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-102.25f));
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees((float) side * 13.365f));
        poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees((float) side * 78.05f));
        ItemDisplayContext ctx = arm == HumanoidArm.RIGHT ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        ((ItemInHandRenderer) (Object) this).renderItem(player, heldItem, ctx, poseStack, collector, packedLight);
        poseStack.popPose();
    }

    @Redirect(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
    private float bluesskyblockclues$suppressSwingBobbing(LocalPlayer player, float partialTick) {
        if (Settings.get().hand.animations.suppressBobbing) {
            return 1.0f;
        }
        return player.getItemSwapScale(partialTick);
    }
}
