package name.ulbricht.blockout;

import java.util.ArrayList;
import java.util.Comparator;

import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/// Draws the pit and the blocks in it, seen from a camera that looks straight down into the pit.
final class PitPainter {

    // Place on the screen
    static final double LEFT = 48;
    static final double TOP = 2;
    static final double SIZE = 476;

    // Camera with a 60 degree field of view. In its coordinates it sits at (0, 0, 0), and the longer
    // side of the pit has the length 1.
    private static final double TAN_HALF_FOV = Math.tan(Math.toRadians(30));
    private static final double PIT_TOP_Z = 0.87;
    private static final double NEAR_Z = 0.05;

    private static final int SPARK_RAYS = 8;

    private final GraphicsContext gc;
    private final Pit pit;
    private final double cubeSide;
    // The pit corner (0, 0, 0) in camera coordinates
    private final double originX;
    private final double originY;

    PitPainter(final GraphicsContext gc, final Pit pit) {
        this.gc = gc;
        this.pit = pit;
        final var longerSide = Math.max(pit.width(), pit.height());
        this.cubeSide = 1.0 / longerSide;
        this.originX = -0.5 + (longerSide - pit.width()) * this.cubeSide / 2;
        this.originY = -0.5 + (longerSide - pit.height()) * this.cubeSide / 2;
    }

    // ------------------------------------------------------------- projection

    private Position toCamera(final Position p) {
        return new Position(this.originX + p.x() * this.cubeSide, this.originY + p.y() * this.cubeSide,
                PIT_TOP_Z + p.z() * this.cubeSide);
    }

    /// Projects a pit position (in cell units) to the screen. Returns `null` for positions too
    /// close to the camera.
    private Point2D project(final Position p) {
        final var c = toCamera(p);
        if (c.z() < NEAR_Z) {
            return null;
        }
        final var half = SIZE / 2;
        final var scale = half / (c.z() * TAN_HALF_FOV);
        return new Point2D(LEFT + half - c.x() * scale, TOP + half - c.y() * scale);
    }

    private static Position middleOf(final Point cell) {
        return new Position(cell.x() + 0.5, cell.y() + 0.5, cell.z() + 0.5);
    }

    private void line(final Position from, final Position to) {
        final var a = project(from);
        final var b = project(to);
        if (a != null && b != null) {
            this.gc.strokeLine(a.getX(), a.getY(), b.getX(), b.getY());
        }
    }

    private void line(final int x1, final int y1, final int z1, final int x2, final int y2, final int z2) {
        line(new Position(x1, y1, z1), new Position(x2, y2, z2));
    }

    // ---------------------------------------------------------------- the pit

    void drawGrid() {
        final var w = this.pit.width();
        final var h = this.pit.height();
        final var d = this.pit.depth();
        this.gc.setStroke(Ega.GREEN);
        this.gc.setLineWidth(1);
        // Floor
        for (var x = 0; x <= w; x++) {
            line(x, 0, d, x, h, d);
        }
        for (var y = 0; y <= h; y++) {
            line(0, y, d, w, y, d);
        }
        // Walls: lines running down to the floor ...
        for (var x = 0; x <= w; x++) {
            line(x, 0, 0, x, 0, d);
            line(x, h, 0, x, h, d);
        }
        for (var y = 0; y <= h; y++) {
            line(0, y, 0, 0, y, d);
            line(w, y, 0, w, y, d);
        }
        // ... and one ring per layer
        for (var z = 0; z < d; z++) {
            line(0, 0, z, w, 0, z);
            line(w, 0, z, w, h, z);
            line(w, h, z, 0, h, z);
            line(0, h, z, 0, 0, z);
        }
    }

    void drawLandedCubes() {
        final var cells = new ArrayList<Point>();
        for (var z = 0; z < this.pit.depth(); z++) {
            for (var y = 0; y < this.pit.height(); y++) {
                for (var x = 0; x < this.pit.width(); x++) {
                    if (this.pit.filled(x, y, z)) {
                        cells.add(new Point(x, y, z));
                    }
                }
            }
        }
        // Painter's algorithm: farthest cubes first
        cells.sort(Comparator.comparingDouble(this::squaredDistance).reversed());
        this.gc.setLineWidth(1);
        cells.forEach(this::drawCube);
    }

