package ru.visualsplus.util;

/**
 * Small colour helpers shared by the 2D interface and the 3D world renderers.
 */
public final class ColorUtil {
    public static final int CYAN = 0x35E7FF;
    public static final int VIOLET = 0x8B5CFF;
    public static final int PINK = 0xFF5FD0;
    public static final int GREEN = 0x5CFFB0;

    private ColorUtil() {
    }

    /**
     * Cyclic three-stop palette: cyan -> violet -> pink -> cyan.
     * Returns an RGB value without alpha.
     */
    public static int palette(float t) {
        t = t - (float) Math.floor(t);
        if (t < 1f / 3f) {
            return lerpRgb(CYAN, VIOLET, smooth(t * 3f));
        }
        if (t < 2f / 3f) {
            return lerpRgb(VIOLET, PINK, smooth((t - 1f / 3f) * 3f));
        }
        return lerpRgb(PINK, CYAN, smooth((t - 2f / 3f) * 3f));
    }

    public static int lerpRgb(int rgbA, int rgbB, float t) {
        t = clamp01(t);
        int r = lerpChannel((rgbA >> 16) & 0xFF, (rgbB >> 16) & 0xFF, t);
        int g = lerpChannel((rgbA >> 8) & 0xFF, (rgbB >> 8) & 0xFF, t);
        int b = lerpChannel(rgbA & 0xFF, rgbB & 0xFF, t);
        return (r << 16) | (g << 8) | b;
    }

    public static int lerpColor(int argbA, int argbB, float t) {
        t = clamp01(t);
        int a = lerpChannel((argbA >>> 24) & 0xFF, (argbB >>> 24) & 0xFF, t);
        int r = lerpChannel((argbA >> 16) & 0xFF, (argbB >> 16) & 0xFF, t);
        int g = lerpChannel((argbA >> 8) & 0xFF, (argbB >> 8) & 0xFF, t);
        int b = lerpChannel(argbA & 0xFF, argbB & 0xFF, t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int withAlpha(int argb, float alphaMultiplier) {
        int alpha = (int) (((argb >>> 24) & 0xFF) * clamp01(alphaMultiplier));
        return (alpha << 24) | (argb & 0xFFFFFF);
    }

    public static int opaque(int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }

    public static int argb(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);
    }

    public static int hsvToRgb(float hue, float saturation, float value) {
        hue = hue - (float) Math.floor(hue);
        saturation = clamp01(saturation);
        value = clamp01(value);
        float h = hue * 6f;
        int sector = (int) Math.floor(h);
        float f = h - sector;
        float p = value * (1f - saturation);
        float q = value * (1f - saturation * f);
        float t = value * (1f - saturation * (1f - f));
        float r;
        float g;
        float b;
        switch (sector % 6) {
            case 0 -> { r = value; g = t; b = p; }
            case 1 -> { r = q; g = value; b = p; }
            case 2 -> { r = p; g = value; b = t; }
            case 3 -> { r = p; g = q; b = value; }
            case 4 -> { r = t; g = p; b = value; }
            default -> { r = value; g = p; b = q; }
        }
        return (Math.round(r * 255f) << 16) | (Math.round(g * 255f) << 8) | Math.round(b * 255f);
    }

    /**
     * Rotates the hue of an RGB colour by {@code delta} (0..1 = full wheel)
     * while keeping its saturation and brightness.
     */
    public static int shiftHue(int rgb, float delta) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float chroma = max - min;
        if (chroma < 0.0001f) {
            return rgb & 0xFFFFFF;
        }
        float hue;
        if (max == r) {
            hue = ((g - b) / chroma) % 6f;
        } else if (max == g) {
            hue = (b - r) / chroma + 2f;
        } else {
            hue = (r - g) / chroma + 4f;
        }
        hue /= 6f;
        if (hue < 0f) {
            hue += 1f;
        }
        float saturation = chroma / max;
        return hsvToRgb(hue + delta, saturation, max);
    }

    /**
     * Returns the hue (0..1) of an RGB colour, used by the ClickGUI hue strip.
     */
    public static float rgbToHue(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        int delta = max - min;
        if (delta == 0) {
            return 0f;
        }
        float hue;
        if (max == r) {
            hue = ((g - b) / (float) delta) / 6f;
        } else if (max == g) {
            hue = (2f + (b - r) / (float) delta) / 6f;
        } else {
            hue = (4f + (r - g) / (float) delta) / 6f;
        }
        return hue - (float) Math.floor(hue);
    }

    public static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    private static int lerpChannel(int a, int b, float t) {
        return Math.round(a + (b - a) * clamp01(t));
    }
}
