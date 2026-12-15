package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.WorldRenderUtil;

/**
 * Draws a small three-ring gyroscope around the entity the player is attacking
 * or the living entity currently under the crosshair.
 */
public final class TargetESP extends Module {
    private static final double MAX_TARGET_DISTANCE_SQ = 14.0 * 14.0;
    private static final long ATTACK_LOCK_NANOS = 2_500_000_000L;
    private static final int SEGMENTS = 80;
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final float[] RADIAL_OFFSETS = {-3.0f, -1.0f, 1.0f, 3.0f};
    private static final float[] RADIAL_ALPHAS = {0.0f, 1.0f, 1.0f, 0.0f};

    private final long startNanos = System.nanoTime();

    private LivingEntity activeTarget;
    private LivingEntity fadingTarget;
    private long attackLockUntil;
    private float pulse;
    private float presence;

    private float renderX;
    private float renderY;
    private float renderZ;
    private float renderWidth;
    private boolean renderInitialized;
    private long lastFrameNanos;

    public TargetESP() {
        super("TargetESP", "3D gyroscope ring around your target", Category.VISUALS, ColorUtil.CYAN, true);
    }

    @Override
    protected void onDisable() {
        activeTarget = null;
        fadingTarget = null;
        attackLockUntil = 0L;
        pulse = 0f;
        presence = 0f;
        renderInitialized = false;
        lastFrameNanos = 0L;
    }

    /**
     * Called from the client-side attack event. Keeps the ring on the struck entity
     * for a short moment even if the player looks away right after the hit.
     */
    public void onAttack(LivingEntity entity) {
        if (!isEnabled()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || entity == null) {
            return;
        }
        if (entity == client.player || !entity.isAlive() || entity.isRemoved() || entity.getWorld() != client.world) {
            return;
        }
        if (client.player.squaredDistanceTo(entity) > MAX_TARGET_DISTANCE_SQ) {
            return;
        }
        selectTarget(entity);
        attackLockUntil = System.nanoTime() + ATTACK_LOCK_NANOS;
        pulse = 1f;
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            clearTargets();
            return;
        }

        long now = System.nanoTime();
        if (activeTarget != null && !isValidTarget(activeTarget, client)) {
            loseTarget();
        }

        if (activeTarget == null) {
            LivingEntity crosshair = resolveCrosshairTarget(client);
            if (crosshair != null) {
                selectTarget(crosshair);
                attackLockUntil = 0L;
            }
            return;
        }

        if (now <= attackLockUntil) {
            return;
        }
        attackLockUntil = 0L;

