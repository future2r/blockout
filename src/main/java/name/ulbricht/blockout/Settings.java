package name.ulbricht.blockout;

import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/// Last used setup, starting level and sound switch, stored in a preferences node.
///
/// The keys use the original's terms: `pit.length` is the horizontal extent
/// ([Setup#width]) and `pit.width` the vertical one ([Setup#height]).
final class Settings {

    private final Preferences node;
    private Setup setup = Setup.FLAT_FUN;
    private int startLevel;
    private boolean sound = true;

    Settings(final Preferences node) {
        this.node = node;
        try {
            this.setup = new Setup(
                    node.getInt("pit.length", Setup.FLAT_FUN.width()),
                    node.getInt("pit.width", Setup.FLAT_FUN.height()),
                    node.getInt("pit.depth", Setup.FLAT_FUN.depth()),
                    BlockSet.valueOf(node.get("blockset", Setup.FLAT_FUN.blockSet().name())));
        } catch (final IllegalArgumentException e) {
            System.err.println("Cannot read settings " + node.absolutePath() + ": " + e);
        }
        this.startLevel = Math.clamp(node.getInt("level", 0), 0, Game.MAX_LEVEL);
        this.sound = node.getBoolean("sound", true);
    }

    Setup setup() {
        return this.setup;
    }

    void setSetup(final Setup setup) {
        this.setup = setup;
    }

    int startLevel() {
        return this.startLevel;
    }

    void setStartLevel(final int startLevel) {
        this.startLevel = startLevel;
    }

    boolean sound() {
        return this.sound;
    }

    void setSound(final boolean sound) {
        this.sound = sound;
    }

    void save() {
        this.node.putInt("pit.length", this.setup.width());
        this.node.putInt("pit.width", this.setup.height());
        this.node.putInt("pit.depth", this.setup.depth());
        this.node.put("blockset", this.setup.blockSet().name());
        this.node.putInt("level", this.startLevel);
        this.node.putBoolean("sound", this.sound);
        try {
            this.node.flush();
        } catch (final BackingStoreException e) {
            System.err.println("Cannot write settings " + this.node.absolutePath() + ": " + e);
        }
    }
}
