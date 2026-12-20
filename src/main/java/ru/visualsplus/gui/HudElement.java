package ru.visualsplus.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Implemented by modules that render a movable / resizable HUD element.
 * The ClickGUI uses this contract to draw previews, drag elements around and
 * resize them with the mouse wheel.
 */
public interface HudElement {
    /**
     * Stable identifier used to persist the element position.
     */
    String getHudId();

    /**
     * Returns {x, y, width, height} of the element in scaled GUI coordinates,
     * already taking the configured scale into account.
     */
    int[] getHudBounds(int screenWidth, int screenHeight);

    /**
     * Moves the element so that its scaled top-left corner sits at the given
     * screen position. Implementations clamp the coordinates themselves.
     */
    void setHudTopLeft(int left, int top, int screenWidth, int screenHeight);

    float getHudScale();

    void setHudScale(float scale);

    /**
     * Draws the editor preview while the ClickGUI is open.
     */
    void renderHudPreview(DrawContext context, MinecraftClient client);

    default boolean isHudDraggable() {
        return true;
    }
}
