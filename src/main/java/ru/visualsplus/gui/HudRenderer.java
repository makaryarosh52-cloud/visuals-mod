package ru.visualsplus.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.HudModule;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In-game HUD card listing every enabled module. The corner, sort order,
 * opacity and accent colour are driven by the settings of {@link HudModule}.
 */
public final class HudRenderer {
    private static final int MARGIN = 10;
    private static final int ROW_HEIGHT = 19;
    private static final float ROW_START_OFFSET = 28f;
    private static final int BOTTOM_PADDING = 6;
    private static final int CARD_BG = 0xE00B0E19;
    private static final int CARD_BORDER = 0x2EFFFFFF;
    private static final int TEXT_PRIMARY = 0xFFF4F7FF;
    private static final int TEXT_MUTED = 0xFF8E97B5;

    private final Map<Module, Float> rowAnimations = new HashMap<>();
    private long lastFrameNanos;

    public void render(DrawContext context, MinecraftClient client, String position,
                       boolean sortAlphabetically, float opacity, int accentRgb) {
        if (client.player == null || client.world == null || client.options.hudHidden) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));

        List<Module> modules = new ArrayList<>(ModuleManager.getModules());
        if (sortAlphabetically) {
            modules.sort(Comparator.comparing(Module::getName, String.CASE_INSENSITIVE_ORDER));
        }

        int enabledCount = 0;
        int maxNameWidth = 0;
        float animatedRowsHeight = 0f;

        for (Module module : modules) {
            float target = module.isEnabled() ? 1f : 0f;
            if (module.isEnabled()) {
                enabledCount++;
            }
            float current = rowAnimations.getOrDefault(module, target);
            current += (target - current) * (1f - (float) Math.exp(-dt * 15f));
            if (target == 0f && current < 0.005f) {
                current = 0f;
            } else if (target == 1f && current > 0.995f) {
                current = 1f;
            }
            rowAnimations.put(module, current);
            animatedRowsHeight += ROW_HEIGHT * current;
            maxNameWidth = Math.max(maxNameWidth, client.textRenderer.getWidth(module.getName()));
        }

        float visible = ColorUtil.clamp01(opacity);
        int accent = accentRgb & 0xFFFFFF;

        TextRenderer font = client.textRenderer;
        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();
        String title = "Visuals+";
        String counter = enabledCount + " ON";
        int headerNeeded = font.getWidth(title) + font.getWidth(counter) + 44;
        int availableWidth = Math.max(80, screenWidth - MARGIN * 2);
        int cardWidth = Math.min(availableWidth, Math.max(headerNeeded, Math.max(126, maxNameWidth + 42)));
        int cardHeight = Math.round(ROW_START_OFFSET + animatedRowsHeight + BOTTOM_PADDING);

        int x1;
        int y1;
        if (HudModule.POSITION_TOP_LEFT.equals(position)) {
            x1 = MARGIN;
            y1 = MARGIN;
        } else if (HudModule.POSITION_BOTTOM_LEFT.equals(position)) {
            x1 = MARGIN;
            y1 = screenHeight - MARGIN - cardHeight;
        } else if (HudModule.POSITION_BOTTOM_RIGHT.equals(position)) {
            x1 = screenWidth - MARGIN - cardWidth;
            y1 = screenHeight - MARGIN - cardHeight;
        } else {
            x1 = screenWidth - MARGIN - cardWidth;
            y1 = MARGIN;
        }
        x1 = Math.max(2, x1);
        y1 = Math.max(2, y1);
        int x2 = x1 + cardWidth;

        // Soft shadow, one-pixel border and dark body.
        Render2DUtil.fillRounded(context, x1 + 2f, y1 + 3f, cardWidth, cardHeight, 9f,
                ColorUtil.withAlpha(0x48000000, visible));
        Render2DUtil.fillRounded(context, x1 - 1f, y1 - 1f, cardWidth + 2f, cardHeight + 2f, 10f,
                ColorUtil.withAlpha(CARD_BORDER, visible));
        Render2DUtil.fillRounded(context, x1, y1, cardWidth, cardHeight, 9f,
                ColorUtil.withAlpha(CARD_BG, visible));

        // Accent cap at the top of the card.
        Render2DUtil.fillRoundedGradient(context, x1 + 12f, y1 + 5f, cardWidth - 24f, 2f, 1f,
                ColorUtil.argb(accent, Math.round(0.35f * 255f * visible)),
                ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.45f), Math.round(0.95f * 255f * visible)));

        Render2DUtil.drawText(context, font, title, x1 + 12f, y1 + 11f,
                ColorUtil.withAlpha(TEXT_PRIMARY, visible), true);
        Render2DUtil.drawText(context, font, counter,
                x2 - 12f - font.getWidth(counter), y1 + 11f,
                ColorUtil.argb(accent, Math.round(0.95f * 255f * visible)), true);

        // Thin separator between the header and the moving rows.
        context.fill(x1 + 12, y1 + 26, x2 - 12, y1 + 27,
                ColorUtil.argb(0xFFFFFF, Math.round(0.09f * 255f * visible)));

        float rowY = y1 + ROW_START_OFFSET;
        for (Module module : modules) {
            float animation = rowAnimations.getOrDefault(module, module.isEnabled() ? 1f : 0f);
            if (animation <= 0.002f) {
                continue;
            }
            float drawHeight = ROW_HEIGHT * animation;
            float centerY = rowY + drawHeight * 0.5f;
            float textY = centerY - font.fontHeight / 2f - 0.5f;

            if (drawHeight > 3f) {
                Render2DUtil.fillRounded(context, x1 + 6f, rowY + 1f, cardWidth - 12f, drawHeight - 2f, 5f,
                        ColorUtil.withAlpha(0x1AFFFFFF, animation * visible));
            }

            float dotX = x1 + 13f;
            Render2DUtil.fillRounded(context, dotX - 2f, centerY - 4.5f, 9f, 9f, 4.5f,
                    ColorUtil.argb(accent, Math.round(animation * 0.22f * 255f * visible)));
            Render2DUtil.fillRounded(context, dotX, centerY - 2.0f, 5f, 5f, 2.5f,
                    ColorUtil.argb(accent, Math.round(animation * 255f * visible)));

            Render2DUtil.drawText(context, font, module.getName(), x1 + 25f, textY,
                    ColorUtil.withAlpha(TEXT_PRIMARY, animation * visible), true);

            rowY += drawHeight;
        }
    }
}
