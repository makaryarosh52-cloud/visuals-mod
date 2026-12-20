package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Ambient 3D particles floating around the player in the configured spawn
 * radius. Four modes are available: Snowflakes, Fireflies, Stars and Sakura
 * petals. Positions are derived analytically from time, so the effect has no
 * per-particle tick cost.
 */
public final class WorldParticles extends Module {
    private static final float TAU = (float) (Math.PI * 2.0);

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Snowflakes",
            "Snowflakes", "Fireflies", "Stars", "Sakura"));
    private final SliderSetting count = addSetting(new SliderSetting("Count", 56f, 8f, 200f, 1f));
    private final SliderSetting radius = addSetting(new SliderSetting("Spawn Radius", 6.0f, 2.0f, 16.0f, 0.5f));
    private final SliderSetting fallSpeed = addSetting(new SliderSetting("Fall Speed", 1.0f, 0.1f, 4.0f, 0.05f));
    private final SliderSetting speed = addSetting(new SliderSetting("Speed", 1.0f, 0.2f, 3.0f, 0.05f));
    private final SliderSetting size = addSetting(new SliderSetting("Size", 0.09f, 0.03f, 0.30f, 0.01f));
    private final ColorSetting color = addSetting(new ColorSetting("Color", 0xEAF6FF));

    private final List<AmbientParticle> particles = new ArrayList<>();
    private final long startNanos = System.nanoTime();

    public WorldParticles() {
        super("WorldParticles", "Ambient particles around you: snowflakes, fireflies, stars or sakura", Category.VISUALS, ColorUtil.CYAN, true);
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
        float fallValue = fallSpeed.getFloat();
        float radiusValue = radius.getFloat();
        float baseSize = size.getFloat();
        int rgb = color.getColor();
        boolean snowflakes = mode.is("Snowflakes");
        boolean fireflies = mode.is("Fireflies");
        boolean sakura = mode.is("Sakura");
        boolean falling = snowflakes || sakura;

        Camera camera = context.camera();
        Vec3d cameraPos = camera.getPos();
        Quaternionf cameraRotation = camera.getRotation();
        Vector3f right = new Vector3f(1f, 0f, 0f).rotate(cameraRotation);
        Vector3f up = new Vector3f(0f, 1f, 0f).rotate(cameraRotation);

        // Interpolate the centre between ticks so the particle field follows the
        // player smoothly instead of stepping once per tick.
        Vec3d center = ClientCompat.getLerpedPos(player, context.tickCounter().getTickDelta(true));
        double playerX = center.x;
        double playerY = center.y;
        double playerZ = center.z;

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();
            for (AmbientParticle particle : particles) {
                double angle = particle.orbitAngle + time * speedValue * particle.orbitSpeed;
                double orbitRadius = radiusValue * (0.15 + 0.85 * particle.radiusFactor);
                double driftX = Math.sin(time * speedValue * 0.45 + particle.phase) * 0.4;
                double driftZ = Math.cos(time * speedValue * 0.40 + particle.phase * 1.7) * 0.4;
                double x = playerX + Math.cos(angle) * orbitRadius + driftX;
                double z = playerZ + Math.sin(angle) * orbitRadius + driftZ;

                double y;
                float alpha;
                float drawSize = baseSize * particle.sizeFactor;

                if (falling) {
                    float modeSpeed = sakura ? 0.30f : 0.95f;
                    double fall = time * fallValue * modeSpeed * (0.35 + particle.orbitSpeed * 1.6) + particle.fallPhase;
                    fall = fall - Math.floor(fall);
                    double columnHeight = sakura ? 5.5 : 5.0;
                    y = playerY + 0.1 + (1.0 - fall) * columnHeight;
                    float fade = (float) Math.sin(Math.PI * fall);
                    alpha = sakura ? Math.max(0.10f, fade * 0.95f) : 0.30f + 0.70f * fade;
                    if (sakura) {
                        // Petals sway noticeably more than snow while falling.
                        x += Math.sin(time * speedValue * 1.9 + particle.phase + fall * TAU) * 0.55;
                        z += Math.cos(time * speedValue * 1.6 + particle.phase * 1.3 + fall * TAU) * 0.55;
                        drawSize *= 1.9f;
                    }
                } else if (fireflies) {
                    y = playerY + 0.5 + particle.yBase * 1.6 + Math.sin(time * speedValue * particle.bobSpeed + particle.phase) * 0.32;
                    float twinkle = 0.55f + 0.45f * (float) Math.sin(time * speedValue * particle.bobSpeed * 1.9 + particle.twinklePhase);
                    alpha = Math.max(0.12f, twinkle);
                } else {
                    // Stars sparkle high above the player.
                    y = playerY + 2.2 + particle.yBase * 1.8 + Math.sin(time * speedValue * particle.bobSpeed * 0.5 + particle.phase) * 0.12;
                    float twinkle = 0.50f + 0.50f * (float) Math.sin(time * speedValue * particle.bobSpeed * 1.7 + particle.twinklePhase);
                    alpha = Math.max(0.10f, twinkle);
                }

                float cx = (float) (x - cameraPos.x);
                float cy = (float) (y - cameraPos.y);
                float cz = (float) (z - cameraPos.z);

                if (snowflakes) {
                    float spin = particle.spinSeed + (float) time * speedValue * particle.orbitSpeed * 1.4f;
                    ParticleRenderUtil.drawSnowflake(buffer, matrix, cx, cy, cz, right, up,
                            drawSize, spin, rgb, alpha * 0.9f);
                } else if (sakura) {
                    float spin = particle.spinSeed + (float) time * speedValue * (0.8f + particle.orbitSpeed * 2.0f);
                    int petalRgb = ColorUtil.lerpRgb(rgb, 0xFF9EC4, 0.35f);
                    ParticleRenderUtil.drawPetal(buffer, matrix, cx, cy, cz, right, up,
                            drawSize, spin, petalRgb, alpha);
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
        } finally {
            try {
                WorldRenderUtil.endTranslucentTriangles(buffer);
            } finally {
                WorldRenderUtil.popPose(matrices);
            }
        }
    }

    private void rebuild(int desiredCount) {
        particles.clear();
        Random random = new Random(0x51A7E5L);
        for (int i = 0; i < desiredCount; i++) {
            float orbitAngle = random.nextFloat() * TAU;
            float orbitSpeed = 0.07f + random.nextFloat() * 0.22f;
            if (random.nextBoolean()) {
                orbitSpeed = -orbitSpeed;
            }
            float radiusFactor = random.nextFloat();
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
