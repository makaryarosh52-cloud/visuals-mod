package ru.visualsplus.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import ru.visualsplus.config.ConfigSystem;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.impl.InventoryHUD;
import ru.visualsplus.module.impl.TargetHUD;
import ru.visualsplus.module.setting.BooleanSetting;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.NumberSetting;
import ru.visualsplus.module.setting.Setting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Minimal dark ClickGUI opened with Right Shift.
 * <p>
 * Every category lives in its own compact, draggable panel. Left-click toggles a
 * module, right-click unfolds its settings with a smooth height animation:
 * sliders for numbers, cycling pills for modes, switches for booleans and a
 * palette of swatches plus a rainbow toggle for colours.
 */
public final class ClickGuiScreen extends Screen {
    private static final int PANEL_WIDTH = 196;
    private static final int HEADER_HEIGHT = 26;
    private static final int ROW_HEIGHT = 22;
    private static final int PANEL_PADDING = 6;
    private static final int PANEL_GAP = 12;
    private static final int TOP_OFFSET = 44;
    private static final int MODE_HEIGHT = 22;
    private static final int NUMBER_HEIGHT = 30;
    private static final int COLOR_HEIGHT = 42;
    private static final int BOOLEAN_HEIGHT = 22;

    private static final float SWITCH_WIDTH = 26f;
    private static final float SWITCH_HEIGHT = 13f;
    private static final int SWATCH_SIZE = 12;
    private static final int SWATCH_GAP = 4;
    private static final int RAINBOW_PILL_WIDTH = 52;
    private static final int RAINBOW_PILL_HEIGHT = 13;

    private static final int OVERLAY = 0x9903080D;
    private static final int PANEL_BG = 0xF20B0F16;
    private static final int PANEL_BORDER = 0x1FFFFFFF;
    private static final int HEADER_BG = 0xFF111722;
    private static final int TEXT = 0xFFE9EEF7;
    private static final int TEXT_DIM = 0xFF8A94A8;
    private static final int TEXT_MUTED = 0xFF636D82;
    private static final int TRACK_BG = 0x1FFFFFFF;
    private static final int KNOB = 0xFFF5F8FD;

    private static final Map<Category, int[]> REMEMBERED_POSITIONS = new EnumMap<>(Category.class);

    private final Map<Category, int[]> panelPositions = new EnumMap<>(Category.class);
    private final Map<Category, Float> scrollOffsets = new EnumMap<>(Category.class);
    private final Map<Module, Float> hoverAnimations = new HashMap<>();
    private final Map<Module, Float> toggleAnimations = new HashMap<>();
    private final Map<Module, Float> expandAnimations = new HashMap<>();

    private Module expandedModule;
    private Category draggingCategory;
    private int dragOffsetX;
    private int dragOffsetY;
    private long lastFrameNanos;

    private Setting<?> draggedSetting;
    private int dragTrackX;
    private int dragTrackWidth;

    // Draggable HUD previews: 0 = none, 1 = InventoryHUD, 2 = TargetHUD.
    private static final int HUD_NONE = 0;
    private static final int HUD_INVENTORY = 1;
    private static final int HUD_TARGET = 2;
    private int draggingHud = HUD_NONE;
    private int hudDragOffsetX;
    private int hudDragOffsetY;

    public ClickGuiScreen() {
        super(Text.literal("Visuals+"));
    }

    @Override
    protected void init() {
        hoverAnimations.clear();
        toggleAnimations.clear();
        expandAnimations.clear();
        scrollOffsets.clear();
        for (Module module : ModuleManager.getModules()) {
            toggleAnimations.put(module, module.isEnabled() ? 1f : 0f);
        }
        expandedModule = null;
        draggingCategory = null;
        draggedSetting = null;
        draggingHud = HUD_NONE;
        lastFrameNanos = 0L;
        layoutPanels();
    }

