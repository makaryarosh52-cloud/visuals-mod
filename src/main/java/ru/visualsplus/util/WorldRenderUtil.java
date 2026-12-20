package ru.visualsplus.util;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;

/**
 * Sets up a small translucent triangle batch for world-space effects and
 * restores the vanilla render state afterwards.
 * <p>
 * All effects use alpha blending, keep depth testing on (so terrain correctly
 * occludes them) and disable depth writes / face culling while drawing. The
 * pipeline state is always restored to the canonical vanilla world-render
 * state in a {@code finally} block, so world lighting, sky, HUD and later
 * render layers are never polluted by our draws.
 * <p>
 * All coordinates passed to {@link #vertex} must already be camera-relative.
 */
public final class WorldRenderUtil {
    public static final int PLANE_XZ = 0;
    public static final int PLANE_XY = 1;
    public static final int PLANE_YZ = 2;

    private static final float TAU = (float) (Math.PI * 2.0);

    private WorldRenderUtil() {
    }

    public static BufferBuilder beginTranslucentTriangles() {
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        return Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
    }

    /**
     * Draws the accumulated batch and restores the render state. Passing a
     * {@code null} buffer only restores the state, which makes it safe to call
     * from a {@code finally} block even when vertex emission failed early.
     */
    public static void endTranslucentTriangles(BufferBuilder buffer) {
        try {
            if (buffer != null) {
                BufferRenderer.drawWithGlobalProgram(buffer.end());
            }
        } catch (IllegalStateException ignored) {
        } finally {
            restoreVanillaState();
        }
    }

    /**
     * Restores the exact state vanilla world rendering expects after our
     * custom layer: blending off with the default blend function, depth test
     * on, depth writes on and face culling on.
     */
    public static void restoreVanillaState() {
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    /**
     * Saves the world PoseStack before an effect renders. Uses the vanilla
     * {@code push()}/{@code pop()} pair; the stack is also never mutated by
     * our modules, so the camera matrix stays untouched.
     */
    public static void pushPose(MatrixStack matrices) {
        if (matrices != null) {
            matrices.push();
        }
    }

    /**
     * Restores the world PoseStack after an effect finishes.
     */
    public static void popPose(MatrixStack matrices) {
        if (matrices != null) {
            matrices.pop();
        }
    }

    public static void vertex(BufferBuilder buffer, Matrix4f matrix, float x, float y, float z, int rgb, float alpha) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int a = Math.round(ColorUtil.clamp01(alpha) * 255f);
        buffer.vertex(matrix, x, y, z).color(r, g, b, a);
    }

    private static void quad(BufferBuilder buffer, Matrix4f matrix,
                             float ax, float ay, float az,
                             float bx, float by, float bz,
                             float cx, float cy, float cz,
                             float dx, float dy, float dz,
                             int rgb, float alpha) {
        vertex(buffer, matrix, ax, ay, az, rgb, alpha);
        vertex(buffer, matrix, bx, by, bz, rgb, alpha);
        vertex(buffer, matrix, cx, cy, cz, rgb, alpha);

        vertex(buffer, matrix, ax, ay, az, rgb, alpha);
        vertex(buffer, matrix, cx, cy, cz, rgb, alpha);
        vertex(buffer, matrix, dx, dy, dz, rgb, alpha);
    }

    /**
     * Emits a camera-facing ribbon with a soft halo along a single world-space
     * segment. Coordinates must be camera-relative.
     */
    public static void glowSegment(BufferBuilder buffer, Matrix4f matrix,
                                   float ax, float ay, float az,
                                   float bx, float by, float bz,
                                   float width, int rgb, float alpha) {
        emitSegment(buffer, matrix, ax, ay, az, bx, by, bz,
                width * 2.8f, rgb, alpha * 0.22f);
        emitSegment(buffer, matrix, ax, ay, az, bx, by, bz,
                width, rgb, alpha);
    }

    private static void emitSegment(BufferBuilder buffer, Matrix4f matrix,
                                    float ax, float ay, float az,
                                    float bx, float by, float bz,
                                    float width, int rgb, float alpha) {
        float dx = bx - ax;
        float dy = by - ay;
        float dz = bz - az;
        float mx = (ax + bx) * 0.5f;
        float my = (ay + by) * 0.5f;
        float mz = (az + bz) * 0.5f;

        // side = normalize(cross(direction, midpoint)); the camera sits at the
        // origin of camera-relative space, so midpoint points towards the line.
        float sx = dy * mz - dz * my;
        float sy = dz * mx - dx * mz;
        float sz = dx * my - dy * mx;
        float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1.0e-5f) {
            sx = 1f;
            sy = 0f;
            sz = 0f;
            len = 1f;
        }
        sx /= len;
        sy /= len;
        sz /= len;

        float hx = sx * width * 0.5f;
        float hy = sy * width * 0.5f;
        float hz = sz * width * 0.5f;

