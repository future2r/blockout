package name.ulbricht.blockout;

import java.util.ArrayList;
import java.util.Comparator;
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

    // Screen layout
    private static final double PIT_X = 48;
    private static final double PIT_Y = 2;
    private static final double PIT_SIZE = 476;
    private static final double COL_X = 6;
    private static final double COL_W = 36;
    private static final double PANEL_X = 530;
    private static final double PANEL_W = 104;
    // Height of one layer in the level column, the same for every pit depth
    private static final double SLOT_H = 20;

    // Camera: looking straight down into the pit, 60 degree field of view
    private static final double TAN_HALF_FOV = Math.tan(Math.toRadians(30));
    private static final double PIT_TOP_Z = 0.87;
    private static final double NEAR_Z = 0.05;

    private static final Font SMALL = Font.font("Monospaced", FontWeight.BOLD, 10);
    private static final Font NUMBER = Font.font("Monospaced", FontWeight.BOLD, 20);
    private static final Font MEDIUM = Font.font("Monospaced", FontWeight.BOLD, 16);
    private static final Font LARGE = Font.font("Monospaced", FontWeight.BOLD, 28);
    private static final Font LOGO = Font.font("Arial Black", FontWeight.BLACK, 30);

    private final GraphicsContext gc;

    // Projection of the current pit
    private int pw;
    private int ph;
    private int pd;
    private double cubeSide;
    private double originX;
    private double originY;

    Renderer(final GraphicsContext gc) {
        this.gc = gc;
        gc.setLineCap(StrokeLineCap.SQUARE);
        gc.setLineJoin(StrokeLineJoin.MITER);
    }

    // ----------------------------------------------------------------- screens

    /// Background with pit, level column and score panel. `pit` may be `null` for an empty pit.
    void drawScreen(final Setup setup, final Pit pit, final int level, final long score, final int cubes,
            final long highScore) {
        this.gc.setFill(Ega.BLACK);
        this.gc.fillRect(0, 0, WIDTH, HEIGHT);
        setPit(setup.width(), setup.height(), setup.depth());
        drawPitGrid();
        if (pit != null) {
            drawLandedCubes(pit);
        }
        drawLevelColumn(pit, setup.depth(), level);
        drawPanel(setup, score, cubes, highScore);
    }

    void drawGame(final Game game, final long highScore) {
        drawScreen(game.setup(), game.pit(), game.level(), game.score(), game.cubesPlayed(),
                Math.max(highScore, game.score()));
        if (game.state() != Game.State.OVER) {
            drawPiece(game);
            drawSpark(game);
        }
        if (game.state() == Game.State.PAUSED) {
            drawMessage("PAUSED", null);
        }
        if (game.state() == Game.State.OVER) {
            drawMessage("GAME OVER", "Press ENTER");
        }
    }

    void drawMessage(final String text, final String hint) {
        final var cx = PIT_X + PIT_SIZE / 2;
        final var cy = PIT_Y + PIT_SIZE / 2;
        final double w = 260;
        final double h = hint == null ? 56 : 80;
        this.gc.setFill(Ega.BLACK);
        this.gc.fillRect(cx - w / 2, cy - h / 2, w, h);
        frame(cx - w / 2, cy - h / 2, w, h, Ega.LIGHT_BLUE);
        text(text, cx, cy - (hint == null ? 0 : 12), LARGE, Ega.YELLOW, TextAlignment.CENTER);
        if (hint != null) {
            text(hint, cx, cy + 22, SMALL, Ega.LIGHT_CYAN, TextAlignment.CENTER);
        }
    }

    /// Menu box in the middle of the pit. Items may contain a value after a tab.
    void drawMenu(final String title, final List<String> items, final int selected) {
        final double w = 380;
        final double lineH = 24;
        final var h = 64 + items.size() * lineH;
        final var x = PIT_X + (PIT_SIZE - w) / 2;
        final var y = dialog(title, w, h);
        for (var i = 0; i < items.size(); i++) {
            final var ly = y + 56 + i * lineH;
            final var sel = i == selected;
            if (sel) {
                this.gc.setFill(Ega.BLUE);
                this.gc.fillRect(x + 12, ly - lineH / 2 + 1, w - 24, lineH - 2);
            }
            final var parts = items.get(i).split("\t", 2);
            final var c = sel ? Ega.WHITE : Ega.LIGHT_CYAN;
            text(parts[0], x + 24, ly, MEDIUM, c, TextAlignment.LEFT);
            if (parts.length > 1) {
                text(parts[1], x + w - 24, ly, MEDIUM, sel ? Ega.YELLOW : Ega.LIGHT_GREEN, TextAlignment.RIGHT);
            }
        }
    }

    /// Hall of fame table; `editRow` is the row being typed or -1.
    void drawHallOfFame(final Setup setup, final List<HallOfFame.Entry> entries, final int editRow,
            final String editText, final boolean cursorOn) {
        final double w = 440;
        final double h = 330;
        final var x = PIT_X + (PIT_SIZE - w) / 2;
        final var y = dialog("HALL OF FAME", w, h);
        text(setup.name() + "  [" + setup.description() + "]", x + w / 2, y + 46,
                SMALL, Ega.LIGHT_CYAN, TextAlignment.CENTER);
        for (var i = 0; i < HallOfFame.SIZE; i++) {
            final var ly = y + 76 + i * 23;
            final var edit = i == editRow;
            final var c = edit ? Ega.WHITE : Ega.LIGHT_CYAN;
            text((i + 1) + ".", x + 46, ly, MEDIUM, Ega.LIGHT_GREEN, TextAlignment.RIGHT);
            if (i < entries.size()) {
                final var e = entries.get(i);
                final var name = edit ? editText + (cursorOn ? "_" : " ") : e.name();
                text(name, x + 58, ly, MEDIUM, c, TextAlignment.LEFT);
                text(Long.toString(e.score()), x + 300, ly, MEDIUM, edit ? Ega.YELLOW : Ega.LIGHT_GREEN,
                        TextAlignment.RIGHT);
                text(e.date(), x + w - 18, ly, SMALL, Ega.LIGHT_GRAY, TextAlignment.RIGHT);
            } else {
                text(".".repeat(HallOfFame.NAME_LENGTH), x + 58, ly, MEDIUM, Ega.DARK_GRAY, TextAlignment.LEFT);
            }
        }
        text(editRow >= 0 ? "Enter your name" : "Press ENTER", x + w / 2, y + h - 16, SMALL,
                Ega.LIGHT_CYAN, TextAlignment.CENTER);
    }

    // --------------------------------------------------------------- the pit

    private void setPit(final int w, final int h, final int d) {
        this.pw = w;
        this.ph = h;
        this.pd = d;
        if (w > h) {
            this.cubeSide = 1.0 / w;
            this.originX = -0.5;
            this.originY = -0.5 + (w - h) * this.cubeSide / 2;
        } else {
            this.cubeSide = 1.0 / h;
            this.originX = -0.5 + (h - w) * this.cubeSide / 2;
            this.originY = -0.5;
        }
    }

    /// Projects a pit point (in cell units) to the screen; x grows to the left, y upwards.
    /// Returns `null` for points too close to the camera.
    private double[] project(final double x, final double y, final double z) {
        final var wx = this.originX + x * this.cubeSide;
        final var wy = this.originY + y * this.cubeSide;
        final var wz = PIT_TOP_Z + z * this.cubeSide;
        if (wz < NEAR_Z) {
            return null;
        }
        final var half = PIT_SIZE / 2;
        final var f = half / (wz * TAN_HALF_FOV);
        return new double[] {PIT_X + half - wx * f, PIT_Y + half - wy * f};
    }

    private void line(final double x1, final double y1, final double z1, final double x2, final double y2,
            final double z2) {
        final var a = project(x1, y1, z1);
        final var b = project(x2, y2, z2);
        if (a == null || b == null) {
            return;
        }
        this.gc.strokeLine(a[0], a[1], b[0], b[1]);
    }

    private void drawPitGrid() {
        this.gc.setStroke(Ega.GREEN);
        this.gc.setLineWidth(1);
        // Floor
        for (var i = 0; i <= this.pw; i++) {
            line(i, 0, this.pd, i, this.ph, this.pd);
        }
        for (var j = 0; j <= this.ph; j++) {
            line(0, j, this.pd, this.pw, j, this.pd);
        }
        // Walls: lines running down to the floor ...
        for (var i = 0; i <= this.pw; i++) {
            line(i, 0, 0, i, 0, this.pd);
            line(i, this.ph, 0, i, this.ph, this.pd);
        }
        for (var j = 0; j <= this.ph; j++) {
            line(0, j, 0, 0, j, this.pd);
            line(this.pw, j, 0, this.pw, j, this.pd);
        }
        // ... and one ring per layer
        for (var k = 0; k < this.pd; k++) {
            line(0, 0, k, this.pw, 0, k);
            line(this.pw, 0, k, this.pw, this.ph, k);
            line(this.pw, this.ph, k, 0, this.ph, k);
            line(0, this.ph, k, 0, 0, k);
        }
    }

    private void drawLandedCubes(final Pit pit) {
        // Painter's algorithm: farthest cubes first
        final var cells = new ArrayList<Point>();
        for (var z = 0; z < this.pd; z++) {
            for (var y = 0; y < this.ph; y++) {
                for (var x = 0; x < this.pw; x++) {
                    if (pit.filled(x, y, z)) {
                        cells.add(new Point(x, y, z));
                    }
                }
            }
        }
        cells.sort(Comparator.comparingDouble(this::distance).reversed());
        this.gc.setLineWidth(1);
        for (final var c : cells) {
            drawCube(pit, c.x(), c.y(), c.z());
        }
    }

    private double distance(final Point c) {
        final var x = this.originX + (c.x() + 0.5) * this.cubeSide;
        final var y = this.originY + (c.y() + 0.5) * this.cubeSide;
        final var z = PIT_TOP_Z + (c.z() + 0.5) * this.cubeSide;
        return x * x + y * y + z * z;
    }

    private void drawCube(final Pit pit, final int x, final int y, final int z) {
        final var color = Ega.layer(z, this.pd);
        final var x0 = this.originX + x * this.cubeSide;
        final var x1 = x0 + this.cubeSide;
        final var y0 = this.originY + y * this.cubeSide;
        final var y1 = y0 + this.cubeSide;
        // Side faces turned towards the camera (which sits at x = y = 0)
        if (x1 < 0 && !pit.filled(x + 1, y, z)) {
            face(color, x + 1, y, z, x + 1, y + 1, z, x + 1, y + 1, z + 1, x + 1, y, z + 1);
        }
        if (x0 > 0 && !pit.filled(x - 1, y, z)) {
            face(color, x, y, z, x, y + 1, z, x, y + 1, z + 1, x, y, z + 1);
        }
        if (y1 < 0 && !pit.filled(x, y + 1, z)) {
            face(color, x, y + 1, z, x + 1, y + 1, z, x + 1, y + 1, z + 1, x, y + 1, z + 1);
        }
        if (y0 > 0 && !pit.filled(x, y - 1, z)) {
            face(color, x, y, z, x + 1, y, z, x + 1, y, z + 1, x, y, z + 1);
        }
        if (!pit.filled(x, y, z - 1)) {
            face(color, x, y, z, x + 1, y, z, x + 1, y + 1, z, x, y + 1, z);
        }
    }

    private void face(final Color color, final double... p) {
        final var xs = new double[4];
        final var ys = new double[4];
        for (var i = 0; i < 4; i++) {
            final var s = project(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
            xs[i] = s[0];
            ys[i] = s[1];
        }
        this.gc.setFill(color);
        this.gc.fillPolygon(xs, ys, 4);
        this.gc.setStroke(Ega.BLACK);
        this.gc.strokePolygon(xs, ys, 4);
    }

    private void drawPiece(final Game game) {
        final var piece = game.piece();
        final var r = game.pieceRotation();
        final var pos = game.piecePosition();
        this.gc.setStroke(Ega.WHITE);
        this.gc.setLineWidth(1.4);
        for (final var e : piece.edges()) {
            final var a = piece.rotateVertex(r, e.from());
            final var b = piece.rotateVertex(r, e.to());
            line(a[0] + pos[0], a[1] + pos[1], a[2] + pos[2], b[0] + pos[0], b[1] + pos[1], b[2] + pos[2]);
        }
    }

    private void drawSpark(final Game game) {
        final var t = game.sparkProgress();
        final var cell = game.sparkCell();
        if (t < 0 || cell == null) {
            return;
        }
        final var s = project(cell.x() + 0.5, cell.y() + 0.5, Math.max(0, cell.z()) + 0.5);
        if (s == null) {
            return;
        }
        final var size = 32 * ((1.0 - (double) cell.z() / this.pd) * 0.33 + 0.66);
        final var radius = size * Math.sin(Math.min(1, t) * Math.PI);
        this.gc.setLineWidth(2);
        for (var i = 0; i < 8; i++) {
            final var a = i * Math.PI / 4 + t * Math.PI;
            final var len = (i % 2 == 0) ? radius : radius * 0.55;
            this.gc.setStroke(i % 2 == 0 ? Ega.YELLOW : Ega.WHITE);
            this.gc.strokeLine(s[0], s[1], s[0] + Math.cos(a) * len, s[1] + Math.sin(a) * len);
        }
    }

    // ------------------------------------------------------------ side bars

    private void drawLevelColumn(final Pit pit, final int depth, final int level) {
        // Level number
        frame(COL_X, 6, COL_W, 52, Ega.BLUE);
        text("LEVEL", COL_X + COL_W / 2, 17, SMALL, Ega.LIGHT_CYAN, TextAlignment.CENTER);
        text(Integer.toString(level), COL_X + COL_W / 2, 40, NUMBER, Ega.LIGHT_RED, TextAlignment.CENTER);

        // One slot per layer, filled layers in their color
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
            if (pit != null && !pit.layerEmpty(z)) {
                this.gc.setFill(Ega.layer(z, depth));
                this.gc.fillRect(COL_X + 6, y + 2, COL_W - 12, SLOT_H - 3);
            }
        }
    }

    private void drawPanel(final Setup setup, final long score, final int cubes, final long highScore) {
        final var cx = PANEL_X + PANEL_W / 2;

        // Logo
        logo("BLOCK", cx, 22, Ega.LIGHT_RED, Ega.LIGHT_BLUE);
        logo("OUT", cx, 52, Ega.LIGHT_BLUE, Ega.WHITE);

        infoBox("SCORE", Long.toString(score), 78, Ega.LIGHT_GREEN, NUMBER);
        infoBox("CUBES PLAYED", Integer.toString(cubes), 136, Ega.LIGHT_GREEN, NUMBER);
        infoBox("HIGH SCORE", Long.toString(highScore), 304, Ega.LIGHT_GREEN, NUMBER);
        infoBox("PIT", setup.dimensions(), 362, Ega.LIGHT_RED, NUMBER);
        infoBox("BLOCK SET", setup.blockSet().name(), 420, Ega.BROWN.brighter(), MEDIUM);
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
        final var x = PIT_X + (PIT_SIZE - w) / 2;
        final var y = PIT_Y + (PIT_SIZE - h) / 2;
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
