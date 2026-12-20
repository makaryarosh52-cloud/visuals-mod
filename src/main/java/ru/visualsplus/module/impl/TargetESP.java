package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.ParticleRenderUtil;
import ru.visualsplus.util.WorldRenderUtil;

/**
 * Highlights the entity the player is attacking or the living entity under the
 * crosshair. Six visual modes are available: DualRings, Ghosts, Snowflakes,
 * Marker, Box and Soul. The target position is taken from the tick-interpolated
 * entity position (so it stays locked to the rendered hitbox at any frame rate)
 * while the hitbox dimensions fade smoothly when the target changes.
 */
public final class TargetESP extends Module {
    public static final String MODE_DUAL_RINGS = "DualRings";
    public static final String MODE_GHOSTS = "Ghosts";
    public static final String MODE_SNOWFLAKES = "Snowflakes";
    public static final String MODE_MARKER = "Marker";
    public static final String MODE_BOX = "Box";
    public static final String MODE_SOUL = "Soul";

    private static final double MAX_TARGET_DISTANCE_SQ = 14.0 * 14.0;
    private static final long ATTACK_LOCK_NANOS = 2_500_000_000L;
    private static final int SEGMENTS = 80;
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final float[] RADIAL_OFFSETS = {-3.0f, -1.0f, 1.0f, 3.0f};
    private static final float[] RADIAL_ALPHAS = {0.0f, 1.0f, 1.0f, 0.0f};
    private static final float[] DISC_RADII = {0.0f, 0.3f, 0.58f, 0.82f, 1.0f};
    private static final float[] DISC_ALPHAS = {1.0f, 0.86f, 0.5f, 0.2f, 0.0f};
    private static final float[] DISC_WHITENESS = {0.72f, 0.5f, 0.25f, 0.08f, 0.0f};

