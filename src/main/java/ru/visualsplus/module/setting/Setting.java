package ru.visualsplus.module.setting;

import ru.visualsplus.module.Module;

import java.util.Locale;
import java.util.Objects;

/**
 * Base class for every configurable module option.
 * Values are persisted by {@link ru.visualsplus.module.ModuleManager}.
 *
 * @param <T> type of the stored value
 */
public abstract class Setting<T> {
    private final String name;
    private final String key;
    private final T defaultValue;
    private Module owner;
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

    public String getKey() {
        return key;
    }

    public T getValue() {
        return value;
    }

    public T getDefaultValue() {
        return defaultValue;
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

    public void attach(Module module) {
        this.owner = module;
    }

    protected void notifyChanged() {
        if (owner != null) {
            owner.onSettingChanged();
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
