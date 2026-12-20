package ru.visualsplus.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import ru.visualsplus.config.ConfigSystem;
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
 * opacity, accent colour and scale are driven by the settings of
 * {@link HudModule}.
 * <p>
 * Layout is computed in unscaled logical units and rendered inside a scaled
 * local coordinate space, so the card, its rows and its text scale together
 * and the bounds used for corner placement and ClickGUI dragging always match
 * what is drawn.
 */
public final class HudRenderer {
    private static final int MARGIN = 10;
    private static final int ROW_HEIGHT = 19;
    private static final float ROW_START_OFFSET = 28f;
    private static final int BOTTOM_PADDING = 6;
    private static final int CARD_BG = 0xE00B0E19;
    private static final int CARD_BORDER = 0x2EFFFFFF;
    private static final int[] EMPTY_METRICS = {126, 34, 126, 34};

    private final Map<Module, Float> rowAnimations = new HashMap<>();
    private long lastFrameNanos;

    /**
     * Computes the card dimensions for the current set of enabled modules.
     *
     * @return {@code {logicalWidth, logicalHeight, scaledWidth, scaledHeight}}
     */
    public static int[] measure(MinecraftClient client, int screenWidth, int screenHeight,
                                float scale, boolean sortAlphabetically) {
        if (client == null) {
            return EMPTY_METRICS.clone();
        }
        float safeScale = Float.isFinite(scale) && scale > 0.01f ? scale : 1f;

        int enabledCount = 0;
        int maxNameWidth = 0;
        for (Module module : ModuleManager.getModules()) {
            if (!module.isEnabled()) {
                continue;
            }
            enabledCount++;
            maxNameWidth = Math.max(maxNameWidth, client.textRenderer.getWidth(module.getName()));
        }

        TextRenderer font = client.textRenderer;
        String title = "Visuals+";
        String counter = enabledCount + " ON";
        int headerNeeded = font.getWidth(title) + font.getWidth(counter) + 44;
        int availableWidth = Math.max(80, screenWidth - MARGIN * 2);
        int maxLogicalWidth = Math.max(40, (int) Math.floor(availableWidth / safeScale));
        int cardWidth = Math.min(maxLogicalWidth, Math.max(headerNeeded, Math.max(126, maxNameWidth + 42)));
        cardWidth = Math.max(1, cardWidth);

        float desiredHeight = ROW_START_OFFSET + enabledCount * ROW_HEIGHT + BOTTOM_PADDING;
        int availableHeight = Math.max(40, screenHeight - MARGIN * 2);
        int maxLogicalHeight = Math.max(30, (int) Math.floor(availableHeight / safeScale));
        int minHeight = Math.min(maxLogicalHeight, Math.round(ROW_START_OFFSET + BOTTOM_PADDING));
        int cardHeight = Math.max(1, Math.min(maxLogicalHeight, Math.round(desiredHeight)));
        cardHeight = Math.max(cardHeight, Math.max(1, minHeight));

        int scaledWidth = Math.max(1, Math.round(cardWidth * safeScale));
        int scaledHeight = Math.max(1, Math.round(cardHeight * safeScale));
        return new int[]{cardWidth, cardHeight, scaledWidth, scaledHeight};
    }

    /**
     * Resolves the card corner position for the selected placement mode,
     * clamping it inside the screen. Custom coordinates are used when
     * {@code position} equals {@link HudModule#POSITION_CUSTOM}.
     *
     * @return {@code {x, y}} in scaled GUI coordinates
     */
    public static int[] resolvePosition(String position, int screenWidth, int screenHeight,
                                        int scaledWidth, int scaledHeight,
                                        float customX, float customY) {
        int x;
        int y;
        if (HudModule.POSITION_TOP_LEFT.equals(position)) {
            x = MARGIN;
            y = MARGIN;
        } else if (HudModule.POSITION_BOTTOM_LEFT.equals(position)) {
            x = MARGIN;
            y = screenHeight - MARGIN - scaledHeight;
        } else if (HudModule.POSITION_BOTTOM_RIGHT.equals(position)) {
            x = screenWidth - MARGIN - scaledWidth;
            y = screenHeight - MARGIN - scaledHeight;
        } else if (HudModule.POSITION_CUSTOM.equals(position)) {
            x = Math.round(Float.isFinite(customX) ? customX : 2f);
            y = Math.round(Float.isFinite(customY) ? customY : 2f);
        } else {
            x = screenWidth - MARGIN - scaledWidth;
            y = MARGIN;
        }
        x = Math.max(2, Math.min(Math.max(2, screenWidth - scaledWidth - 2), x));
        y = Math.max(2, Math.min(Math.max(2, screenHeight - scaledHeight - 2), y));
        return new int[]{x, y};
    }

