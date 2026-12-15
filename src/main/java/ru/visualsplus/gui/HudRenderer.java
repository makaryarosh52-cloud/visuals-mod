package ru.visualsplus.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In-game HUD card in the top-right corner. It lists every enabled module and
 * animates rows in and out when modules are toggled from the ClickGUI.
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

    public void render(DrawContext context, MinecraftClient client) {
        if (client.player == null || client.world == null || client.options.hudHidden) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));

        List<Module> modules = ModuleManager.getModules();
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

        TextRenderer font = client.textRenderer;
        int screenWidth = context.getScaledWindowWidth();
        String title = "Visuals+";
        String counter = enabledCount + " ON";
        int headerNeeded = font.getWidth(title) + font.getWidth(counter) + 44;
        int availableWidth = Math.max(80, screenWidth - MARGIN * 2);
        int cardWidth = Math.min(availableWidth, Math.max(headerNeeded, Math.max(126, maxNameWidth + 42)));
        int cardHeight = Math.round(ROW_START_OFFSET + animatedRowsHeight + BOTTOM_PADDING);

        int x1 = screenWidth - MARGIN - cardWidth;
        int y1 = MARGIN;
        int x2 = x1 + cardWidth;

        // Soft shadow, one-pixel border and dark body.
        Render2DUtil.fillRounded(context, x1 + 2f, y1 + 3f, cardWidth, cardHeight, 9f, 0x38000000);
        Render2DUtil.fillRounded(context, x1 - 1f, y1 - 1f, cardWidth + 2f, cardHeight + 2f, 10f, CARD_BORDER);
        Render2DUtil.fillRounded(context, x1, y1, cardWidth, cardHeight, 9f, CARD_BG);

        // Gradient cap at the top of the card.
        Render2DUtil.gradientBar(context, x1 + 12f, y1 + 5f, cardWidth - 24f, 2f, 0f);

        Render2DUtil.drawText(context, font, title, x1 + 12f, y1 + 11f, TEXT_PRIMARY, true);
        Render2DUtil.drawText(context, font, counter,
                x2 - 12f - font.getWidth(counter), y1 + 11f, TEXT_MUTED, true);

        // Thin separator between the header and the moving rows.
        context.fill(x1 + 12, y1 + 26, x2 - 12, y1 + 27, 0x18FFFFFF);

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
                        ColorUtil.withAlpha(0x1AFFFFFF, animation));
            }

            float dotX = x1 + 13f;
            Render2DUtil.fillRounded(context, dotX - 2f, centerY - 4.5f, 9f, 9f, 4.5f,
                    ColorUtil.withAlpha(module.getAccentColor(), animation * 0.2f));
            Render2DUtil.fillRounded(context, dotX, centerY - 2.0f, 5f, 5f, 2.5f,
                    ColorUtil.withAlpha(module.getAccentColor(), animation));

            Render2DUtil.drawText(context, font, module.getName(), x1 + 25f, textY,
                    ColorUtil.withAlpha(TEXT_PRIMARY, animation), true);

            rowY += drawHeight;
        }
    }
}
