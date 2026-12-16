package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.BooleanSetting;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.NumberSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

/**
 * Minimal, fully configurable crosshair drawn at the centre of the screen.
 */
public final class CustomCrosshair extends Module {
    private final NumberSetting lengthSetting = addSetting(new NumberSetting("Length", 6f, 2f, 20f, 0.5f));
    private final NumberSetting thicknessSetting = addSetting(new NumberSetting("Thickness", 2f, 1f, 6f, 0.5f));
    private final NumberSetting gapSetting = addSetting(new NumberSetting("Gap", 3f, 0f, 12f, 0.5f));
    private final BooleanSetting dotSetting = addSetting(new BooleanSetting("Center Dot", true));
    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.CYAN));

    public CustomCrosshair() {
        super("CustomCrosshair", "Minimal customizable crosshair", Category.HUD, ColorUtil.CYAN, false);
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        if (client.player.isSpectator()) {
            return;
        }

        float length = lengthSetting.getFloat();
        float thickness = thicknessSetting.getFloat();
        float gap = gapSetting.getFloat();
        int color = ColorUtil.opaque(colorSetting.getColor());
        int shadow = 0x55000000;

        float centerX = context.getScaledWindowWidth() / 2f;
        float centerY = context.getScaledWindowHeight() / 2f;
        float halfThickness = thickness * 0.5f;

        // Left and right arms.
        drawBar(context, centerX - gap - length, centerY - halfThickness, length, thickness, halfThickness, color, shadow);
        drawBar(context, centerX + gap, centerY - halfThickness, length, thickness, halfThickness, color, shadow);

        // Top and bottom arms.
        drawBar(context, centerX - halfThickness, centerY - gap - length, thickness, length, halfThickness, color, shadow);
        drawBar(context, centerX - halfThickness, centerY + gap, thickness, length, halfThickness, color, shadow);

        if (dotSetting.get()) {
            float dotSize = thickness + 1.5f;
            float dotX = centerX - dotSize * 0.5f;
            float dotY = centerY - dotSize * 0.5f;
            float radius = dotSize * 0.5f;
            Render2DUtil.fillRounded(context, dotX + 0.6f, dotY + 0.8f, dotSize, dotSize, radius, shadow);
            Render2DUtil.fillRounded(context, dotX, dotY, dotSize, dotSize, radius, color);
        }
    }

    private static void drawBar(DrawContext context, float x, float y, float width, float height,
                                float radius, int color, int shadow) {
        Render2DUtil.fillRounded(context, x + 0.6f, y + 0.8f, width, height, radius, shadow);
        Render2DUtil.fillRounded(context, x, y, width, height, radius, color);
    }
}
