package ru.visualsplus.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import ru.visualsplus.VisualsPlusClient;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.setting.Setting;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * JSON persistence for Visuals+.
 * <p>
 * Stores enabled states, every module setting (colours, modes, sliders,
 * toggles) and HUD element positions in {@code config/visualsplus.json}.
 */
public final class ConfigSystem {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("visualsplus.json");
    private static final Map<String, float[]> HUD_POSITIONS = new HashMap<>();
    private static boolean loaded;

    private ConfigSystem() {
    }

    public static Path getConfigPath() {
        return CONFIG_PATH;
    }

    /**
     * Reads the config file and applies stored values to all registered modules.
     */
    public static void load() {
        loaded = true;
        HUD_POSITIONS.clear();
        if (!Files.isRegularFile(CONFIG_PATH)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (parsed == null || !parsed.isJsonObject()) {
                return;
            }
            JsonObject root = parsed.getAsJsonObject();
            loadModules(root);
            loadHudPositions(root);
        } catch (Exception exception) {
            VisualsPlusClient.LOGGER.warn("Could not read Visuals+ config, using defaults", exception);
        }
    }

    private static void loadModules(JsonObject root) {
        if (!root.has("modules") || !root.get("modules").isJsonObject()) {
            return;
        }
        JsonObject modulesObject = root.getAsJsonObject("modules");
        for (Module module : ModuleManager.getModules()) {
            JsonElement moduleElement = modulesObject.get(module.getName());
            if (moduleElement == null || !moduleElement.isJsonObject()) {
                continue;
            }
            JsonObject moduleObject = moduleElement.getAsJsonObject();
            if (moduleObject.has("enabled") && moduleObject.get("enabled").isJsonPrimitive()) {
                module.setEnabled(moduleObject.get("enabled").getAsBoolean());
            }
            if (!moduleObject.has("settings") || !moduleObject.get("settings").isJsonObject()) {
                continue;
            }
            JsonObject settingsObject = moduleObject.getAsJsonObject("settings");
            for (Setting<?> setting : module.getSettings()) {
                JsonElement value = settingsObject.get(setting.getName());
                if (value == null || !value.isJsonPrimitive()) {
                    continue;
                }
                setting.deserialize(value.getAsString());
            }
        }
    }

    private static void loadHudPositions(JsonObject root) {
        if (!root.has("hud") || !root.get("hud").isJsonObject()) {
            return;
        }
        JsonObject hudObject = root.getAsJsonObject("hud");
        for (Map.Entry<String, JsonElement> entry : hudObject.entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject position = entry.getValue().getAsJsonObject();
            if (position.has("x") && position.has("y")) {
                try {
                    float x = position.get("x").getAsFloat();
                    float y = position.get("y").getAsFloat();
                    if (Float.isFinite(x) && Float.isFinite(y)) {
                        HUD_POSITIONS.put(entry.getKey(), new float[]{x, y});
                    }
                } catch (RuntimeException ignored) {
                    // Skip malformed HUD positions.
                }
            }
        }
    }

    /**
     * Writes the current module states, settings and HUD positions to JSON.
     */
    public static void save() {
        if (!loaded) {
            return;
        }
        JsonObject root = new JsonObject();

        JsonObject modulesObject = new JsonObject();
        for (Module module : ModuleManager.getModules()) {
            JsonObject moduleObject = new JsonObject();
            moduleObject.addProperty("enabled", module.isEnabled());

            JsonObject settingsObject = new JsonObject();
            for (Setting<?> setting : module.getSettings()) {
                settingsObject.addProperty(setting.getName(), setting.serialize());
            }
            moduleObject.add("settings", settingsObject);
            modulesObject.add(module.getName(), moduleObject);
        }
        root.add("modules", modulesObject);

        JsonObject hudObject = new JsonObject();
        for (Map.Entry<String, float[]> entry : HUD_POSITIONS.entrySet()) {
            JsonObject position = new JsonObject();
            position.addProperty("x", entry.getValue()[0]);
            position.addProperty("y", entry.getValue()[1]);
            hudObject.add(entry.getKey(), position);
        }
        root.add("hud", hudObject);

        try {
            Path parent = CONFIG_PATH.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
        } catch (IOException exception) {
            VisualsPlusClient.LOGGER.warn("Could not save Visuals+ config", exception);
        }
    }

    /**
     * Returns a copy of the stored HUD position or the supplied default.
     */
    public static float[] getHudPosition(String id, float defaultX, float defaultY) {
        float[] position = HUD_POSITIONS.get(id);
        if (position == null) {
            return new float[]{defaultX, defaultY};
        }
        return new float[]{position[0], position[1]};
    }

    /**
     * Updates a HUD position in memory. Call {@link ModuleManager#saveConfig()}
     * afterwards to flush it to disk.
     */
    public static void setHudPosition(String id, float x, float y) {
        if (id == null) {
            return;
        }
        HUD_POSITIONS.put(id, new float[]{x, y});
    }
}
