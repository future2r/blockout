package name.ulbricht.blockout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.prefs.Preferences;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PersistenceTest {

    private static final Setup CUSTOM = new Setup(4, 6, 15, BlockSet.EXTENDED);

    private Preferences root;

    @BeforeEach
    void resetPreferences() {
        InMemoryPreferencesFactory.reset();
        this.root = Preferences.userRoot().node("name/ulbricht/blockout");
    }

    @Test
    void testsUseInMemoryPreferences() {
        assertInstanceOf(InMemoryPreferences.class, Preferences.userRoot());
    }

    @Test
    void settingsHaveDefaultsWhenNothingIsStored() {
        final var settings = new Settings(this.root.node("settings"));
        assertEquals(Setup.FLAT_FUN, settings.setup());
        assertEquals(0, settings.startLevel());
        assertTrue(settings.sound());
    }

    @Test
    void settingsRoundTrip() {
        final var settings = new Settings(this.root.node("settings"));
        settings.setSetup(CUSTOM);
        settings.setStartLevel(7);
        settings.setSound(false);
        settings.save();

        final var loaded = new Settings(this.root.node("settings"));
        assertEquals(CUSTOM, loaded.setup());
        assertEquals(7, loaded.startLevel());
        assertFalse(loaded.sound());
    }

    @Test
    void hallOfFameRoundTrip() {
        final var hallOfFame = new HallOfFame(this.root.node("halloffame"));
        assertEquals(0, hallOfFame.insert(CUSTOM, 500));
        hallOfFame.rename(CUSTOM, 0, "Frank");
        assertEquals(0, hallOfFame.insert(CUSTOM, 800));
        hallOfFame.rename(CUSTOM, 0, "  ");
        assertEquals(0, hallOfFame.insert(Setup.FLAT_FUN, 100));
        hallOfFame.rename(Setup.FLAT_FUN, 0, "A;b");

        final var loaded = new HallOfFame(this.root.node("halloffame"));
        assertEquals(List.of("Anonymous", "Frank"),
                loaded.entries(CUSTOM).stream().map(HallOfFame.Entry::name).toList());
        assertEquals(hallOfFame.entries(CUSTOM), loaded.entries(CUSTOM));
        assertEquals(800, loaded.highScore(CUSTOM));
        assertEquals("A;b", loaded.entries(Setup.FLAT_FUN).getFirst().name());
        assertEquals(List.of(), loaded.entries(Setup.MANIA_3D));
    }

    @Test
    void hallOfFameKeepsTheTenBest() {
        final var hallOfFame = new HallOfFame(this.root.node("halloffame"));
        for (var score = 1; score <= HallOfFame.SIZE + 2; score++) {
            final var rank = hallOfFame.insert(Setup.MANIA_3D, score * 10L);
            hallOfFame.rename(Setup.MANIA_3D, rank, "P" + score);
        }
        final var loaded = new HallOfFame(this.root.node("halloffame"));
        final var entries = loaded.entries(Setup.MANIA_3D);
        assertEquals(HallOfFame.SIZE, entries.size());
        assertEquals((HallOfFame.SIZE + 2) * 10L, entries.getFirst().score());
        assertEquals(30, entries.getLast().score());
        assertEquals(-1, loaded.rank(Setup.MANIA_3D, 20));
    }
}
