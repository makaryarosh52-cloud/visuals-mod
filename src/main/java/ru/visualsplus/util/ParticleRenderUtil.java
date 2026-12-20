package ru.visualsplus.util;

import net.minecraft.client.render.BufferBuilder;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Billboard helpers for the glowing 3D particles used by HitParticles and
 * WorldParticles. Every shape is built from camera-facing triangles.
 */
public final class ParticleRenderUtil {
    private static final float[][] HEART_OUTLINE = {
            {0.00f, -1.15f},
            {-0.42f, -0.62f},
            {-0.88f, -0.16f},
            {-1.10f, 0.38f},
            {-1.00f, 0.82f},
            {-0.62f, 1.05f},
            {-0.20f, 0.92f},
            {0.00f, 0.68f},
            {0.20f, 0.92f},
            {0.62f, 1.05f},
            {1.00f, 0.82f},
            {1.10f, 0.38f},
            {0.88f, -0.16f},
            {0.42f, -0.62f}
    };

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

    /**
     * Soft sakura petal: a small kite/leaf shape with a lighter tip, used by
     * the Sakura mode of WorldParticles.
     */
    public static void drawPetal(BufferBuilder buffer, Matrix4f matrix,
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

        int baseRgb = ColorUtil.lerpRgb(rgb, 0x000000, 0.10f);
        int tipRgb = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.38f);

        // Faint glow behind the petal.
        drawDiamond(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz, size * 1.7f, rgb, alpha * 0.12f);

        float bx = cx - ux * size * 1.15f;
        float by = cy - uy * size * 1.15f;
        float bz = cz - uz * size * 1.15f;
        float tx = cx + ux * size * 1.25f;
        float ty = cy + uy * size * 1.25f;
        float tz = cz + uz * size * 1.25f;
        float lx = cx + vx * size * 0.82f + ux * size * 0.08f;
        float ly = cy + vy * size * 0.82f + uy * size * 0.08f;
        float lz = cz + vz * size * 0.82f + uz * size * 0.08f;
        float rx = cx - vx * size * 0.82f + ux * size * 0.08f;
        float ry = cy - vy * size * 0.82f + uy * size * 0.08f;
        float rz = cz - vz * size * 0.82f + uz * size * 0.08f;

        WorldRenderUtil.vertex(buffer, matrix, bx, by, bz, baseRgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, lx, ly, lz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, tx, ty, tz, tipRgb, alpha);

