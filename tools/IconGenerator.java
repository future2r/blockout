import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

/// Draws the application icon: the green wireframe pit seen from above, as in the game, with a
/// red L-shaped block falling into it, on a black rounded square.
///
/// Run from the project root with `java tools/IconGenerator.java`. Every size is drawn on its own
/// with Java2D; small sizes get fewer grid lines and thicker strokes.
public final class IconGenerator {

    private static final Path WINDOW_ICONS = Path.of("src/main/resources/name/ulbricht/blockout/icons");
    private static final Path WINDOWS_ICON = Path.of("src/packaging/windows/blockout.ico");
    private static final Path LINUX_ICON = Path.of("src/packaging/linux/blockout.png");
    private static final Path MACOS_ICON = Path.of("src/packaging/macos/blockout.icns");

    private static final int[] WINDOW_SIZES = {16, 20, 24, 32, 40, 48, 64, 128, 256};
    private static final int[] ICO_SIZES = {16, 20, 24, 32, 40, 48, 64, 256};
    private static final int[] ICNS_SIZES = {16, 32, 64, 128, 256, 512, 1024};
    private static final String[] ICNS_TYPES = {"icp4", "icp5", "icp6", "ic07", "ic08", "ic09", "ic10"};
    private static final int LINUX_SIZE = 256;

    // EGA palette
    private static final Color BLACK = new Color(0x000000);
    private static final Color GREEN = new Color(0x00AA00);
    private static final Color LIGHT_GREEN = new Color(0x55FF55);
    private static final Color RED = new Color(0xAA0000);
    private static final Color LIGHT_RED = new Color(0xFF5555);

    private IconGenerator() {
    }

    /// Writes all icon files; existing files are overwritten.
    ///
    /// @param args not used
    /// @throws IOException if a file cannot be written
    public static void main(final String[] args) throws IOException {
        for (final var size : WINDOW_SIZES) {
            writePng(WINDOW_ICONS.resolve("app-" + size + ".png"), size);
        }
        writeIco(WINDOWS_ICON, ICO_SIZES);
        writePng(LINUX_ICON, LINUX_SIZE);
        writeIcns(MACOS_ICON);
    }

    /// How much detail an icon shows: the smaller the icon, the fewer lines, and the thicker they are.
    ///
    /// @param cells       cells along each side of the pit
    /// @param depth       layers of the pit
    /// @param rim         half the side of the rim, relative to the size of the icon
    /// @param floor       size of the floor relative to the rim
    /// @param grid        whether the floor grid and the lines running down the walls are drawn
    /// @param linesAcross how many line widths fit across the icon
    /// @param blockTop    depth of the top faces of the block
    /// @param blockHeight height of its cubes
    /// @param blockEdges  whether the block has black edges as in the game
    private record Detail(int cells, int depth, double rim, double floor, boolean grid, double linesAcross,
            double blockTop, double blockHeight, boolean blockEdges) {

        private static final Detail SMALL = new Detail(3, 1, 0.40, 0.45, false, 13, 0.3, 0.5, false);
        private static final Detail MEDIUM = new Detail(3, 2, 0.39, 0.4, true, 26, 0.5, 0.8, true);
        private static final Detail LARGE = new Detail(5, 5, 0.39, 0.36, true, 110, 1.0, 1.0, true);

        static Detail of(final int size) {
            if (size <= 24) {
                return SMALL;
            }
            return size <= 48 ? MEDIUM : LARGE;
        }

        float lineWidth(final int size) {
            return (float) Math.max(1.0, size / this.linesAcross);
        }
    }

