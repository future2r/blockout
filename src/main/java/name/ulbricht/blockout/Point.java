package name.ulbricht.blockout;

/// An integer point or offset in pit coordinates: a cell, a lattice point or a move.
///
/// @param x grows to the left on screen
/// @param y grows upwards on screen
/// @param z grows into the pit
record Point(int x, int y, int z) {

    // One step along each axis
    static final Point X = new Point(1, 0, 0);
    static final Point Y = new Point(0, 1, 0);
    static final Point Z = new Point(0, 0, 1);

    Point plus(final Point o) {
        return plus(o.x, o.y, o.z);
    }

    Point plus(final int dx, final int dy, final int dz) {
        return new Point(this.x + dx, this.y + dy, this.z + dz);
    }

    Point minus(final Point o) {
        return plus(-o.x, -o.y, -o.z);
    }
}
