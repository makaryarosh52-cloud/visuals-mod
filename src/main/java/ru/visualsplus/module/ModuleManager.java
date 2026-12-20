package ru.visualsplus.module;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.LivingEntity;
import ru.visualsplus.config.ConfigSystem;
import ru.visualsplus.module.impl.Ambience;
import ru.visualsplus.module.impl.AspectRatio;
import ru.visualsplus.module.impl.BlockOverlay;
import ru.visualsplus.module.impl.ChinaHat;
import ru.visualsplus.module.impl.CooldownsHUD;
import ru.visualsplus.module.impl.CustomCrosshair;
import ru.visualsplus.module.impl.CustomHand;
import ru.visualsplus.module.impl.Fullbright;
import ru.visualsplus.module.impl.HitBubble;
import ru.visualsplus.module.impl.HitColor;
import ru.visualsplus.module.impl.HitParticles;
import ru.visualsplus.module.impl.HitboxCustomizer;
import ru.visualsplus.module.impl.HudModule;
import ru.visualsplus.module.impl.InventoryHUD;
import ru.visualsplus.module.impl.ItemHighlighter;
import ru.visualsplus.module.impl.JumpCircles;
import ru.visualsplus.module.impl.Keystrokes;
import ru.visualsplus.module.impl.NewYearTheme;
import ru.visualsplus.module.impl.Nimbus;
import ru.visualsplus.module.impl.NoRender;
import ru.visualsplus.module.impl.PotionsHUD;
import ru.visualsplus.module.impl.Prediction;
import ru.visualsplus.module.impl.RenderTweaks;
import ru.visualsplus.module.impl.SwingAnimation;
import ru.visualsplus.module.impl.TargetESP;
import ru.visualsplus.module.impl.TargetHUD;
import ru.visualsplus.module.impl.TracerLines;
import ru.visualsplus.module.impl.Trails;
import ru.visualsplus.module.impl.Watermark;
import ru.visualsplus.module.impl.WorldCustomizer;
import ru.visualsplus.module.impl.WorldParticles;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Owns the module registry, dispatches game events to enabled modules and
 * persists states and settings through {@link ConfigSystem}.
 */
public final class ModuleManager {
    private static final long SETTINGS_SAVE_DELAY_NANOS = 350_000_000L;

    private static final List<Module> MODULES = new ArrayList<>();
    private static boolean ready;
    private static boolean settingsDirty;
    private static long settingsChangedNanos;

    private ModuleManager() {
    }

    public static void init() {
        if (ready) {
            return;
        }
        register(new TargetESP());
        register(new HitColor());
        register(new HitboxCustomizer());
        register(new HitBubble());
        register(new JumpCircles());
        register(new BlockOverlay());
        register(new Fullbright());
        register(new WorldParticles());
        register(new HitParticles());
        register(new SwingAnimation());
        register(new CustomHand());
        register(new Prediction());
        register(new AspectRatio());
        register(new NoRender());
        register(new ChinaHat());
        register(new Ambience());
        register(new Trails());
        register(new HudModule());
        register(new TargetHUD());
        register(new CustomCrosshair());
        register(new InventoryHUD());
        register(new Keystrokes());
        register(new CooldownsHUD());
        register(new PotionsHUD());
        register(new Watermark());
        register(new NewYearTheme());
        register(new ItemHighlighter());
        register(new TracerLines());
        register(new Nimbus());
        register(new WorldCustomizer());
        register(new RenderTweaks());

        boolean configExisted = ConfigSystem.exists();
        ConfigSystem.load();
        ready = true;
        // Only create a fresh config on first launch; never overwrite an
        // existing (possibly hand-edited) file right after reading it.
        if (!configExisted) {
            ConfigSystem.save();
        }
    }

    private static void register(Module module) {
        MODULES.add(module);
    }

    public static List<Module> getModules() {
        return Collections.unmodifiableList(MODULES);
    }

    public static List<Module> getModules(Category category) {
        List<Module> result = new ArrayList<>();
        for (Module module : MODULES) {
            if (module.getCategory() == category) {
                result.add(module);
            }
        }
        return result;
    }

    public static List<Module> getEnabledModules() {
        List<Module> result = new ArrayList<>();
        for (Module module : MODULES) {
            if (module.isEnabled()) {
                result.add(module);
            }
        }
        return result;
    }

    public static <T extends Module> T get(Class<T> type) {
        for (Module module : MODULES) {
            if (type.isInstance(module)) {
                return type.cast(module);
            }
        }
        return null;
    }

    public static Module getByHudId(String hudId) {
        if (hudId == null) {
            return null;
        }
        for (Module module : MODULES) {
            if (hudId.equals(module.getHudId())) {
                return module;
            }
        }
        return null;
    }

    static void onModuleStateChanged() {
        if (ready) {
            settingsDirty = false;
            ConfigSystem.save();
        }
    }

    /**
     * Marks the settings as dirty; the actual write happens in {@link #onTick}
     * after a short delay or immediately on {@link #flushConfig()}.
     */
    public static void onSettingChanged() {
        if (!ready) {
            return;
        }
        settingsDirty = true;
        settingsChangedNanos = System.nanoTime();
    }

    /**
     * Public entry point for code outside the module package (for example
     * HUD dragging in the ClickGUI) to request a debounced config save.
     */
    public static void markDirty() {
        onSettingChanged();
    }

    /**
     * Writes pending setting changes to disk right away.
     */
    public static void flushConfig() {
        if (!ready || !settingsDirty) {
            return;
        }
        settingsDirty = false;
        ConfigSystem.save();
    }

    public static void onTick(MinecraftClient client) {
        if (settingsDirty && System.nanoTime() - settingsChangedNanos >= SETTINGS_SAVE_DELAY_NANOS) {
            flushConfig();
        }
        for (Module module : MODULES) {
            if (module.isEnabled()) {
                module.onTick(client);
            }
        }
    }

    public static void onWorldRender(WorldRenderContext context) {
        for (Module module : MODULES) {
            if (module.isEnabled()) {
                module.onWorldRender(context);
            }
        }
    }

    public static void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        for (Module module : MODULES) {
            if (module.isEnabled()) {
                module.onHudRender(context, tickCounter);
            }
        }
    }

    public static void onAttack(LivingEntity target) {
        TargetESP targetESP = get(TargetESP.class);
        if (targetESP != null) {
            targetESP.onAttack(target);
        }
        TargetHUD targetHUD = get(TargetHUD.class);
        if (targetHUD != null) {
            targetHUD.onAttack(target);
        }
        HitParticles hitParticles = get(HitParticles.class);
        if (hitParticles != null) {
            hitParticles.onAttack(target);
        }
        HitColor hitColor = get(HitColor.class);
        if (hitColor != null) {
            hitColor.onAttack(target);
        }
        HitBubble hitBubble = get(HitBubble.class);
        if (hitBubble != null) {
            hitBubble.onAttack(target);
        }
        CustomCrosshair crosshair = get(CustomCrosshair.class);
        if (crosshair != null) {
            crosshair.onAttack(target);
        }
    }

    public static void saveConfig() {
        if (ready) {
            settingsDirty = false;
            ConfigSystem.save();
        }
    }
}
