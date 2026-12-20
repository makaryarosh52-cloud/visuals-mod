package ru.visualsplus.module;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import ru.visualsplus.module.setting.Setting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Base class for every toggleable feature of the mod.
 */
public abstract class Module {
    private final String name;
    private final String description;
    private final Category category;
    private final int accentRgb;
    private final List<Setting<?>> settings = new ArrayList<>();
    private boolean enabled;
    private int bindKey = -1;

    protected Module(String name, String description, Category category, int accentRgb, boolean enabledByDefault) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.accentRgb = accentRgb & 0xFFFFFF;
        this.enabled = enabledByDefault;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public int getAccentColor() {
        return 0xFF000000 | accentRgb;
    }

    public int getAccentRgb() {
        return accentRgb;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void toggle() {
        setEnabled(!enabled);
    }

    public void setEnabled(boolean value) {
        if (this.enabled == value) {
            return;
        }
        this.enabled = value;
        if (value) {
            onEnable();
        } else {
            onDisable();
        }
        ModuleManager.onModuleStateChanged();
    }

    /**
     * Optional GLFW key code bound to this module, or {@code -1} when unbound.
     * Persisted by the config system.
     */
    public int getBindKey() {
        return bindKey;
    }

    public void setBindKey(int key) {
        int sanitized = key < 0 ? -1 : key;
        if (this.bindKey == sanitized) {
            return;
        }
        this.bindKey = sanitized;
        onSettingChanged();
    }

    /**
     * Identifier under which this module's HUD position/scale are stored, or
     * {@code null} when the module is not a movable HUD element.
     */
    public String getHudId() {
        return null;
    }

    public List<Setting<?>> getSettings() {
        return Collections.unmodifiableList(settings);
    }

    public boolean hasSettings() {
        return !settings.isEmpty();
    }

    protected <T extends Setting<?>> T addSetting(T setting) {
        setting.attach(this);
        settings.add(setting);
        return setting;
    }

    /**
     * Called by settings after a user edit. Saves are debounced by
     * {@link ModuleManager} so dragging a slider does not hammer the disk.
     */
    public void onSettingChanged() {
        ModuleManager.onSettingChanged();
    }

    protected void onEnable() {
    }

    protected void onDisable() {
    }

    public void onTick(MinecraftClient client) {
    }

    public void onWorldRender(WorldRenderContext context) {
    }

    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
    }
}
