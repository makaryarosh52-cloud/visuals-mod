package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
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
 * Highlights valuable items lying on the ground (diamonds, netherite, totems,
 * potions, golden apples) with a glowing camera-friendly box that fades in and
 * out smoothly as items are dropped or picked up.
 */
public final class ItemHighlighter extends Module {
    private static final float HALF_WIDTH = 0.23f;

    private final ColorSetting colorSetting = addSetting(new ColorSetting("Color", ColorUtil.CYAN));
    private final SliderSetting rangeSetting = addSetting(new SliderSetting("Range", 32f, 8f, 64f, 1f));
    private final SliderSetting boxHeightSetting = addSetting(new SliderSetting("Box Height", 0.65f, 0.3f, 1.5f, 0.05f));
    private final SliderSetting outlineWidthSetting = addSetting(new SliderSetting("Outline Width", 0.022f, 0.008f, 0.06f, 0.002f));
    private final SliderSetting fillOpacitySetting = addSetting(new SliderSetting("Fill Opacity", 0.20f, 0f, 0.8f, 0.02f));
    private final SliderSetting outlineOpacitySetting = addSetting(new SliderSetting("Outline Opacity", 0.90f, 0f, 1f, 0.02f));
    private final ToggleSetting diamondsSetting = addSetting(new ToggleSetting("Diamonds", true));
    private final ToggleSetting netheriteSetting = addSetting(new ToggleSetting("Netherite", true));
    private final ToggleSetting totemsSetting = addSetting(new ToggleSetting("Totems", true));
    private final ToggleSetting potionsSetting = addSetting(new ToggleSetting("Potions", true));
    private final ToggleSetting applesSetting = addSetting(new ToggleSetting("Golden Apples", true));

    private final Map<Integer, HighlightState> highlights = new HashMap<>();
    private final Set<Integer> seen = new HashSet<>();
    private long lastFrameNanos;
    private int currentRgb;

    private static final class HighlightState {
        float x;
        float y;
        float z;
        float presence;

        HighlightState(double x, double y, double z) {
            this.x = (float) x;
            this.y = (float) y;
            this.z = (float) z;
        }
    }

    public ItemHighlighter() {
        super("ItemHighlighter", "Highlights valuable ground items with a glowing box", Category.UTILITIES, ColorUtil.CYAN, true);
        currentRgb = colorSetting.getColor();
    }

