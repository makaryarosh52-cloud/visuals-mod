package ru.visualsplus.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.world.ClientWorld;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small reflection bridge for the few Minecraft methods/fields that are not
 * part of the minimal compile-time API shim. Every call is guarded, so a
 * missing method simply degrades to a safe fallback instead of crashing.
 */
public final class ClientCompat {
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();
    private static Method cachedDrawItem;

    private ClientCompat() {
    }

    public static Object getField(Object target, String name) {
        if (target == null) {
            return null;
        }
        String cacheKey = target.getClass().getName() + "#" + name;
        Field field = FIELDS.get(cacheKey);
        if (field == null) {
            field = findField(target.getClass(), name);
            if (field == null) {
                return null;
            }
            FIELDS.put(cacheKey, field);
        }
        try {
            return field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... parameterTypes) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod(name, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    public static Object invoke(Object target, String name, Class<?>[] parameterTypes, Object... args) {
        if (target == null) {
            return null;
        }
        String signature = target.getClass().getName() + "#" + name + "#" + parameterTypes.length;
        for (Class<?> parameterType : parameterTypes) {
            signature += ":" + parameterType.getName();
        }
        Method method = METHODS.get(signature);
        if (method == null) {
            method = findMethod(target.getClass(), name, parameterTypes);
            if (method == null) {
                return null;
            }
            METHODS.put(signature, method);
        }
        try {
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Object invokeNoArgs(Object target, String name) {
        return invoke(target, name, new Class<?>[0]);
    }

    public static boolean isKeyPressed(MinecraftClient client, String keyBindingField) {
        if (client == null || client.options == null) {
            return false;
        }
        Object keyBinding = getField(client.options, keyBindingField);
        Object pressed = invokeNoArgs(keyBinding, "isPressed");
        return pressed instanceof Boolean value && value;
    }

    public static Object getInventory(Object player) {
        return invokeNoArgs(player, "getInventory");
    }

    public static Object getInventoryStack(Object inventory, int slot) {
        if (inventory == null) {
            return null;
        }
        Object result = invoke(inventory, "getStack", new Class<?>[]{int.class}, slot);
        if (result != null) {
            return result;
        }
        // Fallback for inventories exposing direct lists.
        Object main = getField(inventory, "main");
        if (main instanceof java.util.List<?> list && slot >= 0 && slot < list.size()) {
            return list.get(slot);
        }
        return null;
    }

    public static boolean isStackEmpty(Object stack) {
        if (stack == null) {
            return true;
        }
        Object empty = invokeNoArgs(stack, "isEmpty");
        return !(empty instanceof Boolean value) || value;
    }

    public static boolean drawItem(DrawContext context, Object stack, int x, int y) {
        if (context == null || stack == null) {
            return false;
        }
        Method method = cachedDrawItem;
        if (method == null) {
            for (Method candidate : context.getClass().getMethods()) {
                Class<?>[] parameters = candidate.getParameterTypes();
                if (candidate.getName().equals("drawItem")
                        && parameters.length == 3
                        && parameters[1] == int.class
                        && parameters[2] == int.class) {
                    method = candidate;
                    cachedDrawItem = candidate;
                    break;
                }
            }
        }
        if (method == null) {
            return false;
        }
        try {
            method.invoke(context, stack, x, y);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setTimeOfDay(ClientWorld world, long timeOfDay) {
        if (world == null) {
            return;
        }
        invoke(world, "setTimeOfDay", new Class<?>[]{long.class}, timeOfDay);
    }
}
