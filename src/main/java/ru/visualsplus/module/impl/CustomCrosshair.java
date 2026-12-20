package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.LivingEntity;
import ru.visualsplus.gui.ClickGuiScreen;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.module.setting.ToggleSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

/**
 * Fully configurable crosshair drawn at the centre of the screen. Supports
 * length, thickness, gap, centre dot, a crisp outline and a dynamic mode that
 * expands the crosshair while moving and pulses on every attack.
 */
public final class CustomCrosshair extends Module {
    private final SliderSetting lengthSetting = addSetting(new SliderSetting("Length", 6f, 2f, 20f, 0.5f));
    private final SliderSetting thicknessSetting = addSetting(new SliderSetting("Thickness", 2f, 1f, 6f, 0.5f));
    private final SliderSetting gapSetting = addSetting(new SliderSetting("Gap", 3f, 0f, 12f, 0.5f));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Scale", 1.0f, 0.5f, 2.5f, 0.05f));
    private final ToggleSetting dotSetting = addSetting(new ToggleSetting("Center Dot", true));
    private final ToggleSetting outlineSetting = addSetting(new ToggleSetting("Outline", true));
    private final ToggleSetting dynamicSetting = addSetting(new ToggleSetting("Dynamic", true));
    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.CYAN));

    private float attackPulse;
    private float movementExpand;
    private long lastFrameNanos;

    public CustomCrosshair() {
        super("CustomCrosshair", "Dynamic customizable crosshair with outline and attack pulse", Category.HUD, ColorUtil.CYAN, false);
    }

    @Override
    protected void onDisable() {
        attackPulse = 0f;
        movementExpand = 0f;
        lastFrameNanos = 0L;
    }

    /**
     * Called when the local player attacks an entity; triggers the expansion
     * pulse while Dynamic mode is enabled.
     */
    public void onAttack(LivingEntity target) {
        if (!isEnabled()) {
            return;
        }
        attackPulse = 1f;
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        if (client.player.isSpectator() || client.currentScreen instanceof ClickGuiScreen) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));

        attackPulse *= (float) Math.exp(-dt * 9f);
        if (attackPulse < 0.004f) {
            attackPulse = 0f;
        }

        boolean dynamic = dynamicSetting.get();
        float movementTarget = 0f;
        if (dynamic) {
            double vx = client.player.getVelocity().x;
            double vz = client.player.getVelocity().z;
            double horizontal = Math.sqrt(vx * vx + vz * vz);
            movementTarget = (float) Math.min(1.0, horizontal / 0.24);
        }
        movementExpand += (movementTarget - movementExpand) * (1f - (float) Math.exp(-dt * 10f));
        if (movementExpand < 0.002f) {
            movementExpand = 0f;
        }

        float expansion = dynamic ? movementExpand * 3.5f + attackPulse * 3.0f : 0f;
        float crosshairScale = scaleSetting.getFloat();
        float length = lengthSetting.getFloat() * crosshairScale * (1f + attackPulse * 0.08f);
        float thickness = thicknessSetting.getFloat() * crosshairScale;
        float gap = (gapSetting.getFloat() + expansion) * crosshairScale;
        boolean outline = outlineSetting.get();
        int color = ColorUtil.opaque(colorSetting.getColor());

        float centerX = context.getScaledWindowWidth() / 2f;
        float centerY = context.getScaledWindowHeight() / 2f;
        float halfThickness = thickness * 0.5f;

        // Left and right arms.
        drawBar(context, centerX - gap - length, centerY - halfThickness, length, thickness, halfThickness, color, outline);
        drawBar(context, centerX + gap, centerY - halfThickness, length, thickness, halfThickness, color, outline);

        // Top and bottom arms.
        drawBar(context, centerX - halfThickness, centerY - gap - length, thickness, length, halfThickness, color, outline);
        drawBar(context, centerX - halfThickness, centerY + gap, thickness, length, halfThickness, color, outline);

        if (dotSetting.get()) {
            float dotSize = thickness + 1.6f + attackPulse * 0.8f;
            float dotX = centerX - dotSize * 0.5f;
            float dotY = centerY - dotSize * 0.5f;
            float radius = dotSize * 0.5f;
            drawDot(context, dotX, dotY, dotSize, radius, color, outline);
        }
    }

    private static void drawBar(DrawContext context, float x, float y, float width, float height,
                                float radius, int color, boolean outline) {
        if (outline) {
            Render2DUtil.fillRounded(context, x - 1.1f, y - 1.1f, width + 2.2f, height + 2.2f,
                    radius + 1.1f, 0xD905070C);
        } else {
            Render2DUtil.fillRounded(context, x + 0.6f, y + 0.8f, width, height, radius, 0x55000000);
        }
        Render2DUtil.fillRounded(context, x, y, width, height, radius, color);
    }

    private static void drawDot(DrawContext context, float x, float y, float size, float radius,
                                int color, boolean outline) {
        if (outline) {
            Render2DUtil.fillRounded(context, x - 1.1f, y - 1.1f, size + 2.2f, size + 2.2f,
                    radius + 1.1f, 0xD905070C);
        } else {
            Render2DUtil.fillRounded(context, x + 0.6f, y + 0.8f, size, size, radius, 0x55000000);
        }
        Render2DUtil.fillRounded(context, x, y, size, size, radius, color);
    }
}
