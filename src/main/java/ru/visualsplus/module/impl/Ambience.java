package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;

/**
 * Client-side time-of-day override. The client world time is forced every tick,
 * so the vanilla sky, fog, sun/moon and lighting colours follow the chosen
 * mode without sending anything to the server.
 * <p>
 * The original world time is remembered when the module (or world) is first
 * captured and restored when the module is disabled, when the world changes or
 * when the player disconnects.
 */
public final class Ambience extends Module {
    private static final long DAY_LENGTH = 24000L;
    private static final long[] MODE_TIMES = {6000L, 12500L, 14500L, 18000L};

    private final ModeSetting modeSetting = addSetting(new ModeSetting(
            "Time", "День", "День", "Закат", "Ночь", "Полночь"));
    private final SliderSetting transitionSetting = addSetting(new SliderSetting(
            "Transition", 10f, 0f, 40f, 1f));

    private long currentTime = -1L;
    private long lastTarget = -1L;
    private boolean transitioning;
    private long transitionFrom;
    private long transitionDelta;
    private int transitionElapsed;
    private int transitionLength;

    private ClientWorld capturedWorld;
    private long originalTime = -1L;

    public Ambience() {
        super("Ambience", "Client-side time of day, sky and fog ambience", Category.VISUALS, ColorUtil.VIOLET, false);
    }

    private void resetTransition() {
        currentTime = -1L;
        lastTarget = -1L;
        transitioning = false;
        transitionFrom = 0L;
        transitionDelta = 0L;
        transitionElapsed = 0;
        transitionLength = 0;
    }

    private void captureWorld(ClientWorld world) {
        capturedWorld = world;
        originalTime = world == null ? -1L : ClientCompat.getTimeOfDay(world);
    }

    private void restoreCaptured() {
        if (capturedWorld != null && originalTime >= 0L) {
            ClientCompat.setTimeOfDay(capturedWorld, originalTime);
        }
        capturedWorld = null;
        originalTime = -1L;
    }

    @Override
    protected void onEnable() {
        resetTransition();
    }

    @Override
    protected void onDisable() {
        restoreCaptured();
        resetTransition();
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client.world == null) {
            restoreCaptured();
            resetTransition();
            return;
        }

        if (capturedWorld != client.world) {
            // Restore the previous world before forgetting it (dimension change
            // or reconnect), then remember the real time of the new world.
            restoreCaptured();
            resetTransition();
            captureWorld(client.world);
        }

        int index = Math.max(0, Math.min(MODE_TIMES.length - 1, modeSetting.getIndex()));
        long target = MODE_TIMES[index];

        if (lastTarget != target) {
            lastTarget = target;
            if (currentTime < 0L) {
                currentTime = target;
                transitioning = false;
            } else {
                int ticks = Math.round(transitionSetting.getFloat());
                if (ticks <= 0) {
                    currentTime = target;
                    transitioning = false;
                } else {
                    long delta = Math.floorMod(target - currentTime, DAY_LENGTH);
                    if (delta > DAY_LENGTH / 2) {
                        delta -= DAY_LENGTH;
                    }
                    transitionFrom = currentTime;
                    transitionDelta = delta;
                    transitionElapsed = 0;
                    transitionLength = ticks;
                    transitioning = true;
                }
            }
        }

        if (transitioning) {
            transitionElapsed++;
            float progress = Math.min(1f, transitionElapsed / (float) transitionLength);
            float eased = progress * progress * (3f - 2f * progress);
            currentTime = Math.floorMod(Math.round(transitionFrom + transitionDelta * eased), DAY_LENGTH);
            if (transitionElapsed >= transitionLength) {
                currentTime = target;
                transitioning = false;
            }
        }

        if (currentTime < 0L) {
            currentTime = target;
        }
        ClientCompat.setTimeOfDay(client.world, currentTime);
    }
}
