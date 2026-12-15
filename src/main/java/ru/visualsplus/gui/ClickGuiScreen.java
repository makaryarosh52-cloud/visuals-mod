package ru.visualsplus.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Compact single-panel ClickGUI opened with Right Shift.
 * Click a row or its switch to toggle a module; drag the header to move the panel.
 */
public final class ClickGuiScreen extends Screen {
    private static final int MAX_PANEL_WIDTH = 440;
    private static final int HEADER_HEIGHT = 52;
    private static final int SECTION_HEIGHT = 22;
    private static final int ROW_HEIGHT = 48;
    private static final int ROW_GAP = 6;
    private static final int SECTION_GAP = 4;
    private static final int SIDE_PADDING = 14;

    private static final int OVERLAY = 0x8A030710;
    private static final int PANEL_BG = 0xF30B0F1B;
    private static final int PANEL_BORDER = 0x30FFFFFF;
    private static final int ROW_BG = 0x12FFFFFF;
    private static final int ROW_HOVER = 0x22FFFFFF;
    private static final int TEXT_PRIMARY = 0xFFF4F7FF;
    private static final int TEXT_DIM = 0xFFB7C0D9;
    private static final int TEXT_MUTED = 0xFF8E97B5;
    private static final int DESCRIPTION_COLOR = 0xFF77819F;
    private static final int DESCRIPTION_HOVER = 0xFFAAB4CF;
    private static final int BADGE_TEXT = 0xFFC5CCE0;

    private final Map<Module, Float> toggleAnimations = new HashMap<>();
    private final Map<Module, Float> hoverAnimations = new HashMap<>();

    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private boolean dragging;
    private int dragOffsetX;
    private int dragOffsetY;
    private long lastFrameNanos;

    public ClickGuiScreen() {
        super(Text.literal("Visuals+ ClickGUI"));
    }

    @Override
    protected void init() {
        panelWidth = Math.min(MAX_PANEL_WIDTH, Math.max(180, this.width - 24));
        panelHeight = computePanelHeight();
        panelX = Math.max(4, (this.width - panelWidth) / 2);
        panelY = Math.max(4, (this.height - panelHeight) / 2);
        dragging = false;
        lastFrameNanos = 0L;

        toggleAnimations.clear();
        hoverAnimations.clear();
        for (Module module : ModuleManager.getModules()) {
            toggleAnimations.put(module, module.isEnabled() ? 1f : 0f);
            hoverAnimations.put(module, 0f);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0f, Math.min(dt, 0.05f));

        // Dim the world behind the panel without pausing the game.
        context.fill(0, 0, this.width, this.height, OVERLAY);

        int px = panelX;
        int py = panelY;
        int pw = panelWidth;
        int ph = panelHeight;

        // Layered soft shadow.
        Render2DUtil.fillRounded(context, px - 4f, py + 2f, pw + 8f, ph + 10f, 16f, 0x18000000);
        Render2DUtil.fillRounded(context, px + 2f, py + 5f, pw, ph, 13f, 0x2C000000);
        Render2DUtil.fillRounded(context, px - 1f, py - 1f, pw + 2f, ph + 2f, 13f, PANEL_BORDER);
        Render2DUtil.fillRounded(context, px, py, pw, ph, 12f, PANEL_BG);

        // Top gradient accent.
        Render2DUtil.gradientBar(context, px + 16f, py + 2f, pw - 32f, 2f, 0f);

        // Logo tile.
        int logoX = px + 18;
        int logoY = py + 16;
        Render2DUtil.fillRounded(context, logoX - 2f, logoY - 2f, 32f, 32f, 10f,
                ColorUtil.argb(ColorUtil.CYAN, 0x1F));
        Render2DUtil.fillRounded(context, logoX, logoY, 28f, 28f, 8f, 0xFF35E7FF);
        Render2DUtil.fillRounded(context, logoX + 2f, logoY + 2f, 24f, 24f, 6f, 0xF3121626);
        Render2DUtil.drawCenteredText(context, this.textRenderer, "V+", logoX + 14f, logoY + 9f, 0xFFEAF6FF, false);

        // Title and hint.
        Render2DUtil.drawText(context, this.textRenderer, "Visuals+", px + 56f, py + 12f, TEXT_PRIMARY, false);
        String subtitle = pw >= 360 ? "ClickGUI - drag to move" : "ClickGUI";
        Render2DUtil.drawText(context, this.textRenderer, subtitle, px + 56f, py + 25f, TEXT_MUTED, false);

        // Key badge.
        if (pw >= 360) {
            String keyLabel = "R-SHIFT";
            int badgeWidth = this.textRenderer.getWidth(keyLabel) + 16;
            int badgeX = px + pw - 18 - badgeWidth;
            int badgeY = py + 17;
            Render2DUtil.fillRounded(context, badgeX, badgeY, badgeWidth, 18f, 6f, 0x1CFFFFFF);
            Render2DUtil.drawText(context, this.textRenderer, keyLabel, badgeX + 8f, badgeY + 4.5f, BADGE_TEXT, false);
        }

        // Header separator.
        context.fill(px + 16, py + HEADER_HEIGHT - 4, px + pw - 16, py + HEADER_HEIGHT - 3, 0x16FFFFFF);

        int rowX = px + SIDE_PADDING;
        int rowWidth = pw - SIDE_PADDING * 2;
        int y = py + HEADER_HEIGHT + 4;

        for (Category category : Category.values()) {
            List<Module> modules = ModuleManager.getModules(category);
            if (modules.isEmpty()) {
                continue;
            }

            int categoryRgb = category == Category.HUD ? ColorUtil.GREEN : ColorUtil.CYAN;
            Render2DUtil.fillRounded(context, rowX + 2f, y + 4f, 3f, 10f, 1.5f, ColorUtil.opaque(categoryRgb));
            String label = category.getDisplayName().toUpperCase(Locale.ROOT);
            Render2DUtil.drawText(context, this.textRenderer, label, rowX + 11f, y + 4f, TEXT_MUTED, false);
            int lineStart = rowX + 17 + this.textRenderer.getWidth(label);
            context.fill(lineStart, y + 8, rowX + rowWidth - 2, y + 9, 0x12FFFFFF);

            y += SECTION_HEIGHT;

            for (Module module : modules) {
                drawModuleRow(context, module, rowX, y, rowWidth, mouseX, mouseY, dt);
                y += ROW_HEIGHT + ROW_GAP;
            }
            y += SECTION_GAP;
        }
    }

