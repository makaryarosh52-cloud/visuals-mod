package ru.visualsplus.module.setting;

import ru.visualsplus.module.Module;

import java.util.Locale;
import java.util.Objects;

/**
 * Base class for every configurable option in Visuals+.
 * <p>
 * A setting may belong to a {@link Module} (the common case) or live in a
 * stand-alone holder such as the ClickGUI menu settings. Values are persisted
 * by {@link ru.visualsplus.config.ConfigSystem}.
 *
 * @param <T> type of the stored value
 */
public abstract class Setting<T> {
    private final String name;
    private final String key;
    private final T defaultValue;
    private Module owner;
    private Runnable changeListener;
    private T value;

    protected Setting(String name, T defaultValue) {
        this.name = name;
        this.key = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String getName() {
        return name;
    }

    public String getStorageKey() {
        return key;
    }

    public T getValue() {
        return value;
    }

    public T getDefaultValue() {
        return defaultValue;
    }

    public boolean isDefault() {
        return Objects.equals(value, defaultValue);
    }

    /**
     * Applies a new value, sanitising and snapping it first. No notification is
     * fired when the sanitised value equals the current one.
     */
    public void setValue(T newValue) {
        T sanitized = sanitize(newValue);
        if (Objects.equals(sanitized, value)) {
            return;
        }
        value = sanitized;
        notifyChanged();
    }

    /**
     * Resets the option back to its default value.
     */
    public void reset() {
        setValue(defaultValue);
    }

    public void attach(Module module) {
        this.owner = module;
    }

    /**
     * Registers an extra callback fired after every change. Used by menu
     * settings that do not belong to a module.
     */
    public void setChangeListener(Runnable listener) {
        this.changeListener = listener;
    }

    protected void notifyChanged() {
        if (owner != null) {
            owner.onSettingChanged();
        }
        if (changeListener != null) {
            changeListener.run();
        }
    }

    /**
     * Clamps or normalises a raw value. Implementations must never return
     * {@code null} unless the default value itself is {@code null}.
     */
    protected abstract T sanitize(T newValue);

    public abstract String getDisplayValue();

    public abstract String serialize();

    public abstract void deserialize(String value);
}
