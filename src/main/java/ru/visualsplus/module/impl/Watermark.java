package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.world.ClientWorld;
import ru.visualsplus.config.ConfigSystem;
import ru.visualsplus.gui.ClickGuiScreen;
import ru.visualsplus.gui.HudElement;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

import java.util.Locale;
import java.util.UUID;

/**
 * Stylish Visuals+ plate in the unified dark ClickGUI style, combined with a
 * compact info readout: FPS, ping, coordinates and movement speed (BPS). The
 * glowing spark logo turns into an icy snowflake while the New Year theme is
 * active. Can be dragged and resized in the ClickGUI.
 */
public final class Watermark extends Module implements HudElement {
    public static final String HUD_ID = "Watermark";

    private static final float LOGICAL_WIDTH = 184f;
    private static final float LOGICAL_HEIGHT = 50f;
    private static final String VERSION_TAG = "1.21.4";

    private final ColorSetting accentSetting = addSetting(new ColorSetting("Accent", ColorUtil.CYAN));
    private final SliderSetting opacitySetting = addSetting(new SliderSetting("Opacity", 0.90f, 0.45f, 1.0f, 0.01f));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Scale", 1.0f, 0.5f, 2.5f, 0.05f));

    private final long startNanos = System.nanoTime();

    // Info readout state.
    private float speedBps;
    private boolean hasLastPos;
    private double lastX;
    private double lastZ;
    private ClientWorld lastWorld;
    private int pingMs = -1;
    private float measuredFps = 60f;
    private long frameLastNanos;

    public Watermark() {
        super("Watermark", "Visuals+ plate with FPS, ping, coordinates and speed info", Category.HUD, ColorUtil.CYAN, true);
    }

    @Override
    protected void onDisable() {
        resetInfo();
    }

