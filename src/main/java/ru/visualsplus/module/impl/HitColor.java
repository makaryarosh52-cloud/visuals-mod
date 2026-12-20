package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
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

/**
 * Replaces the vanilla red damage flash on living entities with a custom
 * coloured translucent highlight. The vanilla hurt overlay is suppressed by
 * {@code LivingEntityRendererMixin}; this module draws the coloured box, fill
 * and outline around every entity that is currently flashing. The local player
 * keeps the vanilla flash so first-person feedback is not lost.
 */
public final class HitColor extends Module {
    private static final long ATTACK_FLASH_NANOS = 350_000_000L;

    private final ColorSetting color = addSetting(new ColorSetting("Color", 0xFF3864));
    private final SliderSetting opacity = addSetting(new SliderSetting("Opacity", 0.8f, 0.1f, 1f, 0.05f));
    private final ToggleSetting fill = addSetting(new ToggleSetting("Fill", true));
    private final ToggleSetting replaceVanilla = addSetting(new ToggleSetting("Replace Vanilla", true));

    private LivingEntity attackedTarget;
    private long lastAttackNanos;

    public HitColor() {
        super("HitColor", "Custom damage highlight color replacing vanilla red", Category.VISUALS, 0xFF3864, true);
    }

    @Override
    protected void onDisable() {
        attackedTarget = null;
        lastAttackNanos = 0L;
    }

    /**
     * Keeps the highlight alive for a short moment right after an attack, even
     * before the hurt state arrives from the server.
     */
    public void onAttack(LivingEntity target) {
        if (!isEnabled() || target == null) {
            return;
        }
        attackedTarget = target;
        lastAttackNanos = System.nanoTime();
    }

    /**
     * Used by the renderer mixin to suppress only the entities that this module
     * highlights itself.
     */
    public boolean shouldReplaceVanilla() {
        return isEnabled() && replaceVanilla.get();
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        float baseAlpha = opacity.getFloat() * color.getAlphaProgress();
        if (baseAlpha <= 0.01f) {
            return;
        }

        long now = System.nanoTime();
        Vec3d camera = context.camera().getPos();
        float tickDelta = context.tickCounter().getTickDelta(true);
        int rgb = color.getColor();
        boolean drawFill = fill.get();

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();

            for (Entity entity : client.world.getEntities()) {
                if (!(entity instanceof LivingEntity living) || living == client.player || living.isRemoved()) {
                    continue;
                }

                boolean recentlyAttacked = living == attackedTarget
                        && now - lastAttackNanos < ATTACK_FLASH_NANOS;
                if (living.hurtTime <= 0 && !recentlyAttacked) {
                    continue;
                }

                float hurtFade = Math.min(1f, living.hurtTime / 4f);
                float attackFade = recentlyAttacked
                        ? 1f - (now - lastAttackNanos) / (float) ATTACK_FLASH_NANOS
                        : 0f;
                float fade = Math.max(hurtFade, attackFade) * baseAlpha;
                if (fade <= 0.01f) {
                    continue;
                }

                Vec3d pos = ClientCompat.getLerpedPos(living, tickDelta);
                float half = living.getWidth() * 0.5f + 0.035f;
                float minX = (float) (pos.x - camera.x) - half;
                float maxX = (float) (pos.x - camera.x) + half;
                float minY = (float) (pos.y - camera.y);
                float maxY = minY + living.getHeight() + 0.035f;
                float minZ = (float) (pos.z - camera.z) - half;
                float maxZ = (float) (pos.z - camera.z) + half;

                if (drawFill) {
                    WorldRenderUtil.boxFill(buffer, matrix, minX, minY, minZ, maxX, maxY, maxZ,
                            rgb, fade * 0.32f);
                }
                WorldRenderUtil.boxEdges(buffer, matrix, minX, minY, minZ, maxX, maxY, maxZ,
                        rgb, fade * 0.95f, 0.022f + 0.022f * fade);
                int brightRgb = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.45f);
                WorldRenderUtil.boxEdges(buffer, matrix,
                        minX + 0.02f, minY + 0.02f, minZ + 0.02f,
                        maxX - 0.02f, maxY - 0.02f, maxZ - 0.02f,
                        brightRgb, fade * 0.35f, 0.012f);
            }
        } finally {
            WorldRenderUtil.endTranslucentTriangles(buffer);
            WorldRenderUtil.popPose(matrices);
        }
    }
}
