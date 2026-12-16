package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.NumberSetting;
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
    private final NumberSetting sizeSetting = addSetting(new NumberSetting("Size", 1f, 0.5f, 2.5f, 0.05f));
    private final ModeSetting styleSetting = addSetting(new ModeSetting(
            "Style", "Double", "Double", "Ripple", "Spiral"));
    private final NumberSetting lifetimeSetting = addSetting(new NumberSetting("Lifetime", 1.5f, 0.6f, 2.5f, 0.1f));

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
            circles.add(new JumpCircle(player.getX(), player.getY() + 0.04, player.getZ(), now, nextSeed()));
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
        Matrix4f matrix = context.matrixStack().peek().getPositionMatrix();
        double time = (now - startNanos) / 1_000_000_000.0;
        float size = sizeSetting.getFloat();
        String style = styleSetting.getMode();
        int rgb = currentRgb;
        int dark = ColorUtil.lerpRgb(rgb, 0x000000, 0.45f);
        int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.62f);

        BufferBuilder buffer = WorldRenderUtil.beginTranslucentTriangles();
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

            if ("Ripple".equals(style)) {
                drawCircle(buffer, matrix, cx, cy, cz, radius, thickness * 1.9f, rotation, 0f,
                        rgb, dark, bright, 0.3f * envelope, 64);
                drawCircle(buffer, matrix, cx, cy, cz, radius, thickness, rotation, 0f,
                        rgb, dark, bright, 0.88f * envelope, 72);
            } else if ("Spiral".equals(style)) {
                for (int ring = 0; ring < 3; ring++) {
                    float ringRadius = radius * (1f - ring * 0.24f);
                    float ringThickness = thickness * (1f - ring * 0.16f);
                    float ringRotation = ring % 2 == 0 ? rotation : -rotation;
                    drawCircle(buffer, matrix, cx, cy, cz, ringRadius, ringThickness,
                            ringRotation, ring * 1.7f, rgb, dark, bright,
                            (0.7f - ring * 0.18f) * envelope, 56 - ring * 8);
                }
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
        WorldRenderUtil.endTranslucentTriangles(buffer);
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
