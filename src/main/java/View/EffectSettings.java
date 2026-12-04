package View;

import java.util.prefs.Preferences;

/** Application preferences, shared by the settings popup, audio and animation. */
public final class EffectSettings {
    public record Values(boolean muted, boolean effects, boolean music, int effectsVolume,
                         int musicVolume, int speed, boolean reducedMotion, boolean preview) {
        public Values {
            effectsVolume = Math.max(0, Math.min(100, effectsVolume));
            musicVolume = Math.max(0, Math.min(100, musicVolume));
            speed = Math.max(50, Math.min(200, speed));
        }
    }

    private static final Values DEFAULTS = new Values(false, true, false, 55, 25, 100, false, true);
    private final Preferences preferences;
    private volatile Values values;

    EffectSettings() {
        this(null);
    }

    EffectSettings(Preferences preferences) {
        this.preferences = preferences;
        values = preferences == null ? DEFAULTS : new Values(preferences.getBoolean("muted", DEFAULTS.muted()),
                preferences.getBoolean("effects", DEFAULTS.effects()), preferences.getBoolean("music", DEFAULTS.music()),
                preferences.getInt("effectsVolume", DEFAULTS.effectsVolume()),
                preferences.getInt("musicVolume", DEFAULTS.musicVolume()), preferences.getInt("speed", DEFAULTS.speed()),
                preferences.getBoolean("reducedMotion", DEFAULTS.reducedMotion()),
                preferences.getBoolean("preview", DEFAULTS.preview()));
    }

    public static EffectSettings persistent() {
        try {
            return new EffectSettings(Preferences.userNodeForPackage(EffectSettings.class).node("ludo-effects"));
        } catch (SecurityException | IllegalStateException exception) {
            return new EffectSettings();
        }
    }

    public static EffectSettings inMemory() {
        return new EffectSettings();
    }

    public Values get() {
        return values;
    }

    void set(Values next) {
        values = next;
        if (preferences == null) return;
        try {
            preferences.putBoolean("muted", next.muted());
            preferences.putBoolean("effects", next.effects());
            preferences.putBoolean("music", next.music());
            preferences.putInt("effectsVolume", next.effectsVolume());
            preferences.putInt("musicVolume", next.musicVolume());
            preferences.putInt("speed", next.speed());
            preferences.putBoolean("reducedMotion", next.reducedMotion());
            preferences.putBoolean("preview", next.preview());
        } catch (SecurityException | IllegalStateException ignored) {
            // Keep the settings for this process when the local store is unavailable.
        }
    }
}
