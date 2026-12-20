package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.WorldRenderUtil;

/**
 * Smoothly highlights the block under the crosshair with a translucent fill
 * and a glowing outline.
 */
public final class BlockOverlay extends Module {
    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.CYAN));
    private final SliderSetting fillOpacitySetting = addSetting(new SliderSetting("Fill Opacity", 0.30f, 0f, 1f, 0.02f));
    private final SliderSetting outlineOpacitySetting = addSetting(new SliderSetting("Outline Opacity", 0.90f, 0f, 1f, 0.02f));
    private final SliderSetting outlineWidthSetting = addSetting(new SliderSetting("Outline Width", 0.025f, 0.01f, 0.06f, 0.005f));

    private BlockPos targetPos;
    private boolean boxInitialized;
    private float renderX;
    private float renderY;
    private float renderZ;
    private float presence;
    private int currentRgb;
    private long lastFrameNanos;

    public BlockOverlay() {
        super("BlockOverlay", "Smooth fill and outline on the targeted block", Category.VISUALS, ColorUtil.CYAN, true);
        currentRgb = colorSetting.getColor();
    }

    @Override
    protected void onDisable() {
        targetPos = null;
        boxInitialized = false;
        presence = 0f;
        lastFrameNanos = 0L;
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            targetPos = null;
            return;
        }
        if (client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            if (!client.world.getBlockState(pos).isAir()) {
                targetPos = pos.toImmutable();
                return;
            }
        }
        targetPos = null;
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        if (!boxInitialized && targetPos == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));

        if (targetPos != null) {
            float targetX = targetPos.getX();
            float targetY = targetPos.getY();
            float targetZ = targetPos.getZ();
            if (!boxInitialized) {
                renderX = targetX;
                renderY = targetY;
                renderZ = targetZ;
                boxInitialized = true;
            } else {
                float follow = 1f - (float) Math.exp(-dt * 18f);
                renderX += (targetX - renderX) * follow;
                renderY += (targetY - renderY) * follow;
                renderZ += (targetZ - renderZ) * follow;
            }
            presence += (1f - presence) * (1f - (float) Math.exp(-dt * 12f));
        } else {
            presence += (0f - presence) * (1f - (float) Math.exp(-dt * 8f));
            if (presence < 0.01f) {
                presence = 0f;
                boxInitialized = false;
                return;
            }
        }

        currentRgb = ColorUtil.lerpRgb(currentRgb, colorSetting.getColor(), 1f - (float) Math.exp(-dt * 10f));

        Vec3d camera = context.camera().getPos();
        float epsilon = 0.004f;
        float x0 = renderX - (float) camera.x - epsilon;
        float y0 = renderY - (float) camera.y - epsilon;
        float z0 = renderZ - (float) camera.z - epsilon;
        float x1 = x0 + 1f + epsilon * 2f;
        float y1 = y0 + 1f + epsilon * 2f;
        float z1 = z0 + 1f + epsilon * 2f;

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();

            float fillAlpha = fillOpacitySetting.getFloat() * presence * 0.72f;
            if (fillAlpha > 0.003f) {
                // -X and +X faces.
                emitQuad(buffer, matrix, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, currentRgb, fillAlpha);
                emitQuad(buffer, matrix, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, currentRgb, fillAlpha);
                // -Y and +Y faces.
                emitQuad(buffer, matrix, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, currentRgb, fillAlpha);
                emitQuad(buffer, matrix, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, currentRgb, fillAlpha);
                // -Z and +Z faces.
                emitQuad(buffer, matrix, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, currentRgb, fillAlpha);
                emitQuad(buffer, matrix, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, currentRgb, fillAlpha);
            }

            float outlineAlpha = outlineOpacitySetting.getFloat() * presence;
            if (outlineAlpha > 0.003f) {
                int bright = ColorUtil.lerpRgb(currentRgb, 0xFFFFFF, 0.35f);
                float width = outlineWidthSetting.getFloat();
                float pulse = 0.92f + 0.08f * (float) Math.sin(now / 1_000_000_000.0 * 4.0);

                // Bottom rectangle.
                drawGlowSegment(buffer, matrix, x0, y0, z0, x1, y0, z0, width, bright, outlineAlpha * pulse);
                drawGlowSegment(buffer, matrix, x1, y0, z0, x1, y0, z1, width, bright, outlineAlpha * pulse);
                drawGlowSegment(buffer, matrix, x1, y0, z1, x0, y0, z1, width, bright, outlineAlpha * pulse);
                drawGlowSegment(buffer, matrix, x0, y0, z1, x0, y0, z0, width, bright, outlineAlpha * pulse);
                // Top rectangle.
                drawGlowSegment(buffer, matrix, x0, y1, z0, x1, y1, z0, width, bright, outlineAlpha * pulse);
                drawGlowSegment(buffer, matrix, x1, y1, z0, x1, y1, z1, width, bright, outlineAlpha * pulse);
                drawGlowSegment(buffer, matrix, x1, y1, z1, x0, y1, z1, width, bright, outlineAlpha * pulse);
                drawGlowSegment(buffer, matrix, x0, y1, z1, x0, y1, z0, width, bright, outlineAlpha * pulse);
                // Vertical edges.
                drawGlowSegment(buffer, matrix, x0, y0, z0, x0, y1, z0, width, bright, outlineAlpha * pulse);
                drawGlowSegment(buffer, matrix, x1, y0, z0, x1, y1, z0, width, bright, outlineAlpha * pulse);
                drawGlowSegment(buffer, matrix, x1, y0, z1, x1, y1, z1, width, bright, outlineAlpha * pulse);
                drawGlowSegment(buffer, matrix, x0, y0, z1, x0, y1, z1, width, bright, outlineAlpha * pulse);
            }
        } finally {
            try {
                WorldRenderUtil.endTranslucentTriangles(buffer);
            } finally {
                WorldRenderUtil.popPose(matrices);
            }
        }
    }

    private static void emitQuad(BufferBuilder buffer, Matrix4f matrix,
                                 float ax, float ay, float az,
                                 float bx, float by, float bz,
                                 float cx, float cy, float cz,
                                 float dx, float dy, float dz,
                                 int rgb, float alpha) {
        WorldRenderUtil.vertex(buffer, matrix, ax, ay, az, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, bx, by, bz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, cx, cy, cz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, ax, ay, az, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, cx, cy, cz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, dx, dy, dz, rgb, alpha);
    }

    private static void drawGlowSegment(BufferBuilder buffer, Matrix4f matrix,
                                        float ax, float ay, float az,
                                        float bx, float by, float bz,
                                        float width, int rgb, float alpha) {
        float dx = bx - ax;
        float dy = by - ay;
        float dz = bz - az;
        float mx = (ax + bx) * 0.5f;
        float my = (ay + by) * 0.5f;
        float mz = (az + bz) * 0.5f;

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

        emitSegmentQuad(buffer, matrix, ax, ay, az, bx, by, bz, sx, sy, sz, width * 3f, rgb, alpha * 0.22f);
        emitSegmentQuad(buffer, matrix, ax, ay, az, bx, by, bz, sx, sy, sz, width, rgb, alpha);
    }

    private static void emitSegmentQuad(BufferBuilder buffer, Matrix4f matrix,
                                        float ax, float ay, float az,
                                        float bx, float by, float bz,
                                        float sx, float sy, float sz,
                                        float width, int rgb, float alpha) {
        float hx = sx * width * 0.5f;
        float hy = sy * width * 0.5f;
        float hz = sz * width * 0.5f;

        WorldRenderUtil.vertex(buffer, matrix, ax - hx, ay - hy, az - hz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, ax + hx, ay + hy, az + hz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, bx + hx, by + hy, bz + hz, rgb, alpha);

        WorldRenderUtil.vertex(buffer, matrix, ax - hx, ay - hy, az - hz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, bx + hx, by + hy, bz + hz, rgb, alpha);
        WorldRenderUtil.vertex(buffer, matrix, bx - hx, by - hy, bz - hz, rgb, alpha);
    }
}
