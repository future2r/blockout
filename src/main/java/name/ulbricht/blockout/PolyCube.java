package name.ulbricht.blockout;

import java.util.ArrayList;
import java.util.List;

/// A block made of unit cubes, in local coordinates (x grows to the left on screen, y grows
/// upwards, z grows into the pit).
///
/// The block turns around its rotation center, a lattice point chosen like in the original
/// game. [#rotateCell] and [#rotateVertex] apply the same turn to cells (for collisions) and
/// to lattice points (for drawing).
///
/// @param cubes     the cube cells
/// @param highScore score when dropped from the top
/// @param lowScore  score when not dropped
/// @param flat      part of the FLAT block set
/// @param basic     part of the BASIC block set
record PolyCube(List<Point> cubes, int highScore, int lowScore, boolean flat, boolean basic) {

    PolyCube {
        cubes = List.copyOf(cubes);
    }

    int size() {
        return this.cubes.size();
    }

    int width() {
        return extent(0);
    }

    int height() {
        return extent(1);
    }

    int depth() {
        return extent(2);
    }

    int maxDim() {
        return Math.max(width(), Math.max(height(), depth()));
    }

    /// Rotation center: a lattice point, emulating the original game.
    Point center() {
        return new Point(width() - 1, 1, depth() - 1);
    }

    /// The cell that `cell` moves to when the block is turned by `rot` around its center.
    Point rotateCell(final Rot rot, final Point cell) {
        // Cell middles relative to the center, doubled to stay integer
        final var c = center();
        final var r = rot.apply(new Point(2 * (cell.x() - c.x()) + 1, 2 * (cell.y() - c.y()) + 1,
                2 * (cell.z() - c.z()) + 1));
        return c.plus((r.x() - 1) / 2, (r.y() - 1) / 2, (r.z() - 1) / 2);
    }

    /// The position of the lattice point `p` when the block is turned by the row major matrix
    /// `r` around its center.
    double[] rotateVertex(final double[] r, final Point p) {
        final var c = center();
        final double dx = p.x() - c.x();
        final double dy = p.y() - c.y();
        final double dz = p.z() - c.z();
        return new double[] {
            r[0] * dx + r[1] * dy + r[2] * dz + c.x(),
            r[3] * dx + r[4] * dy + r[5] * dz + c.y(),
            r[6] * dx + r[7] * dy + r[8] * dz + c.z()
        };
    }

    private int extent(final int axis) {
        var max = 0;
        for (final var c : this.cubes) {
            max = Math.max(max, c.get(axis));
        }
        return max + 1;
    }

    /// A wireframe edge between two lattice points.
    record Edge(Point from, Point to) {
    }

    /// Visible wireframe edges. An edge is drawn when the faces meeting there are not
    /// coplanar, so the seams between cubes on a flat side stay invisible.
    List<Edge> edges() {
        final var edges = new ArrayList<Edge>();
        final int[] dim = {width(), height(), depth()};
        for (var axis = 0; axis < 3; axis++) {
            final var u = (axis + 1) % 3;
            final var v = (axis + 2) % 3;
            for (var a = 0; a < dim[axis]; a++) {
                for (var i = 0; i <= dim[u]; i++) {
                    for (var j = 0; j <= dim[v]; j++) {
                        // The four cells around the edge
                        final var c00 = has(axis, a, u, i - 1, v, j - 1);
                        final var c10 = has(axis, a, u, i, v, j - 1);
                        final var c01 = has(axis, a, u, i - 1, v, j);
                        final var c11 = has(axis, a, u, i, v, j);
                        final var n = (c00 ? 1 : 0) + (c10 ? 1 : 0) + (c01 ? 1 : 0) + (c11 ? 1 : 0);
                        if (n == 1 || n == 3 || (n == 2 && c00 == c11)) {
                            edges.add(new Edge(point(axis, a, u, i, v, j), point(axis, a + 1, u, i, v, j)));
                        }
                    }
                }
            }
        }
        return edges;
    }

    private boolean has(final int axis, final int a, final int u, final int i, final int v, final int j) {
        return this.cubes.contains(point(axis, a, u, i, v, j));
    }

    private static Point point(final int axis, final int a, final int u, final int i, final int v, final int j) {
        final var c = new int[3];
        c[axis] = a;
        c[u] = i;
        c[v] = j;
        return Point.of(c);
    }
}