        WorldRenderUtil.vertex(buffer, matrix, bx, by, bz, baseRgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, tx, ty, tz, tipRgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, rx, ry, rz, rgb, alpha);
    }

    /**
     * Soft glowing heart with a brighter highlight lobe.
     */
    public static void drawHeart(BufferBuilder buffer, Matrix4f matrix,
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
        drawHeartShape(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz,
                0f, 0f, size * 1.55f, rgb, rgb, alpha * 0.16f);
        drawHeartShape(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz,
                0f, 0f, size * 1.18f, ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.18f), rgb, alpha * 0.92f);
        // Bright inner highlight, shifted towards the upper-left lobe.
        int highlight = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.68f);
        drawHeartShape(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz,
                -0.12f, 0.18f, size * 0.52f, 0xFFFFFF, highlight, alpha * 0.72f);
    }

    private static void drawHeartShape(BufferBuilder buffer, Matrix4f matrix,
                                       float cx, float cy, float cz,
                                       float ux, float uy, float uz,
                                       float vx, float vy, float vz,
                                       float offsetX, float offsetY, float size,
                                       int centerRgb, int edgeRgb, float alpha) {
        float ox = cx + (ux * offsetX + vx * offsetY) * size;
        float oy = cy + (uy * offsetX + vy * offsetY) * size;
        float oz = cz + (uz * offsetX + vz * offsetY) * size;
        // Fan centre sits slightly above the middle so both lobes and the tip
        // are visible from it.
        float px = ox + vx * 0.06f * size;
        float py = oy + vy * 0.06f * size;
        float pz = oz + vz * 0.06f * size;

        int count = HEART_OUTLINE.length;
        for (int i = 0; i < count; i++) {
            float[] a = HEART_OUTLINE[i];
            float[] b = HEART_OUTLINE[(i + 1) % count];
            float ax = ox + (ux * a[0] + vx * a[1]) * size;
            float ay = oy + (uy * a[0] + vy * a[1]) * size;
            float az = oz + (uz * a[0] + vz * a[1]) * size;
            float bx = ox + (ux * b[0] + vx * b[1]) * size;
            float by = oy + (uy * b[0] + vy * b[1]) * size;
            float bz = oz + (uz * b[0] + vz * b[1]) * size;

            WorldRenderUtil.vertex(buffer, matrix, px, py, pz, centerRgb, alpha);
            WorldRenderUtil.vertex(buffer, matrix, ax, ay, az, edgeRgb, alpha);
            WorldRenderUtil.vertex(buffer, matrix, bx, by, bz, edgeRgb, alpha);
        }
    }

    /**
     * Shaded 3D-looking orb built from radial gradient discs.
     */
    public static void drawSphere(BufferBuilder buffer, Matrix4f matrix,
                                  float cx, float cy, float cz,
                                  Vector3f right, Vector3f up,
                                  float size, int rgb, float alpha) {
        int bright = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.55f);
        // Halo.
        drawRadialDisc(buffer, matrix, cx, cy, cz,
                right.x, right.y, right.z, up.x, up.y, up.z,
                size * 1.85f, rgb, alpha * 0.20f, rgb, 0f, 18);
        // Main body, bright in the centre and coloured at the rim.
        drawRadialDisc(buffer, matrix, cx, cy, cz,
                right.x, right.y, right.z, up.x, up.y, up.z,
                size, bright, alpha * 0.92f, rgb, alpha * 0.34f, 22);
        // Specular highlight.
        float hx = cx - right.x * size * 0.28f + up.x * size * 0.30f;
        float hy = cy - right.y * size * 0.28f + up.y * size * 0.30f;
        float hz = cz - right.z * size * 0.28f + up.z * size * 0.30f;
        drawRadialDisc(buffer, matrix, hx, hy, hz,
                right.x, right.y, right.z, up.x, up.y, up.z,
                size * 0.38f, 0xFFFFFF, alpha * 0.85f, 0xFFFFFF, 0f, 14);
    }

    private static void drawRadialDisc(BufferBuilder buffer, Matrix4f matrix,
                                       float cx, float cy, float cz,
                                       float ux, float uy, float uz,
                                       float vx, float vy, float vz,
                                       float radius, int centerRgb, float centerAlpha,
                                       int edgeRgb, float edgeAlpha, int segments) {
        int count = Math.max(6, segments);
        for (int i = 0; i < count; i++) {
            float a0 = (float) (Math.PI * 2.0 * i / count);
            float a1 = (float) (Math.PI * 2.0 * (i + 1) / count);
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);

            float x0 = cx + (ux * c0 + vx * s0) * radius;
            float y0 = cy + (uy * c0 + vy * s0) * radius;
            float z0 = cz + (uz * c0 + vz * s0) * radius;
            float x1 = cx + (ux * c1 + vx * s1) * radius;
            float y1 = cy + (uy * c1 + vy * s1) * radius;
            float z1 = cz + (uz * c1 + vz * s1) * radius;

            WorldRenderUtil.vertex(buffer, matrix, cx, cy, cz, centerRgb, centerAlpha);
            WorldRenderUtil.vertex(buffer, matrix, x0, y0, z0, edgeRgb, edgeAlpha);
            WorldRenderUtil.vertex(buffer, matrix, x1, y1, z1, edgeRgb, edgeAlpha);
        }
    }

    /**
     * Jagged lightning bolt with a bright core, coloured glow and a side fork.
     */
    public static void drawLightning(BufferBuilder buffer, Matrix4f matrix,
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

        int steps = 6;
        float halfHeight = size * 1.65f;
        float halfWidth = size * 0.62f;
        float[] xs = new float[steps + 1];
        float[] ys = new float[steps + 1];
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            ys[i] = (t * 2f - 1f) * halfHeight;
            if (i == 0 || i == steps) {
                xs[i] = 0f;
            } else {
                float sign = (i & 1) == 0 ? 1f : -1f;
                float jitter = 0.55f + 0.25f * (float) Math.sin(rotation * 1.7f + i * 2.3f);
                xs[i] = sign * jitter * halfWidth;
            }
        }

        int coreRgb = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.62f);
        int glowRgb = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.12f);

        // Soft glow pass.
        for (int i = 0; i < steps; i++) {
            drawBillboardSegment(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz,
                    xs[i], ys[i], xs[i + 1], ys[i + 1], size * 0.36f, glowRgb, alpha * 0.24f);
        }
        // Bright core.
        for (int i = 0; i < steps; i++) {
            drawBillboardSegment(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz,
                    xs[i], ys[i], xs[i + 1], ys[i + 1], size * 0.16f, coreRgb, alpha);
        }
        // Small branch splitting off the second joint.
        int branch = 2;
        float bx = xs[branch];
        float by = ys[branch];
        float ex = bx + (0.85f + 0.22f * (float) Math.cos(rotation * 0.9f)) * halfWidth * 1.25f;
        float ey = by + 0.45f * halfHeight;
        drawBillboardSegment(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz,
                bx, by, ex, ey, size * 0.24f, glowRgb, alpha * 0.20f);
        drawBillboardSegment(buffer, matrix, cx, cy, cz, ux, uy, uz, vx, vy, vz,
                bx, by, ex, ey, size * 0.11f, coreRgb, alpha * 0.85f);
    }

    private static void drawBillboardSegment(BufferBuilder buffer, Matrix4f matrix,
                                             float cx, float cy, float cz,
                                             float ux, float uy, float uz,
                                             float vx, float vy, float vz,
                                             float x0, float y0, float x1, float y1,
                                             float width, int rgb, float alpha) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1.0e-5f) {
            return;
        }
        float nx = -dy / len * width * 0.5f;
        float ny = dx / len * width * 0.5f;

        float ax = x0 + nx;
        float ay = y0 + ny;
        float bx = x0 - nx;
        float by = y0 - ny;
        float ex = x1 + nx;
        float ey = y1 + ny;
        float fx = x1 - nx;
        float fy = y1 - ny;

        float pax = cx + ux * ax + vx * ay;
        float pay = cy + uy * ax + vy * ay;
        float paz = cz + uz * ax + vz * ay;
        float pbx = cx + ux * bx + vx * by;
        float pby = cy + uy * bx + vy * by;
        float pbz = cz + uz * bx + vz * by;
        float pex = cx + ux * ex + vx * ey;
        float pey = cy + uy * ex + vy * ey;
        float pez = cz + uz * ex + vz * ey;
        float pfx = cx + ux * fx + vx * fy;
        float pfy = cy + uy * fx + vy * fy;
        float pfz = cz + uz * fx + vz * fy;

        WorldRenderUtil.vertex(buffer, matrix, pax, pay, paz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, pbx, pby, pbz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, pex, pey, pez, rgb, alpha);

        WorldRenderUtil.vertex(buffer, matrix, pax, pay, paz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, pex, pey, pez, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, pfx, pfy, pfz, rgb, alpha);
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
