package ru.visualsplus.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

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
    private static final Class<?>[] NO_PARAMS = new Class<?>[0];
    private static Method cachedDrawItem;
    private static Method cachedDrawTexture;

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

    public static boolean setField(Object target, String name, Object value) {
        if (target == null) {
            return false;
        }
        String cacheKey = target.getClass().getName() + "#" + name;
        Field field = FIELDS.get(cacheKey);
        if (field == null) {
            field = findField(target.getClass(), name);
            if (field == null) {
                return false;
            }
            FIELDS.put(cacheKey, field);
        }
        try {
            field.set(target, value);
            return true;
        } catch (Throwable ignored) {
            return false;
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

    private static String signature(Object target, String name, Class<?>[] parameterTypes) {
        StringBuilder builder = new StringBuilder(target.getClass().getName())
                .append('#').append(name).append('#').append(parameterTypes.length);
        for (Class<?> parameterType : parameterTypes) {
            builder.append(':').append(parameterType.getName());
        }
        return builder.toString();
    }

    private static Method resolveMethod(Object target, String name, Class<?>[] parameterTypes) {
        String signature = signature(target, name, parameterTypes);
        Method method = METHODS.get(signature);
        if (method == null) {
            method = findMethod(target.getClass(), name, parameterTypes);
            if (method == null) {
                return null;
            }
            METHODS.put(signature, method);
        }
        return method;
    }

    public static Object invoke(Object target, String name, Class<?>[] parameterTypes, Object... args) {
        if (target == null) {
            return null;
        }
        Method method = resolveMethod(target, name, parameterTypes);
        if (method == null) {
            return null;
        }
        try {
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean invokeVoid(Object target, String name, Class<?>[] parameterTypes, Object... args) {
        if (target == null) {
            return false;
        }
        Method method = resolveMethod(target, name, parameterTypes);
        if (method == null) {
            return false;
        }
        try {
            method.invoke(target, args);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Object invokeNoArgs(Object target, String name) {
        return invoke(target, name, NO_PARAMS);
    }

    public static boolean invokeNoArgsVoid(Object target, String name) {
        return invokeVoid(target, name, NO_PARAMS);
    }

    // ------------------------------------------------------------------
    // Matrix stack helpers (PoseStack / DrawContext matrices).
    // ------------------------------------------------------------------

    private static Object getDrawMatrices(DrawContext context) {
        if (context == null) {
            return null;
        }
        return invokeNoArgs(context, "getMatrices");
    }

    /**
     * Pushes a matrix onto the DrawContext matrix stack. Returns {@code true}
     * only when the push actually happened, so callers can guard their pop.
     */
    public static boolean pushMatrix(DrawContext context) {
        Object matrices = getDrawMatrices(context);
        return matrices != null && invokeNoArgsVoid(matrices, "push");
    }

    public static void popMatrix(DrawContext context) {
        Object matrices = getDrawMatrices(context);
        if (matrices != null) {
            invokeNoArgsVoid(matrices, "pop");
        }
    }

    public static void translateMatrix(DrawContext context, float x, float y, float z) {
        Object matrices = getDrawMatrices(context);
        if (matrices == null) {
            return;
        }
        if (invokeVoid(matrices, "translate", new Class<?>[]{float.class, float.class, float.class},
                x, y, z)) {
            return;
        }
        invokeVoid(matrices, "translate", new Class<?>[]{double.class, double.class, double.class},
                (double) x, (double) y, (double) z);
    }

    public static void scaleMatrix(DrawContext context, float x, float y, float z) {
        Object matrices = getDrawMatrices(context);
        if (matrices == null) {
            return;
        }
        if (invokeVoid(matrices, "scale", new Class<?>[]{float.class, float.class, float.class},
                x, y, z)) {
            return;
        }
        invokeVoid(matrices, "scale", new Class<?>[]{double.class, double.class, double.class},
                (double) x, (double) y, (double) z);
    }

    /**
     * Pushes/pops the world PoseStack used during world rendering.
     */
    public static void pushPose(Object matrixStack) {
        if (matrixStack != null) {
            invokeNoArgsVoid(matrixStack, "push");
        }
    }

    public static void popPose(Object matrixStack) {
        if (matrixStack != null) {
            invokeNoArgsVoid(matrixStack, "pop");
        }
    }

    // ------------------------------------------------------------------
    // Gameplay helpers.
    // ------------------------------------------------------------------

    public static boolean isKeyPressed(MinecraftClient client, String keyBindingField) {
        if (client == null || client.options == null) {
            return false;
        }
        Object keyBinding = getField(client.options, keyBindingField);
        Object pressed = invokeNoArgs(keyBinding, "isPressed");
        return pressed instanceof Boolean value && value;
    }

    /**
     * Returns {@code true} when the local player is currently rendered in
     * first person. Falls back to {@code false} if the perspective API is not
     * available.
     */
    public static boolean isFirstPerson(MinecraftClient client) {
        if (client == null || client.options == null) {
            return false;
        }
        Object perspective = invokeNoArgs(client.options, "getPerspective");
        if (perspective == null) {
            return false;
        }
        Object result = invokeNoArgs(perspective, "isFirstPerson");
        return result instanceof Boolean value && value;
    }

    /**
     * Returns the render-interpolated position of an entity. Uses the vanilla
     * {@code getLerpedPos(float)} when present and falls back to the previous
     * tick position fields, finally to the raw position.
     */
    public static Vec3d getLerpedPos(Entity entity, float tickDelta) {
        if (entity == null) {
            return new Vec3d(0.0, 0.0, 0.0);
        }
        float delta = Math.max(0f, Math.min(1f, tickDelta));
        if (!Float.isFinite(delta)) {
            delta = 1f;
        }
        Object lerped = invoke(entity, "getLerpedPos", new Class<?>[]{float.class}, delta);
        if (!(lerped instanceof Vec3d)) {
            // Production runtime uses intermediary names; reflection strings
            // are not remapped by Loom, so try the intermediary method too.
            lerped = invoke(entity, "method_30950", new Class<?>[]{float.class}, delta);
        }
        if (lerped instanceof Vec3d pos) {
            return pos;
        }
        Object prevX = getField(entity, "prevX");
        Object prevY = getField(entity, "prevY");
        Object prevZ = getField(entity, "prevZ");
        if (!(prevX instanceof Number)) {
            prevX = getField(entity, "lastX");
            prevY = getField(entity, "lastY");
            prevZ = getField(entity, "lastZ");
        }
        if (prevX instanceof Number nx && prevY instanceof Number ny && prevZ instanceof Number nz) {
            return new Vec3d(
                    nx.doubleValue() + (entity.getX() - nx.doubleValue()) * delta,
                    ny.doubleValue() + (entity.getY() - ny.doubleValue()) * delta,
                    nz.doubleValue() + (entity.getZ() - nz.doubleValue()) * delta);
        }
        return new Vec3d(entity.getX(), entity.getY(), entity.getZ());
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

    /**
     * Draws a region of a texture. Uses a reflective lookup because the exact
     * overload set of {@link DrawContext#drawTexture} changes between versions.
     */
    public static boolean drawTexture(DrawContext context, Identifier texture,
                                      int x, int y, float u, float v, int width, int height,
                                      int regionWidth, int regionHeight,
                                      int textureWidth, int textureHeight) {
        if (context == null || texture == null) {
            return false;
        }
        Method method = cachedDrawTexture;
        if (method == null) {
            for (Method candidate : context.getClass().getMethods()) {
                if (!candidate.getName().equals("drawTexture")) {
                    continue;
                }
                Class<?>[] p = candidate.getParameterTypes();
                if (p.length != 11
                        || p[0] != Identifier.class
                        || p[1] != int.class || p[2] != int.class
                        || p[7] != int.class || p[8] != int.class
                        || p[9] != int.class || p[10] != int.class) {
                    continue;
                }
                // Vanilla uses (x, y, u, v, width, height, ...); accept the
                // swapped (x, y, width, height, u, v, ...) layout as well so a
                // mapping change cannot silently break skin rendering.
                boolean standard = p[3] == float.class && p[4] == float.class
                        && p[5] == int.class && p[6] == int.class;
                boolean alternate = p[3] == int.class && p[4] == int.class
                        && p[5] == float.class && p[6] == float.class;
                if (standard || alternate) {
                    method = candidate;
                    cachedDrawTexture = candidate;
                    break;
                }
            }
        }
        if (method == null) {
            return false;
        }
        try {
            if (method.getParameterTypes()[3] == float.class) {
                method.invoke(context, texture, x, y, u, v, width, height,
                        regionWidth, regionHeight, textureWidth, textureHeight);
            } else {
                method.invoke(context, texture, x, y, width, height, u, v,
                        regionWidth, regionHeight, textureWidth, textureHeight);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Reads the current world time of day (0..24000). Returns {@code -1} when
     * it cannot be resolved.
     */
    public static long getTimeOfDay(ClientWorld world) {
        if (world == null) {
            return -1L;
        }
        Object result = invokeNoArgs(world, "getTimeOfDay");
        if (!(result instanceof Number)) {
            result = invokeNoArgs(world, "method_8532");
        }
        if (result instanceof Number number) {
            return number.longValue();
        }
        Object field = getField(world, "timeOfDay");
        if (field instanceof Number number) {
            return number.longValue();
        }
        return -1L;
    }

    public static void setTimeOfDay(ClientWorld world, long timeOfDay) {
        if (world == null) {
            return;
        }
        Class<?>[] longParam = new Class<?>[]{long.class};
        if (invokeVoid(world, "setTimeOfDay", longParam, timeOfDay)) {
            return;
        }
        if (invokeVoid(world, "setTime", longParam, timeOfDay)) {
            return;
        }
        // Last resort: write the backing time field directly.
        Object current = getField(world, "timeOfDay");
        if (current instanceof Number) {
            setField(world, "timeOfDay", timeOfDay);
        } else {
            setField(world, "time", timeOfDay);
        }
    }
}
