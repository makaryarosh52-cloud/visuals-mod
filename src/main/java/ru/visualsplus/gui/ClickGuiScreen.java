package ru.visualsplus.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.KeybindSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.Setting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.module.setting.ToggleSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Pulse Visuals inspired ClickGUI.
 * <p>
 * A centered, rounded graphite window with a soft backdrop blur, three top
 * category tabs (Visuals, HUD, Utilities), search and general-settings icons
 * and a compact bottom dock. Module cards sit in two columns with an animated
 * pill switch and a "•••" button that unfolds the per-module settings panel.
 * <p>
 * The menu scales in with an {@code easeOutBack} spring and fades its alpha
 * when toggled with the configured menu key (Right Shift by default). An
 * optional New Year theme adds falling snowflakes, a glowing garland along the
 * top frame and icy accents.
 * <p>
 * HUD elements implementing {@link HudElement} are previewed on top of the
 * world, can be dragged with the mouse and resized with the mouse wheel.
 */
public final class ClickGuiScreen extends Screen {
    // ---------------------------------------------------------------------
    // Layout constants
    // ---------------------------------------------------------------------
    private static final float WINDOW_MAX_WIDTH = 660f;
    private static final float WINDOW_MAX_HEIGHT = 470f;
    private static final float TOP_BAR_HEIGHT = 54f;
    private static final float DOCK_HEIGHT = 46f;
    private static final float CARD_HEIGHT = 46f;
    private static final float CARD_GAP = 9f;
    private static final float GRID_PADDING = 14f;
    private static final float SETTINGS_PADDING = 8f;

    private static final float SWITCH_WIDTH = 34f;
    private static final float SWITCH_HEIGHT = 16f;
    private static final float DOTS_SIZE = 20f;

    private static final int SETTING_TOGGLE_HEIGHT = 26;
    private static final int SETTING_SLIDER_HEIGHT = 36;
    private static final int SETTING_MODE_HEIGHT = 28;
    private static final int SETTING_KEYBIND_HEIGHT = 28;
    private static final int SETTING_COLOR_HEIGHT = 96;

    private static final float COLOR_RAINBOW_WIDTH = 60f;
    private static final float COLOR_RAINBOW_HEIGHT = 16f;
    private static final float COLOR_PRESET_SWATCH = 11f;
    private static final float COLOR_PRESET_GAP = 4f;
    private static final int COLOR_PRESET_COLUMNS = 8;
    private static final float COLOR_PRESET_START_Y = 23f;
    private static final float COLOR_HUE_Y = 54f;
    private static final float COLOR_ALPHA_Y = 69f;
    private static final float COLOR_BAR_HEIGHT = 6f;
    private static final float COLOR_INFO_Y = 81f;

    // ---------------------------------------------------------------------
    // Palette
    // ---------------------------------------------------------------------
    private static final int COL_WINDOW = 0xF2121218;
    private static final int COL_WINDOW_BORDER = 0xFF242432;
    private static final int COL_WINDOW_INNER = 0xFF17171F;
    private static final int COL_TOP_GLOW = 0x267C5CFF;
    private static final int COL_ACCENT = 0xFF7C5CFF;
    private static final int COL_ICE = 0xFFA8E6FF;
    private static final int COL_CARD = 0xFF181822;
    private static final int COL_CARD_HOVER = 0xFF1F1F2C;
    private static final int COL_CARD_BORDER = 0xFF242432;
    private static final int COL_SETTINGS_BG = 0xFF13131B;
    private static final int COL_TEXT = 0xFFF2F4FF;
    private static final int COL_TEXT_DIM = 0xFF9BA0B8;
    private static final int COL_TEXT_MUTED = 0xFF62667C;
    private static final int COL_TRACK = 0xFF252535;
    private static final int COL_TRACK_RGB = 0x252535;
    private static final int COL_KNOB = 0xFFF7F8FF;

    private static final float OPEN_SCALE_FROM = 0.85f;

    // ---------------------------------------------------------------------
    // State
    // ---------------------------------------------------------------------
    private final Map<Module, Float> hoverAnimations = new HashMap<>();
    private final Map<Module, Float> toggleAnimations = new HashMap<>();
    private final Map<Module, Float> expandAnimations = new HashMap<>();
    private final Map<SliderSetting, Float> sliderAnimations = new HashMap<>();
    private final Map<ToggleSetting, Float> settingToggleAnimations = new HashMap<>();
    private final Map<Category, Float> scrollByCategory = new EnumMap<>(Category.class);

    private Category selectedCategory = Category.VISUALS;
    private boolean generalPanel;
    private boolean searchActive;
    private String searchQuery = "";

    private Module expandedModule;
    private long lastFrameNanos;
    private boolean started;

    // Open / close animation.
    private float openProgress;
    private boolean closing;
    private float currentScale = 1f;
    private float windowAlpha = 1f;
    private float time;

    // Current window geometry (unscaled GUI coordinates).
    private float wx;
    private float wy;
    private float ww;
    private float wh;
    private float contentX;
    private float contentY;
    private float contentW;
    private float contentH;

    // Cached layout for click handling.
    private final Map<Module, float[]> cardBounds = new HashMap<>();
    private final Map<Module, float[]> dotsBounds = new HashMap<>();
    private final Map<Module, List<SettingRow>> moduleSettingRows = new HashMap<>();
    private final List<SettingRow> generalSettingRows = new ArrayList<>();
    private float contentMaxScroll;
    private float contentTotalHeight;
    private float generalMaxScroll;
    private float generalScroll;

    // Dragging state.
    private SliderSetting draggedSlider;
    private ColorSetting draggedColor;
    private int colorDragMode;
    private int dragTrackX;
    private int dragTrackWidth;
    private KeybindSetting listeningKeybind;
    private HudElement draggingHud;
    private int hudDragOffsetX;
    private int hudDragOffsetY;
    private HudElement hoveredHud;

    // Snowfall.
    private final List<Snowflake> snowflakes = new ArrayList<>();
    private static final int MAX_SNOWFLAKES = 150;

    private record SettingRow(Setting<?> setting, float x, float y, float w, float h) {
    }

    private static final class Snowflake {
        float x;
        float y;
        float speed;
        float drift;
        float size;
        float phase;
        float opacity;
    }

    public ClickGuiScreen() {
        super(Text.literal("Visuals+"));
    }

    @Override
    protected void init() {
        if (!started) {
            started = true;
            openProgress = 0f;
            closing = false;
            time = 0f;
        }
        for (Module module : ModuleManager.getModules()) {
            toggleAnimations.putIfAbsent(module, module.isEnabled() ? 1f : 0f);
            expandAnimations.putIfAbsent(module, 0f);
            hoverAnimations.putIfAbsent(module, 0f);
        }
        if (snowflakes.isEmpty()) {
            spawnSnowflakes();
        }
        if (ModuleManager.getModules(selectedCategory).isEmpty()) {
            for (Category category : Category.values()) {
                if (!ModuleManager.getModules(category).isEmpty()) {
                    selectedCategory = category;
                    break;
                }
            }
        }
        listeningKeybind = null;
        draggedSlider = null;
        draggedColor = null;
        colorDragMode = 0;
        draggingHud = null;
        lastFrameNanos = 0L;
        updateWindowGeometry();
    }

    private void spawnSnowflakes() {
        Random random = new Random(0x5EEDC0DEL);
        for (int i = 0; i < MAX_SNOWFLAKES; i++) {
            Snowflake flake = new Snowflake();
            flake.x = random.nextFloat();
            flake.y = random.nextFloat();
            flake.speed = 0.035f + random.nextFloat() * 0.07f;
            flake.drift = (random.nextFloat() - 0.5f) * 0.035f;
            flake.size = 1.2f + random.nextFloat() * 1.7f;
            flake.phase = random.nextFloat() * 6.28318f;
            flake.opacity = 0.25f + random.nextFloat() * 0.55f;
            snowflakes.add(flake);
        }
    }

    private void updateWindowGeometry() {
        // Never let the window grow larger than the actual screen, even at
        // very small resolutions or high GUI scales.
        ww = Math.min(Math.min(WINDOW_MAX_WIDTH, this.width), Math.max(280f, this.width - 32f));
        wh = Math.min(Math.min(WINDOW_MAX_HEIGHT, this.height), Math.max(200f, this.height - 32f));
        ww = Math.max(1f, ww);
        wh = Math.max(1f, wh);
        wx = (this.width - ww) / 2f;
        wy = (this.height - wh) / 2f;
        contentX = wx + GRID_PADDING;
        contentY = wy + TOP_BAR_HEIGHT + 8f;
        contentW = ww - GRID_PADDING * 2f;
        contentH = wh - TOP_BAR_HEIGHT - DOCK_HEIGHT - 12f;
    }

