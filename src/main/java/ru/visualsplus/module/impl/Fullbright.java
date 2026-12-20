package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;

/**
 * Maximum brightness in caves and at night without using any potion effects.
 * The visual boost itself is applied by {@code GameRendererMixin}, while this
 * module also raises the vanilla gamma option to its maximum and restores it
 * when switched off or when leaving the world.
 */
public final class Fullbright extends Module {
    private Double originalGamma;
    private boolean gammaCaptured;

    public Fullbright() {
        super("Fullbright", "Maximum brightness in caves without potions", Category.UTILITIES, 0xFFFFE66B, false);
    }

    public static boolean isActive() {
        Fullbright module = ModuleManager.get(Fullbright.class);
        return module != null && module.isEnabled();
    }

    private void restoreGamma(MinecraftClient client) {
        if (!gammaCaptured) {
            return;
        }
        if (client != null && client.options != null && originalGamma != null) {
            // Always put the user's own gamma value back, even if it was
            // originally higher than 1.0 (e.g. a resource pack or another mod).
            client.options.getGamma().setValue(originalGamma);
        }
        gammaCaptured = false;
        originalGamma = null;
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client == null || client.options == null) {
            return;
        }
        if (client.world == null || client.player == null) {
            // Left the world: release the option so the next world captures a
            // fresh original value instead of reusing a stale one.
            restoreGamma(client);
            return;
        }
        if (!gammaCaptured) {
            originalGamma = client.options.getGamma().getValue();
            gammaCaptured = true;
        }
        if (client.options.getGamma().getValue() < 1.0) {
            client.options.getGamma().setValue(1.0);
        }
    }

    @Override
    protected void onDisable() {
        restoreGamma(MinecraftClient.getInstance());
    }
}
