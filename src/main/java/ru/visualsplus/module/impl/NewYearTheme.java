package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import ru.visualsplus.gui.MenuSettings;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.setting.ToggleSetting;
import ru.visualsplus.util.ColorUtil;
import ru.visualsplus.util.Render2DUtil;

/**
 * Seasonal New Year theme. The main switch lives in the ClickGUI general
 * settings ({@link MenuSettings#newYearTheme}) so it is always available
 * regardless of which HUD modules are active. Other HUD widgets query
 * {@link #showSantaHat()} to add festive details (for example a Santa hat on
 * the TargetHUD avatar).
 */
public final class NewYearTheme extends Module {
    private final ToggleSetting snowflakesSetting = addSetting(new ToggleSetting("Snowflakes", true));
    private final ToggleSetting santaHatSetting = addSetting(new ToggleSetting("Santa Hat", true));

    public NewYearTheme() {
        super("NewYearTheme", "Festive HUD details: Santa hat and snowflakes", Category.VISUALS, ColorUtil.CYAN, false);
    }

    /**
     * True while the New Year theme is enabled in the general menu settings.
     */
    public static boolean isActive() {
        return MenuSettings.get().newYearTheme.get();
    }

    /**
     * True when the Santa hat accessory should be drawn on HUD avatars. The
     * global menu switch is authoritative; the module's own toggle only acts
     * as an additional opt-out.
     */
    public static boolean showSantaHat() {
        if (!MenuSettings.get().newYearTheme.get()) {
            return false;
        }
        NewYearTheme module = ModuleManager.get(NewYearTheme.class);
        return module == null || module.santaHatSetting.get();
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!isActive() || !snowflakesSetting.get()) {
            return;
        }
        if (client.player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        double time = System.nanoTime() / 1_000_000_000.0;
        int count = Math.max(18, Math.min(46, width / 22));
        for (int i = 0; i < count; i++) {
            float seedX = hash(i * 31 + 7);
            float seedY = hash(i * 71 + 13);
            float speed = 0.035f + hash(i * 17 + 3) * 0.06f;
            float sway = (float) Math.sin(time * (0.6f + hash(i * 11) * 0.8f) + i) * 9f;
            float x = (seedX * width + sway) % width;
            if (x < 0f) {
                x += width;
            }
            float y = ((seedY * height + (float) time * speed * height) % (height + 16f)) - 8f;
            float size = 1.2f + hash(i * 5 + 1) * 1.4f;
            float alpha = 0.22f + hash(i * 13 + 5) * 0.32f;
            int color = ColorUtil.argb(0xFFFFFF, Math.round(alpha * 255f));
            Render2DUtil.fillRounded(context, x, y, size, size, size * 0.5f, color);
            if (size > 2.1f) {
                Render2DUtil.fillRounded(context, x - size * 0.8f, y + size * 0.35f, size * 2.6f, 0.8f, 0.4f, color);
                Render2DUtil.fillRounded(context, x + size * 0.35f, y - size * 0.8f, 0.8f, size * 2.6f, 0.4f, color);
            }
        }
    }

    private static float hash(int value) {
        int x = value * 374761393 + 668265263;
        x = (x ^ (x >>> 13)) * 1274126177;
        x = x ^ (x >>> 16);
        return (x & 0xFFFFFF) / (float) 0x1000000;
    }
}
