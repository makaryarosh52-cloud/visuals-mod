package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.NumberSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

/**
 * Minimalist keystrokes widget (W A S D, Space, LMB, RMB) with a smooth
 * highlight animation for every key.
 */
public final class Keystrokes extends Module {
    private static final String[] KEY_FIELDS = {
            "forwardKey", "backKey", "leftKey", "rightKey",
            "jumpKey", "attackKey", "useKey"
    };
    private static final String[] KEY_LABELS = {"W", "A", "S", "D", "SPACE", "LMB", "RMB"};

    private final ColorSetting accentSetting = addSetting(new ColorSetting("Accent", ColorUtil.CYAN));
    private final NumberSetting opacitySetting = addSetting(new NumberSetting("Opacity", 0.64f, 0.25f, 0.95f, 0.01f));
    private final NumberSetting scaleSetting = addSetting(new NumberSetting("Scale", 1.0f, 0.8f, 1.4f, 0.05f));
    private final ModeSetting styleSetting = addSetting(new ModeSetting("Style", "Minimal", "Minimal", "Glow", "Solid"));

    private final float[] animations = new float[KEY_FIELDS.length];
    private long lastFrameNanos;

    public Keystrokes() {
        super("Keystrokes", "Keystrokes widget with smooth press glow", Category.HUD, ColorUtil.CYAN, true);
    }

    @Override
    protected void onDisable() {
        for (int i = 0; i < animations.length; i++) {
            animations[i] = 0f;
        }
        lastFrameNanos = 0L;
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.options.hudHidden) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));

        boolean[] pressed = new boolean[KEY_FIELDS.length];
        for (int i = 0; i < KEY_FIELDS.length; i++) {
            pressed[i] = ClientCompat.isKeyPressed(client, KEY_FIELDS[i]);
            float target = pressed[i] ? 1f : 0f;
            float current = animations[i];
            current += (target - current) * (1f - Math.exp(-dt * 18f));
            if (target == 0f && current < 0.004f) {
                current = 0f;
            } else if (target == 1f && current > 0.996f) {
                current = 1f;
            }
            animations[i] = current;
        }

        float scale = scaleSetting.getFloat();
        float unit = 22f * scale;
        float gap = 3f;
        float smallHeight = unit * 0.72f;
        float totalWidth = unit * 3f + gap * 2f;
        float totalHeight = unit * 2f + smallHeight * 2f + gap * 3f;

        float x = context.getScaledWindowWidth() - totalWidth - 12f;
        float y = context.getScaledWindowHeight() - totalHeight - 14f;
        if (x < 4f) {
            x = 4f;
        }
        if (y < 4f) {
            y = 4f;
        }

        float opacity = opacitySetting.getFloat();
        int accent = accentSetting.getColor();
        String style = styleSetting.getValue();
        TextRenderer font = client.textRenderer;

        // Row 1: W
        drawKey(context, font, "W", x + unit + gap, y, unit, unit,
                animations[0], opacity, accent, style, scale);
        // Row 2: A S D
        float row2Y = y + unit + gap;
        drawKey(context, font, "A", x, row2Y, unit, unit, animations[1], opacity, accent, style, scale);
        drawKey(context, font, "S", x + unit + gap, row2Y, unit, unit, animations[2], opacity, accent, style, scale);
        drawKey(context, font, "D", x + (unit + gap) * 2f, row2Y, unit, unit, animations[3], opacity, accent, style, scale);
        // Row 3: Space
        float row3Y = row2Y + unit + gap;
        drawKey(context, font, "SPACE", x, row3Y, totalWidth, smallHeight,
                animations[4], opacity, accent, style, scale);
        // Row 4: LMB / RMB
        float row4Y = row3Y + smallHeight + gap;
        float mouseWidth = (totalWidth - gap) * 0.5f;
        drawKey(context, font, "LMB", x, row4Y, mouseWidth, smallHeight,
                animations[5], opacity, accent, style, scale);
        drawKey(context, font, "RMB", x + mouseWidth + gap, row4Y, mouseWidth, smallHeight,
                animations[6], opacity, accent, style, scale);
    }

    private static void drawKey(DrawContext context, TextRenderer font, String label,
                                float x, float y, float width, float height,
                                float anim, float opacity, int accent, String style, float scale) {
        float radius = Math.min(6f * scale, height * 0.24f);
        int darkRgb = 0x0B0F1B;
        int darkBg = ColorUtil.argb(darkRgb, Math.round(opacity * 0.9f * 255f));
        int accentBg = ColorUtil.argb(accent, Math.round(opacity * 0.92f * 255f));

        float strength;
        if ("Solid".equals(style)) {
            strength = anim;
        } else if ("Glow".equals(style)) {
            strength = anim * 0.8f;
        } else {
            strength = anim * 0.5f;
        }

        if ("Glow".equals(style) && anim > 0.01f) {
            float spread = 2.5f * anim * scale;
            Render2DUtil.fillRounded(context, x - spread, y - spread,
                    width + spread * 2f, height + spread * 2f, radius + spread,
                    ColorUtil.argb(accent, Math.round(85f * anim * opacity)));
        }

        int border = ColorUtil.lerpColor(
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 0.16f * 255f)),
                ColorUtil.argb(accent, Math.round(Math.max(0.35f, opacity) * 255f)),
                anim);
        int fill = ColorUtil.lerpColor(darkBg, accentBg, strength);

        Render2DUtil.fillRounded(context, x - 1f, y - 1f, width + 2f, height + 2f, radius + 1f, border);
        Render2DUtil.fillRounded(context, x, y, width, height, radius, fill);

        int textColor = ColorUtil.lerpColor(0xFFD7DDEE, 0xFFFFFFFF, anim);
        float textX = x + (width - font.getWidth(label)) * 0.5f;
        float textY = y + (height - font.fontHeight) * 0.5f;
        Render2DUtil.drawText(context, font, label, textX, textY, textColor, true);
    }
}
