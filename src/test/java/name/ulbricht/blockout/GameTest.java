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
    /// The lowest layer of the pit `OUT_OF_CONTROL`.
    private static final int FLOOR = Setup.OUT_OF_CONTROL.depth() - 1;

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

    /// The score of the block `SINGLE` in the pit `OUT_OF_CONTROL`.
    private static int singleScore(final int level, final int dropPos, final int layers, final boolean pitEmpty) {
        return Scoring.score(Setup.OUT_OF_CONTROL, level, SINGLE, new Scoring.Landing(dropPos, layers, pitEmpty));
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
    void newBlockIsShownAtItsPlaceFromTheStart() {
        assertEquals(new Position(4, 0, 0), gameWith(SINGLE).piecePosition());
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
    void blockedTurnSwingsBackWithASpark() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(BAR, 0, sounds::add);
        final var cells = game.pieceCells();
        startBlockedTurn(game, 0.02);
        assertEquals(List.of(Game.Sound.HIT), sounds);
        assertEquals(cells, game.pieceCells());
        assertEquals(0, game.sparkProgress(), 1e-9);

        game.update(0.02 + Game.ANIMATION_TIME + 0.01);
        assertArrayEquals(Rot.IDENTITY.toDouble(), game.pieceRotation(), 1e-9);
        game.update(0.02 + Game.SPARK_TIME + 0.01);
        assertTrue(game.sparkProgress() < 0);
    }

    @Test
    void sparkStandsStillDuringAPause() {
        final var game = gameWith(BAR);
        startBlockedTurn(game, 0.02);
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

    private static void startBlockedTurn(final Game game, final double time) {
        fillAround(game, 0);
        game.press(Game.Action.ROT_Z);
        game.update(time);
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
        assertTrue(game.pit().filled(3, 0, FLOOR));
        assertFalse(game.pit().filled(4, 0, FLOOR));
    }

    @Test
    void turnDuringADropRunsAfterTheLanding() {
        final var game = gameWith(BAR);
        play(game, Game.Action.DROP, 0.02, 0.1);
        play(game, Game.Action.ROT_NZ, 0.1, 1);
        assertEquals(BAR.size(), game.cubesPlayed());
        for (var x = 2; x <= 4; x++) {
            assertTrue(game.pit().filled(x, 0, FLOOR), "x = " + x);
        }
    }

    @Test
    void commandDuringTheLockDoesNotReachTheNextBlock() {
        final var game = gameWith(SINGLE);
        play(game, Game.Action.DROP, 0.02, 0.21);
        assertEquals(0, game.cubesPlayed());
        play(game, Game.Action.RIGHT, 0.21, 0.5);
        assertEquals(1, game.cubesPlayed());
        assertTrue(game.pit().filled(4, 0, FLOOR));
        assertEquals(List.of(new Point(4, 0, 0)), game.pieceCells());
    }

    @Test
    void blockThatFallsWithoutADropGetsTheLowScore() {
        final var game = gameWith(SINGLE, Game.MAX_LEVEL, _ -> { });
        for (var t = 0.02; t < 10 && game.cubesPlayed() == 0; t += 0.01) {
            game.update(t);
        }
        assertTrue(game.pit().filled(4, 0, FLOOR));
        assertEquals(singleScore(Game.MAX_LEVEL, 0, 0, false), game.score());
    }

    @Test
    void laterDropScoresLess() {
        final var level = 5;
        final var game = gameWith(SINGLE, level, _ -> { });
        final var fallen = 3 * Game.STEP_TIME_BASE * Math.pow(Game.STEP_TIME_LEVEL_FACTOR, level) + 0.1;
        run(game, 0.02, fallen);
        assertEquals(List.of(new Point(4, 0, 3)), game.pieceCells());
        play(game, Game.Action.DROP, fallen, fallen + 0.5);
        assertEquals(singleScore(level, FLOOR - 3, 0, false), game.score());
    }

    @Test
    void completedLayerSoundsWhenCubesRemain() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(SINGLE, 0, sounds::add);
        fillAround(game, FLOOR);
        game.pit().set(new Point(4, 0, FLOOR), false);
        game.pit().set(new Point(0, 0, FLOOR - 1), true);
        play(game, Game.Action.DROP, 0.02, 0.5);
        assertTrue(game.pit().filled(0, 0, FLOOR));
        assertEquals(List.of(Game.Sound.LAYER), sounds);
        assertEquals(singleScore(0, FLOOR, 1, false), game.score());
    }

    @Test
    void emptiedPitScoresExtra() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(SINGLE, 0, sounds::add);
        fillAround(game, FLOOR);
        game.pit().set(new Point(4, 0, FLOOR), false);
        play(game, Game.Action.DROP, 0.02, 0.5);
        assertTrue(game.pit().isEmpty());
        assertEquals(List.of(Game.Sound.EMPTY_PIT), sounds);
        assertEquals(singleScore(0, FLOOR, 1, true), game.score());
        // As many points as two further layers on their own
        final var block = singleScore(0, FLOOR, 0, false);
        assertEquals(singleScore(0, FLOOR, 1, false) + singleScore(0, FLOOR, 2, false) - block, game.score(), 1);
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
            game.pit().set(new Point(4, 0, FLOOR), false);
        }
        assertEquals(1, game.level());
        assertEquals(List.of(Game.Sound.LEVEL_UP), sounds);
    }

    @Test
    void gameIsOverWhenTheNextBlockDoesNotFit() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = gameWith(SINGLE, 0, sounds::add);
        for (var z = 1; z <= FLOOR; z++) {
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
    void everyBlockAppearsInAPitThatIsLargeEnough() {
        // gameWith() checks the block
        PolyCubes.ALL.forEach(GameTest::gameWith);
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
    void droppedBlockLandsOnTheFloorAndScores() {
        final var sounds = new ArrayList<Game.Sound>();
        final var game = new Game(Setup.FLAT_FUN, 0, new Random(3), sounds::add, 0);
        final var first = game.piece();
        game.update(0.01);
        play(game, Game.Action.DROP, 0.02, 1);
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
        assertEquals(1.0, game.piecePosition().z(), 1e-9);
    }
}
