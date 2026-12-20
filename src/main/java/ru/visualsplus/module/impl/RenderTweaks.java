package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.module.setting.ToggleSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;

/**
 * Collection of small client-side render fixes and replacements:
 * disables hurt camera tilt, fire overlay, nausea/blindness, pumpkin and
 * underwater overlays, replaces the spyglass scope with a custom reticle and
 * provides a FullBright mode. The actual cancellations are performed by the
 * mixins, which query the helper methods on this module.
 */
public final class RenderTweaks extends Module {
    private final ToggleSetting hurtCam = addSetting(new ToggleSetting("HurtCam", true));
    private final ToggleSetting fireOverlay = addSetting(new ToggleSetting("Fire Overlay", true));
    private final ToggleSetting nauseaBlindness = addSetting(new ToggleSetting("Nausea & Blindness", true));
    private final ToggleSetting pumpkinOverlay = addSetting(new ToggleSetting("Pumpkin Overlay", true));
    private final ToggleSetting waterOverlay = addSetting(new ToggleSetting("Water Overlay", true));
    private final ToggleSetting customScope = addSetting(new ToggleSetting("Custom Scope", true));
    private final ToggleSetting fullBright = addSetting(new ToggleSetting("FullBright", true));
    private final ColorSetting scopeColor = addSetting(new ColorSetting("Scope Color", 0x070B14));
    private final SliderSetting scopeOpacity = addSetting(new SliderSetting("Scope Opacity", 0.88f, 0.30f, 1.00f, 0.01f));

    public RenderTweaks() {
        super("RenderTweaks", "HurtCam, fire, nausea, pumpkin/water overlays, custom spyglass scope and FullBright",
                Category.UTILITIES, 0x5CC8FF, false);
    }

    public static RenderTweaks active() {
        RenderTweaks module = ModuleManager.get(RenderTweaks.class);
        return module != null && module.isEnabled() ? module : null;
    }

    public boolean hideHurtCam() {
        return isEnabled() && hurtCam.get();
    }

    public boolean hideFireOverlay() {
        return isEnabled() && fireOverlay.get();
    }

    public boolean hideNauseaBlindness() {
        return isEnabled() && nauseaBlindness.get();
    }

    public boolean hidePumpkinOverlay() {
        return isEnabled() && pumpkinOverlay.get();
    }

    public boolean hideWaterOverlay() {
        return isEnabled() && waterOverlay.get();
    }

    public boolean customScopeEnabled() {
        return isEnabled() && customScope.get();
    }

    public boolean fullBrightEnabled() {
        return isEnabled() && fullBright.get();
    }

    /**
     * True when either the standalone Fullbright module or RenderTweaks'
     * FullBright option is active.
     */
    public static boolean fullBrightActive() {
        if (Fullbright.isActive()) {
            return true;
        }
        RenderTweaks module = active();
        return module != null && module.fullBright.get();
    }

    // ------------------------------------------------------------------
    // Custom spyglass scope overlay
    // ------------------------------------------------------------------

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        if (!customScopeEnabled()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        if (!client.player.isUsingSpyglass()) {
            return;
        }
        if (!ClientCompat.isFirstPerson(client)) {
            return;
        }
        drawScopeOverlay(context);
    }

    private void drawScopeOverlay(DrawContext context) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        float cx = width / 2f;
        float cy = height / 2f;
        float outerRadius = Math.min(width, height) * 0.5f;
        float radius = outerRadius * 0.965f;
        float radiusSq = radius * radius;

        int baseRgb = scopeColor.getColor();
        int maskColor = ColorUtil.argb(baseRgb, Math.round(scopeOpacity.getFloat() * 255f));
        int ringRgb = ColorUtil.lerpRgb(baseRgb, 0xFFFFFF, 0.72f);
        int ringColor = ColorUtil.argb(ringRgb, 235);
        int glowColor = ColorUtil.argb(ringRgb, 70);
        int reticleColor = ColorUtil.argb(ColorUtil.lerpRgb(baseRgb, 0xFFFFFF, 0.88f), 225);

        // Dark mask outside the circular lens (row by row, 2px steps for speed).
        for (int y = 0; y < height; y += 2) {
            int y2 = Math.min(height, y + 2);
            float dy = (y + 1f) - cy;
            float inside = radiusSq - dy * dy;
            if (inside <= 0f) {
                context.fill(0, y, width, y2, maskColor);
            } else {
                float half = (float) Math.sqrt(inside);
                int left = Math.max(0, Math.round(cx - half));
                int right = Math.min(width, Math.round(cx + half));
                if (left > 0) {
                    context.fill(0, y, left, y2, maskColor);
                }
                if (right < width) {
                    context.fill(right, y, width, y2, maskColor);
                }
            }
        }

