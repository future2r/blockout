package name.ulbricht.blockout;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

/// Draws the DOS screen layout on a 640x480 logical canvas.
final class Renderer {

    static final double WIDTH = 640;
    static final double HEIGHT = 480;

    // Screen layout, with the pit between the level column and the score panel
    private static final double PIT_CENTER_X = PitPainter.LEFT + PitPainter.SIZE / 2;
    private static final double PIT_CENTER_Y = PitPainter.TOP + PitPainter.SIZE / 2;
    private static final double COL_X = 6;
    private static final double COL_W = 36;
    private static final double PANEL_X = 530;
    private static final double PANEL_W = 104;
    // Height of one layer in the level column, the same for every pit depth
    private static final double SLOT_H = 20;

    private static final Font SMALL = Font.font("Monospaced", FontWeight.BOLD, 10);
    private static final Font NUMBER = Font.font("Monospaced", FontWeight.BOLD, 20);
    private static final Font MEDIUM = Font.font("Monospaced", FontWeight.BOLD, 16);
    private static final Font LARGE = Font.font("Monospaced", FontWeight.BOLD, 28);
    private static final Font LOGO = Font.font("Arial Black", FontWeight.BLACK, 30);

    private final GraphicsContext gc;

    Renderer(final GraphicsContext gc) {
        this.gc = gc;
        gc.setLineCap(StrokeLineCap.SQUARE);
        gc.setLineJoin(StrokeLineJoin.MITER);
    }

    // ----------------------------------------------------------------- screens

    /// Screen without a game: an empty pit and no score.
    void drawEmptyScreen(final Setup setup, final int level, final long highScore) {
        drawScreen(setup, new Pit(setup.width(), setup.height(), setup.depth()), level, 0, 0, highScore);
    }

    /// Background with pit, level column and score panel.
    void drawScreen(final Setup setup, final Pit pit, final int level, final long score, final int cubes,
            final long highScore) {
        this.gc.setFill(Ega.BLACK);
        this.gc.fillRect(0, 0, WIDTH, HEIGHT);
        final var pitPainter = new PitPainter(this.gc, pit);
        pitPainter.drawGrid();
        pitPainter.drawLandedCubes();
        drawLevelColumn(pit, level);
        drawPanel(setup, score, cubes, highScore);
    }

    void drawGame(final Game game, final long highScore) {
        drawScreen(game.setup(), game.pit(), game.level(), game.score(), game.cubesPlayed(),
                Math.max(highScore, game.score()));
        if (game.state() == Game.State.OVER) {
            drawMessage("GAME OVER", "Press ENTER");
            return;
        }
        final var pitPainter = new PitPainter(this.gc, game.pit());
        pitPainter.drawPiece(game);
        pitPainter.drawSpark(game);
        if (game.state() == Game.State.PAUSED) {
            drawMessage("PAUSED");
        }
    }

    private void drawMessage(final String text) {
        messageBox(56);
        text(text, PIT_CENTER_X, PIT_CENTER_Y, LARGE, Ega.YELLOW, TextAlignment.CENTER);
    }

    private void drawMessage(final String text, final String hint) {
        messageBox(80);
        text(text, PIT_CENTER_X, PIT_CENTER_Y - 12, LARGE, Ega.YELLOW, TextAlignment.CENTER);
        text(hint, PIT_CENTER_X, PIT_CENTER_Y + 22, SMALL, Ega.LIGHT_CYAN, TextAlignment.CENTER);
    }

    private void messageBox(final double height) {
        final double width = 260;
        final var x = PIT_CENTER_X - width / 2;
        final var y = PIT_CENTER_Y - height / 2;
        this.gc.setFill(Ega.BLACK);
        this.gc.fillRect(x, y, width, height);
        frame(x, y, width, height, Ega.LIGHT_BLUE);
    }