    private void resetInfo() {
        speedBps = 0f;
        hasLastPos = false;
        lastX = 0.0;
        lastZ = 0.0;
        lastWorld = null;
        pingMs = -1;
        frameLastNanos = 0L;
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            hasLastPos = false;
            speedBps = 0f;
            pingMs = -1;
            return;
        }
        updateSpeed(client);
        pingMs = resolvePing(client);
    }

    private void updateSpeed(MinecraftClient client) {
        double x = client.player.getX();
        double z = client.player.getZ();
        if (!hasLastPos || lastWorld != client.world) {
            hasLastPos = true;
            lastWorld = client.world;
            lastX = x;
            lastZ = z;
            speedBps = 0f;
            return;
        }
        double dx = x - lastX;
        double dz = z - lastZ;
        lastX = x;
        lastZ = z;
        double instant = Math.sqrt(dx * dx + dz * dz) * 20.0;
        if (!Double.isFinite(instant) || instant > 80.0) {
            // Ignore teleports, dimension changes and respawns.
            instant = 0.0;
        }
        speedBps += (float) (instant - speedBps) * 0.35f;
        if (speedBps < 0.02f) {
            speedBps = 0f;
        }
    }

    private static int resolvePing(MinecraftClient client) {
        if (client == null || client.player == null) {
            return -1;
        }
        Object handler = ClientCompat.invokeNoArgs(client, "getNetworkHandler");
        if (handler == null) {
            return -1;
        }
        Object uuid = ClientCompat.invokeNoArgs(client.player, "getUuid");
        if (!(uuid instanceof UUID)) {
            return -1;
        }
        Object entry = ClientCompat.invoke(handler, "getPlayerListEntry", new Class<?>[]{UUID.class}, uuid);
        if (entry == null) {
            entry = ClientCompat.invoke(handler, "getPlayerListEntry", new Class<?>[]{String.class}, uuid.toString());
        }
        Object latency = ClientCompat.invokeNoArgs(entry, "getLatency");
        return latency instanceof Number number ? Math.max(0, number.intValue()) : -1;
    }

    private int resolveFps(MinecraftClient client) {
        if (client != null) {
            Object value = ClientCompat.invokeNoArgs(client, "getCurrentFps");
            if (value instanceof Number number && number.intValue() > 0) {
                return number.intValue();
            }
        }
        return Math.max(1, Math.round(measuredFps));
    }

    private void updateFrameTiming() {
        long now = System.nanoTime();
        if (frameLastNanos != 0L) {
            float dt = (now - frameLastNanos) / 1_000_000_000f;
            if (dt > 0.0005f && dt < 0.5f) {
                float instant = 1f / dt;
                measuredFps += (instant - measuredFps) * 0.12f;
            }
        }
        frameLastNanos = now;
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

    private float safeScale() {
        float scale = scaleSetting.getFloat();
        return Float.isFinite(scale) && scale > 0.01f ? scale : 1f;
    }

    @Override
    public int[] getHudBounds(int screenWidth, int screenHeight) {
        float scale = safeScale();
        int width = Math.max(1, Math.round(LOGICAL_WIDTH * scale));
        int height = Math.max(1, Math.round(LOGICAL_HEIGHT * scale));
        float[] stored = ConfigSystem.getHudPosition(HUD_ID, Float.NaN, Float.NaN);
        float x;
        float y;
        if (Float.isNaN(stored[0]) || Float.isNaN(stored[1])) {
            x = 14f;
            y = 12f;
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
        float scale = safeScale();
        int width = Math.max(1, Math.round(LOGICAL_WIDTH * scale));
        int height = Math.max(1, Math.round(LOGICAL_HEIGHT * scale));
        int maxLeft = Math.max(2, screenWidth - width - 2);
        int maxTop = Math.max(2, screenHeight - height - 2);
        int x = Math.max(2, Math.min(maxLeft, left));
        int y = Math.max(2, Math.min(maxTop, top));
        ConfigSystem.setHudPosition(HUD_ID, x, y);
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
        if (client == null || client.world == null) {
            return;
        }
        renderHud(context, client, true);
    }

    private void renderHud(DrawContext context, MinecraftClient client, boolean preview) {
        updateFrameTiming();
        int[] bounds = getHudBounds(context.getScaledWindowWidth(), context.getScaledWindowHeight());
        boolean pushed = Render2DUtil.beginScaled(context, bounds[0], bounds[1], safeScale());
        try {
            drawPlate(context, client.textRenderer, client, preview);
        } finally {
            if (pushed) {
                Render2DUtil.endScaled(context);
            }
        }
    }

    private void drawPlate(DrawContext context, TextRenderer font, MinecraftClient client, boolean preview) {
        float opacity = opacitySetting.getFloat();
        int accent = accentSetting.getColor();
        boolean newYear = NewYearTheme.isActive();
        double time = (System.nanoTime() - startNanos) / 1_000_000_000.0;
        float pulse = 0.82f + 0.18f * (float) Math.sin(time * 2.4);
        int accentAlpha = Math.round(opacity * 255f);

        // Soft shadow, accent outline and dark body.
        Render2DUtil.fillRounded(context, 2f, 3f, LOGICAL_WIDTH, LOGICAL_HEIGHT, 9.6f,
                ColorUtil.argb(0x000000, Math.round(opacity * 90f)));
        int borderRgb = newYear ? 0xA8E6FF : accent;
        Render2DUtil.fillRounded(context, -1f, -1f, LOGICAL_WIDTH + 2f, LOGICAL_HEIGHT + 2f, 9.8f,
                ColorUtil.argb(borderRgb, preview ? 205 : Math.round(80f + opacity * 105f)));
        Render2DUtil.fillRounded(context, 0f, 0f, LOGICAL_WIDTH, LOGICAL_HEIGHT, 8.8f,
                ColorUtil.argb(0x0B0E19, Math.round(Math.max(0.62f, opacity) * 246f)));

        // Gradient hairline along the top edge of the title row.
        Render2DUtil.fillRoundedGradient(context, 30f, 3.1f, LOGICAL_WIDTH - 40f, 1.7f, 0.85f,
                ColorUtil.argb(accent, Math.round(opacity * 210f)),
                ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.5f), Math.round(opacity * 165f)));

        // Title row: logo + mod name + version tag.
        float centerX = 17.5f;
        float centerY = 12.6f;
        int logoAlpha = Math.min(255, Math.round(accentAlpha * pulse));
        if (newYear) {
            Render2DUtil.fillRounded(context, centerX - 8.5f, centerY - 8.5f, 17f, 17f, 8.5f,
                    ColorUtil.argb(0xA8E6FF, Math.round(opacity * 42f)));
            drawSnowflake(context, centerX, centerY, 8.0f, logoAlpha);
        } else {
            drawSparkLogo(context, centerX, centerY, accent, opacity);
        }

        String title = "Visuals+";
        float textX = 30f;
        Render2DUtil.drawText(context, font, title, textX, 8.2f,
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 246f)), true);

        String tag = VERSION_TAG;
        float tagX = LOGICAL_WIDTH - 10f - font.getWidth(tag);
        Render2DUtil.drawText(context, font, tag, tagX, 8.8f,
                ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.45f), Math.round(opacity * 205f)), false);

        float titleEnd = textX + font.getWidth(title);
        if (tagX - titleEnd > 11f) {
            float dotX = (titleEnd + tagX) * 0.5f;
            Render2DUtil.fillRounded(context, dotX - 1.2f, centerY - 1.2f, 2.4f, 2.4f, 1.2f,
                    ColorUtil.argb(accent, Math.round(opacity * 170f)));
        }

        // Separator between the title row and the info rows.
        context.fill(11, 22, Math.round(LOGICAL_WIDTH - 11f), 23,
                ColorUtil.argb(accent, Math.round(58f * opacity)));

        // Gather live info values.
        int fps = resolveFps(client);
        String fpsText = Integer.toString(Math.max(0, Math.min(9999, fps)));
        String pingText = pingMs < 0 ? "--" : pingMs + "ms";
        String speedText = String.format(Locale.ROOT, "%.1f", speedBps);
        String coordsText;
        if (client != null && client.player != null) {
            int bx = (int) Math.floor(client.player.getX());
            int by = (int) Math.floor(client.player.getY());
            int bz = (int) Math.floor(client.player.getZ());
            coordsText = bx + " " + by + " " + bz;
        } else if (preview) {
            coordsText = "128 64 -342";
        } else {
            coordsText = "0 0 0";
        }

        // Info row 1: FPS, ping and movement speed.
        float statY = 26.2f;
        drawStat(context, font, 11f, statY, "FPS", fpsText, accent, opacity);
        drawStat(context, font, 62f, statY, "PING", pingText, accent, opacity);
        drawStat(context, font, 128f, statY, "BPS", speedText, accent, opacity);

        // Thin column separators for a tidy dashboard look.
        int sepColor = ColorUtil.argb(accent, Math.round(42f * opacity));
        context.fill(57, Math.round(statY + 1f), 58, Math.round(statY + 8f), sepColor);
        context.fill(123, Math.round(statY + 1f), 124, Math.round(statY + 8f), sepColor);

        // Info row 2: block coordinates.
        float coordsY = 37.4f;
        int labelColor = ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.2f), Math.round(opacity * 195f));
        int valueColor = ColorUtil.argb(0xF4F7FF, Math.round(opacity * 244f));
        Render2DUtil.drawText(context, font, "XYZ", 11f, coordsY, labelColor, false);
        Render2DUtil.drawText(context, font, coordsText, 11f + font.getWidth("XYZ") + 4f, coordsY, valueColor, true);
    }

    private static void drawStat(DrawContext context, TextRenderer font, float x, float y,
                                 String label, String value, int accent, float opacity) {
        int labelColor = ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.2f), Math.round(opacity * 195f));
        int valueColor = ColorUtil.argb(0xF4F7FF, Math.round(opacity * 244f));
        Render2DUtil.drawText(context, font, label, x, y, labelColor, false);
        float valueX = x + font.getWidth(label) + 3.5f;
        Render2DUtil.drawText(context, font, value, valueX, y, valueColor, true);
    }

    private static void drawSparkLogo(DrawContext context, float cx, float cy, int accent, float opacity) {
        Render2DUtil.fillRounded(context, cx - 8f, cy - 8f, 16f, 16f, 6f,
                ColorUtil.argb(accent, Math.round(opacity * 46f)));
        Render2DUtil.fillRounded(context, cx - 6f, cy - 6f, 12f, 12f, 4.2f,
                ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.25f), Math.round(opacity * 235f)));
        Render2DUtil.fillRounded(context, cx - 4.6f, cy - 4.6f, 9.2f, 9.2f, 3.1f,
                ColorUtil.argb(0x0B0E19, Math.round(opacity * 246f)));
        Render2DUtil.fillRounded(context, cx - 2.3f, cy - 2.3f, 4.6f, 4.6f, 2.3f,
                ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.58f), Math.round(opacity * 250f)));
        Render2DUtil.fillRounded(context, cx - 1.1f, cy - 1.1f, 2.2f, 2.2f, 1.1f,
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 235f)));
    }

    private static void drawSnowflake(DrawContext context, float cx, float cy, float radius, int alpha) {
        int core = ColorUtil.argb(0xF2FBFF, alpha);
        int tip = ColorUtil.argb(0xA8E6FF, Math.round(alpha * 0.88f));
        for (int arm = 0; arm < 6; arm++) {
            double angle = Math.PI / 3.0 * arm + Math.PI / 6.0;
            float dx = (float) Math.cos(angle);
            float dy = (float) Math.sin(angle);
            for (int step = 1; step <= 4; step++) {
                float dist = radius * step / 4f;
                float px = cx + dx * dist;
                float py = cy + dy * dist;
                float size = step == 4 ? 1.9f : 1.7f;
                Render2DUtil.fillRounded(context, px - size * 0.5f, py - size * 0.5f, size, size, size * 0.5f,
                        step >= 3 ? tip : core);
                if (step == 2 || step == 3) {
                    float branchLen = radius * (step == 2 ? 0.30f : 0.24f);
                    for (int side = -1; side <= 1; side += 2) {
                        double branchAngle = angle + side * (Math.PI / 3.0);
                        float bx = px + (float) Math.cos(branchAngle) * branchLen * 0.55f;
                        float by = py + (float) Math.sin(branchAngle) * branchLen * 0.55f;
                        Render2DUtil.fillRounded(context, bx - 0.8f, by - 0.8f, 1.6f, 1.6f, 0.8f, tip);
                        float bx2 = px + (float) Math.cos(branchAngle) * branchLen;
                        float by2 = py + (float) Math.sin(branchAngle) * branchLen;
                        Render2DUtil.fillRounded(context, bx2 - 0.7f, by2 - 0.7f, 1.4f, 1.4f, 0.7f, tip);
                    }
                }
            }
        }
        Render2DUtil.fillRounded(context, cx - 1.6f, cy - 1.6f, 3.2f, 3.2f, 1.6f, core);
    }
}
