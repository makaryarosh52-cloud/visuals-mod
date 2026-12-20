package ru.visualsplus.module.setting;

import java.util.Locale;

/**
 * Floating point slider option clamped to a [min, max] range with a fixed
 * step. The ClickGUI renders it as a smooth track with an exact value label.
 */
public final class SliderSetting extends Setting<Float> {
    private final float min;
    private final float max;
    private final float step;

    public SliderSetting(String name, float defaultValue, float min, float max, float step) {
        super(name, clamp(defaultValue, min, max));
        if (max <= min) {
            throw new IllegalArgumentException("max must be greater than min");
        }
        this.min = min;
        this.max = max;
        this.step = step > 0f ? step : 0.01f;
        setValue(getValue());
    }

    public float getMin() {
        return min;
    }

    public float getMax() {
        return max;
    }

    public float getStep() {
        return step;
    }

    public float getFloat() {
        return getValue();
    }

    public int getInt() {
        return Math.round(getValue());
    }

    public void setFloat(float newValue) {
        setValue(newValue);
    }

    public void setInt(int newValue) {
        setValue((float) newValue);
    }

    /**
     * Position of the value on the slider in the [0, 1] range.
     */
    public float getProgress() {
        return clamp((getValue() - min) / (max - min), 0f, 1f);
    }

    public void setProgress(float progress) {
        float t = clamp(progress, 0f, 1f);
        setValue(min + (max - min) * t);
    }

    @Override
    protected Float sanitize(Float newValue) {
        if (newValue == null || !Float.isFinite(newValue)) {
            return getDefaultValue();
        }
        float clamped = clamp(newValue, min, max);
        if (step > 0f) {
            float steps = Math.round((clamped - min) / step);
            clamped = min + steps * step;
            clamped = clamp(clamped, min, max);
        }
        return clamped;
    }

    @Override
    public String getDisplayValue() {
        float value = getFloat();
        if (step >= 1f) {
            return Integer.toString(Math.round(value));
        }
        if (step >= 0.1f) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }

    @Override
    public String serialize() {
        return String.format(Locale.ROOT, "%.4f", getValue());
    }

    @Override
    public void deserialize(String raw) {
        if (raw == null) {
            return;
        }
        try {
            setValue(Float.parseFloat(raw.trim().replace(',', '.')));
        } catch (NumberFormatException ignored) {
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
