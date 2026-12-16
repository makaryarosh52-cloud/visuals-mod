package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.NumberSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.ParticleRenderUtil;
import ru.visualsplus.util.WorldRenderUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Ambient glowing particles orbiting around the player: snowflakes, fireflies
 * or sparkle stars. Positions are derived analytically from time, so the
 * effect has no per-particle tick cost.
 */
public final class WorldParticles extends Module {
    private static final float TAU = (float) (Math.PI * 2.0);

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Stars", "Stars", "Snowflakes", "Fireflies"));
    private final NumberSetting count = addSetting(new NumberSetting("Count", 42f, 8f, 120f, 1f));
    private final NumberSetting size = addSetting(new NumberSetting("Size", 0.09f, 0.03f, 0.30f, 0.01f));
    private final NumberSetting speed = addSetting(new NumberSetting("Speed", 1.0f, 0.2f, 3.0f, 0.05f));
    private final NumberSetting radius = addSetting(new NumberSetting("Radius", 6.0f, 2.0f, 14.0f, 0.5f));
    private final ColorSetting color = addSetting(new ColorSetting("Color", ColorUtil.CYAN));

    private final List<AmbientParticle> particles = new ArrayList<>();
    private final long startNanos = System.nanoTime();

    public WorldParticles() {
        super("WorldParticles", "Ambient glowing particles around you", Category.VISUALS, ColorUtil.CYAN, true);
    }

    @Override
    protected void onDisable() {
        particles.clear();
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }

        int desiredCount = Math.max(1, Math.round(count.getFloat()));
        if (particles.size() != desiredCount) {
            rebuild(desiredCount);
        }
        if (particles.isEmpty()) {
            return;
        }

        double time = (System.nanoTime() - startNanos) / 1_000_000_000.0;
        float speedValue = speed.getFloat();
        float radiusValue = radius.getFloat();
        float baseSize = size.getFloat();
        int rgb = color.getColor();
        boolean snowflakes = mode.is("Snowflakes");
        boolean fireflies = mode.is("Fireflies");

        Camera camera = context.camera();
        Vec3d cameraPos = camera.getPos();
        Quaternionf cameraRotation = camera.getRotation();
        Vector3f right = new Vector3f(1f, 0f, 0f).rotate(cameraRotation);
        Vector3f up = new Vector3f(0f, 1f, 0f).rotate(cameraRotation);
        Matrix4f matrix = context.matrixStack().peek().getPositionMatrix();

        double playerX = player.getX();
        double playerY = player.getY();
        double playerZ = player.getZ();

        BufferBuilder buffer = WorldRenderUtil.beginTranslucentTriangles();
        for (AmbientParticle particle : particles) {
            double angle = particle.orbitAngle + time * speedValue * particle.orbitSpeed;
            double orbitRadius = radiusValue * particle.radiusFactor;
            double driftX = Math.sin(time * speedValue * 0.45 + particle.phase) * 0.4;
            double driftZ = Math.cos(time * speedValue * 0.40 + particle.phase * 1.7) * 0.4;
            double x = playerX + Math.cos(angle) * orbitRadius + driftX;
            double z = playerZ + Math.sin(angle) * orbitRadius + driftZ;

            double y;
            float alpha;
            if (snowflakes) {
                double fall = (time * speedValue * 0.09 * (0.5 + particle.orbitSpeed) + particle.fallPhase);
                fall = fall - Math.floor(fall);
                y = playerY + 0.15 + (1.0 - fall) * (2.3 + particle.yBase * 1.2);
                alpha = 0.35f + 0.65f * (float) Math.sin(Math.PI * fall);
            } else {
                y = playerY + 0.55 + particle.yBase + Math.sin(time * speedValue * particle.bobSpeed + particle.phase) * 0.32;
                float twinkle = 0.55f + 0.45f * (float) Math.sin(time * speedValue * particle.bobSpeed * 1.6 + particle.twinklePhase);
                alpha = Math.max(0.12f, twinkle);
            }

            float cx = (float) (x - cameraPos.x);
            float cy = (float) (y - cameraPos.y);
            float cz = (float) (z - cameraPos.z);
            float drawSize = baseSize * particle.sizeFactor;

            if (snowflakes) {
                float spin = particle.spinSeed + (float) time * speedValue * particle.orbitSpeed * 1.4f;
                ParticleRenderUtil.drawSnowflake(buffer, matrix, cx, cy, cz, right, up,
                        drawSize, spin, rgb, alpha * 0.9f);
            } else if (fireflies) {
                float pulse = 0.85f + 0.25f * (float) Math.sin(time * speedValue * particle.bobSpeed * 2.1 + particle.twinklePhase);
                ParticleRenderUtil.drawGlow(buffer, matrix, cx, cy, cz, right, up,
                        drawSize * pulse, rgb, alpha);
            } else {
                float spin = particle.spinSeed + (float) time * speedValue * particle.orbitSpeed * 0.9f;
                ParticleRenderUtil.drawStar(buffer, matrix, cx, cy, cz, right, up,
                        drawSize, spin, rgb, alpha);
            }
        }
        WorldRenderUtil.endTranslucentTriangles(buffer);
    }

    private void rebuild(int desiredCount) {
        particles.clear();
        Random random = new Random(0x51A7E5L);
        for (int i = 0; i < desiredCount; i++) {
            float orbitAngle = random.nextFloat() * TAU;
            float orbitSpeed = (0.07f + random.nextFloat() * 0.22f) * (random.nextBoolean() ? 1f : -1f);
            float radiusFactor = 0.30f + random.nextFloat() * 0.70f;
            float yBase = random.nextFloat() * 2.1f;
            float phase = random.nextFloat() * TAU;
            float bobSpeed = 0.45f + random.nextFloat() * 0.9f;
            float twinklePhase = random.nextFloat() * TAU;
            float sizeFactor = 0.65f + random.nextFloat() * 0.75f;
            float spinSeed = random.nextFloat() * TAU;
            float fallPhase = random.nextFloat();
            particles.add(new AmbientParticle(orbitAngle, orbitSpeed, radiusFactor, yBase, phase,
                    bobSpeed, twinklePhase, sizeFactor, spinSeed, fallPhase));
        }
    }

    private record AmbientParticle(float orbitAngle, float orbitSpeed, float radiusFactor, float yBase,
                                   float phase, float bobSpeed, float twinklePhase, float sizeFactor,
                                   float spinSeed, float fallPhase) {
    }
}
