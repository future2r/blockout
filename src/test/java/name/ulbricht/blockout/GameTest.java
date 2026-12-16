package name.ulbricht.blockout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

import org.junit.jupiter.api.Test;

class GameTest {

    private static final PolyCube SINGLE = PolyCubes.ALL.get(0);
    private static final PolyCube BAR = PolyCubes.ALL.get(2);
    private static final PolyCube T = PolyCubes.ALL.get(7);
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
    void blockScoreMatchesOriginalTable() {
        // Values from the BlockOut II score table for 5x5x12 FLAT (not dropped / dropped from top)
        assertEquals(1, Game.score(Setup.FLAT_FUN, 0, SINGLE, 0, 0, false));
        assertEquals(9, Game.score(Setup.FLAT_FUN, 0, SINGLE, 11, 0, false));
        assertEquals(14, Game.score(Setup.FLAT_FUN, 10, SINGLE, 0, 0, false));
        assertEquals(151, Game.score(Setup.FLAT_FUN, 10, SINGLE, 11, 0, false));
        assertEquals(2, Game.score(Setup.FLAT_FUN, 0, T, 0, 0, false));
        assertEquals(26, Game.score(Setup.FLAT_FUN, 0, T, 11, 0, false));
        assertEquals(445, Game.score(Setup.FLAT_FUN, 10, T, 11, 0, false));
    }

    @Test
    void layerScoreMatchesOriginalTable() {
        // Line score part only: subtract the block score
        final var block = Game.score(Setup.FLAT_FUN, 0, SINGLE, 0, 0, false);
        assertEquals(63, Game.score(Setup.FLAT_FUN, 0, SINGLE, 0, 1, false) - block, 1);
        assertEquals(232, Game.score(Setup.FLAT_FUN, 0, SINGLE, 0, 2, false) - block, 1);
        assertEquals(508, Game.score(Setup.FLAT_FUN, 0, SINGLE, 0, 3, false) - block, 1);
        final var block10 = Game.score(Setup.FLAT_FUN, 10, SINGLE, 0, 0, false);
        assertEquals(736, Game.score(Setup.FLAT_FUN, 10, SINGLE, 0, 1, false) - block10, 1);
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
                final var d = a.plus(-b.x(), -b.y(), -b.z());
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
        // The wireframe must enclose exactly the cells used for collisions, in every orientation
        final var all = orientations();
        for (final var piece : PolyCubes.ALL) {
            final var game = gameWith(piece);
            for (final var rot : all) {
                final double[] lo = {1e9, 1e9, 1e9};
                final double[] hi = {-1e9, -1e9, -1e9};
                for (final var e : piece.edges()) {
                    for (final var p : List.of(e.from(), e.to())) {
                        final var v = piece.rotateVertex(rot.toDouble(), p);
                        for (var i = 0; i < 3; i++) {
                            lo[i] = Math.min(lo[i], v[i]);
                            hi[i] = Math.max(hi[i], v[i]);
                        }
                    }
                }
                final var cells = game.cubes(rot, new Point(0, 0, 0));
                for (var i = 0; i < 3; i++) {
                    final var axis = i;
                    final var what = "piece " + PolyCubes.ALL.indexOf(piece) + " " + rot + " axis " + axis;
                    assertEquals(cells.stream().mapToInt(c -> c.get(axis)).min().orElseThrow(), lo[i], 1e-9, what);
                    assertEquals(cells.stream().mapToInt(c -> c.get(axis) + 1).max().orElseThrow(), hi[i], 1e-9, what);
                }
            }
        }
    }

    /// A game at level 0 in the pit `OUT_OF_CONTROL` in which every block is `piece`.
    private static Game gameWith(final PolyCube piece) {
        return gameWith(piece, 0, _ -> { });
    }

    private static Game gameWith(final PolyCube piece, final int level, final Consumer<Game.Sound> sounds) {
        // All 41 blocks fit into this pit, so the index in the list of all blocks selects the block
        final var game = new Game(Setup.OUT_OF_CONTROL, level, always(PolyCubes.ALL.indexOf(piece)), sounds, 0);
        assertEquals(piece, game.piece());
        game.update(0.01);
        return game;
    }

    /// A generator that always chooses the same index.
    private static RandomGenerator always(final int index) {
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new UnsupportedOperationException();
            }

