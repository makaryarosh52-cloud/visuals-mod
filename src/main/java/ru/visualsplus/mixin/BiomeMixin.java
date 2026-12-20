package ru.visualsplus.mixin;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.visualsplus.module.impl.WorldCustomizer;

/**
 * WorldCustomizer winter mode: makes every biome report snowfall so vanilla
 * weather particles fall as snow even in warm or dry biomes.
 */
@Mixin(Biome.class)
public abstract class BiomeMixin {
    @Inject(method = "getPrecipitation", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$winterPrecipitation(BlockPos pos, int seaLevel,
                                                 CallbackInfoReturnable<Biome.Precipitation> cir) {
        if (WorldCustomizer.isWinterActive()) {
            cir.setReturnValue(Biome.Precipitation.SNOW);
        }
    }

    @Inject(method = "hasPrecipitation", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$winterHasPrecipitation(CallbackInfoReturnable<Boolean> cir) {
        if (WorldCustomizer.isWinterActive()) {
            cir.setReturnValue(true);
        }
    }
}
