package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import ru.visualsplus.config.ConfigSystem;
import ru.visualsplus.gui.ClickGuiScreen;
import ru.visualsplus.gui.HudElement;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

/**
 * Translucent inventory card: armour slots, the main inventory grid and the
 * hotbar. Its position can be changed by dragging the preview in the ClickGUI
 * and its size scales together with all bounds calculations.
 */
public final class InventoryHUD extends Module implements HudElement {
    public static final String HUD_ID = "InventoryHUD";
    private static final float DEFAULT_X = 0.80f;
    private static final float DEFAULT_Y = 0.66f;

    private static final int SLOT = 21;
    private static final int PAD = 7;
    private static final int TITLE = 13;
    private static final int ARMOR_GAP = 4;
    private static final int HOTBAR_GAP = 2;
    private static final String[] ARMOR_GLYPHS = {"H", "C", "L", "B"};

    private final ColorSetting accentSetting = addSetting(new ColorSetting("Accent", ColorUtil.GREEN));
    private final SliderSetting opacitySetting = addSetting(new SliderSetting("Opacity", 0.72f, 0.25f, 0.95f, 0.01f));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Scale", 1.0f, 0.5f, 2.5f, 0.05f));
    private final ModeSetting layoutSetting = addSetting(new ModeSetting(
            "Layout", "Full", "Full", "Inventory", "Hotbar"));

    public InventoryHUD() {
        super("InventoryHUD", "Translucent inventory and armour HUD block", Category.HUD, ColorUtil.GREEN, true);
    }

    @Override
    public String getHudId() {
        return HUD_ID;
    }

    @Override
    public float getHudScale() {
        return scaleSetting.getFloat();
    }

    @Override
    public void setHudScale(float scale) {
        scaleSetting.setFloat(scale);
    }

    private boolean isFull() {
        return layoutSetting.is("Full");
    }

    private boolean isHotbarOnly() {
        return layoutSetting.is("Hotbar");
    }

    /**
     * Unscaled logical width of the card (the whole card is drawn inside a
     * matrix scaled by {@link #getHudScale()}).
     */
    public int getHudWidth() {
        int width = PAD * 2 + SLOT * 9;
        if (isFull()) {
            width += SLOT + ARMOR_GAP;
        }
        return width;
    }

    /**
     * Unscaled logical height of the card.
     */
    public int getHudHeight() {
        int gridHeight = isHotbarOnly() ? SLOT : SLOT * 3 + HOTBAR_GAP + SLOT;
        return PAD * 2 + TITLE + gridHeight;
    }

    public int getScaledHudWidth() {
        float scale = safeScale();
        return Math.max(1, Math.round(getHudWidth() * scale));
    }

    public int getScaledHudHeight() {
        float scale = safeScale();
        return Math.max(1, Math.round(getHudHeight() * scale));
    }

    private float safeScale() {
        float scale = scaleSetting.getFloat();
        return Float.isFinite(scale) && scale > 0.01f ? scale : 1f;
    }

    /**
     * Returns {x, y, width, height} in scaled GUI coordinates. Positions saved
     * by older versions as 0..1 fractions are still honored; new drags store
     * absolute GUI coordinates so resizing the Scale never shifts the widget
     * unexpectedly.
     */
    @Override
    public int[] getHudBounds(int screenWidth, int screenHeight) {
        int scaledWidth = getScaledHudWidth();
        int scaledHeight = getScaledHudHeight();
        float[] stored = ConfigSystem.getHudPosition(HUD_ID, DEFAULT_X, DEFAULT_Y, true);
        boolean normalized = ConfigSystem.isHudNormalized(HUD_ID);
        int travelX = Math.max(0, screenWidth - scaledWidth);
        int travelY = Math.max(0, screenHeight - scaledHeight);
        int x;
        int y;
        if (normalized) {
            x = Math.round(ColorUtil.clamp01(stored[0]) * travelX);
            y = Math.round(ColorUtil.clamp01(stored[1]) * travelY);
        } else {
            x = Math.max(0, Math.min(travelX, Math.round(stored[0])));
            y = Math.max(0, Math.min(travelY, Math.round(stored[1])));
        }
        return new int[]{x, y, scaledWidth, scaledHeight};
    }

    @Override
    public void setHudTopLeft(int left, int top, int screenWidth, int screenHeight) {
        int scaledWidth = getScaledHudWidth();
        int scaledHeight = getScaledHudHeight();
        int travelX = Math.max(0, screenWidth - scaledWidth);
        int travelY = Math.max(0, screenHeight - scaledHeight);
        int clampedLeft = Math.max(0, Math.min(travelX, left));
        int clampedTop = Math.max(0, Math.min(travelY, top));
        ConfigSystem.setHudPosition(HUD_ID, clampedLeft, clampedTop);
        onSettingChanged();
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        if (client.currentScreen instanceof ClickGuiScreen) {
            return;
        }
        renderHud(context, client, false);
    }

