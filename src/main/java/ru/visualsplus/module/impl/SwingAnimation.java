package ru.visualsplus.module.impl;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.NumberSetting;
import ru.visualsplus.util.ColorUtil;

/**
 * Replaces the vanilla first-person attack transform with one of three
 * stylised swing animations. Applied from a mixin on HeldItemRenderer.
 */
public final class SwingAnimation extends Module {
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Smooth", "Smooth", "Spin", "Block"));
    private final NumberSetting speed = addSetting(new NumberSetting("Speed", 1.0f, 0.25f, 3.0f, 0.05f));
    private final NumberSetting angle = addSetting(new NumberSetting("Angle", 90f, 20f, 180f, 1f));

    public SwingAnimation() {
        super("SwingAnimation", "Custom hand and sword swing animation", Category.VISUALS, ColorUtil.GREEN, true);
    }

    /**
     * Called by the mixin instead of the vanilla attack transform.
     */
    public void applySwingTransform(MatrixStack matrices, Arm arm, float swingProgress) {
        float speedValue = Math.max(0.1f, speed.getFloat());
        float angleScale = angle.getFloat() / 90f;
        float clamped = MathHelper.clamp(swingProgress, 0f, 1f);
        float progress = 1f - (float) Math.pow(1f - clamped, speedValue);
        int side = arm == Arm.RIGHT ? 1 : -1;

        if (mode.is("Spin")) {
            float spin = progress * 360f * angleScale;
            float arc = MathHelper.sin(progress * (float) Math.PI);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 28f * angleScale * arc));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -18f * angleScale * arc));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-spin));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 22f * angleScale * arc));
            matrices.translate(0f, 0.04f * arc, -0.10f * arc * angleScale);
        } else if (mode.is("Block")) {
            float arc = MathHelper.sin(progress * (float) Math.PI);
            matrices.translate(0f, 0.06f * arc, -0.18f * arc * angleScale);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 38f * angleScale * arc));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 24f * angleScale * arc));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-32f * angleScale * arc));
        } else {
            float eased = progress * progress * (3f - 2f * progress);
            float arc = MathHelper.sin(eased * (float) Math.PI);
            float secondary = MathHelper.sin(eased * (float) Math.PI * 2f) * 0.2f;
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (32f * arc + 14f * secondary) * angleScale));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -22f * arc * angleScale));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((-78f * arc + 10f * secondary) * angleScale));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -16f * arc * angleScale));
            matrices.translate(0f, 0.05f * arc, -0.08f * arc);
        }
    }
}
