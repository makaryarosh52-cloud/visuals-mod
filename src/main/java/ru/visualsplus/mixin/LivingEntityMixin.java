package ru.visualsplus.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.NoRender;
import ru.visualsplus.module.impl.RenderTweaks;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    /**
     * NoRender: hides nausea and blindness from all client-side rendering
     * queries (camera roll, fog, portal overlay and status icons).
     */
    @Inject(method = "hasStatusEffect", at = @At("HEAD"), cancellable = true)
    private void visualsplus$hideStatusEffect(RegistryEntry<StatusEffect> effect, CallbackInfoReturnable<Boolean> cir) {
        if (visualsplus$shouldHide(effect)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getStatusEffect", at = @At("HEAD"), cancellable = true)
    private void visualsplus$hideStatusEffectInstance(RegistryEntry<StatusEffect> effect, CallbackInfoReturnable<StatusEffectInstance> cir) {
        if (visualsplus$shouldHide(effect)) {
            cir.setReturnValue(null);
        }
    }

    private static boolean visualsplus$shouldHide(RegistryEntry<StatusEffect> effect) {
        if (effect == null || effect.value() == null) {
            return false;
        }
        NoRender noRender = ModuleManager.get(NoRender.class);
        RenderTweaks tweaks = RenderTweaks.active();
        boolean hide = (noRender != null && noRender.hideNauseaBlindness())
                || (tweaks != null && tweaks.hideNauseaBlindness());
        if (!hide) {
            return false;
        }
        StatusEffect value = effect.value();
        return value == StatusEffects.NAUSEA.value() || value == StatusEffects.BLINDNESS.value();
    }
}
