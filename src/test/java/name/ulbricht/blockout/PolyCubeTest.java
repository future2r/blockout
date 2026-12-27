package name.ulbricht.blockout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/// The shapes of the blocks and their rotations.
class PolyCubeTest {

    private static final List<Rot> QUARTER_TURNS = List.of(Rot.OX, Rot.OY, Rot.OZ, Rot.NOX, Rot.NOY, Rot.NOZ);

    /// All rotations reachable with quarter turns.
    private static Set<Rot> orientations() {
        final var seen = new HashSet<Rot>();
        final var todo = new ArrayList<Rot>(List.of(Rot.IDENTITY));
        while (!todo.isEmpty()) {
            final var r = todo.removeLast();
            if (seen.add(r)) {
                QUARTER_TURNS.forEach(t -> todo.add(t.times(r)));
            }
        }
        return seen;
    }

    @Test
    void everyTurnKeepsTheShapeOfEveryBlock() {
        final var all = orientations();
        assertEquals(24, all.size());
        for (final var piece : PolyCubes.ALL) {
            final var distances = distances(piece.cubes());
            for (final var r : all) {
                final var turned = piece.cubes().stream().map(c -> piece.rotateCell(r, c)).toList();
                assertEquals(distances, distances(turned), "piece " + PolyCubes.ALL.indexOf(piece) + " " + r);
            }
        }
    }

    /// The squared distances between all cells, pair by pair in the order of the list.
    private static List<Integer> distances(final List<Point> cells) {
        final var result = new ArrayList<Integer>();
        for (final var a : cells) {
            for (final var b : cells) {
                final var d = a.minus(b);
                result.add(d.x() * d.x() + d.y() * d.y() + d.z() * d.z());
            }
        }
        return result;
    }

    @Test
    void turnAnimationEndsOnTheQuarterTurn() {
        for (final var t : QUARTER_TURNS) {
            assertArrayEquals(t.toDouble(), t.partial(Math.PI / 2), 1e-12, t.toString());
            assertArrayEquals(Rot.IDENTITY.toDouble(), t.partial(0), 1e-12, t.toString());
        }
    }

    @Test
    void drawnBlockCoversTheCellsItOccupies() {
        final var orientations = orientations();
        for (final var piece : PolyCubes.ALL) {
            for (final var rot : orientations) {
                // The cells used for collisions, and the ends of the edges drawn
                final var cells = piece.cellsAt(rot, new Point(0, 0, 0));
                final var vertices = piece.edges().stream()
                        .flatMap(e -> Stream.of(e.from(), e.to()))
                        .map(p -> piece.rotateVertex(rot.toDouble(), p))
                        .toList();

                final var what = "piece " + PolyCubes.ALL.indexOf(piece) + " " + rot;
                assertSameExtent(cells, Point::x, vertices, Position::x, what + " axis x");
                assertSameExtent(cells, Point::y, vertices, Position::y, what + " axis y");
                assertSameExtent(cells, Point::z, vertices, Position::z, what + " axis z");
            }
        }
    }

    /// Checks that the vertices enclose exactly the cells along one axis.
    private static void assertSameExtent(final List<Point> cells, final ToIntFunction<Point> cellCoordinate,
            final List<Position> vertices, final ToDoubleFunction<Position> vertexCoordinate, final String what) {
        final var cellRange = cells.stream().mapToInt(cellCoordinate).summaryStatistics();
        final var vertexRange = vertices.stream().mapToDouble(vertexCoordinate).summaryStatistics();
        assertEquals(cellRange.getMin(), vertexRange.getMin(), 1e-9, what);
        assertEquals(cellRange.getMax() + 1, vertexRange.getMax(), 1e-9, what);
    }

    @Test
    void edgesOfFlatSquareFormOnlyTheOutline() {
        final var square = PolyCubes.ALL.get(6);
        // 2x2x1 box: 4 vertical edges + 2 rings of 8 unit edges
        assertEquals(4 + 16, square.edges().size());
    }

    @Test
    void blockSetsHaveTheOriginalSizes() {
        assertEquals(8, PolyCubes.ALL.stream().filter(BlockSet.FLAT::contains).count());
        assertEquals(7, PolyCubes.ALL.stream().filter(BlockSet.BASIC::contains).count());
        assertEquals(41, PolyCubes.ALL.size());
    }
}
