package ru.visualsplus.module.impl;

import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.NumberSetting;
import ru.visualsplus.util.ColorUtil;

/**
 * Stretches the world projection to a custom aspect ratio (for example 21:9
 * or 4:3) for a wider or taller FOV without changing the HUD layout.
 */
public final class AspectRatio extends Module {
    private final NumberSetting ratio = addSetting(new NumberSetting("Ratio", 1.78f, 0.50f, 3.00f, 0.01f));

    public AspectRatio() {
        super("AspectRatio", "Custom screen aspect ratio and FOV stretch", Category.VISUALS, ColorUtil.PINK, true);
    }

    public float getRatio() {
        return Math.max(0.1f, ratio.getFloat());
    }
}
