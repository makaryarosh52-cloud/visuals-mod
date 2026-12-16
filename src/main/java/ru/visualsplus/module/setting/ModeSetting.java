package ru.visualsplus.module.setting;

/**
 * Enum-like option that cycles through a fixed list of modes.
 */
public final class ModeSetting extends Setting<String> {
    private final String[] modes;

    public ModeSetting(String name, String defaultMode, String... modes) {
        super(name, defaultMode);
        if (modes == null || modes.length == 0) {
            throw new IllegalArgumentException("ModeSetting requires at least one mode");
        }
        this.modes = modes.clone();
        setValue(defaultMode);
    }

    public String getMode() {
        return getValue();
    }

    public void setMode(String mode) {
        setValue(mode);
    }

    public int getIndex() {
        String current = getValue();
        for (int i = 0; i < modes.length; i++) {
            if (modes[i].equalsIgnoreCase(current)) {
                return i;
            }
        }
        return 0;
    }

    public String[] getModes() {
        return modes.clone();
    }

    public void setIndex(int newIndex) {
        setValue(modes[Math.floorMod(newIndex, modes.length)]);
    }

    public void cycle(int delta) {
        setIndex(getIndex() + delta);
    }

    public void next() {
        cycle(1);
    }

    public void previous() {
        cycle(-1);
    }

    public boolean is(String mode) {
        return mode != null && mode.equalsIgnoreCase(getValue());
    }

    @Override
    protected String sanitize(String newValue) {
        if (newValue != null) {
            for (String mode : modes) {
                if (mode.equalsIgnoreCase(newValue)) {
                    return mode;
                }
            }
        }
        String fallback = getDefaultValue();
        if (fallback != null) {
            for (String mode : modes) {
                if (mode.equalsIgnoreCase(fallback)) {
                    return mode;
                }
            }
        }
        return modes[0];
    }

    @Override
    public String getDisplayValue() {
        return getValue();
    }

    @Override
    public String serialize() {
        return getValue();
    }

    @Override
    public void deserialize(String value) {
        if (value != null) {
            setValue(value.trim());
        }
    }
}
