// From Custom Hand Model by j4top (MIT License)
// https://github.com/j4top/chm
package bluesskyblockclues.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import bluesskyblockclues.client.Settings;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

public final class HandTransformHelper {
    private static final float PI = (float) Math.PI;
    private static final float TWO_PI = (float) (Math.PI * 2);

    private HandTransformHelper() {}

    /**
     * Applies position, rotation, and scaling transforms to PoseStack.
     * Skips no-op matrix transformations for maximum render efficiency.
     */
    public static void applyTransforms(PoseStack poseStack, boolean enabled, boolean isOffhand) {
        if (!enabled) {
            return;
        }

        HandModelConfig config = Settings.get().hand;

        float x;
        float y;
        float z;
        float rx;
        float ry;
        float rz;
        float scale;

        if (isOffhand) {
            if (config.offhand.mirrorMainHand) {
                x = -(float) config.position.xOffset * 0.01f;
                y = (float) config.position.yOffset * 0.01f;
                z = (float) config.position.zOffset * 0.01f;
                rx = config.position.rotX;
                ry = -config.position.rotY;
                rz = -config.position.rotZ;
                scale = config.offhand.offScale;
            } else {
                x = (float) config.offhand.offX * 0.01f;
                y = (float) config.offhand.offY * 0.01f;
                z = (float) config.offhand.offZ * 0.01f;
                rx = config.offhand.offRotX;
                ry = config.offhand.offRotY;
                rz = config.offhand.offRotZ;
                scale = config.offhand.offScale;
            }
        } else {
            x = (float) config.position.xOffset * 0.01f;
            y = (float) config.position.yOffset * 0.01f;
            z = (float) config.position.zOffset * 0.01f;
            rx = config.position.rotX;
            ry = config.position.rotY;
            rz = config.position.rotZ;
            scale = config.position.scale;
        }

        if (x != 0.0f || y != 0.0f || z != 0.0f) {
            poseStack.translate(x, y, z);
        }

        if (rx != 0.0f) {
            poseStack.mulPose(Axis.XP.rotationDegrees(rx));
        }
        if (ry != 0.0f) {
            poseStack.mulPose(Axis.YP.rotationDegrees(ry));
        }
        if (rz != 0.0f) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
        }

        if (scale != 1.0f) {
            poseStack.scale(scale, scale, scale);
        }
    }

    /**
     * Applies custom swing drift displacement.
     * Returns true if custom drift was applied.
     */
    public static boolean applySwingDrift(PoseStack poseStack, float attackProgress, int handSide) {
        HandModelConfig config = Settings.get().hand;
        int driftX = config.animations.swingDriftX;
        int driftY = config.animations.swingDriftY;
        int driftZ = config.animations.swingDriftZ;

        if (driftX == 0 && driftY == 0 && driftZ == 0) {
            return false;
        }

        float sqrtAttack = Mth.sqrt(attackProgress);
        float dx = ((float) driftX * 0.01f) * Mth.sin(sqrtAttack * PI);
        float dy = ((float) driftY * 0.01f) * Mth.sin(sqrtAttack * TWO_PI);
        float dz = ((float) driftZ * 0.01f) * Mth.sin(attackProgress * PI);

        poseStack.translate((float) handSide * dx, dy, dz);
        return true;
    }

    /**
     * Applies custom swing arc rotation.
     * Returns true if custom arc was applied.
     */
    public static boolean applySwingArc(PoseStack poseStack, HumanoidArm arm, float attackProgress) {
        HandModelConfig config = Settings.get().hand;
        int arcX = config.animations.swingArcX;
        int arcY = config.animations.swingArcY;
        int arcZ = config.animations.swingArcZ;
        boolean counterRot = config.offhand.swingCounterRotation;

        if (arcX == 0 && arcY == 0 && arcZ == 0 && !counterRot) {
            return false;
        }

        int armSide = arm == HumanoidArm.RIGHT ? 1 : -1;
        float lateSwingCurve = Mth.sin(attackProgress * attackProgress * PI);
        float midSwingCurve = Mth.sin(Mth.sqrt(attackProgress) * PI);
        float preY = counterRot ? 45.0f : 0.0f;

        poseStack.mulPose(Axis.YP.rotationDegrees((float) armSide * (preY + lateSwingCurve * (float) arcY)));
        poseStack.mulPose(Axis.ZP.rotationDegrees((float) armSide * midSwingCurve * (float) arcZ));
        poseStack.mulPose(Axis.XP.rotationDegrees(midSwingCurve * (float) arcX));

        if (counterRot) {
            poseStack.mulPose(Axis.YP.rotationDegrees((float) armSide * -preY));
        }

        return true;
    }
}
