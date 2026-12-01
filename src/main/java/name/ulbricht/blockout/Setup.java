package name.ulbricht.blockout;

/// Pit dimensions and block set.
///
/// The original game calls the horizontal extent "length" and the vertical one "width"; the
/// menu and the settings keep those terms. In the code `width`, `height` and `depth` are
/// the extents along x, y and z, as in [Pit] and [PolyCube].
///
/// @param width    horizontal extent on screen (the original's "Pit Length")
/// @param height   vertical extent on screen (the original's "Pit Width")
/// @param depth    number of layers
/// @param blockSet the blocks that may appear
record Setup(int width, int height, int depth, BlockSet blockSet) {

    static final int MIN_SIDE = 3;
    static final int MAX_SIDE = 7;
    static final int MIN_DEPTH = 6;
    static final int MAX_DEPTH = 18;

    static final Setup FLAT_FUN = new Setup(5, 5, 12, BlockSet.FLAT);
    static final Setup MANIA_3D = new Setup(3, 3, 10, BlockSet.BASIC);
    static final Setup OUT_OF_CONTROL = new Setup(5, 5, 10, BlockSet.EXTENDED);

    Setup {
        width = Math.clamp(width, MIN_SIDE, MAX_SIDE);
        height = Math.clamp(height, MIN_SIDE, MAX_SIDE);
        depth = Math.clamp(depth, MIN_DEPTH, MAX_DEPTH);
    }

    /// Unique id of this setup, used as key for the hall of fame.
    int id() {
        return this.blockSet.ordinal() * 325 + (this.depth - MIN_DEPTH) * 25
                + (this.width - MIN_SIDE) * 5 + (this.height - MIN_SIDE);
    }

    String name() {
        if (equals(FLAT_FUN)) {
            return "Flat Fun";
        }
        if (equals(MANIA_3D)) {
            return "3D Mania";
        }
        if (equals(OUT_OF_CONTROL)) {
            return "Out of Control";
        }
        return "Custom Setup";
    }

    /// Dimensions and block set, e.g. `5x5x12 FLAT`.
    String description() {
        return this.width + "x" + this.height + "x" + this.depth + " " + this.blockSet;
    }

    String dimensions() {
        return this.width + "x" + this.height + "x" + this.depth;
    }

    Setup withWidth(final int w) {
        return new Setup(w, this.height, this.depth, this.blockSet);
    }

    Setup withHeight(final int h) {
        return new Setup(this.width, h, this.depth, this.blockSet);
    }

    Setup withDepth(final int d) {
        return new Setup(this.width, this.height, d, this.blockSet);
    }

    Setup withBlockSet(final BlockSet b) {
        return new Setup(this.width, this.height, this.depth, b);
    }
}
