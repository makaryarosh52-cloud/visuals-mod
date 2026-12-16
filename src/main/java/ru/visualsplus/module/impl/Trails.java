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
 * Glowing ribbon that follows the player while moving or jumping.
 * The ribbon is built from a short history of camera-facing strip segments
 * and fades smoothly towards its oldest point.
 */
public final class Trails extends Module {
    private static final int MAX_POINTS = 160;
    private static final long MIN_SAMPLE_INTERVAL_NANOS = 8_000_000L;
    private static final double MIN_STEP_SQ = 0.0016;

    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.CYAN));
    private final NumberSetting lengthSetting = addSetting(new NumberSetting("Length", 1.5f, 0.4f, 3.0f, 0.1f));
    private final NumberSetting widthSetting = addSetting(new NumberSetting("Width", 0.16f, 0.05f, 0.35f, 0.01f));
    private final ModeSetting styleSetting = addSetting(new ModeSetting("Style", "Gradient", "Gradient", "Solid", "Rainbow"));

    private final List<TrailPoint> points = new ArrayList<>();
    private final long startNanos = System.nanoTime();
    private ClientPlayerEntity lastPlayer;
    private ClientWorld lastWorld;
    private long lastSampleNanos;

    public Trails() {
        super("Trails", "Smooth glowing ribbon behind the moving player", Category.VISUALS, ColorUtil.CYAN, false);
    }

    @Override
    protected void onDisable() {
        clear();
    }

    private void clear() {
        points.clear();
        lastPlayer = null;
        lastWorld = null;
        lastSampleNanos = 0L;
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            clear();
            return;
        }
        if (lastPlayer != player || lastWorld != world) {
            points.clear();
            lastPlayer = player;
            lastWorld = world;
            lastSampleNanos = 0L;
        }

        long now = System.nanoTime();
        long lifetimeNanos = Math.max(1L, (long) (lengthSetting.getFloat() * 1_000_000_000L));

        Iterator<TrailPoint> iterator = points.iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().timeNanos > lifetimeNanos) {
                iterator.remove();
            }
        }

        double px = player.getX();
        double py = player.getY() + player.getHeight() * 0.48;
        double pz = player.getZ();

        if (points.isEmpty()) {
            points.add(new TrailPoint(px, py, pz, now));
            lastSampleNanos = now;
        } else {
            TrailPoint last = points.get(points.size() - 1);
            double dx = px - last.x;
            double dy = py - last.y;
            double dz = pz - last.z;
            if (dx * dx + dy * dy + dz * dz > MIN_STEP_SQ
                    && now - lastSampleNanos >= MIN_SAMPLE_INTERVAL_NANOS) {
                points.add(new TrailPoint(px, py, pz, now));
                lastSampleNanos = now;
            }
        }
        while (points.size() > MAX_POINTS) {
            points.remove(0);
        }

        if (points.size() < 2) {
            return;
        }

        Vec3d camera = context.camera().getPos();
        Matrix4f matrix = context.matrixStack().peek().getPositionMatrix();
        double time = (now - startNanos) / 1_000_000_000.0;
        float baseWidth = widthSetting.getFloat();
        int baseRgb = colorSetting.getColor();
        String style = styleSetting.getValue();

        BufferBuilder buffer = WorldRenderUtil.beginTranslucentTriangles();

        for (int i = 0; i < points.size() - 1; i++) {
            TrailPoint older = points.get(i);
            TrailPoint newer = points.get(i + 1);

            float ageOlder = clamp01((now - older.timeNanos) / (float) lifetimeNanos);
            float ageNewer = clamp01((now - newer.timeNanos) / (float) lifetimeNanos);
            float fadeOlder = (float) Math.pow(1f - ageOlder, 1.35);
            float fadeNewer = (float) Math.pow(1f - ageNewer, 1.35);
            if (fadeNewer <= 0.004f && fadeOlder <= 0.004f) {
                continue;
            }

            float progressOlder = 1f - ageOlder;
            float progressNewer = 1f - ageNewer;

            int rgbOlder = trailColor(baseRgb, style, progressOlder, time, i / (float) points.size());
            int rgbNewer = trailColor(baseRgb, style, progressNewer, time, (i + 1) / (float) points.size());

            float halfOlder = baseWidth * (0.14f + 0.86f * progressOlder) * 0.5f;
            float halfNewer = baseWidth * (0.14f + 0.86f * progressNewer) * 0.5f;

            float ax = (float) (older.x - camera.x);
            float ay = (float) (older.y - camera.y);
            float az = (float) (older.z - camera.z);
            float bx = (float) (newer.x - camera.x);
            float by = (float) (newer.y - camera.y);
            float bz = (float) (newer.z - camera.z);

            float tx = bx - ax;
            float ty = by - ay;
            float tz = bz - az;
            float tangentLength = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tangentLength < 1e-5f) {
                continue;
            }
            tx /= tangentLength;
            ty /= tangentLength;
            tz /= tangentLength;

            float mx = (ax + bx) * 0.5f;
            float my = (ay + by) * 0.5f;
            float mz = (az + bz) * 0.5f;
            float viewLength = (float) Math.sqrt(mx * mx + my * my + mz * mz);
            if (viewLength < 1e-5f) {
                mx = 0f;
                my = 0f;
                mz = 1f;
            } else {
                mx /= viewLength;
                my /= viewLength;
                mz /= viewLength;
            }

            // side = tangent x viewDirection
            float sx = ty * mz - tz * my;
            float sy = tz * mx - tx * mz;
            float sz = tx * my - ty * mx;
            float sideLength = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (sideLength < 1e-4f) {
                sx = -tz;
                sy = 0f;
                sz = tx;
                sideLength = (float) Math.sqrt(sx * sx + sz * sz);
                if (sideLength < 1e-4f) {
                    sx = 1f;
                    sy = 0f;
                    sz = 0f;
                    sideLength = 1f;
                }
            }
            sx /= sideLength;
            sy /= sideLength;
            sz /= sideLength;

            // Wide soft glow underneath a brighter core.
            emitQuad(buffer, matrix, ax, ay, az, bx, by, bz, sx, sy, sz,
                    halfOlder * 2.3f, halfNewer * 2.3f, rgbOlder, rgbNewer,
                    fadeOlder * 0.24f, fadeNewer * 0.24f);
            emitQuad(buffer, matrix, ax, ay, az, bx, by, bz, sx, sy, sz,
                    halfOlder, halfNewer, rgbOlder, rgbNewer,
                    fadeOlder * 0.86f, fadeNewer * 0.86f);
        }

        WorldRenderUtil.endTranslucentTriangles(buffer);
    }

    private static int trailColor(int baseRgb, String style, float progress, double time, float along) {
        if ("Rainbow".equals(style)) {
            float hue = (float) (time * 0.22 + along * 1.2 + progress * 0.25);
            return ColorUtil.hsvToRgb(hue, 0.78f, 1f);
        }
        if ("Gradient".equals(style)) {
            return ColorUtil.lerpRgb(baseRgb, 0xFFFFFF, 0.1f + progress * 0.5f);
        }
        return baseRgb;
    }

    private static void emitQuad(BufferBuilder buffer, Matrix4f matrix,
                                 float ax, float ay, float az, float bx, float by, float bz,
                                 float sx, float sy, float sz,
                                 float halfA, float halfB, int rgbA, int rgbB,
                                 float alphaA, float alphaB) {
        float aLeftX = ax - sx * halfA;
        float aLeftY = ay - sy * halfA;
        float aLeftZ = az - sz * halfA;
        float aRightX = ax + sx * halfA;
        float aRightY = ay + sy * halfA;
        float aRightZ = az + sz * halfA;
        float bLeftX = bx - sx * halfB;
        float bLeftY = by - sy * halfB;
        float bLeftZ = bz - sz * halfB;
        float bRightX = bx + sx * halfB;
        float bRightY = by + sy * halfB;
        float bRightZ = bz + sz * halfB;

        WorldRenderUtil.vertex(buffer, matrix, aLeftX, aLeftY, aLeftZ, rgbA, alphaA);
        WorldRenderUtil.vertex(buffer, matrix, bLeftX, bLeftY, bLeftZ, rgbB, alphaB);
        WorldRenderUtil.vertex(buffer, matrix, bRightX, bRightY, bRightZ, rgbB, alphaB);

        WorldRenderUtil.vertex(buffer, matrix, aLeftX, aLeftY, aLeftZ, rgbA, alphaA);
        WorldRenderUtil.vertex(buffer, matrix, bRightX, bRightY, bRightZ, rgbB, alphaB);
        WorldRenderUtil.vertex(buffer, matrix, aRightX, aRightY, aRightZ, rgbA, alphaA);
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private record TrailPoint(double x, double y, double z, long timeNanos) {
    }
}
