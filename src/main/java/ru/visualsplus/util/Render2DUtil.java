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
     * Begins a scaled local drawing space anchored at ({@code x}, {@code y}).
     * All subsequent coordinates are interpreted in unscaled logical units and
     * are scaled around that anchor, so both shapes and text grow together and
     * stay pixel-aligned at any HUD scale.
     *
     * @return {@code true} if the matrix stack was pushed and {@link #endScaled}
     *         must be called
     */
    public static boolean beginScaled(DrawContext context, float x, float y, float scale) {
        if (!ClientCompat.pushMatrix(context)) {
            return false;
        }
        float safeScale = scale > 0.001f && Float.isFinite(scale) ? scale : 1f;
        ClientCompat.translateMatrix(context, x, y, 0f);
        ClientCompat.scaleMatrix(context, safeScale, safeScale, 1f);
        return true;
    }

    public static void endScaled(DrawContext context) {
        ClientCompat.popMatrix(context);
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
     * Draws a rounded shape with a horizontal colour gradient from
     * {@code leftColor} to {@code rightColor}.
     */
    public static void fillRoundedGradient(DrawContext context, float x, float y, float width, float height,
                                           float radius, int leftColor, int rightColor) {
        if (width <= 0f || height <= 0f) {
            return;
        }
        int xi = Math.round(x);
        int yi = Math.round(y);
        int wi = Math.max(1, Math.round(width));
        int hi = Math.max(1, Math.round(height));
        int r = Math.max(0, Math.min(Math.round(radius), Math.min(wi, hi) / 2));
        double radiusSq = (double) r * r;
        for (int column = 0; column < wi; column++) {
            int inset = 0;
            if (r > 0) {
                if (column < r) {
                    double dx = r - column - 0.5;
                    inset = r - (int) Math.round(Math.sqrt(Math.max(0.0, radiusSq - dx * dx)));
                } else if (column >= wi - r) {
                    double dx = column - (wi - r) + 0.5;
                    inset = r - (int) Math.round(Math.sqrt(Math.max(0.0, radiusSq - dx * dx)));
                }
            }
            int color = ColorUtil.lerpColor(leftColor, rightColor, (column + 0.5f) / wi);
            if (inset == 0) {
                context.fill(xi + column, yi, xi + column + 1, yi + hi, color);
            } else if (hi - inset * 2 > 0) {
                context.fill(xi + column, yi + inset, xi + column + 1, yi + hi - inset, color);
            }
        }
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
