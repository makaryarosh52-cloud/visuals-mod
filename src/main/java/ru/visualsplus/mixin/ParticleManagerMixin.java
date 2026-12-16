package ru.visualsplus.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleType;
import net.minecraft.particle.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.NoRender;

@Mixin(ParticleManager.class)
public abstract class ParticleManagerMixin {
    /**
     * NoRender: blocks explosion and explosion-emitter particles.
     */
    @Inject(method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$hideExplosionParticles(ParticleEffect parameters, double x, double y, double z,
                                                    double velocityX, double velocityY, double velocityZ,
                                                    CallbackInfoReturnable<Particle> cir) {
        if (parameters == null) {
            return;
        }
        NoRender noRender = ModuleManager.get(NoRender.class);
        if (noRender == null || !noRender.hideExplosionParticles()) {
            return;
        }
        ParticleType<?> type = parameters.getType();
        if (type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER) {
            cir.setReturnValue(null);
        }
    }
}
