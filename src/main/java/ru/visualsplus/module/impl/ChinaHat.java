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
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.WorldRenderUtil;

/**
 * Third-person cone hat rendered above the player's head in world space.
 * Two styles are available:
 * <ul>
 *     <li><b>Gradient</b> - a translucent glowing cone with a vertical colour gradient.</li>
 *     <li><b>SantaHat</b> - an opaque red Santa hat with a fluffy white trim and pompom.</li>
 * </ul>
 * The hat is only drawn in third person so it never clips into the first-person camera.
 */
public final class ChinaHat extends Module {
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final int SEGMENTS = 48;

    private static final int SANTA_RED = 0xD62828;
    private static final int SANTA_RED_LIGHT = 0xFF5A5A;
    private static final int SANTA_WHITE = 0xFAFAFA;
    private static final int SANTA_WHITE_SHADOW = 0xCFD6E4;

    private final ModeSetting modeSetting = addSetting(new ModeSetting("Mode", "Gradient", "Gradient", "SantaHat"));
    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.PINK));
    private final SliderSetting radiusSetting = addSetting(new SliderSetting("Radius", 0.62f, 0.30f, 1.05f, 0.01f));
    private final SliderSetting heightSetting = addSetting(new SliderSetting("Height", 0.52f, 0.25f, 1.00f, 0.01f));
    private final SliderSetting opacitySetting = addSetting(new SliderSetting("Opacity", 0.72f, 0.15f, 1.00f, 0.01f));

    private final long startNanos = System.nanoTime();

    public ChinaHat() {
        super("ChinaHat", "Cone hat above the player: translucent gradient or Santa hat", Category.VISUALS, ColorUtil.PINK, true);
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        if (ClientCompat.isFirstPerson(client)) {
            return;
        }

        Vec3d camera = context.camera().getPos();
        // Interpolate the head position between ticks so the hat does not jitter
        // or lag behind while walking, sprinting or jumping.
        Vec3d head = ClientCompat.getLerpedPos(player, context.tickCounter().getTickDelta(true));
        float cx = (float) (head.x - camera.x);
        float baseY = (float) (head.y + player.getHeight() + 0.035 - camera.y);
        float cz = (float) (head.z - camera.z);

        float radius = radiusSetting.getFloat();
        float height = heightSetting.getFloat();
        float opacity = opacitySetting.getFloat();

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();
            if (modeSetting.is("SantaHat")) {
                drawSantaHat(buffer, matrix, cx, baseY, cz, radius, height);
            } else {
                drawGradientHat(buffer, matrix, cx, baseY, cz, radius, height, opacity);
            }
        } finally {
            try {
                WorldRenderUtil.endTranslucentTriangles(buffer);
            } finally {
                WorldRenderUtil.popPose(matrices);
            }
        }
    }

    // ------------------------------------------------------------------
    // Gradient mode
    // ------------------------------------------------------------------

    private void drawGradientHat(BufferBuilder buffer, Matrix4f matrix,
                                 float cx, float baseY, float cz,
                                 float radius, float height, float opacity) {
        double time = (System.nanoTime() - startNanos) / 1_000_000_000.0;
        int baseRgb = colorSetting.getColor();
        // The gradient slowly breathes between the selected colour and a lighter tip.
        float shimmer = 0.5f + 0.5f * (float) Math.sin(time * 1.4);

        float apexX = cx + (float) Math.cos(time * 0.8) * radius * 0.06f;
        float apexZ = cz + (float) Math.sin(time * 0.8) * radius * 0.06f;
        float apexY = baseY + height;

        int rimRgb = ColorUtil.lerpRgb(baseRgb, 0x000000, 0.18f);
        int midRgb = baseRgb;
        int tipRgb = ColorUtil.lerpRgb(baseRgb, 0xFFFFFF, 0.55f + 0.25f * shimmer);

        float rimAlpha = opacity * 0.72f;
        float midAlpha = opacity * 0.46f;
        float tipAlpha = opacity * 0.10f;

        // Outer wall of the cone: rim -> mid ring -> apex gives a smooth vertical gradient.
        for (int i = 0; i < SEGMENTS; i++) {
            float angle0 = TAU * i / SEGMENTS;
            float angle1 = TAU * (i + 1) / SEGMENTS;
            float cos0 = (float) Math.cos(angle0);
            float sin0 = (float) Math.sin(angle0);
            float cos1 = (float) Math.cos(angle1);
            float sin1 = (float) Math.sin(angle1);

            float x0 = cx + radius * cos0;
            float z0 = cz + radius * sin0;
            float x1 = cx + radius * cos1;
            float z1 = cz + radius * sin1;

            // Rim (bottom) -> middle ring.
            float midRadius = radius * 0.52f;
            float midY = baseY + height * 0.48f;
            float mx0 = cx + midRadius * cos0;
            float mz0 = cz + midRadius * sin0;
            float mx1 = cx + midRadius * cos1;
            float mz1 = cz + midRadius * sin1;

            WorldRenderUtil.vertex(buffer, matrix, x0, baseY, z0, rimRgb, rimAlpha);
            WorldRenderUtil.vertex(buffer, matrix, x1, baseY, z1, rimRgb, rimAlpha);
            WorldRenderUtil.vertex(buffer, matrix, mx1, midY, mz1, midRgb, midAlpha);

            WorldRenderUtil.vertex(buffer, matrix, x0, baseY, z0, rimRgb, rimAlpha);
            WorldRenderUtil.vertex(buffer, matrix, mx1, midY, mz1, midRgb, midAlpha);
            WorldRenderUtil.vertex(buffer, matrix, mx0, midY, mz0, midRgb, midAlpha);

            // Middle ring -> apex.
            WorldRenderUtil.vertex(buffer, matrix, mx0, midY, mz0, midRgb, midAlpha);
            WorldRenderUtil.vertex(buffer, matrix, mx1, midY, mz1, midRgb, midAlpha);
            WorldRenderUtil.vertex(buffer, matrix, apexX, apexY, apexZ, tipRgb, tipAlpha);

            // Faint inner wall gives the translucent cone some volume.
            WorldRenderUtil.vertex(buffer, matrix, x1, baseY, z1, rimRgb, rimAlpha * 0.30f);
            WorldRenderUtil.vertex(buffer, matrix, x0, baseY, z0, rimRgb, rimAlpha * 0.30f);
            WorldRenderUtil.vertex(buffer, matrix, apexX, baseY + height * 0.92f, apexZ, tipRgb, tipAlpha * 0.6f);
        }

        // Soft glowing rim ring at the base.
        float glowRadius = radius * 1.22f;
        float glowY = baseY - 0.015f;
        for (int i = 0; i < SEGMENTS; i++) {
            float angle0 = TAU * i / SEGMENTS;
            float angle1 = TAU * (i + 1) / SEGMENTS;
            float cos0 = (float) Math.cos(angle0);
            float sin0 = (float) Math.sin(angle0);
            float cos1 = (float) Math.cos(angle1);
            float sin1 = (float) Math.sin(angle1);

            float ix0 = cx + radius * 0.98f * cos0;
            float iz0 = cz + radius * 0.98f * sin0;
            float ix1 = cx + radius * 0.98f * cos1;
            float iz1 = cz + radius * 0.98f * sin1;
            float ox0 = cx + glowRadius * cos0;
            float oz0 = cz + glowRadius * sin0;
            float ox1 = cx + glowRadius * cos1;
            float oz1 = cz + glowRadius * sin1;

            float innerAlpha = opacity * 0.34f;
            WorldRenderUtil.vertex(buffer, matrix, ix0, glowY, iz0, baseRgb, innerAlpha);
            WorldRenderUtil.vertex(buffer, matrix, ix1, glowY, iz1, baseRgb, innerAlpha);
            WorldRenderUtil.vertex(buffer, matrix, ox1, glowY, oz1, baseRgb, 0f);

            WorldRenderUtil.vertex(buffer, matrix, ix0, glowY, iz0, baseRgb, innerAlpha);
            WorldRenderUtil.vertex(buffer, matrix, ox1, glowY, oz1, baseRgb, 0f);
            WorldRenderUtil.vertex(buffer, matrix, ox0, glowY, oz0, baseRgb, 0f);
        }
    }

    // ------------------------------------------------------------------
    // SantaHat mode
    // ------------------------------------------------------------------

    private void drawSantaHat(BufferBuilder buffer, Matrix4f matrix,
                              float cx, float baseY, float cz,
                              float radius, float height) {
        // The tip of the hat bends slightly to one side like a classic Santa hat.
        float apexX = cx + radius * 0.24f;
        float apexZ = cz;
        float apexY = baseY + height * 0.94f;

        int rimColor = shade(SANTA_RED, 0.78f);
        int tipColor = ColorUtil.lerpRgb(SANTA_RED_LIGHT, SANTA_WHITE, 0.16f);

        // Red cone body.
        for (int i = 0; i < SEGMENTS; i++) {
            float angle0 = TAU * i / SEGMENTS;
            float angle1 = TAU * (i + 1) / SEGMENTS;
            float cos0 = (float) Math.cos(angle0);
            float sin0 = (float) Math.sin(angle0);
            float cos1 = (float) Math.cos(angle1);
            float sin1 = (float) Math.sin(angle1);

            float shade0 = angleShade(angle0);
            float shade1 = angleShade(angle1);
            int color0 = shade(rimColor, shade0);
            int color1 = shade(rimColor, shade1);
            // Mid ring halfway up for a smoother light falloff.
            float midRadius = radius * 0.54f;
            float midY = baseY + (apexY - baseY) * 0.50f;
            float mx = cx + (apexX - cx) * 0.24f;
            float mz = cz + (apexZ - cz) * 0.24f;
            float mx0 = mx + midRadius * cos0;
            float mz0 = mz + midRadius * sin0;
            float mx1 = mx + midRadius * cos1 + 0f;
            float mz1 = mz + midRadius * sin1;
            int midColor0 = ColorUtil.lerpRgb(shade(SANTA_RED, 0.92f), SANTA_RED_LIGHT, 0.35f);
            int midColor1 = midColor0;

            float x0 = cx + radius * cos0;
            float z0 = cz + radius * sin0;
            float x1 = cx + radius * cos1;
            float z1 = cz + radius * sin1;

            // Rim -> mid ring.
            WorldRenderUtil.vertex(buffer, matrix, x0, baseY, z0, color0, 1f);
            WorldRenderUtil.vertex(buffer, matrix, x1, baseY, z1, color1, 1f);
            WorldRenderUtil.vertex(buffer, matrix, mx1, midY, mz1, midColor1, 1f);

            WorldRenderUtil.vertex(buffer, matrix, x0, baseY, z0, color0, 1f);
            WorldRenderUtil.vertex(buffer, matrix, mx1, midY, mz1, midColor1, 1f);
            WorldRenderUtil.vertex(buffer, matrix, mx0, midY, mz0, midColor0, 1f);

            // Mid ring -> tip.
            WorldRenderUtil.vertex(buffer, matrix, mx0, midY, mz0, midColor0, 1f);
            WorldRenderUtil.vertex(buffer, matrix, mx1, midY, mz1, midColor1, 1f);
            WorldRenderUtil.vertex(buffer, matrix, apexX, apexY, apexZ, tipColor, 1f);
        }

        // Fluffy white trim around the base.
        float trimBottomY = baseY - 0.045f;
        float trimTopY = baseY + Math.max(0.08f, radius * 0.17f);
        float bottomRadius = radius * 1.10f;
        float topRadius = radius * 1.02f;
        for (int i = 0; i < SEGMENTS; i++) {
            float angle0 = TAU * i / SEGMENTS;
            float angle1 = TAU * (i + 1) / SEGMENTS;
            // Slight ripple makes the trim look fluffy instead of a hard cylinder.
            float fluff0 = 1f + 0.03f * (float) Math.sin(angle0 * 7f);
            float fluff1 = 1f + 0.03f * (float) Math.sin(angle1 * 7f);
            float cos0 = (float) Math.cos(angle0);
            float sin0 = (float) Math.sin(angle0);
            float cos1 = (float) Math.cos(angle1);
            float sin1 = (float) Math.sin(angle1);

            int top0 = shade(SANTA_WHITE, angleShade(angle0));
            int top1 = shade(SANTA_WHITE, angleShade(angle1));
            int bottom0 = shade(SANTA_WHITE_SHADOW, angleShade(angle0) * 0.96f);
            int bottom1 = shade(SANTA_WHITE_SHADOW, angleShade(angle1) * 0.96f);

            float bx0 = cx + bottomRadius * fluff0 * cos0;
            float bz0 = cz + bottomRadius * fluff0 * sin0;
            float bx1 = cx + bottomRadius * fluff1 * cos1;
            float bz1 = cz + bottomRadius * fluff1 * sin1;
            float tx0 = cx + topRadius * cos0;
            float tz0 = cz + topRadius * sin0;
            float tx1 = cx + topRadius * cos1;
            float tz1 = cz + topRadius * sin1;

            WorldRenderUtil.vertex(buffer, matrix, bx0, trimBottomY, bz0, bottom0, 1f);
            WorldRenderUtil.vertex(buffer, matrix, bx1, trimBottomY, bz1, bottom1, 1f);
            WorldRenderUtil.vertex(buffer, matrix, tx1, trimTopY, tz1, top1, 1f);

            WorldRenderUtil.vertex(buffer, matrix, bx0, trimBottomY, bz0, bottom0, 1f);
            WorldRenderUtil.vertex(buffer, matrix, tx1, trimTopY, tz1, top1, 1f);
            WorldRenderUtil.vertex(buffer, matrix, tx0, trimTopY, tz0, top0, 1f);

            // Inner lip of the trim so the ring reads as thick from above.
            float inner = radius * 0.94f;
            float ix0 = cx + inner * cos0;
            float iz0 = cz + inner * sin0;
            float ix1 = cx + inner * cos1;
            float iz1 = cz + inner * sin1;
            WorldRenderUtil.vertex(buffer, matrix, tx0, trimTopY, tz0, top0, 1f);
            WorldRenderUtil.vertex(buffer, matrix, tx1, trimTopY, tz1, top1, 1f);
            WorldRenderUtil.vertex(buffer, matrix, ix1, trimTopY - 0.02f, iz1, bottom1, 1f);

            WorldRenderUtil.vertex(buffer, matrix, tx0, trimTopY, tz0, top0, 1f);
            WorldRenderUtil.vertex(buffer, matrix, ix1, trimTopY - 0.02f, iz1, bottom1, 1f);
            WorldRenderUtil.vertex(buffer, matrix, ix0, trimTopY - 0.02f, iz0, bottom0, 1f);
        }

        // White pompom at the tip.
        float pompomRadius = Math.max(0.075f, radius * 0.20f);
        emitSphere(buffer, matrix, apexX, apexY + pompomRadius * 0.45f, apexZ, pompomRadius, SANTA_WHITE, 1f);
    }

    /**
     * Emits a shaded UV-less sphere used for the Santa hat pompom.
     */
    private static void emitSphere(BufferBuilder buffer, Matrix4f matrix,
                                   float cx, float cy, float cz, float radius,
                                   int rgb, float alpha) {
        final int stacks = 8;
        final int slices = 16;
        float lx = 0.35f;
        float ly = 0.80f;
        float lz = 0.48f;
        for (int i = 0; i < stacks; i++) {
            float phi0 = -(float) Math.PI / 2f + (float) Math.PI * i / stacks;
            float phi1 = -(float) Math.PI / 2f + (float) Math.PI * (i + 1) / stacks;
            float y0 = (float) Math.sin(phi0);
            float y1 = (float) Math.sin(phi1);
            float r0 = (float) Math.cos(phi0);
            float r1 = (float) Math.cos(phi1);
            for (int j = 0; j < slices; j++) {
                float theta0 = TAU * j / slices;
                float theta1 = TAU * (j + 1) / slices;
                float c0 = (float) Math.cos(theta0);
                float s0 = (float) Math.sin(theta0);
                float c1 = (float) Math.cos(theta1);
                float s1 = (float) Math.sin(theta1);

                float x00 = cx + radius * r0 * c0;
                float py00 = cy + radius * y0;
                float z00 = cz + radius * r0 * s0;
                float x01 = cx + radius * r0 * c1;
                float py01 = cy + radius * y0;
                float z01 = cz + radius * r0 * s1;
                float x10 = cx + radius * r1 * c0;
                float py10 = cy + radius * y1;
                float z10 = cz + radius * r1 * s0;
                float x11 = cx + radius * r1 * c1;
                float py11 = cy + radius * y1;
                float z11 = cz + radius * r1 * s1;

                int col00 = shade(rgb, 0.70f + 0.30f * normalLight(r0 * c0, y0, r0 * s0, lx, ly, lz));
                int col01 = shade(rgb, 0.70f + 0.30f * normalLight(r0 * c1, y0, r0 * s1, lx, ly, lz));
                int col10 = shade(rgb, 0.70f + 0.30f * normalLight(r1 * c0, y1, r1 * s0, lx, ly, lz));
                int col11 = shade(rgb, 0.70f + 0.30f * normalLight(r1 * c1, y1, r1 * s1, lx, ly, lz));

                WorldRenderUtil.vertex(buffer, matrix, x00, py00, z00, col00, alpha);
                WorldRenderUtil.vertex(buffer, matrix, x10, py10, z10, col10, alpha);
                WorldRenderUtil.vertex(buffer, matrix, x11, py11, z11, col11, alpha);

                WorldRenderUtil.vertex(buffer, matrix, x00, py00, z00, col00, alpha);
                WorldRenderUtil.vertex(buffer, matrix, x11, py11, z11, col11, alpha);
                WorldRenderUtil.vertex(buffer, matrix, x01, py01, z01, col01, alpha);
            }
        }
    }

    private static float normalLight(float nx, float ny, float nz, float lx, float ly, float lz) {
        float dot = nx * lx + ny * ly + nz * lz;
        return Math.max(0f, Math.min(1f, dot));
    }

    private static float angleShade(float angle) {
        float value = 0.74f + 0.26f * (float) Math.cos(angle - 0.9f);
        return Math.max(0.58f, Math.min(1f, value));
    }

    private static int shade(int rgb, float factor) {
        factor = Math.max(0f, Math.min(1.25f, factor));
        if (factor <= 1f) {
            return ColorUtil.lerpRgb(0x000000, rgb & 0xFFFFFF, factor);
        }
        return ColorUtil.lerpRgb(rgb & 0xFFFFFF, 0xFFFFFF, Math.min(1f, factor - 1f));
    }
}
