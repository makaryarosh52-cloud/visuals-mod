package ru.visualsplus.module.impl;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ColorUtil;

/**
 * Per-hand first-person item/arm transform. Each hand has independent
 * position, rotation and scale sliders for X/Y/Z. The transform is applied by
 * {@code HeldItemRendererMixin} right after the vanilla equip offset so that
 * positions and rotations are relative to the held hand origin.
 */
public final class CustomHand extends Module {
    // Right hand.
    private final SliderSetting rightPosX = addSetting(new SliderSetting("Right Pos X", 0f, -0.6f, 0.6f, 0.01f));
    private final SliderSetting rightPosY = addSetting(new SliderSetting("Right Pos Y", 0f, -0.6f, 0.6f, 0.01f));
    private final SliderSetting rightPosZ = addSetting(new SliderSetting("Right Pos Z", 0f, -0.6f, 0.6f, 0.01f));
    private final SliderSetting rightRotX = addSetting(new SliderSetting("Right Rot X", 0f, -180f, 180f, 1f));
    private final SliderSetting rightRotY = addSetting(new SliderSetting("Right Rot Y", 0f, -180f, 180f, 1f));
    private final SliderSetting rightRotZ = addSetting(new SliderSetting("Right Rot Z", 0f, -180f, 180f, 1f));
    private final SliderSetting rightScaleX = addSetting(new SliderSetting("Right Scale X", 1f, 0.25f, 2f, 0.05f));
    private final SliderSetting rightScaleY = addSetting(new SliderSetting("Right Scale Y", 1f, 0.25f, 2f, 0.05f));
    private final SliderSetting rightScaleZ = addSetting(new SliderSetting("Right Scale Z", 1f, 0.25f, 2f, 0.05f));

    // Left hand.
    private final SliderSetting leftPosX = addSetting(new SliderSetting("Left Pos X", 0f, -0.6f, 0.6f, 0.01f));
    private final SliderSetting leftPosY = addSetting(new SliderSetting("Left Pos Y", 0f, -0.6f, 0.6f, 0.01f));
    private final SliderSetting leftPosZ = addSetting(new SliderSetting("Left Pos Z", 0f, -0.6f, 0.6f, 0.01f));
    private final SliderSetting leftRotX = addSetting(new SliderSetting("Left Rot X", 0f, -180f, 180f, 1f));
    private final SliderSetting leftRotY = addSetting(new SliderSetting("Left Rot Y", 0f, -180f, 180f, 1f));
    private final SliderSetting leftRotZ = addSetting(new SliderSetting("Left Rot Z", 0f, -180f, 180f, 1f));
    private final SliderSetting leftScaleX = addSetting(new SliderSetting("Left Scale X", 1f, 0.25f, 2f, 0.05f));
    private final SliderSetting leftScaleY = addSetting(new SliderSetting("Left Scale Y", 1f, 0.25f, 2f, 0.05f));
    private final SliderSetting leftScaleZ = addSetting(new SliderSetting("Left Scale Z", 1f, 0.25f, 2f, 0.05f));

    public CustomHand() {
        super("CustomHand", "Per-hand position, rotation and scale", Category.UTILITIES, ColorUtil.GREEN, false);
    }

    /**
     * Called by the mixin after the vanilla equip offset for the given arm.
     */
    public void applyTransform(MatrixStack matrices, Arm arm) {
        if (!isEnabled()) {
            return;
        }
        boolean right = arm == Arm.RIGHT;
        float posX = right ? rightPosX.getFloat() : leftPosX.getFloat();
        float posY = right ? rightPosY.getFloat() : leftPosY.getFloat();
        float posZ = right ? rightPosZ.getFloat() : leftPosZ.getFloat();
        float rotX = right ? rightRotX.getFloat() : leftRotX.getFloat();
        float rotY = right ? rightRotY.getFloat() : leftRotY.getFloat();
        float rotZ = right ? rightRotZ.getFloat() : leftRotZ.getFloat();
        float scaleX = right ? rightScaleX.getFloat() : leftScaleX.getFloat();
        float scaleY = right ? rightScaleY.getFloat() : leftScaleY.getFloat();
        float scaleZ = right ? rightScaleZ.getFloat() : leftScaleZ.getFloat();

        matrices.translate(posX, posY, posZ);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rotX));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(rotY));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotZ));
        matrices.scale(scaleX, scaleY, scaleZ);
    }
}
