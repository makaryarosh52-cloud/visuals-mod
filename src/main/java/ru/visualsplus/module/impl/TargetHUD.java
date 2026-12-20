package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import ru.visualsplus.config.ConfigSystem;
import ru.visualsplus.gui.ClickGuiScreen;
import ru.visualsplus.gui.HudElement;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.module.setting.ToggleSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

import java.util.Locale;

/**
 * Compact dark target card for the player under the crosshair or recently hit.
 * Shows the player skin head (with an optional Santa hat during NewYearTheme),
 * name, smooth gradient health bar with HP value, armour and distance.
 * The card can be dragged anywhere while the ClickGUI is open.
 */
public final class TargetHUD extends Module implements HudElement {
    public static final String HUD_ID = "TargetHUD";
    public static final float CARD_WIDTH = 172f;
    public static final float CARD_HEIGHT = 46f;
    public static final float DEFAULT_X = 14f;
    public static final float DEFAULT_Y = 68f;

    private static final long ATTACK_LOCK_NANOS = 2_500_000_000L;
    private static final double MAX_TARGET_DISTANCE_SQ = 48.0 * 48.0;

    private final ColorSetting accentSetting = addSetting(new ColorSetting("Accent", ColorUtil.PINK));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Scale", 1.0f, 0.5f, 2.5f, 0.05f));
    private final ToggleSetting showHeadSetting = addSetting(new ToggleSetting("Show Head", true));
    private final ToggleSetting showArmorSetting = addSetting(new ToggleSetting("Show Armor", true));
    private final ToggleSetting showDistanceSetting = addSetting(new ToggleSetting("Show Distance", true));

    private PlayerEntity target;
    private PlayerEntity fadingTarget;
    private long attackLockUntil;
    private float presence;
    private float displayedHealth;
    private float displayedMaxHealth = 20f;
    private String displayedName = "";
    private long lastFrameNanos;

    public TargetHUD() {
        super("TargetHUD", "Dark target card with skin head, HP bar, armour and distance", Category.HUD, ColorUtil.PINK, true);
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
        float[] position = resolveHudPosition(context.getScaledWindowWidth(), context.getScaledWindowHeight());
        renderCard(context, client, position[0], position[1], drawTarget, displayedName,
                displayedHealth, displayedMaxHealth, drawTarget.getArmor(), distance, presence,
                showHeadSetting.get(), showArmorSetting.get(), showDistanceSetting.get());
    }

    @Override
    public String getHudId() {
        return HUD_ID;
    }

    @Override
    public float getHudScale() {
        return scaleSetting.getFloat();
    }

    @Override
    public void setHudScale(float scale) {
        scaleSetting.setFloat(scale);
    }

    @Override
    public int[] getHudBounds(int screenWidth, int screenHeight) {
        float[] position = resolveHudPosition(screenWidth, screenHeight);
        return new int[]{
                Math.round(position[0]),
                Math.round(position[1]),
                Math.max(1, Math.round(getScaledWidth())),
                Math.max(1, Math.round(getScaledHeight()))
        };
    }

    @Override
    public void setHudTopLeft(int left, int top, int screenWidth, int screenHeight) {
        float maxX = Math.max(2f, screenWidth - getScaledWidth() - 2f);
        float maxY = Math.max(2f, screenHeight - getScaledHeight() - 2f);
        float x = Math.max(2f, Math.min(maxX, left));
        float y = Math.max(2f, Math.min(maxY, top));
        ConfigSystem.setHudPosition(HUD_ID, x, y);
        onSettingChanged();
    }

    /**
     * Draws the drag preview shown inside the ClickGUI.
     */
    @Override
    public void renderHudPreview(DrawContext context, MinecraftClient client) {
        if (client == null || client.player == null) {
            return;
        }
        float[] position = resolveHudPosition(context.getScaledWindowWidth(), context.getScaledWindowHeight());
        renderCard(context, client, position[0], position[1], client.player, "Player",
                16f, 20f, 20, 3.2f, 1f,
                showHeadSetting.get(), showArmorSetting.get(), showDistanceSetting.get());
    }

    public float getScaledWidth() {
        return CARD_WIDTH * scaleSetting.getFloat();
    }

    public float getScaledHeight() {
        return CARD_HEIGHT * scaleSetting.getFloat();
    }

