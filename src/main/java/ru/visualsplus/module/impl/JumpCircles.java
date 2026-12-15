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
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.WorldRenderUtil;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Spawns an expanding, gradient-coloured ring underneath the player on every jump.
 * A ring lives for exactly 1.5 seconds and fades out smoothly.
 */
public final class JumpCircles extends Module {
    private static final long LIFETIME_NANOS = 1_500_000_000L;
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final float[] RADIAL_OFFSETS = {-3.2f, -0.9f, 0.9f, 3.2f};
    private static final float[] RADIAL_ALPHAS = {0.0f, 1.0f, 1.0f, 0.0f};

    private final List<JumpCircle> circles = new ArrayList<>();
    private final long startNanos = System.nanoTime();

    private ClientPlayerEntity lastPlayer;
    private ClientWorld lastWorld;
    private boolean wasOnGround;
    private int cooldown;
    private long seedCounter;

    public JumpCircles() {
        super("JumpCircles", "Expanding gradient ring on every jump", Category.VISUALS, ColorUtil.PINK, true);
    }

    @Override
    protected void onDisable() {
        circles.clear();
        lastPlayer = null;
        lastWorld = null;
        wasOnGround = false;
        cooldown = 0;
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
        Iterator<JumpCircle> iterator = circles.iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().spawnNanos >= LIFETIME_NANOS) {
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

        boolean hasVisibleCircle = false;
        for (JumpCircle circle : circles) {
            if (progressOf(circle, now) < 1f) {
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

        BufferBuilder buffer = WorldRenderUtil.beginTranslucentTriangles();
        for (JumpCircle circle : circles) {
            float progress = progressOf(circle, now);
            if (progress >= 1f) {
                continue;
            }

            // Quick fade-in, smooth cubic expansion and long fade-out.
            float appear = smooth(Math.min(1f, progress / 0.07f));
            float fadeOut = (float) Math.pow(1f - progress, 1.35);
            float envelope = appear * fadeOut;
            float eased = 1f - (float) Math.pow(1f - progress, 3.0);

            float radius = 0.16f + eased * 1.12f;
            float thickness = 0.068f * (1f - 0.45f * progress);
            float rotation = circle.seed * TAU + (float) time * 0.45f;

            float cx = (float) circle.x - (float) camera.x;
            float cy = (float) circle.y - (float) camera.y;
            float cz = (float) circle.z - (float) camera.z;

            drawCircle(buffer, matrix, cx, cy, cz, radius, thickness, rotation, 0f,
                    0.82f * envelope, 64);

            // A thinner inner echo adds depth to the gradient.
            drawCircle(buffer, matrix, cx, cy, cz, radius * 0.68f, thickness * 0.5f, -rotation, 1.9f,
                    0.34f * envelope, 48);
        }
        WorldRenderUtil.endTranslucentTriangles(buffer);
    }

    private static void drawCircle(BufferBuilder buffer, Matrix4f matrix, float cx, float cy, float cz,
                                   float radius, float thickness, float rotation, float phaseShift,
                                   float peakAlpha, int segments) {
        for (int i = 0; i < segments; i++) {
            float angle0 = TAU * i / segments;
            float angle1 = TAU * (i + 1) / segments;

            float gradient0 = 0.5f + 0.5f * (float) Math.sin(angle0 + rotation + phaseShift);
            float gradient1 = 0.5f + 0.5f * (float) Math.sin(angle1 + rotation + phaseShift);
            int rgb0 = ColorUtil.palette(gradient0);
            int rgb1 = ColorUtil.palette(gradient1);

            float cos0 = (float) Math.cos(angle0);
            float sin0 = (float) Math.sin(angle0);
            float cos1 = (float) Math.cos(angle1);
            float sin1 = (float) Math.sin(angle1);

            for (int strip = 0; strip < RADIAL_OFFSETS.length - 1; strip++) {
                float inner = radius + RADIAL_OFFSETS[strip] * thickness;
                float outer = radius + RADIAL_OFFSETS[strip + 1] * thickness;
                float alphaInner = peakAlpha * RADIAL_ALPHAS[strip];
                float alphaOuter = peakAlpha * RADIAL_ALPHAS[strip + 1];

                float x00 = cx + inner * cos0;
                float z00 = cz + inner * sin0;
                float x01 = cx + outer * cos0;
                float z01 = cz + outer * sin0;
                float x10 = cx + inner * cos1;
                float z10 = cz + inner * sin1;
                float x11 = cx + outer * cos1;
                float z11 = cz + outer * sin1;

                WorldRenderUtil.vertex(buffer, matrix, x00, cy, z00, rgb0, alphaInner);
                WorldRenderUtil.vertex(buffer, matrix, x10, cy, z10, rgb1, alphaInner);
                WorldRenderUtil.vertex(buffer, matrix, x11, cy, z11, rgb1, alphaOuter);

                WorldRenderUtil.vertex(buffer, matrix, x00, cy, z00, rgb0, alphaInner);
                WorldRenderUtil.vertex(buffer, matrix, x11, cy, z11, rgb1, alphaOuter);
                WorldRenderUtil.vertex(buffer, matrix, x01, cy, z01, rgb0, alphaOuter);
            }
        }
    }

    private static float progressOf(JumpCircle circle, long now) {
        return Math.max(0f, Math.min(1f, (now - circle.spawnNanos) / (float) LIFETIME_NANOS));
    }

    private float nextSeed() {
        seedCounter++;
        return (seedCounter * 0.61803398875f) % 1f;
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    private record JumpCircle(double x, double y, double z, long spawnNanos, float seed) {
    }
}