    private final ModeSetting modeSetting = addSetting(new ModeSetting(
            "Mode", MODE_DUAL_RINGS, MODE_DUAL_RINGS, MODE_GHOSTS, MODE_SNOWFLAKES,
            MODE_MARKER, MODE_BOX, MODE_SOUL));
    private final SliderSetting sizeSetting = addSetting(new SliderSetting("Size", 1f, 0.6f, 1.8f, 0.05f));
    private final SliderSetting speedSetting = addSetting(new SliderSetting("Speed", 1f, 0.2f, 2.5f, 0.05f));
    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.CYAN));

    private final long startNanos = System.nanoTime();

    private LivingEntity activeTarget;
    private LivingEntity fadingTarget;
    private long attackLockUntil;
    private float pulse;
    private float presence;

    // Render-space state: feet position is sampled with tickDelta every frame,
    // dimensions are smoothed to avoid popping when switching targets.
    private float renderWidth;
    private float renderHeight;
    private boolean renderInitialized;
    private long lastFrameNanos;
    private int currentRgb;

    public TargetESP() {
        super("TargetESP", "Smooth target highlight with six selectable styles", Category.VISUALS, ColorUtil.CYAN, true);
        currentRgb = colorSetting.getColor();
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
     * Called from the client-side attack event. Keeps the effect on the struck
     * entity for a short moment even if the player looks away right after the hit.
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
            renderInitialized = false;
            return;
        }
        pulse = Math.max(0f, pulse - dt * 2.6f);
        currentRgb = lerpRgb(currentRgb, colorSetting.getColor(), 1f - (float) Math.exp(-dt * 8f));

        // Tick-interpolated feet position keeps the highlight glued to the
        // rendered entity hitbox at any FPS.
        float tickDelta = context.tickCounter().getTickDelta(true);
        Vec3d feet = ClientCompat.getLerpedPos(drawTarget, tickDelta);
        float targetWidth = drawTarget.getWidth();
        float targetHeight = drawTarget.getHeight();
        if (!renderInitialized) {
            renderWidth = targetWidth;
            renderHeight = targetHeight;
            renderInitialized = true;
        } else {
            float follow = 1f - (float) Math.exp(-dt * 14f);
            renderWidth += (targetWidth - renderWidth) * follow;
            renderHeight += (targetHeight - renderHeight) * follow;
        }
        float feetX = (float) feet.x;
        float feetY = (float) feet.y;
        float feetZ = (float) feet.z;

        Vec3d camera = context.camera().getPos();
        double time = (now - startNanos) / 1_000_000_000.0;
        double animTime = time * speedSetting.getFloat();
        float relX = feetX - (float) camera.x;
        float relY = feetY - (float) camera.y;
        float relZ = feetZ - (float) camera.z;
        float centerX = relX;
        float centerY = feetY + renderHeight * 0.55f - (float) camera.y;
        float centerZ = relZ;

        float baseRadius = Math.max(0.52f, Math.min(1.3f, 0.42f + renderWidth * 0.55f));
        baseRadius *= 0.86f + 0.14f * presence;
        baseRadius *= 1f + 0.1f * pulse;
        baseRadius *= sizeSetting.getFloat();
        float fade = presence * (0.88f + 0.22f * pulse);

        Quaternionf rotation = context.camera().getRotation();
        Vector3f right = new Vector3f(1f, 0f, 0f).rotate(rotation);
        Vector3f up = new Vector3f(0f, 1f, 0f).rotate(rotation);

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();

            String mode = modeSetting.getMode();
            if (MODE_GHOSTS.equals(mode)) {
                renderGhostOrbs(buffer, matrix, centerX, centerY, centerZ, baseRadius, animTime, fade);
            } else if (MODE_SNOWFLAKES.equals(mode)) {
                renderSnowflakes(buffer, matrix, centerX, centerY, centerZ, baseRadius, animTime, fade, right, up);
            } else if (MODE_MARKER.equals(mode)) {
                renderClassicMarker(buffer, matrix, relX, relY, relZ, animTime, fade);
            } else if (MODE_BOX.equals(mode)) {
                renderBox(buffer, matrix, relX, relY, relZ, animTime, fade);
            } else if (MODE_SOUL.equals(mode)) {
                renderSoul(buffer, matrix, centerX, centerY, centerZ, baseRadius, animTime, fade);
            } else {
                renderNeonRings(buffer, matrix, centerX, centerY, centerZ, baseRadius, animTime, fade);
            }
        } finally {
            WorldRenderUtil.endTranslucentTriangles(buffer);
            WorldRenderUtil.popPose(matrices);
        }
    }

    // ------------------------------------------------------------------
    // Mode 1: double neon rings floating up and down.
    // ------------------------------------------------------------------
    private void renderNeonRings(BufferBuilder buffer, Matrix4f matrix,
                                 float cx, float cy, float cz, float radius,
                                 double time, float fade) {
        int rgb = currentRgb;
        int dark = ColorUtil.lerpRgb(rgb, 0x000000, 0.5f);
        int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.6f);

        // Two rings bob out of phase, giving a soft breathing motion.
        float bob = (float) Math.sin(time * 2.15) * 0.14f + (float) Math.sin(time * 4.3) * 0.02f;
        float raised = cy + bob;
        float lowered = cy - bob * 0.85f;

        float spin = (float) time * 0.65f;
        float tiltA = 0.12f + (float) Math.sin(time * 0.8) * 0.06f;
        float tiltB = -0.14f - (float) Math.cos(time * 0.7) * 0.06f;

        // Outer glow pass.
        drawRing(buffer, matrix, cx, raised, cz, radius * 1.02f, tiltA, 0.08f, spin, 0f,
                rgb, dark, bright, 0.26f * fade, 0.03f);
        drawRing(buffer, matrix, cx, lowered, cz, radius * 0.84f, tiltB, -0.06f, -spin * 1.25f, 0.33f,
                rgb, dark, bright, 0.22f * fade, 0.028f);

        // Bright neon core pass.
        drawRing(buffer, matrix, cx, raised, cz, radius, tiltA, 0.08f, spin, 0f,
                rgb, dark, bright, 0.82f * fade, 0.012f);
        drawRing(buffer, matrix, cx, lowered, cz, radius * 0.82f, tiltB, -0.06f, -spin * 1.25f, 0.33f,
                rgb, dark, bright, 0.72f * fade, 0.011f);

        // Soft glow between the rings keeps the silhouette readable.
        float midY = (raised + lowered) * 0.5f;
        drawRing(buffer, matrix, cx, midY, cz, radius * 0.92f, 0.5f + (float) Math.sin(time * 0.5) * 0.15f, 0f,
                spin * 0.4f, 0.66f, rgb, dark, bright, 0.3f * fade, 0.018f);
    }

    /**
     * Builds a soft-edged ribbon along a rotated 3D circle.
     * Each segment gets a neon gradient from a darkened to a brightened base colour.
     */
    private static void drawRing(BufferBuilder buffer, Matrix4f matrix, float cx, float cy, float cz,
                                 float radius, float tiltX, float tiltZ, float spinY,
                                 float gradientPhase, int rgb, int dark, int bright,
                                 float peakAlpha, float thickness) {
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
            int rgb0 = neonColor(angle0, gradientPhase, rgb, dark, bright);
            int rgb1 = neonColor(angle1, gradientPhase, rgb, dark, bright);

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

    private static int neonColor(float angle, float phase, int rgb, int dark, int bright) {
        float wave = 0.5f + 0.5f * (float) Math.sin(angle * 2f + phase * TAU);
        float secondary = 0.5f + 0.5f * (float) Math.sin(angle - phase * TAU + 1.3f);
        float t = ColorUtil.clamp01(wave * 0.75f + secondary * 0.25f);
        if (t < 0.5f) {
            return ColorUtil.lerpRgb(dark, rgb, t * 2f);
        }
        return ColorUtil.lerpRgb(rgb, bright, (t - 0.5f) * 2f);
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

    // ------------------------------------------------------------------
    // Mode 2: orbiting glowing orbs with fading ghost trails.
    // ------------------------------------------------------------------
    private void renderGhostOrbs(BufferBuilder buffer, Matrix4f matrix,
                                 float cx, float cy, float cz, float radius,
                                 double time, float fade) {
        int rgb = currentRgb;
        int coreRgb = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.72f);
        int ghostRgb = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.2f);
        int orbCount = 3;
        float orbitRadius = radius * 0.95f;
        float verticalSwing = 0.34f + radius * 0.12f;

        for (int orb = 0; orb < orbCount; orb++) {
            float basePhase = orb * (TAU / orbCount);
            float speed = 1.35f + orb * 0.12f;
            // Trailing ghosts are slightly behind the orb in orbit time.
            for (int trail = 3; trail >= 0; trail--) {
                float trailT = trail * 0.085f;
                float phase = basePhase + (float) time * speed - trailT;
                float swing = (float) Math.sin(phase * 1.0f + orb * 1.9f) * verticalSwing
                        + (float) Math.sin(time * 2.2 + orb) * 0.04f;
                float px = cx + (float) Math.cos(phase) * orbitRadius;
                float py = cy + swing;
                float pz = cz + (float) Math.sin(phase) * orbitRadius;

                float scale = trail == 0 ? 0.16f : 0.13f * (1f - trail * 0.16f);
                float alpha = trail == 0
                        ? 0.95f * fade
                        : 0.28f * fade * (1f - trail * 0.22f);
                int orbColor = trail == 0 ? rgb : ghostRgb;
                drawGlowDisc(buffer, matrix, px, py, pz, scale, orbColor, coreRgb, alpha, 20);

                if (trail == 0) {
                    // Bright white-ish core gives the orb a spherical look.
                    drawGlowDisc(buffer, matrix, px - 0.015f, py + 0.02f, pz, scale * 0.46f,
                            coreRgb, 0xFFFFFF, 0.85f * fade, 14);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Mode 3: orbiting six-armed snowflakes.
    // ------------------------------------------------------------------
    private void renderSnowflakes(BufferBuilder buffer, Matrix4f matrix,
                                  float cx, float cy, float cz, float radius,
                                  double time, float fade, Vector3f right, Vector3f up) {
        int rgb = currentRgb;
        int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.55f);
        int count = 7;
        float size = sizeSetting.getFloat();
        float orbit = Math.max(0.45f, radius * 0.92f);

        // Faint central mist so the snowflakes feel connected to the target.
        drawGlowDisc(buffer, matrix, cx, cy, cz, radius * 0.72f, rgb, bright, 0.09f * fade, 18);

        for (int i = 0; i < count; i++) {
            float ringTier = (i % 3) - 1f;
            float orbitRadius = orbit * (0.72f + 0.20f * (i % 3));
            float phase = (float) time * (0.62f + 0.10f * (i % 2)) + i * (TAU / count);
            float px = cx + (float) Math.cos(phase) * orbitRadius;
            float pz = cz + (float) Math.sin(phase) * orbitRadius;

            float baseY = cy + renderHeight * 0.46f;
            float bob = (float) Math.sin(time * 1.35 + i * 1.9) * 0.22f;
            float py = baseY + bob + ringTier * renderHeight * 0.26f
                    + (float) Math.sin(time * 0.9 + phase) * 0.06f;

            float snowSize = (0.15f + 0.04f * (i % 3)) * size;
            float spin = (float) time * (0.85f + 0.12f * i) * ((i & 1) == 0 ? 1f : -1f);
            float twinkle = 0.62f + 0.34f * (0.5f + 0.5f * (float) Math.sin(time * 2.4 + i * 1.7));
            float alpha = twinkle * fade;
            int flakeColor = (i % 3 == 0) ? bright : rgb;
            ParticleRenderUtil.drawSnowflake(buffer, matrix, px, py, pz, right, up,
                    snowSize, spin, flakeColor, alpha);
        }
    }

    // ------------------------------------------------------------------
    // Mode 4: classic corner-bracket marker wrapped around the hitbox.
    // ------------------------------------------------------------------
    private void renderClassicMarker(BufferBuilder buffer, Matrix4f matrix,
                                     float fx, float fy, float fz, double time, float fade) {
        int rgb = currentRgb;
        int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.55f);

        float size = sizeSetting.getFloat();
        float halfWidth = Math.max(0.22f, renderWidth * 0.5f + 0.08f) * size;
        float yBottom = fy - 0.06f;
        float yTop = fy + renderHeight + 0.06f;
        float height = yTop - yBottom;

        float cornerX = halfWidth;
        float cornerZ = halfWidth;
        float bracketY = Math.min(0.32f, height * 0.26f);
        float bracketXZ = Math.min(0.24f, halfWidth * 0.65f);
        float lineWidth = 0.02f + 0.006f * pulse;

        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                float x = fx + sx * cornerX;
                float z = fz + sz * cornerZ;
                for (int sy = -1; sy <= 1; sy += 2) {
                    float y = sy > 0 ? yTop : yBottom;
                    float verticalDir = sy > 0 ? -1f : 1f;
                    // Vertical bracket edge.
                    drawGlowSegment(buffer, matrix, x, y, z,
                            x, y + verticalDir * bracketY, z, lineWidth, rgb, 0.92f * fade);
                    // Horizontal bracket edges along X and Z.
                    drawGlowSegment(buffer, matrix, x, y, z,
                            x - sx * bracketXZ, y, z, lineWidth, rgb, 0.88f * fade);
                    drawGlowSegment(buffer, matrix, x, y, z,
                            x, y, z - sz * bracketXZ, lineWidth, rgb, 0.88f * fade);
                }
            }
        }

        // Floating diamond marker above the head.
        float bob = (float) Math.sin(time * 2.3) * 0.055f;
        float diamondY = yTop + 0.30f + bob;
        float diamondSize = (0.1f + 0.02f * pulse) * size;
        float spin = (float) time * 1.4f;
        float cos = (float) Math.cos(spin);
        float sin = (float) Math.sin(spin);
        float ax = fx + diamondSize * cos;
        float az = fz + diamondSize * sin;
        float bx = fx - diamondSize * cos;
        float bz = fz - diamondSize * sin;
        drawGlowSegment(buffer, matrix, ax, diamondY, az, fx, diamondY + diamondSize * 1.25f, fz, lineWidth, bright, 0.9f * fade);
        drawGlowSegment(buffer, matrix, fx, diamondY + diamondSize * 1.25f, fz, bx, diamondY, bz, lineWidth, bright, 0.9f * fade);
        drawGlowSegment(buffer, matrix, bx, diamondY, bz, fx, diamondY - diamondSize * 0.9f, fz, lineWidth, bright, 0.9f * fade);
        drawGlowSegment(buffer, matrix, fx, diamondY - diamondSize * 0.9f, fz, ax, diamondY, az, lineWidth, bright, 0.9f * fade);
    }

    // ------------------------------------------------------------------
    // Mode 5: glowing 3D box with translucent fill around the hitbox.
    // ------------------------------------------------------------------
    private void renderBox(BufferBuilder buffer, Matrix4f matrix,
                           float fx, float fy, float fz, double time, float fade) {
        float size = sizeSetting.getFloat();
        float halfWidth = Math.max(0.22f, renderWidth * 0.5f + 0.05f) * size;
        float pad = 0.035f * size;
        float minX = fx - halfWidth - pad;
        float maxX = fx + halfWidth + pad;
        float minY = fy - pad;
        float maxY = fy + renderHeight * (0.94f + 0.06f * size) + pad;
        float minZ = fz - halfWidth - pad;
        float maxZ = fz + halfWidth + pad;

        int rgb = currentRgb;
        int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.42f);
        float breathe = 0.5f + 0.5f * (float) Math.sin(time * 2.2);
        float lineWidth = (0.018f + 0.008f * breathe) * (0.85f + 0.15f * size);

        WorldRenderUtil.boxFill(buffer, matrix, minX, minY, minZ, maxX, maxY, maxZ,
                rgb, (0.07f + 0.04f * breathe) * fade);
        WorldRenderUtil.boxEdges(buffer, matrix, minX, minY, minZ, maxX, maxY, maxZ,
                rgb, (0.82f + 0.14f * breathe) * fade, lineWidth);

        // Subtle inner bright frame that pulses opposite to the fill.
        float inset = 0.06f * size + 0.015f * (float) Math.sin(time * 2.2);
        WorldRenderUtil.boxEdges(buffer, matrix,
                minX + inset, minY + inset, minZ + inset,
                maxX - inset, maxY - inset, maxZ - inset,
                bright, 0.28f * fade, lineWidth * 0.55f);
    }

    // ------------------------------------------------------------------
    // Mode 6: ascending soul wisps spiralling around the target.
    // ------------------------------------------------------------------
    private void renderSoul(BufferBuilder buffer, Matrix4f matrix,
                            float cx, float cy, float cz, float radius,
                            double time, float fade) {
        int rgb = currentRgb;
        int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.72f);
        int ghost = ColorUtil.lerpRgb(rgb, 0x9FE8FF, 0.28f);
        int wisps = 7;
        float size = sizeSetting.getFloat();
        float bottom = cy - renderHeight * 0.45f;
        float span = renderHeight + 0.85f;

        // Soft soul aura around the body.
        drawGlowDisc(buffer, matrix, cx, cy, cz, radius * 0.9f, rgb, ghost, 0.10f * fade, 18);

        for (int i = 0; i < wisps; i++) {
            float offset = i / (float) wisps;
            float life = (float) ((time * 0.34 + offset) % 1.0);
            float sway = (float) Math.sin(life * Math.PI * 3.0 + i * 1.7) * 0.07f;
            float sizeEnvelope = (float) Math.sin(life * Math.PI);
            float wispSize = (0.07f + 0.13f * sizeEnvelope) * size;

            // Trail behind the wisp (older life positions).
            for (int trail = 3; trail >= 0; trail--) {
                float tailLife = life - trail * 0.048f;
                if (tailLife < 0f) {
                    continue;
                }
                float tailAngle = (float) time * 0.95f + i * (TAU / wisps) + tailLife * 2.6f + sway;
                float tailOrbit = radius * (0.76f - 0.42f * tailLife);
                float tx = cx + (float) Math.cos(tailAngle) * tailOrbit;
                float tz = cz + (float) Math.sin(tailAngle) * tailOrbit;
                float ty = bottom + tailLife * span
                        + (float) Math.sin(tailLife * Math.PI * 2.0 + i) * 0.06f;
                float tailEnvelope = (float) Math.sin(tailLife * Math.PI);
                float tailSize = wispSize * (trail == 0 ? 1f : 1f - trail * 0.17f);
                float tailAlpha = tailEnvelope * fade * (trail == 0 ? 0.86f : 0.32f / trail);
                int tailColor = trail == 0 ? rgb : ghost;
                drawGlowDisc(buffer, matrix, tx, ty, tz, tailSize, tailColor, bright, tailAlpha, 12);
            }

            // Bright eye at the head of the wisp.
            float headAngle = (float) time * 0.95f + i * (TAU / wisps) + life * 2.6f + sway;
            float headOrbit = radius * (0.76f - 0.42f * life);
            float hx = cx + (float) Math.cos(headAngle) * headOrbit;
            float hz = cz + (float) Math.sin(headAngle) * headOrbit;
            float hy = bottom + life * span + (float) Math.sin(life * Math.PI * 2.0 + i) * 0.06f;
            drawGlowDisc(buffer, matrix, hx, hy, hz, wispSize * 0.42f, bright, 0xFFFFFF,
                    sizeEnvelope * fade * 0.92f, 10);
        }
    }

    /**
     * Draws a camera-facing soft disc with radial alpha falloff, forming a
     * glowing sphere-like orb. All coordinates are camera-relative.
     */
    private static void drawGlowDisc(BufferBuilder buffer, Matrix4f matrix,
                                     float px, float py, float pz, float radius,
                                     int rgb, int coreRgb, float peakAlpha, int segments) {
        float fx = px;
        float fy = py;
        float fz = pz;
        float len = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (len < 1.0e-4f) {
            fx = 0f;
            fy = 0f;
            fz = 1f;
        } else {
            fx /= len;
            fy /= len;
            fz /= len;
        }

        // Right vector = normalize(cross(forward, up)).
        float rx = fz;
        float rz = -fx;
        float rLen = (float) Math.sqrt(rx * rx + rz * rz);
        float ry = 0f;
        if (rLen < 1.0e-4f) {
            rx = 1f;
            rz = 0f;
            rLen = 1f;
        }
        rx /= rLen;
        rz /= rLen;

        // Up vector = cross(right, forward).
        float ux = ry * fz - rz * fy;
        float uy = rz * fx - rx * fz;
        float uz = rx * fy - ry * fx;

        for (int ring = 0; ring < DISC_RADII.length - 1; ring++) {
            float r0 = DISC_RADII[ring] * radius;
            float r1 = DISC_RADII[ring + 1] * radius;
            float a0 = peakAlpha * DISC_ALPHAS[ring];
            float a1 = peakAlpha * DISC_ALPHAS[ring + 1];
            int c0 = ColorUtil.lerpRgb(rgb, coreRgb, DISC_WHITENESS[ring]);
            int c1 = ColorUtil.lerpRgb(rgb, coreRgb, DISC_WHITENESS[ring + 1]);

            for (int i = 0; i < segments; i++) {
                float angle0 = TAU * i / segments;
                float angle1 = TAU * (i + 1) / segments;
                float cos0 = (float) Math.cos(angle0);
                float sin0 = (float) Math.sin(angle0);
                float cos1 = (float) Math.cos(angle1);
                float sin1 = (float) Math.sin(angle1);

                float x00 = px + (ux * cos0 + rx * sin0) * r0;
                float y00 = py + (uy * cos0 + ry * sin0) * r0;
                float z00 = pz + (uz * cos0 + rz * sin0) * r0;

                float x01 = px + (ux * cos0 + rx * sin0) * r1;
                float y01 = py + (uy * cos0 + ry * sin0) * r1;
                float z01 = pz + (uz * cos0 + rz * sin0) * r1;

                float x10 = px + (ux * cos1 + rx * sin1) * r0;
                float y10 = py + (uy * cos1 + ry * sin1) * r0;
                float z10 = pz + (uz * cos1 + rz * sin1) * r0;

                float x11 = px + (ux * cos1 + rx * sin1) * r1;
                float y11 = py + (uy * cos1 + ry * sin1) * r1;
                float z11 = pz + (uz * cos1 + rz * sin1) * r1;

                WorldRenderUtil.vertex(buffer, matrix, x00, y00, z00, c0, a0);
                WorldRenderUtil.vertex(buffer, matrix, x10, y10, z10, c0, a0);
                WorldRenderUtil.vertex(buffer, matrix, x11, y11, z11, c1, a1);

                WorldRenderUtil.vertex(buffer, matrix, x00, y00, z00, c0, a0);
                WorldRenderUtil.vertex(buffer, matrix, x11, y11, z11, c1, a1);
                WorldRenderUtil.vertex(buffer, matrix, x01, y01, z01, c1, a1);
            }
        }
    }

    private static void drawGlowSegment(BufferBuilder buffer, Matrix4f matrix,
                                        float ax, float ay, float az,
                                        float bx, float by, float bz,
                                        float width, int rgb, float alpha) {
        WorldRenderUtil.glowSegment(buffer, matrix, ax, ay, az, bx, by, bz, width, rgb, alpha);
    }

    private static int lerpRgb(int from, int to, float t) {
        return ColorUtil.lerpRgb(from & 0xFFFFFF, to & 0xFFFFFF, t);
    }

    private void selectTarget(LivingEntity target) {
        if (activeTarget == target) {
            return;
        }
        activeTarget = target;
        fadingTarget = null;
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
        lastFrameNanos = 0L;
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