    /// Menu box in the middle of the pit. Items may contain a value after a tab.
    void drawMenu(final String title, final List<String> items, final int selected) {
        final double width = 380;
        final double lineHeight = 24;
        final var x = PIT_CENTER_X - width / 2;
        final var y = dialog(title, width, 64 + items.size() * lineHeight);
        for (var i = 0; i < items.size(); i++) {
            final var lineY = y + 56 + i * lineHeight;
            final var isSelected = i == selected;
            if (isSelected) {
                this.gc.setFill(Ega.BLUE);
                this.gc.fillRect(x + 12, lineY - lineHeight / 2 + 1, width - 24, lineHeight - 2);
            }
            final var labelAndValue = items.get(i).split("\t", 2);
            text(labelAndValue[0], x + 24, lineY, MEDIUM, isSelected ? Ega.WHITE : Ega.LIGHT_CYAN,
                    TextAlignment.LEFT);
            if (labelAndValue.length > 1) {
                text(labelAndValue[1], x + width - 24, lineY, MEDIUM, isSelected ? Ega.YELLOW : Ega.LIGHT_GREEN,
                        TextAlignment.RIGHT);
            }
        }
    }

    /// Hall of fame table.
    void drawHallOfFame(final Setup setup, final List<HallOfFame.Entry> entries) {
        drawHallOfFame(setup, entries, -1, "Press ENTER");
    }

    /// Hall of fame table in which the name of the entry `editRow` is being typed.
    void drawNameEntry(final Setup setup, final List<HallOfFame.Entry> entries, final int editRow,
            final String typedName, final boolean cursorOn) {
        final var rows = new ArrayList<>(entries);
        final var edited = entries.get(editRow);
        rows.set(editRow, new HallOfFame.Entry(typedName + (cursorOn ? "_" : " "), edited.score(), edited.date()));
        drawHallOfFame(setup, rows, editRow, "Enter your name");
    }

    private void drawHallOfFame(final Setup setup, final List<HallOfFame.Entry> entries, final int highlightedRow,
            final String hint) {
        final double width = 440;
        final double height = 330;
        final var left = PIT_CENTER_X - width / 2;
        final var top = dialog("HALL OF FAME", width, height);
        text(setup.name() + "  [" + setup.description() + "]", PIT_CENTER_X, top + 46,
                SMALL, Ega.LIGHT_CYAN, TextAlignment.CENTER);
        for (var i = 0; i < HallOfFame.SIZE; i++) {
            final var y = top + 76 + i * 23;
            text((i + 1) + ".", left + 46, y, MEDIUM, Ega.LIGHT_GREEN, TextAlignment.RIGHT);
            if (i < entries.size()) {
                final var entry = entries.get(i);
                final var highlighted = i == highlightedRow;
                text(entry.name(), left + 58, y, MEDIUM, highlighted ? Ega.WHITE : Ega.LIGHT_CYAN,
                        TextAlignment.LEFT);
                text(Long.toString(entry.score()), left + 300, y, MEDIUM,
                        highlighted ? Ega.YELLOW : Ega.LIGHT_GREEN, TextAlignment.RIGHT);
                text(entry.date(), left + width - 18, y, SMALL, Ega.LIGHT_GRAY, TextAlignment.RIGHT);
            } else {
                text(".".repeat(HallOfFame.NAME_LENGTH), left + 58, y, MEDIUM, Ega.DARK_GRAY, TextAlignment.LEFT);
            }
        }
        text(hint, PIT_CENTER_X, top + height - 16, SMALL, Ega.LIGHT_CYAN, TextAlignment.CENTER);
    }

    // ------------------------------------------------------------ side bars

    private void drawLevelColumn(final Pit pit, final int level) {
        // Level number
        frame(COL_X, 6, COL_W, 52, Ega.BLUE);
        text("LEVEL", COL_X + COL_W / 2, 17, SMALL, Ega.LIGHT_CYAN, TextAlignment.CENTER);
        text(Integer.toString(level), COL_X + COL_W / 2, 40, NUMBER, Ega.LIGHT_RED, TextAlignment.CENTER);

        // One slot per layer, filled layers in their color
        final var depth = pit.depth();
        final double top = 64;
        final double bottom = 474;
        frame(COL_X, top, COL_W, bottom - top, Ega.BLUE);
        var y = bottom - 2 - SLOT_H * depth;
        this.gc.setStroke(Ega.LIGHT_GRAY);
        this.gc.setLineWidth(1);
        this.gc.strokeLine(COL_X + 3.5, y, COL_X + 3.5, bottom - 2);
        this.gc.strokeLine(COL_X + COL_W - 3.5, y, COL_X + COL_W - 3.5, bottom - 2);
        for (var z = 0; z < depth; z++, y += SLOT_H) {
            this.gc.setStroke(Ega.LIGHT_GRAY);
            this.gc.strokeLine(COL_X + 3, y + 0.5, COL_X + 7, y + 0.5);
            this.gc.strokeLine(COL_X + COL_W - 7, y + 0.5, COL_X + COL_W - 3, y + 0.5);
            if (!pit.layerEmpty(z)) {
                this.gc.setFill(Ega.layer(z, depth));
                this.gc.fillRect(COL_X + 6, y + 2, COL_W - 12, SLOT_H - 3);
            }
        }
    }

