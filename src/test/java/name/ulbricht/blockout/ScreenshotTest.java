package name.ulbricht.blockout;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.stream.LongStream;

import javax.imageio.ImageIO;

import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/// Renders scenes into PNG files without opening a window:
///
/// - `mvnw test -Dtest=ScreenshotTest "-Dshots=<dir>"`: a few scenes for visual checks.
/// - `mvnw test -Dtest=ScreenshotTest "-Dscreenshot=docs/screenshot.png"`: the picture at the top
///   of `README.md`.
class ScreenshotTest {

    /// Layers the block of the README picture falls before the picture is taken.
    private static final int FALL_LAYERS = 2;

    @Test
    @EnabledIfSystemProperty(named = "screenshot", matches = ".+")
    void renderReadmeScreenshot() throws Exception {
        final var file = Path.of(System.getProperty("screenshot")).toAbsolutePath();
        Files.createDirectories(file.getParent());
        FxThread.run(() -> shoot(file, r -> r.drawGame(runningGame(Setup.FLAT_FUN, 1, 10), 12345)));
    }

    @Test
    @EnabledIfSystemProperty(named = "shots", matches = ".+")
    void renderScenes() throws Exception {
        final var dir = Path.of(System.getProperty("shots"));
        Files.createDirectories(dir);
        FxThread.run(() -> {
            renderPlayedGames(dir);
            renderBlockAtTheRightWall(dir);
            renderMenus(dir);
        });
    }

    private static void renderPlayedGames(final Path dir) throws IOException {
        shoot(dir.resolve("game.png"), r -> r.drawGame(playedGame(Setup.FLAT_FUN, 7, 40), 12345));
        shoot(dir.resolve("game3x3.png"), r -> r.drawGame(playedGame(Setup.MANIA_3D, 2, 9), 1806));
        shoot(dir.resolve("game7x4.png"),
                r -> r.drawGame(playedGame(new Setup(7, 4, 8, BlockSet.EXTENDED), 3, 14), 0));
    }

    private static void renderBlockAtTheRightWall(final Path dir) throws IOException {
        final var player = pushedRight();
        final var game = player.game;
        shoot(dir.resolve("right-falling.png"), r -> r.drawGame(game, 0));
        game.press(Game.Action.DROP);
        for (var step = 0; step < 100 && game.cubesPlayed() == 0; step++) {
            player.advance(0.01);
        }
        shoot(dir.resolve("right-landed.png"), r -> r.drawScreen(game.setup(), game.pit(), 0, 0, 0, 0));
    }

    private static void renderMenus(final Path dir) throws IOException {
        shoot(dir.resolve("menu.png"), r -> {
            r.drawEmptyScreen(Setup.FLAT_FUN, 0, 0);
            r.drawMenu("CHOOSE SETUP", List.of("Flat Fun\t5x5x12 FLAT", "3D Mania\t3x3x10 BASIC",
                    "Out of Control\t5x5x10 EXTENDED", "Change Setup"), 1);
        });
        shoot(dir.resolve("halloffame.png"), r -> {
            r.drawEmptyScreen(Setup.FLAT_FUN, 0, 0);
            r.drawNameEntry(Setup.FLAT_FUN, List.of(new HallOfFame.Entry("Frank", 12345, "27.10.26"),
                    new HallOfFame.Entry("", 999, "27.10.26")), 1, "Clau", true);
        });
    }

    /// Operates a game and keeps its time.
    private static final class Player {

        private final Game game;
        private double time;

        Player(final Game game) {
            this.game = game;
        }

        void advance(final double seconds) {
            this.time += seconds;
            this.game.update(this.time);
        }

        /// Presses a key and waits until its animation has ended.
        void play(final Game.Action action) {
            this.game.press(action);
            advance(0.01);
            advance(0.15);
        }
    }

    /// Plays a game by dropping blocks at random positions, then starts a turn of the next
    /// block, so the picture shows the turn animation (or the spark of a blocked turn).
    private static Game playedGame(final Setup setup, final long seed, final int blocks) {
        final var player = playerWithRandomBlocks(setup, seed, blocks);
        player.advance(0.01);
        player.game.press(Game.Action.ROT_X);
        player.advance(0.01);
        player.advance(0.05);
        return player.game;
    }

    /// Plays a game by dropping blocks at random positions, then moves the next block towards the
    /// middle and lets it fall a few layers, so the picture shows a game in progress.
    private static Game runningGame(final Setup setup, final long seed, final int blocks) {
        final var player = playerWithRandomBlocks(setup, seed, blocks);
        player.play(Game.Action.RIGHT);
        player.play(Game.Action.DOWN);
        final var end = player.time + FALL_LAYERS * Game.STEP_TIME_BASE;
        while (player.time < end) {
            player.advance(0.05);
        }
        return player.game;
    }

    /// A new game in which blocks have been dropped at random positions.
    private static Player playerWithRandomBlocks(final Setup setup, final long seed, final int blocks) {
        final var player = new Player(new Game(setup, 0, new Random(seed), _ -> { }, 0));
        player.time = 0.01;
        final var random = new Random(seed);
        for (var i = 0; i < blocks && player.game.state() == Game.State.PLAYING; i++) {
            randomMoves(setup, random).forEach(player::play);
            player.game.press(Game.Action.DROP);
            for (var step = 0; step < 40; step++) {
                player.advance(0.01);
            }
        }
        return player;
    }

    /// Perhaps a turn, then moves that keep the block inside the pit.
    private static List<Game.Action> randomMoves(final Setup setup, final Random random) {
        final var turns = List.of(Game.Action.ROT_X, Game.Action.ROT_Z, Game.Action.ROT_Y);
        final var moves = new ArrayList<Game.Action>();
        if (random.nextBoolean()) {
            moves.add(turns.get(random.nextInt(turns.size())));
        }
        moves.addAll(Collections.nCopies(random.nextInt(setup.width()), Game.Action.RIGHT));
        moves.addAll(Collections.nCopies(random.nextInt(setup.height()), Game.Action.DOWN));
        return moves;
    }

    /// A turned flat block pushed against the right wall, still at the top of the pit.
    private static Player pushedRight() {
        final var player = new Player(gameWithLargeFlatBlock());
        player.advance(0.01);
        player.play(Game.Action.ROT_Z);
        for (var i = 0; i < 6; i++) {
            player.play(Game.Action.RIGHT);
        }
        return player;
    }

    private static Game gameWithLargeFlatBlock() {
        return LongStream.iterate(0, seed -> seed + 1)
                .mapToObj(seed -> new Game(Setup.FLAT_FUN, 0, new Random(seed), _ -> { }, 0))
                .filter(game -> game.piece().size() >= 4 && game.piece().depth() == 1)
                .findFirst().orElseThrow();
    }

    private static void shoot(final Path file, final Consumer<Renderer> scene) throws IOException {
        final var canvas = new Canvas(Renderer.WIDTH * 2, Renderer.HEIGHT * 2);
        canvas.getGraphicsContext2D().setTransform(2, 0, 0, 2, 0, 0);
        scene.accept(new Renderer(canvas.getGraphicsContext2D()));
        final var params = new SnapshotParameters();
        final var img = canvas.snapshot(params, null);
        final var w = (int) img.getWidth();
        final var h = (int) img.getHeight();
        final var pr = img.getPixelReader();
        final var out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (var y = 0; y < h; y++) {
            for (var x = 0; x < w; x++) {
                out.setRGB(x, y, pr.getArgb(x, y));
            }
        }
        ImageIO.write(out, "png", file.toFile());
    }
}
