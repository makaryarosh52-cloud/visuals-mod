package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.module.setting.ToggleSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.ParticleRenderUtil;
import ru.visualsplus.util.WorldRenderUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Simulates Minecraft's projectile physics tick by tick before the throw, so
 * the predicted trajectory and impact point are accurate for ender pearls,
 * arrows (bow / crossbow), snowballs, eggs, experience bottles, splash and
 * lingering potions and tridents. The held projectile is detected from the
 * main hand or offhand; bows only predict while being drawn, scaled by the
 * actual charge level.
 */
public final class Prediction extends Module {
    private final ModeSetting style = addSetting(new ModeSetting("Style", "Dots", "Dots", "Line"));
    private final ColorSetting color = addSetting(new ColorSetting("Color", ColorUtil.GREEN));
    private final SliderSetting thickness = addSetting(new SliderSetting("Thickness", 0.025f, 0.01f, 0.06f, 0.005f));
    private final SliderSetting opacity = addSetting(new SliderSetting("Opacity", 0.9f, 0.2f, 1f, 0.05f));
    private final SliderSetting maxTicks = addSetting(new SliderSetting("Max Ticks", 100f, 40f, 200f, 5f));
    private final ToggleSetting impactMarker = addSetting(new ToggleSetting("Impact Marker", true));

    private final long startNanos = System.nanoTime();

    public Prediction() {
        super("Prediction", "Accurate projectile trajectory and impact point", Category.UTILITIES, ColorUtil.GREEN, true);
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }

        Projectile projectile = resolveProjectile(player);
        if (projectile == null) {
            return;
        }

        int ticks = Math.max(1, Math.round(maxTicks.getFloat()));
        Trajectory trajectory = simulate(client, player, projectile, ticks);
        if (trajectory.points.size() < 2) {
            return;
        }

        Vec3d camera = context.camera().getPos();
        Quaternionf rotation = context.camera().getRotation();
        Vector3f right = new Vector3f(1f, 0f, 0f).rotate(rotation);
        Vector3f up = new Vector3f(0f, 1f, 0f).rotate(rotation);
        int rgb = color.getColor();
        float baseAlpha = opacity.getFloat() * color.getAlphaProgress();
        float width = thickness.getFloat();
        boolean dots = style.is("Dots");
        double time = (System.nanoTime() - startNanos) / 1_000_000_000.0;

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();

            int count = trajectory.points.size();
            if (dots) {
                int step = count > 48 ? 2 : 1;
                int dotIndex = 0;
                for (int i = 0; i < count; i += step, dotIndex++) {
                    Vec3d point = trajectory.points.get(i);
                    float progress = count <= 1 ? 0f : i / (float) (count - 1);
                    float alpha = baseAlpha * (0.42f + 0.58f * (1f - progress));
                    float dotSize = width * (1.9f + 0.5f * (1f - progress));
                    ParticleRenderUtil.drawSphere(buffer, matrix,
                            (float) (point.x - camera.x),
                            (float) (point.y - camera.y),
                            (float) (point.z - camera.z),
                            right, up, dotSize, rgb, alpha * 0.9f);
                }
            } else {
                for (int i = 0; i < count - 1; i++) {
                    Vec3d a = trajectory.points.get(i);
                    Vec3d b = trajectory.points.get(i + 1);
                    float progress = i / (float) (count - 1);
                    float alpha = baseAlpha * (0.4f + 0.6f * (1f - progress));
                    WorldRenderUtil.glowSegment(buffer, matrix,
                            (float) (a.x - camera.x), (float) (a.y - camera.y), (float) (a.z - camera.z),
                            (float) (b.x - camera.x), (float) (b.y - camera.y), (float) (b.z - camera.z),
                            width, rgb, alpha);
                }
            }

