package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import ru.visualsplus.config.ConfigSystem;
import ru.visualsplus.gui.ClickGuiScreen;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.BooleanSetting;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

import java.util.Locale;

/**
 * Compact target card for the player under the crosshair or recently hit.
 * The card can be dragged anywhere while the ClickGUI is open.
 */
public final class TargetHUD extends Module {
    public static final String HUD_ID = "TargetHUD";
    public static final float CARD_WIDTH = 156f;
    public static final float CARD_HEIGHT = 46f;
    public static final float DEFAULT_X = 14f;
    public static final float DEFAULT_Y = 14f;

    private static final long ATTACK_LOCK_NANOS = 2_500_000_000L;
    private static final double MAX_TARGET_DISTANCE_SQ = 48.0 * 48.0;

    private final ColorSetting accentSetting = addSetting(new ColorSetting("Accent", ColorUtil.PINK));
    private final BooleanSetting showHeadSetting = addSetting(new BooleanSetting("Show Head", true));
    private final BooleanSetting showDistanceSetting = addSetting(new BooleanSetting("Show Distance", true));

    private PlayerEntity target;
    private PlayerEntity fadingTarget;
    private long attackLockUntil;
    private float presence;
    private float displayedHealth;
    private float displayedMaxHealth = 20f;
    private String displayedName = "";
    private long lastFrameNanos;

    public TargetHUD() {
        super("TargetHUD", "Compact player target card with health bar", Category.HUD, ColorUtil.PINK, true);
    }

    @Override
    protected void onDisable() {
        target = null;
        fadingTarget = null;
        attackLockUntil = 0L;
        presence = 0f;
        displayedHealth = 0f;
        displayedMaxHealth = 20f;
        displayedName = "";
        lastFrameNanos = 0L;
    }

