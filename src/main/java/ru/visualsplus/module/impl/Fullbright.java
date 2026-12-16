package ru.visualsplus.module.impl;

import net.minecraft.client.MinecraftClient;
import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.ModuleManager;

/**
 * Maximum brightness in caves and at night without using any potion effects.
 * The visual boost itself is applied by {@code GameRendererMixin}, while this
 * module also raises the vanilla gamma option to its maximum and restores it
 * when switched off.
 */
public final class Fullbright extends Module {
    private Double originalGamma;
    private boolean gammaCaptured;

    public Fullbright() {
        super("Fullbright", "Maximum brightness in caves without potions", Category.VISUALS, 0xFFFFE66B, false);
    }

    public static boolean isActive() {
        Fullbright module = ModuleManager.get(Fullbright.class);
        return module != null && module.isEnabled();
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client.options == null) {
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
        if (!gammaCaptured) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.options != null && originalGamma != null) {
            if (client.options.getGamma().getValue() > originalGamma) {
                client.options.getGamma().setValue(originalGamma);
            }
        }
        gammaCaptured = false;
        originalGamma = null;
    }
}
