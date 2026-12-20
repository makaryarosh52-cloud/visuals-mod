package ru.visualsplus.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.HitColor;
import ru.visualsplus.util.ClientCompat;

/**
 * HitColor: suppresses the vanilla red hurt tint for entities that HitColor
 * highlights itself. The local player is left untouched so first-person damage
 * feedback (and the red vignette connected to it) still works normally.
 * <p>
 * The hurt flag lives in the render state; both its Yarn and intermediary
 * names are written through reflection so the mixin keeps working regardless
 * of whether it runs in a named development environment or production.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "updateRenderState", at = @At("TAIL"), require = 0)
    private void visualsplus$hitColor(LivingEntity entity, LivingEntityRenderState state, float tickDelta, CallbackInfo ci) {
        HitColor hitColor = ModuleManager.get(HitColor.class);
        if (hitColor == null || !hitColor.shouldReplaceVanilla() || entity == null || state == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && entity == client.player) {
            return;
        }
        ClientCompat.setField(state, "hurt", Boolean.FALSE);
        ClientCompat.setField(state, "field_53460", Boolean.FALSE);
    }
}