            @Override
            public int nextInt(final int bound) {
                return index;
            }
        };
    }

    /// Presses a key and runs the game in steps of 10 ms.
    private static void play(final Game game, final Game.Action action, final double from, final double to) {
        game.press(action);
        run(game, from, to);
    }

    private static void run(final Game game, final double from, final double to) {
        for (var t = from; t < to; t += 0.01) {
            game.update(t);
        }
    }

    /// Fills every cell of the pit that the current block does not occupy, from layer `top` down.
    private static void fillAround(final Game game, final int top) {
        final var setup = game.setup();
        for (var z = top; z < setup.depth(); z++) {
            for (var y = 0; y < setup.height(); y++) {
                for (var x = 0; x < setup.width(); x++) {
                    final var cell = new Point(x, y, z);
                    if (!game.pieceCells().contains(cell)) {
                        game.pit().set(cell, true);
                    }
                }
            }
        }
    }

    @Test
    void moveIntoTheWallIsIgnored() {
        final var game = gameWith(SINGLE);
        play(game, Game.Action.LEFT, 0.02, 0.2);
        play(game, Game.Action.DOWN, 0.2, 0.4);
        assertEquals(List.of(new Point(4, 0, 0)), game.pieceCells());
        play(game, Game.Action.RIGHT, 0.4, 0.6);
        assertEquals(List.of(new Point(3, 0, 0)), game.pieceCells());
    }

    @Test
    void blockedDiagonalMoveSlidesAlongTheWall() {
        final var game = gameWith(SINGLE);
        play(game, Game.Action.UP_LEFT, 0.02, 0.2);
        assertEquals(List.of(new Point(4, 1, 0)), game.pieceCells());
        play(game, Game.Action.DOWN_RIGHT, 0.2, 0.4);
        assertEquals(List.of(new Point(3, 0, 0)), game.pieceCells());
        play(game, Game.Action.DOWN_RIGHT, 0.4, 0.6);
        assertEquals(List.of(new Point(2, 0, 0)), game.pieceCells());
    }

    @Test
    void turnAtTheWallMovesTheBlockBackIntoThePit() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(BAR, 0, sounds::add);
        assertEquals(1, game.pieceCells().stream().map(Point::x).distinct().count());
        play(game, Game.Action.ROT_NZ, 0.02, 0.2);
        assertEquals(Set.of(2, 3, 4), new HashSet<>(game.pieceCells().stream().map(Point::x).toList()));
        assertEquals(List.of(), sounds);
        assertTrue(game.sparkProgress() < 0);
    }

    @Test
    void blockedTurnSwingsBackWithASparkThatStandsStillDuringAPause() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(BAR, 0, sounds::add);
        final var cells = game.pieceCells();
        fillAround(game, 0);
        game.press(Game.Action.ROT_Z);
        game.update(0.02);
        assertEquals(List.of(Game.Sound.HIT), sounds);
        assertEquals(cells, game.pieceCells());

        game.update(0.12);
        game.press(Game.Action.PAUSE);
        game.update(0.12);
        game.update(5);
        assertEquals(0.2, game.sparkProgress(), 1e-9);
        game.press(Game.Action.PAUSE);
        game.update(5);
        assertEquals(0.2, game.sparkProgress(), 1e-9);
        assertArrayEquals(Rot.IDENTITY.toDouble(), game.pieceRotation(), 1e-9);
        game.update(5.5);
        assertTrue(game.sparkProgress() < 0);
    }

    @Test
    void pauseStopsTheFallAndDiscardsCommands() {
        final var game = gameWith(SINGLE);
        game.press(Game.Action.PAUSE);
        game.update(1);
        assertEquals(Game.State.PAUSED, game.state());
        play(game, Game.Action.DROP, 1, 20);
        play(game, Game.Action.RIGHT, 20, 21);
        play(game, Game.Action.ROT_X, 21, 22);
        game.press(Game.Action.PAUSE);
        // One second of the first gravity step had passed before the pause
        game.update(22);
        game.update(22 + Game.STEP_TIME_BASE - 1.1);
        assertEquals(Game.State.PLAYING, game.state());
        assertEquals(List.of(new Point(4, 0, 0)), game.pieceCells());
        game.update(22 + Game.STEP_TIME_BASE - 0.9);
        assertEquals(List.of(new Point(4, 0, 1)), game.pieceCells());
    }

    @Test
    void moveDuringADropRunsAfterTheLanding() {
        final var game = gameWith(SINGLE);
        play(game, Game.Action.DROP, 0.02, 0.1);
        play(game, Game.Action.RIGHT, 0.1, 1);
        assertEquals(1, game.cubesPlayed());
        assertTrue(game.pit().filled(3, 0, 9));
        assertFalse(game.pit().filled(4, 0, 9));
    }

    @Test
    void turnDuringADropRunsAfterTheLanding() {
        final var game = gameWith(BAR);
        play(game, Game.Action.DROP, 0.02, 0.1);
        play(game, Game.Action.ROT_NZ, 0.1, 1);
        assertEquals(BAR.size(), game.cubesPlayed());
        for (var x = 2; x <= 4; x++) {
            assertTrue(game.pit().filled(x, 0, 9), "x = " + x);
        }
    }

    @Test
    void commandDuringTheLockDoesNotReachTheNextBlock() {
        final var game = gameWith(SINGLE);
        play(game, Game.Action.DROP, 0.02, 0.21);
        assertEquals(0, game.cubesPlayed());
        play(game, Game.Action.RIGHT, 0.21, 0.5);
        assertEquals(1, game.cubesPlayed());
        assertTrue(game.pit().filled(4, 0, 9));
        assertEquals(List.of(new Point(4, 0, 0)), game.pieceCells());
    }

    @Test
    void blockThatFallsWithoutADropGetsTheLowScore() {
        final var game = gameWith(SINGLE, Game.MAX_LEVEL, _ -> { });
        for (var t = 0.02; t < 10 && game.cubesPlayed() == 0; t += 0.01) {
            game.update(t);
        }
        assertTrue(game.pit().filled(4, 0, 9));
        assertEquals(Game.score(Setup.OUT_OF_CONTROL, Game.MAX_LEVEL, SINGLE, 0, 0, false), game.score());
    }

    @Test
    void laterDropScoresLess() {
        final var level = 5;
        final var game = gameWith(SINGLE, level, _ -> { });
        final var fallen = 3 * Game.STEP_TIME_BASE * Math.pow(Game.STEP_TIME_LEVEL_FACTOR, level) + 0.1;
        run(game, 0.02, fallen);
        assertEquals(List.of(new Point(4, 0, 3)), game.pieceCells());
        play(game, Game.Action.DROP, fallen, fallen + 0.5);
        assertEquals(Game.score(Setup.OUT_OF_CONTROL, level, SINGLE, 9 - 3, 0, false), game.score());
    }

    @Test
    void completedLayerSoundsWhenCubesRemain() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(SINGLE, 0, sounds::add);
        fillAround(game, 9);
        game.pit().set(new Point(4, 0, 9), false);
        game.pit().set(new Point(0, 0, 8), true);
        play(game, Game.Action.DROP, 0.02, 0.5);
        assertTrue(game.pit().filled(0, 0, 9));
        assertEquals(List.of(Game.Sound.LAYER), sounds);
        assertEquals(Game.score(Setup.OUT_OF_CONTROL, 0, SINGLE, 9, 1, false), game.score());
    }

    @Test
    void emptiedPitScoresExtra() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(SINGLE, 0, sounds::add);
        fillAround(game, 9);
        game.pit().set(new Point(4, 0, 9), false);
        play(game, Game.Action.DROP, 0.02, 0.5);
        assertTrue(game.pit().isEmpty());
        assertEquals(List.of(Game.Sound.EMPTY_PIT), sounds);
        assertEquals(Game.score(Setup.OUT_OF_CONTROL, 0, SINGLE, 9, 1, true), game.score());
        // As many points as two further layers on their own
        final var block = Game.score(Setup.OUT_OF_CONTROL, 0, SINGLE, 9, 0, false);
        assertEquals(Game.score(Setup.OUT_OF_CONTROL, 0, SINGLE, 9, 1, false)
                + Game.score(Setup.OUT_OF_CONTROL, 0, SINGLE, 9, 2, false) - block, game.score(), 1);
    }

    @Test
    void levelRisesWithTheCubesPlayed() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(SINGLE, 0, sounds::add);
        final var perLevel = (5 + 5) * 15;
        for (var i = 1; i <= perLevel; i++) {
            assertEquals(0, game.level());
            play(game, Game.Action.DROP, i, i + 0.5);
            assertEquals(i, game.cubesPlayed());
            game.pit().set(new Point(4, 0, 9), false);
        }
        assertEquals(1, game.level());
        assertEquals(List.of(Game.Sound.LEVEL_UP), sounds);
    }

    @Test
    void gameIsOverWhenTheNextBlockDoesNotFit() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(SINGLE, 0, sounds::add);
        for (var z = 1; z < 10; z++) {
            game.pit().set(new Point(4, 0, z), true);
        }
        play(game, Game.Action.DROP, 0.02, 0.5);
        assertEquals(Game.State.OVER, game.state());
        final var cells = game.pieceCells();
        play(game, Game.Action.RIGHT, 0.5, 1);
        play(game, Game.Action.PAUSE, 1, 1.5);
        game.abort();
        assertEquals(Game.State.OVER, game.state());
        assertEquals(cells, game.pieceCells());
        assertEquals(List.of(Game.Sound.GAME_OVER), sounds);
    }

    @Test
    void abortEndsTheGame() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(SINGLE, 0, sounds::add);
        game.abort();
        assertEquals(Game.State.OVER, game.state());
        assertEquals(List.of(Game.Sound.GAME_OVER), sounds);
    }

    @Test
    void onlyBlocksThatFitThePitAppear() {
        final var random = new Random(1);
        for (var i = 0; i < 500; i++) {
            final var game = new Game(new Setup(3, 7, 6, BlockSet.EXTENDED), 0, random, _ -> { }, 0);
            assertTrue(game.piece().maxDim() <= 3);
        }
    }

    @Test
    void fullLayerIsRemovedAndUpperLayersFall() {
        final var pit = new Pit(3, 3, 6);
        for (var x = 0; x < 3; x++) {
            for (var y = 0; y < 3; y++) {
                pit.set(new Point(x, y, 5), true);
            }
        }
        pit.set(new Point(1, 1, 4), true);
        assertEquals(1, pit.removeFullLayers());
        assertTrue(pit.filled(1, 1, 5));
        assertFalse(pit.filled(0, 0, 5));
        assertTrue(pit.layerEmpty(4));
        assertFalse(pit.isEmpty());
    }

    @Test
    void severalFullLayersAreRemovedAtOnce() {
        final var pit = new Pit(3, 3, 6);
        for (final var z : List.of(2, 4, 5)) {
            for (var x = 0; x < 3; x++) {
                for (var y = 0; y < 3; y++) {
                    pit.set(new Point(x, y, z), true);
                }
            }
        }
        pit.set(new Point(0, 0, 1), true);
        pit.set(new Point(1, 1, 3), true);
        assertEquals(3, pit.removeFullLayers());
        assertTrue(pit.filled(1, 1, 5));
        assertTrue(pit.filled(0, 0, 4));
        assertFalse(pit.filled(0, 0, 5));
        assertTrue(pit.layerEmpty(3));
    }

    @Test
    void droppedBlockLandsOnTheFloorAndScores() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = new Game(Setup.FLAT_FUN, 0, new Random(3), sounds::add, 0);
        final var first = game.piece();
        game.update(0.01);
        game.press(Game.Action.DROP);
        for (var t = 0.02; t < 1; t += 0.01) {
            game.update(t);
        }
        assertEquals(first.size(), game.cubesPlayed());
        assertTrue(game.score() > 0);
        assertFalse(game.pit().layerEmpty(Setup.FLAT_FUN.depth() - 1));
        assertEquals(Game.State.PLAYING, game.state());
    }

    @Test
    void gravityMovesBlockOneLayerPerStep() {
        final var game = new Game(Setup.FLAT_FUN, 5, new Random(5), _ -> { }, 0);
        final var step = Game.STEP_TIME_BASE * Math.pow(Game.STEP_TIME_LEVEL_FACTOR, 5);
        game.update(0.001);
        game.update(step + 0.01);
        game.update(step + 0.5 + Game.ANIMATION_TIME);
        // flat blocks fall from layer 0 to layer 1 with the first step
        assertEquals(1.0, game.piecePosition()[2], 1e-9);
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
