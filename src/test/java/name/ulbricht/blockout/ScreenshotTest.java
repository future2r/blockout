package name.ulbricht.blockout;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

import javafx.application.Platform;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.transform.Transform;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/// Renders scenes into PNG files without opening a window:
///
/// - `mvnw test -Dtest=ScreenshotTest -Dshots=<dir>`: a few scenes for visual checks.
/// - `mvnw test -Dtest=ScreenshotTest -Dscreenshot=docs/screenshot.png`: the picture at the top of
///   `README.md`.
class ScreenshotTest {

    /// Layers the block of the README picture falls before the picture is taken.
    private static final int FALL_LAYERS = 4;

    private static boolean fxStarted;

    @Test
    @EnabledIfSystemProperty(named = "screenshot", matches = ".+")
    void renderReadmeScreenshot() throws Exception {
        final var file = Path.of(System.getProperty("screenshot")).toAbsolutePath();
        Files.createDirectories(file.getParent());
        onFxThread(() -> shoot(file, r -> r.drawGame(runningGame(Setup.FLAT_FUN, 1, 10), 12345)));
    }

    @Test
    @EnabledIfSystemProperty(named = "shots", matches = ".+")
    void renderScenes() throws Exception {
        final var dir = Path.of(System.getProperty("shots"));
        Files.createDirectories(dir);
        onFxThread(() -> {
            shoot(dir.resolve("game.png"), r -> r.drawGame(playedGame(Setup.FLAT_FUN, 7, 40), 12345));
            shoot(dir.resolve("game3x3.png"), r -> r.drawGame(playedGame(Setup.MANIA_3D, 2, 9), 1806));
            shoot(dir.resolve("game7x4.png"),
                    r -> r.drawGame(playedGame(new Setup(7, 4, 8, BlockSet.EXTENDED), 3, 14), 0));
            final var right = pushedRight();
            shoot(dir.resolve("right-falling.png"), r -> r.drawGame(right, 0));
            right.press(Game.Action.DROP);
            for (var t = 3.01; t < 4; t += 0.01) {
                right.update(t);
                if (right.cubesPlayed() > 0) {
                    break;
                }
            }
            shoot(dir.resolve("right-landed.png"), r -> r.drawScreen(right.setup(), right.pit(), 0, 0, 0, 0));
            shoot(dir.resolve("menu.png"), r -> {
                r.drawScreen(Setup.FLAT_FUN, null, 0, 0, 0, 0);
                r.drawMenu("CHOOSE SETUP", List.of("Flat Fun\t5x5x12 FLAT", "3D Mania\t3x3x10 BASIC",
                        "Out of Control\t5x5x10 EXTENDED", "Change Setup"), 1);
            });
            shoot(dir.resolve("halloffame.png"), r -> {
                r.drawScreen(Setup.FLAT_FUN, null, 0, 0, 0, 0);
                r.drawHallOfFame(Setup.FLAT_FUN, List.of(new HallOfFame.Entry("Frank", 12345, "27.10.26"),
                        new HallOfFame.Entry("", 999, "27.10.26")), 1, "Clau", true);
            });
        });
    }

    /// A step of work on the JavaFX application thread that may throw.
    @FunctionalInterface
    private interface FxWork {

        /// Does the work.
        ///
        /// @throws Exception if the work fails
        void run() throws Exception;
    }

    /// Runs the work on the JavaFX application thread and waits for it.
    private static void onFxThread(final FxWork work) throws Exception {
        synchronized (ScreenshotTest.class) {
            if (!fxStarted) {
                Platform.startup(() -> { });
                fxStarted = true;
            }
        }
        final var done = new CompletableFuture<Void>();
        Platform.runLater(() -> {
            try {
                work.run();
                done.complete(null);
            } catch (final Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    /// Plays a game by dropping blocks at random positions, then starts a turn of the next
    /// block, so the picture shows the turn animation (or the spark of a blocked turn).
    private static Game playedGame(final Setup setup, final long seed, final int blocks) {
        final var game = new Game(setup, 0, new Random(seed), _ -> { }, 0);
        var t = dropRandomBlocks(game, seed, blocks);
        t += 0.01;
        game.update(t);
        game.press(Game.Action.ROT_X);
        t += 0.01;
        game.update(t);
        t += 0.05;
        game.update(t);
        return game;
    }

    /// Plays a game by dropping blocks at random positions, then moves the next block towards the
    /// middle and lets it fall a few layers, so the picture shows a game in progress.
    private static Game runningGame(final Setup setup, final long seed, final int blocks) {
        final var game = new Game(setup, 0, new Random(seed), _ -> { }, 0);
        var t = dropRandomBlocks(game, seed, blocks);
        for (final var a : new Game.Action[] {Game.Action.RIGHT, Game.Action.DOWN}) {
            game.press(a);
            t += 0.01;
            game.update(t);
            t += 0.15;
            game.update(t);
        }
        final var end = t + FALL_LAYERS * Game.STEP_TIME_BASE;
        while (t < end) {
            t += 0.05;
            game.update(t);
        }
        return game;
    }

    /// Drops blocks at random positions and returns the game time afterwards.
    private static double dropRandomBlocks(final Game game, final long seed, final int blocks) {
        final var setup = game.setup();
        final var rnd = new Random(seed);
        var t = 0.01;
        final Game.Action[] turns = {Game.Action.ROT_X, Game.Action.ROT_Z, Game.Action.ROT_Y};
        for (var b = 0; b < blocks && game.state() == Game.State.PLAYING; b++) {
            final var moves = new ArrayList<Game.Action>();
            if (rnd.nextBoolean()) {
                moves.add(turns[rnd.nextInt(turns.length)]);
            }
            for (var i = rnd.nextInt(setup.width()); i > 0; i--) {
                moves.add(Game.Action.RIGHT);
            }
            for (var i = rnd.nextInt(setup.height()); i > 0; i--) {
                moves.add(Game.Action.DOWN);
            }
            for (final var a : moves) {
                game.press(a);
                t += 0.01;
                game.update(t);
                t += 0.15;
                game.update(t);
            }
            game.press(Game.Action.DROP);
            for (var i = 0; i < 40; i++) {
                t += 0.01;
                game.update(t);
            }
        }
        return t;
    }

    /// A turned flat block pushed against the right wall, still at the top of the pit.
    private static Game pushedRight() {
        Game game = null;
        for (long seed = 0; game == null || game.piece().size() < 4 || game.piece().depth() > 1; seed++) {
            game = new Game(Setup.FLAT_FUN, 0, new Random(seed), _ -> { }, 0);
        }
        var t = 0.01;
        game.update(t);
        game.press(Game.Action.ROT_Z);
        t += 0.01;
        game.update(t);
        t += 0.15;
        game.update(t);
        for (var i = 0; i < 6; i++) {
            game.press(Game.Action.RIGHT);
            t += 0.01;
            game.update(t);
            t += 0.15;
            game.update(t);
        }
        return game;
    }

    private static void shoot(final Path file, final Consumer<Renderer> scene) throws IOException {
        final var canvas = new Canvas(Renderer.WIDTH * 2, Renderer.HEIGHT * 2);
        canvas.getGraphicsContext2D().setTransform(2, 0, 0, 2, 0, 0);
        scene.accept(new Renderer(canvas.getGraphicsContext2D()));
        final var params = new SnapshotParameters();
        params.setTransform(Transform.scale(1, 1));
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
