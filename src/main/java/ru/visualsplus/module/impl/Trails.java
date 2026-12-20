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
import ru.visualsplus.module.setting.ToggleSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.WorldRenderUtil;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Glowing ribbon that follows the player while moving or jumping.
 * The ribbon is built from a short history of camera-facing strip segments
 * and fades smoothly towards its oldest point. The head of the ribbon is
 * attached to the player's legs with frame interpolation, so it stays glued
 * to the model between ticks from both first and third person.
 */
public final class Trails extends Module {
    // A 4 second trail sampled every 8 ms needs 500 points, plus a small safety margin.
    private static final int MAX_POINTS = 520;
    private static final long MIN_SAMPLE_INTERVAL_NANOS = 8_000_000L;
    private static final double MIN_STEP_SQ = 0.0016;
    private static final float NEAR_CLIP_DISTANCE_SQ = 0.45f * 0.45f;
    private static final double LEG_HEIGHT_FACTOR = 0.18;

    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.CYAN));
    private final SliderSetting lengthSetting = addSetting(new SliderSetting("Length", 1.5f, 0.4f, 4.0f, 0.1f));
    private final SliderSetting widthSetting = addSetting(new SliderSetting("Width", 0.16f, 0.05f, 0.45f, 0.01f));
    private final ModeSetting gradientSetting = addSetting(new ModeSetting("Gradient", "Fade", "Fade", "Rainbow", "Solid"));
    private final ToggleSetting hideFirstPersonSetting = addSetting(new ToggleSetting("Hide In First Person", true));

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

        // Interpolated feet position, lifted to the legs so the ribbon follows
        // the player's movement smoothly on every frame.
        Vec3d lerped = ClientCompat.getLerpedPos(player, context.tickCounter().getTickDelta(true));
        double px = lerped.x;
        double py = lerped.y + player.getHeight() * LEG_HEIGHT_FACTOR;
        double pz = lerped.z;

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

        if (hideFirstPersonSetting.get() && ClientCompat.isFirstPerson(client)) {
            // Keep sampling the history so the trail is already smooth when
            // switching back to third person, but do not draw it at all.
            return;
        }

        if (points.isEmpty()) {
            return;
        }

        Vec3d camera = context.camera().getPos();
        double time = (now - startNanos) / 1_000_000_000.0;
        float baseWidth = widthSetting.getFloat();
        int baseRgb = colorSetting.getColor();
        String style = gradientSetting.getValue();

        // The current (interpolated) head closes the gap between the last
        // recorded sample and the live player position.
        int renderCount = points.size() + 1;

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();

            for (int i = 0; i < renderCount - 1; i++) {
                TrailPoint older = pointAt(i, px, py, pz, now);
                TrailPoint newer = pointAt(i + 1, px, py, pz, now);

                float ax = (float) (older.x - camera.x);
                float ay = (float) (older.y - camera.y);
                float az = (float) (older.z - camera.z);
                float bx = (float) (newer.x - camera.x);
                float by = (float) (newer.y - camera.y);
                float bz = (float) (newer.z - camera.z);

                // Skip segments that would pass right through the camera.
                if (ax * ax + ay * ay + az * az < NEAR_CLIP_DISTANCE_SQ
                        || bx * bx + by * by + bz * bz < NEAR_CLIP_DISTANCE_SQ) {
                    continue;
                }

                float ageOlder = clamp01((now - older.timeNanos) / (float) lifetimeNanos);
                float ageNewer = clamp01((now - newer.timeNanos) / (float) lifetimeNanos);
                float fadeOlder = (float) Math.pow(1f - ageOlder, 1.35);
                float fadeNewer = (float) Math.pow(1f - ageNewer, 1.35);
                if (fadeNewer <= 0.004f && fadeOlder <= 0.004f) {
                    continue;
                }

                float progressOlder = 1f - ageOlder;
                float progressNewer = 1f - ageNewer;

                int rgbOlder = trailColor(baseRgb, style, progressOlder, time, i / (float) renderCount);
                int rgbNewer = trailColor(baseRgb, style, progressNewer, time, (i + 1) / (float) renderCount);

                float halfOlder = baseWidth * (0.14f + 0.86f * progressOlder) * 0.5f;
                float halfNewer = baseWidth * (0.14f + 0.86f * progressNewer) * 0.5f;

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
        } finally {
            try {
                WorldRenderUtil.endTranslucentTriangles(buffer);
            } finally {
                WorldRenderUtil.popPose(matrices);
            }
        }
    }

    private TrailPoint pointAt(int index, double headX, double headY, double headZ, long now) {
        if (index < points.size()) {
            return points.get(index);
        }
        return new TrailPoint(headX, headY, headZ, now);
    }

    private static int trailColor(int baseRgb, String style, float progress, double time, float along) {
        if ("Rainbow".equals(style)) {
            float hue = (float) (time * 0.22 + along * 1.2 + progress * 0.25);
            return ColorUtil.hsvToRgb(hue, 0.78f, 1f);
        }
        if ("Fade".equals(style)) {
            return ColorUtil.lerpRgb(baseRgb, 0xFFFFFF, 0.08f + progress * 0.58f);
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
