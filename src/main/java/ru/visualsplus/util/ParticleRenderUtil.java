package ru.visualsplus.util;

import net.minecraft.client.render.BufferBuilder;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Billboard helpers for the glowing 3D particles used by HitParticles and
 * WorldParticles. Every shape is built from camera-facing triangles.
 */
public final class ParticleRenderUtil {
    private ParticleRenderUtil() {
    }

    /**
     * Four-point glowing star with a soft halo behind it.
     */
    public static void drawStar(BufferBuilder buffer, Matrix4f matrix,
                                float cx, float cy, float cz,
                                Vector3f right, Vector3f up,
                                float size, float rotation, int rgb, float alpha) {
        float cos = (float) Math.cos(rotation);
        float sin = (float) Math.sin(rotation);
        float ux = right.x * cos + up.x * sin;
        float uy = right.y * cos + up.y * sin;
        float uz = right.z * cos + up.z * sin;
        float vx = -right.x * sin + up.x * cos;
        float vy = -right.y * sin + up.y * cos;
        float vz = -right.z * sin + up.z * cos;

        // Soft outer glow.
        drawDiamond(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz, size * 1.9f, rgb, alpha * 0.14f);
        drawDiamond(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz, size * 0.95f, rgb, alpha * 0.30f);

        int coreRgb = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.55f);
        float mainLength = size * 1.75f;
        float mainWidth = size * 0.26f;

        // Four main spikes.
        drawSpike(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz, mainLength, mainWidth, coreRgb, alpha);
        drawSpike(buffer, matrix, cx, cy, cz, -ux, -uy, -uz, vx, vy, vz, mainLength, mainWidth, coreRgb, alpha);
        drawSpike(buffer, matrix, cx, cy, cz, vx, vy, vz, ux, uy, uz, mainLength, mainWidth, coreRgb, alpha);
        drawSpike(buffer, matrix, cx, cy, cz, -vx, -vy, -vz, ux, uy, uz, mainLength, mainWidth, coreRgb, alpha);