    private void drawPanel(final Setup setup, final long score, final int cubes, final long highScore) {
        final var cx = PANEL_X + PANEL_W / 2;

        logo("BLOCK", cx, 22, Ega.LIGHT_RED, Ega.LIGHT_BLUE);
        logo("OUT", cx, 52, Ega.LIGHT_BLUE, Ega.WHITE);

        infoBox("SCORE", Long.toString(score), 78, Ega.LIGHT_GREEN, NUMBER);
        infoBox("CUBES PLAYED", Integer.toString(cubes), 136, Ega.LIGHT_GREEN, NUMBER);
        infoBox("HIGH SCORE", Long.toString(highScore), 304, Ega.LIGHT_GREEN, NUMBER);
        infoBox("PIT", setup.dimensions(), 362, Ega.LIGHT_RED, NUMBER);
        infoBox("BLOCK SET", setup.blockSet().name(), 420, Ega.YELLOW, MEDIUM);
    }

    private void infoBox(final String label, final String value, final double y, final Color valueColor,
            final Font font) {
        frame(PANEL_X, y, PANEL_W, 50, Ega.BLUE);
        text(label, PANEL_X + PANEL_W / 2, y + 12, SMALL, Ega.LIGHT_CYAN, TextAlignment.CENTER);
        frame(PANEL_X + 6, y + 22, PANEL_W - 12, 24, Ega.BLUE);
        text(value, PANEL_X + PANEL_W - 10, y + 34, font, valueColor, TextAlignment.RIGHT);
    }

    private void logo(final String s, final double cx, final double cy, final Color fill, final Color outline) {
        this.gc.setFont(LOGO);
        this.gc.setTextAlign(TextAlignment.CENTER);
        this.gc.setTextBaseline(VPos.CENTER);
        this.gc.setLineWidth(2);
        this.gc.setStroke(outline);
        this.gc.strokeText(s, cx, cy, PANEL_W - 4);
        this.gc.setFill(fill);
        this.gc.fillText(s, cx, cy, PANEL_W - 4);
    }

    // ---------------------------------------------------------------- helpers

    /// Clears a box of the given size in the middle of the pit, draws its double frame and
    /// title and returns its top edge.
    private double dialog(final String title, final double w, final double h) {
        final var x = PIT_CENTER_X - w / 2;
        final var y = PIT_CENTER_Y - h / 2;
        this.gc.setFill(Ega.BLACK);
        this.gc.fillRect(x, y, w, h);
        frame(x, y, w, h, Ega.LIGHT_BLUE);
        frame(x + 3, y + 3, w - 6, h - 6, Ega.BLUE);
        text(title, x + w / 2, y + 24, MEDIUM, Ega.YELLOW, TextAlignment.CENTER);
        return y;
    }

    private void frame(final double x, final double y, final double w, final double h, final Color color) {
        this.gc.setStroke(color);
        this.gc.setLineWidth(2);
        this.gc.strokeRect(x + 1, y + 1, w - 2, h - 2);
    }

    private void text(final String s, final double x, final double y, final Font font, final Color color,
            final TextAlignment align) {
        this.gc.setFont(font);
        this.gc.setFill(color);
        this.gc.setTextAlign(align);
        this.gc.setTextBaseline(VPos.CENTER);
        this.gc.fillText(s, x, y);
    }
}
