package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.module.setting.ToggleSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.WorldRenderUtil;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Thin glowing tracer lines that run from the bottom centre of the view to
 * every nearby player. Targets fade in and out smoothly and the ribbon is
 * camera-facing so it stays crisp from any angle.
 */
public final class TracerLines extends Module {
    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.PINK));
    private final SliderSetting opacitySetting = addSetting(new SliderSetting("Opacity", 0.85f, 0.05f, 1.0f, 0.02f));
    private final SliderSetting widthSetting = addSetting(new SliderSetting("Width", 0.040f, 0.010f, 0.120f, 0.005f));
    private final SliderSetting rangeSetting = addSetting(new SliderSetting("Range", 64f, 16f, 128f, 1f));
    private final ToggleSetting glowSetting = addSetting(new ToggleSetting("Glow", true));

    private final Map<Integer, TracerState> tracers = new HashMap<>();
    private final Set<Integer> seen = new HashSet<>();
    private long lastFrameNanos;
    private int currentRgb;

    private static final class TracerState {
        float x;
        float y;
        float z;
        float presence;
        int rgb;

        TracerState(double x, double y, double z, int rgb) {
            this.x = (float) x;
            this.y = (float) y;
            this.z = (float) z;
            this.rgb = rgb;
        }
    }

    public TracerLines() {
        super("TracerLines", "Thin glowing tracer lines to nearby players", Category.UTILITIES, ColorUtil.PINK, true);
        currentRgb = colorSetting.getColor();
    }

    @Override
    protected void onDisable() {
        tracers.clear();
        seen.clear();
        lastFrameNanos = 0L;
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            tracers.clear();
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));
        currentRgb = ColorUtil.lerpRgb(currentRgb, colorSetting.getColor(), 1f - (float) Math.exp(-dt * 9f));

        float range = rangeSetting.getFloat();
        double rangeSq = (double) range * range;
        float tickDelta = context.tickCounter().getTickDelta(true);
        float follow = 1f - (float) Math.exp(-dt * 16f);

        seen.clear();
        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof PlayerEntity other) || other == player) {
                continue;
            }
            if (!other.isAlive() || other.isSpectator()) {
                continue;
            }
            double dx = other.getX() - player.getX();
            double dy = other.getY() - player.getY();
            double dz = other.getZ() - player.getZ();
            if (dx * dx + dy * dy + dz * dz > rangeSq) {
                continue;
            }
            int id = other.getId();
            seen.add(id);
            Vec3d pos = ClientCompat.getLerpedPos(other, tickDelta);
            double tx = pos.x;
            double ty = pos.y + other.getHeight() * 0.55;
            double tz = pos.z;
            TracerState state = tracers.get(id);
            if (state == null) {
                state = new TracerState(tx, ty, tz, currentRgb);
                tracers.put(id, state);
            } else {
                state.x += (float) ((tx - state.x) * follow);
                state.y += (float) ((ty - state.y) * follow);
                state.z += (float) ((tz - state.z) * follow);
                state.rgb = ColorUtil.lerpRgb(state.rgb, currentRgb, follow);
            }
            state.presence += (1f - state.presence) * (1f - (float) Math.exp(-dt * 12f));
        }

        // Fade out tracers whose target left, died or moved out of range.
        Iterator<Map.Entry<Integer, TracerState>> iterator = tracers.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, TracerState> entry = iterator.next();
            if (seen.contains(entry.getKey())) {
                continue;
            }
            TracerState state = entry.getValue();
            state.presence += (0f - state.presence) * (1f - (float) Math.exp(-dt * 8f));
            if (state.presence < 0.012f) {
                iterator.remove();
            }
        }

        if (tracers.isEmpty()) {
            return;
        }

        // Bottom-centre anchor of the view in camera-relative coordinates.
        Vec3d look = player.getRotationVec(tickDelta);
        double lx = look.x;
        double ly = look.y;
        double lz = look.z;
        double llen = Math.sqrt(lx * lx + ly * ly + lz * lz);
        if (llen < 1.0e-4) {
            lx = 0.0;
            ly = 0.0;
            lz = -1.0;
            llen = 1.0;
        }
        lx /= llen;
        ly /= llen;
        lz /= llen;
        // Right vector on the horizontal plane (look x worldUp).
        double rx = -lz;
        double rz = lx;
        double rlen = Math.sqrt(rx * rx + rz * rz);
        if (rlen < 1.0e-4) {
            rx = 1.0;
            rz = 0.0;
            rlen = 1.0;
        }
        rx /= rlen;
        rz /= rlen;
        // Up vector of the camera (right x look).
        double ux = -rz * ly;
        double uy = rz * lx - rx * lz;
        double uz = rx * ly;
        double ulen = Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (ulen < 1.0e-4) {
            ux = 0.0;
            uy = 1.0;
            uz = 0.0;
            ulen = 1.0;
        }
        ux /= ulen;
        uy /= ulen;
        uz /= ulen;

        // 0.6 blocks forward and 0.42 blocks down sits right at the bottom
        // edge of the screen for the default vertical field of view.
        float ax = (float) (lx * 0.6 - ux * 0.42);
        float ay = (float) (ly * 0.6 - uy * 0.42);
        float az = (float) (lz * 0.6 - uz * 0.42);

        Vec3d camera = context.camera().getPos();
        MatrixStack matrices = context.matrixStack();
        float halfWidth = widthSetting.getFloat() * 0.5f;
        float opacity = opacitySetting.getFloat();
        boolean glow = glowSetting.get();

        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();
            for (TracerState state : tracers.values()) {
                float presence = state.presence;
                if (presence <= 0.004f) {
                    continue;
                }
                float bx = state.x - (float) camera.x;
                float by = state.y - (float) camera.y;
                float bz = state.z - (float) camera.z;

                float dx = bx - ax;
                float dy = by - ay;
                float dz = bz - az;
                float segLen = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (segLen < 1.0e-4f) {
                    continue;
                }
                dx /= segLen;
                dy /= segLen;
                dz /= segLen;

                // Side vector facing the camera at the segment midpoint.
                float mx = (ax + bx) * 0.5f;
                float my = (ay + by) * 0.5f;
                float mz = (az + bz) * 0.5f;
                float vx = -mx;
                float vy = -my;
                float vz = -mz;
                float sx = dy * vz - dz * vy;
                float sy = dz * vx - dx * vz;
                float sz = dx * vy - dy * vx;
                float sideLen = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
                if (sideLen < 1.0e-5f) {
                    sx = (float) (dy * uz - dz * uy);
                    sy = (float) (dz * ux - dx * uz);
                    sz = (float) (dx * uy - dy * ux);
                    sideLen = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
                    if (sideLen < 1.0e-5f) {
                        sx = 1f;
                        sy = 0f;
                        sz = 0f;
                        sideLen = 1f;
                    }
                }
                sx /= sideLen;
                sy /= sideLen;
                sz /= sideLen;

                float alpha = opacity * presence;
                int rgb = state.rgb;
                float nearAlpha = alpha * 0.62f;
                if (glow) {
                    emitRibbon(buffer, matrix, ax, ay, az, bx, by, bz, sx, sy, sz,
                            halfWidth * 3.2f, rgb, nearAlpha * 0.20f, alpha * 0.22f);
                }
                emitRibbon(buffer, matrix, ax, ay, az, bx, by, bz, sx, sy, sz,
                        halfWidth, rgb, nearAlpha, alpha);
            }
        } finally {
            try {
                WorldRenderUtil.endTranslucentTriangles(buffer);
            } finally {
                WorldRenderUtil.popPose(matrices);
            }
        }
    }

    private static void emitRibbon(BufferBuilder buffer, Matrix4f matrix,
                                   float ax, float ay, float az,
                                   float bx, float by, float bz,
                                   float sx, float sy, float sz,
                                   float halfWidth, int rgb, float nearAlpha, float farAlpha) {
        float hx = sx * halfWidth;
        float hy = sy * halfWidth;
        float hz = sz * halfWidth;

        // Near end (bottom centre of the view).
        WorldRenderUtil.vertex(buffer, matrix, ax - hx, ay - hy, az - hz, rgb, nearAlpha);
        WorldRenderUtil.vertex(buffer, matrix, ax + hx, ay + hy, az + hz, rgb, nearAlpha);
        WorldRenderUtil.vertex(buffer, matrix, bx + hx, by + hy, bz + hz, rgb, farAlpha);
        WorldRenderUtil.vertex(buffer, matrix, ax - hx, ay - hy, az - hz, rgb, nearAlpha);
        WorldRenderUtil.vertex(buffer, matrix, bx + hx, by + hy, bz + hz, rgb, farAlpha);
        WorldRenderUtil.vertex(buffer, matrix, bx - hx, by - hy, bz - hz, rgb, farAlpha);
    }
}