    /**
     * Returns the configured HUD position clamped to the current screen bounds,
     * taking the current Scale setting into account.
     */
    public float[] resolveHudPosition(int screenWidth, int screenHeight) {
        float[] stored = ConfigSystem.getHudPosition(HUD_ID, DEFAULT_X, DEFAULT_Y);
        float maxX = Math.max(2f, screenWidth - getScaledWidth() - 2f);
        float maxY = Math.max(2f, screenHeight - getScaledHeight() - 2f);
        stored[0] = Math.max(2f, Math.min(maxX, stored[0]));
        stored[1] = Math.max(2f, Math.min(maxY, stored[1]));
        return stored;
    }

    private void renderCard(DrawContext context, MinecraftClient client, float x, float y,
                            PlayerEntity headPlayer, String name, float health, float maxHealth,
                            int armor, float distance, float alpha,
                            boolean showHead, boolean showArmor, boolean showDistance) {
        TextRenderer font = client.textRenderer;
        int accentRgb = accentSetting.getColor();
        float a = ColorUtil.clamp01(alpha);
        float scale = scaleSetting.getFloat();

        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x, y, 0f);
        matrices.scale(scale, scale, 1f);

        // Soft shadow, one-pixel outline and dark body.
        Render2DUtil.fillRounded(context, 2f, 3f, CARD_WIDTH, CARD_HEIGHT, 10f,
                ColorUtil.withAlpha(0x48000000, a));
        Render2DUtil.fillRounded(context, -1f, -1f, CARD_WIDTH + 2f, CARD_HEIGHT + 2f, 10f,
                ColorUtil.withAlpha(0x3AFFFFFF, a));
        Render2DUtil.fillRounded(context, 0f, 0f, CARD_WIDTH, CARD_HEIGHT, 9f,
                ColorUtil.withAlpha(0xE80B0E19, a));

        // Gradient accent line along the top edge.
        int accentArgb = ColorUtil.withAlpha(ColorUtil.opaque(accentRgb), a * 0.95f);
        int accentEnd = ColorUtil.withAlpha(ColorUtil.opaque(ColorUtil.lerpRgb(accentRgb, ColorUtil.CYAN, 0.7f)), a * 0.85f);
        Render2DUtil.fillRoundedGradient(context, 10f, 4f, CARD_WIDTH - 20f, 2f, 1f, accentArgb, accentEnd);

        // Left accent stripe.
        Render2DUtil.fillRounded(context, 3f, 13f, 2f, CARD_HEIGHT - 26f, 1f,
                ColorUtil.withAlpha(ColorUtil.opaque(accentRgb), a * 0.55f));

        float contentX = 11f;
        if (showHead) {
            float hx = 10f;
            float hy = 9f;
            float hs = 28f;
            Render2DUtil.fillRounded(context, hx - 1.5f, hy - 1.5f, hs + 3f, hs + 3f, 9f,
                    ColorUtil.withAlpha(ColorUtil.opaque(accentRgb), a * 0.45f));
            Render2DUtil.fillRounded(context, hx - 0.5f, hy - 0.5f, hs + 1f, hs + 1f, 8f,
                    ColorUtil.withAlpha(0xFF1A2133, a));
            if (!drawSkinHead(context, headPlayer, Math.round(hx), Math.round(hy), Math.round(hs), a)) {
                // Fallback avatar silhouette if the skin texture is unavailable.
                int left = ColorUtil.withAlpha(ColorUtil.opaque(accentRgb), a);
                int right = ColorUtil.withAlpha(ColorUtil.opaque(ColorUtil.palette(0.55f)), a);
                Render2DUtil.fillRoundedGradient(context, hx, hy, hs, hs, 7f, left, right);
                int avatar = ColorUtil.withAlpha(0xF2FFFFFF, a);
                Render2DUtil.fillRounded(context, hx + hs * 0.5f - 4.5f, hy + 4.5f, 9f, 9f, 4.5f, avatar);
                Render2DUtil.fillRounded(context, hx + hs * 0.5f - 7f, hy + 15f, 14f, 7f, 3.5f, avatar);
            }
            if (NewYearTheme.showSantaHat()) {
                drawSantaHat(context, hx, hy, hs, a);
            }
            contentX = 47f;
        }

