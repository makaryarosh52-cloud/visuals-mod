package ru.visualsplus.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.CustomCrosshair;
import ru.visualsplus.module.impl.NoRender;
import ru.visualsplus.module.impl.RenderTweaks;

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
     * NoRender / RenderTweaks: removes the swirling nausea overlay.
     * {@code renderPortalOverlay} is the legacy 1.21.1 name, kept as a fallback.
     */
    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$hidePortalOverlay(DrawContext context, float nauseaStrength, CallbackInfo ci) {
        if (visualsplus$hideNausea()) {
            ci.cancel();
        }
    }

    /**
     * NoRender / RenderTweaks: removes the nausea overlay.
     */
    @Inject(method = "renderNauseaOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$hideNauseaOverlay(DrawContext context, float tickDelta, CallbackInfo ci) {
        if (visualsplus$hideNausea()) {
            ci.cancel();
        }
    }

    /**
     * RenderTweaks: replaces the vanilla spyglass scope with the custom overlay
     * drawn from {@link RenderTweaks#onHudRender}.
     */
    @Inject(method = "renderSpyglassOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$hideSpyglassOverlay(DrawContext context, float scale, CallbackInfo ci) {
        RenderTweaks tweaks = RenderTweaks.active();
        if (tweaks != null && tweaks.customScopeEnabled()) {
            ci.cancel();
        }
    }

    /**
     * RenderTweaks: removes the carved-pumpkin blur and the powder-snow/water
     * texture overlays.
     */
    @Inject(method = "renderOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void visualsplus$hideTextureOverlay(DrawContext context, Identifier texture, float opacity, CallbackInfo ci) {
        if (texture == null) {
            return;
        }
        RenderTweaks tweaks = RenderTweaks.active();
        if (tweaks == null) {
            return;
        }
        String path = texture.getPath();
        if (path.contains("pumpkin") && tweaks.hidePumpkinOverlay()) {
            ci.cancel();
        } else if (path.contains("water") && tweaks.hideWaterOverlay()) {
            ci.cancel();
        }
    }

    private static boolean visualsplus$hideNausea() {
        NoRender noRender = ModuleManager.get(NoRender.class);
        if (noRender != null && noRender.hideNauseaBlindness()) {
            return true;
        }
        RenderTweaks tweaks = RenderTweaks.active();
        return tweaks != null && tweaks.hideNauseaBlindness();
    }
}
