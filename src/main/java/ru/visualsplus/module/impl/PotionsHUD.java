package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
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

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Modern compact list of active potion effects with a coloured potion icon,
 * effect name (with amplifier), remaining duration and a soft accent underline.
 * Can be dragged and resized in the ClickGUI.
 */
public final class PotionsHUD extends Module implements HudElement {
    public static final String HUD_ID = "PotionsHUD";

    private static final float LOGICAL_WIDTH = 150f;
    private static final float PAD = 6f;
    private static final float TITLE_HEIGHT = 15f;
    private static final float ROW_HEIGHT = 22f;

    private final ColorSetting accentSetting = addSetting(new ColorSetting("Accent", ColorUtil.VIOLET));
    private final SliderSetting opacitySetting = addSetting(new SliderSetting("Opacity", 0.86f, 0.45f, 1.0f, 0.01f));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Scale", 1.0f, 0.5f, 2.5f, 0.05f));

    private record EffectRow(String name, int amplifier, int durationTicks, boolean infinite, int color) {
    }

    public PotionsHUD() {
        super("PotionsHUD", "Compact active potion effects list with icons and durations", Category.HUD, ColorUtil.VIOLET, true);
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
        int rows = Math.max(1, collectEffects(MinecraftClient.getInstance(), true).size());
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
            y = 122f;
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
        int rows = Math.max(1, collectEffects(MinecraftClient.getInstance(), true).size());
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
        List<EffectRow> rows = collectEffects(client, preview);
        if (rows.isEmpty() && preview) {
            // Keep the draggable preview visible even without active effects.
            rows = sampleEffects();
        }
        if (rows.isEmpty()) {
            return;
        }
        int[] bounds = resolveBounds(context.getScaledWindowWidth(), context.getScaledWindowHeight(), rows.size());
        boolean pushed = Render2DUtil.beginScaled(context, bounds[0], bounds[1], safeScale());
        try {
            drawHud(context, client.textRenderer, rows, preview);
        } finally {
            if (pushed) {
                Render2DUtil.endScaled(context);
            }
        }
    }

