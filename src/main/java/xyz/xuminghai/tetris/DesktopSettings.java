package xyz.xuminghai.tetris;

import java.util.Locale;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/** Personal desktop preferences. Capture tools and benchmarks never open the user store. */
record DesktopSettings(Locale language, boolean reducedMotion, boolean music, boolean effects) {
    static final DesktopSettings DEFAULTS = new DesktopSettings(Locale.CHINA, false, true, true);

    static DesktopSettings load() {
        try {
            return read(Preferences.userNodeForPackage(DesktopSettings.class));
        }
        catch (SecurityException | IllegalStateException e) {
            System.err.println("Desktop settings unavailable. Using defaults.");
            return DEFAULTS;
        }
    }

    static DesktopSettings read(Preferences store) {
        return new DesktopSettings("en".equals(store.get("language", "")) ? Locale.ENGLISH : DEFAULTS.language,
                store.getBoolean("reducedMotion", DEFAULTS.reducedMotion),
                store.getBoolean("music", DEFAULTS.music),
                store.getBoolean("effects", DEFAULTS.effects));
    }

    void save() {
        try {
            write(Preferences.userNodeForPackage(DesktopSettings.class));
        }
        catch (SecurityException | IllegalStateException | BackingStoreException e) {
            System.err.println("Could not save desktop settings.");
        }
    }

    void write(Preferences store) throws BackingStoreException {
        store.put("language", language.getLanguage());
        store.putBoolean("reducedMotion", reducedMotion);
        store.putBoolean("music", music);
        store.putBoolean("effects", effects);
        store.flush();
    }
}
