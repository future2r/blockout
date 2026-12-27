package name.ulbricht.blockout;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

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
        return extent(Point::x);
    }

    int height() {
        return extent(Point::y);
    }

    int depth() {
        return extent(Point::z);
    }

    private int extent(final ToIntFunction<Point> coordinate) {
        return this.cubes.stream().mapToInt(coordinate).max().orElseThrow() + 1;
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

    /// The cells the block occupies when it is turned by `rot` and moved by `offset`.
    List<Point> cellsAt(final Rot rot, final Point offset) {
        return this.cubes.stream().map(c -> rotateCell(rot, c).plus(offset)).toList();
    }

    /// The position of the lattice point `p` when the block is turned by the row major matrix
    /// `r` around its center.
    Position rotateVertex(final double[] r, final Point p) {
        final var c = center();
        final var d = p.minus(c);
        return new Position(
                r[0] * d.x() + r[1] * d.y() + r[2] * d.z() + c.x(),
                r[3] * d.x() + r[4] * d.y() + r[5] * d.z() + c.y(),
                r[6] * d.x() + r[7] * d.y() + r[8] * d.z() + c.z());
    }

    /// A wireframe edge between two lattice points.
    record Edge(Point from, Point to) {
    }

    /// Visible wireframe edges of unit length. The seams between cubes on a flat side stay invisible.
    List<Edge> edges() {
        final var edges = new ArrayList<Edge>();
        for (final var from : latticePoints()) {
            addEdgeIfVisible(edges, from, Point.X, Point.Y, Point.Z);
            addEdgeIfVisible(edges, from, Point.Y, Point.Z, Point.X);
            addEdgeIfVisible(edges, from, Point.Z, Point.X, Point.Y);
        }
        return edges;
    }

    /// All corners of the cells in the box around the block.
    private List<Point> latticePoints() {
        final var points = new ArrayList<Point>();
        for (var x = 0; x <= width(); x++) {
            for (var y = 0; y <= height(); y++) {
                for (var z = 0; z <= depth(); z++) {
                    points.add(new Point(x, y, z));
                }
            }
        }
        return points;
    }

    /// Adds the edge from `from` in the direction `along` if the faces meeting there are not
    /// coplanar; `u` and `v` are the directions across the edge.
    private void addEdgeIfVisible(final List<Edge> edges, final Point from, final Point along, final Point u,
            final Point v) {
        // The four cells around the edge
        final var cell = this.cubes.contains(from);
        final var beforeU = this.cubes.contains(from.minus(u));
        final var beforeV = this.cubes.contains(from.minus(v));
        final var beforeBoth = this.cubes.contains(from.minus(u).minus(v));

        // Without a change in one direction the edge lies outside, inside or on a flat side
        final var sameAlongU = cell == beforeU && beforeV == beforeBoth;
        final var sameAlongV = cell == beforeV && beforeU == beforeBoth;
        if (!sameAlongU && !sameAlongV) {
            edges.add(new Edge(from, from.plus(along)));
        }
    }
}
