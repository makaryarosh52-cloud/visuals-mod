package ru.visualsplus.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.NoRender;
import ru.visualsplus.module.impl.RenderTweaks;

/**
 * In 1.21.4 the first-person fire and underwater overlays are rendered by
 * {@link InGameOverlayRenderer}. These hooks let NoRender and RenderTweaks
 * cancel them.
 */
@Mixin(InGameOverlayRenderer.class)
public abstract class InGameOverlayRendererMixin {
    /**
     * NoRender / RenderTweaks: removes the screen fire overlay while burning.
     */
    @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private static void visualsplus$hideFireOverlay(MinecraftClient client, MatrixStack matrices,
                                                     VertexConsumerProvider vertexConsumers, CallbackInfo ci) {
        NoRender noRender = ModuleManager.get(NoRender.class);
        if (noRender != null && noRender.hideFireOverlay()) {
            ci.cancel();
            return;
        }
        RenderTweaks tweaks = RenderTweaks.active();
        if (tweaks != null && tweaks.hideFireOverlay()) {
            ci.cancel();
        }
    }

    /**
     * RenderTweaks: removes the underwater screen overlay.
     */
    @Inject(method = "renderUnderwaterOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private static void visualsplus$hideUnderwaterOverlay(MinecraftClient client, MatrixStack matrices,
                                                          VertexConsumerProvider vertexConsumers, CallbackInfo ci) {
        RenderTweaks tweaks = RenderTweaks.active();
        if (tweaks != null && tweaks.hideWaterOverlay()) {
            ci.cancel();
        }
    }
}
