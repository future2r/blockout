package name.ulbricht.blockout;

import java.util.Arrays;

/// Exact rotation by quarter turns, as a row major 3x3 matrix applied as `M * v`.
///
/// The record compares the matrix contents, so equal rotations are equal objects.
record Rot(int[] m) {

    static final Rot IDENTITY = new Rot(new int[] {1, 0, 0, 0, 1, 0, 0, 0, 1});

    // Quarter turns around the pit axes, as defined by the original game
    static final Rot OX = new Rot(new int[] {1, 0, 0, 0, 0, -1, 0, 1, 0});
    static final Rot OY = new Rot(new int[] {0, 0, -1, 0, 1, 0, 1, 0, 0});
    static final Rot OZ = new Rot(new int[] {0, -1, 0, 1, 0, 0, 0, 0, 1});
    static final Rot NOX = new Rot(new int[] {1, 0, 0, 0, 0, 1, 0, -1, 0});
    static final Rot NOY = new Rot(new int[] {0, 0, 1, 0, 1, 0, -1, 0, 0});
    static final Rot NOZ = new Rot(new int[] {0, 1, 0, -1, 0, 0, 0, 0, 1});

    Rot {
        m = m.clone();
    }

    @Override
    public int[] m() {
        return this.m.clone();
    }

    /// Returns `this * other`, i.e. `other` is applied first.
    Rot times(final Rot other) {
        final var r = multiply(toDouble(), other.toDouble());
        final var exact = new int[9];
        for (var i = 0; i < 9; i++) {
            exact[i] = (int) Math.round(r[i]);
        }
        return new Rot(exact);
    }

    int get(final int row, final int col) {
        return this.m[row * 3 + col];
    }

    /// Applies the rotation to a vector.
    Point apply(final Point v) {
        return new Point(
                this.m[0] * v.x() + this.m[1] * v.y() + this.m[2] * v.z(),
                this.m[3] * v.x() + this.m[4] * v.y() + this.m[5] * v.z(),
                this.m[6] * v.x() + this.m[7] * v.y() + this.m[8] * v.z());
    }

    double[] toDouble() {
        final var d = new double[9];
        for (var i = 0; i < 9; i++) {
            d[i] = this.m[i];
        }
        return d;
    }

    /// Part of this quarter turn: the rotation by `angle` radians around the same axis
    /// (Rodrigues' formula with the axis taken from the antisymmetric part of the matrix).
    /// An angle of π/2 gives this rotation again.
    double[] partial(final double angle) {
        final var k = new double[9];
        for (var i = 0; i < 3; i++) {
            for (var j = 0; j < 3; j++) {
                k[i * 3 + j] = (get(i, j) - get(j, i)) / 2.0;
            }
        }
        final var k2 = multiply(k, k);
        final var s = Math.sin(angle);
        final var c = 1 - Math.cos(angle);
        final var r = new double[9];
        for (var i = 0; i < 9; i++) {
            r[i] = (i % 4 == 0 ? 1 : 0) + s * k[i] + c * k2[i];
        }
        return r;
    }

    /// Product `a * b` of two row major 3x3 matrices.
    static double[] multiply(final double[] a, final double[] b) {
        final var r = new double[9];
        for (var i = 0; i < 3; i++) {
            for (var j = 0; j < 3; j++) {
                double s = 0;
                for (var k = 0; k < 3; k++) {
                    s += a[i * 3 + k] * b[k * 3 + j];
                }
                r[i * 3 + j] = s;
            }
        }
        return r;
    }

    @Override
    public boolean equals(final Object o) {
        return o instanceof Rot(final var other) && Arrays.equals(this.m, other);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(this.m);
    }

    @Override
    public String toString() {
        return "Rot" + Arrays.toString(this.m);
    }
}