        LivingEntity crosshair = resolveCrosshairTarget(client);
        if (crosshair == null) {
            loseTarget();
        } else if (crosshair != activeTarget) {
            selectTarget(crosshair);
        }
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        LivingEntity drawTarget = activeTarget != null ? activeTarget : fadingTarget;
        if (drawTarget == null) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));

        boolean hasActiveTarget = activeTarget != null;
        float targetPresence = hasActiveTarget ? 1f : 0f;
        float presenceSpeed = hasActiveTarget ? 10f : 7f;
        presence += (targetPresence - presence) * (1f - (float) Math.exp(-dt * presenceSpeed));
        if (!hasActiveTarget && presence < 0.01f) {
            fadingTarget = null;
            presence = 0f;
            return;
        }
        pulse = Math.max(0f, pulse - dt * 2.6f);

        if (hasActiveTarget) {
            float follow = 1f - (float) Math.exp(-dt * 16f);
            float targetX = (float) activeTarget.getX();
            float targetY = (float) (activeTarget.getY() + activeTarget.getHeight() * 0.55);
            float targetZ = (float) activeTarget.getZ();
            float targetWidth = activeTarget.getWidth();
            if (!renderInitialized) {
                renderX = targetX;
                renderY = targetY;
                renderZ = targetZ;
                renderWidth = targetWidth;
                renderInitialized = true;
            } else {
                renderX += (targetX - renderX) * follow;
                renderY += (targetY - renderY) * follow;
                renderZ += (targetZ - renderZ) * follow;
                renderWidth += (targetWidth - renderWidth) * follow;
            }
        }

        Vec3d camera = context.camera().getPos();
        double time = (now - startNanos) / 1_000_000_000.0;
        float bob = (float) Math.sin(time * 2.15) * 0.105f + (float) Math.sin(time * 4.3) * 0.018f;
        float centerX = renderX - (float) camera.x;
        float centerY = renderY - (float) camera.y + bob;
        float centerZ = renderZ - (float) camera.z;

        float baseRadius = Math.max(0.52f, Math.min(1.3f, 0.42f + renderWidth * 0.55f));
        baseRadius *= 0.86f + 0.14f * presence;
        baseRadius *= 1f + 0.1f * pulse + 0.02f * (float) Math.sin(time * 3.3);
        float fade = presence * (0.88f + 0.22f * pulse);

        MatrixStack matrices = context.matrixStack();
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        BufferBuilder buffer = WorldRenderUtil.beginTranslucentTriangles();

        // Main horizontal ring.
        drawRing(buffer, matrix, centerX, centerY, centerZ, baseRadius, 0f, 0f,
                (float) time * 0.32f, (float) time * 0.1f, 0.74f * fade, 0.026f);

        // First tilted orbit.
        float tiltX1 = 1.12f + (float) Math.sin(time * 0.7) * 0.09f;
        float tiltZ1 = 0.34f;
        drawRing(buffer, matrix, centerX, centerY, centerZ, baseRadius * 0.9f, tiltX1, tiltZ1,
                (float) time * 0.55f, 0.18f + (float) time * 0.08f, 0.58f * fade, 0.022f);

        // Second tilted orbit, spinning the opposite way.
        float tiltX2 = 1.16f + (float) Math.cos(time * 0.6) * 0.08f;
        float tiltZ2 = -0.64f;
        drawRing(buffer, matrix, centerX, centerY, centerZ, baseRadius * 0.86f, tiltX2, tiltZ2,
                (float) time * -0.44f, 0.42f - (float) time * 0.07f, 0.52f * fade, 0.022f);

        WorldRenderUtil.endTranslucentTriangles(buffer);
    }

    /**
     * Builds a soft-edged ribbon along a rotated 3D circle.
     * Radial vertex offsets give the ring a glowing core instead of a flat line.
     */
    private static void drawRing(BufferBuilder buffer, Matrix4f matrix, float cx, float cy, float cz,
                                 float radius, float tiltX, float tiltZ, float spinY,
                                 float gradientPhase, float peakAlpha, float thickness) {
        float cosX = (float) Math.cos(tiltX);
        float sinX = (float) Math.sin(tiltX);
        float cosZ = (float) Math.cos(tiltZ);
        float sinZ = (float) Math.sin(tiltZ);
        float cosY = (float) Math.cos(spinY);
        float sinY = (float) Math.sin(spinY);

        float[] p00 = new float[3];
        float[] p01 = new float[3];
        float[] p10 = new float[3];
        float[] p11 = new float[3];

        for (int i = 0; i < SEGMENTS; i++) {
            float angle0 = TAU * i / SEGMENTS;
            float angle1 = TAU * (i + 1) / SEGMENTS;
            int rgb0 = ColorUtil.palette(gradientPhase + (float) i / SEGMENTS);
            int rgb1 = ColorUtil.palette(gradientPhase + (float) (i + 1) / SEGMENTS);

            for (int strip = 0; strip < RADIAL_OFFSETS.length - 1; strip++) {
                float radiusInner = radius + RADIAL_OFFSETS[strip] * thickness;
                float radiusOuter = radius + RADIAL_OFFSETS[strip + 1] * thickness;
                float alphaInner = peakAlpha * RADIAL_ALPHAS[strip];
                float alphaOuter = peakAlpha * RADIAL_ALPHAS[strip + 1];

                transformPoint(p00, radiusInner, angle0, cosX, sinX, cosZ, sinZ, cosY, sinY);
                transformPoint(p01, radiusOuter, angle0, cosX, sinX, cosZ, sinZ, cosY, sinY);
                transformPoint(p10, radiusInner, angle1, cosX, sinX, cosZ, sinZ, cosY, sinY);
                transformPoint(p11, radiusOuter, angle1, cosX, sinX, cosZ, sinZ, cosY, sinY);

                WorldRenderUtil.vertex(buffer, matrix, cx + p00[0], cy + p00[1], cz + p00[2], rgb0, alphaInner);
                WorldRenderUtil.vertex(buffer, matrix, cx + p10[0], cy + p10[1], cz + p10[2], rgb1, alphaInner);
                WorldRenderUtil.vertex(buffer, matrix, cx + p11[0], cy + p11[1], cz + p11[2], rgb1, alphaOuter);

                WorldRenderUtil.vertex(buffer, matrix, cx + p00[0], cy + p00[1], cz + p00[2], rgb0, alphaInner);
                WorldRenderUtil.vertex(buffer, matrix, cx + p11[0], cy + p11[1], cz + p11[2], rgb1, alphaOuter);
                WorldRenderUtil.vertex(buffer, matrix, cx + p01[0], cy + p01[1], cz + p01[2], rgb0, alphaOuter);
            }
        }
    }

    private static void transformPoint(float[] out, float radius, float angle,
                                       float cosX, float sinX, float cosZ, float sinZ, float cosY, float sinY) {
        float x = radius * (float) Math.cos(angle);
        float y = radius * (float) Math.sin(angle);

        // Tilt around X.
        float y1 = y * cosX;
        float z1 = y * sinX;

        // Tilt around Z.
        float x2 = x * cosZ - y1 * sinZ;
        float y2 = x * sinZ + y1 * cosZ;

        // Spin around Y.
        out[0] = x2 * cosY + z1 * sinY;
        out[1] = y2;
        out[2] = -x2 * sinY + z1 * cosY;
    }

    private void selectTarget(LivingEntity target) {
        if (activeTarget == target) {
            return;
        }
        activeTarget = target;
        fadingTarget = null;
        renderX = (float) target.getX();
        renderY = (float) (target.getY() + target.getHeight() * 0.55);
        renderZ = (float) target.getZ();
        renderWidth = target.getWidth();
        renderInitialized = true;
    }

    private void loseTarget() {
        if (activeTarget != null) {
            fadingTarget = activeTarget;
            activeTarget = null;
        }
        attackLockUntil = 0L;
    }

    private void clearTargets() {
        activeTarget = null;
        fadingTarget = null;
        attackLockUntil = 0L;
        presence = 0f;
        renderInitialized = false;
    }

    private static boolean isValidTarget(LivingEntity target, MinecraftClient client) {
        return target != null
                && target != client.player
                && target.isAlive()
                && !target.isRemoved()
                && target.getWorld() == client.world
                && client.player != null
                && client.player.squaredDistanceTo(target) <= MAX_TARGET_DISTANCE_SQ;
    }

    private static LivingEntity resolveCrosshairTarget(MinecraftClient client) {
        if (client.player == null || !(client.crosshairTarget instanceof EntityHitResult hit)) {
            return null;
        }
        if (!(hit.getEntity() instanceof LivingEntity living)) {
            return null;
        }
        if (living == client.player || !living.isAlive() || living.isRemoved()) {
            return null;
        }
        return living;
    }
}
