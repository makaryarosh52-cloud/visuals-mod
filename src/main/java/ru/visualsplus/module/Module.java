package ru.visualsplus.module;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

/**
 * Base class for every toggleable feature of the mod.
 */
public abstract class Module {
    private final String name;
    private final String description;
    private final Category category;
    private final int accentRgb;
    private boolean enabled;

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
     * Applies a persisted value without writing the config back.
     */
    void applyConfig(boolean value) {
        if (this.enabled == value) {
            return;
        }
        this.enabled = value;
        if (value) {
            onEnable();
        } else {
            onDisable();
        }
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
