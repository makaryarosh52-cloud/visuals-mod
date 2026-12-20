package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.WorldRenderUtil;

/**
 * Glowing neon halo that floats above the player's head and pulses smoothly.
 * The halo is built from a bright core ring, a wide soft outer glow and a thin
 * rotating inner ring, all rendered in world space so other players see it too.
 */
public final class Nimbus extends Module {
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final int SEGMENTS = 64;

    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.CYAN));
    private final SliderSetting radiusSetting = addSetting(new SliderSetting("Radius", 0.52f, 0.25f, 1.00f, 0.01f));
    private final SliderSetting heightSetting = addSetting(new SliderSetting("Height", 0.38f, 0.10f, 0.80f, 0.01f));
    private final SliderSetting thicknessSetting = addSetting(new SliderSetting("Thickness", 0.065f, 0.02f, 0.18f, 0.005f));
    private final SliderSetting pulseSpeedSetting = addSetting(new SliderSetting("Pulse Speed", 1.4f, 0.2f, 4.0f, 0.05f));
    private final SliderSetting glowSetting = addSetting(new SliderSetting("Glow", 0.9f, 0.2f, 1.0f, 0.01f));

    private final long startNanos = System.nanoTime();

    public Nimbus() {
        super("Nimbus", "Pulsing neon halo ring above the player's head", Category.VISUALS, ColorUtil.CYAN, true);
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }

        Vec3d camera = context.camera().getPos();
        Vec3d head = ClientCompat.getLerpedPos(player, context.tickCounter().getTickDelta(true));

        double time = (System.nanoTime() - startNanos) / 1_000_000_000.0;
        float pulse = (float) Math.sin(time * pulseSpeedSetting.getFloat());
        float pulse01 = 0.5f + 0.5f * pulse;

        float radius = radiusSetting.getFloat() * (1f + 0.055f * pulse);
        float thickness = thicknessSetting.getFloat() * (1f + 0.12f * pulse01);
        float height = heightSetting.getFloat() + 0.035f * pulse01;
        float glow = glowSetting.getFloat();

        float cx = (float) (head.x - camera.x);
        float cy = (float) (head.y + player.getHeight() + height - camera.y);
        float cz = (float) (head.z - camera.z);

        int rgb = colorSetting.getColor();
        int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.68f);
        int core = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.88f);
        float baseAlpha = (0.62f + 0.30f * pulse01) * glow;

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();

            // Wide, very soft outer glow.
            drawRing(buffer, matrix, cx, cy, cz, radius + thickness * 0.15f, thickness * 3.4f,
                    time * 0.35f, rgb, rgb, rgb, baseAlpha * 0.10f, 56);

            // Main neon tube.
            drawRing(buffer, matrix, cx, cy, cz, radius, thickness,
                    time * 0.35f, rgb, bright, rgb, baseAlpha * 0.78f, SEGMENTS);

            // Bright thin core.
            drawRing(buffer, matrix, cx, cy, cz, radius, thickness * 0.38f,
                    time * 0.35f, bright, core, bright, baseAlpha * 0.92f, SEGMENTS);

            // Counter-rotating thin echo ring slightly below the halo for depth.
            drawRing(buffer, matrix, cx, cy - 0.045f, cz, radius * 0.86f, thickness * 0.42f,
                    -time * 0.55f, rgb, bright, rgb, baseAlpha * 0.42f, 48);
        } finally {
            try {
                WorldRenderUtil.endTranslucentTriangles(buffer);
            } finally {
                WorldRenderUtil.popPose(matrices);
            }
        }
    }

    /**
     * Draws a horizontal gradient ring in the XZ plane around ({@code cx}, {@code cy}, {@code cz}).
     * The colour shifts from {@code dark} through {@code rgb} to {@code bright} while
     * sweeping around the circle, and the alpha fades out towards both edges of the ribbon.
     */
    private static void drawRing(BufferBuilder buffer, Matrix4f matrix,
                                 float cx, float cy, float cz,
                                 float radius, float thickness,
                                 double rotation, int rgb, int bright, int dark,
                                 float peakAlpha, int segments) {
        if (peakAlpha <= 0.002f || radius <= 0f || thickness <= 0f) {
            return;
        }
        float inner = radius - thickness * 0.5f;
        float mid = radius;
        float outer = radius + thickness * 0.5f;
        // Soft edge falloff: inner edge 0 -> mid 1 -> outer 0 for the glow, and a
        // tighter falloff for the tube itself.
        for (int i = 0; i < segments; i++) {
            float angle0 = TAU * i / segments;
            float angle1 = TAU * (i + 1) / segments;

            int col0 = ringColor(angle0, rotation, rgb, bright, dark);
            int col1 = ringColor(angle1, rotation, rgb, bright, dark);

            float c0 = (float) Math.cos(angle0);
            float s0 = (float) Math.sin(angle0);
            float c1 = (float) Math.cos(angle1);
            float s1 = (float) Math.sin(angle1);

            // Inner half of the ribbon (inner -> mid).
            emitStrip(buffer, matrix, cx, cy, cz, inner * c0, inner * s0, mid * c0, mid * s0,
                    c1, s1, inner, mid, col0, col1, 0f, peakAlpha);
            // Outer half of the ribbon (mid -> outer).
            emitStripOuter(buffer, matrix, cx, cy, cz, mid, outer, c0, s0, c1, s1,
                    col0, col1, peakAlpha, 0f);
        }
    }

    private static int ringColor(float angle, double rotation, int rgb, int bright, int dark) {
        float wave = 0.5f + 0.5f * (float) Math.sin(angle * 2.0 + rotation);
        if (wave < 0.5f) {
            return ColorUtil.lerpRgb(dark, rgb, wave * 2f);
        }
        return ColorUtil.lerpRgb(rgb, bright, (wave - 0.5f) * 2f);
    }

    private static void emitStrip(BufferBuilder buffer, Matrix4f matrix,
                                  float cx, float cy, float cz,
                                  float ix0, float iz0, float ox0, float oz0,
                                  float c1, float s1,
                                  float innerRadius, float midRadius,
                                  int col0, int col1, float alphaInner, float alphaMid) {
        float ix1 = innerRadius * c1;
        float iz1 = innerRadius * s1;
        float ox1 = midRadius * c1;
        float oz1 = midRadius * s1;

        WorldRenderUtil.vertex(buffer, matrix, cx + ix0, cy, cz + iz0, col0, alphaInner);
        WorldRenderUtil.vertex(buffer, matrix, cx + ix1, cy, cz + iz1, col1, alphaInner);
        WorldRenderUtil.vertex(buffer, matrix, cx + ox1, cy, cz + oz1, col1, alphaMid);

        WorldRenderUtil.vertex(buffer, matrix, cx + ix0, cy, cz + iz0, col0, alphaInner);
        WorldRenderUtil.vertex(buffer, matrix, cx + ox1, cy, cz + oz1, col1, alphaMid);
        WorldRenderUtil.vertex(buffer, matrix, cx + ox0, cy, cz + oz0, col0, alphaMid);
    }

    private static void emitStripOuter(BufferBuilder buffer, Matrix4f matrix,
                                       float cx, float cy, float cz,
                                       float midRadius, float outerRadius,
                                       float c0, float s0, float c1, float s1,
                                       int col0, int col1, float alphaMid, float alphaOuter) {
        float mx0 = midRadius * c0;
        float mz0 = midRadius * s0;
        float mx1 = midRadius * c1;
        float mz1 = midRadius * s1;
        float ox0 = outerRadius * c0;
        float oz0 = outerRadius * s0;
        float ox1 = outerRadius * c1;
        float oz1 = outerRadius * s1;

        WorldRenderUtil.vertex(buffer, matrix, cx + mx0, cy, cz + mz0, col0, alphaMid);
        WorldRenderUtil.vertex(buffer, matrix, cx + mx1, cy, cz + mz1, col1, alphaMid);
        WorldRenderUtil.vertex(buffer, matrix, cx + ox1, cy, cz + oz1, col1, alphaOuter);

        WorldRenderUtil.vertex(buffer, matrix, cx + mx0, cy, cz + mz0, col0, alphaMid);
        WorldRenderUtil.vertex(buffer, matrix, cx + ox1, cy, cz + oz1, col1, alphaOuter);
        WorldRenderUtil.vertex(buffer, matrix, cx + ox0, cy, cz + oz0, col0, alphaOuter);
    }
}