        // Soft outer glow ring.
        drawRingBand(context, cx, cy, radius + outerRadius * 0.012f, radius + outerRadius * 0.040f, glowColor);
        // Bright main ring.
        float ringThickness = Math.max(2.5f, outerRadius * 0.016f);
        drawRingBand(context, cx, cy, radius, radius + ringThickness, ringColor);

        // Inner vignette ring for depth.
        drawRingBand(context, cx, cy, radius - outerRadius * 0.055f, radius - outerRadius * 0.035f, glowColor);

        // Reticle.
        int cxi = Math.round(cx);
        int cyi = Math.round(cy);
        int lineLength = Math.max(8, Math.round(outerRadius * 0.11f));
        int gap = Math.max(3, Math.round(outerRadius * 0.025f));
        int thickness = 1;
        context.fill(cxi - lineLength, cyi, cxi - gap, cyi + thickness, reticleColor);
        context.fill(cxi + gap, cyi, cxi + lineLength, cyi + thickness, reticleColor);
        context.fill(cxi, cyi - lineLength, cxi + thickness, cyi - gap, reticleColor);
        context.fill(cxi, cyi + gap, cxi + thickness, cyi + lineLength, reticleColor);

        // Small range ticks around the ring.
        int tickOuter = Math.round(radius - outerRadius * 0.02f);
        int tickInner = Math.round(radius - outerRadius * 0.065f);
        for (int i = 0; i < 4; i++) {
            int x0 = cxi;
            int y0 = cyi;
            if (i == 0) {
                x0 = cxi - tickOuter; y0 = cyi;
            } else if (i == 1) {
                x0 = cxi + tickInner; y0 = cyi;
            } else if (i == 2) {
                x0 = cxi; y0 = cyi - tickOuter;
            } else {
                x0 = cxi; y0 = cyi + tickInner;
            }
            int length = tickOuter - tickInner;
            if (i <= 1) {
                context.fill(x0, y0 - 1, x0 + length, y0 + 1, reticleColor);
            } else {
                context.fill(x0 - 1, y0, x0 + 1, y0 + length, reticleColor);
            }
        }

        // Center dot.
        context.fill(cxi - 1, cyi - 1, cxi + 1, cyi + 1, reticleColor);
    }

    /**
     * Fills the area between two concentric circles by scanning rows.
     */
    private static void drawRingBand(DrawContext context, float cx, float cy, float innerRadius, float outerRadius, int color) {
        if (outerRadius <= 0f || outerRadius <= innerRadius) {
            return;
        }
        int colorArgb = color;
        int height = context.getScaledWindowHeight();
        int width = context.getScaledWindowWidth();
        float outerSq = outerRadius * outerRadius;
        float innerSq = Math.max(0f, innerRadius) * Math.max(0f, innerRadius);
        int yStart = Math.max(0, (int) Math.floor(cy - outerRadius));
        int yEnd = Math.min(height, (int) Math.ceil(cy + outerRadius));
        for (int y = yStart; y < yEnd; y++) {
            float dy = (y + 0.5f) - cy;
            float out = outerSq - dy * dy;
            if (out <= 0f) {
                continue;
            }
            float outHalf = (float) Math.sqrt(out);
            float in = innerSq - dy * dy;
            if (in <= 0f) {
                int left = Math.max(0, Math.round(cx - outHalf));
                int right = Math.min(width, Math.round(cx + outHalf));
                if (right > left) {
                    context.fill(left, y, right, y + 1, colorArgb);
                }
            } else {
                float inHalf = (float) Math.sqrt(in);
                int outLeft = Math.max(0, Math.round(cx - outHalf));
                int outRight = Math.min(width, Math.round(cx + outHalf));
                int inLeft = Math.max(0, Math.round(cx - inHalf));
                int inRight = Math.min(width, Math.round(cx + inHalf));
                if (inLeft > outLeft) {
                    context.fill(outLeft, y, inLeft, y + 1, colorArgb);
                }
                if (outRight > inRight) {
                    context.fill(inRight, y, outRight, y + 1, colorArgb);
                }
            }
        }
    }
}
