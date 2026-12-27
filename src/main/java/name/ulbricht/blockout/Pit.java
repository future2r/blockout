package name.ulbricht.blockout;

import java.util.Arrays;

/// The pit contents. Coordinates follow the original game: x grows to the left on screen,
/// y grows upwards and z grows from the top layer (0) down to the floor (`depth - 1`).
///
/// The cells are stored layer by layer, so every layer is one contiguous slice.
final class Pit {

    private final int width;
    private final int height;
    private final int depth;
    private final int layerSize;
    private final boolean[] cells;

    Pit(final int width, final int height, final int depth) {
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.layerSize = width * height;
        this.cells = new boolean[this.layerSize * depth];
    }

    int width() {
        return this.width;
    }

    int height() {
        return this.height;
    }

    int depth() {
        return this.depth;
    }

    boolean inside(final Point p) {
        return p.x() >= 0 && p.x() < this.width && p.y() >= 0 && p.y() < this.height
                && p.z() >= 0 && p.z() < this.depth;
    }

    /// True for occupied cells and for everything outside the pit.
    boolean blocked(final Point p) {
        return !inside(p) || this.cells[index(p)];
    }

    /// True only for occupied cells inside the pit.
    boolean filled(final Point p) {
        return inside(p) && this.cells[index(p)];
    }

    boolean filled(final int x, final int y, final int z) {
        return filled(new Point(x, y, z));
    }

    void set(final Point p, final boolean value) {
        if (inside(p)) {
            this.cells[index(p)] = value;
        }
    }

    boolean layerEmpty(final int z) {
        return count(z) == 0;
    }

    private boolean layerFull(final int z) {
        return count(z) == this.layerSize;
    }

    boolean isEmpty() {
        return count(0, this.cells.length) == 0;
    }

    /// Removes all full layers, lets the layers above fall down and returns their count.
    int removeFullLayers() {
        var removed = 0;
        var z = this.depth - 1;
        while (z >= 0) {
            if (layerFull(z)) {
                // Shift layers 0 .. z-1 down by one and clear the top layer
                System.arraycopy(this.cells, 0, this.cells, this.layerSize, z * this.layerSize);
                Arrays.fill(this.cells, 0, this.layerSize, false);
                removed++;
            } else {
                z--;
            }
        }
        return removed;
    }

    /// Offset that would bring a cell back inside the pit, per axis.
    Point outOfBounds(final Point p) {
        return new Point(back(p.x(), this.width), back(p.y(), this.height), back(p.z(), this.depth));
    }

    private static int back(final int v, final int size) {
        if (v < 0) {
            return -v;
        }
        return v >= size ? size - 1 - v : 0;
    }

    private int count(final int z) {
        return count(z * this.layerSize, (z + 1) * this.layerSize);
    }

    private int count(final int from, final int to) {
        var n = 0;
        for (var i = from; i < to; i++) {
            if (this.cells[i]) {
                n++;
            }
        }
        return n;
    }

    private int index(final Point p) {
        return p.x() + p.y() * this.width + p.z() * this.layerSize;
    }
}
