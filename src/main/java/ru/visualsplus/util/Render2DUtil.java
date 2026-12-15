package ru.visualsplus.util;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * Tiny immediate-mode drawing helpers built only on top of {@link DrawContext#fill}.
 */
public final class Render2DUtil {
    private Render2DUtil() {
    }

    /**
     * Draws a filled rectangle with rounded corners.
     * {@link DrawContext#fill} is integer based, so the shape is rasterised row by row.
     */
    public static void fillRounded(DrawContext context, float x, float y, float width, float height, float radius, int color) {
        if (width <= 0f || height <= 0f) {
            return;
        }
        int xi = Math.round(x);
        int yi = Math.round(y);
        int wi = Math.max(1, Math.round(width));
        int hi = Math.max(1, Math.round(height));
        int r = Math.max(0, Math.min(Math.round(radius), Math.min(wi, hi) / 2));
        if (r == 0) {
            context.fill(xi, yi, xi + wi, yi + hi, color);
            return;
        }

        int innerLeft = xi + r;
        int innerRight = xi + wi - r;
        int innerTop = yi + r;
        int innerBottom = yi + hi - r;

        context.fill(innerLeft, yi, innerRight, yi + hi, color);
        context.fill(xi, innerTop, innerLeft, innerBottom, color);
        context.fill(innerRight, innerTop, xi + wi, innerBottom, color);

        double radiusSq = (double) r * r;
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0.0, radiusSq - dy * dy)));
            context.fill(xi + inset, yi + row, xi + wi - inset, yi + row + 1, color);
            context.fill(xi + inset, yi + hi - 1 - row, xi + wi - inset, yi + hi - row, color);
        }
    }

    public static void fillRoundedBorder(DrawContext context, float x, float y, float width, float height, float radius, float thickness, int color) {
        fillRounded(context, x, y, width, height, radius, color);
    }

    /**
     * Horizontal accent bar that follows the Visuals+ cyan/violet/pink palette.
     */
    public static void gradientBar(DrawContext context, float x, float y, float width, float height, float phase) {
        if (width <= 0f || height <= 0f) {
            return;
        }
        int steps = Math.max(1, (int) Math.ceil(width / 2f));
        float stepWidth = width / steps;
        int y1 = Math.round(y);
        int y2 = Math.round(y + height);
        for (int i = 0; i < steps; i++) {
            float t = (i + 0.5f) / steps;
            int argb = 0xFF000000 | ColorUtil.palette(t * 0.68f + phase);
            int x1 = Math.round(x + i * stepWidth);
            int x2 = Math.round(x + (i + 1) * stepWidth);
            if (x2 > x1 && y2 > y1) {
                context.fill(x1, y1, x2, y2, argb);
            }
        }
    }

    public static void drawText(DrawContext context, TextRenderer font, String text, float x, float y, int color, boolean shadow) {
        context.drawText(font, text, Math.round(x), Math.round(y), color, shadow);
    }

    public static void drawCenteredText(DrawContext context, TextRenderer font, String text, float centerX, float y, int color, boolean shadow) {
        drawText(context, font, text, centerX - font.getWidth(text) / 2f, y, color, shadow);
    }
}