    @Override
    public void renderHudPreview(DrawContext context, MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            return;
        }
        renderHud(context, client, true);
    }

    private void renderHud(DrawContext context, MinecraftClient client, boolean preview) {
        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();
        int[] bounds = getHudBounds(screenWidth, screenHeight);
        float scale = safeScale();
        boolean pushed = Render2DUtil.beginScaled(context, bounds[0], bounds[1], scale);
        float x = pushed ? 0f : bounds[0];
        float y = pushed ? 0f : bounds[1];
        try {
            drawHud(context, client, client.textRenderer, x, y, preview);
        } finally {
            if (pushed) {
                Render2DUtil.endScaled(context);
            }
        }
    }

    private void drawHud(DrawContext context, MinecraftClient client, TextRenderer font,
                         float x, float y, boolean preview) {
        int width = getHudWidth();
        int height = getHudHeight();
        float opacity = opacitySetting.getFloat();
        int accent = accentSetting.getColor();
        int bodyAlpha = Math.round(opacity * 255f);
        int bodyColor = ColorUtil.argb(0x0B0F1B, bodyAlpha);
        int borderAlpha = preview ? 210 : Math.round(90f + opacity * 90f);
        int borderColor = ColorUtil.argb(accent, borderAlpha);

        Render2DUtil.fillRounded(context, x + 2f, y + 3f, width, height, 9f,
                ColorUtil.argb(0x000000, Math.round(opacity * 90f)));
        Render2DUtil.fillRounded(context, x - 1f, y - 1f, width + 2f, height + 2f, 9f,
                borderColor);
        Render2DUtil.fillRounded(context, x, y, width, height, 8f, bodyColor);

        int titleColor = ColorUtil.argb(accent, Math.round(120f + opacity * 120f));
        Render2DUtil.drawText(context, font, "INVENTORY", x + PAD, y + 4f, titleColor, false);
        context.fill(Math.round(x + PAD), Math.round(y + PAD + TITLE - 2),
                Math.round(x + width - PAD), Math.round(y + PAD + TITLE - 1),
                ColorUtil.argb(accent, Math.round(70f * opacity)));

        boolean full = isFull();
        boolean hotbarOnly = isHotbarOnly();
        int gridX = Math.round(x) + PAD + (full ? SLOT + ARMOR_GAP : 0);
        int gridY = Math.round(y) + PAD + TITLE;
        Object inventory = ClientCompat.getInventory(client.player);

        int slotBorder = ColorUtil.argb(0xFFFFFF, Math.round(opacity * 42f));
        int slotBackground = ColorUtil.argb(0x05080F, Math.round(opacity * 215f));

        if (full) {
            int armorX = gridX - SLOT - ARMOR_GAP;
            for (int row = 0; row < 4; row++) {
                int stackIndex = 36 + (3 - row);
                drawSlot(context, font, inventory, stackIndex,
                        armorX, gridY + row * SLOT, slotBorder, slotBackground, accent, opacity,
                        ARMOR_GLYPHS[row]);
            }
        }

        if (!hotbarOnly) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    int stackIndex = 9 + row * 9 + col;
                    drawSlot(context, font, inventory, stackIndex,
                            gridX + col * SLOT, gridY + row * SLOT,
                            slotBorder, slotBackground, accent, opacity, null);
                }
            }
        }

        int hotbarY = hotbarOnly ? gridY : gridY + SLOT * 3 + HOTBAR_GAP;
        for (int col = 0; col < 9; col++) {
            drawSlot(context, font, inventory, col,
                    gridX + col * SLOT, hotbarY,
                    slotBorder, slotBackground, accent, opacity, null);
        }
    }

    private static void drawSlot(DrawContext context, TextRenderer font, Object inventory, int stackIndex,
                                 int sx, int sy, int borderColor, int backgroundColor,
                                 int accent, float opacity, String emptyGlyph) {
        Render2DUtil.fillRounded(context, sx, sy, SLOT - 1f, SLOT - 1f, 3.5f, borderColor);
        Render2DUtil.fillRounded(context, sx + 1f, sy + 1f, SLOT - 3f, SLOT - 3f, 2.5f, backgroundColor);

        Object stack = ClientCompat.getInventoryStack(inventory, stackIndex);
        if (ClientCompat.isStackEmpty(stack)) {
            if (emptyGlyph != null) {
                Render2DUtil.drawCenteredText(context, font, emptyGlyph,
                        sx + (SLOT - 1) * 0.5f, sy + 5.5f,
                        ColorUtil.argb(0xFFFFFF, Math.round(opacity * 55f)), false);
            }
            return;
        }
        if (!ClientCompat.drawItem(context, stack, sx + 2, sy + 2)) {
            Render2DUtil.fillRounded(context, sx + 5f, sy + 5f, SLOT - 11f, SLOT - 11f, 2.5f,
                    ColorUtil.argb(accent, 190));
        }
    }
}
