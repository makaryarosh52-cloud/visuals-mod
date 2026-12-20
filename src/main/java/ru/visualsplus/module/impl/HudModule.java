package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import ru.visualsplus.config.ConfigSystem;
import ru.visualsplus.gui.ClickGuiScreen;
import ru.visualsplus.gui.HudElement;
import ru.visualsplus.gui.HudRenderer;
import ru.visualsplus.gui.MenuSettings;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ColorUtil;

/**
 * Enables the corner HUD that lists all currently active modules. It can be
 * dragged to any position and resized (0.5x - 2.5x) from the ClickGUI HUD
 * editor.
 */
public final class HudModule extends Module implements HudElement {
    public static final String HUD_ID = "HUD";
    public static final String POSITION_TOP_LEFT = "Top Left";
    public static final String POSITION_TOP_RIGHT = "Top Right";
    public static final String POSITION_BOTTOM_LEFT = "Bottom Left";
    public static final String POSITION_BOTTOM_RIGHT = "Bottom Right";
    public static final String POSITION_CUSTOM = "Custom";
    public static final String SORT_DEFAULT = "Default";
    public static final String SORT_ALPHABETICAL = "A-Z";

    private static final int MARGIN = 10;

    private final ModeSetting positionSetting = addSetting(new ModeSetting(
            "Position",
            POSITION_TOP_RIGHT,
            POSITION_TOP_LEFT,
            POSITION_TOP_RIGHT,
            POSITION_BOTTOM_LEFT,
            POSITION_BOTTOM_RIGHT,
            POSITION_CUSTOM));
    private final ModeSetting sortSetting = addSetting(new ModeSetting(
            "Sort", SORT_DEFAULT, SORT_DEFAULT, SORT_ALPHABETICAL));
    private final SliderSetting opacitySetting = addSetting(new SliderSetting("Opacity", 1f, 0.3f, 1f, 0.05f));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Scale", 1f, 0.5f, 2.5f, 0.05f));
    private final ColorSetting accentSetting = addSetting(new ColorSetting("Accent", ColorUtil.CYAN));

    private final HudRenderer renderer = new HudRenderer();

    public HudModule() {
        super("HUD", "Active module list in the corner", Category.HUD, ColorUtil.GREEN, true);
    }

    @Override
    public String getHudId() {
        return HUD_ID;
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.currentScreen instanceof ClickGuiScreen) {
            return;
        }
        renderer.render(
                context,
                client,
                positionSetting.getMode(),
                sortSetting.is(SORT_ALPHABETICAL),
                opacitySetting.getFloat(),
                accentSetting.getColor(),
                getHudScale(),
                MenuSettings.get().newYearTheme.get(),
                false);
    }

    @Override
    public void renderHudPreview(DrawContext context, MinecraftClient client) {
        if (client == null) {
            return;
        }
        renderer.render(
                context,
                client,
                positionSetting.getMode(),
                sortSetting.is(SORT_ALPHABETICAL),
                opacitySetting.getFloat(),
                accentSetting.getColor(),
                getHudScale(),
                MenuSettings.get().newYearTheme.get(),
                true);
    }

    @Override
    public int[] getHudBounds(int screenWidth, int screenHeight) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return new int[]{2, 2, 1, 1};
        }
        int[] metrics = HudRenderer.measure(client, screenWidth, screenHeight,
                getHudScale(), sortSetting.is(SORT_ALPHABETICAL));
        int scaledWidth = metrics[2];
        int scaledHeight = metrics[3];
        int[] resolved = resolveCurrentPosition(screenWidth, screenHeight, scaledWidth, scaledHeight);
        return new int[]{resolved[0], resolved[1], scaledWidth, scaledHeight};
    }

    private int[] resolveCurrentPosition(int screenWidth, int screenHeight, int scaledWidth, int scaledHeight) {
        String position = positionSetting.getMode();
        if (POSITION_CUSTOM.equals(position)) {
            float defaultX = screenWidth - MARGIN - scaledWidth;
            float defaultY = MARGIN;
            float[] stored = ConfigSystem.getHudPosition(HUD_ID, defaultX, defaultY, false);
            return HudRenderer.resolvePosition(position, screenWidth, screenHeight, scaledWidth, scaledHeight,
                    stored[0], stored[1]);
        }
        return HudRenderer.resolvePosition(position, screenWidth, screenHeight, scaledWidth, scaledHeight,
                0f, 0f);
    }

    @Override
    public void setHudTopLeft(int left, int top, int screenWidth, int screenHeight) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        int[] metrics = HudRenderer.measure(client, screenWidth, screenHeight,
                getHudScale(), sortSetting.is(SORT_ALPHABETICAL));
        int scaledWidth = metrics[2];
        int scaledHeight = metrics[3];
        int maxX = Math.max(2, screenWidth - scaledWidth - 2);
        int maxY = Math.max(2, screenHeight - scaledHeight - 2);
        int x = Math.max(2, Math.min(maxX, left));
        int y = Math.max(2, Math.min(maxY, top));
        if (!POSITION_CUSTOM.equals(positionSetting.getMode())) {
            positionSetting.setMode(POSITION_CUSTOM);
        }
        ConfigSystem.setHudPosition(HUD_ID, x, y);
        onSettingChanged();
    }

    @Override
    public float getHudScale() {
        return scaleSetting.getFloat();
    }

    @Override
    public void setHudScale(float scale) {
        scaleSetting.setFloat(scale);
    }
}
