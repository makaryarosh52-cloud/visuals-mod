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
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.ParticleRenderUtil;
import ru.visualsplus.util.WorldRenderUtil;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Bursts glowing star particles from the struck entity on every attack.
 */
public final class HitParticles extends Module {
    private static final int MAX_PARTICLES = 700;
    private static final double MAX_DISTANCE_SQ = 80.0 * 80.0;

    private final List<HitParticle> particles = new ArrayList<>();

    private final ModeSetting shape = addSetting(new ModeSetting(
            "Shape", "Stars", "Snowflakes", "Stars", "Hearts", "Spheres", "Lightning"));
    private final SliderSetting count = addSetting(new SliderSetting("Count", 14f, 4f, 40f, 1f));
    private final SliderSetting size = addSetting(new SliderSetting("Size", 0.15f, 0.05f, 0.40f, 0.01f));
    private final SliderSetting speed = addSetting(new SliderSetting("Speed", 1f, 0.2f, 3f, 0.05f));
    private final ColorSetting color = addSetting(new ColorSetting("Color", ColorUtil.VIOLET));

    public HitParticles() {
        super("HitParticles", "Glowing particles burst on hit with selectable shapes", Category.VISUALS, ColorUtil.VIOLET, true);
    }

    @Override
    protected void onDisable() {
        particles.clear();
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (particles.isEmpty()) {
            return;
        }
        long now = System.nanoTime();
        Iterator<HitParticle> iterator = particles.iterator();
        while (iterator.hasNext()) {
            HitParticle particle = iterator.next();
            if (now - particle.spawnNanos >= particle.lifeNanos) {
                iterator.remove();
            }
        }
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
        if (client.player.squaredDistanceTo(target) > MAX_DISTANCE_SQ) {
            return;
        }

        if (particles.size() > MAX_PARTICLES) {
            particles.subList(0, particles.size() - MAX_PARTICLES / 2).clear();
        }

        ThreadLocalRandom random = ThreadLocalRandom.current();
        long now = System.nanoTime();
        double centerX = target.getX();
        double centerY = target.getY() + target.getHeight() * 0.55;
        double centerZ = target.getZ();
        double spread = Math.max(0.28, target.getWidth() * 0.55);
        int amount = Math.max(1, Math.round(count.getFloat()));
        float baseSize = size.getFloat();
        float speedMultiplier = speed.getFloat();

        for (int i = 0; i < amount; i++) {
            double offsetX = (random.nextDouble() - 0.5) * spread * 2.0;
            double offsetY = (random.nextDouble() - 0.5) * target.getHeight() * 0.55;
            double offsetZ = (random.nextDouble() - 0.5) * spread * 2.0;
            double angle = random.nextDouble() * Math.PI * 2.0;
            double launchSpeed = (0.7 + random.nextDouble() * 1.8) * speedMultiplier;
            double vx = Math.cos(angle) * launchSpeed;
            double vz = Math.sin(angle) * launchSpeed;
            double vy = (0.35 + random.nextDouble() * 1.55) * speedMultiplier;
            float lifeSeconds = 0.45f + random.nextFloat() * 0.55f;
            float particleSize = baseSize * (0.65f + random.nextFloat() * 0.7f);
            particles.add(new HitParticle(
                    centerX + offsetX, centerY + offsetY, centerZ + offsetZ,
                    vx, vy, vz,
                    now, (long) (lifeSeconds * 1_000_000_000L), particleSize,
                    random.nextFloat() * (float) (Math.PI * 2.0),
                    (random.nextFloat() - 0.5f) * 9f
            ));
        }
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        if (particles.isEmpty()) {
            return;
        }
        long now = System.nanoTime();
        boolean anyVisible = false;
        for (HitParticle particle : particles) {
            if (now - particle.spawnNanos < particle.lifeNanos) {
                anyVisible = true;
                break;
            }
        }
        if (!anyVisible) {
            return;
        }

        Vec3d cameraPos = context.camera().getPos();
        Quaternionf rotation = context.camera().getRotation();
        Vector3f right = new Vector3f(1f, 0f, 0f).rotate(rotation);
        Vector3f up = new Vector3f(0f, 1f, 0f).rotate(rotation);
        int rgb = color.getColor();
        String shapeMode = shape.getMode();

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();
            for (HitParticle particle : particles) {
                long ageNanos = now - particle.spawnNanos;
                if (ageNanos < 0L || ageNanos >= particle.lifeNanos) {
                    continue;
                }
                float progress = ageNanos / (float) particle.lifeNanos;
                float ageSeconds = ageNanos / 1_000_000_000f;

                double x = particle.x + particle.vx * ageSeconds;
                double y = particle.y + particle.vy * ageSeconds - 1.65 * ageSeconds * ageSeconds;
                double z = particle.z + particle.vz * ageSeconds;

                float appear = Math.min(1f, progress / 0.10f);
                float fade = (float) Math.pow(1f - progress, 1.4);
                float alpha = appear * fade;
                float scale = particle.size * (0.65f + 0.55f * (float) Math.sin(Math.PI * progress));
                float spin = particle.spin + particle.spinSpeed * ageSeconds;
                float px = (float) (x - cameraPos.x);
                float py = (float) (y - cameraPos.y);
                float pz = (float) (z - cameraPos.z);

                if ("Snowflakes".equals(shapeMode)) {
                    ParticleRenderUtil.drawSnowflake(buffer, matrix, px, py, pz, right, up,
                            scale, spin, rgb, alpha);
                } else if ("Hearts".equals(shapeMode)) {
                    ParticleRenderUtil.drawHeart(buffer, matrix, px, py, pz, right, up,
                            scale, spin, rgb, alpha);
                } else if ("Spheres".equals(shapeMode)) {
                    ParticleRenderUtil.drawSphere(buffer, matrix, px, py, pz, right, up,
                            scale, rgb, alpha);
                } else if ("Lightning".equals(shapeMode)) {
                    ParticleRenderUtil.drawLightning(buffer, matrix, px, py, pz, right, up,
                            scale * 1.15f, spin, rgb, alpha);
                } else {
                    ParticleRenderUtil.drawStar(buffer, matrix, px, py, pz, right, up,
                            scale, spin, rgb, alpha);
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

    private static final class HitParticle {
        final double x;
        final double y;
        final double z;
        final double vx;
        final double vy;
        final double vz;
        final long spawnNanos;
        final long lifeNanos;
        final float size;
        final float spin;
        final float spinSpeed;

        HitParticle(double x, double y, double z, double vx, double vy, double vz,
                    long spawnNanos, long lifeNanos, float size, float spin, float spinSpeed) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.spawnNanos = spawnNanos;
            this.lifeNanos = lifeNanos;
            this.size = size;
            this.spin = spin;
            this.spinSpeed = spinSpeed;
        }
    }
}
