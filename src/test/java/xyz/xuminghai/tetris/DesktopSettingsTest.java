package xyz.xuminghai.tetris;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.UUID;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DesktopSettingsTest {
    private final Preferences store = Preferences.userRoot().node("tetris-test-" + UUID.randomUUID());

    @AfterEach
    void cleanUp() throws BackingStoreException {
        store.removeNode();
    }

    @Test
    void restoresIndependentChoicesAndAllowsReturningToDefaults() throws BackingStoreException {
        assertEquals(DesktopSettings.DEFAULTS, DesktopSettings.read(store));
        for (var settings : new DesktopSettings[]{
                new DesktopSettings(Locale.ENGLISH, true, false, true),
                new DesktopSettings(Locale.CHINA, false, true, false), DesktopSettings.DEFAULTS}) {
            settings.write(store);
            assertEquals(settings, DesktopSettings.read(store));
        }
    }

    @Test
    void invalidValuesFallBackWithoutDiscardingOtherChoices() {
        store.put("language", "unknown");
        store.put("music", "bad");
        store.putBoolean("effects", false);
        assertEquals(new DesktopSettings(Locale.CHINA, false, true, false), DesktopSettings.read(store));
    }
}
