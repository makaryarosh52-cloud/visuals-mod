package ru.visualsplus.module.impl;

import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.BooleanSetting;

/**
 * Removes distracting visual effects: hurt camera tilt, fire overlay, nausea
 * and blindness effects and explosion particles. The actual cancellations are
 * performed by mixins that query the helper methods below.
 */
public final class NoRender extends Module {
    private final BooleanSetting hurtCam = addSetting(new BooleanSetting("HurtCam", true));
    private final BooleanSetting fireOverlay = addSetting(new BooleanSetting("Fire Overlay", true));
    private final BooleanSetting nauseaBlindness = addSetting(new BooleanSetting("Nausea & Blindness", true));
    private final BooleanSetting explosionParticles = addSetting(new BooleanSetting("Explosion Particles", true));

    public NoRender() {
        super("NoRender", "Removes annoying screen effects", Category.VISUALS, 0xFF7A5C, true);
    }

    public boolean hideHurtCam() {
        return isEnabled() && hurtCam.get();
    }

    public boolean hideFireOverlay() {
        return isEnabled() && fireOverlay.get();
    }

    public boolean hideNauseaBlindness() {
        return isEnabled() && nauseaBlindness.get();
    }

    public boolean hideExplosionParticles() {
        return isEnabled() && explosionParticles.get();
    }
}
