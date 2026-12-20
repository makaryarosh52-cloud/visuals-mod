package ru.visualsplus.module.impl;

import ru.visualsplus.module.Category;
import ru.visualsplus.module.Module;
import ru.visualsplus.module.setting.ToggleSetting;

/**
 * Removes distracting visual effects: hurt camera tilt, fire overlay, nausea
 * and blindness effects and explosion particles. The actual cancellations are
 * performed by mixins that query the helper methods below.
 */
public final class NoRender extends Module {
    private final ToggleSetting hurtCam = addSetting(new ToggleSetting("HurtCam", true));
    private final ToggleSetting fireOverlay = addSetting(new ToggleSetting("Fire Overlay", true));
    private final ToggleSetting nauseaBlindness = addSetting(new ToggleSetting("Nausea & Blindness", true));
    private final ToggleSetting explosionParticles = addSetting(new ToggleSetting("Explosion Particles", true));

    public NoRender() {
        super("NoRender", "Removes annoying screen effects", Category.UTILITIES, 0xFF7A5C, true);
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
