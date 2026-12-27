package name.ulbricht.blockout;

import java.util.Arrays;
import java.util.List;

/// The 41 blocks of the game, with scores measured from the original.
final class PolyCubes {

    // Each line: score when dropped from the top, score when not dropped, part of FLAT, part of BASIC, cells;
    // the comment is the index in the list
    static final List<PolyCube> ALL = List.of(
        p(156, 14, true, false, new int[][] {{0, 0, 0}}), // 0
        p(156, 14, true, false, new int[][] {{0, 0, 0}, {0, 1, 0}}), // 1
        p(307, 27, true, false, new int[][] {{0, 0, 0}, {0, 1, 0}, {0, 2, 0}}), // 2
        p(307, 27, false, false, new int[][] {{0, 0, 0}, {0, 1, 0}, {0, 2, 0}, {0, 3, 0}}), // 3
        p(624, 53, false, false, new int[][] {{0, 0, 0}, {0, 1, 0}, {0, 2, 0}, {0, 3, 0}, {0, 4, 0}}), // 4
        p(307, 27, true, true, new int[][] {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}}), // 5
        p(156, 14, true, false, new int[][] {{0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {1, 1, 0}}), // 6
        p(461, 40, true, true, new int[][] {{0, 0, 0}, {1, 0, 0}, {2, 0, 0}, {1, 1, 0}}), // 7
        p(461, 40, true, true, new int[][] {{1, 0, 0}, {2, 0, 0}, {0, 1, 0}, {1, 1, 0}}), // 8
        p(307, 27, true, true, new int[][] {{0, 0, 0}, {1, 0, 0}, {2, 0, 0}, {2, 1, 0}}), // 9
        p(921, 79, false, false, new int[][] {{0, 0, 0}, {1, 0, 0}, {2, 0, 0}, {2, 1, 0}, {2, 2, 0}}), // 10
        p(921, 79, false, false, new int[][] {{2, 0, 0}, {0, 1, 0}, {1, 1, 0}, {2, 1, 0}, {2, 2, 0}}), // 11
        p(921, 79, false, false, new int[][] {{2, 0, 0}, {0, 1, 0}, {1, 1, 0}, {2, 1, 0}, {1, 2, 0}}), // 12
        p(921, 79, false, false, new int[][] {{1, 0, 0}, {2, 0, 0}, {1, 1, 0}, {0, 2, 0}, {1, 2, 0}}), // 13
        p(780, 66, false, false, new int[][] {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {2, 1, 0}, {2, 2, 0}}), // 14
        p(780, 66, false, false, new int[][] {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {1, 2, 0}, {1, 3, 0}}), // 15
        p(921, 79, false, false, new int[][] {{1, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 2, 0}, {1, 3, 0}}), // 16
        p(1248, 105, false, false, new int[][] {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {1, 2, 0}, {0, 2, 0}}), // 17
        p(461, 40, false, false, new int[][] {{0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 2, 0}}), // 18
        p(921, 79, false, false, new int[][] {{1, 0, 0}, {1, 1, 0}, {0, 1, 0}, {0, 2, 0}, {0, 3, 0}}), // 19
        p(1402, 118, false, false, new int[][] {{1, 0, 0}, {0, 1, 0}, {1, 1, 0}, {2, 1, 0}, {1, 2, 0}}), // 20
        p(1379, 131, false, false, new int[][] {{0, 0, 0}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {1, 2, 1}}), // 21
        p(1379, 131, false, false, new int[][] {{1, 0, 0}, {0, 0, 1}, {1, 0, 1}, {0, 1, 1}, {0, 2, 1}}), // 22
        p(965, 92, false, false, new int[][] {{0, 1, 0}, {0, 1, 1}, {1, 0, 1}, {1, 1, 1}, {1, 2, 1}}), // 23
        p(965, 92, false, false, new int[][] {{1, 1, 0}, {1, 0, 1}, {1, 1, 1}, {1, 2, 1}, {0, 2, 1}}), // 24
        p(965, 92, false, false, new int[][] {{1, 1, 0}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {1, 2, 1}}), // 25
        p(1379, 131, false, false, new int[][] {{1, 0, 0}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}, {0, 2, 1}}), // 26
        p(1379, 131, false, false, new int[][] {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {1, 1, 1}, {1, 2, 1}}), // 27
        p(1103, 105, false, false, new int[][] {{1, 1, 0}, {1, 2, 0}, {0, 0, 1}, {0, 1, 1}, {1, 1, 1}}), // 28
        p(1103, 105, false, false, new int[][] {{0, 1, 0}, {0, 2, 0}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}}), // 29
        p(1379, 131, false, false, new int[][] {{1, 0, 0}, {1, 0, 1}, {1, 1, 1}, {1, 2, 1}, {0, 2, 1}}), // 30
        p(1379, 131, false, false, new int[][] {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 2, 1}, {1, 2, 1}}), // 31
        p(552, 53, false, true, new int[][] {{1, 0, 0}, {1, 0, 1}, {0, 0, 1}, {0, 1, 1}}), // 32
        p(552, 53, false, true, new int[][] {{1, 0, 0}, {1, 0, 1}, {0, 1, 1}, {1, 1, 1}}), // 33
        p(552, 53, false, true, new int[][] {{1, 0, 0}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}}), // 34
        p(827, 79, false, false, new int[][] {{1, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 0, 1}, {1, 2, 1}}), // 35
        p(461, 40, false, false, new int[][] {{1, 0, 0}, {0, 0, 1}, {1, 0, 1}, {0, 1, 1}, {1, 1, 1}}), // 36
        p(1103, 105, false, false, new int[][] {{1, 0, 0}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {1, 2, 1}}), // 37
        p(1103, 105, false, false, new int[][] {{1, 0, 0}, {1, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 2, 1}}), // 38
        p(1103, 105, false, false, new int[][] {{1, 1, 0}, {1, 2, 0}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}}), // 39
        p(1379, 131, false, false, new int[][] {{0, 0, 0}, {1, 1, 0}, {0, 0, 1}, {0, 1, 1}, {1, 1, 1}})  // 40
    );

    private PolyCubes() {
    }

    private static PolyCube p(final int high, final int low, final boolean flat, final boolean basic,
            final int[][] cubes) {
        final var cells = Arrays.stream(cubes).map(c -> new Point(c[0], c[1], c[2])).toList();
        return new PolyCube(cells, high, low, flat, basic);
    }
}
