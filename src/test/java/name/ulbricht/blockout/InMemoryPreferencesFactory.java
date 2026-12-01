package name.ulbricht.blockout;

import java.util.prefs.Preferences;
import java.util.prefs.PreferencesFactory;

/// A [PreferencesFactory] that keeps the preference trees in memory, so tests never touch the real
/// user preferences. Activated with `-Djava.util.prefs.PreferencesFactory` (see `test.jvm.options`
/// in the POM).
public final class InMemoryPreferencesFactory implements PreferencesFactory {

    private static Preferences userRoot = new InMemoryPreferences(null, "");
    private static Preferences systemRoot = new InMemoryPreferences(null, "");

    /// Created by [Preferences] through reflection.
    public InMemoryPreferencesFactory() {
    }

    @Override
    public Preferences userRoot() {
        return userRoot;
    }

    @Override
    public Preferences systemRoot() {
        return systemRoot;
    }

    /// Replaces both trees with empty ones; call it before each test for isolation.
    public static void reset() {
        userRoot = new InMemoryPreferences(null, "");
        systemRoot = new InMemoryPreferences(null, "");
    }
}