    private void drawModuleRow(DrawContext context, Module module, int x, int y, int width,
                               int mouseX, int mouseY, float dt) {
        boolean hovered = !dragging && isInside(mouseX, mouseY, x, y, width, ROW_HEIGHT);

        float hover = hoverAnimations.getOrDefault(module, 0f);
        hover += ((hovered ? 1f : 0f) - hover) * (1f - (float) Math.exp(-dt * 20f));
        if (!hovered && hover < 0.004f) {
            hover = 0f;
        } else if (hovered && hover > 0.996f) {
            hover = 1f;
        }
        hoverAnimations.put(module, hover);

        float toggle = toggleAnimations.getOrDefault(module, module.isEnabled() ? 1f : 0f);
        float toggleTarget = module.isEnabled() ? 1f : 0f;
        toggle += (toggleTarget - toggle) * (1f - (float) Math.exp(-dt * 20f));
        if (toggleTarget == 0f && toggle < 0.004f) {
            toggle = 0f;
        } else if (toggleTarget == 1f && toggle > 0.996f) {
            toggle = 1f;
        }
        toggleAnimations.put(module, toggle);

        int accent = module.getAccentColor();

        // Accent outline that fades in while the module is enabled.
        if (toggle > 0.01f) {
            int borderAlpha = Math.round((0.13f + 0.1f * hover) * toggle * 255f);
            Render2DUtil.fillRounded(context, x - 1f, y - 1f, width + 2f, ROW_HEIGHT + 2f, 10f,
                    ColorUtil.argb(module.getAccentRgb(), borderAlpha));
        }

        Render2DUtil.fillRounded(context, x, y, width, ROW_HEIGHT, 9f,
                ColorUtil.lerpColor(ROW_BG, ROW_HOVER, hover));

        if (toggle > 0.01f) {
            Render2DUtil.fillRounded(context, x + 1f, y + 12f, 3f, ROW_HEIGHT - 24f, 1.5f,
                    ColorUtil.withAlpha(accent, 0.35f + 0.65f * toggle));
        }

        // Name and description.
        float nameStrength = Math.max(toggle * 0.55f, hover * 0.7f);
        Render2DUtil.drawText(context, this.textRenderer, module.getName(), x + 16f, y + 9f,
                ColorUtil.lerpColor(TEXT_DIM, TEXT_PRIMARY, nameStrength), false);

        if (panelWidth >= 360) {
            Render2DUtil.drawText(context, this.textRenderer, module.getDescription(), x + 16f, y + 25f,
                    ColorUtil.lerpColor(DESCRIPTION_COLOR, DESCRIPTION_HOVER, Math.max(hover * 0.75f, toggle * 0.35f)), false);
        }

        // Pill switch.
        float trackWidth = 36f;
        float trackHeight = 18f;
        float trackX = x + width - 14f - trackWidth;
        float trackY = y + (ROW_HEIGHT - trackHeight) / 2f;

        if (toggle > 0.01f) {
            Render2DUtil.fillRounded(context, trackX - 2f, trackY - 2f, trackWidth + 4f, trackHeight + 4f, 11f,
                    ColorUtil.argb(module.getAccentRgb(), Math.round(0x26 * toggle)));
        }

        int trackRgb = ColorUtil.lerpRgb(0x2B3149, module.getAccentRgb(), toggle);
        Render2DUtil.fillRounded(context, trackX, trackY, trackWidth, trackHeight, 9f, ColorUtil.opaque(trackRgb));

        float knobX = trackX + 2f + toggle * (trackWidth - 4f - 14f);
        Render2DUtil.fillRounded(context, knobX, trackY + 2f, 14f, 14f, 7f, 0xFFF7FAFF);
        if (toggle > 0.02f) {
            Render2DUtil.fillRounded(context, knobX + 5f, trackY + 7f, 4f, 4f, 2f,
                    ColorUtil.withAlpha(accent, toggle));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            // Header works as a drag handle.
            if (mouseX >= panelX && mouseX <= panelX + panelWidth
                    && mouseY >= panelY && mouseY <= panelY + HEADER_HEIGHT) {
                dragging = true;
                dragOffsetX = (int) Math.round(mouseX) - panelX;
                dragOffsetY = (int) Math.round(mouseY) - panelY;
                return true;
            }

            Module hit = findModuleAt(mouseX, mouseY);
            if (hit != null) {
                hit.toggle();
                return true;
            }

            if (mouseX >= panelX && mouseX <= panelX + panelWidth
                    && mouseY >= panelY && mouseY <= panelY + panelHeight) {
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging && button == 0) {
            int minX = 8;
            int maxX = Math.max(minX, this.width - panelWidth - 8);
            int minY = 8;
            int maxY = Math.max(minY, this.height - panelHeight - 8);
            panelX = clamp((int) Math.round(mouseX) - dragOffsetX, minX, maxX);
            panelY = clamp((int) Math.round(mouseY) - dragOffsetY, minY, maxY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            dragging = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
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
        if (this.client != null) {
            this.client.setScreen(null);
        }
    }

    private Module findModuleAt(double mouseX, double mouseY) {
        int rowX = panelX + SIDE_PADDING;
        int rowWidth = panelWidth - SIDE_PADDING * 2;
        int y = panelY + HEADER_HEIGHT + 4;

        for (Category category : Category.values()) {
            List<Module> modules = ModuleManager.getModules(category);
            if (modules.isEmpty()) {
                continue;
            }
            y += SECTION_HEIGHT;
            for (Module module : modules) {
                if (isInside(mouseX, mouseY, rowX, y, rowWidth, ROW_HEIGHT)) {
                    return module;
                }
                y += ROW_HEIGHT + ROW_GAP;
            }
            y += SECTION_GAP;
        }
        return null;
    }

    private static int computePanelHeight() {
        int y = HEADER_HEIGHT + 4;
        for (Category category : Category.values()) {
            List<Module> modules = ModuleManager.getModules(category);
            if (modules.isEmpty()) {
                continue;
            }
            y += SECTION_HEIGHT;
            y += modules.size() * (ROW_HEIGHT + ROW_GAP);
            y += SECTION_GAP;
        }
        return y + 2;
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