        quad(buffer, matrix,
                ax - hx, ay - hy, az - hz,
                ax + hx, ay + hy, az + hz,
                bx + hx, by + hy, bz + hz,
                bx - hx, by - hy, bz - hz,
                rgb, alpha);
    }

    /**
     * Outlines an axis-aligned world-space box with glowing edges.
     */
    public static void boxEdges(BufferBuilder buffer, Matrix4f matrix,
                                float x0, float y0, float z0,
                                float x1, float y1, float z1,
                                int rgb, float alpha, float width) {
        // Bottom rectangle.
        glowSegment(buffer, matrix, x0, y0, z0, x1, y0, z0, width, rgb, alpha);
        glowSegment(buffer, matrix, x1, y0, z0, x1, y0, z1, width, rgb, alpha);
        glowSegment(buffer, matrix, x1, y0, z1, x0, y0, z1, width, rgb, alpha);
        glowSegment(buffer, matrix, x0, y0, z1, x0, y0, z0, width, rgb, alpha);
        // Top rectangle.
        glowSegment(buffer, matrix, x0, y1, z0, x1, y1, z0, width, rgb, alpha);
        glowSegment(buffer, matrix, x1, y1, z0, x1, y1, z1, width, rgb, alpha);
        glowSegment(buffer, matrix, x1, y1, z1, x0, y1, z1, width, rgb, alpha);
        glowSegment(buffer, matrix, x0, y1, z1, x0, y1, z0, width, rgb, alpha);
        // Vertical pillars.
        glowSegment(buffer, matrix, x0, y0, z0, x0, y1, z0, width, rgb, alpha);
        glowSegment(buffer, matrix, x1, y0, z0, x1, y1, z0, width, rgb, alpha);
        glowSegment(buffer, matrix, x1, y0, z1, x1, y1, z1, width, rgb, alpha);
        glowSegment(buffer, matrix, x0, y0, z1, x0, y1, z1, width, rgb, alpha);
    }

    /**
     * Fills an axis-aligned world-space box with translucent colour.
     */
    public static void boxFill(BufferBuilder buffer, Matrix4f matrix,
                               float x0, float y0, float z0,
                               float x1, float y1, float z1,
                               int rgb, float alpha) {
        // Bottom (y0).
        quad(buffer, matrix, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, rgb, alpha);
        // Top (y1).
        quad(buffer, matrix, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, rgb, alpha);
        // Front (z1).
        quad(buffer, matrix, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, rgb, alpha);
        // Back (z0).
        quad(buffer, matrix, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, rgb, alpha);
        // Left (x0).
        quad(buffer, matrix, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, rgb, alpha);
        // Right (x1).
        quad(buffer, matrix, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, rgb, alpha);
    }

    /**
     * Draws a flat 3D ring (torus-like ribbon) centred at {@code (cx, cy, cz)}.
     * {@code plane} selects one of {@link #PLANE_XZ}, {@link #PLANE_XY} or
     * {@link #PLANE_YZ}. Coordinates must be camera-relative.
     */
    public static void ring3D(BufferBuilder buffer, Matrix4f matrix,
                              float cx, float cy, float cz,
                              float radius, float thickness, int plane,
                              int rgb, float alpha, int segments) {
        if (radius <= 0f || segments < 3) {
            return;
        }
        int count = Math.max(8, segments);
        float inner = Math.max(0f, radius - thickness * 0.5f);
        float outer = radius + thickness * 0.5f;
        for (int i = 0; i < count; i++) {
            float a0 = TAU * i / count;
            float a1 = TAU * (i + 1) / count;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);

            float i0x, i0y, i0z, i1x, i1y, i1z;
            float o0x, o0y, o0z, o1x, o1y, o1z;
            if (plane == PLANE_XY) {
                i0x = cx + c0 * inner; i0y = cy + s0 * inner; i0z = cz;
                i1x = cx + c1 * inner; i1y = cy + s1 * inner; i1z = cz;
                o0x = cx + c0 * outer; o0y = cy + s0 * outer; o0z = cz;
                o1x = cx + c1 * outer; o1y = cy + s1 * outer; o1z = cz;
            } else if (plane == PLANE_YZ) {
                i0x = cx; i0y = cy + c0 * inner; i0z = cz + s0 * inner;
                i1x = cx; i1y = cy + c1 * inner; i1z = cz + s1 * inner;
                o0x = cx; o0y = cy + c0 * outer; o0z = cz + s0 * outer;
                o1x = cx; o1y = cy + c1 * outer; o1z = cz + s1 * outer;
            } else {
                i0x = cx + c0 * inner; i0y = cy; i0z = cz + s0 * inner;
                i1x = cx + c1 * inner; i1y = cy; i1z = cz + s1 * inner;
                o0x = cx + c0 * outer; o0y = cy; o0z = cz + s0 * outer;
                o1x = cx + c1 * outer; o1y = cy; o1z = cz + s1 * outer;
            }

            vertex(buffer, matrix, i0x, i0y, i0z, rgb, alpha);
            vertex(buffer, matrix, i1x, i1y, i1z, rgb, alpha);
            vertex(buffer, matrix, o1x, o1y, o1z, rgb, alpha);

            vertex(buffer, matrix, i0x, i0y, i0z, rgb, alpha);
            vertex(buffer, matrix, o1x, o1y, o1z, rgb, alpha);
            vertex(buffer, matrix, o0x, o0y, o0z, rgb, alpha);
        }
    }
}