    @Override
    protected void onDisable() {
        highlights.clear();
        seen.clear();
        lastFrameNanos = 0L;
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            highlights.clear();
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

        seen.clear();
        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof ItemEntity itemEntity)) {
                continue;
            }
            if (!itemEntity.isAlive() || itemEntity.isRemoved()) {
                continue;
            }
            double dx = itemEntity.getX() - client.player.getX();
            double dy = itemEntity.getY() - client.player.getY();
            double dz = itemEntity.getZ() - client.player.getZ();
            if (dx * dx + dy * dy + dz * dz > rangeSq) {
                continue;
            }
            ItemStack stack = itemEntity.getStack();
            if (!isValuable(stack)) {
                continue;
            }
            int id = itemEntity.getId();
            seen.add(id);
            Vec3d pos = ClientCompat.getLerpedPos(itemEntity, tickDelta);
            HighlightState state = highlights.get(id);
            if (state == null) {
                state = new HighlightState(pos.x, pos.y, pos.z);
                highlights.put(id, state);
            } else {
                state.x = (float) pos.x;
                state.y = (float) pos.y;
                state.z = (float) pos.z;
            }
            state.presence += (1f - state.presence) * (1f - (float) Math.exp(-dt * 14f));
        }

        // Fade out states whose item was picked up or left the range.
        Iterator<Map.Entry<Integer, HighlightState>> iterator = highlights.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, HighlightState> entry = iterator.next();
            if (seen.contains(entry.getKey())) {
                continue;
            }
            HighlightState state = entry.getValue();
            state.presence += (0f - state.presence) * (1f - (float) Math.exp(-dt * 8f));
            if (state.presence < 0.012f) {
                iterator.remove();
            }
        }

        if (highlights.isEmpty()) {
            return;
        }

        Vec3d camera = context.camera().getPos();
        MatrixStack matrices = context.matrixStack();
        float boxHeight = boxHeightSetting.getFloat();
        float outlineWidth = outlineWidthSetting.getFloat();
        float fillOpacity = fillOpacitySetting.getFloat();
        float outlineOpacity = outlineOpacitySetting.getFloat();
        float pulse = 0.90f + 0.10f * (float) Math.sin(now / 1_000_000_000.0 * 4.0);
        int bright = ColorUtil.lerpRgb(currentRgb, 0xFFFFFF, 0.35f);

        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();
            for (HighlightState state : highlights.values()) {
                float presence = state.presence;
                if (presence <= 0.004f) {
                    continue;
                }
                float x0 = state.x - HALF_WIDTH - (float) camera.x;
                float y0 = state.y - 0.04f - (float) camera.y;
                float z0 = state.z - HALF_WIDTH - (float) camera.z;
                float x1 = x0 + HALF_WIDTH * 2f;
                float y1 = y0 + boxHeight;
                float z1 = z0 + HALF_WIDTH * 2f;

                float alpha = fillOpacity * presence * 0.75f;
                if (alpha > 0.003f) {
                    // -X and +X faces.
                    emitQuad(buffer, matrix, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, currentRgb, alpha);
                    emitQuad(buffer, matrix, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, currentRgb, alpha);
                    // -Y and +Y faces.
                    emitQuad(buffer, matrix, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, currentRgb, alpha);
                    emitQuad(buffer, matrix, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, currentRgb, alpha);
                    // -Z and +Z faces.
                    emitQuad(buffer, matrix, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, currentRgb, alpha);
                    emitQuad(buffer, matrix, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, currentRgb, alpha);
                }

                float edgeAlpha = outlineOpacity * presence * pulse;
                if (edgeAlpha > 0.003f) {
                    // Bottom rectangle.
                    drawGlowSegment(buffer, matrix, x0, y0, z0, x1, y0, z0, outlineWidth, bright, edgeAlpha);
                    drawGlowSegment(buffer, matrix, x1, y0, z0, x1, y0, z1, outlineWidth, bright, edgeAlpha);
                    drawGlowSegment(buffer, matrix, x1, y0, z1, x0, y0, z1, outlineWidth, bright, edgeAlpha);
                    drawGlowSegment(buffer, matrix, x0, y0, z1, x0, y0, z0, outlineWidth, bright, edgeAlpha);
                    // Top rectangle.
                    drawGlowSegment(buffer, matrix, x0, y1, z0, x1, y1, z0, outlineWidth, bright, edgeAlpha);
                    drawGlowSegment(buffer, matrix, x1, y1, z0, x1, y1, z1, outlineWidth, bright, edgeAlpha);
                    drawGlowSegment(buffer, matrix, x1, y1, z1, x0, y1, z1, outlineWidth, bright, edgeAlpha);
                    drawGlowSegment(buffer, matrix, x0, y1, z1, x0, y1, z0, outlineWidth, bright, edgeAlpha);
                    // Vertical edges.
                    drawGlowSegment(buffer, matrix, x0, y0, z0, x0, y1, z0, outlineWidth, bright, edgeAlpha);
                    drawGlowSegment(buffer, matrix, x1, y0, z0, x1, y1, z0, outlineWidth, bright, edgeAlpha);
                    drawGlowSegment(buffer, matrix, x1, y0, z1, x1, y1, z1, outlineWidth, bright, edgeAlpha);
                    drawGlowSegment(buffer, matrix, x0, y0, z1, x0, y1, z1, outlineWidth, bright, edgeAlpha);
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

    private boolean isValuable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (item == null) {
            return false;
        }
        if (diamondsSetting.get() && (item == Items.DIAMOND || item == Items.DIAMOND_BLOCK)) {
            return true;
        }
        if (netheriteSetting.get() && (item == Items.NETHERITE_INGOT
                || item == Items.NETHERITE_BLOCK || item == Items.NETHERITE_SCRAP)) {
            return true;
        }
        if (totemsSetting.get() && item == Items.TOTEM_OF_UNDYING) {
            return true;
        }
        if (potionsSetting.get() && (item == Items.POTION
                || item == Items.SPLASH_POTION || item == Items.LINGERING_POTION)) {
            return true;
        }
        return applesSetting.get() && (item == Items.GOLDEN_APPLE
                || item == Items.ENCHANTED_GOLDEN_APPLE);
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

        // Cross product of the segment direction and the midpoint vector yields
        // a stable camera-facing side vector independent of the world origin.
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
