package ru.visualsplus.mixin;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.visualsplus.module.impl.WorldCustomizer;
import ru.visualsplus.util.ColorUtil;

/**
 * WorldCustomizer winter mode: tints the client-side sky towards an icy blue.
 */
@Mixin(ClientWorld.class)
public abstract class ClientWorldMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true, require = 0)
    private void visualsplus$winterSkyTint(Vec3d cameraPos, float tickDelta, CallbackInfoReturnable<Integer> cir) {
        WorldCustomizer customizer = WorldCustomizer.active();
        if (customizer == null || !customizer.winterActive()) {
            return;
        }
        Integer original = cir.getReturnValue();
        if (original == null) {
            return;
        }
        cir.setReturnValue(ColorUtil.lerpRgb(original, WorldCustomizer.WINTER_SKY_COLOR, 0.45f));
    }
}