    private void layoutPanels() {
        panelPositions.clear();
        List<Category> categories = new ArrayList<>();
        for (Category category : Category.values()) {
            if (!ModuleManager.getModules(category).isEmpty()) {
                categories.add(category);
            }
        }
        int totalWidth = categories.size() * PANEL_WIDTH + Math.max(0, categories.size() - 1) * PANEL_GAP;
        int startX = Math.max(8, (this.width - totalWidth) / 2);
        for (int i = 0; i < categories.size(); i++) {
            Category category = categories.get(i);
            int x = startX + i * (PANEL_WIDTH + PANEL_GAP);
            int y = TOP_OFFSET;
            int[] saved = REMEMBERED_POSITIONS.get(category);
            if (saved != null) {
                x = clamp(saved[0], 4, Math.max(4, this.width - PANEL_WIDTH - 4));
                y = clamp(saved[1], 4, Math.max(4, this.height - HEADER_HEIGHT - 4));
            }
            panelPositions.put(category, new int[]{x, y});
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.05f));

        for (Module module : ModuleManager.getModules()) {
            animate(expandAnimations, module, module == expandedModule ? 1f : 0f, dt, 16f);
        }

        // Dim the world without pausing the game.
        context.fill(0, 0, this.width, this.height, OVERLAY);
        drawTopBar(context);

        for (Category category : Category.values()) {
            if (ModuleManager.getModules(category).isEmpty()) {
                continue;
            }
            int[] pos = panelPositions.get(category);
            if (pos != null) {
                drawPanel(context, category, pos[0], pos[1], mouseX, mouseY, dt);
            }
        }

