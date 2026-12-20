package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;
import ru.visualsplus.module.setting.ColorSetting;
import ru.visualsplus.module.setting.ModeSetting;
import ru.visualsplus.module.setting.SliderSetting;
import ru.visualsplus.module.setting.ToggleSetting;
import ru.visualsplus.util.ClientCompat;
import ru.visualsplus.util.ColorUtil;

import java.util.Random;

/**
 * Client-side world ambience:
 * <ul>
 *     <li>Time of day override (Day / Sunset / Night / Midnight).</li>
 *     <li>Winter mode: snowfall in any biome (including warm/dry biomes) plus an icy sky tint.</li>
 *     <li>Custom fog colour and density.</li>
 * </ul>
 * Only visual client state is changed, nothing is sent to the server.
 */
public final class WorldCustomizer extends Module {
    private static final long[] MODE_TIMES = {6000L, 12500L, 14500L, 18000L};
    public static final int WINTER_FOG_COLOR = 0x9FC4E8;
    public static final int WINTER_SKY_COLOR = 0xB6D6F5;

    private final ModeSetting timeSetting = addSetting(new ModeSetting(
            "Time", "Day", "Day", "Sunset", "Night", "Midnight"));
    private final ToggleSetting winterSetting = addSetting(new ToggleSetting("Winter Mode", false));
    private final SliderSetting snowfallSetting = addSetting(new SliderSetting("Snowfall", 1.0f, 0.2f, 3.0f, 0.05f));
    private final ToggleSetting fogSetting = addSetting(new ToggleSetting("Custom Fog", false));
    private final ColorSetting fogColorSetting = addSetting(new ColorSetting("Fog Color", 0x9FC4E8));
    private final SliderSetting fogDensitySetting = addSetting(new SliderSetting("Fog Density", 1.0f, 0.2f, 3.0f, 0.05f));

    private final Random random = new Random();

    public WorldCustomizer() {
        super("WorldCustomizer", "Client time of day, winter snow with icy sky and custom fog", Category.VISUALS, 0x7FC8FF, false);
    }

    @Override
    public void onTick(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null) {
            return;
        }

        int index = Math.max(0, Math.min(MODE_TIMES.length - 1, timeSetting.getIndex()));
        ClientCompat.setTimeOfDay(world, MODE_TIMES[index]);

        if (winterSetting.get() && client.player != null) {
            spawnWinterSnow(world, client.player);
        }
    }

    /**
     * Spawns vanilla snowflake particles around the player regardless of the
     * current biome or weather, so winter mode works in every dimension biome.
     */
    private void spawnWinterSnow(ClientWorld world, ClientPlayerEntity player) {
        float rate = snowfallSetting.getFloat();
        int attempts = Math.max(1, Math.round(rate * 3f));
        for (int i = 0; i < attempts; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double distance = Math.sqrt(random.nextDouble()) * 12.0;
            double x = player.getX() + Math.cos(angle) * distance;
            double z = player.getZ() + Math.sin(angle) * distance;
            double y = player.getY() + 5.5 + random.nextDouble() * 5.0;
            double velocityX = (random.nextDouble() - 0.5) * 0.08;
            double velocityY = -(0.32 + random.nextDouble() * 0.24) * rate;
            double velocityZ = (random.nextDouble() - 0.5) * 0.08;
            world.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, velocityX, velocityY, velocityZ);
        }
    }

    public boolean winterActive() {
        return isEnabled() && winterSetting.get();
    }

    public boolean customFogActive() {
        return isEnabled() && fogSetting.get();
    }

    public int getFogColor() {
        return fogColorSetting.getColor();
    }

    public float getFogDensity() {
        return fogDensitySetting.getFloat();
    }

    /**
     * Effective fog density including the subtle winter thickening.
     */
    public float effectiveFogDensity() {
        float density = customFogActive() ? fogDensitySetting.getFloat() : 1.0f;
        if (winterActive()) {
            density *= 1.12f;
        }
        return Math.max(0.05f, density);
    }

    public static WorldCustomizer active() {
        WorldCustomizer module = ModuleManager.get(WorldCustomizer.class);
        return module != null && module.isEnabled() ? module : null;
    }

    public static boolean isWinterActive() {
        WorldCustomizer module = active();
        return module != null && module.winterSetting.get();
    }

    public static int colorChannel(int rgb, int shift) {
        return (rgb >> shift) & 0xFF;
    }

    public static float mixChannel(float original, int rgb, int shift, float amount) {
        float target = colorChannel(rgb, shift) / 255f;
        return original + (target - original) * ColorUtil.clamp01(amount);
    }
}
