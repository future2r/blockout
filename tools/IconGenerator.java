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

    /// The motif. The pit is projected like in the game: a point at depth `z` (0 = rim) lies
    /// `1 / (1 + c z)` times as far from the centre as on the rim.
    private static void draw(final Graphics2D g, final int size) {
        final var small = size <= 24;
        final var medium = size <= 48;

        final var inset = size * 0.02;
        final var corner = size * 0.22;
        g.setColor(BLACK);
        g.fill(new RoundRectangle2D.Double(inset, inset, size - 2 * inset, size - 2 * inset, corner, corner));

        // Pit: cells x cells floor, depth layers, the floor shrunk to `floor` of the rim
        final var cells = medium ? 3 : 5;
        final var depth = small ? 1 : medium ? 2 : 5;
        final var floor = small ? 0.45 : medium ? 0.4 : 0.36;
        final var c = (1 / floor - 1) / depth;
        final var centre = size / 2.0;
        final var half = size * (small ? 0.40 : 0.39);
        final Projection p = (x, y, z) -> {
            final var f = half / (1 + c * z);
            return new double[] {centre + (2 * x / cells - 1) * f, centre + (2 * y / cells - 1) * f};
        };

        final var line = (float) Math.max(1.0, small ? size / 13.0 : medium ? size / 26.0 : size / 110.0);
        g.setStroke(new BasicStroke(line, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(GREEN);
        if (!small) {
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

        // The block: an L of cubes against the left wall, below the rim; the side faces turned towards the
        // viewer first, then the top faces. Black edges as in the game, except in small icons.
        final var y0 = (cells - 2) / 2;
        final var block = List.of(List.of(0, y0), List.of(0, y0 + 1), List.of(0, y0 + 2),
                List.of(1, y0 + 2));
        final var top = small ? 0.3 : medium ? 0.5 : 1.0;
        final var bottom = top + (small ? 0.5 : medium ? 0.8 : 1.0);
        final var middle = cells / 2.0;
        g.setStroke(new BasicStroke(small ? 0 : (float) Math.max(1.0, line * 0.7), BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        for (final var cube : block) {
            final int x = cube.get(0);
            final int y = cube.get(1);
            if (x > middle && !block.contains(List.of(x - 1, y))) {
                face(g, RED, p.at(x, y, top), p.at(x, y + 1, top), p.at(x, y + 1, bottom), p.at(x, y, bottom));
            }
            if (x + 1 < middle && !block.contains(List.of(x + 1, y))) {
                face(g, RED, p.at(x + 1, y, top), p.at(x + 1, y + 1, top), p.at(x + 1, y + 1, bottom),
                        p.at(x + 1, y, bottom));
            }
            if (y > middle && !block.contains(List.of(x, y - 1))) {
                face(g, RED, p.at(x, y, top), p.at(x + 1, y, top), p.at(x + 1, y, bottom), p.at(x, y, bottom));
            }
            if (y + 1 < middle && !block.contains(List.of(x, y + 1))) {
                face(g, RED, p.at(x, y + 1, top), p.at(x + 1, y + 1, top), p.at(x + 1, y + 1, bottom),
                        p.at(x, y + 1, bottom));
            }
        }
        for (final var cube : block) {
            final int x = cube.get(0);
            final int y = cube.get(1);
            face(g, LIGHT_RED, p.at(x, y, top), p.at(x + 1, y, top), p.at(x + 1, y + 1, top), p.at(x, y + 1, top));
        }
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