    private void drawHud(DrawContext context, TextRenderer font, List<EffectRow> rows, boolean preview) {
        float height = PAD * 2f + TITLE_HEIGHT + rows.size() * ROW_HEIGHT;
        float opacity = opacitySetting.getFloat();
        int accent = accentSetting.getColor();
        int bodyColor = ColorUtil.argb(0x0B0E19, Math.round(Math.max(0.55f, opacity) * 255f));
        int borderColor = ColorUtil.argb(accent, preview ? 210 : Math.round(90f + opacity * 90f));

        Render2DUtil.fillRounded(context, 2f, 3f, LOGICAL_WIDTH, height, 9f,
                ColorUtil.argb(0x000000, Math.round(opacity * 90f)));
        Render2DUtil.fillRounded(context, -1f, -1f, LOGICAL_WIDTH + 2f, height + 2f, 9f, borderColor);
        Render2DUtil.fillRounded(context, 0f, 0f, LOGICAL_WIDTH, height, 8f, bodyColor);

        Render2DUtil.fillRoundedGradient(context, 9f, 3.2f, LOGICAL_WIDTH - 18f, 1.8f, 0.9f,
                ColorUtil.argb(accent, Math.round(opacity * 220f)),
                ColorUtil.argb(ColorUtil.lerpRgb(accent, 0xFFFFFF, 0.45f), Math.round(opacity * 190f)));

        int titleColor = ColorUtil.argb(accent, Math.round(140f + opacity * 105f));
        Render2DUtil.drawText(context, font, "POTIONS", PAD + 2f, PAD + 1.5f, titleColor, false);
        String counter = rows.size() + " ACTIVE";
        Render2DUtil.drawText(context, font, counter,
                LOGICAL_WIDTH - PAD - 2f - font.getWidth(counter), PAD + 1.5f,
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 120f)), false);

        int separatorY = Math.round(PAD + TITLE_HEIGHT - 2.5f);
        context.fill(Math.round(PAD + 2f), separatorY, Math.round(LOGICAL_WIDTH - PAD - 2f), separatorY + 1,
                ColorUtil.argb(accent, Math.round(60f * opacity)));

        float rowY = PAD + TITLE_HEIGHT;
        for (EffectRow row : rows) {
            drawRow(context, font, row, PAD, rowY, LOGICAL_WIDTH - PAD * 2f, ROW_HEIGHT, opacity, accent);
            rowY += ROW_HEIGHT;
        }
    }

    private static void drawRow(DrawContext context, TextRenderer font, EffectRow row,
                                float x, float y, float width, float rowHeight, float opacity, int accent) {
        float innerY = y + 1.5f;
        float innerH = rowHeight - 3f;
        int color = row.color();

        Render2DUtil.fillRounded(context, x, innerY, width, innerH, 5.5f,
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 16f)));

        // Coloured potion badge with a bottle glyph.
        float iconX = x + 2.5f;
        float iconY = innerY + (innerH - 16f) * 0.5f;
        Render2DUtil.fillRounded(context, iconX - 0.7f, iconY - 0.7f, 17.4f, 17.4f, 5f,
                ColorUtil.argb(color, Math.round(opacity * 135f)));
        Render2DUtil.fillRounded(context, iconX, iconY, 16f, 16f, 4.2f,
                ColorUtil.argb(0x0A0D18, Math.round(opacity * 220f)));
        Render2DUtil.fillRounded(context, iconX + 5.8f, iconY + 2.4f, 4.4f, 1.7f, 0.85f,
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 200f)));
        Render2DUtil.fillRounded(context, iconX + 6.3f, iconY + 3.4f, 3.4f, 3f, 1f,
                ColorUtil.argb(color, Math.round(opacity * 235f)));
        Render2DUtil.fillRounded(context, iconX + 4.3f, iconY + 6f, 7.4f, 7.2f, 2.6f,
                ColorUtil.argb(color, Math.round(opacity * 235f)));
        Render2DUtil.fillRounded(context, iconX + 5.7f, iconY + 7.4f, 1.8f, 2.4f, 0.9f,
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 165f)));
        Render2DUtil.fillRounded(context, iconX + 8.4f, iconY + 9.6f, 1.6f, 1.6f, 0.8f,
                ColorUtil.argb(0xFFFFFF, Math.round(opacity * 125f)));

        float textX = x + 23f;
        float textY = innerY + 1.4f;
        String durationText = formatDuration(row);
        int durationWidth = font.getWidth(durationText);
        Render2DUtil.drawText(context, font, durationText, x + width - 5f - durationWidth, textY,
                ColorUtil.argb(ColorUtil.lerpRgb(color, 0xFFFFFF, 0.45f), Math.round(opacity * 240f)), false);

        String displayName = row.amplifier() > 0
                ? row.name() + " " + roman(row.amplifier() + 1)
                : row.name();
        float nameMax = Math.max(24f, width - 23f - durationWidth - 10f);
        displayName = trimToWidth(font, displayName, nameMax);
        Render2DUtil.drawText(context, font, displayName, textX, textY,
                ColorUtil.argb(0xF2F5FF, Math.round(opacity * 240f)), false);

        // Soft glow underline in the effect colour that fades out to the right.
        float barX = textX;
        float barY = innerY + 12.6f;
        float barW = Math.max(6f, width - 23f - 6f);
        Render2DUtil.fillRoundedGradient(context, barX, barY, barW, 1.6f, 0.8f,
                ColorUtil.argb(color, Math.round(opacity * 150f)),
                ColorUtil.argb(color, 0));
    }

    private static String formatDuration(EffectRow row) {
        if (row.infinite()) {
            return "∞";
        }
        int totalSeconds = Math.max(0, (row.durationTicks() + 19) / 20);
        if (totalSeconds >= 3600) {
            return (totalSeconds / 3600) + "h " + ((totalSeconds % 3600) / 60) + "m";
        }
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        if (minutes > 0) {
            return String.format(Locale.ROOT, "%d:%02d", minutes, seconds);
        }
        return totalSeconds + "s";
    }

    private static String roman(int level) {
        if (level <= 0) {
            return "";
        }
        if (level > 10) {
            return Integer.toString(level);
        }
        String[] numerals = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return numerals[level];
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

    private static List<EffectRow> collectEffects(MinecraftClient client, boolean preview) {
        List<EffectRow> rows = new ArrayList<>();
        if (client == null || client.player == null) {
            return preview ? sampleEffects() : rows;
        }
        Collection<StatusEffectInstance> effects = client.player.getStatusEffects();
        if (effects != null) {
            for (StatusEffectInstance effect : effects) {
                if (effect == null) {
                    continue;
                }
                int duration = asInt(ClientCompat.invokeNoArgs(effect, "getDuration"), 0);
                int amplifier = Math.max(0, asInt(ClientCompat.invokeNoArgs(effect, "getAmplifier"), 0));
                Object effectType = ClientCompat.invokeNoArgs(effect, "getEffectType");
                Object effectValue = invokeAny(effectType, "value");
                String name = resolveEffectName(effectType, effectValue);
                int color = effectColor(name, effectValue);
                rows.add(new EffectRow(name, amplifier, Math.max(0, duration), duration < 0, color));
            }
        }
        rows.sort(Comparator.comparing(EffectRow::name, String.CASE_INSENSITIVE_ORDER));
        if (rows.isEmpty() && preview) {
            return sampleEffects();
        }
        return rows;
    }

    private static List<EffectRow> sampleEffects() {
        List<EffectRow> rows = new ArrayList<>();
        rows.add(new EffectRow("Night Vision", 0, 20 * 105, false, 0x5A9BFF));
        rows.add(new EffectRow("Speed", 1, 20 * 38, false, 0x4FD1FF));
        rows.add(new EffectRow("Strength", 0, 20 * 12, false, 0xFF9A6B));
        return rows;
    }

    private static String resolveEffectName(Object effectType, Object effectValue) {
        Object key = invokeAny(effectValue, "getTranslationKey");
        if (!(key instanceof String) || ((String) key).isEmpty()) {
            key = invokeAny(effectType, "getTranslationKey");
        }
        if (key instanceof String translationKey && !translationKey.isEmpty()) {
            String translated = Text.translatable(translationKey).getString();
            if (translated != null && !translated.isEmpty() && !translated.equals(translationKey)) {
                return translated;
            }
        }
        Object keyOptional = invokeAny(effectType, "getKey");
        if (keyOptional instanceof Optional<?> optional && optional.isPresent()) {
            Object registryKey = optional.get();
            Object id = invokeAny(registryKey, "getValue");
            if (id instanceof Identifier identifier) {
                String translationKey = "effect." + identifier.getNamespace() + "." + identifier.getPath();
                String translated = Text.translatable(translationKey).getString();
                if (translated != null && !translated.isEmpty() && !translated.equals(translationKey)) {
                    return translated;
                }
                return prettify(identifier.getPath());
            }
        }
        return "Effect";
    }

    private static String prettify(String path) {
        if (path == null || path.isEmpty()) {
            return "Effect";
        }
        StringBuilder builder = new StringBuilder();
        for (String part : path.split("_")) {
            if (part.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return builder.length() == 0 ? "Effect" : builder.toString();
    }

    private static int effectColor(String name, Object effectValue) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.contains("night vision")) return 0x5A9BFF;
        if (lower.contains("speed")) return 0x4FD1FF;
        if (lower.contains("strength")) return 0xFF9A6B;
        if (lower.contains("regeneration")) return 0xFF6FA8;
        if (lower.contains("absorption")) return 0xFFC857;
        if (lower.contains("fire resistance")) return 0xFF9A4D;
        if (lower.contains("resistance")) return 0x6F8CFF;
        if (lower.contains("jump boost")) return 0x9B7BFF;
        if (lower.contains("water breathing")) return 0x35E7FF;
        if (lower.contains("invisibility")) return 0xD7DDF5;
        if (lower.contains("haste")) return 0xFFD166;
        if (lower.contains("health boost")) return 0xFF8FA3;
        if (lower.contains("slow falling")) return 0xBFD9FF;
        if (lower.contains("conduit power")) return 0x35E7FF;
        if (lower.contains("dolphin")) return 0x4FD1FF;
        if (lower.contains("poison")) return 0x8CFF5A;
        if (lower.contains("wither")) return 0x8E97B5;
        if (lower.contains("weakness")) return 0x9BA0B8;
        if (lower.contains("slowness")) return 0x7C8AA5;
        if (lower.contains("mining fatigue")) return 0xA88B6A;
        if (lower.contains("blindness")) return 0x6C748B;
        if (lower.contains("darkness")) return 0x6B5F9E;
        if (lower.contains("hunger")) return 0xB8855A;
        if (lower.contains("levitation")) return 0xC7B8FF;
        if (lower.contains("glowing")) return 0xFFF1A8;
        String category = String.valueOf(invokeAny(effectValue, "getCategory")).toUpperCase(Locale.ROOT);
        if (category.contains("HARMFUL")) {
            return 0xFF5F7A;
        }
        if (category.contains("BENEFICIAL")) {
            return 0x5CFFB0;
        }
        return ColorUtil.VIOLET;
    }

    private static int asInt(Object value, int fallback) {
        return value instanceof Number number ? number.intValue() : fallback;
    }

    /**
     * Invokes a no-arg method, falling back to interface default methods that
     * the regular class-hierarchy lookup in {@link ClientCompat} cannot see.
     */
    private static Object invokeAny(Object target, String name) {
        if (target == null) {
            return null;
        }
        Object direct = ClientCompat.invokeNoArgs(target, name);
        if (direct != null) {
            return direct;
        }
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            for (Class<?> iface : type.getInterfaces()) {
                try {
                    Method method = iface.getMethod(name);
                    method.setAccessible(true);
                    Object value = method.invoke(target);
                    if (value != null) {
                        return value;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }
}
