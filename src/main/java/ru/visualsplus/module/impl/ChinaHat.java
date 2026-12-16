package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.NumberSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.WorldRenderUtil;

/**
 * Translucent gradient cone hat above the player's head.
 * It is rendered in world space, so it is visible for other players in third person.
 */
public final class ChinaHat extends Module {
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final int SEGMENTS = 48;

    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.PINK));
    private final NumberSetting radiusSetting = addSetting(new NumberSetting("Radius", 0.62f, 0.35f, 1.05f, 0.01f));
    private final NumberSetting heightSetting = addSetting(new NumberSetting("Height", 0.52f, 0.25f, 0.95f, 0.01f));
    private final NumberSetting opacitySetting = addSetting(new NumberSetting("Opacity", 0.68f, 0.15f, 1.0f, 0.01f));
    private final ModeSetting styleSetting = addSetting(new ModeSetting("Style", "Classic", "Classic", "Minimal"));
    private final ModeSetting gradientSetting = addSetting(new ModeSetting("Gradient", "Vertical", "Vertical", "Rainbow"));

    private final long startNanos = System.nanoTime();

    public ChinaHat() {
        super("ChinaHat", "Translucent gradient cone hat above the player", Category.VISUALS, ColorUtil.PINK, true);
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }

        Vec3d camera = context.camera().getPos();
        Matrix4f matrix = context.matrixStack().peek().getPositionMatrix();
        float cx = (float) (player.getX() - camera.x);
        float baseY = (float) (player.getY() + player.getHeight() + 0.035 - camera.y);
        float cz = (float) (player.getZ() - camera.z);

        float radius = radiusSetting.getFloat();
        float height = heightSetting.getFloat();
        float opacity = opacitySetting.getFloat();
        boolean classic = styleSetting.is("Classic");
        boolean rainbow = gradientSetting.is("Rainbow");
        double time = (System.nanoTime() - startNanos) / 1_000_000_000.0;
        int baseRgb = colorSetting.getColor();

        BufferBuilder buffer = WorldRenderUtil.beginTranslucentTriangles();

        // Lateral surface of the cone: a soft gradient from the rim to the apex.
        for (int i = 0; i < SEGMENTS; i++) {
            float angle0 = TAU * i / SEGMENTS;
            float angle1 = TAU * (i + 1) / SEGMENTS;
            float cos0 = (float) Math.cos(angle0);
            float sin0 = (float) Math.sin(angle0);
            float cos1 = (float) Math.cos(angle1);
            float sin1 = (float) Math.sin(angle1);

            int rim0 = segmentColor(baseRgb, rainbow, i / (float) SEGMENTS, time, 0f);
            int rim1 = segmentColor(baseRgb, rainbow, (i + 1) / (float) SEGMENTS, time, 0f);
            int top0 = segmentColor(baseRgb, rainbow, i / (float) SEGMENTS, time, 1f);
            int top1 = segmentColor(baseRgb, rainbow, (i + 1) / (float) SEGMENTS, time, 1f);
            int apexColor = ColorUtil.lerpRgb(top0, top1, 0.5f);

            float rimAlpha = opacity * 0.66f;
            float apexAlpha = opacity * 0.16f;

            float x0 = cx + radius * cos0;
            float z0 = cz + radius * sin0;
            float x1 = cx + radius * cos1;
            float z1 = cz + radius * sin1;

            WorldRenderUtil.vertex(buffer, matrix, x0, baseY, z0, rim0, rimAlpha);
            WorldRenderUtil.vertex(buffer, matrix, x1, baseY, z1, rim1, rimAlpha);
            WorldRenderUtil.vertex(buffer, matrix, cx, baseY + height, cz, apexColor, apexAlpha);

            // Faint inner wall gives the translucent cone some volume.
            WorldRenderUtil.vertex(buffer, matrix, x1, baseY, z1, rim1, rimAlpha * 0.35f);
            WorldRenderUtil.vertex(buffer, matrix, x0, baseY, z0, rim0, rimAlpha * 0.35f);
            WorldRenderUtil.vertex(buffer, matrix, cx, baseY + height * 0.92f, cz, apexColor, apexAlpha * 0.5f);
        }

        if (classic) {
            // Wide translucent brim around the base of the cone.
            float outerRadius = radius * 1.24f;
            float brimY = baseY - 0.025f;
            for (int i = 0; i < SEGMENTS; i++) {
                float angle0 = TAU * i / SEGMENTS;
                float angle1 = TAU * (i + 1) / SEGMENTS;
                float cos0 = (float) Math.cos(angle0);
                float sin0 = (float) Math.sin(angle0);
                float cos1 = (float) Math.cos(angle1);
                float sin1 = (float) Math.sin(angle1);

                int rgb0 = segmentColor(baseRgb, rainbow, i / (float) SEGMENTS, time, 0.15f);
                int rgb1 = segmentColor(baseRgb, rainbow, (i + 1) / (float) SEGMENTS, time, 0.15f);
                float innerAlpha = opacity * 0.42f;

                float ix0 = cx + radius * 0.96f * cos0;
                float iz0 = cz + radius * 0.96f * sin0;
                float ix1 = cx + radius * 0.96f * cos1;
                float iz1 = cz + radius * 0.96f * sin1;
                float ox0 = cx + outerRadius * cos0;
                float oz0 = cz + outerRadius * sin0;
                float ox1 = cx + outerRadius * cos1;
                float oz1 = cz + outerRadius * sin1;

                WorldRenderUtil.vertex(buffer, matrix, ix0, brimY, iz0, rgb0, innerAlpha);
                WorldRenderUtil.vertex(buffer, matrix, ix1, brimY, iz1, rgb1, innerAlpha);
                WorldRenderUtil.vertex(buffer, matrix, ox1, brimY, oz1, rgb1, 0f);

                WorldRenderUtil.vertex(buffer, matrix, ix0, brimY, iz0, rgb0, innerAlpha);
                WorldRenderUtil.vertex(buffer, matrix, ox1, brimY, oz1, rgb1, 0f);
                WorldRenderUtil.vertex(buffer, matrix, ox0, brimY, oz0, rgb0, 0f);
            }
        }

        WorldRenderUtil.endTranslucentTriangles(buffer);
    }

    private static int segmentColor(int baseRgb, boolean rainbow, float around, double time, float vertical) {
        if (rainbow) {
            float hue = (float) (time * 0.12 + around + vertical * 0.18);
            return ColorUtil.hsvToRgb(hue, 0.78f, 1f);
        }
        if (vertical <= 0f) {
            // Slightly darker rim for a readable gradient.
            return ColorUtil.lerpRgb(baseRgb, 0x000000, 0.18f);
        }
        return ColorUtil.lerpRgb(baseRgb, 0xFFFFFF, 0.18f + vertical * 0.55f);
    }
}
