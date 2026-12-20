package ru.visualsplus.module.setting;

import ru.visualsplus.util.ColorUtil;

import java.util.Locale;
import java.util.Objects;

/**
 * Colour option with alpha support, a curated palette of regular and winter
 * presets, a hue slider, an opacity slider and an animated rainbow mode.
 * Modules should read {@link #getColor()} or {@link #getArgb()} so the rainbow
 * toggle is respected everywhere.
 */
public final class ColorSetting extends Setting<Integer> {
    /**
     * Curated palette shown as swatches in the ClickGUI. The second half of the
     * list holds the winter / new-year presets.
     */
    private static final int[] PRESETS = {
            ColorUtil.CYAN,
            ColorUtil.GREEN,
            ColorUtil.PINK,
            ColorUtil.VIOLET,
            0xFFC857,
            0xFF7A59,
            0x5A9BFF,
            0xF2F5FA,
            // Winter palette.
            0x7C5CFF,
            0xA8E6FF,
            0xEAF6FF,
            0x6F8CFF,
            0x9B7BFF,
            0x4FD1FF,
            0xBFD9FF,
            0xFFFFFF
    };

    public static final int PRESET_COUNT = PRESETS.length;
    public static final int WINTER_PRESET_START = 8;

    private static final long RAINBOW_PERIOD_MS = 6000L;

    private final float rainbowPhase;
    private boolean rainbow;
    private int alpha;

    public ColorSetting(String name, int defaultRgb) {
        super(name, defaultRgb & 0xFFFFFF);
        this.rainbowPhase = (Math.abs(name.hashCode()) % 1000) / 1000f;
        this.alpha = 255;
    }

    public static int[] presets() {
        return PRESETS.clone();
    }

    public static int[] winterPresets() {
        int[] winter = new int[PRESETS.length - WINTER_PRESET_START];
        System.arraycopy(PRESETS, WINTER_PRESET_START, winter, 0, winter.length);
        return winter;
    }

    /**
     * The stored base colour without the rainbow animation applied.
     */
    public int getRgb() {
        return getValue();
    }

    public void setRgb(int newRgb) {
        setValue(newRgb & 0xFFFFFF);
    }

    public int getAlpha() {
        return alpha;
    }

    public void setAlpha(int newAlpha) {
        int clamped = Math.max(0, Math.min(255, newAlpha));
        if (this.alpha == clamped) {
            return;
        }
        this.alpha = clamped;
        notifyChanged();
    }

    public float getAlphaProgress() {
        return alpha / 255f;
    }

    public void setAlphaProgress(float progress) {
        setAlpha(Math.round(ColorUtil.clamp01(progress) * 255f));
    }

    public boolean isRainbow() {
        return rainbow;
    }

    public void setRainbow(boolean enabled) {
        if (this.rainbow == enabled) {
            return;
        }
        this.rainbow = enabled;
        notifyChanged();
    }

    public void toggleRainbow() {
        setRainbow(!rainbow);
    }

    /**
     * Resolved RGB colour used for rendering: either the stored colour or a
     * smoothly cycling hue when rainbow mode is active.
     */
    public int getColor() {
        if (!rainbow) {
            return getRgb();
        }
        float time = (System.currentTimeMillis() % RAINBOW_PERIOD_MS) / (float) RAINBOW_PERIOD_MS;
        return ColorUtil.hsvToRgb(time + rainbowPhase, 0.8f, 1f);
    }

    /**
     * Resolved ARGB colour including the configured alpha.
     */
    public int getArgb() {
        return ColorUtil.argb(getColor(), alpha);
    }

    public void setHue(float hue) {
        setRainbow(false);
        setRgb(ColorUtil.hsvToRgb(hue, 0.82f, 1f));
    }

    public float getHue() {
        return ColorUtil.rgbToHue(getRgb());
    }

    public void applyPreset(int presetRgb) {
        setRainbow(false);
        setRgb(presetRgb);
    }

    public int getPresetRgb(int index) {
        return PRESETS[Math.floorMod(index, PRESETS.length)];
    }

    /**
     * Applies a preset keeping the currently configured opacity.
     */
    public void applyPresetKeepingAlpha(int presetRgb) {
        setRainbow(false);
        setRgb(presetRgb);
    }

    @Override
    protected Integer sanitize(Integer newValue) {
        if (newValue == null) {
            return getDefaultValue();
        }
        return newValue & 0xFFFFFF;
    }

    @Override
    public String getDisplayValue() {
        return rainbow ? "Rainbow" : String.format(Locale.ROOT, "#%06X", getRgb());
    }

    @Override
    public String serialize() {
        String hex = String.format(Locale.ROOT, "#%06X%02X", getRgb(), alpha);
        return rainbow ? "rainbow:" + hex : hex;
    }

    @Override
    public boolean isDefault() {
        return Objects.equals(getValue(), getDefaultValue()) && alpha == 255 && !rainbow;
    }

    @Override
    public void reset() {
        int defaultRgb = getDefaultValue();
        boolean rgbChanged = !Objects.equals(getValue(), defaultRgb);
        boolean extraChanged = alpha != 255 || rainbow;
        alpha = 255;
        rainbow = false;
        if (rgbChanged) {
            setValue(defaultRgb);
        } else if (extraChanged) {
            notifyChanged();
        }
    }

    @Override
    public void deserialize(String value) {
        if (value == null) {
            return;
        }
        String cleaned = value.trim();
        boolean newRainbow = false;
        if (cleaned.regionMatches(true, 0, "rainbow", 0, 7)) {
            newRainbow = true;
            cleaned = cleaned.substring(7);
            if (cleaned.startsWith(":")) {
                cleaned = cleaned.substring(1);
            }
        }
        if (cleaned.startsWith("#")) {
            cleaned = cleaned.substring(1);
        } else if (cleaned.startsWith("0x") || cleaned.startsWith("0X")) {
            cleaned = cleaned.substring(2);
        }
        if (cleaned.isEmpty()) {
            return;
        }
        try {
            int rgb;
            int newAlpha = alpha;
            if (cleaned.length() == 8) {
                // RRGGBBAA
                rgb = Integer.parseInt(cleaned.substring(0, 6), 16) & 0xFFFFFF;
                newAlpha = Integer.parseInt(cleaned.substring(6, 8), 16);
            } else {
                rgb = Integer.parseInt(cleaned, 16) & 0xFFFFFF;
            }
            boolean rgbChanged = !Objects.equals(getValue(), rgb);
            boolean extraChanged = alpha != newAlpha || rainbow != newRainbow;
            alpha = newAlpha;
            rainbow = newRainbow;
            if (rgbChanged) {
                setValue(rgb);
            } else if (extraChanged) {
                notifyChanged();
            }
        } catch (NumberFormatException ignored) {
        }
    }
}
