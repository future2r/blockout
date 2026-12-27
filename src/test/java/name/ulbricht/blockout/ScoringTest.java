package name.ulbricht.blockout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/// Compares scores with the BlockOut II score table for 5x5x12 FLAT.
class ScoringTest {

    private static final PolyCube SINGLE = PolyCubes.ALL.get(0);
    private static final PolyCube T = PolyCubes.ALL.get(7);

    private static final int NOT_DROPPED = 0;
    private static final int DROPPED_FROM_TOP = 11;

    @Test
    void blockScoreMatchesOriginalTable() {
        assertEquals(1, blockScore(0, SINGLE, NOT_DROPPED));
        assertEquals(9, blockScore(0, SINGLE, DROPPED_FROM_TOP));
        assertEquals(14, blockScore(10, SINGLE, NOT_DROPPED));
        assertEquals(151, blockScore(10, SINGLE, DROPPED_FROM_TOP));
        assertEquals(2, blockScore(0, T, NOT_DROPPED));
        assertEquals(26, blockScore(0, T, DROPPED_FROM_TOP));
        assertEquals(445, blockScore(10, T, DROPPED_FROM_TOP));
    }

    private static int blockScore(final int level, final PolyCube piece, final int dropPos) {
        return Scoring.score(Setup.FLAT_FUN, level, piece, new Scoring.Landing(dropPos, 0, false));
    }

    @Test
    void layerScoreMatchesOriginalTable() {
        assertEquals(63, layerScore(0, 1), 1);
        assertEquals(232, layerScore(0, 2), 1);
        assertEquals(508, layerScore(0, 3), 1);
        assertEquals(736, layerScore(10, 1), 1);
    }

    /// The part of the score that the completed layers add to the score of the block.
    private static int layerScore(final int level, final int layers) {
        final var landing = new Scoring.Landing(NOT_DROPPED, layers, false);
        return Scoring.score(Setup.FLAT_FUN, level, SINGLE, landing) - blockScore(level, SINGLE, NOT_DROPPED);
    }
}
