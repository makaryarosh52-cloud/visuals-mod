package ru.visualsplus.module.setting;

import ru.visualsplus.util.ColorUtil;

import java.util.Locale;

/**
 * RGB colour option with a small set of curated presets and an optional
 * animated rainbow mode. Modules should read {@link #getColor()} so that the
 * rainbow toggle is respected everywhere.
 */
public final class ColorSetting extends Setting<Integer> {
    /**
     * Curated palette shown as swatches in the ClickGUI.
     */
    private static final int[] PRESETS = {
            ColorUtil.CYAN,
            ColorUtil.GREEN,
            ColorUtil.PINK,
            ColorUtil.VIOLET,
            0xFFC857,
            0xFF7A59,
            0x5A9BFF,
            0xF2F5FA
    };

    private static final long RAINBOW_PERIOD_MS = 6000L;

    private final float rainbowPhase;
    private boolean rainbow;

    public ColorSetting(String name, int defaultRgb) {
        super(name, defaultRgb & 0xFFFFFF);
        this.rainbowPhase = (Math.abs(name.hashCode()) % 1000) / 1000f;
    }

    public static int[] presets() {
        return PRESETS.clone();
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
     * Resolved colour used for rendering: either the stored colour or a
     * smoothly cycling hue when rainbow mode is active.
     */
    public int getColor() {
        if (!rainbow) {
            return getRgb();
        }
        float time = (System.currentTimeMillis() % RAINBOW_PERIOD_MS) / (float) RAINBOW_PERIOD_MS;
        return ColorUtil.hsvToRgb(time + rainbowPhase, 0.8f, 1f);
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
        String hex = String.format(Locale.ROOT, "#%06X", getRgb());
        return rainbow ? "rainbow:" + hex : hex;
    }

    @Override
    public void deserialize(String value) {
        if (value == null) {
            return;
        }
        String cleaned = value.trim();
        if (cleaned.regionMatches(true, 0, "rainbow", 0, 7)) {
            rainbow = true;
            cleaned = cleaned.substring(7);
            if (cleaned.startsWith(":")) {
                cleaned = cleaned.substring(1);
            }
        } else {
            rainbow = false;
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
            setRgb(Integer.parseInt(cleaned, 16));
        } catch (NumberFormatException ignored) {
        }
    }
}
