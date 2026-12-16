package name.ulbricht.blockout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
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
    void damagedSettingsFallBackToValidValues() {
        final var node = this.root.node("settings");
        node.put("blockset", "ROUND");
        node.putInt("level", 99);
        node.put("sound", "perhaps");
        final var settings = new Settings(node);
        assertEquals(Setup.FLAT_FUN, settings.setup());
        assertEquals(Game.MAX_LEVEL, settings.startLevel());
        assertTrue(settings.sound());
    }

    @Test
    void pitSizesOutOfRangeAreLimited() {
        final var node = this.root.node("settings");
        node.putInt("pit.length", 1);
        node.putInt("pit.width", 100);
        node.putInt("pit.depth", 100);
        assertEquals(new Setup(3, 7, 18, BlockSet.FLAT), new Settings(node).setup());
    }

    @Test
    void setupIdsAreUniqueAndNeverChange() {
        // The ids are the keys of the stored hall of fame
        final var ids = new HashSet<Integer>();
        for (final var blockSet : BlockSet.values()) {
            for (var depth = Setup.MIN_DEPTH; depth <= Setup.MAX_DEPTH; depth++) {
                for (var width = Setup.MIN_SIDE; width <= Setup.MAX_SIDE; width++) {
                    for (var height = Setup.MIN_SIDE; height <= Setup.MAX_SIDE; height++) {
                        assertTrue(ids.add(new Setup(width, height, depth, blockSet).id()));
                    }
                }
            }
        }
        assertEquals(162, Setup.FLAT_FUN.id());
        assertEquals(425, Setup.MANIA_3D.id());
        assertEquals(762, Setup.OUT_OF_CONTROL.id());
        assertEquals(883, CUSTOM.id());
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

    @Test
    void equalScoreRanksBehindTheEarlierOne() {
        final var hallOfFame = new HallOfFame(this.root.node("halloffame"));
        assertEquals(-1, hallOfFame.insert(CUSTOM, 0));
        assertEquals(0, hallOfFame.insert(CUSTOM, 100));
        assertEquals(1, hallOfFame.insert(CUSTOM, 100));
    }

    @Test
    void damagedHallOfFameDataDoesNotAffectTheRest() {
        final var node = this.root.node("halloffame");
        node.put("garbage", "100;01.01.26;A");
        for (final var setup : List.of(Setup.FLAT_FUN, Setup.MANIA_3D, Setup.OUT_OF_CONTROL)) {
            node.put(Integer.toString(setup.id()), """
                    300;01.01.26;A
                    many;01.01.26;B
                    no fields
                    0;01.01.26;D
                    -5;01.01.26;E
                    200;01.01.26;C""");
        }
        final var loaded = new HallOfFame(node);
        for (final var setup : List.of(Setup.FLAT_FUN, Setup.MANIA_3D, Setup.OUT_OF_CONTROL)) {
            assertEquals(List.of("A", "C"), loaded.entries(setup).stream().map(HallOfFame.Entry::name).toList());
        }
    }

    @Test
    void storedNamesThatAreTooLongAreCut() {
        final var node = this.root.node("halloffame");
        node.put(Integer.toString(CUSTOM.id()), "100;01.01.26;Johann Sebastian");
        assertEquals("Johann Seb", new HallOfFame(node).entries(CUSTOM).getFirst().name());
    }

    @Test
    void storedHallOfFameWithTooManyEntriesIsCut() {
        final var node = this.root.node("halloffame");
        node.put(Integer.toString(CUSTOM.id()), "100;01.01.26;A\n".repeat(HallOfFame.SIZE + 2));
        final var loaded = new HallOfFame(node);
        assertEquals(HallOfFame.SIZE, loaded.entries(CUSTOM).size());
        assertEquals(-1, loaded.insert(CUSTOM, 50));
    }
}
