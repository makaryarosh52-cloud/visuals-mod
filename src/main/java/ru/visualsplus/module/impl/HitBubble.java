package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.ParticleRenderUtil;
import ru.visualsplus.util.WorldRenderUtil;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Spawns an expanding 3D shockwave at the hit point on every attack. The wave
 * is built from three orthogonal glowing rings that grow outwards with an
 * ease-out curve and fade smoothly to zero, plus a short-lived centre flash.
 */
public final class HitBubble extends Module {
    private static final int MAX_BUBBLES = 48;

    private final List<Bubble> bubbles = new ArrayList<>();

    private final ColorSetting color = addSetting(new ColorSetting("Color", ColorUtil.CYAN));
    private final SliderSetting size = addSetting(new SliderSetting("Size", 1.5f, 0.6f, 3.0f, 0.05f));
    private final SliderSetting duration = addSetting(new SliderSetting("Duration", 0.55f, 0.2f, 1.5f, 0.05f));
    private final SliderSetting thickness = addSetting(new SliderSetting("Thickness", 0.06f, 0.02f, 0.16f, 0.01f));

    public HitBubble() {
        super("HitBubble", "Expanding 3D ring wave at the hit point", Category.VISUALS, ColorUtil.CYAN, true);
    }

    @Override
    protected void onDisable() {
        bubbles.clear();
    }

    public void onAttack(LivingEntity target) {
        if (!isEnabled() || target == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        if (target == client.player || !target.isAlive() || target.isRemoved() || target.getWorld() != client.world) {
            return;
        }

        if (bubbles.size() >= MAX_BUBBLES) {
            // Drop the oldest wave so rapid attacks stay bounded.
            bubbles.remove(0);
        }
        long now = System.nanoTime();
        bubbles.add(new Bubble(
                target.getX(),
                target.getY() + target.getHeight() * 0.55,
                target.getZ(),
                now,
                Math.max(1L, (long) (duration.getFloat() * 1_000_000_000f)),
                size.getFloat(),
                thickness.getFloat()));
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (bubbles.isEmpty()) {
            return;
        }
        long now = System.nanoTime();
        Iterator<Bubble> iterator = bubbles.iterator();
        while (iterator.hasNext()) {
            Bubble bubble = iterator.next();
            if (now - bubble.spawnNanos >= bubble.durationNanos) {
                iterator.remove();
            }
        }
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        if (bubbles.isEmpty()) {
            return;
        }
        long now = System.nanoTime();
        boolean anyVisible = false;
        for (Bubble bubble : bubbles) {
            long age = now - bubble.spawnNanos;
            if (age >= 0L && age < bubble.durationNanos) {
                anyVisible = true;
                break;
            }
        }
        if (!anyVisible) {
            return;
        }

        Vec3d camera = context.camera().getPos();
        Quaternionf rotation = context.camera().getRotation();
        Vector3f right = new Vector3f(1f, 0f, 0f).rotate(rotation);
        Vector3f up = new Vector3f(0f, 1f, 0f).rotate(rotation);
        int rgb = color.getColor();
        float colorAlpha = color.getAlphaProgress();
        int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.38f);

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();

            for (Bubble bubble : bubbles) {
                long age = now - bubble.spawnNanos;
                if (age < 0L || age >= bubble.durationNanos) {
                    continue;
                }
                float t = age / (float) bubble.durationNanos;
                // Ease-out expansion, smooth quadratic fade-out.
                float inverse = 1f - t;
                float eased = 1f - inverse * inverse * inverse;
                float radius = bubble.maxRadius * (0.12f + 0.88f * eased);
                float fadeIn = Math.min(1f, t / 0.08f);
                float alpha = colorAlpha * inverse * inverse * fadeIn;
                if (alpha <= 0.005f) {
                    continue;
                }
                float lineWidth = bubble.thickness * (1f - 0.55f * t);
                float cx = (float) (bubble.x - camera.x);
                float cy = (float) (bubble.y - camera.y);
                float cz = (float) (bubble.z - camera.z);

                // Wide soft glow passes.
                float glowWidth = lineWidth * 2.8f;
                float glowAlpha = alpha * 0.24f;
                WorldRenderUtil.ring3D(buffer, matrix, cx, cy, cz, radius, glowWidth,
                        WorldRenderUtil.PLANE_XZ, rgb, glowAlpha, 64);
                WorldRenderUtil.ring3D(buffer, matrix, cx, cy, cz, radius, glowWidth,
                        WorldRenderUtil.PLANE_XY, rgb, glowAlpha, 64);
                WorldRenderUtil.ring3D(buffer, matrix, cx, cy, cz, radius, glowWidth,
                        WorldRenderUtil.PLANE_YZ, rgb, glowAlpha, 64);

                // Bright inner wave crests.
                WorldRenderUtil.ring3D(buffer, matrix, cx, cy, cz, radius, lineWidth,
                        WorldRenderUtil.PLANE_XZ, bright, alpha * 0.9f, 64);
                WorldRenderUtil.ring3D(buffer, matrix, cx, cy, cz, radius, lineWidth,
                        WorldRenderUtil.PLANE_XY, rgb, alpha * 0.8f, 64);
                WorldRenderUtil.ring3D(buffer, matrix, cx, cy, cz, radius, lineWidth,
                        WorldRenderUtil.PLANE_YZ, rgb, alpha * 0.8f, 64);

                // Short-lived centre flash right after the hit.
                if (t < 0.45f) {
                    float flashT = t / 0.45f;
                    float flashFade = 1f - flashT;
                    float flashSize = bubble.maxRadius * (0.16f + 0.30f * flashT);
                    ParticleRenderUtil.drawSphere(buffer, matrix, cx, cy, cz, right, up,
                            flashSize, bright, colorAlpha * flashFade * flashFade * 0.85f * fadeIn);
                }
            }
        } finally {
            WorldRenderUtil.endTranslucentTriangles(buffer);
            WorldRenderUtil.popPose(matrices);
        }
    }

    private static final class Bubble {
        final double x;
        final double y;
        final double z;
        final long spawnNanos;
        final long durationNanos;
        final float maxRadius;
        final float thickness;

        Bubble(double x, double y, double z, long spawnNanos, long durationNanos,
               float maxRadius, float thickness) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.spawnNanos = spawnNanos;
            this.durationNanos = durationNanos;
            this.maxRadius = maxRadius;
            this.thickness = thickness;
        }
    }
}
