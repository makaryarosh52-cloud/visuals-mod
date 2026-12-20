package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import org.lwjgl.glfw.GLFW;
import ru.visualsplus.config.ConfigSystem;
import ru.visualsplus.gui.ClickGuiScreen;
import ru.visualsplus.gui.HudElement;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.module.setting.ToggleSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Minimalist keystrokes widget (W A S D, Space, LMB, RMB) with a smooth
 * highlight animation for every key and live clicks-per-second counters for
 * both mouse buttons. Can be dragged and resized (0.5x-2.5x) in the ClickGUI.
 */
public final class Keystrokes extends Module implements HudElement {
    public static final String HUD_ID = "Keystrokes";
    private static final long CPS_WINDOW_NANOS = 1_000_000_000L;

    private static final String[] KEY_FIELDS = {
            "forwardKey", "backKey", "leftKey", "rightKey",
            "jumpKey", "attackKey", "useKey"
    };

    private static final float UNIT = 22f;
    private static final float GAP = 3f;
    private static final float SMALL_HEIGHT = UNIT * 0.82f;
    private static final float TOTAL_WIDTH = UNIT * 3f + GAP * 2f;
    private static final float TOTAL_HEIGHT = UNIT * 2f + SMALL_HEIGHT * 2f + GAP * 3f;

    private final ColorSetting accentSetting = addSetting(new ColorSetting("Accent", ColorUtil.CYAN));
    private final SliderSetting opacitySetting = addSetting(new SliderSetting("Opacity", 0.64f, 0.25f, 0.95f, 0.01f));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Scale", 1.0f, 0.5f, 2.5f, 0.05f));
    private final ModeSetting styleSetting = addSetting(new ModeSetting("Style", "Minimal", "Minimal", "Glow", "Solid"));
    private final ToggleSetting cpsSetting = addSetting(new ToggleSetting("CPS", true));

    private final float[] animations = new float[KEY_FIELDS.length];
    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();
    private boolean previousLeftDown;
    private boolean previousRightDown;
    private long lastFrameNanos;

    public Keystrokes() {
        super("Keystrokes", "Keystrokes widget with smooth press glow and CPS", Category.HUD, ColorUtil.CYAN, true);
    }

    @Override
    protected void onDisable() {
        for (int i = 0; i < animations.length; i++) {
            animations[i] = 0f;
        }
        leftClicks.clear();
        rightClicks.clear();
        previousLeftDown = false;
        previousRightDown = false;
        lastFrameNanos = 0L;
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        if (client.currentScreen instanceof ClickGuiScreen) {
            return;
        }
        renderWidget(context, client);
    }

    @Override
    public void renderHudPreview(DrawContext context, MinecraftClient client) {
        if (client.player == null || client.world == null) {
            return;
        }
        renderWidget(context, client);
    }

