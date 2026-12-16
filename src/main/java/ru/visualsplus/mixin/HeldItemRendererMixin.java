package ru.visualsplus.mixin;

import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.SwingAnimation;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    /**
     * SwingAnimation: replaces the vanilla item-swing transform.
     */
    @Inject(method = "applyItemArmAttackTransform", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$customItemSwing(MatrixStack matrices, Arm arm, float swingProgress, CallbackInfo ci) {
        applyCustomSwing(matrices, arm, swingProgress, ci);
    }

    /**
     * SwingAnimation: replaces the vanilla empty-hand swing transform.
     */
    @Inject(method = "applySwingOffset", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$customArmSwing(MatrixStack matrices, Arm arm, float swingProgress, CallbackInfo ci) {
        applyCustomSwing(matrices, arm, swingProgress, ci);
    }

    private static void applyCustomSwing(MatrixStack matrices, Arm arm, float swingProgress, CallbackInfo ci) {
        SwingAnimation swingAnimation = ModuleManager.get(SwingAnimation.class);
        if (swingAnimation != null && swingAnimation.isEnabled()) {
            swingAnimation.applySwingTransform(matrices, arm, swingProgress);
            ci.cancel();
        }
    }
}
