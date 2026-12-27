package name.ulbricht.blockout;

/// The score of a block, calculated with factors measured from the original game.
final class Scoring {

    // Factors per level (index 0 to Game.MAX_LEVEL)
    private static final double[] PIECE_LEVEL_FACTOR = {
        0.066990, 0.139195, 0.219800, 0.308444, 0.403897, 0.507822,
        0.619062, 0.738630, 0.865802, 1.000000, 1.133333
    };
    private static final double[] LAYER_LEVEL_FACTOR = {
        0.096478, 0.163873, 0.242913, 0.328261, 0.422329, 0.518394,
        0.630405, 0.747501, 0.867087, 1.000000, 1.131653
    };
    // Factor per pit depth; the lowest depth is Setup.MIN_DEPTH
    private static final double[] DEPTH_FACTOR = {
        0, 0, 0, 0, 0, 0,
        1.557692, 1.367521, 1.217949, 1.100427, 1.000000, 0.918803, 0.852564,
        0.788996, 0.737714, 0.691774, 0.651709, 0.614850, 0.583868
    };
    // Factor per number of layers completed at once
    private static final double[] LAYER_COUNT_FACTOR = {
        0, 1.000000, 3.703372, 8.104827, 14.188325, 22.144941
    };
    /// An emptied pit counts like this number of further layers.
    private static final int EMPTY_PIT_LAYERS = 2;

    /// How a block ended up in the pit.
    ///
    /// @param dropPos  `depth - 1` minus the gravity steps taken until the block locks, so the
    ///                 earlier the drop, the higher; 0 for a block that was not dropped
    /// @param layers   number of layers the block completed
    /// @param pitEmpty whether the pit is empty afterwards
    record Landing(int dropPos, int layers, boolean pitEmpty) {
    }

    private Scoring() {
    }

    /// Score for one block.
    static int score(final Setup setup, final int level, final PolyCube piece, final Landing landing) {
        final var dropHeight = (double) landing.dropPos() / (setup.depth() - 1);
        final var pieceScore = (piece.lowScore() + (piece.highScore() - piece.lowScore()) * dropHeight)
                * PIECE_LEVEL_FACTOR[level];

        final var layerBase = setup.blockSet().lineBase() * LAYER_LEVEL_FACTOR[level];
        final var countedLayers = Math.min(landing.layers(), LAYER_COUNT_FACTOR.length - 1);
        final var layerScore = layerBase * LAYER_COUNT_FACTOR[countedLayers];
        final var emptyPitScore = landing.pitEmpty() ? layerBase * LAYER_COUNT_FACTOR[EMPTY_PIT_LAYERS] : 0;

        final var total = (layerScore + pieceScore + emptyPitScore) * DEPTH_FACTOR[setup.depth()];
        return Math.max(1, (int) Math.floor(total + 0.5));
    }
}