        // Four shorter diagonal spikes between the main ones.
        float dx = (ux + vx) * 0.70710678f;
        float dy = (uy + vy) * 0.70710678f;
        float dz = (uz + vz) * 0.70710678f;
        float px = (ux - vx) * 0.70710678f;
        float py = (uy - vy) * 0.70710678f;
        float pz = (uz - vz) * 0.70710678f;
        float diagLength = mainLength * 0.58f;
        float diagWidth = mainWidth * 0.72f;
        int diagRgb = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.25f);
        drawSpike(buffer, matrix, cx, cy, cz, dx, dy, dz, px, py, pz, diagLength, diagWidth, diagRgb, alpha * 0.85f);
        drawSpike(buffer, matrix, cx, cy, cz, -dx, -dy, -dz, px, py, pz, diagLength, diagWidth, diagRgb, alpha * 0.85f);
        drawSpike(buffer, matrix, cx, cy, cz, px, py, pz, dx, dy, dz, diagLength, diagWidth, diagRgb, alpha * 0.85f);
        drawSpike(buffer, matrix, cx, cy, cz, -px, -py, -pz, dx, dy, dz, diagLength, diagWidth, diagRgb, alpha * 0.85f);

        // Bright core.
        drawDiamond(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz, size * 0.34f, 0xFFFFFF, alpha * 0.9f);
    }

    /**
     * Six-armed glowing snowflake.
     */
    public static void drawSnowflake(BufferBuilder buffer, Matrix4f matrix,
                                     float cx, float cy, float cz,
                                     Vector3f right, Vector3f up,
                                     float size, float rotation, int rgb, float alpha) {
        drawDiamond(buffer, matrix, cx, cy, cz, right.x, right.y, right.z, up.x, up.y, up.z,
                size * 1.25f, rgb, alpha * 0.12f);
        int coreRgb = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.45f);
        float armLength = size * 1.35f;
        float armWidth = size * 0.16f;
        for (int i = 0; i < 6; i++) {
            float angle = rotation + (float) (Math.PI * 2.0 * i / 6.0);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            float ax = right.x * cos + up.x * sin;
            float ay = right.y * cos + up.y * sin;
            float az = right.z * cos + up.z * sin;
            float bx = -right.x * sin + up.x * cos;
            float by = -right.y * sin + up.y * cos;
            float bz = -right.z * sin + up.z * cos;
            drawSpike(buffer, matrix, cx, cy, cz, ax, ay, az, bx, by, bz, armLength, armWidth, coreRgb, alpha);
            // Tiny side branches make the arm read as a snowflake instead of a star.
            float branchOffset = armLength * 0.58f;
            float branchLength = armLength * 0.32f;
            float fx = ax * 0.5f + bx * 0.8660254f;
            float fy = ay * 0.5f + by * 0.8660254f;
            float fz = az * 0.5f + bz * 0.8660254f;
            float gx = ax * 0.5f - bx * 0.8660254f;
            float gy = ay * 0.5f - by * 0.8660254f;
            float gz = az * 0.5f - bz * 0.8660254f;
            spikeAt(buffer, matrix, cx, cy, cz, ax, ay, az, branchOffset,
                    fx, fy, fz, gx, gy, gz, branchLength, armWidth * 0.7f, coreRgb, alpha * 0.85f);
            spikeAt(buffer, matrix, cx, cy, cz, ax, ay, az, branchOffset,
                    gx, gy, gz, fx, fy, fz, branchLength, armWidth * 0.7f, coreRgb, alpha * 0.85f);
        }
        drawDiamond(buffer, matrix, cx, cy, cz, right.x, right.y, right.z, up.x, up.y, up.z,
                size * 0.30f, 0xFFFFFF, alpha * 0.9f);
    }

    /**
     * Soft pulsing orb used for fireflies.
     */
    public static void drawGlow(BufferBuilder buffer, Matrix4f matrix,
                                float cx, float cy, float cz,
                                Vector3f right, Vector3f up,
                                float size, int rgb, float alpha) {
        drawDiamond(buffer, matrix, cx, cy, cz, right.x, right.y, right.z, up.x, up.y, up.z,
                size * 2.4f, rgb, alpha * 0.10f);
        drawDiamond(buffer, matrix, cx, cy, cz, right.x, right.y, right.z, up.x, up.y, up.z,
                size * 1.35f, rgb, alpha * 0.25f);
        drawDiamond(buffer, matrix, cx, cy, cz, right.x, right.y, right.z, up.x, up.y, up.z,
                size * 0.65f, ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.35f), alpha * 0.85f);
    }

    private static void drawDiamond(BufferBuilder buffer, Matrix4f matrix,
                                    float cx, float cy, float cz,
                                    float ux, float uy, float uz,
                                    float vx, float vy, float vz,
                                    float radius, int rgb, float alpha) {
        float px = cx + ux * radius;
        float py = cy + uy * radius;
        float pz = cz + uz * radius;
        float qx = cx - ux * radius;
        float qy = cy - uy * radius;
        float qz = cz - uz * radius;
        float rx = cx + vx * radius;
        float ry = cy + vy * radius;
        float rz = cz + vz * radius;
        float sx = cx - vx * radius;
        float sy = cy - vy * radius;
        float sz = cz - vz * radius;

        WorldRenderUtil.vertex(buffer, matrix, px, py, pz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, rx, ry, rz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, qx, qy, qz, rgb, alpha);

        WorldRenderUtil.vertex(buffer, matrix, px, py, pz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, qx, qy, qz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, sx, sy, sz, rgb, alpha);
    }

    private static void drawSpike(BufferBuilder buffer, Matrix4f matrix,
                                  float cx, float cy, float cz,
                                  float ax, float ay, float az,
                                  float bx, float by, float bz,
                                  float length, float width, int rgb, float alpha) {
        float tipX = cx + ax * length;
        float tipY = cy + ay * length;
        float tipZ = cz + az * length;
        float base1X = cx + bx * width;
        float base1Y = cy + by * width;
        float base1Z = cz + bz * width;
        float base2X = cx - bx * width;
        float base2Y = cy - by * width;
        float base2Z = cz - bz * width;

        WorldRenderUtil.vertex(buffer, matrix, tipX, tipY, tipZ, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, base1X, base1Y, base1Z, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, base2X, base2Y, base2Z, rgb, alpha);
    }

    private static void spikeAt(BufferBuilder buffer, Matrix4f matrix,
                                float cx, float cy, float cz,
                                float ax, float ay, float az, float offset,
                                float dx, float dy, float dz,
                                float ex, float ey, float ez,
                                float length, float width, int rgb, float alpha) {
        float sx = cx + ax * offset;
        float sy = cy + ay * offset;
        float sz = cz + az * offset;
        drawSpike(buffer, matrix, sx, sy, sz, dx, dy, dz, ax, ay, az, length, width, rgb, alpha);
        drawSpike(buffer, matrix, sx, sy, sz, ex, ey, ez, ax, ay, az, length, width, rgb, alpha);
    }
}
