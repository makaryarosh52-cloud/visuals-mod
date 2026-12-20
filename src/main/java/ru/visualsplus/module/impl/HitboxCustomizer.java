package ru.visualsplus.module.impl;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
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
 * Draws configurable entity hitboxes every frame (independent of F3+B) with
 * custom line colour and thickness, an optional translucent fill and an
 * optional eye-level look-direction line. While enabled, the vanilla debug
 * hitboxes are cancelled by {@code EntityRenderDispatcherMixin} so the custom
 * style is the only one shown.
 */
public final class HitboxCustomizer extends Module {
    private final ColorSetting color = addSetting(new ColorSetting("Color", ColorUtil.CYAN));
    private final SliderSetting thickness = addSetting(new SliderSetting("Thickness", 0.025f, 0.008f, 0.08f, 0.002f));
    private final ToggleSetting fill = addSetting(new ToggleSetting("Fill", false));
    private final SliderSetting fillOpacity = addSetting(new SliderSetting("Fill Opacity", 0.14f, 0.02f, 0.5f, 0.02f));
    private final ToggleSetting lookLine = addSetting(new ToggleSetting("Look Line", true));
    private final ToggleSetting hideOwn = addSetting(new ToggleSetting("Hide Own Hitbox", true));

    public HitboxCustomizer() {
        super("HitboxCustomizer", "Custom hitbox colour, fill, look line and own-hitbox toggle", Category.VISUALS, ColorUtil.CYAN, true);
    }

    @Override
    public void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }

        Vec3d camera = context.camera().getPos();
        float tickDelta = context.tickCounter().getTickDelta(true);
        int rgb = color.getColor();
        float colorAlpha = color.getAlphaProgress();
        float width = thickness.getFloat();
        float fillAlpha = fillOpacity.getFloat() * colorAlpha;
        boolean drawFill = fill.get();
        boolean drawLook = lookLine.get();
        boolean skipOwn = hideOwn.get();
        int lookRgb = ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.30f);

        MatrixStack matrices = context.matrixStack();
        WorldRenderUtil.pushPose(matrices);
        BufferBuilder buffer = null;
        try {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer = WorldRenderUtil.beginTranslucentTriangles();

            for (Entity entity : client.world.getEntities()) {
                if (entity == null || entity.isRemoved()) {
                    continue;
                }
                if (skipOwn && entity == client.player) {
                    continue;
                }

                Vec3d pos = ClientCompat.getLerpedPos(entity, tickDelta);
                float halfWidth = Math.max(0.02f, entity.getWidth() * 0.5f) + 0.02f;
                float height = Math.max(0.05f, entity.getHeight()) + 0.04f;
                float minX = (float) (pos.x - camera.x) - halfWidth;
                float maxX = (float) (pos.x - camera.x) + halfWidth;
                float minY = (float) (pos.y - camera.y) - 0.02f;
                float maxY = minY + height;
                float minZ = (float) (pos.z - camera.z) - halfWidth;
                float maxZ = (float) (pos.z - camera.z) + halfWidth;

                if (drawFill) {
                    WorldRenderUtil.boxFill(buffer, matrix, minX, minY, minZ, maxX, maxY, maxZ,
                            rgb, fillAlpha);
                }
                WorldRenderUtil.boxEdges(buffer, matrix, minX, minY, minZ, maxX, maxY, maxZ,
                        rgb, 0.95f * colorAlpha, width);

                if (drawLook) {
                    Vec3d look = entity.getRotationVec(1.0f);
                    float eyeY = (float) (pos.y + entity.getHeight() * 0.85 - camera.y);
                    float startX = (float) (pos.x - camera.x);
                    float startZ = (float) (pos.z - camera.z);
                    float endX = startX + (float) look.x * 2.2f;
                    float endY = eyeY + (float) look.y * 2.2f;
                    float endZ = startZ + (float) look.z * 2.2f;
                    WorldRenderUtil.glowSegment(buffer, matrix, startX, eyeY, startZ,
                            endX, endY, endZ, width * 0.75f, lookRgb, 0.85f * colorAlpha);
                }
            }
        } finally {
            WorldRenderUtil.endTranslucentTriangles(buffer);
            WorldRenderUtil.popPose(matrices);
        }
    }
}
