package ru.visualsplus.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import ru.visualsplus.VisualsPlusClient;
import ru.visualsplus.gui.MenuSettings;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.setting.Setting;
import ru.visualsplus.module.setting.SliderSetting;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON persistence for Visuals+.
 * <p>
 * Stores enabled states, every module setting (colours, modes, sliders,
 * toggles, key binds), global ClickGUI menu settings under the {@code "menu"}
 * key and movable HUD element positions and scales in
 * {@code config/visualsplus.json}. Writes are atomic so a crash during
 * shutdown cannot corrupt the existing config file.
 */
public final class ConfigSystem {
    private static final int CONFIG_VERSION = 3;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("visualsplus.json");
    private static final Object LOCK = new Object();
    private static final Map<String, HudData> HUD_DATA = new LinkedHashMap<>();
    private static final Map<String, Float> PENDING_HUD_SCALES = new LinkedHashMap<>();
    private static boolean loaded;
    private static boolean legacyNewYearTheme = true;

    private ConfigSystem() {
    }

    public static Path getConfigPath() {
        return CONFIG_PATH;
    }

    /**
     * @return {@code true} when a config file already exists on disk
     */
    public static boolean exists() {
        return Files.isRegularFile(CONFIG_PATH);
    }

    /**
     * Reads the config file and applies stored values to the menu, all
     * registered modules and the movable HUD elements.
     */
    public static void load() {
        synchronized (LOCK) {
            loaded = true;
            HUD_DATA.clear();
            PENDING_HUD_SCALES.clear();
            legacyNewYearTheme = true;
            if (!Files.isRegularFile(CONFIG_PATH)) {
                return;
            }
            try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed == null || !parsed.isJsonObject()) {
                    return;
                }
                JsonObject root = parsed.getAsJsonObject();
                loadMenu(root);
                loadModules(root);
                loadHudData(root);
            } catch (Exception exception) {
                VisualsPlusClient.LOGGER.warn("Could not read Visuals+ config, using defaults", exception);
            }
        }
    }

    private static void loadMenu(JsonObject root) {
        MenuSettings menu = MenuSettings.get();
        if (root.has("menu") && root.get("menu").isJsonObject()) {
            applySettings(menu.getSettings(), root.getAsJsonObject("menu"));
            return;
        }
        // Backwards compatibility with configs written before the general
        // menu settings panel existed (root-level NewYearTheme flag).
        if (root.has("NewYearTheme") && root.get("NewYearTheme").isJsonPrimitive()) {
            try {
                legacyNewYearTheme = root.get("NewYearTheme").getAsBoolean();
            } catch (RuntimeException ignored) {
                legacyNewYearTheme = true;
            }
            menu.newYearTheme.set(legacyNewYearTheme);
        }
    }

    private static void applySettings(List<Setting<?>> settings, JsonObject object) {
        for (Setting<?> setting : settings) {
            JsonElement value = object.get(setting.getName());
            if (value == null) {
                value = object.get(setting.getStorageKey());
            }
            if (value == null || !value.isJsonPrimitive()) {
                continue;
            }
            try {
                setting.deserialize(value.getAsString());
            } catch (RuntimeException ignored) {
                // Skip malformed setting values without aborting the load.
            }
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
                try {
                    module.setEnabled(moduleObject.get("enabled").getAsBoolean());
                } catch (RuntimeException ignored) {
                    // Ignore malformed enabled flag.
                }
            }
            if (moduleObject.has("bind") && moduleObject.get("bind").isJsonPrimitive()) {
                try {
                    int key = Math.round(moduleObject.get("bind").getAsFloat());
                    module.setBindKey(key);
                } catch (RuntimeException ignored) {
                    // Ignore malformed key bind.
                }
            }
            if (moduleObject.has("settings") && moduleObject.get("settings").isJsonObject()) {
                applySettings(module.getSettings(), moduleObject.getAsJsonObject("settings"));
            }
        }
    }

    private static void loadHudData(JsonObject root) {
        if (!root.has("hud") || !root.get("hud").isJsonObject()) {
            return;
        }
        JsonObject hudObject = root.getAsJsonObject("hud");
        for (Map.Entry<String, JsonElement> entry : hudObject.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || !entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject position = entry.getValue().getAsJsonObject();
            if (!position.has("x") || !position.has("y")) {
                continue;
            }
            try {
                float x = position.get("x").getAsFloat();
                float y = position.get("y").getAsFloat();
                if (!Float.isFinite(x) || !Float.isFinite(y)) {
                    continue;
                }
                float scale = 1f;
                if (position.has("scale") && position.get("scale").isJsonPrimitive()) {
                    float rawScale = position.get("scale").getAsFloat();
                    if (Float.isFinite(rawScale) && rawScale > 0f) {
                        scale = rawScale;
                    }
                }
                boolean normalized;
                if (position.has("normalized") && position.get("normalized").isJsonPrimitive()) {
                    normalized = position.get("normalized").getAsBoolean();
                } else {
                    // Backwards compatibility: older configs stored InventoryHUD
                    // positions as 0..1 fractions without an explicit flag.
                    normalized = x >= 0f && x <= 1f && y >= 0f && y <= 1f;
                }
                HUD_DATA.put(entry.getKey(), new HudData(x, y, scale, normalized));
            } catch (RuntimeException ignored) {
                // Skip malformed HUD entries.
            }
        }

        // Apply stored HUD scales to the matching module settings.
        for (Module module : ModuleManager.getModules()) {
            String hudId = module.getHudId();
            if (hudId == null) {
                continue;
            }
            HudData data = HUD_DATA.get(hudId);
            if (data == null) {
                continue;
            }
            SliderSetting scaleSetting = findScaleSetting(module);
            if (scaleSetting != null) {
                scaleSetting.setFloat(data.scale);
                data.scale = scaleSetting.getFloat();
                // Keep the registered HUD id in sync with the module's actual id.
                HUD_DATA.putIfAbsent(hudId, data);
            }
        }
    }

    /**
     * Writes the current module states, settings, binds, menu options and HUD
     * positions/scales to JSON using an atomic replace.
     */
    public static void save() {
        synchronized (LOCK) {
            if (!loaded) {
                return;
            }
            JsonObject root = new JsonObject();
            root.addProperty("version", CONFIG_VERSION);

            // Global ClickGUI menu settings.
            JsonObject menuObject = new JsonObject();
            for (Setting<?> setting : MenuSettings.get().getSettings()) {
                menuObject.addProperty(setting.getStorageKey(), setting.serialize());
            }
            root.add("menu", menuObject);

            JsonObject modulesObject = new JsonObject();
            for (Module module : ModuleManager.getModules()) {
                JsonObject moduleObject = new JsonObject();
                moduleObject.addProperty("enabled", module.isEnabled());
                moduleObject.addProperty("bind", module.getBindKey());

                JsonObject settingsObject = new JsonObject();
                for (Setting<?> setting : module.getSettings()) {
                    settingsObject.addProperty(setting.getName(), setting.serialize());
                }
                moduleObject.add("settings", settingsObject);
                modulesObject.add(module.getName(), moduleObject);
            }
            root.add("modules", modulesObject);

            // Keep HUD scale in sync with the module's Scale setting.
            for (Module module : ModuleManager.getModules()) {
                String hudId = module.getHudId();
                if (hudId == null) {
                    continue;
                }
                HudData data = HUD_DATA.get(hudId);
                if (data == null) {
                    continue;
                }
                SliderSetting scaleSetting = findScaleSetting(module);
                if (scaleSetting != null) {
                    data.scale = scaleSetting.getFloat();
                }
            }

            JsonObject hudObject = new JsonObject();
            for (Map.Entry<String, HudData> entry : HUD_DATA.entrySet()) {
                HudData data = entry.getValue();
                if (data == null || !Float.isFinite(data.x) || !Float.isFinite(data.y)) {
                    continue;
                }
                JsonObject position = new JsonObject();
                position.addProperty("x", data.x);
                position.addProperty("y", data.y);
                position.addProperty("scale", Float.isFinite(data.scale) && data.scale > 0f ? data.scale : 1f);
                position.addProperty("normalized", data.normalized);
                hudObject.add(entry.getKey(), position);
            }
            root.add("hud", hudObject);

            writeAtomically(root);
        }
    }

    private static void writeAtomically(JsonObject root) {
        Path tempFile = null;
        try {
            Path parent = CONFIG_PATH.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            StringWriter stringWriter = new StringWriter();
            GSON.toJson(root, stringWriter);
            String json = stringWriter.toString();

            if (parent != null) {
                tempFile = Files.createTempFile(parent, "visualsplus", ".tmp");
                Files.writeString(tempFile, json, StandardCharsets.UTF_8);
                try {
                    Files.move(tempFile, CONFIG_PATH, StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException exception) {
                    Files.move(tempFile, CONFIG_PATH, StandardCopyOption.REPLACE_EXISTING);
                }
                tempFile = null;
            } else {
                try (Writer writer = Files.newBufferedWriter(CONFIG_PATH, StandardCharsets.UTF_8)) {
                    writer.write(json);
                }
            }
        } catch (Exception exception) {
            VisualsPlusClient.LOGGER.warn("Could not save Visuals+ config", exception);
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static SliderSetting findScaleSetting(Module module) {
        if (module == null) {
            return null;
        }
        for (Setting<?> setting : module.getSettings()) {
            if (setting instanceof SliderSetting slider && "scale".equalsIgnoreCase(setting.getStorageKey())) {
                return slider;
            }
        }
        return null;
    }

    private static float defaultScaleForHud(String id) {
        Module module = ModuleManager.getByHudId(id);
        if (module != null) {
            SliderSetting scaleSetting = findScaleSetting(module);
            if (scaleSetting != null) {
                return scaleSetting.getFloat();
            }
        }
        return 1f;
    }

    /**
     * Returns a copy of the stored HUD position or the supplied default.
     */
    public static float[] getHudPosition(String id, float defaultX, float defaultY) {
        return getHudPosition(id, defaultX, defaultY, false);
    }

    /**
     * Returns a copy of the stored HUD position or the supplied default. When
     * no entry exists yet the default is registered so it is written on the
     * next save.
     */
    public static float[] getHudPosition(String id, float defaultX, float defaultY, boolean defaultNormalized) {
        synchronized (LOCK) {
            if (id == null) {
                return new float[]{defaultX, defaultY};
            }
            HudData data = HUD_DATA.get(id);
            if (data == null) {
                data = new HudData(defaultX, defaultY, takePendingScale(id, defaultScaleForHud(id)), defaultNormalized);
                HUD_DATA.put(id, data);
                return new float[]{defaultX, defaultY};
            }
            return new float[]{data.x, data.y};
        }
    }

    /**
     * Updates a HUD position in memory. Call {@link ModuleManager#saveConfig()}
     * afterwards to flush it to disk.
     */
    public static void setHudPosition(String id, float x, float y) {
        synchronized (LOCK) {
            if (id == null || !Float.isFinite(x) || !Float.isFinite(y)) {
                return;
            }
            HudData data = HUD_DATA.get(id);
            if (data == null) {
                HUD_DATA.put(id, new HudData(x, y, takePendingScale(id, defaultScaleForHud(id)), false));
            } else {
                data.x = x;
                data.y = y;
                data.normalized = false;
            }
        }
    }

    public static void setHudPosition(String id, float x, float y, float scale) {
        setHudPosition(id, x, y);
        setHudScale(id, scale);
    }

    public static boolean isHudNormalized(String id) {
        synchronized (LOCK) {
            HudData data = HUD_DATA.get(id);
            return data != null && data.normalized;
        }
    }

    public static boolean isHudEntryPresent(String id) {
        synchronized (LOCK) {
            return HUD_DATA.containsKey(id);
        }
    }

    public static float getHudScale(String id, float defaultScale) {
        synchronized (LOCK) {
            HudData data = HUD_DATA.get(id);
            if (data != null) {
                if (Float.isFinite(data.scale) && data.scale > 0f) {
                    return data.scale;
                }
            } else {
                Float pending = PENDING_HUD_SCALES.get(id);
                if (pending != null && Float.isFinite(pending) && pending > 0f) {
                    return pending;
                }
            }
            return defaultScale;
        }
    }

    public static void setHudScale(String id, float scale) {
        synchronized (LOCK) {
            if (id == null || !Float.isFinite(scale) || scale <= 0f) {
                return;
            }
            HudData data = HUD_DATA.get(id);
            if (data == null) {
                // No position recorded yet: remember the scale without
                // fabricating a bogus (0, 0) position entry.
                PENDING_HUD_SCALES.put(id, scale);
            } else {
                data.scale = scale;
            }
        }
    }

    private static float takePendingScale(String id, float fallback) {
        Float pending = PENDING_HUD_SCALES.remove(id);
        if (pending != null && Float.isFinite(pending) && pending > 0f) {
            return pending;
        }
        return fallback;
    }

    public static boolean isNewYearTheme() {
        return MenuSettings.get().newYearTheme.get();
    }

    private static final class HudData {
        float x;
        float y;
        float scale;
        boolean normalized;

        HudData(float x, float y, float scale, boolean normalized) {
            this.x = x;
            this.y = y;
            this.scale = scale;
            this.normalized = normalized;
        }
    }
}
