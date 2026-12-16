package name.ulbricht.blockout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import javafx.scene.canvas.Canvas;
import javafx.scene.image.PixelReader;
import javafx.scene.paint.Color;

import org.junit.jupiter.api.Test;

/// Draws scenes on the headless JavaFX platform and checks the colours in the picture.
class RendererTest {

    @Test
    void filledLayersAppearInTheLevelColumn() throws Exception {
        final var pit = new Pit(5, 5, 12);
        pit.set(new Point(2, 2, 11), true);
        pit.set(new Point(2, 2, 9), true);
        render(r -> r.drawScreen(Setup.FLAT_FUN, pit, 0, 0, 0, 0), picture -> {
            // The slots of the three lowest layers, 20 pixels high each, from the floor upwards
            assertEquals(Ega.BLUE, picture.getColor(24, 462));
            assertEquals(Ega.BLACK, picture.getColor(24, 442));
            assertEquals(Ega.CYAN, picture.getColor(24, 422));
        });
    }

    @Test
    void landedCubeIsDrawnInTheColourOfItsLayer() throws Exception {
        final var pit = new Pit(5, 5, 12);
        pit.set(new Point(2, 2, 8), true);
        // The middle cell of the pit lies in the middle of its picture
        render(r -> r.drawScreen(Setup.FLAT_FUN, pit, 0, 0, 0, 0),
                picture -> assertEquals(Ega.RED, picture.getColor(286, 240)));
    }

    @Test
    void messagesShowThePausedAndTheFinishedGame() throws Exception {
        final var game = new Game(Setup.FLAT_FUN, 0, new Random(1), _ -> { }, 0);
        game.update(0.01);
        render(r -> r.drawGame(game, 0), picture -> {
            assertTrue(pitShows(picture, Ega.WHITE), "falling block");
            assertFalse(pitShows(picture, Ega.YELLOW), "message");
        });
        game.press(Game.Action.PAUSE);
        game.update(0.02);
        render(r -> r.drawGame(game, 0), picture -> {
            assertTrue(pitShows(picture, Ega.WHITE), "falling block");
            assertTrue(pitShows(picture, Ega.YELLOW), "message");
        });
        game.abort();
        render(r -> r.drawGame(game, 0), picture -> {
            assertFalse(pitShows(picture, Ega.WHITE), "falling block");
            assertTrue(pitShows(picture, Ega.YELLOW), "message");
        });
    }

    @Test
    void blockSetIsShownInAColourOfThePalette() throws Exception {
        render(r -> r.drawScreen(Setup.FLAT_FUN, null, 0, 0, 0, 0),
                picture -> assertTrue(shows(picture, 540, 444, 628, 464, Ega.YELLOW)));
    }

    @Test
    void selectedMenuItemIsHighlighted() throws Exception {
        for (var selected = 0; selected < 2; selected++) {
            final var sel = selected;
            render(r -> r.drawMenu("MENU", List.of("First", "Second\tvalue"), sel), picture -> {
                // The left margin of the two lines
                assertEquals(sel == 0 ? Ega.BLUE : Ega.BLACK, picture.getColor(112, 240));
                assertEquals(sel == 1 ? Ega.BLUE : Ega.BLACK, picture.getColor(112, 264));
            });
        }
    }

    /// Draws a scene in the original size and hands the picture to the check.
    private static void render(final Consumer<Renderer> scene, final Consumer<PixelReader> check) throws Exception {
        FxThread.run(() -> {
            final var canvas = new Canvas(Renderer.WIDTH, Renderer.HEIGHT);
            final var gc = canvas.getGraphicsContext2D();
            gc.setFill(Ega.BLACK);
            gc.fillRect(0, 0, Renderer.WIDTH, Renderer.HEIGHT);
            scene.accept(new Renderer(gc));
            check.accept(canvas.snapshot(null, null).getPixelReader());
        });
    }

    /// Whether a pixel in the pit has the colour.
    private static boolean pitShows(final PixelReader picture, final Color color) {
        return shows(picture, 48, 2, 524, 478, color);
    }

    private static boolean shows(final PixelReader picture, final int left, final int top, final int right,
            final int bottom, final Color color) {
        for (var y = top; y < bottom; y++) {
            for (var x = left; x < right; x++) {
                if (picture.getColor(x, y).equals(color)) {
                    return true;
                }
            }
        }
        return false;
    }
}
