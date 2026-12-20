package ru.visualsplus.mixin;

import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.visualsplus.module.impl.WorldCustomizer;

/**
 * WorldCustomizer: custom fog colour (including the icy winter tint) and fog
 * density. Every injector uses {@code require = 0} so a mapping change can
 * never crash the game - the fog options simply fall back to vanilla values.
 */
@Mixin(BackgroundRenderer.class)
public abstract class BackgroundRendererMixin {
    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true, require = 0)
    private static void visualsplus$customFogColor(Camera camera, float tickDelta, ClientWorld world,
                                                   int viewDistance, float skyDarkness,
                                                   CallbackInfoReturnable<Vector4f> cir) {
        WorldCustomizer customizer = WorldCustomizer.active();
        if (customizer == null) {
            return;
        }
        Vector4f color = cir.getReturnValue();
        if (color == null) {
            return;
        }
        if (customizer.winterActive()) {
            int icy = WorldCustomizer.WINTER_FOG_COLOR;
            float r = WorldCustomizer.mixChannel(color.x, icy, 16, 0.42f);
            float g = WorldCustomizer.mixChannel(color.y, icy, 8, 0.42f);
            float b = WorldCustomizer.mixChannel(color.z, icy, 0, 0.42f);
            color.set(r, g, b, color.w);
        }
        if (customizer.customFogActive()) {
            int tint = customizer.getFogColor();
            color.set(
                    WorldCustomizer.colorChannel(tint, 16) / 255f,
                    WorldCustomizer.colorChannel(tint, 8) / 255f,
                    WorldCustomizer.colorChannel(tint, 0) / 255f,
                    color.w);
        }
        cir.setReturnValue(color);
    }

    /**
     * Fog start distance. Density > 1 pulls the fog closer, < 1 pushes it away.
     */
    @ModifyArg(method = "applyFog",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Fog;<init>(FFLnet/minecraft/client/render/FogShape;FFFF)V"),
            index = 0, require = 0)
    private static float visualsplus$fogStart(float start) {
        return visualsplus$adjustFogStart(start);
    }

    /**
     * Fog end distance.
     */
    @ModifyArg(method = "applyFog",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Fog;<init>(FFLnet/minecraft/client/render/FogShape;FFFF)V"),
            index = 1, require = 0)
    private static float visualsplus$fogEnd(float end) {
        return visualsplus$adjustFogEnd(end);
    }

    /**
     * Yarn 1.21.4 also exposes the fog computation as {@code getFog}; both
     * spellings are hooked with {@code require = 0} so whichever exists is used.
     */
    @ModifyArg(method = "getFog",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Fog;<init>(FFLnet/minecraft/client/render/FogShape;FFFF)V"),
            index = 0, require = 0)
    private static float visualsplus$fogStartAlt(float start) {
        return visualsplus$adjustFogStart(start);
    }

    @ModifyArg(method = "getFog",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Fog;<init>(FFLnet/minecraft/client/render/FogShape;FFFF)V"),
            index = 1, require = 0)
    private static float visualsplus$fogEndAlt(float end) {
        return visualsplus$adjustFogEnd(end);
    }

    private static float visualsplus$adjustFogStart(float start) {
        WorldCustomizer customizer = WorldCustomizer.active();
        if (customizer == null) {
            return start;
        }
        float density = customizer.effectiveFogDensity();
        if (Math.abs(density - 1.0f) < 0.001f) {
            return start;
        }
        return Math.max(0f, start / density);
    }

    private static float visualsplus$adjustFogEnd(float end) {
        WorldCustomizer customizer = WorldCustomizer.active();
        if (customizer == null) {
            return end;
        }
        float density = customizer.effectiveFogDensity();
        if (Math.abs(density - 1.0f) < 0.001f) {
            return end;
        }
        return Math.max(1f, end / density);
    }
}
