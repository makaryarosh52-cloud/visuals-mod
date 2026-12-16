package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import ru.visualsplus.gui.HudRenderer;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.NumberSetting;
import ru.visualsplus.util.ColorUtil;

/**
 * Enables the corner HUD that lists all currently active modules.
 */
public final class HudModule extends Module {
    public static final String POSITION_TOP_LEFT = "Top Left";
    public static final String POSITION_TOP_RIGHT = "Top Right";
    public static final String POSITION_BOTTOM_LEFT = "Bottom Left";
    public static final String POSITION_BOTTOM_RIGHT = "Bottom Right";
    public static final String SORT_DEFAULT = "Default";
    public static final String SORT_ALPHABETICAL = "A-Z";

    private final ModeSetting positionSetting = addSetting(new ModeSetting(
            "Position",
            POSITION_TOP_RIGHT,
            POSITION_TOP_LEFT,
            POSITION_TOP_RIGHT,
            POSITION_BOTTOM_LEFT,
            POSITION_BOTTOM_RIGHT));
    private final ModeSetting sortSetting = addSetting(new ModeSetting(
            "Sort", SORT_DEFAULT, SORT_DEFAULT, SORT_ALPHABETICAL));
    private final NumberSetting opacitySetting = addSetting(new NumberSetting("Opacity", 1f, 0.3f, 1f, 0.05f));
    private final ColorSetting accentSetting = addSetting(new ColorSetting("Accent", ColorUtil.CYAN));

    private final HudRenderer renderer = new HudRenderer();

    public HudModule() {
        super("HUD", "Active module list in the corner", Category.HUD, ColorUtil.GREEN, true);
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        renderer.render(
                context,
                MinecraftClient.getInstance(),
                positionSetting.getMode(),
                sortSetting.is(SORT_ALPHABETICAL),
                opacitySetting.getFloat(),
                accentSetting.getColor());
    }
}
