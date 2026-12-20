package ru.visualsplus.module.impl;

import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ColorUtil;

/**
 * Stretches the world projection to a custom aspect ratio (for example 21:9
 * or 4:3) for a wider or taller FOV without changing the HUD layout.
 */
public final class AspectRatio extends Module {
    private final SliderSetting ratio = addSetting(new SliderSetting("Ratio", 1.78f, 1.00f, 2.50f, 0.01f));

    public AspectRatio() {
        super("AspectRatio", "Custom screen aspect ratio and FOV stretch (1.0 - 2.5)", Category.UTILITIES, ColorUtil.PINK, true);
    }

    public float getRatio() {
        return Math.max(1.0f, Math.min(2.5f, ratio.getFloat()));
    }
}