    public void onAttack(LivingEntity entity) {
        if (!isEnabled() || !(entity instanceof PlayerEntity player)) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        if (!isValidTarget(player, client)) {
            return;
        }
        selectTarget(player);
        attackLockUntil = System.nanoTime() + ATTACK_LOCK_NANOS;
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            target = null;
            fadingTarget = null;
            return;
        }
        if (target != null && !isValidTarget(target, client)) {
            loseTarget();
        }
        long now = System.nanoTime();
        if (target == null) {
            PlayerEntity crosshair = resolveCrosshairTarget(client);
            if (crosshair != null) {
                selectTarget(crosshair);
                attackLockUntil = 0L;
            }
            return;
        }
        if (now <= attackLockUntil) {
            return;
        }
        attackLockUntil = 0L;
        PlayerEntity crosshair = resolveCrosshairTarget(client);
        if (crosshair == null) {
            loseTarget();
        } else if (crosshair != target) {
            selectTarget(crosshair);
        }
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        if (client.currentScreen instanceof ClickGuiScreen) {
            return;
        }
        PlayerEntity drawTarget = target != null ? target : fadingTarget;
        if (drawTarget == null) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));

        boolean hasTarget = target != null;
        float presenceSpeed = hasTarget ? 12f : 8f;
        presence += ((hasTarget ? 1f : 0f) - presence) * (1f - (float) Math.exp(-dt * presenceSpeed));
        if (!hasTarget && presence < 0.01f) {
            fadingTarget = null;
            presence = 0f;
            return;
        }

        if (hasTarget) {
            float goalHealth = Math.max(0f, target.getHealth());
            float goalMax = Math.max(1f, target.getMaxHealth());
            float follow = 1f - (float) Math.exp(-dt * 10f);
            displayedHealth += (goalHealth - displayedHealth) * follow;
            displayedMaxHealth += (goalMax - displayedMaxHealth) * follow;
            displayedName = target.getName().getString();
        }

        float distance = (float) Math.sqrt(client.player.squaredDistanceTo(drawTarget));
        float[] position = resolvePosition(context.getScaledWindowWidth(), context.getScaledWindowHeight());
        renderCard(context, client, position[0], position[1], displayedName,
                displayedHealth, displayedMaxHealth, distance, presence,
                showHeadSetting.get(), showDistanceSetting.get());
    }

    /**
     * Draws the drag preview shown inside the ClickGUI.
     */
    public void renderClickGuiPreview(DrawContext context, MinecraftClient client) {
        float[] position = resolvePosition(context.getScaledWindowWidth(), context.getScaledWindowHeight());
        renderCard(context, client, position[0], position[1], "Player",
                16f, 20f, 3.2f, 1f, showHeadSetting.get(), showDistanceSetting.get());
    }

    /**
     * Returns the configured HUD position clamped to the current screen bounds.
     */
    public static float[] resolvePosition(int screenWidth, int screenHeight) {
        float[] stored = ConfigSystem.getHudPosition(HUD_ID, DEFAULT_X, DEFAULT_Y);
        float maxX = Math.max(2f, screenWidth - CARD_WIDTH - 2f);
        float maxY = Math.max(2f, screenHeight - CARD_HEIGHT - 2f);
        stored[0] = Math.max(2f, Math.min(maxX, stored[0]));
        stored[1] = Math.max(2f, Math.min(maxY, stored[1]));
        return stored;
    }

    private void renderCard(DrawContext context, MinecraftClient client, float x, float y,
                            String name, float health, float maxHealth, float distance, float alpha,
                            boolean showHead, boolean showDistance) {
        TextRenderer font = client.textRenderer;
        int accentRgb = accentSetting.getColor();
        float a = ColorUtil.clamp01(alpha);

        // Soft shadow, one-pixel outline and dark body.
        Render2DUtil.fillRounded(context, x + 2f, y + 3f, CARD_WIDTH, CARD_HEIGHT, 10f,
                ColorUtil.withAlpha(0x40000000, a));
        Render2DUtil.fillRounded(context, x - 1f, y - 1f, CARD_WIDTH + 2f, CARD_HEIGHT + 2f, 10f,
                ColorUtil.withAlpha(0x3AFFFFFF, a));
        Render2DUtil.fillRounded(context, x, y, CARD_WIDTH, CARD_HEIGHT, 9f,
                ColorUtil.withAlpha(0xE80B0E19, a));

        // Gradient accent line along the top edge.
        int accentArgb = ColorUtil.withAlpha(ColorUtil.opaque(accentRgb), a * 0.95f);
        int accentEnd = ColorUtil.withAlpha(ColorUtil.opaque(ColorUtil.lerpRgb(accentRgb, ColorUtil.CYAN, 0.7f)), a * 0.85f);
        Render2DUtil.fillRoundedGradient(context, x + 10f, y + 4f, CARD_WIDTH - 20f, 2f, 1f, accentArgb, accentEnd);

        // Left accent stripe.
        Render2DUtil.fillRounded(context, x + 3f, y + 13f, 2f, CARD_HEIGHT - 26f, 1f,
                ColorUtil.withAlpha(ColorUtil.opaque(accentRgb), a * 0.55f));

        float contentX = x + 11f;
        if (showHead) {
            float hx = x + 10f;
            float hy = y + 10f;
            float hs = 26f;
            Render2DUtil.fillRounded(context, hx - 1f, hy - 1f, hs + 2f, hs + 2f, 9f,
                    ColorUtil.withAlpha(ColorUtil.opaque(accentRgb), a * 0.35f));
            int headLeft = ColorUtil.withAlpha(ColorUtil.opaque(accentRgb), a);
            int headRight = ColorUtil.withAlpha(ColorUtil.opaque(ColorUtil.palette(0.55f)), a);
            Render2DUtil.fillRoundedGradient(context, hx, hy, hs, hs, 8f, headLeft, headRight);

            // Simple white avatar silhouette.
            int avatar = ColorUtil.withAlpha(0xF2FFFFFF, a);
            Render2DUtil.fillRounded(context, hx + hs * 0.5f - 4.5f, hy + 4.5f, 9f, 9f, 4.5f, avatar);
            Render2DUtil.fillRounded(context, hx + hs * 0.5f - 7f, hy + 15f, 14f, 7f, 3.5f, avatar);
            contentX = x + 44f;
        }

        float right = x + CARD_WIDTH - 11f;
        float nameWidth = Math.max(20f, right - contentX);
        String displayName = trimToWidth(font, name == null || name.isEmpty() ? "Player" : name, nameWidth);
        Render2DUtil.drawText(context, font, displayName, contentX, y + 8f,
                ColorUtil.withAlpha(0xFFFFFFFF, a), true);

        // Smooth health bar with a horizontal gradient.
        float barX = contentX;
        float barY = y + 23f;
        float barWidth = right - contentX;
        float barHeight = 5f;
        float fraction = ColorUtil.clamp01(health / Math.max(1f, maxHealth));
        Render2DUtil.fillRounded(context, barX, barY, barWidth, barHeight, barHeight * 0.5f,
                ColorUtil.withAlpha(0xFF232A3D, a));

        if (fraction > 0.001f) {
            float fillWidth = Math.min(barWidth, Math.max(2f, barWidth * fraction));
            int leftColor = fraction > 0.5f
                    ? ColorUtil.lerpRgb(0xFFFFC857, 0xFF5CFFB0, (fraction - 0.5f) * 2f)
                    : ColorUtil.lerpRgb(0xFFFF4D6D, 0xFFFFC857, fraction * 2f);
            int rightColor = ColorUtil.lerpRgb(leftColor, 0xFFFFFFFF, 0.35f);
            Render2DUtil.fillRoundedGradient(context, barX, barY, fillWidth, barHeight, barHeight * 0.5f,
                    ColorUtil.withAlpha(ColorUtil.opaque(leftColor), a),
                    ColorUtil.withAlpha(ColorUtil.opaque(rightColor), a));
        }

        String healthText = String.format(Locale.ROOT, "%.1f HP", Math.max(0f, health));
        Render2DUtil.drawText(context, font, healthText, contentX, y + 33f,
                ColorUtil.withAlpha(0xFFAEB8D4, a), false);

        if (showDistance) {
            String distanceText = String.format(Locale.ROOT, "%.1f m", distance);
            Render2DUtil.drawText(context, font, distanceText, right - font.getWidth(distanceText), y + 33f,
                    ColorUtil.withAlpha(0xFF8E97B5, a), false);
        }
    }

    private static String trimToWidth(TextRenderer font, String text, float maxWidth) {
        if (font.getWidth(text) <= maxWidth) {
            return text;
        }
        String result = text;
        while (result.length() > 1 && font.getWidth(result + "...") > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "...";
    }

    private void selectTarget(PlayerEntity player) {
        if (target == player) {
            return;
        }
        target = player;
        fadingTarget = null;
        displayedHealth = Math.max(0f, player.getHealth());
        displayedMaxHealth = Math.max(1f, player.getMaxHealth());
        displayedName = player.getName().getString();
    }

    private void loseTarget() {
        if (target != null) {
            fadingTarget = target;
            target = null;
        }
        attackLockUntil = 0L;
    }

    private static boolean isValidTarget(PlayerEntity player, MinecraftClient client) {
        return player != null
                && client.player != null
                && player != client.player
                && player.isAlive()
                && !player.isRemoved()
                && player.getWorld() == client.world
                && client.player.squaredDistanceTo(player) <= MAX_TARGET_DISTANCE_SQ;
    }

    private static PlayerEntity resolveCrosshairTarget(MinecraftClient client) {
        if (client.player == null || !(client.crosshairTarget instanceof EntityHitResult hit)) {
            return null;
        }
        if (!(hit.getEntity() instanceof PlayerEntity player)) {
            return null;
        }
        return isValidTarget(player, client) ? player : null;
    }
}
