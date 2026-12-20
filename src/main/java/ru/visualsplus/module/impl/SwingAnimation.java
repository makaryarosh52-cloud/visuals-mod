package ru.visualsplus.module.impl;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ColorUtil;

/**
 * Replaces the vanilla first-person attack transform with one of five stylised
 * swing animations: Smooth, Spin, Block, Bonk and Push. The Speed slider warps
 * the swing progress curve so animations can feel snappier or heavier.
 * Applied from a mixin on HeldItemRenderer.
 */
public final class SwingAnimation extends Module {
    private final ModeSetting mode = addSetting(new ModeSetting(
            "Mode", "Smooth", "Smooth", "Spin", "Block", "Bonk", "Push"));
    private final SliderSetting speed = addSetting(new SliderSetting("Speed", 1.0f, 0.25f, 3.0f, 0.05f));
    private final SliderSetting angle = addSetting(new SliderSetting("Angle", 90f, 20f, 180f, 1f));

    public SwingAnimation() {
        super("SwingAnimation", "Custom hand and sword swing animation", Category.UTILITIES, ColorUtil.GREEN, true);
    }

    /**
     * Called by the mixin instead of the vanilla attack transform.
     */
    public void applySwingTransform(MatrixStack matrices, Arm arm, float swingProgress) {
        float speedValue = Math.max(0.1f, speed.getFloat());
        float angleScale = angle.getFloat() / 90f;
        float clamped = MathHelper.clamp(swingProgress, 0f, 1f);
        // Speed > 1 reaches the end of the swing earlier, speed < 1 stretches it.
        float progress = 1f - (float) Math.pow(1f - clamped, speedValue);
        int side = arm == Arm.RIGHT ? 1 : -1;

        if (mode.is("Spin")) {
            applySpin(matrices, progress, side, angleScale);
        } else if (mode.is("Block")) {
            applyBlock(matrices, progress, side, angleScale);
        } else if (mode.is("Bonk")) {
            applyBonk(matrices, progress, side, angleScale);
        } else if (mode.is("Push")) {
            applyPush(matrices, progress, side, angleScale);
        } else {
            applySmooth(matrices, progress, side, angleScale);
        }
    }

    private static void applySmooth(MatrixStack matrices, float progress, int side, float angleScale) {
        float eased = progress * progress * (3f - 2f * progress);
        float arc = MathHelper.sin(eased * (float) Math.PI);
        float secondary = MathHelper.sin(eased * (float) Math.PI * 2f) * 0.2f;
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (32f * arc + 14f * secondary) * angleScale));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -22f * arc * angleScale));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((-78f * arc + 10f * secondary) * angleScale));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -16f * arc * angleScale));
        matrices.translate(0f, 0.05f * arc, -0.08f * arc);
    }

    private static void applySpin(MatrixStack matrices, float progress, int side, float angleScale) {
        float spin = progress * 360f * angleScale;
        float arc = MathHelper.sin(progress * (float) Math.PI);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 28f * angleScale * arc));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -18f * angleScale * arc));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-spin));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 22f * angleScale * arc));
        matrices.translate(0f, 0.04f * arc, -0.10f * arc * angleScale);
    }

    private static void applyBlock(MatrixStack matrices, float progress, int side, float angleScale) {
        float arc = MathHelper.sin(progress * (float) Math.PI);
        matrices.translate(0f, 0.06f * arc, -0.18f * arc * angleScale);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 38f * angleScale * arc));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 24f * angleScale * arc));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-32f * angleScale * arc));
    }

    private static void applyBonk(MatrixStack matrices, float progress, int side, float angleScale) {
        // Lift the weapon high during the first part of the swing, then slam it
        // down and forward for a heavy overhead "bonk".
        float lift = MathHelper.sin(Math.min(1f, progress * 1.65f) * (float) Math.PI);
        float strikeWindow = MathHelper.clamp((progress - 0.30f) / 0.70f, 0f, 1f);
        float strike = MathHelper.sin(strikeWindow * (float) Math.PI);
        float slam = strike * strike;
        float arc = MathHelper.sin(progress * (float) Math.PI);

        matrices.translate(0f, 0.16f * lift - 0.11f * slam, -0.05f * arc - 0.15f * slam);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((-68f * lift + 62f * slam) * angleScale));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (22f * lift - 14f * slam) * angleScale));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 12f * slam * angleScale));
    }

    private static void applyPush(MatrixStack matrices, float progress, int side, float angleScale) {
        // Pull the hand back briefly, then thrust it straight forward.
        float windupT = MathHelper.clamp(progress / 0.28f, 0f, 1f);
        float windup = MathHelper.sin(windupT * (float) Math.PI * 0.5f) * (1f - windupT * windupT);
        float thrustT = MathHelper.clamp((progress - 0.22f) / 0.78f, 0f, 1f);
        float thrust = (float) Math.pow(MathHelper.sin(thrustT * (float) Math.PI), 1.35f);
        float arc = MathHelper.sin(progress * (float) Math.PI);

        matrices.translate(0f, 0.035f * thrust + 0.02f * arc, -0.34f * thrust + 0.10f * windup);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((-14f * thrust + 18f * windup) * angleScale));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -22f * thrust * angleScale));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (8f * windup + 10f * thrust) * angleScale));
    }
}