        float right = CARD_WIDTH - 11f;
        float nameWidth = Math.max(20f, right - contentX);
        String displayName = trimToWidth(font, name == null || name.isEmpty() ? "Player" : name, nameWidth);
        Render2DUtil.drawText(context, font, displayName, contentX, 8f,
                ColorUtil.withAlpha(0xFFFFFFFF, a), true);

        // Smooth health bar with a horizontal gradient.
        float barX = contentX;
        float barY = 21f;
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
            // Crisp highlight along the top of the fill.
            Render2DUtil.fillRounded(context, barX + 1f, barY + 0.5f, Math.max(0f, fillWidth - 2f), 1.2f, 0.6f,
                    ColorUtil.withAlpha(0x66FFFFFF, a));
        }

        float bottomY = 32f;
        String healthText = String.format(Locale.ROOT, "%.1f HP", Math.max(0f, health));
        Render2DUtil.drawText(context, font, healthText, contentX, bottomY,
                ColorUtil.withAlpha(0xFFAEB8D4, a), false);

        float distanceReserved = 0f;
        if (showDistance) {
            String distanceText = String.format(Locale.ROOT, "%.1f m", distance);
            int distWidth = font.getWidth(distanceText);
            Render2DUtil.drawText(context, font, distanceText, right - distWidth, bottomY,
                    ColorUtil.withAlpha(0xFF8E97B5, a), false);
            distanceReserved = distWidth + 8f;
        }

        if (showArmor) {
            String armorText = Integer.toString(Math.max(0, armor));
            int armorWidth = font.getWidth(armorText);
            float armorRight = right - distanceReserved;
            float textX = armorRight - armorWidth;
            Render2DUtil.drawText(context, font, armorText, textX, bottomY,
                    ColorUtil.withAlpha(0xFFD7DDEE, a), false);
            // Tiny shield glyph next to the armour value.
            float shieldX = textX - 9f;
            Render2DUtil.fillRounded(context, shieldX, bottomY + 0.5f, 6f, 7f, 1.8f,
                    ColorUtil.withAlpha(ColorUtil.opaque(accentRgb), a * 0.9f));
            Render2DUtil.fillRounded(context, shieldX + 1.5f, bottomY + 1.8f, 3f, 4f, 1.2f,
                    ColorUtil.withAlpha(0xFF0B0E19, a * 0.65f));
        }

        matrices.pop();
    }

    private static boolean drawSkinHead(DrawContext context, PlayerEntity player, int x, int y, int size, float alpha) {
        if (player == null || alpha < 0.15f) {
            return false;
        }
        try {
            Object textures = ClientCompat.invokeNoArgs(player, "getSkinTextures");
            Object texture = ClientCompat.invokeNoArgs(textures, "texture");
            if (!(texture instanceof Identifier identifier)) {
                return false;
            }
            boolean drawn = ClientCompat.drawTexture(context, identifier, x, y, 8f, 8f, size, size,
                    8, 8, 64, 64);
            if (drawn) {
                // Hat / second skin layer.
                ClientCompat.drawTexture(context, identifier, x, y, 40f, 8f, size, size,
                        8, 8, 64, 64);
            }
            return drawn;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void drawSantaHat(DrawContext context, float hx, float hy, float hs, float alpha) {
        // Soft shadow under the hat.
        Render2DUtil.fillRounded(context, hx + 3f, hy - 4f, hs - 3f, 7f, 3f,
                ColorUtil.withAlpha(0x55000000, alpha));
        // Red cap with a slight tilt to the right.
        int red = ColorUtil.withAlpha(0xFFE23B48, alpha);
        int redDark = ColorUtil.withAlpha(0xFFB51F2E, alpha);
        Render2DUtil.fillRounded(context, hx + 4f, hy - 4.5f, hs - 6f, 7f, 3.5f, red);
        Render2DUtil.fillRounded(context, hx + hs - 8f, hy - 6.5f, 7f, 6f, 3f, redDark);
        // White fluffy brim.
        Render2DUtil.fillRounded(context, hx + 1.5f, hy - 0.8f, hs - 2f, 4.2f, 2.1f,
                ColorUtil.withAlpha(0xFFF7FAFF, alpha));
        // White pom-pom at the tip.
        Render2DUtil.fillRounded(context, hx + hs - 5.5f, hy - 8f, 5.5f, 5.5f, 2.75f,
                ColorUtil.withAlpha(0xFFFFFFFF, alpha));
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