    public void render(DrawContext context, MinecraftClient client, String position,
                       boolean sortAlphabetically, float opacity, int accentRgb, float scale,
                       boolean newYearTheme, boolean preview) {
        if (client == null || client.player == null || client.world == null) {
            return;
        }
        if (!preview && client.options.hudHidden) {
            return;
        }

        float safeScale = Float.isFinite(scale) && scale > 0.01f ? scale : 1f;

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));

        List<Module> allModules = new ArrayList<>(ModuleManager.getModules());
        if (sortAlphabetically) {
            allModules.sort(Comparator.comparing(Module::getName, String.CASE_INSENSITIVE_ORDER));
        }
        List<Module> enabledModules = new ArrayList<>();
        for (Module module : allModules) {
            float target = module.isEnabled() ? 1f : 0f;
            float current = rowAnimations.getOrDefault(module, target);
            current += (target - current) * (1f - (float) Math.exp(-dt * 15f));
            if (target == 0f && current < 0.005f) {
                current = 0f;
            } else if (target == 1f && current > 0.995f) {
                current = 1f;
            }
            rowAnimations.put(module, current);
            if (module.isEnabled()) {
                enabledModules.add(module);
            }
        }

        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();
        int[] metrics = measure(client, screenWidth, screenHeight, safeScale, sortAlphabetically);
        int logicalWidth = metrics[0];
        int logicalHeight = metrics[1];
        int scaledWidth = metrics[2];
        int scaledHeight = metrics[3];

        float customX = screenWidth - MARGIN - scaledWidth;
        float customY = MARGIN;
        if (HudModule.POSITION_CUSTOM.equals(position)) {
            float[] stored = ConfigSystem.getHudPosition(HudModule.HUD_ID, customX, customY, false);
            customX = stored[0];
            customY = stored[1];
        }
        int[] resolved = resolvePosition(position, screenWidth, screenHeight, scaledWidth, scaledHeight,
                customX, customY);

        float visible = ColorUtil.clamp01(opacity);
        int accent = accentRgb & 0xFFFFFF;
        if (newYearTheme) {
            // Subtle icy tint for the winter / New Year theme.
            accent = ColorUtil.lerpRgb(accent, 0xDCEFFF, 0.35f);
        }

        boolean pushed = Render2DUtil.beginScaled(context, resolved[0], resolved[1], safeScale);
        try {
            drawCard(context, client.textRenderer, enabledModules, accent, visible, logicalWidth, logicalHeight);
        } finally {
            if (pushed) {
                Render2DUtil.endScaled(context);
            }
        }
    }

    private void drawCard(DrawContext context, TextRenderer font, List<Module> enabledModules,
                          int accent, float visible, int cardWidth, int cardHeight) {
        int enabledCount = enabledModules.size();
        String title = "Visuals+";
        String counter = enabledCount + " ON";

        // Soft shadow, one-pixel border and dark body.
        Render2DUtil.fillRounded(context, 2f, 3f, cardWidth, cardHeight, 9f,
                ColorUtil.withAlpha(0x48000000, visible));
        Render2DUtil.fillRounded(context, -1f, -1f, cardWidth + 2f, cardHeight + 2f, 10f,
                ColorUtil.withAlpha(CARD_BORDER, visible));
        Render2DUtil.fillRounded(context, 0f, 0f, cardWidth, cardHeight, 9f,
                ColorUtil.withAlpha(CARD_BG, visible));

        // Accent cap at the top of the card.
        if (cardWidth > 26) {
            Render2DUtil.fillRoundedGradient(context, 12f, 5f, cardWidth - 24f, 2f, 1f,
                    ColorUtil.argb(accent, Math.round(0.35f * 255f * visible)),
                    ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.45f), Math.round(0.95f * 255f * visible)));
        }

        int counterWidth = font.getWidth(counter);
        if (cardWidth >= counterWidth + 24) {
            Render2DUtil.drawText(context, font, counter,
                    cardWidth - 12f - counterWidth, 11f,
                    ColorUtil.argb(accent, Math.round(0.95f * 255f * visible)), true);
        } else {
            counterWidth = 0;
        }
        String titleText = trimToWidth(font, title,
                Math.max(12f, cardWidth - 24f - counterWidth - (counterWidth > 0 ? 4f : 0f)));
        Render2DUtil.drawText(context, font, titleText, 12f, 11f,
                ColorUtil.withAlpha(0xFFF4F7FF, visible), true);

        // Thin separator between the header and the rows.
        int sepY = Math.round(26f);
        if (cardWidth > 24) {
            context.fill(12, sepY, cardWidth - 12, sepY + 1,
                    ColorUtil.argb(0xFFFFFF, Math.round(0.09f * 255f * visible)));
        }

        float contentBottom = cardHeight - BOTTOM_PADDING;
        float rowY = ROW_START_OFFSET;
        float rowWidth = Math.max(4f, cardWidth - 12f);
        for (Module module : enabledModules) {
            if (rowY + ROW_HEIGHT > contentBottom + 0.5f) {
                break;
            }
            float animation = rowAnimations.getOrDefault(module, 1f);
            float alpha = Math.max(0.15f, animation) * visible;
            float centerY = rowY + ROW_HEIGHT * 0.5f;
            float textY = centerY - font.fontHeight / 2f - 0.5f;

            Render2DUtil.fillRounded(context, 6f, rowY + 1f, rowWidth, ROW_HEIGHT - 2f, 5f,
                    ColorUtil.withAlpha(0x1AFFFFFF, alpha));
            Render2DUtil.fillRounded(context, 11f, centerY - 4.5f, 9f, 9f, 4.5f,
                    ColorUtil.argb(accent, Math.round(0.22f * 255f * alpha)));
            Render2DUtil.fillRounded(context, 13f, centerY - 2.0f, 5f, 5f, 2.5f,
                    ColorUtil.argb(accent, Math.round(255f * alpha)));

            String displayName = trimToWidth(font, module.getName(), Math.max(12f, cardWidth - 25f - 8f));
            Render2DUtil.drawText(context, font, displayName, 25f, textY,
                    ColorUtil.withAlpha(0xFFF4F7FF, alpha), true);
            rowY += ROW_HEIGHT;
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
}