    // ---------------------------------------------------------------------
    // Rendering
    // ---------------------------------------------------------------------
    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.05f));
        time += dt;

        MenuSettings menu = MenuSettings.get();

        // Open / close animation progress.
        if (menu.animations.get()) {
            float target = closing ? 0f : 1f;
            float speed = closing ? 13f : 15f;
            openProgress += (target - openProgress) * (1f - (float) Math.exp(-dt * speed));
            if (closing && openProgress < 0.02f) {
                openProgress = 0f;
                finishClose();
                return;
            }
            if (!closing && openProgress > 0.997f) {
                openProgress = 1f;
            }
        } else {
            openProgress = closing ? 0f : 1f;
            if (closing) {
                finishClose();
                return;
            }
        }

        float eased = easeOutBack(openProgress);
        currentScale = OPEN_SCALE_FROM + (1f - OPEN_SCALE_FROM) * eased;
        windowAlpha = ColorUtil.clamp01(openProgress * 1.3f);

        // Backdrop blur + dark overlay.
        if (menu.backgroundBlur.get()) {
            super.renderBackground(context, mouseX, mouseY, deltaTicks);
        } else {
            context.fill(0, 0, this.width, this.height, 0x99000000);
        }
        context.fill(0, 0, this.width, this.height, alphaColor(0x73050810));

        // HUD previews are rendered in plain screen coordinates.
        hoveredHud = findHudElementAt(mouseX, mouseY);
        drawHudPreviews(context, mouseX, mouseY);

        updateWindowGeometry();
        for (Module module : ModuleManager.getModules()) {
            animate(toggleAnimations, module, module.isEnabled() ? 1f : 0f, dt, 16f);
            animate(expandAnimations, module, module == expandedModule ? 1f : 0f, dt, 16f);
        }
        if (!generalPanel) {
            layoutCards();
        }

        double winMouseX = toWindowX(mouseX);
        double winMouseY = toWindowY(mouseY);

        MatrixStack matrices = context.getMatrices();
        matrices.push();
        float centerX = this.width / 2f;
        float centerY = this.height / 2f;
        matrices.translate(centerX, centerY, 0f);
        matrices.scale(currentScale, currentScale, 1f);
        matrices.translate(-centerX, -centerY, 0f);

        drawWindow(context, winMouseX, winMouseY, dt);

        matrices.pop();
    }

    private void drawWindow(DrawContext context, double mouseX, double mouseY, float dt) {
        MenuSettings menu = MenuSettings.get();
        boolean newYear = menu.newYearTheme.get();
        int accentRgb = menu.accent.getColor() & 0xFFFFFF;
        int accent = ColorUtil.opaque(accentRgb);
        int secondary = newYear ? COL_ICE : ColorUtil.lerpRgb(accentRgb, 0xFFFFFF, 0.4f);

        // Window shadow, border and body.
        Render2DUtil.fillRounded(context, wx - 6f, wy + 9f, ww + 12f, wh, 24f, alphaColor(0x50000000));
        Render2DUtil.fillRounded(context, wx - 1.5f, wy - 1.5f, ww + 3f, wh + 3f, 16f, alphaColor(COL_WINDOW_BORDER));
        Render2DUtil.fillRounded(context, wx, wy, ww, wh, 14f, alphaColor(COL_WINDOW));
        Render2DUtil.fillRoundedGradient(context, wx + 2f, wy + 2f, ww - 4f, 34f, 12f,
                alphaColor(COL_TOP_GLOW), alphaColor(0x00000000));

        // Background snow behind the content.
        if (newYear) {
            drawSnow(context, dt, menu.snowDensity.getFloat() / 100f);
        }

        // Top bar.
        drawTopBar(context, mouseX, mouseY, accentRgb, accent, secondary, newYear);
        context.fill(Math.round(wx + 12f), Math.round(wy + TOP_BAR_HEIGHT),
                Math.round(wx + ww - 12f), Math.round(wy + TOP_BAR_HEIGHT) + 1, alphaColor(0x1FFFFFFF));

        // Content.
        if (generalPanel) {
            drawGeneralPanel(context, mouseX, mouseY, dt, accentRgb);
        } else {
            drawCards(context, mouseX, mouseY, dt, accentRgb, secondary);
        }

        // Bottom dock.
        drawDock(context, mouseX, mouseY, accentRgb, accent, secondary, newYear);

        // New Year garland along the top frame (drawn on top of the tabs).
        if (newYear) {
            drawGarland(context);
        }
    }

    private void drawTopBar(DrawContext context, double mouseX, double mouseY, int accentRgb,
                            int accent, int secondary, boolean newYear) {
        // Category tabs.
        for (Category category : Category.values()) {
            float[] rect = tabRect(category);
            boolean active = !generalPanel && selectedCategory == category && !searchActive;
            boolean hovered = isInside(mouseX, mouseY, rect[0], rect[1], rect[2], rect[3]);
            if (active) {
                Render2DUtil.fillRounded(context, rect[0], rect[1], rect[2], rect[3], 12f,
                        alphaColor(ColorUtil.argb(accentRgb, 52)));
                Render2DUtil.fillRoundedGradient(context, rect[0] + 10f, rect[1] + rect[3] - 3.5f,
                        rect[2] - 20f, 2f, 1f,
                        alphaColor(ColorUtil.opaque(accentRgb)),
                        alphaColor(ColorUtil.opaque(secondary)));
            } else if (hovered) {
                Render2DUtil.fillRounded(context, rect[0], rect[1], rect[2], rect[3], 12f,
                        alphaColor(0x14FFFFFF));
            }
            int color = active ? alphaColor(COL_TEXT) : alphaColor(hovered ? COL_TEXT_DIM : COL_TEXT_MUTED);
            Render2DUtil.drawCenteredText(context, this.textRenderer, category.getDisplayName(),
                    rect[0] + rect[2] / 2f, rect[1] + (rect[3] - this.textRenderer.fontHeight) / 2f + 0.5f,
                    color, false);
        }

        // Search field when active.
        if (searchActive) {
            float[] field = searchFieldRect();
            Render2DUtil.fillRounded(context, field[0], field[1], field[2], field[3], 8f,
                    alphaColor(0xFF0D0D14));
            Render2DUtil.fillRounded(context, field[0] - 1f, field[1] - 1f, field[2] + 2f, field[3] + 2f, 9f,
                    alphaColor(ColorUtil.argb(accentRgb, 170)));
            Render2DUtil.fillRounded(context, field[0], field[1], field[2], field[3], 8f,
                    alphaColor(0xFF0D0D14));
            String shown = searchQuery;
            int textColor = alphaColor(searchQuery.isEmpty() ? COL_TEXT_MUTED : COL_TEXT);
            boolean blink = ((System.currentTimeMillis() / 500L) % 2L) == 0L;
            String drawn = shown + (blink ? "_" : "");
            float maxWidth = field[2] - 14f;
            enableScissorScaled(context, field[0] + 4f, field[1] + 1f, field[2] - 8f, field[3] - 2f);
            Render2DUtil.drawText(context, this.textRenderer,
                    searchQuery.isEmpty() ? "Search modules..." : drawn,
                    field[0] + 8f, field[1] + (field[3] - this.textRenderer.fontHeight) / 2f + 1f,
                    textColor, false);
            disableScissor(context);
            if (this.textRenderer.getWidth(drawn) > maxWidth) {
                // Keep the caret visible even for long queries.
                Render2DUtil.drawText(context, this.textRenderer, "...", field[0] + field[2] - 20f,
                        field[1] + (field[3] - this.textRenderer.fontHeight) / 2f + 1f,
                        alphaColor(COL_TEXT_MUTED), false);
            }
        }

        // Search icon button.
        float[] searchRect = searchButtonRect();
        boolean searchHovered = isInside(mouseX, mouseY, searchRect[0], searchRect[1], searchRect[2], searchRect[3]);
        drawIconButtonBackground(context, searchRect, searchHovered, searchActive, accentRgb);
        drawSearchIcon(context, searchRect[0] + searchRect[2] / 2f, searchRect[1] + searchRect[3] / 2f,
                alphaColor(searchActive || searchHovered ? COL_TEXT : COL_TEXT_DIM));

        // General settings icon button.
        float[] settingsRect = settingsButtonRect();
        boolean settingsHovered = isInside(mouseX, mouseY, settingsRect[0], settingsRect[1], settingsRect[2], settingsRect[3]);
        drawIconButtonBackground(context, settingsRect, settingsHovered, generalPanel, accentRgb);
        drawSettingsIcon(context, settingsRect[0] + settingsRect[2] / 2f, settingsRect[1] + settingsRect[3] / 2f,
                alphaColor(generalPanel || settingsHovered ? COL_TEXT : COL_TEXT_DIM));
    }

    private void drawIconButtonBackground(DrawContext context, float[] rect, boolean hovered,
                                          boolean active, int accentRgb) {
        if (active) {
            Render2DUtil.fillRounded(context, rect[0], rect[1], rect[2], rect[3], 8f,
                    alphaColor(ColorUtil.argb(accentRgb, 60)));
        } else if (hovered) {
            Render2DUtil.fillRounded(context, rect[0], rect[1], rect[2], rect[3], 8f,
                    alphaColor(0x14FFFFFF));
        }
    }

    private void drawSearchIcon(DrawContext context, float cx, float cy, int color) {
        Render2DUtil.fillRounded(context, cx - 5.5f, cy - 5.5f, 11f, 11f, 5.5f, color);
        Render2DUtil.fillRounded(context, cx - 3.5f, cy - 3.5f, 7f, 7f, 3.5f, alphaColor(COL_WINDOW));
        for (int i = 0; i < 6; i++) {
            Render2DUtil.fillRounded(context, cx + 2.5f + i * 0.9f, cy + 2.5f + i * 0.9f, 2.4f, 2.4f, 1.2f, color);
        }
    }

    private void drawSettingsIcon(DrawContext context, float cx, float cy, int color) {
        float[] knobOffsets = {-4f, 2f, -1f};
        for (int i = 0; i < 3; i++) {
            float y = cy - 5f + i * 4.2f;
            Render2DUtil.fillRounded(context, cx - 6f, y, 12f, 1.8f, 0.9f, color);
            Render2DUtil.fillRounded(context, cx + knobOffsets[i] - 2f, y - 1.4f, 4f, 4.6f, 2.2f, color);
        }
    }

    private void drawDock(DrawContext context, double mouseX, double mouseY, int accentRgb,
                          int accent, int secondary, boolean newYear) {
        // Small footer captions (hidden on narrow windows where they would
        // collide with the centred dock).
        if (ww >= 430f) {
            Render2DUtil.drawText(context, this.textRenderer, "Visuals+",
                    wx + 18f, wy + wh - 26f, alphaColor(COL_TEXT_MUTED), false);
            String hint = KeybindSetting.keyName(MenuSettings.get().menuKey.getKey()) + " / Esc";
            Render2DUtil.drawText(context, this.textRenderer, hint,
                    wx + ww - 18f - this.textRenderer.getWidth(hint), wy + wh - 26f,
                    alphaColor(COL_TEXT_MUTED), false);
        }

        float[] dock = dockRect();
        Render2DUtil.fillRounded(context, dock[0], dock[1] + 2f, dock[2], dock[3], 15f, alphaColor(0x40000000));
        Render2DUtil.fillRounded(context, dock[0] - 1f, dock[1] - 1f, dock[2] + 2f, dock[3] + 2f, 16f,
                alphaColor(COL_CARD_BORDER));
        Render2DUtil.fillRounded(context, dock[0], dock[1], dock[2], dock[3], 15f, alphaColor(0xFF0D0D14));

        Category[] categories = Category.values();
        for (int i = 0; i < categories.length; i++) {
            Category category = categories[i];
            float[] button = dockButtonRect(i);
            boolean active = !generalPanel && selectedCategory == category;
            boolean hovered = isInside(mouseX, mouseY, button[0], button[1], button[2], button[3]);
            if (active) {
                Render2DUtil.fillRounded(context, button[0] + 4f, button[1] + 5f, button[2] - 8f, button[3] - 10f, 10f,
                        alphaColor(ColorUtil.argb(accentRgb, 62)));
                Render2DUtil.fillRoundedGradient(context, button[0] + 12f, button[1] + button[3] - 5.5f,
                        button[2] - 24f, 2f, 1f,
                        alphaColor(ColorUtil.opaque(accentRgb)),
                        alphaColor(ColorUtil.opaque(secondary)));
            } else if (hovered) {
                Render2DUtil.fillRounded(context, button[0] + 4f, button[1] + 5f, button[2] - 8f, button[3] - 10f, 10f,
                        alphaColor(0x12FFFFFF));
            }
            int iconColor = alphaColor(active || hovered ? COL_TEXT : COL_TEXT_MUTED);
            float cx = button[0] + button[2] / 2f;
            float cy = button[1] + button[3] / 2f - 1.5f;
            switch (i) {
                case 0 -> drawVisualsIcon(context, cx, cy, iconColor, active ? accentRgb : -1);
                case 1 -> drawHudIcon(context, cx, cy, iconColor);
                default -> drawUtilitiesIcon(context, cx, cy, iconColor);
            }
        }
    }

    private void drawVisualsIcon(DrawContext context, float cx, float cy, int color, int glowRgb) {
        if (glowRgb >= 0) {
            Render2DUtil.fillRounded(context, cx - 9f, cy - 7f, 18f, 14f, 7f,
                    alphaColor(ColorUtil.argb(glowRgb, 60)));
        }
        Render2DUtil.fillRounded(context, cx - 7.5f, cy - 4.5f, 15f, 9f, 4.5f, color);
        Render2DUtil.fillRounded(context, cx - 5f, cy - 2.5f, 10f, 5f, 2.5f, alphaColor(0xFF0D0D14));
        Render2DUtil.fillRounded(context, cx - 2.2f, cy - 2.2f, 4.4f, 4.4f, 2.2f, color);
    }

    private void drawHudIcon(DrawContext context, float cx, float cy, int color) {
        float s = 4.4f;
        float gap = 2.2f;
        Render2DUtil.fillRounded(context, cx - s - gap * 0.5f, cy - s - gap * 0.5f, s, s, 1.4f, color);
        Render2DUtil.fillRounded(context, cx + gap * 0.5f, cy - s - gap * 0.5f, s, s, 1.4f, color);
        Render2DUtil.fillRounded(context, cx - s - gap * 0.5f, cy + gap * 0.5f, s, s, 1.4f, color);
        Render2DUtil.fillRounded(context, cx + gap * 0.5f, cy + gap * 0.5f, s, s, 1.4f, color);
    }

    private void drawUtilitiesIcon(DrawContext context, float cx, float cy, int color) {
        float[] knobOffsets = {-3.5f, 3f, -1f};
        for (int i = 0; i < 3; i++) {
            float y = cy - 5f + i * 4.2f;
            Render2DUtil.fillRounded(context, cx - 6.5f, y, 13f, 1.8f, 0.9f, color);
            Render2DUtil.fillRounded(context, cx + knobOffsets[i] - 2f, y - 1.4f, 4f, 4.6f, 2.2f, color);
        }
    }

    // ---------------------------------------------------------------------
    // New Year effects
    // ---------------------------------------------------------------------
    private void drawSnow(DrawContext context, float dt, float density) {
        int count = Math.round(MAX_SNOWFLAKES * ColorUtil.clamp01(density));
        if (count <= 0) {
            return;
        }
        float areaX = wx + 2f;
        float areaY = wy + 2f;
        float areaW = ww - 4f;
        float areaH = wh - 4f;
        enableScissorScaled(context, areaX, areaY, areaW, areaH);
        for (int i = 0; i < count; i++) {
            Snowflake flake = snowflakes.get(i % snowflakes.size());
            flake.y += flake.speed * dt;
            flake.x += (flake.drift + (float) Math.sin(time * 0.9f + flake.phase) * 0.012f) * dt;
            if (flake.y > 1.02f) {
                flake.y = -0.02f;
                flake.x = (flake.x + 0.37f) % 1f;
            }
            if (flake.x < -0.02f) {
                flake.x += 1.04f;
            } else if (flake.x > 1.02f) {
                flake.x -= 1.04f;
            }
            float px = areaX + flake.x * areaW + (float) Math.sin(time * 1.4f + flake.phase) * 4f;
            float py = areaY + flake.y * areaH;
            int alpha = Math.round(flake.opacity * 255f);
            int rgb = (i % 4 == 0) ? (COL_ICE & 0xFFFFFF) : 0xFFFFFF;
            int color = alphaColor(ColorUtil.argb(rgb, alpha));
            Render2DUtil.fillRounded(context, px, py, flake.size, flake.size, flake.size / 2f, color);
            if (flake.size > 2.2f) {
                int spark = alphaColor(ColorUtil.argb(rgb, Math.round(alpha * 0.45f)));
                Render2DUtil.fillRounded(context, px - 1.5f, py + flake.size / 2f - 0.5f, flake.size + 3f, 1f, 0.5f, spark);
                Render2DUtil.fillRounded(context, px + flake.size / 2f - 0.5f, py - 1.5f, 1f, flake.size + 3f, 0.5f, spark);
            }
        }
        disableScissor(context);
    }

    private void drawGarland(DrawContext context) {
        float x1 = wx + 26f;
        float x2 = wx + ww - 26f;
        int count = Math.max(10, Math.round((x2 - x1) / 22f));
        float[] bx = new float[count];
        float[] by = new float[count];
        for (int i = 0; i < count; i++) {
            float t = i / (float) (count - 1);
            bx[i] = x1 + (x2 - x1) * t;
            by[i] = wy + 6f + (float) Math.sin(t * Math.PI * 3f + time * 0.6f) * 1.6f
                    + (float) Math.sin(t * Math.PI) * 1.2f;
        }
        // Thin wire connecting the bulbs.
        int wire = alphaColor(ColorUtil.argb(0xBFD9FF, 85));
        for (int i = 0; i < count - 1; i++) {
            for (int s = 0; s < 4; s++) {
                float t = s / 4f;
                float px = bx[i] + (bx[i + 1] - bx[i]) * t;
                float py = by[i] + (by[i + 1] - by[i]) * t;
                Render2DUtil.fillRounded(context, px, py, 1.2f, 1.2f, 0.6f, wire);
            }
        }
        int[] palette = {0xA8E6FF, 0x7C5CFF, 0xFFFFFF, 0x9B7BFF, 0x4FD1FF};
        for (int i = 0; i < count; i++) {
            float pulse = 0.55f + 0.45f * (float) Math.sin(time * 3f + i * 0.85f);
            int rgb = palette[i % palette.length];
            int glow = alphaColor(ColorUtil.argb(rgb, Math.round(70f * pulse)));
            Render2DUtil.fillRounded(context, bx[i] - 4.5f, by[i] - 4.5f, 9f, 9f, 4.5f, glow);
            int bulb = alphaColor(ColorUtil.argb(ColorUtil.lerpRgb(rgb, 0xFFFFFF, 0.4f), 255));
            Render2DUtil.fillRounded(context, bx[i] - 1.8f, by[i] - 1.8f, 3.6f, 3.6f, 1.8f, bulb);
        }
    }

    // ---------------------------------------------------------------------
    // Card grid
    // ---------------------------------------------------------------------
    private List<Module> visibleModules() {
        List<Module> modules = ModuleManager.getModules(selectedCategory);
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            return modules;
        }
        List<Module> filtered = new ArrayList<>();
        for (Module module : modules) {
            if (module.getName().toLowerCase(Locale.ROOT).contains(query)
                    || module.getDescription().toLowerCase(Locale.ROOT).contains(query)) {
                filtered.add(module);
            }
        }
        return filtered;
    }

    private void layoutCards() {
        cardBounds.clear();
        dotsBounds.clear();
        List<Module> modules = visibleModules();
        if (modules.isEmpty()) {
            contentTotalHeight = 0f;
            contentMaxScroll = 0f;
            scrollByCategory.put(selectedCategory, 0f);
            return;
        }
        float colW = (contentW - CARD_GAP) / 2f;
        float[] colHeights = {0f, 0f};
        float[] offsetsY = new float[modules.size()];
        float[] heights = new float[modules.size()];
        int[] columns = new int[modules.size()];
        for (int i = 0; i < modules.size(); i++) {
            Module module = modules.get(i);
            float expand = ease(expandAnimations.getOrDefault(module, 0f));
            float extra = expand > 0.001f ? settingsBlockHeight(module) * expand : 0f;
            float height = CARD_HEIGHT + extra;
            int col = colHeights[0] <= colHeights[1] ? 0 : 1;
            columns[i] = col;
            offsetsY[i] = colHeights[col];
            heights[i] = height;
            colHeights[col] += height + CARD_GAP;
        }
        contentTotalHeight = Math.max(colHeights[0], colHeights[1]) - CARD_GAP;
        contentMaxScroll = Math.max(0f, contentTotalHeight - contentH);
        float scroll = clampScroll(scrollByCategory.getOrDefault(selectedCategory, 0f), contentMaxScroll);
        scrollByCategory.put(selectedCategory, scroll);
        for (int i = 0; i < modules.size(); i++) {
            float x = contentX + columns[i] * (colW + CARD_GAP);
            float y = contentY + offsetsY[i] - scroll;
            cardBounds.put(modules.get(i), new float[]{x, y, colW, heights[i]});
        }
    }

    private void drawCards(DrawContext context, double mouseX, double mouseY, float dt,
                           int accentRgb, int secondaryRgb) {
        moduleSettingRows.clear();
        List<Module> modules = visibleModules();
        if (modules.isEmpty()) {
            String text = searchQuery.isBlank() ? "No modules in this category" : "No modules match \"" + searchQuery + "\"";
            Render2DUtil.drawCenteredText(context, this.textRenderer, trimText(text, contentW - 40f),
                    contentX + contentW / 2f, contentY + contentH / 2f - 10f, alphaColor(COL_TEXT_MUTED), false);
            if (searchQuery.isBlank() && !ModuleManager.getModules(selectedCategory).isEmpty()) {
                Render2DUtil.drawCenteredText(context, this.textRenderer, "Try another tab",
                        contentX + contentW / 2f, contentY + contentH / 2f + 6f, alphaColor(COL_TEXT_MUTED), false);
            }
            return;
        }
        enableScissorScaled(context, contentX, contentY, contentW, contentH);
        for (Module module : modules) {
            float[] bounds = cardBounds.get(module);
            if (bounds == null) {
                continue;
            }
            if (bounds[1] + bounds[3] < contentY || bounds[1] > contentY + contentH) {
                // Still clear stale setting rows for offscreen modules.
                moduleSettingRows.remove(module);
                continue;
            }
            drawCard(context, module, bounds, mouseX, mouseY, dt, accentRgb, secondaryRgb);
        }
        disableScissor(context);

        if (contentMaxScroll > 0.5f) {
            float scroll = scrollByCategory.getOrDefault(selectedCategory, 0f);
            drawScrollbar(context, contentX + contentW - 3f, contentY + 2f, contentH - 4f,
                    scroll, contentMaxScroll, contentTotalHeight);
        }
    }

    private void drawCard(DrawContext context, Module module, float[] bounds,
                          double mouseX, double mouseY, float dt, int accentRgb, int secondaryRgb) {
        float x = bounds[0];
        float y = bounds[1];
        float w = bounds[2];
        float h = bounds[3];
        boolean mouseInContent = mouseY >= contentY && mouseY < contentY + contentH
                && mouseX >= contentX && mouseX < contentX + contentW;
        boolean hovered = mouseInContent && isInside(mouseX, mouseY, x, y, w, h);
        boolean expanded = module == expandedModule;

        float hover = animate(hoverAnimations, module, hovered && !expanded ? 1f : 0f, dt, 16f);
        float toggle = toggleAnimations.getOrDefault(module, module.isEnabled() ? 1f : 0f);
        float expand = ease(expandAnimations.getOrDefault(module, 0f));

        // Shadow, border and body.
        Render2DUtil.fillRounded(context, x, y + 2f, w, h, 11f, alphaColor(0x28000000));
        int borderBase = ColorUtil.lerpColor(COL_CARD_BORDER, ColorUtil.opaque(accentRgb), hover * 0.35f);
        if (expanded) {
            borderBase = ColorUtil.lerpColor(borderBase, ColorUtil.opaque(accentRgb), 0.55f);
        }
        Render2DUtil.fillRounded(context, x - 1f, y - 1f, w + 2f, h + 2f, 12f, alphaColor(borderBase));
        int bodyColor = ColorUtil.lerpColor(COL_CARD, COL_CARD_HOVER, hover * 0.75f);
        Render2DUtil.fillRounded(context, x, y, w, h, 11f, alphaColor(bodyColor));

        if (expanded && h > CARD_HEIGHT + 3f) {
            float settingsHeight = h - CARD_HEIGHT;
            Render2DUtil.fillRounded(context, x + 5f, y + CARD_HEIGHT, w - 10f,
                    Math.max(1f, settingsHeight - 5f), 9f, alphaColor(COL_SETTINGS_BG));
        }

        // Enabled accent stripe.
        if (toggle > 0.01f) {
            int stripe = alphaColor(ColorUtil.argb(accentRgb, Math.round(225f * ColorUtil.clamp01(toggle))));
            Render2DUtil.fillRounded(context, x + 5f, y + (CARD_HEIGHT - 18f) / 2f, 2.5f, 18f, 1.25f, stripe);
        }

        float textLeft = x + 14f;
        float textMaxWidth = Math.max(30f, w - 14f - 12f - SWITCH_WIDTH - 6f - DOTS_SIZE - 10f);
        int nameColor = ColorUtil.lerpColor(COL_TEXT_MUTED, COL_TEXT, ColorUtil.clamp01(Math.max(toggle, hover * 0.65f)));
        Render2DUtil.drawText(context, this.textRenderer, trimText(module.getName(), textMaxWidth),
                textLeft, y + 10f, alphaColor(nameColor), toggle > 0.5f);
        Render2DUtil.drawText(context, this.textRenderer, trimText(module.getDescription(), textMaxWidth),
                textLeft, y + 22f, alphaColor(ColorUtil.withAlpha(COL_TEXT_MUTED, 0.9f)), false);

        // Pill toggle.
        float dotsX = x + w - 10f - DOTS_SIZE;
        float dotsY = y + (CARD_HEIGHT - DOTS_SIZE) / 2f;
        float toggleX = dotsX - 6f - SWITCH_WIDTH;
        float toggleY = y + (CARD_HEIGHT - SWITCH_HEIGHT) / 2f;
        drawSwitch(context, toggleX, toggleY, toggle, accentRgb);

        // "•••" settings button.
        boolean dotsHovered = hovered && isInside(mouseX, mouseY, dotsX, dotsY, DOTS_SIZE, DOTS_SIZE);
        if (expanded) {
            Render2DUtil.fillRounded(context, dotsX, dotsY, DOTS_SIZE, DOTS_SIZE, 7f,
                    alphaColor(ColorUtil.argb(accentRgb, 64)));
        } else if (dotsHovered) {
            Render2DUtil.fillRounded(context, dotsX, dotsY, DOTS_SIZE, DOTS_SIZE, 7f, alphaColor(0x16FFFFFF));
        }
        int dotsColor = expanded ? alphaColor(ColorUtil.opaque(accentRgb))
                : alphaColor(dotsHovered ? COL_TEXT : COL_TEXT_DIM);
        float dotsCenterX = dotsX + DOTS_SIZE / 2f;
        float dotsCenterY = dotsY + DOTS_SIZE / 2f;
        for (int i = -1; i <= 1; i++) {
            Render2DUtil.fillRounded(context, dotsCenterX + i * 5f - 1.5f, dotsCenterY - 1.5f, 3f, 3f, 1.5f, dotsColor);
        }
        dotsBounds.put(module, new float[]{dotsX, dotsY, DOTS_SIZE, DOTS_SIZE});

        // Expanded settings panel.
        if (expand > 0.001f) {
            float settingsHeight = h - CARD_HEIGHT;
            if (settingsHeight > 2f) {
                drawModuleSettings(context, module, x, y, w, h, mouseX, mouseY, dt, accentRgb);
            }
        }
    }

    private void drawModuleSettings(DrawContext context, Module module, float cardX, float cardY, float cardW,
                                    float cardH, double mouseX, double mouseY, float dt, int accentRgb) {
        List<SettingRow> rows = new ArrayList<>();
        moduleSettingRows.put(module, rows);
        float rowX = cardX + 12f;
        float rowW = cardW - 24f;
        float rowY = cardY + CARD_HEIGHT + SETTINGS_PADDING;
        float limit = cardY + cardH - 5f;
        for (Setting<?> setting : module.getSettings()) {
            int height = settingHeight(setting);
            if (rowY + height > limit + 0.5f) {
                break;
            }
            drawSetting(context, setting, rowX, rowY, rowW, height, mouseX, mouseY, dt, accentRgb);
            rows.add(new SettingRow(setting, rowX, rowY, rowW, height));
            rowY += height;
        }
    }

    private void drawGeneralPanel(DrawContext context, double mouseX, double mouseY, float dt, int accentRgb) {
        generalSettingRows.clear();
        List<Setting<?>> settings = MenuSettings.get().getSettings();
        float total = 48f + 8f;
        for (Setting<?> setting : settings) {
            total += settingHeight(setting);
        }
        generalMaxScroll = Math.max(0f, total - contentH);
        generalScroll = clampScroll(generalScroll, generalMaxScroll);

        Render2DUtil.fillRounded(context, contentX - 1f, contentY - 1f, contentW + 2f, contentH + 2f, 13f,
                alphaColor(COL_CARD_BORDER));
        Render2DUtil.fillRounded(context, contentX, contentY, contentW, contentH, 12f, alphaColor(COL_CARD));

        Render2DUtil.fillRounded(context, contentX + 16f, contentY + 15f, 4f, 18f, 2f,
                alphaColor(ColorUtil.opaque(accentRgb)));
        Render2DUtil.drawText(context, this.textRenderer, "General Settings",
                contentX + 28f, contentY + 14f, alphaColor(COL_TEXT), true);
        Render2DUtil.drawText(context, this.textRenderer, "Interface, New Year effects & keybinds",
                contentX + 28f, contentY + 27f, alphaColor(COL_TEXT_MUTED), false);
        context.fill(Math.round(contentX + 14f), Math.round(contentY + 44f),
                Math.round(contentX + contentW - 14f), Math.round(contentY + 44f) + 1, alphaColor(0x18FFFFFF));

        float rowX = contentX + 14f;
        float rowW = contentW - 28f;
        float rowY = contentY + 50f - generalScroll;
        enableScissorScaled(context, contentX + 1f, contentY + 45f, contentW - 2f, contentH - 46f);
        for (Setting<?> setting : settings) {
            int height = settingHeight(setting);
            if (rowY + height >= contentY + 45f && rowY <= contentY + contentH) {
                drawSetting(context, setting, rowX, rowY, rowW, height, mouseX, mouseY, dt, accentRgb);
                generalSettingRows.add(new SettingRow(setting, rowX, rowY, rowW, height));
            }
            rowY += height;
        }
        disableScissor(context);

        if (generalMaxScroll > 0.5f) {
            drawScrollbar(context, contentX + contentW - 8f, contentY + 48f, contentH - 54f,
                    generalScroll, generalMaxScroll, total);
        }
    }

    private void drawScrollbar(DrawContext context, float x, float y, float height,
                               float scroll, float maxScroll, float totalHeight) {
        Render2DUtil.fillRounded(context, x, y, 3f, height, 1.5f, alphaColor(0x14FFFFFF));
        float thumbHeight = Math.max(18f, height * (height / Math.max(1f, totalHeight)));
        thumbHeight = Math.min(height, thumbHeight);
        float travel = Math.max(0f, height - thumbHeight);
        float thumbY = y + travel * ColorUtil.clamp01(scroll / Math.max(0.001f, maxScroll));
        Render2DUtil.fillRounded(context, x, thumbY, 3f, thumbHeight, 1.5f, alphaColor(0x99FFFFFF));
    }

    // ---------------------------------------------------------------------
    // Setting widgets
    // ---------------------------------------------------------------------
    private void drawSetting(DrawContext context, Setting<?> setting, float x, float y, float w, float h,
                             double mouseX, double mouseY, float dt, int accentRgb) {
        boolean hovered = isInside(mouseX, mouseY, x, y, w, h);
        boolean listening = setting instanceof KeybindSetting keybind && keybind.isListening();
        boolean active = hovered || draggedSlider == setting || draggedColor == setting || listening;
        if (active) {
            Render2DUtil.fillRounded(context, x, y, w, Math.max(4f, h - 2f), 7f, alphaColor(0x10FFFFFF));
        }
        int accent = ColorUtil.opaque(accentRgb);

        if (setting instanceof ToggleSetting toggle) {
            Render2DUtil.drawText(context, this.textRenderer, toggle.getName(), x + 8f,
                    y + (h - this.textRenderer.fontHeight) / 2f, alphaColor(COL_TEXT_DIM), false);
            float anim = animate(settingToggleAnimations, toggle, toggle.get() ? 1f : 0f, dt, 16f);
            drawSwitch(context, x + w - 8f - SWITCH_WIDTH, y + (h - SWITCH_HEIGHT) / 2f, anim, accentRgb);
        } else if (setting instanceof SliderSetting slider) {
            Render2DUtil.drawText(context, this.textRenderer, slider.getName(), x + 8f, y + 5f,
                    alphaColor(COL_TEXT_DIM), false);
            String value = slider.getDisplayValue();
            Render2DUtil.drawText(context, this.textRenderer, value,
                    x + w - 8f - this.textRenderer.getWidth(value), y + 5f,
                    alphaColor(ColorUtil.opaque(accentRgb)), false);
            float progress = animate(sliderAnimations, slider, slider.getProgress(), dt,
                    draggedSlider == slider ? 32f : 24f);
            progress = ColorUtil.clamp01(progress);
            float trackX = x + 8f;
            float trackW = w - 16f;
            float trackY = y + 22f;
            Render2DUtil.fillRounded(context, trackX, trackY, trackW, 4f, 2f, alphaColor(COL_TRACK));
            if (progress > 0.002f) {
                Render2DUtil.fillRoundedGradient(context, trackX, trackY, Math.max(4f, trackW * progress), 4f, 2f,
                        alphaColor(ColorUtil.opaque(accentRgb)),
                        alphaColor(ColorUtil.opaque(ColorUtil.lerpRgb(accentRgb, 0xFFFFFF, 0.32f))));
            }
            float knobX = trackX + trackW * progress;
            float knobCenterY = trackY + 2f;
            Render2DUtil.fillRounded(context, knobX - 5.5f, knobCenterY - 5.5f, 11f, 11f, 5.5f,
                    alphaColor(ColorUtil.argb(accentRgb, 64)));
            Render2DUtil.fillRounded(context, knobX - 4.5f, knobCenterY - 4.5f, 9f, 9f, 4.5f, alphaColor(COL_KNOB));
        } else if (setting instanceof ModeSetting mode) {
            Render2DUtil.drawText(context, this.textRenderer, mode.getName(), x + 8f,
                    y + (h - this.textRenderer.fontHeight) / 2f, alphaColor(COL_TEXT_DIM), false);
            float pillW = modePillWidth(w);
            float pillH = 18f;
            float pillX = x + w - 8f - pillW;
            float pillY = y + (h - pillH) / 2f;
            Render2DUtil.fillRounded(context, pillX, pillY, pillW, pillH, 9f, alphaColor(COL_TRACK));
            int pillText = alphaColor(COL_TEXT);
            Render2DUtil.drawCenteredText(context, this.textRenderer, mode.getMode(),
                    pillX + pillW / 2f, pillY + (pillH - this.textRenderer.fontHeight) / 2f, pillText, false);
            Render2DUtil.drawText(context, this.textRenderer, "<", pillX + 7f,
                    pillY + (pillH - this.textRenderer.fontHeight) / 2f, alphaColor(COL_TEXT_MUTED), false);
            Render2DUtil.drawText(context, this.textRenderer, ">", pillX + pillW - 12f,
                    pillY + (pillH - this.textRenderer.fontHeight) / 2f, alphaColor(COL_TEXT_MUTED), false);
        } else if (setting instanceof KeybindSetting keybind) {
            Render2DUtil.drawText(context, this.textRenderer, keybind.getName(), x + 8f,
                    y + (h - this.textRenderer.fontHeight) / 2f, alphaColor(COL_TEXT_DIM), false);
            String keyName = keybind.isListening() ? "..." : keybind.getKeyName();
            float maxPillW = Math.max(44f, w - 16f - this.textRenderer.getWidth(keybind.getName()) - 12f);
            float pillW = Math.min(maxPillW, Math.max(58f, this.textRenderer.getWidth(keyName) + 20f));
            float pillH = 18f;
            float pillX = x + w - 8f - pillW;
            float pillY = y + (h - pillH) / 2f;
            if (keybind.isListening()) {
                Render2DUtil.fillRounded(context, pillX - 1f, pillY - 1f, pillW + 2f, pillH + 2f, 10f,
                        alphaColor(ColorUtil.opaque(accentRgb)));
                Render2DUtil.fillRounded(context, pillX, pillY, pillW, pillH, 9f,
                        alphaColor(ColorUtil.argb(accentRgb, 70)));
            } else {
                Render2DUtil.fillRounded(context, pillX, pillY, pillW, pillH, 9f, alphaColor(COL_TRACK));
            }
            String shown = trimText(keyName, pillW - 10f);
            Render2DUtil.drawCenteredText(context, this.textRenderer, shown,
                    pillX + pillW / 2f, pillY + (pillH - this.textRenderer.fontHeight) / 2f,
                    alphaColor(keybind.isListening() ? COL_TEXT : (keybind.isBound() ? COL_TEXT : COL_TEXT_MUTED)), false);
        } else if (setting instanceof ColorSetting color) {
            drawColorSetting(context, color, x, y, w, h, mouseX, mouseY, accentRgb);
        } else {
            Render2DUtil.drawText(context, this.textRenderer, setting.getName(), x + 8f,
                    y + (h - this.textRenderer.fontHeight) / 2f, alphaColor(COL_TEXT_DIM), false);
            String value = setting.getDisplayValue();
            Render2DUtil.drawText(context, this.textRenderer, value,
                    x + w - 8f - this.textRenderer.getWidth(value),
                    y + (h - this.textRenderer.fontHeight) / 2f, alphaColor(COL_TEXT), false);
        }
    }

    private void drawColorSetting(DrawContext context, ColorSetting color, float x, float y, float w, float h,
                                  double mouseX, double mouseY, int accentRgb) {
        Render2DUtil.drawText(context, this.textRenderer, color.getName(), x + 8f, y + 5f,
                alphaColor(COL_TEXT_DIM), false);

        // Rainbow toggle pill.
        float pillX = x + w - 8f - COLOR_RAINBOW_WIDTH;
        float pillY = y + 3f;
        boolean pillHovered = isInside(mouseX, mouseY, pillX, pillY, COLOR_RAINBOW_WIDTH, COLOR_RAINBOW_HEIGHT);
        if (color.isRainbow()) {
            int rgb = color.getColor() & 0xFFFFFF;
            Render2DUtil.fillRoundedGradient(context, pillX, pillY, COLOR_RAINBOW_WIDTH, COLOR_RAINBOW_HEIGHT, 8f,
                    alphaColor(ColorUtil.opaque(rgb)),
                    alphaColor(ColorUtil.opaque(ColorUtil.shiftHue(rgb, 0.16f))));
            Render2DUtil.drawCenteredText(context, this.textRenderer, "RAINBOW",
                    pillX + COLOR_RAINBOW_WIDTH / 2f,
                    pillY + (COLOR_RAINBOW_HEIGHT - this.textRenderer.fontHeight) / 2f,
                    alphaColor(0xFFFFFFFF), true);
        } else {
            Render2DUtil.fillRounded(context, pillX, pillY, COLOR_RAINBOW_WIDTH, COLOR_RAINBOW_HEIGHT, 8f,
                    alphaColor(pillHovered ? 0x20FFFFFF : COL_TRACK));
            Render2DUtil.drawCenteredText(context, this.textRenderer, "RAINBOW",
                    pillX + COLOR_RAINBOW_WIDTH / 2f,
                    pillY + (COLOR_RAINBOW_HEIGHT - this.textRenderer.fontHeight) / 2f,
                    alphaColor(pillHovered ? COL_TEXT_DIM : COL_TEXT_MUTED), false);
        }

        // Presets: first row regular, second row winter / new-year colours.
        int[] presets = ColorSetting.presets();
        float startX = x + 8f;
        float startY = y + COLOR_PRESET_START_Y;
        for (int i = 0; i < presets.length; i++) {
            int col = i % COLOR_PRESET_COLUMNS;
            int row = i / COLOR_PRESET_COLUMNS;
            float sx = startX + col * (COLOR_PRESET_SWATCH + COLOR_PRESET_GAP);
            float sy = startY + row * (COLOR_PRESET_SWATCH + COLOR_PRESET_GAP);
            int preset = presets[i];
            boolean selected = !color.isRainbow() && color.getRgb() == (preset & 0xFFFFFF);
            boolean swatchHovered = isInside(mouseX, mouseY, sx, sy, COLOR_PRESET_SWATCH, COLOR_PRESET_SWATCH);
            if (selected) {
                Render2DUtil.fillRounded(context, sx - 1.5f, sy - 1.5f,
                        COLOR_PRESET_SWATCH + 3f, COLOR_PRESET_SWATCH + 3f, 4f,
                        alphaColor(ColorUtil.opaque(accentRgb)));
            } else if (swatchHovered) {
                Render2DUtil.fillRounded(context, sx - 1.5f, sy - 1.5f,
                        COLOR_PRESET_SWATCH + 3f, COLOR_PRESET_SWATCH + 3f, 4f, alphaColor(0x66FFFFFF));
            } else if (i >= ColorSetting.WINTER_PRESET_START) {
                Render2DUtil.fillRounded(context, sx - 1f, sy - 1f,
                        COLOR_PRESET_SWATCH + 2f, COLOR_PRESET_SWATCH + 2f, 3.5f, alphaColor(0x33A8E6FF));
            }
            Render2DUtil.fillRounded(context, sx, sy, COLOR_PRESET_SWATCH, COLOR_PRESET_SWATCH, 3f,
                    alphaColor(ColorUtil.opaque(preset)));
        }

        // Hue slider.
        float barX = x + 8f;
        float barW = w - 16f;
        float hueY = y + COLOR_HUE_Y;
        drawHueBar(context, barX, hueY, barW, COLOR_BAR_HEIGHT);
        float hueKnobX = barX + barW * color.getHue();
        drawColorKnob(context, hueKnobX, hueY + COLOR_BAR_HEIGHT / 2f, accentRgb);

        // Alpha slider.
        float alphaY = y + COLOR_ALPHA_Y;
        drawAlphaBar(context, color, barX, alphaY, barW, COLOR_BAR_HEIGHT);
        float alphaKnobX = barX + barW * color.getAlphaProgress();
        drawColorKnob(context, alphaKnobX, alphaY + COLOR_BAR_HEIGHT / 2f, accentRgb);

        // Hex + opacity readout.
        String hex = String.format(Locale.ROOT, "#%06X", color.getRgb());
        String alphaText = Math.round(color.getAlphaProgress() * 100f) + "%";
        Render2DUtil.drawText(context, this.textRenderer, hex, x + 8f, y + COLOR_INFO_Y,
                alphaColor(color.isRainbow() ? accentRgb | 0xFF000000 : COL_TEXT_DIM), false);
        Render2DUtil.drawText(context, this.textRenderer, alphaText,
                x + w - 8f - this.textRenderer.getWidth(alphaText), y + COLOR_INFO_Y,
                alphaColor(COL_TEXT_DIM), false);
    }

    private void drawHueBar(DrawContext context, float x, float y, float w, float h) {
        Render2DUtil.fillRounded(context, x, y, w, h, h / 2f, alphaColor(COL_TRACK));
        int steps = Math.max(12, Math.round(w / 2f));
        float innerX = x + 2f;
        float innerW = Math.max(1f, w - 4f);
        for (int i = 0; i < steps; i++) {
            float t = i / (float) Math.max(1, steps - 1);
            int rgb = ColorUtil.hsvToRgb(t, 0.82f, 1f);
            int color = alphaColor(ColorUtil.opaque(rgb));
            int x1 = Math.round(innerX + innerW * i / steps);
            int x2 = Math.round(innerX + innerW * (i + 1) / steps);
            if (x2 > x1) {
                context.fill(x1, Math.round(y + 1f), x2, Math.round(y + h - 1f), color);
            }
        }
    }

    private void drawAlphaBar(DrawContext context, ColorSetting color, float x, float y, float w, float h) {
        Render2DUtil.fillRounded(context, x, y, w, h, h / 2f, alphaColor(COL_TRACK));
        int rgb = color.getColor() & 0xFFFFFF;
        int steps = Math.max(12, Math.round(w / 2f));
        float innerX = x + 2f;
        float innerW = Math.max(1f, w - 4f);
        for (int i = 0; i < steps; i++) {
            float t = (i + 0.5f) / steps;
            int barColor = alphaColor(ColorUtil.argb(rgb, Math.round(255f * t)));
            int x1 = Math.round(innerX + innerW * i / steps);
            int x2 = Math.round(innerX + innerW * (i + 1) / steps);
            if (x2 > x1) {
                context.fill(x1, Math.round(y + 1f), x2, Math.round(y + h - 1f), barColor);
            }
        }
    }

    private void drawColorKnob(DrawContext context, float centerX, float centerY, int accentRgb) {
        Render2DUtil.fillRounded(context, centerX - 5.5f, centerY - 5.5f, 11f, 11f, 5.5f,
                alphaColor(ColorUtil.argb(accentRgb, 80)));
        Render2DUtil.fillRounded(context, centerX - 4.5f, centerY - 4.5f, 9f, 9f, 4.5f, alphaColor(COL_KNOB));
    }

    private void drawSwitch(DrawContext context, float x, float y, float anim, int accentRgb) {
        anim = ColorUtil.clamp01(anim);
        int trackRgb = ColorUtil.lerpRgb(COL_TRACK_RGB, accentRgb, anim);
        if (anim > 0.02f) {
            Render2DUtil.fillRounded(context, x - 1f, y - 1f, SWITCH_WIDTH + 2f, SWITCH_HEIGHT + 2f,
                    (SWITCH_HEIGHT + 2f) / 2f,
                    alphaColor(ColorUtil.argb(accentRgb, Math.round(55f * anim))));
        }
        Render2DUtil.fillRounded(context, x, y, SWITCH_WIDTH, SWITCH_HEIGHT, SWITCH_HEIGHT / 2f,
                alphaColor(ColorUtil.opaque(trackRgb)));
        float knobX = x + 2.5f + anim * (SWITCH_WIDTH - 5f - 11f);
        Render2DUtil.fillRounded(context, knobX, y + 3.6f, 11f, 11f, 5.5f, alphaColor(0x38000000));
        Render2DUtil.fillRounded(context, knobX, y + 2.5f, 11f, 11f, 5.5f, alphaColor(COL_KNOB));
        if (anim > 0.5f) {
            Render2DUtil.fillRounded(context, knobX + 3.5f, y + 5.5f, 4f, 4f, 2f,
                    alphaColor(ColorUtil.argb(accentRgb, Math.round((anim - 0.5f) * 2f * 190f))));
        }
    }

    private static float modePillWidth(float rowWidth) {
        return Math.min(122f, Math.max(70f, Math.round(rowWidth * 0.46f)));
    }

    private String trimText(String text, float maxWidth) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (this.textRenderer.getWidth(text) <= maxWidth) {
            return text;
        }
        String result = text;
        while (result.length() > 1 && this.textRenderer.getWidth(result + "...") > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "...";
    }

    private static int settingHeight(Setting<?> setting) {
        if (setting instanceof ToggleSetting) {
            return SETTING_TOGGLE_HEIGHT;
        }
        if (setting instanceof SliderSetting) {
            return SETTING_SLIDER_HEIGHT;
        }
        if (setting instanceof ColorSetting) {
            return SETTING_COLOR_HEIGHT;
        }
        if (setting instanceof KeybindSetting) {
            return SETTING_KEYBIND_HEIGHT;
        }
        if (setting instanceof ModeSetting) {
            return SETTING_MODE_HEIGHT;
        }
        return SETTING_MODE_HEIGHT;
    }

    private static int settingsBlockHeight(Module module) {
        int height = Math.round(SETTINGS_PADDING * 2f) + 4;
        for (Setting<?> setting : module.getSettings()) {
            height += settingHeight(setting);
        }
        return height;
    }

    // ---------------------------------------------------------------------
    // Geometry helpers
    // ---------------------------------------------------------------------
    private float[] tabRect(Category category) {
        float x = wx + 22f;
        for (Category c : Category.values()) {
            float width = this.textRenderer.getWidth(c.getDisplayName()) + 22f;
            if (c == category) {
                return new float[]{x, wy + 14f, width, 26f};
            }
            x += width + 4f;
        }
        return new float[]{0f, 0f, 0f, 0f};
    }

    private float[] searchButtonRect() {
        return new float[]{wx + ww - 78f, wy + 14f, 26f, 26f};
    }

    private float[] settingsButtonRect() {
        return new float[]{wx + ww - 44f, wy + 14f, 26f, 26f};
    }

    private float[] searchFieldRect() {
        float right = wx + ww - 86f;
        float[] lastTab = tabRect(Category.UTILITIES);
        float tabsEnd = lastTab[0] + lastTab[2];
        // On narrow windows there is not enough room between the tabs and the
        // top-right buttons, so the field slides over the (inactive) tabs
        // instead of overlapping the icon buttons.
        float x = Math.max(wx + 22f, Math.min(tabsEnd + 10f, right - 170f));
        float width = Math.max(40f, right - x);
        return new float[]{x, wy + 15f, width, 24f};
    }

    private float[] dockRect() {
        float dockW = 156f;
        float dockH = 30f;
        return new float[]{wx + (ww - dockW) / 2f, wy + wh - dockH - 10f, dockW, dockH};
    }

    private float[] dockButtonRect(int index) {
        float[] dock = dockRect();
        float buttonW = dock[2] / 3f;
        return new float[]{dock[0] + index * buttonW, dock[1], buttonW, dock[3]};
    }

    private void enableScissorScaled(DrawContext context, float x, float y, float width, float height) {
        float centerX = this.width / 2f;
        float centerY = this.height / 2f;
        float s = currentScale;
        int x1 = (int) Math.floor(centerX + (x - centerX) * s);
        int y1 = (int) Math.floor(centerY + (y - centerY) * s);
        int x2 = (int) Math.ceil(centerX + (x + width - centerX) * s);
        int y2 = (int) Math.ceil(centerY + (y + height - centerY) * s);
        if (x2 <= x1) {
            x2 = x1 + 1;
        }
        if (y2 <= y1) {
            y2 = y1 + 1;
        }
        context.enableScissor(x1, y1, x2, y2);
    }

    private void disableScissor(DrawContext context) {
        context.disableScissor();
    }

    private double toWindowX(double mouseX) {
        double centerX = this.width / 2.0;
        return centerX + (mouseX - centerX) / Math.max(0.01f, currentScale);
    }

    private double toWindowY(double mouseY) {
        double centerY = this.height / 2.0;
        return centerY + (mouseY - centerY) / Math.max(0.01f, currentScale);
    }

    private int alphaColor(int color) {
        return ColorUtil.withAlpha(color, windowAlpha);
    }

    private void drawCornerBrackets(DrawContext context, float x, float y, float w, float h,
                                    float length, float thickness, int color) {
        float half = thickness / 2f;
        Render2DUtil.fillRounded(context, x, y, length, thickness, half, color);
        Render2DUtil.fillRounded(context, x, y, thickness, length, half, color);
        Render2DUtil.fillRounded(context, x + w - length, y, length, thickness, half, color);
        Render2DUtil.fillRounded(context, x + w - thickness, y, thickness, length, half, color);
        Render2DUtil.fillRounded(context, x, y + h - thickness, length, thickness, half, color);
        Render2DUtil.fillRounded(context, x, y + h - length, thickness, length, half, color);
        Render2DUtil.fillRounded(context, x + w - length, y + h - thickness, length, thickness, half, color);
        Render2DUtil.fillRounded(context, x + w - thickness, y + h - length, thickness, length, half, color);
    }

    // ---------------------------------------------------------------------
    // HUD editing
    // ---------------------------------------------------------------------
    private void drawHudPreviews(DrawContext context, int mouseX, int mouseY) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.world == null) {
            return;
        }
        for (Module module : ModuleManager.getModules()) {
            if (module.isEnabled() && module instanceof HudElement hud) {
                hud.renderHudPreview(context, client);
            }
        }
        HudElement highlight = draggingHud != null ? draggingHud : hoveredHud;
        if (highlight != null && !closing) {
            int[] bounds = highlight.getHudBounds(context.getScaledWindowWidth(), context.getScaledWindowHeight());
            int accent = MenuSettings.get().accent.getColor() & 0xFFFFFF;
            drawCornerBrackets(context, bounds[0] - 3f, bounds[1] - 3f,
                    bounds[2] + 6f, bounds[3] + 6f, 12f, 2f, ColorUtil.argb(accent, 230));
            String hint = String.format(Locale.ROOT, "Drag  •  Wheel  %.2fx", highlight.getHudScale());
            float hintW = this.textRenderer.getWidth(hint) + 14f;
            float hintX = Math.max(4f, Math.min(this.width - hintW - 4f, bounds[0] + bounds[2] / 2f - hintW / 2f));
            float hintY = bounds[1] > 24 ? bounds[1] - 21f : bounds[1] + bounds[3] + 6f;
            Render2DUtil.fillRounded(context, hintX, hintY, hintW, 16f, 6f, 0xDD0D0D14);
            Render2DUtil.fillRounded(context, hintX - 1f, hintY - 1f, hintW + 2f, 18f, 7f,
                    ColorUtil.argb(accent, 120));
            Render2DUtil.fillRounded(context, hintX, hintY, hintW, 16f, 6f, 0xEE0D0D14);
            Render2DUtil.drawCenteredText(context, this.textRenderer, hint, hintX + hintW / 2f, hintY + 4f,
                    0xFFEAF2FF, false);
        }
    }

    private HudElement findHudElementAt(double mouseX, double mouseY) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.world == null) {
            return null;
        }
        List<Module> modules = ModuleManager.getModules();
        for (int i = modules.size() - 1; i >= 0; i--) {
            Module module = modules.get(i);
            if (!module.isEnabled() || !(module instanceof HudElement hud) || !hud.isHudDraggable()) {
                continue;
            }
            int[] bounds = hud.getHudBounds(this.width, this.height);
            if (isInside(mouseX, mouseY, bounds[0], bounds[1], bounds[2], bounds[3])) {
                return hud;
            }
        }
        return null;
    }

    private boolean startHudDrag(double mouseX, double mouseY) {
        HudElement hud = findHudElementAt(mouseX, mouseY);
        if (hud == null) {
            return false;
        }
        int[] bounds = hud.getHudBounds(this.width, this.height);
        draggingHud = hud;
        hudDragOffsetX = (int) Math.round(mouseX) - bounds[0];
        hudDragOffsetY = (int) Math.round(mouseY) - bounds[1];
        return true;
    }

    private boolean dragHud(double mouseX, double mouseY) {
        if (draggingHud == null) {
            return false;
        }
        draggingHud.setHudTopLeft((int) Math.round(mouseX) - hudDragOffsetX,
                (int) Math.round(mouseY) - hudDragOffsetY, this.width, this.height);
        return true;
    }

    // ---------------------------------------------------------------------
    // Input: mouse
    // ---------------------------------------------------------------------
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closing || openProgress < 0.98f) {
            return true;
        }
        if (handleClick(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean handleClick(double mouseX, double mouseY, int button) {
        double mx = toWindowX(mouseX);
        double my = toWindowY(mouseY);
        boolean insideWindow = isInside(mx, my, wx, wy, ww, wh);

        if (!insideWindow) {
            if (button == 0 && startHudDrag(mouseX, mouseY)) {
                return true;
            }
            return false;
        }

        // Top-right icon buttons.
        float[] searchBtn = searchButtonRect();
        if (isInside(mx, my, searchBtn[0], searchBtn[1], searchBtn[2], searchBtn[3])) {
            if (button == 0) {
                searchActive = !searchActive;
                if (!searchActive) {
                    searchQuery = "";
                } else {
                    generalPanel = false;
                }
            }
            return true;
        }
        float[] settingsBtn = settingsButtonRect();
        if (isInside(mx, my, settingsBtn[0], settingsBtn[1], settingsBtn[2], settingsBtn[3])) {
            if (button == 0) {
                generalPanel = !generalPanel;
                searchActive = false;
                generalScroll = 0f;
            }
            return true;
        }

        // Search field.
        if (searchActive) {
            float[] field = searchFieldRect();
            if (isInside(mx, my, field[0], field[1], field[2], field[3])) {
                return true;
            }
        }

        // Category tabs.
        for (Category category : Category.values()) {
            float[] rect = tabRect(category);
            if (isInside(mx, my, rect[0], rect[1], rect[2], rect[3])) {
                if (button == 0) {
                    selectCategory(category);
                }
                return true;
            }
        }

        // Bottom dock.
        Category[] categories = Category.values();
        for (int i = 0; i < categories.length; i++) {
            float[] rect = dockButtonRect(i);
            if (isInside(mx, my, rect[0], rect[1], rect[2], rect[3])) {
                if (button == 0) {
                    selectCategory(categories[i]);
                }
                return true;
            }
        }

        if (generalPanel) {
            for (SettingRow row : generalSettingRows) {
                if (isInside(mx, my, row.x(), row.y(), row.w(), row.h())
                        && my >= contentY + 45f && my < contentY + contentH) {
                    handleSettingClick(row.setting(), row.x(), row.y(), row.w(), row.h(), mx, my, button);
                    return true;
                }
            }
            if (button == 0) {
                searchActive = false;
            }
            return true;
        }

        // Module cards.
        if (searchActive) {
            searchActive = false;
        }
        if (my >= contentY && my < contentY + contentH && mx >= contentX && mx < contentX + contentW) {
            for (Map.Entry<Module, float[]> entry : cardBounds.entrySet()) {
                Module module = entry.getKey();
                float[] bounds = entry.getValue();
                if (!isInside(mx, my, bounds[0], bounds[1], bounds[2], bounds[3])) {
                    continue;
                }
                // Settings rows inside the expanded card.
                List<SettingRow> rows = moduleSettingRows.get(module);
                if (rows != null) {
                    for (SettingRow row : rows) {
                        if (isInside(mx, my, row.x(), row.y(), row.w(), row.h())) {
                            handleSettingClick(row.setting(), row.x(), row.y(), row.w(), row.h(), mx, my, button);
                            return true;
                        }
                    }
                }
                // "•••" button opens / closes the settings panel.
                float[] dots = dotsBounds.get(module);
                if (dots != null && isInside(mx, my, dots[0], dots[1], dots[2], dots[3])) {
                    if (button == 0 || button == 1) {
                        toggleExpanded(module);
                    }
                    return true;
                }
                // Right-click anywhere on the card also expands settings.
                if (button == 1) {
                    if (module.hasSettings()) {
                        toggleExpanded(module);
                    }
                    return true;
                }
                if (button == 0) {
                    module.toggle();
                    return true;
                }
                return true;
            }
        }
        return true;
    }

    private void handleSettingClick(Setting<?> setting, float x, float y, float w, float h,
                                    double mx, double my, int button) {
        if (setting instanceof ToggleSetting toggle) {
            if (button == 0) {
                toggle.toggle();
            }
            return;
        }
        if (setting instanceof SliderSetting slider) {
            if (button == 0) {
                draggedSlider = slider;
                dragTrackX = Math.round(x + 8f);
                dragTrackWidth = Math.max(1, Math.round(w - 16f));
                updateSlider(slider, mx);
            }
            return;
        }
        if (setting instanceof ModeSetting mode) {
            if (button == 1) {
                mode.cycle(-1);
                return;
            }
            if (button == 0) {
                float pillW = modePillWidth(w);
                float pillX = x + w - 8f - pillW;
                float pillY = y + (h - 18f) / 2f;
                if (isInside(mx, my, pillX, pillY, pillW, 18f)) {
                    if (mx < pillX + pillW * 0.5f) {
                        mode.cycle(-1);
                    } else {
                        mode.cycle(1);
                    }
                }
            }
            return;
        }
        if (setting instanceof KeybindSetting keybind) {
            if (button == 0) {
                stopListening();
                listeningKeybind = keybind;
                keybind.setListening(true);
            } else if (button == 1) {
                stopListening();
                keybind.reset();
            }
            return;
        }
        if (setting instanceof ColorSetting color) {
            if (button == 1) {
                // Quick toggle of the rainbow animation.
                color.toggleRainbow();
                return;
            }
            if (button != 0) {
                return;
            }
            float pillX = x + w - 8f - COLOR_RAINBOW_WIDTH;
            float pillY = y + 3f;
            if (isInside(mx, my, pillX, pillY, COLOR_RAINBOW_WIDTH, COLOR_RAINBOW_HEIGHT)) {
                color.toggleRainbow();
                return;
            }
            int[] presets = ColorSetting.presets();
            float startX = x + 8f;
            float startY = y + COLOR_PRESET_START_Y;
            for (int i = 0; i < presets.length; i++) {
                int col = i % COLOR_PRESET_COLUMNS;
                int row = i / COLOR_PRESET_COLUMNS;
                float sx = startX + col * (COLOR_PRESET_SWATCH + COLOR_PRESET_GAP);
                float sy = startY + row * (COLOR_PRESET_SWATCH + COLOR_PRESET_GAP);
                if (isInside(mx, my, sx - 1.5f, sy - 1.5f,
                        COLOR_PRESET_SWATCH + 3f, COLOR_PRESET_SWATCH + 3f)) {
                    color.applyPreset(presets[i]);
                    return;
                }
            }
            float barX = x + 8f;
            float barW = w - 16f;
            float hueY = y + COLOR_HUE_Y;
            if (isInside(mx, my, barX, hueY - 4f, barW, COLOR_BAR_HEIGHT + 8f)) {
                draggedColor = color;
                colorDragMode = 1;
                dragTrackX = Math.round(barX);
                dragTrackWidth = Math.max(1, Math.round(barW));
                updateColorDrag(color, mx);
                return;
            }
            float alphaY = y + COLOR_ALPHA_Y;
            if (isInside(mx, my, barX, alphaY - 4f, barW, COLOR_BAR_HEIGHT + 8f)) {
                draggedColor = color;
                colorDragMode = 2;
                dragTrackX = Math.round(barX);
                dragTrackWidth = Math.max(1, Math.round(barW));
                updateColorDrag(color, mx);
            }
        }
    }

    private void updateSlider(SliderSetting slider, double mouseX) {
        float progress = (float) ((mouseX - dragTrackX) / Math.max(1, dragTrackWidth));
        slider.setProgress(progress);
        sliderAnimations.put(slider, ColorUtil.clamp01(progress));
    }

    private void updateColorDrag(ColorSetting color, double mouseX) {
        float progress = ColorUtil.clamp01((float) ((mouseX - dragTrackX) / Math.max(1, dragTrackWidth)));
        if (colorDragMode == 1) {
            color.setHue(progress);
        } else if (colorDragMode == 2) {
            color.setAlphaProgress(progress);
        }
    }

    private void stopListening() {
        if (listeningKeybind != null) {
            listeningKeybind.setListening(false);
        }
        listeningKeybind = null;
    }

    private void selectCategory(Category category) {
        if (selectedCategory != category) {
            expandedModule = null;
        }
        selectedCategory = category;
        generalPanel = false;
        searchActive = false;
        searchQuery = "";
    }

    private void toggleExpanded(Module module) {
        if (!module.hasSettings()) {
            return;
        }
        expandedModule = expandedModule == module ? null : module;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (closing || openProgress < 0.98f) {
            return true;
        }
        if (draggingHud != null && dragHud(mouseX, mouseY)) {
            return true;
        }
        double mx = toWindowX(mouseX);
        if (draggedSlider != null) {
            updateSlider(draggedSlider, mx);
            return true;
        }
        if (draggedColor != null) {
            updateColorDrag(draggedColor, mx);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingHud != null) {
            draggingHud = null;
            ModuleManager.saveConfig();
        }
        draggedSlider = null;
        draggedColor = null;
        colorDragMode = 0;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (closing || openProgress < 0.98f) {
            return true;
        }
        double mx = toWindowX(mouseX);
        double my = toWindowY(mouseY);
        if (isInside(mx, my, wx, wy, ww, wh)) {
            if (generalPanel) {
                generalScroll = clampScroll(generalScroll - (float) verticalAmount * 22f, generalMaxScroll);
                return true;
            }
            float scroll = scrollByCategory.getOrDefault(selectedCategory, 0f)
                    - (float) verticalAmount * 24f;
            scrollByCategory.put(selectedCategory, clampScroll(scroll, contentMaxScroll));
            return true;
        }
        HudElement hud = findHudElementAt(mouseX, mouseY);
        if (hud != null) {
            if (verticalAmount != 0) {
                float next = hud.getHudScale() + (verticalAmount > 0 ? 0.05f : -0.05f);
                next = Math.max(0.5f, Math.min(2.5f, next));
                next = Math.round(next * 100f) / 100f;
                if (Math.abs(next - hud.getHudScale()) > 0.0001f) {
                    hud.setHudScale(next);
                }
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    // ---------------------------------------------------------------------
    // Input: keyboard
    // ---------------------------------------------------------------------
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (listeningKeybind != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                stopListening();
            } else if (keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                listeningKeybind.setKey(KeybindSetting.NONE);
                stopListening();
            } else {
                listeningKeybind.setKey(keyCode);
                stopListening();
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (searchActive) {
                searchActive = false;
                searchQuery = "";
                return true;
            }
            if (generalPanel) {
                generalPanel = false;
                generalScroll = 0f;
                return true;
            }
            startClosing();
            return true;
        }
        int menuKey = MenuSettings.get().menuKey.getKey();
        if (menuKey > 0 && keyCode == menuKey) {
            startClosing();
            return true;
        }
        if (searchActive) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                searchActive = false;
                return true;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (searchActive && !closing && listeningKeybind == null) {
            if (chr >= 32 && chr != 127 && searchQuery.length() < 32) {
                searchQuery += chr;
            }
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        startClosing();
    }

    private void startClosing() {
        if (closing) {
            return;
        }
        closing = true;
        stopListening();
        searchActive = false;
        draggedSlider = null;
        draggedColor = null;
        colorDragMode = 0;
    }

    private void finishClose() {
        if (draggingHud != null) {
            draggingHud = null;
            ModuleManager.saveConfig();
        }
        ModuleManager.flushConfig();
        if (this.client != null) {
            this.client.setScreen(null);
        }
    }

    @Override
    public void removed() {
        stopListening();
        if (draggingHud != null) {
            draggingHud = null;
            ModuleManager.saveConfig();
        } else {
            ModuleManager.flushConfig();
        }
        super.removed();
    }

    // ---------------------------------------------------------------------
    // Math helpers
    // ---------------------------------------------------------------------
    private static <K> float animate(Map<K, Float> map, K key, float target, float dt, float speed) {
        float current = map.getOrDefault(key, target);
        current += (target - current) * (1f - (float) Math.exp(-dt * speed));
        if (Math.abs(target - current) < 0.001f) {
            current = target;
        }
        map.put(key, current);
        return current;
    }

    private static float ease(float t) {
        t = ColorUtil.clamp01(t);
        return t * t * (3f - 2f * t);
    }

    private static float easeOutBack(float t) {
        t = ColorUtil.clamp01(t);
        final float c1 = 1.70158f;
        final float c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    private static float clampScroll(float value, float max) {
        return Math.max(0f, Math.min(Math.max(0f, max), value));
    }

    private static boolean isInside(double mouseX, double mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
