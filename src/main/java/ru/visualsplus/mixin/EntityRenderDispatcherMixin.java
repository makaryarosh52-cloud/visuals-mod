package ru.visualsplus.mixin;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.HitboxCustomizer;

/**
 * Cancels the vanilla F3+B hitbox renderer while HitboxCustomizer is enabled,
 * because that module draws every hitbox itself with the configured style.
 * The injection is optional ({@code require = 0}) and fails safe: if the
 * target ever changes, vanilla hitboxes simply remain alongside the custom
 * ones instead of crashing.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "renderHitbox", at = @At("HEAD"), cancellable = true, require = 0)
    private static void visualsplus$hideVanillaHitboxes(MatrixStack matrices, VertexConsumer vertices, Entity entity,
                                                        float tickDelta, float red, float green, float blue,
                                                        CallbackInfo ci) {
        HitboxCustomizer hitboxCustomizer = ModuleManager.get(HitboxCustomizer.class);
        if (hitboxCustomizer != null && hitboxCustomizer.isEnabled()) {
            ci.cancel();
        }
    }
}
