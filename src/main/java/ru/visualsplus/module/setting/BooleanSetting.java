package ru.visualsplus.module.setting;

/**
 * Simple on/off option persisted as {@code true} or {@code false}.
 */
public final class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String name, boolean defaultValue) {
        super(name, defaultValue);
    }

    public boolean get() {
        return Boolean.TRUE.equals(getValue());
    }

    public void toggle() {
        setValue(!get());
    }

    @Override
    protected Boolean sanitize(Boolean newValue) {
        return newValue != null ? newValue : getDefaultValue();
    }

    @Override
    public String getDisplayValue() {
        return get() ? "ON" : "OFF";
    }

    @Override
    public String serialize() {
        return Boolean.toString(get());
    }

    @Override
    public void deserialize(String raw) {
        if (raw == null) {
            return;
        }
        String value = raw.trim();
        if (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false")) {
            setValue(Boolean.parseBoolean(value));
        }
    }
}
