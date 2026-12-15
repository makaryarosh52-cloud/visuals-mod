package ru.visualsplus.module;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.LivingEntity;
import ru.visualsplus.VisualsPlusClient;
import ru.visualsplus.module.impl.HudModule;
import ru.visualsplus.module.impl.JumpCircles;
import ru.visualsplus.module.impl.TargetESP;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * Owns the module registry, dispatches game events to enabled modules and
 * persists module states in config/visualsplus.properties.
 */
public final class ModuleManager {
    private static final List<Module> MODULES = new ArrayList<>();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("visualsplus.properties");
    private static boolean ready;

    private ModuleManager() {
    }

    public static void init() {
        if (ready) {
            return;
        }
        register(new TargetESP());
        register(new JumpCircles());
        register(new HudModule());
        loadConfig();
        ready = true;
        saveConfig();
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

    static void onModuleStateChanged() {
        if (ready) {
            saveConfig();
        }
    }

    public static void onTick(MinecraftClient client) {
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
    }

    private static void loadConfig() {
        if (!Files.isRegularFile(CONFIG_PATH)) {
            return;
        }
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(CONFIG_PATH)) {
            properties.load(input);
        } catch (IOException exception) {
            VisualsPlusClient.LOGGER.warn("Could not read Visuals+ config, using defaults", exception);
            return;
        }
        for (Module module : MODULES) {
            String value = properties.getProperty(configKey(module));
            if (value != null) {
                module.applyConfig(Boolean.parseBoolean(value.trim()));
            }
        }
    }

    public static void saveConfig() {
        if (!ready) {
            return;
        }
        Properties properties = new Properties();
        for (Module module : MODULES) {
            properties.setProperty(configKey(module), Boolean.toString(module.isEnabled()));
        }
        try {
            Path parent = CONFIG_PATH.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (OutputStream output = Files.newOutputStream(CONFIG_PATH)) {
                properties.store(output, "Visuals+ module states");
            }
        } catch (IOException exception) {
            VisualsPlusClient.LOGGER.warn("Could not save Visuals+ config", exception);
        }
    }

    private static String configKey(Module module) {
        return "enabled." + module.getName().toLowerCase(Locale.ROOT);
    }
}