    /// Squared distance of the cell from the camera.
    private double squaredDistance(final Point cell) {
        final var c = toCamera(middleOf(cell));
        return c.x() * c.x() + c.y() * c.y() + c.z() * c.z();
    }

    /// Draws the faces of a landed cube that are turned towards the camera and not covered by a
    /// neighbor.
    private void drawCube(final Point cell) {
        final var color = Ega.layer(cell.z(), this.pit.depth());
        final var corner = toCamera(Position.of(cell));
        // The camera sits at x = y = 0
        if (corner.x() + this.cubeSide < 0 && !this.pit.filled(cell.plus(Point.X))) {
            face(color, cell.plus(Point.X), Point.Y, Point.Z);
        }
        if (corner.x() > 0 && !this.pit.filled(cell.minus(Point.X))) {
            face(color, cell, Point.Y, Point.Z);
        }
        if (corner.y() + this.cubeSide < 0 && !this.pit.filled(cell.plus(Point.Y))) {
            face(color, cell.plus(Point.Y), Point.X, Point.Z);
        }
        if (corner.y() > 0 && !this.pit.filled(cell.minus(Point.Y))) {
            face(color, cell, Point.X, Point.Z);
        }
        if (!this.pit.filled(cell.minus(Point.Z))) {
            face(color, cell, Point.X, Point.Y);
        }
    }

    /// Draws the unit square that starts at `corner` and extends in the directions `u` and `v`.
    private void face(final Color color, final Point corner, final Point u, final Point v) {
        final Point[] corners = {corner, corner.plus(u), corner.plus(u).plus(v), corner.plus(v)};
        final var xs = new double[corners.length];
        final var ys = new double[corners.length];
        for (var i = 0; i < corners.length; i++) {
            final var onScreen = project(Position.of(corners[i]));
            xs[i] = onScreen.getX();
            ys[i] = onScreen.getY();
        }
        this.gc.setFill(color);
        this.gc.fillPolygon(xs, ys, corners.length);
        this.gc.setStroke(Ega.BLACK);
        this.gc.strokePolygon(xs, ys, corners.length);
    }

    // ------------------------------------------------------ the falling block

    /// Draws the current block as a wireframe.
    void drawPiece(final Game game) {
        final var piece = game.piece();
        final var rotation = game.pieceRotation();
        final var position = game.piecePosition();
        this.gc.setStroke(Ega.WHITE);
        this.gc.setLineWidth(1.4);
        for (final var edge : piece.edges()) {
            line(piece.rotateVertex(rotation, edge.from()).plus(position),
                    piece.rotateVertex(rotation, edge.to()).plus(position));
        }
    }

    /// Draws a rotating star with alternating long and short rays that grows and shrinks again.
    void drawSpark(final Game game) {
        final var cell = game.sparkCell();
        if (cell == null) {
            return;
        }
        final var progress = game.sparkProgress();
        // The cell may lie above the pit
        final var center = project(middleOf(new Point(cell.x(), cell.y(), Math.max(0, cell.z()))));
        if (center == null) {
            return;
        }
        // Smaller towards the floor
        final var size = 32 * ((1.0 - (double) cell.z() / this.pit.depth()) * 0.33 + 0.66);
        final var radius = size * Math.sin(Math.min(1, progress) * Math.PI);
        this.gc.setLineWidth(2);
        for (var i = 0; i < SPARK_RAYS; i++) {
            final var longRay = i % 2 == 0;
            final var length = longRay ? radius : radius * 0.55;
            final var angle = i * 2 * Math.PI / SPARK_RAYS + progress * Math.PI;
            this.gc.setStroke(longRay ? Ega.YELLOW : Ega.WHITE);
            this.gc.strokeLine(center.getX(), center.getY(),
                    center.getX() + Math.cos(angle) * length, center.getY() + Math.sin(angle) * length);
        }
    }
}
