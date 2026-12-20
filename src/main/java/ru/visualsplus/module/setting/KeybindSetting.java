package ru.visualsplus.module.setting;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

/**
 * Keyboard shortcut option. Stores a raw GLFW key code and can be used both as
 * a display-only binding and as a live pressed state.
 */
public final class KeybindSetting extends Setting<Integer> {
    public static final int NONE = GLFW.GLFW_KEY_UNKNOWN;

    private boolean listening;

    public KeybindSetting(String name, int defaultKey) {
        super(name, normalize(defaultKey));
    }

    public int getKey() {
        return getValue();
    }

    public void setKey(int keyCode) {
        setValue(keyCode);
    }

    public boolean isBound() {
        return getKey() > NONE;
    }

    public boolean isListening() {
        return listening;
    }

    public void setListening(boolean listening) {
        this.listening = listening;
    }

    /**
     * True while the bound physical key is held down.
     */
    public boolean isDown() {
        int key = getKey();
        if (key <= NONE) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) {
            return false;
        }
        return GLFW.glfwGetKey(client.getWindow().getHandle(), key) == GLFW.GLFW_PRESS;
    }

    @Override
    protected Integer sanitize(Integer newValue) {
        if (newValue == null) {
            return NONE;
        }
        return normalize(newValue);
    }

    private static int normalize(int keyCode) {
        if (keyCode < 0) {
            return NONE;
        }
        return keyCode;
    }

    public String getKeyName() {
        return keyName(getKey());
    }

    public static String keyName(int key) {
        if (key <= NONE) {
            return "NONE";
        }
        switch (key) {
            case GLFW.GLFW_KEY_RIGHT_SHIFT:
                return "R-SHIFT";
            case GLFW.GLFW_KEY_LEFT_SHIFT:
                return "L-SHIFT";
            case GLFW.GLFW_KEY_RIGHT_CONTROL:
                return "R-CTRL";
            case GLFW.GLFW_KEY_LEFT_CONTROL:
                return "L-CTRL";
            case GLFW.GLFW_KEY_RIGHT_ALT:
                return "R-ALT";
            case GLFW.GLFW_KEY_LEFT_ALT:
                return "L-ALT";
            case GLFW.GLFW_KEY_SPACE:
                return "SPACE";
            case GLFW.GLFW_KEY_TAB:
                return "TAB";
            case GLFW.GLFW_KEY_ENTER:
                return "ENTER";
            case GLFW.GLFW_KEY_ESCAPE:
                return "ESC";
            case GLFW.GLFW_KEY_BACKSPACE:
                return "BACKSPACE";
            case GLFW.GLFW_KEY_INSERT:
                return "INSERT";
            case GLFW.GLFW_KEY_DELETE:
                return "DELETE";
            case GLFW.GLFW_KEY_HOME:
                return "HOME";
            case GLFW.GLFW_KEY_END:
                return "END";
            case GLFW.GLFW_KEY_PAGE_UP:
                return "PAGE UP";
            case GLFW.GLFW_KEY_PAGE_DOWN:
                return "PAGE DOWN";
            case GLFW.GLFW_KEY_UP:
                return "UP";
            case GLFW.GLFW_KEY_DOWN:
                return "DOWN";
            case GLFW.GLFW_KEY_LEFT:
                return "LEFT";
            case GLFW.GLFW_KEY_RIGHT:
                return "RIGHT";
            case GLFW.GLFW_KEY_CAPS_LOCK:
                return "CAPS";
            default:
                break;
        }
        if (key >= GLFW.GLFW_KEY_F1 && key <= GLFW.GLFW_KEY_F25) {
            return "F" + (key - GLFW.GLFW_KEY_F1 + 1);
        }
        String name = GLFW.glfwGetKeyName(key, 0);
        if (name != null && !name.isBlank()) {
            return name.toUpperCase(java.util.Locale.ROOT);
        }
        return "KEY " + key;
    }

    @Override
    public String getDisplayValue() {
        return isListening() ? "..." : getKeyName();
    }

    @Override
    public String serialize() {
        return Integer.toString(getKey());
    }

    @Override
    public void deserialize(String raw) {
        if (raw == null) {
            return;
        }
        try {
            setValue(Integer.parseInt(raw.trim()));
        } catch (NumberFormatException ignored) {
        }
    }
}
