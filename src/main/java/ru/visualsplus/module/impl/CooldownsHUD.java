package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tidy list of active item cooldowns (ender pearl, chorus fruit, golden apple,
 * shield) with an item icon, remaining time and a smoothly draining timer bar.
 * Can be dragged and resized in the ClickGUI.
 */
public final class CooldownsHUD extends Module implements HudElement {
    public static final String HUD_ID = "CooldownsHUD";

    private static final float LOGICAL_WIDTH = 146f;
    private static final float PAD = 6f;
    private static final float TITLE_HEIGHT = 15f;
    private static final float ROW_HEIGHT = 21f;

    private static final Item[] TRACKED_ITEMS = {
            Items.ENDER_PEARL,
            Items.CHORUS_FRUIT,
            Items.GOLDEN_APPLE,
            Items.ENCHANTED_GOLDEN_APPLE,
            Items.SHIELD
    };
    private static final float[] MAX_DURATION_SECONDS = {1.0f, 1.0f, 1.6f, 1.6f, 5.0f};

    private final ColorSetting accentSetting = addSetting(new ColorSetting("Accent", ColorUtil.CYAN));
    private final SliderSetting opacitySetting = addSetting(new SliderSetting("Opacity", 0.86f, 0.45f, 1.0f, 0.01f));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Scale", 1.0f, 0.5f, 2.5f, 0.05f));

    private record CooldownEntry(ItemStack stack, String name, float progress, float remainingSeconds) {
    }

    public CooldownsHUD() {
        super("CooldownsHUD", "Active item cooldowns with icons, timers and progress bars", Category.HUD, ColorUtil.CYAN, true);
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
        MinecraftClient client = MinecraftClient.getInstance();
        int rows = Math.max(1, collectEntries(client, true).size());
        return resolveBounds(screenWidth, screenHeight, rows);
    }

    private int[] resolveBounds(int screenWidth, int screenHeight, int rows) {
        float scale = safeScale();
        int width = Math.max(1, Math.round(LOGICAL_WIDTH * scale));
        float logicalHeight = PAD * 2f + TITLE_HEIGHT + Math.max(1, rows) * ROW_HEIGHT;
        int height = Math.max(1, Math.round(logicalHeight * scale));
        float[] stored = ConfigSystem.getHudPosition(HUD_ID, Float.NaN, Float.NaN);
        float x;
        float y;
        if (Float.isNaN(stored[0]) || Float.isNaN(stored[1])) {
            x = 14f;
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
        int rows = Math.max(1, collectEntries(MinecraftClient.getInstance(), true).size());
        int[] current = resolveBounds(screenWidth, screenHeight, rows);
        int maxLeft = Math.max(2, screenWidth - current[2] - 2);
        int maxTop = Math.max(2, screenHeight - current[3] - 2);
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
        if (client == null || client.player == null || client.world == null) {
            return;
        }
        renderHud(context, client, true);
    }

    private void renderHud(DrawContext context, MinecraftClient client, boolean preview) {
        List<CooldownEntry> entries = collectEntries(client, preview);
        if (entries.isEmpty() && preview) {
            // Keep the draggable preview visible even when nothing is on cooldown.
            entries = sampleEntries();
        }
        if (entries.isEmpty()) {
            return;
        }
        int[] bounds = resolveBounds(context.getScaledWindowWidth(), context.getScaledWindowHeight(), entries.size());
        boolean pushed = Render2DUtil.beginScaled(context, bounds[0], bounds[1], safeScale());
        try {
            drawHud(context, client.textRenderer, entries, preview);
        } finally {
            if (pushed) {
                Render2DUtil.endScaled(context);
            }
        }
    }

    private void drawHud(DrawContext context, TextRenderer font, List<CooldownEntry> entries, boolean preview) {
        float height = PAD * 2f + TITLE_HEIGHT + entries.size() * ROW_HEIGHT;
        float opacity = opacitySetting.getFloat();
        int accent = accentSetting.getColor();
        int bodyAlpha = Math.round(Math.max(0.55f, opacity) * 255f);
        int bodyColor = ColorUtil.argb(0x0B0E19, bodyAlpha);
        int borderColor = ColorUtil.argb(accent, preview ? 210 : Math.round(90f + opacity * 90f));

        Render2DUtil.fillRounded(context, 2f, 3f, LOGICAL_WIDTH, height, 9f,
                ColorUtil.argb(0x000000, Math.round(opacity * 90f)));
        Render2DUtil.fillRounded(context, -1f, -1f, LOGICAL_WIDTH + 2f, height + 2f, 9f, borderColor);
        Render2DUtil.fillRounded(context, 0f, 0f, LOGICAL_WIDTH, height, 8f, bodyColor);

        // Gradient accent line along the top edge.
        Render2DUtil.fillRoundedGradient(context, 9f, 3.2f, LOGICAL_WIDTH - 18f, 1.8f, 0.9f,
                ColorUtil.argb(accent, Math.round(opacity * 220f)),
                ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.45f), Math.round(opacity * 190f)));