    private void renderWidget(DrawContext context, MinecraftClient client) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.1f));

        boolean[] pressed = new boolean[KEY_FIELDS.length];
        for (int i = 0; i < KEY_FIELDS.length; i++) {
            pressed[i] = ClientCompat.isKeyPressed(client, KEY_FIELDS[i]);
            float target = pressed[i] ? 1f : 0f;
            float current = animations[i];
            current += (target - current) * (1f - (float) Math.exp(-dt * 18f));
            if (target == 0f && current < 0.004f) {
                current = 0f;
            } else if (target == 1f && current > 0.996f) {
                current = 1f;
            }
            animations[i] = current;
        }

        // Track physical mouse clicks for the CPS readout.
        boolean leftDown = isMouseDown(client, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        boolean rightDown = isMouseDown(client, GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        if (leftDown && !previousLeftDown) {
            leftClicks.addLast(now);
        }
        if (rightDown && !previousRightDown) {
            rightClicks.addLast(now);
        }
        previousLeftDown = leftDown;
        previousRightDown = rightDown;
        pruneClicks(leftClicks, now);
        pruneClicks(rightClicks, now);

        float scale = getHudScale();
        int[] bounds = getHudBounds(context.getScaledWindowWidth(), context.getScaledWindowHeight());
        float opacity = opacitySetting.getFloat();
        int accent = accentSetting.getColor();
        String style = styleSetting.getMode();
        boolean showCps = cpsSetting.get();
        TextRenderer font = client.textRenderer;

        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(bounds[0], bounds[1], 0f);
        matrices.scale(scale, scale, 1f);

        // Row 1: W
        drawKey(context, font, "W", UNIT + GAP, 0f, UNIT, UNIT,
                animations[0], opacity, accent, style);
        // Row 2: A S D
        float row2Y = UNIT + GAP;
        drawKey(context, font, "A", 0f, row2Y, UNIT, UNIT, animations[1], opacity, accent, style);
        drawKey(context, font, "S", UNIT + GAP, row2Y, UNIT, UNIT, animations[2], opacity, accent, style);
        drawKey(context, font, "D", (UNIT + GAP) * 2f, row2Y, UNIT, UNIT, animations[3], opacity, accent, style);
        // Row 3: Space
        float row3Y = row2Y + UNIT + GAP;
        drawKey(context, font, "SPACE", 0f, row3Y, TOTAL_WIDTH, SMALL_HEIGHT,
                animations[4], opacity, accent, style);
        // Row 4: LMB / RMB with CPS readout.
        float row4Y = row3Y + SMALL_HEIGHT + GAP;
        float mouseWidth = (TOTAL_WIDTH - GAP) * 0.5f;
        drawMouseKey(context, font, "LMB", showCps ? leftClicks.size() + " CPS" : null,
                0f, row4Y, mouseWidth, SMALL_HEIGHT, animations[5], opacity, accent, style);
        drawMouseKey(context, font, "RMB", showCps ? rightClicks.size() + " CPS" : null,
                mouseWidth + GAP, row4Y, mouseWidth, SMALL_HEIGHT, animations[6], opacity, accent, style);

        matrices.pop();
    }

    private static boolean isMouseDown(MinecraftClient client, int button) {
        if (client == null || client.getWindow() == null) {
            return false;
        }
        return GLFW.glfwGetMouseButton(client.getWindow().getHandle(), button) == GLFW.GLFW_PRESS;
    }

    private static void pruneClicks(Deque<Long> clicks, long now) {
        while (!clicks.isEmpty() && now - clicks.peekFirst() > CPS_WINDOW_NANOS) {
            clicks.removeFirst();
        }
    }

    @Override
    public String getHudId() {
        return HUD_ID;
    }

    @Override
    public int[] getHudBounds(int screenWidth, int screenHeight) {
        float scale = getHudScale();
        int width = Math.max(1, Math.round(TOTAL_WIDTH * scale));
        int height = Math.max(1, Math.round(TOTAL_HEIGHT * scale));
        float[] stored = ConfigSystem.getHudPosition(HUD_ID, Float.NaN, Float.NaN);
        float x;
        float y;
        if (Float.isNaN(stored[0]) || Float.isNaN(stored[1])) {
            x = screenWidth - width - 12f;
            y = screenHeight - height - 14f;
        } else {
            x = stored[0];
            y = stored[1];
        }
        x = Math.max(2f, Math.min(Math.max(2f, screenWidth - width - 2f), x));
        y = Math.max(2f, Math.min(Math.max(2f, screenHeight - height - 2f), y));
        return new int[]{Math.round(x), Math.round(y), width, height};
    }

    @Override
    public void setHudTopLeft(int left, int top, int screenWidth, int screenHeight) {
        float scale = getHudScale();
        int width = Math.max(1, Math.round(TOTAL_WIDTH * scale));
        int height = Math.max(1, Math.round(TOTAL_HEIGHT * scale));
        int maxLeft = Math.max(2, screenWidth - width - 2);
        int maxTop = Math.max(2, screenHeight - height - 2);
        int x = Math.max(2, Math.min(maxLeft, left));
        int y = Math.max(2, Math.min(maxTop, top));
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

    private static void drawKeySurface(DrawContext context, float x, float y, float width, float height,
                                       float anim, float opacity, int accent, String style) {
        float radius = Math.min(5.5f, height * 0.24f);
        int darkRgb = 0x0B0F1B;
        int darkBg = ColorUtil.argb(darkRgb, Math.round(opacity * 0.9f * 255f));
        int accentBg = ColorUtil.argb(accent, Math.round(opacity * 0.92f * 255f));

        float strength;
        if ("Solid".equals(style)) {
            strength = anim;
        } else if ("Glow".equals(style)) {
            strength = anim * 0.8f;
        } else {
            strength = anim * 0.5f;
        }

        if ("Glow".equals(style) && anim > 0.01f) {
            float spread = 2.5f * anim;
            Render2DUtil.fillRounded(context, x - spread, y - spread,
                    width + spread * 2f, height + spread * 2f, radius + spread,
                    ColorUtil.argb(accent, Math.round(85f * anim * opacity)));
        }

        int border = ColorUtil.lerpColor(
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 0.16f * 255f)),
                ColorUtil.argb(accent, Math.round(Math.max(0.35f, opacity) * 255f)),
                anim);
        int fill = ColorUtil.lerpColor(darkBg, accentBg, strength);

        Render2DUtil.fillRounded(context, x - 1f, y - 1f, width + 2f, height + 2f, radius + 1f, border);
        Render2DUtil.fillRounded(context, x, y, width, height, radius, fill);
    }

    private static void drawKey(DrawContext context, TextRenderer font, String label,
                                float x, float y, float width, float height,
                                float anim, float opacity, int accent, String style) {
        drawKeySurface(context, x, y, width, height, anim, opacity, accent, style);
        int textColor = ColorUtil.lerpColor(0xFFD7DDEE, 0xFFFFFFFF, anim);
        float textX = x + (width - font.getWidth(label)) * 0.5f;
        float textY = y + (height - font.fontHeight) * 0.5f;
        Render2DUtil.drawText(context, font, label, textX, textY, textColor, true);
    }

    private static void drawMouseKey(DrawContext context, TextRenderer font, String label, String subLabel,
                                     float x, float y, float width, float height,
                                     float anim, float opacity, int accent, String style) {
        drawKeySurface(context, x, y, width, height, anim, opacity, accent, style);
        int textColor = ColorUtil.lerpColor(0xFFD7DDEE, 0xFFFFFFFF, anim);
        float centerX = x + width * 0.5f;
        if (subLabel == null) {
            Render2DUtil.drawText(context, font, label, centerX - font.getWidth(label) * 0.5f,
                    y + (height - font.fontHeight) * 0.5f, textColor, true);
            return;
        }
        int subColor = ColorUtil.lerpColor(
                ColorUtil.withAlpha(0xFFD7DDEE, 0.62f + 0.38f * anim),
                0xFFFFFFFF, anim * 0.8f);

        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(centerX, y + 1.6f, 0f);
        matrices.scale(0.8f, 0.8f, 1f);
        Render2DUtil.drawText(context, font, label, -font.getWidth(label) * 0.5f, 0f, textColor, true);
        matrices.pop();

        matrices.push();
        matrices.translate(centerX, y + 9.3f, 0f);
        matrices.scale(0.62f, 0.62f, 1f);
        Render2DUtil.drawText(context, font, subLabel, -font.getWidth(subLabel) * 0.5f, 0f, subColor, false);
        matrices.pop();
    }
}