        drawHudPreviews(context);
    }

    /**
     * Shows movable HUD previews on top of the category panels. TargetHUD and
     * InventoryHUD are drawn with sample contents and can be dragged around.
     */
    private void drawHudPreviews(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        InventoryHUD inventoryHud = ModuleManager.get(InventoryHUD.class);
        if (inventoryHud != null && inventoryHud.isEnabled()) {
            inventoryHud.renderPreview(context, client);
        }
        TargetHUD targetHud = ModuleManager.get(TargetHUD.class);
        if (targetHud != null && targetHud.isEnabled()) {
            targetHud.renderClickGuiPreview(context, client);
        }
    }

    private void drawTopBar(DrawContext context) {
        int accent = ColorUtil.CYAN;
        Render2DUtil.fillRounded(context, 16f, 17f, 6f, 6f, 3f, ColorUtil.opaque(accent));
        Render2DUtil.drawText(context, this.textRenderer, "Visuals+", 27f, 13f, TEXT, true);

        if (this.width >= 430) {
            String hint = "RMB a module to expand its settings";
            Render2DUtil.drawCenteredText(context, this.textRenderer, hint,
                    this.width / 2f, 13f, TEXT_MUTED, false);
        }

        String key = "R-SHIFT";
        Render2DUtil.drawText(context, this.textRenderer, key,
                this.width - 16f - this.textRenderer.getWidth(key), 13f, TEXT_MUTED, false);
    }

    private void drawPanel(DrawContext context, Category category, int px, int py, int mouseX, int mouseY, float dt) {
        List<Module> modules = ModuleManager.getModules(category);
        float naturalHeight = panelHeight(category);
        int totalHeight = Math.max(HEADER_HEIGHT + PANEL_PADDING * 2, Math.round(shownHeight(naturalHeight, py)));
        float maxScroll = Math.max(0f, naturalHeight - totalHeight);
        float scroll = Math.max(0f, Math.min(scrollOffsets.getOrDefault(category, 0f), maxScroll));
        scrollOffsets.put(category, scroll);
        int accent = categoryAccent(category);

        // Soft shadow and a hairline border.
        Render2DUtil.fillRounded(context, px + 2f, py + 4f, PANEL_WIDTH, totalHeight, 11f, 0x30000000);
        Render2DUtil.fillRounded(context, px - 1f, py - 1f, PANEL_WIDTH + 2f, totalHeight + 2f, 10f, PANEL_BORDER);
        Render2DUtil.fillRounded(context, px, py, PANEL_WIDTH, totalHeight, 9f, PANEL_BG);

        // Header with rounded top corners only.
        Render2DUtil.fillRounded(context, px, py, PANEL_WIDTH, HEADER_HEIGHT, 9f, HEADER_BG);
        context.fill(px, py + HEADER_HEIGHT - 9, px + PANEL_WIDTH, py + HEADER_HEIGHT, HEADER_BG);
        context.fill(px + 1, py + HEADER_HEIGHT - 1, px + PANEL_WIDTH - 1, py + HEADER_HEIGHT, 0x14FFFFFF);

        Render2DUtil.fillRounded(context, px + 12f, py + 10f, 6f, 6f, 3f, ColorUtil.opaque(accent));
        Render2DUtil.drawText(context, this.textRenderer,
                category.getDisplayName().toUpperCase(Locale.ROOT), px + 24f, py + 8.5f, TEXT, false);
        String count = Integer.toString(modules.size());
        Render2DUtil.drawText(context, this.textRenderer, count,
                px + PANEL_WIDTH - 12f - this.textRenderer.getWidth(count), py + 8.5f, TEXT_MUTED, false);

        int rowX = px + PANEL_PADDING;
        int rowWidth = PANEL_WIDTH - PANEL_PADDING * 2;
        int viewportTop = py + HEADER_HEIGHT;
        int viewportBottom = py + totalHeight;
        float y = viewportTop + PANEL_PADDING - scroll;

        boolean mouseInViewport = mouseY >= viewportTop && mouseY < viewportBottom;
        int contentMouseY = mouseInViewport ? mouseY : Integer.MIN_VALUE;

        context.enableScissor(px, viewportTop, px + PANEL_WIDTH, viewportBottom);
        for (Module module : modules) {
            int rowY = Math.round(y);
            boolean hovered = draggingCategory == null && mouseInViewport
                    && rowY + ROW_HEIGHT > viewportTop && rowY < viewportBottom
                    && isInside(mouseX, mouseY, rowX, rowY, rowWidth, ROW_HEIGHT);
            float hover = animate(hoverAnimations, module, hovered ? 1f : 0f, dt, 18f);
            float toggle = animate(toggleAnimations, module, module.isEnabled() ? 1f : 0f, dt, 18f);
            float expand = expandAnimations.getOrDefault(module, 0f);
            boolean expanded = module == expandedModule;

            drawModuleRow(context, module, rowX, rowY, rowWidth, hover, toggle, expanded, accent);
            y += ROW_HEIGHT;

            if (expand > 0.001f) {
                drawSettings(context, module, rowX, y, rowWidth, expand, mouseX, contentMouseY, accent);
                y += settingsHeight(module) * ease(expand);
            }
        }
        context.disableScissor();

        // Slim scrollbar when the panel content is taller than its viewport.
        if (maxScroll > 0.5f) {
            int trackTop = viewportTop + 4;
            int trackBottom = viewportBottom - 4;
            int trackHeight = Math.max(1, trackBottom - trackTop);
            int thumbHeight = Math.min(trackHeight,
                    Math.max(16, Math.round(trackHeight * (totalHeight / Math.max(1f, naturalHeight)))));
            int thumbY = trackTop + Math.round((trackHeight - thumbHeight) * (scroll / maxScroll));
            Render2DUtil.fillRounded(context, px + PANEL_WIDTH - 5f, thumbY, 2f, thumbHeight, 1f, 0x66FFFFFF);
        }
    }

    private void drawModuleRow(DrawContext context, Module module, int x, int y, int width,
                               float hover, float toggle, boolean expanded, int accent) {
        if (hover > 0.01f) {
            Render2DUtil.fillRounded(context, x, y + 1f, width, ROW_HEIGHT - 2f, 6f,
                    ColorUtil.withAlpha(0x1AFFFFFF, hover));
        }
        if (toggle > 0.01f) {
            Render2DUtil.fillRounded(context, x + 1f, y + 6f, 2f, 10f, 1f,
                    ColorUtil.argb(accent, Math.round(0.9f * toggle * 255f)));
        }

        int nameColor = ColorUtil.lerpColor(TEXT_MUTED, TEXT, Math.max(toggle, hover * 0.65f));
        Render2DUtil.drawText(context, this.textRenderer, module.getName(), x + 10f, y + 6.5f, nameColor, false);

        float switchX = x + width - 4f - SWITCH_WIDTH;
        if (module.hasSettings()) {
            int chevronX = Math.round(switchX) - 16;
            String symbol = expanded ? "v" : ">";
            int chevronColor = expanded ? ColorUtil.opaque(accent)
                    : (hover > 0.25f ? TEXT_DIM : TEXT_MUTED);
            Render2DUtil.drawCenteredText(context, this.textRenderer, symbol,
                    chevronX + 7f, y + 6.5f, chevronColor, false);
        }
        drawSwitch(context, switchX, y + (ROW_HEIGHT - SWITCH_HEIGHT) / 2f, toggle, accent);
    }

    private static void drawSwitch(DrawContext context, float x, float y, float toggle, int accentRgb) {
        int trackRgb = ColorUtil.lerpRgb(0x252B39, accentRgb, toggle);
        Render2DUtil.fillRounded(context, x, y, SWITCH_WIDTH, SWITCH_HEIGHT, SWITCH_HEIGHT / 2f,
                ColorUtil.opaque(trackRgb));
        float knobX = x + 2f + toggle * (SWITCH_WIDTH - 4f - 9f);
        Render2DUtil.fillRounded(context, knobX, y + 2f, 9f, 9f, 4.5f, KNOB);
    }

    private void drawSettings(DrawContext context, Module module, int x, float y, int width,
                              float expand, int mouseX, int mouseY, int accent) {
        float eased = ease(expand);
        float visible = settingsHeight(module) * eased;
        if (visible <= 0.5f) {
            return;
        }
        Render2DUtil.fillRounded(context, x + 2f, y + 1f, width - 4f, Math.max(1f, visible - 2f), 6f, 0x0FFFFFFF);

        int sx = x + 8;
        int sw = width - 16;
        int sy = Math.round(y);
        float bottom = y + visible;
        for (Setting<?> setting : module.getSettings()) {
            int sh = settingHeight(setting);
            if (sy + sh > bottom + 0.5f) {
                break;
            }
            drawSettingRow(context, setting, sx, sy, sw, sh, mouseX, mouseY, accent);
            sy += sh;
        }
    }

    private void drawSettingRow(DrawContext context, Setting<?> setting, int sx, int sy, int sw, int sh,
                                int mouseX, int mouseY, int accent) {
        boolean hovered = isInside(mouseX, mouseY, sx, sy, sw, sh);
        if (hovered) {
            Render2DUtil.fillRounded(context, sx, sy + 1f, sw, sh - 2f, 5f, 0x08FFFFFF);
        }

        if (setting instanceof NumberSetting number) {
            Render2DUtil.drawText(context, this.textRenderer, setting.getName(), sx + 2f, sy + 4f, TEXT_DIM, false);
            String value = formatNumber(number);
            Render2DUtil.drawText(context, this.textRenderer, value,
                    sx + sw - 2f - this.textRenderer.getWidth(value), sy + 4f, ColorUtil.opaque(accent), false);

            float trackX = sx + 2f;
            float trackW = sw - 4f;
            float trackY = sy + 19f;
            float progress = number.getProgress();
            Render2DUtil.fillRounded(context, trackX, trackY, trackW, 3f, 1.5f, TRACK_BG);
            if (progress > 0.001f) {
                Render2DUtil.fillRounded(context, trackX, trackY, Math.max(3f, trackW * progress), 3f, 1.5f,
                        ColorUtil.opaque(accent));
            }
            float knobX = trackX + trackW * progress;
            Render2DUtil.fillRounded(context, knobX - 3f, trackY - 2.5f, 6f, 8f, 3f, KNOB);
        } else if (setting instanceof ModeSetting mode) {
            Render2DUtil.drawText(context, this.textRenderer, setting.getName(), sx + 2f, sy + 6.5f, TEXT_DIM, false);
            int pillW = modePillWidth(sw);
            int pillX = sx + sw - pillW - 2;
            int pillY = sy + 4;
            Render2DUtil.fillRounded(context, pillX, pillY, pillW, 14f, 7f, 0x14FFFFFF);
            Render2DUtil.drawCenteredText(context, this.textRenderer, mode.getMode(),
                    pillX + pillW / 2f, pillY + 2.5f, TEXT, false);
            Render2DUtil.drawText(context, this.textRenderer, "<", pillX + 4f, pillY + 2.5f, TEXT_MUTED, false);
            Render2DUtil.drawText(context, this.textRenderer, ">",
                    pillX + pillW - 10f, pillY + 2.5f, TEXT_MUTED, false);
        } else if (setting instanceof BooleanSetting bool) {
            Render2DUtil.drawText(context, this.textRenderer, setting.getName(), sx + 2f, sy + 6.5f, TEXT_DIM, false);
            drawSwitch(context, sx + sw - 4f - SWITCH_WIDTH, sy + (BOOLEAN_HEIGHT - SWITCH_HEIGHT) / 2f,
                    bool.get() ? 1f : 0f, accent);
        } else if (setting instanceof ColorSetting color) {
            Render2DUtil.drawText(context, this.textRenderer, setting.getName(), sx + 2f, sy + 4f, TEXT_DIM, false);

            int pillX = sx + sw - RAINBOW_PILL_WIDTH - 2;
            int pillY = sy + 3;
            if (color.isRainbow()) {
                int rgb = color.getColor() & 0xFFFFFF;
                Render2DUtil.fillRoundedGradient(context, pillX, pillY, RAINBOW_PILL_WIDTH, RAINBOW_PILL_HEIGHT, 6.5f,
                        ColorUtil.opaque(rgb), ColorUtil.opaque(ColorUtil.shiftHue(rgb, 0.16f)));
                Render2DUtil.drawCenteredText(context, this.textRenderer, "RAINBOW",
                        pillX + RAINBOW_PILL_WIDTH / 2f, pillY + 2f, 0xFFFFFFFF, false);
            } else {
                Render2DUtil.fillRounded(context, pillX, pillY, RAINBOW_PILL_WIDTH, RAINBOW_PILL_HEIGHT, 6.5f, 0x14FFFFFF);
                Render2DUtil.drawCenteredText(context, this.textRenderer, "RAINBOW",
                        pillX + RAINBOW_PILL_WIDTH / 2f, pillY + 2f, TEXT_MUTED, false);
            }

            int[] presets = ColorSetting.presets();
            int swatchY = sy + 22;
            for (int i = 0; i < presets.length; i++) {
                int swatchX = sx + 2 + i * (SWATCH_SIZE + SWATCH_GAP);
                int preset = presets[i];
                boolean selected = !color.isRainbow() && color.getRgb() == (preset & 0xFFFFFF);
                boolean swatchHovered = isInside(mouseX, mouseY, swatchX, swatchY, SWATCH_SIZE, SWATCH_SIZE);

                if (selected) {
                    int r = (preset >> 16) & 0xFF;
                    int g = (preset >> 8) & 0xFF;
                    int b = preset & 0xFF;
                    int ring = r + g + b > 600 ? 0xFF2A3142 : 0xFFFFFFFF;
                    Render2DUtil.fillRounded(context, swatchX - 1.5f, swatchY - 1.5f,
                            SWATCH_SIZE + 3f, SWATCH_SIZE + 3f, 4f, ring);
                } else if (swatchHovered) {
                    Render2DUtil.fillRounded(context, swatchX - 1f, swatchY - 1f,
                            SWATCH_SIZE + 2f, SWATCH_SIZE + 2f, 3.5f, 0x55FFFFFF);
                }
                Render2DUtil.fillRounded(context, swatchX, swatchY, SWATCH_SIZE, SWATCH_SIZE, 3f,
                        ColorUtil.opaque(preset));
            }
        } else {
            Render2DUtil.drawText(context, this.textRenderer, setting.getName(), sx + 2f, sy + 6.5f, TEXT_DIM, false);
            String value = setting.getDisplayValue();
            Render2DUtil.drawText(context, this.textRenderer, value,
                    sx + sw - 2f - this.textRenderer.getWidth(value), sy + 6.5f, TEXT, false);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (handleClick(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean handleClick(double mouseX, double mouseY, int button) {
        if (button == 0 && startHudDrag(mouseX, mouseY)) {
            return true;
        }
        for (Category category : Category.values()) {
            List<Module> modules = ModuleManager.getModules(category);
            if (modules.isEmpty()) {
                continue;
            }
            int[] pos = panelPositions.get(category);
            if (pos == null) {
                continue;
            }
            int px = pos[0];
            int py = pos[1];
            float naturalHeight = panelHeight(category);
            float totalHeight = shownHeight(naturalHeight, py);
            if (!isInside(mouseX, mouseY, px, py, PANEL_WIDTH, Math.round(totalHeight))) {
                continue;
            }

            if (isInside(mouseX, mouseY, px, py, PANEL_WIDTH, HEADER_HEIGHT)) {
                if (button == 0) {
                    draggingCategory = category;
                    dragOffsetX = (int) Math.round(mouseX) - px;
                    dragOffsetY = (int) Math.round(mouseY) - py;
                }
                return true;
            }
            if (mouseY < py + HEADER_HEIGHT || mouseY >= py + totalHeight) {
                return true;
            }

            float maxScroll = Math.max(0f, naturalHeight - totalHeight);
            float scroll = Math.max(0f, Math.min(scrollOffsets.getOrDefault(category, 0f), maxScroll));
            scrollOffsets.put(category, scroll);

            int rowX = px + PANEL_PADDING;
            int rowWidth = PANEL_WIDTH - PANEL_PADDING * 2;
            float y = py + HEADER_HEIGHT + PANEL_PADDING - scroll;
            for (Module module : modules) {
                int rowY = Math.round(y);
                if (isInside(mouseX, mouseY, rowX, rowY, rowWidth, ROW_HEIGHT)) {
                    if (button == 1) {
                        if (module.hasSettings()) {
                            toggleExpanded(module);
                        }
                        return true;
                    }
                    if (button == 0) {
                        if (module.hasSettings()) {
                            int chevronX = Math.round(rowX + rowWidth - 4f - SWITCH_WIDTH) - 16;
                            if (isInside(mouseX, mouseY, chevronX, rowY + 4, 14, 14)) {
                                toggleExpanded(module);
                                return true;
                            }
                        }
                        module.toggle();
                    }
                    return true;
                }
                y += ROW_HEIGHT;

                float expand = expandAnimations.getOrDefault(module, 0f);
                if (expand > 0.001f) {
                    float visible = settingsHeight(module) * ease(expand);
                    float blockTop = y;
                    if (mouseY >= blockTop && mouseY < blockTop + visible) {
                        int sx = rowX + 8;
                        int sw = rowWidth - 16;
                        int sy = Math.round(blockTop);
                        float bottom = blockTop + visible;
                        for (Setting<?> setting : module.getSettings()) {
                            int sh = settingHeight(setting);
                            if (sy + sh > bottom + 0.5f) {
                                break;
                            }
                            if (isInside(mouseX, mouseY, sx, sy, sw, sh)) {
                                handleSettingClick(setting, sx, sy, sw, mouseX, mouseY, button);
                                return true;
                            }
                            sy += sh;
                        }
                    }
                    y += visible;
                }
            }
            return true;
        }
        return false;
    }

    private void handleSettingClick(Setting<?> setting, int sx, int sy, int sw,
                                    double mouseX, double mouseY, int button) {
        if (setting instanceof NumberSetting number) {
            if (button == 0) {
                draggedSetting = number;
                dragTrackX = sx + 2;
                dragTrackWidth = Math.max(1, sw - 4);
                updateNumberSlider(number, dragTrackX, dragTrackWidth, mouseX);
            }
        } else if (setting instanceof ModeSetting mode) {
            int pillW = modePillWidth(sw);
            int pillX = sx + sw - pillW - 2;
            int pillY = sy + 4;
            if (isInside(mouseX, mouseY, pillX, pillY, pillW, 14)) {
                if (button == 1 || mouseX < pillX + pillW / 2.0) {
                    mode.cycle(-1);
                } else {
                    mode.cycle(1);
                }
            } else if (button == 1) {
                mode.cycle(-1);
            }
        } else if (setting instanceof BooleanSetting bool) {
            if (button == 0) {
                bool.toggle();
            }
        } else if (setting instanceof ColorSetting color) {
            int pillX = sx + sw - RAINBOW_PILL_WIDTH - 2;
            int pillY = sy + 3;
            if (isInside(mouseX, mouseY, pillX, pillY, RAINBOW_PILL_WIDTH, RAINBOW_PILL_HEIGHT)) {
                if (button == 0) {
                    color.toggleRainbow();
                }
                return;
            }
            int[] presets = ColorSetting.presets();
            int swatchY = sy + 22;
            int relX = (int) Math.floor(mouseX) - (sx + 2);
            if (relX >= 0 && mouseY >= swatchY && mouseY < swatchY + SWATCH_SIZE) {
                int index = relX / (SWATCH_SIZE + SWATCH_GAP);
                int within = relX - index * (SWATCH_SIZE + SWATCH_GAP);
                if (index >= 0 && index < presets.length && within < SWATCH_SIZE && button == 0) {
                    color.applyPreset(presets[index]);
                }
            }
        }
    }

    private boolean startHudDrag(double mouseX, double mouseY) {
        InventoryHUD inventoryHUD = ModuleManager.get(InventoryHUD.class);
        if (inventoryHUD != null && inventoryHUD.isEnabled()) {
            int[] bounds = inventoryHUD.getHudBounds(this.width, this.height);
            if (isInside(mouseX, mouseY, bounds[0], bounds[1], bounds[2], bounds[3])) {
                draggingHud = HUD_INVENTORY;
                hudDragOffsetX = (int) Math.round(mouseX) - bounds[0];
                hudDragOffsetY = (int) Math.round(mouseY) - bounds[1];
                return true;
            }
        }
        TargetHUD targetHUD = ModuleManager.get(TargetHUD.class);
        if (targetHUD != null && targetHUD.isEnabled()) {
            float[] position = TargetHUD.resolvePosition(this.width, this.height);
            if (isInside(mouseX, mouseY, Math.round(position[0]), Math.round(position[1]),
                    Math.round(TargetHUD.CARD_WIDTH), Math.round(TargetHUD.CARD_HEIGHT))) {
                draggingHud = HUD_TARGET;
                hudDragOffsetX = (int) Math.round(mouseX) - Math.round(position[0]);
                hudDragOffsetY = (int) Math.round(mouseY) - Math.round(position[1]);
                return true;
            }
        }
        return false;
    }

    private boolean dragHud(double mouseX, double mouseY) {
        if (draggingHud == HUD_INVENTORY) {
            InventoryHUD inventoryHUD = ModuleManager.get(InventoryHUD.class);
            if (inventoryHUD != null) {
                int maxLeft = Math.max(0, this.width - inventoryHUD.getHudWidth());
                int maxTop = Math.max(0, this.height - inventoryHUD.getHudHeight());
                int left = clamp((int) Math.round(mouseX) - hudDragOffsetX, 0, maxLeft);
                int top = clamp((int) Math.round(mouseY) - hudDragOffsetY, 0, maxTop);
                inventoryHUD.setHudTopLeft(left, top, this.width, this.height);
            }
            return true;
        }
        if (draggingHud == HUD_TARGET) {
            float maxLeft = Math.max(2f, this.width - TargetHUD.CARD_WIDTH - 2f);
            float maxTop = Math.max(2f, this.height - TargetHUD.CARD_HEIGHT - 2f);
            float left = Math.max(2f, Math.min(maxLeft, (float) Math.round(mouseX) - hudDragOffsetX));
            float top = Math.max(2f, Math.min(maxTop, (float) Math.round(mouseY) - hudDragOffsetY));
            ConfigSystem.setHudPosition(TargetHUD.HUD_ID, left, top);
            return true;
        }
        return false;
    }

    private static void updateNumberSlider(NumberSetting number, int trackX, int trackWidth, double mouseX) {
        float progress = (float) ((mouseX - trackX) / Math.max(1, trackWidth));
        number.setProgress(progress);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button != 0) {
            return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        }
        if (draggingHud != HUD_NONE && dragHud(mouseX, mouseY)) {
            return true;
        }
        if (draggingCategory != null) {
            int[] pos = panelPositions.get(draggingCategory);
            if (pos != null) {
                int maxX = Math.max(4, this.width - PANEL_WIDTH - 4);
                int maxY = Math.max(4, this.height - HEADER_HEIGHT - 4);
                pos[0] = clamp((int) Math.round(mouseX) - dragOffsetX, 4, maxX);
                pos[1] = clamp((int) Math.round(mouseY) - dragOffsetY, 4, maxY);
            }
            return true;
        }
        if (draggedSetting instanceof NumberSetting number) {
            updateNumberSlider(number, dragTrackX, dragTrackWidth, mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            draggingCategory = null;
            draggedSetting = null;
            if (draggingHud != HUD_NONE) {
                draggingHud = HUD_NONE;
                ModuleManager.saveConfig();
            }
            rememberPositions();
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        for (Category category : Category.values()) {
            if (ModuleManager.getModules(category).isEmpty()) {
                continue;
            }
            int[] pos = panelPositions.get(category);
            if (pos == null) {
                continue;
            }
            int px = pos[0];
            int py = pos[1];
            float naturalHeight = panelHeight(category);
            int totalHeight = Math.max(HEADER_HEIGHT + PANEL_PADDING * 2, Math.round(shownHeight(naturalHeight, py)));
            if (!isInside(mouseX, mouseY, px, py, PANEL_WIDTH, totalHeight)) {
                continue;
            }
            float maxScroll = Math.max(0f, naturalHeight - totalHeight);
            float scroll = scrollOffsets.getOrDefault(category, 0f) - (float) verticalAmount * 22f;
            scrollOffsets.put(category, Math.max(0f, Math.min(maxScroll, scroll)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        rememberPositions();
        if (draggingHud != HUD_NONE) {
            draggingHud = HUD_NONE;
            ModuleManager.saveConfig();
        } else {
            ModuleManager.flushConfig();
        }
        if (this.client != null) {
            this.client.setScreen(null);
        }
    }

    private void rememberPositions() {
        for (Map.Entry<Category, int[]> entry : panelPositions.entrySet()) {
            REMEMBERED_POSITIONS.put(entry.getKey(), new int[]{entry.getValue()[0], entry.getValue()[1]});
        }
    }

    private void toggleExpanded(Module module) {
        if (!module.hasSettings()) {
            return;
        }
        expandedModule = expandedModule == module ? null : module;
    }

    private float panelHeight(Category category) {
        float height = HEADER_HEIGHT + PANEL_PADDING * 2f;
        for (Module module : ModuleManager.getModules(category)) {
            height += ROW_HEIGHT;
            float expand = expandAnimations.getOrDefault(module, 0f);
            if (expand > 0.001f) {
                height += settingsHeight(module) * ease(expand);
            }
        }
        return height;
    }

    private float shownHeight(float naturalHeight, int panelY) {
        float minHeight = HEADER_HEIGHT + PANEL_PADDING * 2f;
        float available = Math.max(minHeight, this.height - panelY - 8f);
        return Math.min(naturalHeight, available);
    }

    private static int settingsHeight(Module module) {
        int height = 0;
        for (Setting<?> setting : module.getSettings()) {
            height += settingHeight(setting);
        }
        return height;
    }

    private static int settingHeight(Setting<?> setting) {
        if (setting instanceof NumberSetting) {
            return NUMBER_HEIGHT;
        }
        if (setting instanceof ColorSetting) {
            return COLOR_HEIGHT;
        }
        if (setting instanceof BooleanSetting) {
            return BOOLEAN_HEIGHT;
        }
        return MODE_HEIGHT;
    }

    private static int modePillWidth(int rowWidth) {
        return Math.min(98, Math.max(64, Math.round(rowWidth * 0.55f)));
    }

    private static int categoryAccent(Category category) {
        return category == Category.HUD ? ColorUtil.GREEN : ColorUtil.CYAN;
    }

    private static float ease(float t) {
        t = ColorUtil.clamp01(t);
        return t * t * (3f - 2f * t);
    }

    private static float animate(Map<Module, Float> map, Module module, float target, float dt, float speed) {
        float current = map.getOrDefault(module, target);
        current += (target - current) * (1f - (float) Math.exp(-dt * speed));
        if (Math.abs(target - current) < 0.001f) {
            current = target;
        }
        map.put(module, current);
        return current;
    }

    private static String formatNumber(NumberSetting setting) {
        float value = setting.getFloat();
        if (setting.getStep() >= 1f) {
            return Integer.toString(Math.round(value));
        }
        if (setting.getStep() >= 0.1f) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