            if (impactMarker.get() && trajectory.impact != null) {
                Vec3d hit = trajectory.impact;
                float cx = (float) (hit.x - camera.x);
                float cy = (float) (hit.y - camera.y);
                float cz = (float) (hit.z - camera.z);
                float pulse = 0.5f + 0.5f * (float) Math.sin(time * 5.5);
                float markerSize = 0.11f + 0.03f * pulse;
                int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.45f);
                ParticleRenderUtil.drawSphere(buffer, matrix, cx, cy, cz, right, up,
                        markerSize, rgb, baseAlpha * (0.85f + 0.15f * pulse));
                float ringRadius = 0.20f + 0.06f * pulse;
                WorldRenderUtil.ring3D(buffer, matrix, cx, cy, cz, ringRadius, 0.03f,
                        WorldRenderUtil.PLANE_XZ, bright, baseAlpha * 0.9f, 40);
                WorldRenderUtil.ring3D(buffer, matrix, cx, cy, cz, ringRadius, 0.03f,
                        WorldRenderUtil.PLANE_XY, rgb, baseAlpha * 0.65f, 40);
                WorldRenderUtil.ring3D(buffer, matrix, cx, cy, cz, ringRadius, 0.03f,
                        WorldRenderUtil.PLANE_YZ, rgb, baseAlpha * 0.65f, 40);
            }
        } finally {
            WorldRenderUtil.endTranslucentTriangles(buffer);
            WorldRenderUtil.popPose(matrices);
        }
    }

    private static Projectile resolveProjectile(ClientPlayerEntity player) {
        ItemStack main = player.getMainHandStack();
        Projectile projectile = projectileFor(player, main);
        if (projectile != null) {
            return projectile;
        }
        return projectileFor(player, player.getOffHandStack());
    }

    private static Projectile projectileFor(ClientPlayerEntity player, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.isOf(Items.BOW)) {
            if (!player.isUsingItem()) {
                return null;
            }
            float pull = MathHelper.clamp(player.getItemUseTime() / 20f, 0f, 1f);
            pull = (pull * pull + pull * 2f) / 3f;
            if (pull <= 0.05f) {
                return null;
            }
            return new Projectile(pull * 3.0f, 0.05f, 0.99f, 0f);
        }
        if (stack.isOf(Items.CROSSBOW)) {
            return new Projectile(3.15f, 0.05f, 0.99f, 0f);
        }
        if (stack.isOf(Items.ENDER_PEARL) || stack.isOf(Items.SNOWBALL) || stack.isOf(Items.EGG)) {
            return new Projectile(1.5f, 0.03f, 0.99f, 0f);
        }
        if (stack.isOf(Items.EXPERIENCE_BOTTLE)) {
            // Experience bottles are thrown at player pitch - 20 degrees, speed 0.7.
            return new Projectile(0.7f, 0.07f, 0.99f, -20f);
        }
        if (stack.isOf(Items.SPLASH_POTION) || stack.isOf(Items.LINGERING_POTION)) {
            // Potions are thrown at player pitch - 20 degrees, speed 0.5.
            return new Projectile(0.5f, 0.05f, 0.99f, -20f);
        }
        if (stack.isOf(Items.TRIDENT)) {
            return new Projectile(2.5f, 0.05f, 0.99f, 0f);
        }
        return null;
    }

    private static Trajectory simulate(MinecraftClient client, ClientPlayerEntity player,
                                       Projectile projectile, int maxTicks) {
        Vec3d eye = player.getEyePos();
        Vec3d pos = new Vec3d(eye.x, eye.y - 0.1, eye.z);
        Vec3d look = player.getRotationVector(player.getPitch() + projectile.pitchOffset, player.getYaw());
        Vec3d velocity = look.multiply(projectile.speed);

        // Vanilla's setVelocity(shooter, ...) adds the shooter's motion.
        Vec3d playerVelocity = player.getVelocity();
        velocity = velocity.add(playerVelocity.x,
                player.isOnGround() ? 0.0 : playerVelocity.y,
                playerVelocity.z);

        List<Vec3d> points = new ArrayList<>();
        points.add(pos);
        Vec3d impact = null;

        for (int tick = 0; tick < maxTicks; tick++) {
            Vec3d next = pos.add(velocity);

            BlockHitResult blockHit = client.world.raycast(new RaycastContext(pos, next,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
            double blockDistSq = blockHit.getType() != HitResult.Type.MISS
                    ? pos.squaredDistanceTo(blockHit.getPos())
                    : Double.MAX_VALUE;

            Vec3d entityImpact = null;
            double entityDistSq = Double.MAX_VALUE;
            Box searchBox = new Box(pos, next).expand(0.35);
            for (Entity entity : client.world.getOtherEntities(player, searchBox)) {
                if (entity == player || !(entity instanceof LivingEntity living)
                        || !living.isAlive() || living.isSpectator()) {
                    continue;
                }
                Vec3d hit = rayBoxHit(pos, next, living.getBoundingBox().expand(0.12));
                if (hit != null) {
                    double distSq = pos.squaredDistanceTo(hit);
                    if (distSq < entityDistSq) {
                        entityDistSq = distSq;
                        entityImpact = hit;
                    }
                }
            }

            if (entityImpact != null && entityDistSq <= blockDistSq) {
                impact = entityImpact;
                points.add(impact);
                break;
            }
            if (blockHit.getType() != HitResult.Type.MISS) {
                impact = blockHit.getPos();
                points.add(impact);
                break;
            }

            pos = next;
            points.add(pos);

            // Projectile drag and gravity are applied after moving, exactly as
            // in ProjectileEntity.tick.
            velocity = velocity.multiply(projectile.drag);
            velocity = velocity.subtract(0.0, projectile.gravity, 0.0);

            if (pos.y < client.world.getBottomY() - 32) {
                break;
            }
        }
        return new Trajectory(points, impact);
    }

    /**
     * Slab ray/box intersection returning the first hit point, or {@code null}
     * when the segment misses the box.
     */
    private static Vec3d rayBoxHit(Vec3d start, Vec3d end, Box box) {
        Vec3d dir = end.subtract(start);
        double tMin = 0.0;
        double tMax = 1.0;

        if (Math.abs(dir.x) < 1.0e-7) {
            if (start.x < box.minX || start.x > box.maxX) {
                return null;
            }
        } else {
            double inv = 1.0 / dir.x;
            double t1 = (box.minX - start.x) * inv;
            double t2 = (box.maxX - start.x) * inv;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return null;
            }
        }

        if (Math.abs(dir.y) < 1.0e-7) {
            if (start.y < box.minY || start.y > box.maxY) {
                return null;
            }
        } else {
            double inv = 1.0 / dir.y;
            double t1 = (box.minY - start.y) * inv;
            double t2 = (box.maxY - start.y) * inv;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return null;
            }
        }

        if (Math.abs(dir.z) < 1.0e-7) {
            if (start.z < box.minZ || start.z > box.maxZ) {
                return null;
            }
        } else {
            double inv = 1.0 / dir.z;
            double t1 = (box.minZ - start.z) * inv;
            double t2 = (box.maxZ - start.z) * inv;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return null;
            }
        }

        return start.add(dir.multiply(tMin));
    }

    private static final class Projectile {
        final float speed;
        final double gravity;
        final double drag;
        final float pitchOffset;

        Projectile(float speed, double gravity, double drag, float pitchOffset) {
            this.speed = speed;
            this.gravity = gravity;
            this.drag = drag;
            this.pitchOffset = pitchOffset;
        }
    }

    private static final class Trajectory {
        final List<Vec3d> points;
        final Vec3d impact;

        Trajectory(List<Vec3d> points, Vec3d impact) {
            this.points = points;
            this.impact = impact;
        }
    }
}