        int titleColor = ColorUtil.argb(accent, Math.round(140f + opacity * 105f));
        Render2DUtil.drawText(context, font, "COOLDOWNS", PAD + 2f, PAD + 1.5f, titleColor, false);
        String counter = entries.size() + " ACTIVE";
        Render2DUtil.drawText(context, font, counter,
                LOGICAL_WIDTH - PAD - 2f - font.getWidth(counter), PAD + 1.5f,
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 120f)), false);

        int separatorY = Math.round(PAD + TITLE_HEIGHT - 2.5f);
        context.fill(Math.round(PAD + 2f), separatorY, Math.round(LOGICAL_WIDTH - PAD - 2f), separatorY + 1,
                ColorUtil.argb(accent, Math.round(60f * opacity)));

        float rowY = PAD + TITLE_HEIGHT;
        for (CooldownEntry entry : entries) {
            drawRow(context, font, entry, PAD, rowY, LOGICAL_WIDTH - PAD * 2f, ROW_HEIGHT, opacity, accent);
            rowY += ROW_HEIGHT;
        }
    }

    private static void drawRow(DrawContext context, TextRenderer font, CooldownEntry entry,
                                float x, float y, float width, float rowHeight, float opacity, int accent) {
        float innerY = y + 1.5f;
        float innerH = rowHeight - 3f;

        Render2DUtil.fillRounded(context, x, innerY, width, innerH, 5.5f,
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 16f)));

        float iconX = x + 2.5f;
        float iconY = innerY + 1f;
        Render2DUtil.fillRounded(context, iconX - 0.7f, iconY - 0.7f, 17.4f, 17.4f, 5f,
                ColorUtil.argb(accent, Math.round(opacity * 70f)));
        Render2DUtil.fillRounded(context, iconX, iconY, 16f, 16f, 4.2f,
                ColorUtil.argb(0x05070D, Math.round(opacity * 215f)));
        if (!ClientCompat.drawItem(context, entry.stack(), Math.round(iconX), Math.round(iconY))) {
            Render2DUtil.fillRounded(context, iconX + 4f, iconY + 4f, 8f, 8f, 2.5f,
                    ColorUtil.argb(accent, Math.round(opacity * 220f)));
        }

        float textX = x + 23f;
        float textY = innerY + 1.2f;
        String timeText = formatSeconds(entry.remainingSeconds());
        int timeWidth = font.getWidth(timeText);
        int timeColor = ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.35f), Math.round(opacity * 240f));
        Render2DUtil.drawText(context, font, timeText, x + width - 5f - timeWidth, textY, timeColor, false);

        float nameMax = Math.max(20f, width - 23f - timeWidth - 10f);
        String name = trimToWidth(font, entry.name(), nameMax);
        Render2DUtil.drawText(context, font, name, textX, textY,
                ColorUtil.argb(0xF2F5FF, Math.round(opacity * 240f)), false);

        float barX = textX;
        float barW = Math.max(4f, width - 23f - 6f);
        float barH = 2.8f;
        float barY = innerY + 12.4f;
        Render2DUtil.fillRounded(context, barX, barY, barW, barH, barH * 0.5f,
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 34f)));
        float progress = ColorUtil.clamp01(entry.progress());
        if (progress > 0.001f) {
            float fillW = Math.min(barW, Math.max(2f, barW * progress));
            Render2DUtil.fillRoundedGradient(context, barX, barY, fillW, barH, barH * 0.5f,
                    ColorUtil.argb(accent, Math.round(opacity * 240f)),
                    ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.55f), Math.round(opacity * 240f)));
        }
    }

    private static String formatSeconds(float seconds) {
        return String.format(Locale.ROOT, "%.1fs", Math.max(0.1f, seconds));
    }

    private static String trimToWidth(TextRenderer font, String text, float maxWidth) {
        if (font.getWidth(text) <= maxWidth) {
            return text;
        }
        String result = text;
        while (result.length() > 1 && font.getWidth(result + "...") > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "...";
    }

    private static List<CooldownEntry> collectEntries(MinecraftClient client, boolean preview) {
        List<CooldownEntry> entries = new ArrayList<>();
        if (client == null || client.player == null) {
            return preview ? sampleEntries() : entries;
        }
        Object manager = ClientCompat.invokeNoArgs(client.player, "getItemCooldownManager");

        Map<Item, ItemStack> candidates = new LinkedHashMap<>();
        for (Item item : TRACKED_ITEMS) {
            candidates.put(item, new ItemStack(item));
        }
        // Prefer the actual stacks carried by the player so cooldowns tracked
        // per stack (including components) are detected as well.
        Object inventory = ClientCompat.getInventory(client.player);
        if (inventory != null) {
            for (int slot = 0; slot <= 40; slot++) {
                Object raw = ClientCompat.getInventoryStack(inventory, slot);
                if (raw instanceof ItemStack stack && !stack.isEmpty() && candidates.containsKey(stack.getItem())) {
                    candidates.put(stack.getItem(), stack);
                }
            }
        }

        for (int i = 0; i < TRACKED_ITEMS.length; i++) {
            Item item = TRACKED_ITEMS[i];
            ItemStack stack = candidates.get(item);
            if (stack == null || !isCoolingDown(manager, stack, item)) {
                continue;
            }
            float progress = cooldownProgress(manager, stack, item);
            if (progress <= 0.0001f) {
                progress = 0.02f;
            }
            progress = ColorUtil.clamp01(progress);
            float remaining = progress * MAX_DURATION_SECONDS[i];
            entries.add(new CooldownEntry(stack, stack.getName().getString(), progress, remaining));
        }

        if (entries.isEmpty() && preview) {
            return sampleEntries();
        }
        return entries;
    }

    private static List<CooldownEntry> sampleEntries() {
        List<CooldownEntry> entries = new ArrayList<>();
        entries.add(new CooldownEntry(new ItemStack(Items.ENDER_PEARL), "Ender Pearl", 0.72f, 0.72f));
        entries.add(new CooldownEntry(new ItemStack(Items.GOLDEN_APPLE), "Golden Apple", 0.58f, 0.93f));
        entries.add(new CooldownEntry(new ItemStack(Items.SHIELD), "Shield", 0.47f, 2.35f));
        return entries;
    }

    private static boolean isCoolingDown(Object manager, ItemStack stack, Item item) {
        if (manager == null) {
            return false;
        }
        Object result = ClientCompat.invoke(manager, "isCoolingDown", new Class<?>[]{ItemStack.class}, stack);
        if (result == null) {
            result = ClientCompat.invoke(manager, "isCoolingDown", new Class<?>[]{Item.class}, item);
        }
        return result instanceof Boolean value && value;
    }

    private static float cooldownProgress(Object manager, ItemStack stack, Item item) {
        if (manager == null) {
            return 0f;
        }
        Object result = ClientCompat.invoke(manager, "getCooldownProgress",
                new Class<?>[]{ItemStack.class, float.class}, stack, 0f);
        if (!(result instanceof Number)) {
            result = ClientCompat.invoke(manager, "getCooldownProgress",
                    new Class<?>[]{Item.class, float.class}, item, 0f);
        }
        return result instanceof Number number ? number.floatValue() : 0f;
    }
}
