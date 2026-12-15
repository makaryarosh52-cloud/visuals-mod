package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import ru.visualsplus.gui.HudRenderer;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.util.ColorUtil;

/**
 * Enables the corner HUD that lists all currently active modules.
 */
public final class HudModule extends Module {
    private final HudRenderer renderer = new HudRenderer();

    public HudModule() {
        super("HUD", "Active module list in the corner", Category.HUD, ColorUtil.GREEN, true);
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        renderer.render(context, MinecraftClient.getInstance());
    }
}
