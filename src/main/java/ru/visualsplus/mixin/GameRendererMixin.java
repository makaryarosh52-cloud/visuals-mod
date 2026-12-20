package ru.visualsplus.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.AspectRatio;
import ru.visualsplus.module.impl.Fullbright;
import ru.visualsplus.module.impl.NoRender;
import ru.visualsplus.module.impl.RenderTweaks;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    /**
     * Fullbright: makes the lightmap treat the player as having full night
     * vision while the Fullbright module or RenderTweaks FullBright is enabled.
     */
    @Inject(method = "getNightVisionStrength", at = @At("HEAD"), cancellable = true)
    private static void visualsplus$fullbright(LivingEntity entity, float tickDelta,
                                               CallbackInfoReturnable<Float> cir) {
        if (Fullbright.isActive() || RenderTweaks.fullBrightActive()) {
            cir.setReturnValue(1.0f);
        }
    }

    /**
     * NoRender / RenderTweaks: skips the camera tilt applied when the player takes damage.
     */
    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$disableHurtCam(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        if (visualsplus$hideHurtCam()) {
            ci.cancel();
        }
    }

    /**
     * Legacy 1.21.1 name kept as a fallback.
     */
    @Inject(method = "renderHurtCameraEffect", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$disableHurtCamLegacy(float tickDelta, CallbackInfo ci) {
        if (visualsplus$hideHurtCam()) {
            ci.cancel();
        }
    }

    private static boolean visualsplus$hideHurtCam() {
        NoRender noRender = ModuleManager.get(NoRender.class);
        if (noRender != null && noRender.hideHurtCam()) {
            return true;
        }
        RenderTweaks tweaks = RenderTweaks.active();
        return tweaks != null && tweaks.hideHurtCam();
    }

    /**
     * AspectRatio: scales the horizontal projection component so the world is
     * rendered with the configured width/height ratio while HUD stays intact.
     */
    @Inject(method = "getBasicProjectionMatrix", at = @At("RETURN"), cancellable = true, require = 0)
    private void visualsplus$applyAspectRatio(float fovDegrees, CallbackInfoReturnable<Matrix4f> cir) {
        AspectRatio aspectRatio = ModuleManager.get(AspectRatio.class);
        if (aspectRatio == null || !aspectRatio.isEnabled()) {
            return;
        }
        Matrix4f projection = cir.getReturnValue();
        if (projection == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        Window window = client.getWindow();
        float baseAspect = (float) window.getFramebufferWidth() / Math.max(1, window.getFramebufferHeight());
        float desired = aspectRatio.getRatio();
        if (baseAspect > 0f && desired > 0f) {
            projection.m00(projection.m00() * (baseAspect / desired));
        }
    }
}
