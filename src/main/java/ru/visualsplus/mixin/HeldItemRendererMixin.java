package ru.visualsplus.mixin;

import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.CustomHand;
import ru.visualsplus.module.impl.SwingAnimation;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    /**
     * CustomHand: applies per-hand position, rotation and scale right after the
     * vanilla equip offset, so the transform is relative to the hand origin.
     */
    @Inject(method = "applyEquipOffset", at = @At("TAIL"), require = 0)
    private void visualsplus$customHandTransform(MatrixStack matrices, Arm arm, float equipProgress, CallbackInfo ci) {
        CustomHand customHand = ModuleManager.get(CustomHand.class);
        if (customHand != null && customHand.isEnabled()) {
            customHand.applyTransform(matrices, arm);
        }
    }

    /**
     * SwingAnimation: replaces the vanilla item-swing transform. Vanilla
     * routes held-item rendering (including the default item branch) through
     * this method, so all held-item swings use the selected animation.
     */
    @Inject(method = "applySwingOffset", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$customItemSwing(MatrixStack matrices, Arm arm, float swingProgress, CallbackInfo ci) {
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