    /// The motif.
    private static void draw(final Graphics2D g, final int size) {
        final var inset = size * 0.02;
        final var corner = size * 0.22;
        g.setColor(BLACK);
        g.fill(new RoundRectangle2D.Double(inset, inset, size - 2 * inset, size - 2 * inset, corner, corner));

        final var detail = Detail.of(size);
        final var projection = projection(detail, size);
        final var lineWidth = detail.lineWidth(size);
        g.setStroke(roundStroke(lineWidth));
        drawPit(g, projection, detail);
        g.setStroke(roundStroke(detail.blockEdges() ? (float) Math.max(1.0, lineWidth * 0.7) : 0));
        drawBlock(g, projection, detail);
    }

    private static BasicStroke roundStroke(final float width) {
        return new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    /// The pit is projected like in the game: a point at depth `z` (0 = rim) lies `1 / (1 + c z)`
    /// times as far from the centre as on the rim.
    private static Projection projection(final Detail detail, final int size) {
        final var c = (1 / detail.floor() - 1) / detail.depth();
        final var centre = size / 2.0;
        final var half = size * detail.rim();
        return (x, y, z) -> {
            final var f = half / (1 + c * z);
            return new double[] {
                centre + (2 * x / detail.cells() - 1) * f,
                centre + (2 * y / detail.cells() - 1) * f
            };
        };
    }

    private static void drawPit(final Graphics2D g, final Projection p, final Detail detail) {
        final var cells = detail.cells();
        final var depth = detail.depth();
        g.setColor(GREEN);
        if (detail.grid()) {
            // Floor grid and the lines running down the walls
            for (var i = 1; i < cells; i++) {
                line(g, p, i, 0, depth, i, cells, depth);
                line(g, p, 0, i, depth, cells, i, depth);
                line(g, p, i, 0, 0, i, 0, depth);
                line(g, p, i, cells, 0, i, cells, depth);
                line(g, p, 0, i, 0, 0, i, depth);
                line(g, p, cells, i, 0, cells, i, depth);
            }
        }
        // One ring per layer, the floor, and the corner lines
        for (var z = 1; z <= depth; z++) {
            ring(g, p, cells, z);
        }
        line(g, p, 0, 0, 0, 0, 0, depth);
        line(g, p, cells, 0, 0, cells, 0, depth);
        line(g, p, 0, cells, 0, 0, cells, depth);
        line(g, p, cells, cells, 0, cells, cells, depth);
        g.setColor(LIGHT_GREEN);
        ring(g, p, cells, 0);
    }

    /// The block: an L of cubes against the left wall, below the rim; the side faces turned towards the
    /// viewer first, then the top faces.
    private static void drawBlock(final Graphics2D g, final Projection p, final Detail detail) {
        final var firstRow = (detail.cells() - 2) / 2;
        final var block = List.of(new Cube(0, firstRow), new Cube(0, firstRow + 1), new Cube(0, firstRow + 2),
                new Cube(1, firstRow + 2));
        final var top = detail.blockTop();
        final var bottom = top + detail.blockHeight();
        final var middle = detail.cells() / 2.0;
        for (final var cube : block) {
            final var x = cube.x();
            final var y = cube.y();
            if (x > middle && !block.contains(new Cube(x - 1, y))) {
                sideFace(g, p, x, y, x, y + 1, top, bottom);
            }
            if (x + 1 < middle && !block.contains(new Cube(x + 1, y))) {
                sideFace(g, p, x + 1, y, x + 1, y + 1, top, bottom);
            }
            if (y > middle && !block.contains(new Cube(x, y - 1))) {
                sideFace(g, p, x, y, x + 1, y, top, bottom);
            }
            if (y + 1 < middle && !block.contains(new Cube(x, y + 1))) {
                sideFace(g, p, x, y + 1, x + 1, y + 1, top, bottom);
            }
        }
        for (final var cube : block) {
            final var x = cube.x();
            final var y = cube.y();
            face(g, LIGHT_RED, p.at(x, y, top), p.at(x + 1, y, top), p.at(x + 1, y + 1, top), p.at(x, y + 1, top));
        }
    }

    /// A cube of the block, seen from above.
    private record Cube(int x, int y) {
    }

    /// The side face below the line from (x1, y1) to (x2, y2).
    private static void sideFace(final Graphics2D g, final Projection p, final int x1, final int y1, final int x2,
            final int y2, final double top, final double bottom) {
        face(g, RED, p.at(x1, y1, top), p.at(x2, y2, top), p.at(x2, y2, bottom), p.at(x1, y1, bottom));
    }

    /// Maps a point of the pit (grid units, depth 0 = rim) to the image.
    @FunctionalInterface
    private interface Projection {
        double[] at(double x, double y, double z);
    }

    private static void line(final Graphics2D g, final Projection p, final double x1, final double y1,
            final double z1, final double x2, final double y2, final double z2) {
        final var a = p.at(x1, y1, z1);
        final var b = p.at(x2, y2, z2);
        g.draw(new Line2D.Double(a[0], a[1], b[0], b[1]));
    }

    private static void ring(final Graphics2D g, final Projection p, final int cells, final double z) {
        line(g, p, 0, 0, z, cells, 0, z);
        line(g, p, cells, 0, z, cells, cells, z);
        line(g, p, cells, cells, z, 0, cells, z);
        line(g, p, 0, cells, z, 0, 0, z);
    }

    /// Fills a quadrilateral and outlines it in black, like the landed cubes in the game.
    private static void face(final Graphics2D g, final Color color, final double[]... corners) {
        final var path = new Path2D.Double();
        path.moveTo(corners[0][0], corners[0][1]);
        for (var i = 1; i < corners.length; i++) {
            path.lineTo(corners[i][0], corners[i][1]);
        }
        path.closePath();
        g.setColor(color);
        g.fill(path);
        if (((BasicStroke) g.getStroke()).getLineWidth() > 0) {
            g.setColor(BLACK);
            g.draw(path);
        }
    }

    private static byte[] render(final int size) throws IOException {
        final var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        final var g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        draw(g, size);
        g.dispose();
        final var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }

    private static void writePng(final Path file, final int size) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, render(size));
    }

    /// Writes a Windows icon whose entries are PNG images (supported since Windows Vista).
    private static void writeIco(final Path file, final int... sizes) throws IOException {
        final var pngs = new ArrayList<byte[]>();
        for (final var size : sizes) {
            pngs.add(render(size));
        }
        final var headerSize = 6 + 16 * sizes.length;
        final var total = headerSize + pngs.stream().mapToInt(png -> png.length).sum();
        final var buffer = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putShort((short) 0).putShort((short) 1).putShort((short) sizes.length);
        var offset = headerSize;
        for (var i = 0; i < sizes.length; i++) {
            final var dimension = (byte) (sizes[i] >= 256 ? 0 : sizes[i]);
            buffer.put(dimension).put(dimension).put((byte) 0).put((byte) 0);
            buffer.putShort((short) 1).putShort((short) 32);
            buffer.putInt(pngs.get(i).length).putInt(offset);
            offset += pngs.get(i).length;
        }
        pngs.forEach(buffer::put);
        Files.createDirectories(file.getParent());
        Files.write(file, buffer.array());
    }

    /// Writes a macOS icon whose entries are PNG images.
    private static void writeIcns(final Path file) throws IOException {
        final var entries = new ByteArrayOutputStream();
        for (var i = 0; i < ICNS_SIZES.length; i++) {
            final var png = render(ICNS_SIZES[i]);
            entries.write(ICNS_TYPES[i].getBytes(StandardCharsets.US_ASCII));
            entries.write(ByteBuffer.allocate(4).putInt(8 + png.length).array());
            entries.write(png);
        }
        final var icns = new ByteArrayOutputStream();
        icns.write("icns".getBytes(StandardCharsets.US_ASCII));
        icns.write(ByteBuffer.allocate(4).putInt(8 + entries.size()).array());
        entries.writeTo(icns);
        Files.createDirectories(file.getParent());
        Files.write(file, icns.toByteArray());
    }
}
