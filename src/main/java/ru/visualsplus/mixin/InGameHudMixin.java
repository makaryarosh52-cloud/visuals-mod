package ru.visualsplus.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.CustomCrosshair;
import ru.visualsplus.module.impl.NoRender;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    /**
     * CustomCrosshair: replaces the vanilla crosshair with the module renderer.
     */
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$hideVanillaCrosshair(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        CustomCrosshair crosshair = ModuleManager.get(CustomCrosshair.class);
        if (crosshair != null && crosshair.isEnabled()) {
            ci.cancel();
        }
    }

    /**
     * NoRender: removes the full-screen fire overlay while burning.
     */
    @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$hideFireOverlay(DrawContext context, CallbackInfo ci) {
        NoRender noRender = ModuleManager.get(NoRender.class);
        if (noRender != null && noRender.hideFireOverlay()) {
            ci.cancel();
        }
    }

    /**
     * NoRender: removes the swirling nether-portal / nausea overlay.
     */
    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$hidePortalOverlay(DrawContext context, float nauseaStrength, CallbackInfo ci) {
        NoRender noRender = ModuleManager.get(NoRender.class);
        if (noRender != null && noRender.hideNauseaBlindness()) {
            ci.cancel();
        }
    }
}
