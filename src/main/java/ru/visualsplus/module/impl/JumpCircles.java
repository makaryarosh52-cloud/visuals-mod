package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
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

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Spawns an expanding, gradient-coloured ring underneath the player on every jump.
 * The expansion speed, thickness and fade-out are interpolated per frame and the
 * ring colour and overall size can be adjusted from the ClickGUI.
 */
public final class JumpCircles extends Module {
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final float[] RADIAL_OFFSETS = {-3.2f, -0.9f, 0.9f, 3.2f};
    private static final float[] RADIAL_ALPHAS = {0.0f, 1.0f, 1.0f, 0.0f};

    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.PINK));
    private final SliderSetting sizeSetting = addSetting(new SliderSetting("Size", 1f, 0.5f, 2.5f, 0.05f));
    private final ModeSetting styleSetting = addSetting(new ModeSetting(
            "Style", "Ring", "Ring", "Wave", "Portal", "Snowflake"));
    private final SliderSetting lifetimeSetting = addSetting(new SliderSetting("Lifetime", 1.5f, 0.4f, 3.0f, 0.1f));

    private final List<JumpCircle> circles = new ArrayList<>();
    private final long startNanos = System.nanoTime();

    private ClientPlayerEntity lastPlayer;
    private ClientWorld lastWorld;
    private boolean wasOnGround;
    private int cooldown;
    private long seedCounter;
    private long lastFrameNanos;
    private int currentRgb;

    public JumpCircles() {
        super("JumpCircles", "Expanding gradient ring on every jump", Category.VISUALS, ColorUtil.PINK, true);
        currentRgb = colorSetting.getColor();
    }

    @Override
    protected void onDisable() {
        circles.clear();
        lastPlayer = null;
        lastWorld = null;
        wasOnGround = false;
        cooldown = 0;
        lastFrameNanos = 0L;
    }

    @Override
    public void onTick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            circles.clear();
            lastPlayer = null;
            lastWorld = null;
            wasOnGround = false;
            return;
        }

        long now = System.nanoTime();
        long lifetime = lifetimeNanos();
        Iterator<JumpCircle> iterator = circles.iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().spawnNanos >= lifetime) {
                iterator.remove();
            }
        }

        // Reset edge detection after a respawn or dimension change.
        if (lastPlayer != player || lastWorld != world) {
            lastPlayer = player;
            lastWorld = world;
            wasOnGround = player.isOnGround();
            cooldown = 0;
            return;
        }

        if (cooldown > 0) {
            cooldown--;
        }

        boolean onGround = player.isOnGround();
        boolean jumped = wasOnGround
                && !onGround
                && player.getVelocity().y > 0.08
                && !player.isTouchingWater()
                && !player.isClimbing()
                && !player.getAbilities().flying
                && !player.isSpectator()
                && cooldown <= 0;
        wasOnGround = onGround;

        if (jumped) {
            // Anchor the ring on the ground below the jump origin using the
            // interpolated position so it lines up with the player's feet.
            Vec3d origin = ClientCompat.getLerpedPos(player, 0f);
            circles.add(new JumpCircle(origin.x, origin.y + 0.04, origin.z, now, nextSeed()));
            cooldown = 6;
        }
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        if (circles.isEmpty()) {
            return;
        }
        long now = System.nanoTime();

        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));
        currentRgb = lerpRgb(currentRgb, colorSetting.getColor(), 1f - (float) Math.exp(-dt * 10f));
        long lifetime = lifetimeNanos();

        boolean hasVisibleCircle = false;
        for (JumpCircle circle : circles) {
            if (progressOf(circle, now, lifetime) < 1f) {
                hasVisibleCircle = true;
                break;
            }
        }
        if (!hasVisibleCircle) {
            return;
        }

        Vec3d camera = context.camera().getPos();
        double time = (now - startNanos) / 1_000_000_000.0;
        float size = sizeSetting.getFloat();
        String style = styleSetting.getMode();
        int rgb = currentRgb;
        int dark = ColorUtil.lerpRgb(rgb, 0x000000, 0.45f);
        int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.62f);

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();
            for (JumpCircle circle : circles) {
                float progress = progressOf(circle, now, lifetime);
                if (progress >= 1f) {
                    continue;
                }

                // Quick smooth fade-in, eased expansion and a long smooth fade-out.
                float appear = smooth(Math.min(1f, progress / 0.09f));
                float remaining = 1f - progress;
                float fadeOut = remaining * remaining * (3f - 2f * remaining);
                fadeOut *= (float) Math.sqrt(remaining);
                float envelope = appear * fadeOut;
                float eased = 1f - (float) Math.pow(1f - progress, 3.2f);

                float radius = (0.16f + eased * 1.12f) * size;
                float thickness = 0.068f * size * (1f - 0.45f * progress);
                float rotation = circle.seed * TAU + (float) time * 0.45f;

                float cx = (float) circle.x - (float) camera.x;
                float cy = (float) circle.y - (float) camera.y;
                float cz = (float) circle.z - (float) camera.z;

                if ("Wave".equals(style)) {
                    // Three concentric ripples: a wide soft glow followed by two sharper crests.
                    drawCircle(buffer, matrix, cx, cy, cz, radius, thickness * 2.1f, rotation, 0f,
                            rgb, dark, bright, 0.26f * envelope, 64);
                    drawCircle(buffer, matrix, cx, cy, cz, radius, thickness * 0.95f,
                            -rotation, 0.6f, rgb, dark, bright, 0.82f * envelope, 72);
                    drawCircle(buffer, matrix, cx, cy, cz, radius * (1f - 0.20f * progress), thickness * 0.55f,
                            rotation * 1.4f, 2.1f, rgb, dark, bright, 0.48f * envelope, 56);
                    drawCircle(buffer, matrix, cx, cy, cz, radius * (1f - 0.42f * progress), thickness * 0.38f,
                            -rotation * 1.8f, 3.6f, rgb, dark, bright, 0.30f * envelope, 44);
                } else if ("Portal".equals(style)) {
                    // Swirling filled portal disc with a glowing rim.
                    drawPortalDisc(buffer, matrix, cx, cy, cz, radius, rotation, 2.3f,
                            rgb, dark, bright, 0.66f * envelope, 60);
                    drawCircle(buffer, matrix, cx, cy, cz, radius, thickness * 1.55f, rotation, 0f,
                            rgb, dark, bright, 0.34f * envelope, 64);
                    drawCircle(buffer, matrix, cx, cy, cz, radius, thickness, -rotation, 0.4f,
                            rgb, dark, bright, 0.92f * envelope, 72);
                    drawCircle(buffer, matrix, cx, cy, cz, radius * 0.34f, thickness * 0.45f, rotation * 2f, 1.3f,
                            rgb, dark, bright, 0.58f * envelope, 36);
                } else if ("Snowflake".equals(style)) {
                    // Frosty ring with six rotating crystalline spokes.
                    drawCircle(buffer, matrix, cx, cy, cz, radius, thickness * 1.9f, rotation, 0f,
                            rgb, dark, bright, 0.20f * envelope, 56);
                    drawCircle(buffer, matrix, cx, cy, cz, radius, thickness * 0.85f, rotation, 0f,
                            rgb, dark, bright, 0.78f * envelope, 64);
                    drawSnowflakeSpokes(buffer, matrix, cx, cy, cz, radius, thickness,
                            rotation * 0.75f, rgb, dark, bright, 0.90f * envelope);
                } else {
                    // Soft outer glow pass.
                    drawCircle(buffer, matrix, cx, cy, cz, radius, thickness * 1.9f, rotation, 0f,
                            rgb, dark, bright, 0.22f * envelope, 64);

                    // Main gradient ring with a glowing core.
                    drawCircle(buffer, matrix, cx, cy, cz, radius, thickness, rotation, 0f,
                            rgb, dark, bright, 0.84f * envelope, 72);

                    // A thinner inner echo adds depth to the gradient.
                    drawCircle(buffer, matrix, cx, cy, cz, radius * 0.68f, thickness * 0.5f, -rotation, 1.9f,
                            rgb, dark, bright, 0.34f * envelope, 48);
                }
            }
        } finally {
            try {
                WorldRenderUtil.endTranslucentTriangles(buffer);
            } finally {
                WorldRenderUtil.popPose(matrices);
            }
        }
    }

    private static void drawCircle(BufferBuilder buffer, Matrix4f matrix, float cx, float cy, float cz,
                                   float radius, float thickness, float rotation, float phaseShift,
                                   int rgb, int dark, int bright, float peakAlpha, int segments) {
        for (int i = 0; i < segments; i++) {
            float angle0 = TAU * i / segments;
            float angle1 = TAU * (i + 1) / segments;

            int rgb0 = gradientColor(angle0, rotation, phaseShift, rgb, dark, bright);
            int rgb1 = gradientColor(angle1, rotation, phaseShift, rgb, dark, bright);

            float cos0 = (float) Math.cos(angle0);
            float sin0 = (float) Math.sin(angle0);
            float cos1 = (float) Math.cos(angle1);
            float sin1 = (float) Math.sin(angle1);

            // A subtle radial alpha gradient across the ribbon.
            float alphaScale0 = 0.82f + 0.18f * (float) Math.sin(angle0 * 2f + rotation);
            float alphaScale1 = 0.82f + 0.18f * (float) Math.sin(angle1 * 2f + rotation);

            for (int strip = 0; strip < RADIAL_OFFSETS.length - 1; strip++) {
                float inner = radius + RADIAL_OFFSETS[strip] * thickness;
                float outer = radius + RADIAL_OFFSETS[strip + 1] * thickness;
                float alphaInner0 = peakAlpha * RADIAL_ALPHAS[strip] * alphaScale0;
                float alphaOuter0 = peakAlpha * RADIAL_ALPHAS[strip + 1] * alphaScale0;
                float alphaInner1 = peakAlpha * RADIAL_ALPHAS[strip] * alphaScale1;
                float alphaOuter1 = peakAlpha * RADIAL_ALPHAS[strip + 1] * alphaScale1;

                float x00 = cx + inner * cos0;
                float z00 = cz + inner * sin0;
                float x01 = cx + outer * cos0;
                float z01 = cz + outer * sin0;
                float x10 = cx + inner * cos1;
                float z10 = cz + inner * sin1;
                float x11 = cx + outer * cos1;
                float z11 = cz + outer * sin1;

                WorldRenderUtil.vertex(buffer, matrix, x00, cy, z00, rgb0, alphaInner0);
                WorldRenderUtil.vertex(buffer, matrix, x10, cy, z10, rgb1, alphaInner1);
                WorldRenderUtil.vertex(buffer, matrix, x11, cy, z11, rgb1, alphaOuter1);

                WorldRenderUtil.vertex(buffer, matrix, x00, cy, z00, rgb0, alphaInner0);
                WorldRenderUtil.vertex(buffer, matrix, x11, cy, z11, rgb1, alphaOuter1);
                WorldRenderUtil.vertex(buffer, matrix, x01, cy, z01, rgb0, alphaOuter0);
            }
        }
    }

    /**
     * Filled swirling disc used by the Portal style: a soft radial gradient from a
     * bright core to the rim with a spiral colour sweep across it.
     */
    private static void drawPortalDisc(BufferBuilder buffer, Matrix4f matrix,
                                       float cx, float cy, float cz,
                                       float radius, float rotation, float phaseShift,
                                       int rgb, int dark, int bright,
                                       float peakAlpha, int segments) {
        final float[] radial = {0.0f, 0.18f, 0.42f, 0.68f, 0.88f, 1.0f};
        final float[] radialAlpha = {0.04f, 0.20f, 0.40f, 0.58f, 0.74f, 0.30f};
        for (int ring = 0; ring < radial.length - 1; ring++) {
            float r0 = radius * radial[ring];
            float r1 = radius * radial[ring + 1];
            float a0 = peakAlpha * radialAlpha[ring];
            float a1 = peakAlpha * radialAlpha[ring + 1];
            for (int i = 0; i < segments; i++) {
                float angle0 = TAU * i / segments;
                float angle1 = TAU * (i + 1) / segments;
                float cos0 = (float) Math.cos(angle0);
                float sin0 = (float) Math.sin(angle0);
                float cos1 = (float) Math.cos(angle1);
                float sin1 = (float) Math.sin(angle1);

                int col00 = spiralColor(angle0, radial[ring], rotation, phaseShift, rgb, dark, bright);
                int col10 = spiralColor(angle1, radial[ring], rotation, phaseShift, rgb, dark, bright);
                int col01 = spiralColor(angle0, radial[ring + 1], rotation, phaseShift, rgb, dark, bright);
                int col11 = spiralColor(angle1, radial[ring + 1], rotation, phaseShift, rgb, dark, bright);

                WorldRenderUtil.vertex(buffer, matrix, cx + r0 * cos0, cy, cz + r0 * sin0, col00, a0);
                WorldRenderUtil.vertex(buffer, matrix, cx + r1 * cos0, cy, cz + r1 * sin0, col01, a1);
                WorldRenderUtil.vertex(buffer, matrix, cx + r1 * cos1, cy, cz + r1 * sin1, col11, a1);

                WorldRenderUtil.vertex(buffer, matrix, cx + r0 * cos0, cy, cz + r0 * sin0, col00, a0);
                WorldRenderUtil.vertex(buffer, matrix, cx + r1 * cos1, cy, cz + r1 * sin1, col11, a1);
                WorldRenderUtil.vertex(buffer, matrix, cx + r0 * cos1, cy, cz + r0 * sin1, col10, a0);
            }
        }
    }

    private static int spiralColor(float angle, float radialFraction, float rotation, float phaseShift,
                                   int rgb, int dark, int bright) {
        float swirl = angle + rotation + radialFraction * 4.2f + phaseShift;
        float wave = 0.5f + 0.5f * (float) Math.sin(swirl);
        float secondary = 0.5f + 0.5f * (float) Math.sin(swirl * 2f + 1.1f);
        float t = ColorUtil.clamp01(wave * 0.72f + secondary * 0.28f);
        if (t < 0.5f) {
            return ColorUtil.lerpRgb(dark, rgb, t * 2f);
        }
        return ColorUtil.lerpRgb(rgb, bright, (t - 0.5f) * 2f);
    }

    /**
     * Six crystalline spokes with small side branches, used by the Snowflake style.
     */
    private static void drawSnowflakeSpokes(BufferBuilder buffer, Matrix4f matrix,
                                            float cx, float cy, float cz,
                                            float radius, float thickness, float rotation,
                                            int rgb, int dark, int bright, float alpha) {
        float innerStart = radius * 0.12f;
        float spokeEnd = radius * 1.12f;
        float halfWidth = Math.max(0.012f, thickness * 0.55f);
        int centerColor = ColorUtil.lerpRgb(rgb, bright, 0.45f);
        for (int k = 0; k < 6; k++) {
            float angle = rotation + k * TAU / 6f;
            float dx = (float) Math.cos(angle);
            float dz = (float) Math.sin(angle);
            int tipColor = k % 2 == 0 ? rgb : ColorUtil.lerpRgb(rgb, bright, 0.25f);

            // Soft glow under the main spoke.
            emitSpokeAt(buffer, matrix, cx, cy, cz, dx, dz, innerStart, spokeEnd,
                    halfWidth * 2.4f, dark, dark, alpha * 0.16f);
            // Main spoke.
            emitSpokeAt(buffer, matrix, cx, cy, cz, dx, dz, innerStart, spokeEnd,
                    halfWidth, centerColor, tipColor, alpha);

            // Side branches at two positions along the arm.
            for (int b = 0; b < 2; b++) {
                float along = radius * (b == 0 ? 0.58f : 0.82f);
                float branchLength = radius * (b == 0 ? 0.26f : 0.17f);
                float startX = cx + dx * along;
                float startZ = cz + dz * along;
                float branchAngle = angle + (float) Math.PI / 3f;
                float bx = (float) Math.cos(branchAngle);
                float bz = (float) Math.sin(branchAngle);
                emitSpokeAt(buffer, matrix, startX, cy, startZ, bx, bz, 0f, branchLength,
                        halfWidth * 0.72f, centerColor, tipColor, alpha * 0.88f);
                branchAngle = angle - (float) Math.PI / 3f;
                bx = (float) Math.cos(branchAngle);
                bz = (float) Math.sin(branchAngle);
                emitSpokeAt(buffer, matrix, startX, cy, startZ, bx, bz, 0f, branchLength,
                        halfWidth * 0.72f, centerColor, tipColor, alpha * 0.88f);
            }
        }
    }

    private static void emitSpokeAt(BufferBuilder buffer, Matrix4f matrix,
                                    float cx, float cy, float cz,
                                    float dx, float dz, float rStart, float rEnd,
                                    float halfWidth, int innerColor, int outerColor, float alpha) {
        float px = -dz;
        float pz = dx;
        float sx = cx + dx * rStart;
        float sz = cz + dz * rStart;
        float ex = cx + dx * rEnd;
        float ez = cz + dz * rEnd;

        float sLx = sx - px * halfWidth;
        float sLz = sz - pz * halfWidth;
        float sRx = sx + px * halfWidth;
        float sRz = sz + pz * halfWidth;
        float eLx = ex - px * halfWidth;
        float eLz = ez - pz * halfWidth;
        float eRx = ex + px * halfWidth;
        float eRz = ez + pz * halfWidth;

        WorldRenderUtil.vertex(buffer, matrix, sLx, cy, sLz, innerColor, alpha);
        WorldRenderUtil.vertex(buffer, matrix, eLx, cy, eLz, outerColor, alpha);
        WorldRenderUtil.vertex(buffer, matrix, eRx, cy, eRz, outerColor, alpha);

        WorldRenderUtil.vertex(buffer, matrix, sLx, cy, sLz, innerColor, alpha);
        WorldRenderUtil.vertex(buffer, matrix, eRx, cy, eRz, outerColor, alpha);
        WorldRenderUtil.vertex(buffer, matrix, sRx, cy, sRz, innerColor, alpha);
    }

    private static int gradientColor(float angle, float rotation, float phaseShift,
                                     int rgb, int dark, int bright) {
        float wave = 0.5f + 0.5f * (float) Math.sin(angle + rotation + phaseShift);
        float secondary = 0.5f + 0.5f * (float) Math.sin(angle * 2f - rotation + phaseShift * 1.7f);
        float t = ColorUtil.clamp01(wave * 0.78f + secondary * 0.22f);
        if (t < 0.5f) {
            return ColorUtil.lerpRgb(dark, rgb, t * 2f);
        }
        return ColorUtil.lerpRgb(rgb, bright, (t - 0.5f) * 2f);
    }

    private long lifetimeNanos() {
        return Math.max(1L, (long) (lifetimeSetting.getFloat() * 1_000_000_000L));
    }

    private static float progressOf(JumpCircle circle, long now, long lifetimeNanos) {
        return ColorUtil.clamp01((now - circle.spawnNanos) / (float) lifetimeNanos);
    }

    private float nextSeed() {
        seedCounter++;
        return (seedCounter * 0.61803398875f) % 1f;
    }

    private static float smooth(float t) {
        t = ColorUtil.clamp01(t);
        return t * t * (3f - 2f * t);
    }

    private static int lerpRgb(int from, int to, float t) {
        return ColorUtil.lerpRgb(from & 0xFFFFFF, to & 0xFFFFFF, t);
    }

    private record JumpCircle(double x, double y, double z, long spawnNanos, float seed) {
    }
}
