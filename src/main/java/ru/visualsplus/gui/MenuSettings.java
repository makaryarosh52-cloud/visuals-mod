package ru.visualsplus.gui;

import org.lwjgl.glfw.GLFW;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.KeybindSetting;
import ru.visualsplus.module.setting.Setting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.module.setting.ToggleSetting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Global ClickGUI options (the gear button in the top-right corner of the
 * menu). Persisted by {@link ru.visualsplus.config.ConfigSystem} under the
 * {@code "menu"} key.
 */
public final class MenuSettings {
    private static final MenuSettings INSTANCE = new MenuSettings();

    public final ToggleSetting newYearTheme = new ToggleSetting("NewYearTheme", true);
    public final SliderSetting snowDensity = new SliderSetting("Snow Density", 55f, 0f, 100f, 1f);
    public final ToggleSetting animations = new ToggleSetting("Animations", true);
    public final ToggleSetting backgroundBlur = new ToggleSetting("Background Blur", true);
    public final ColorSetting accent = new ColorSetting("Menu Accent", 0x7C5CFF);
    public final KeybindSetting menuKey = new KeybindSetting("Menu Key", GLFW.GLFW_KEY_RIGHT_SHIFT);

    private final List<Setting<?>> settings;

    private MenuSettings() {
        List<Setting<?>> list = new ArrayList<>();
        list.add(newYearTheme);
        list.add(snowDensity);
        list.add(animations);
        list.add(backgroundBlur);
        list.add(accent);
        list.add(menuKey);
        for (Setting<?> setting : list) {
            setting.setChangeListener(ModuleManager::markDirty);
        }
        this.settings = Collections.unmodifiableList(list);
    }

    public static MenuSettings get() {
        return INSTANCE;
    }

    public List<Setting<?>> getSettings() {
        return settings;
    }
}
