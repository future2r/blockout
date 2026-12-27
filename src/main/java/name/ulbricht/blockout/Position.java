package name.ulbricht.blockout;

/// A position in pit coordinates that may lie between the lattice points, e.g. during an animation.
///
/// @param x grows to the left on screen
/// @param y grows upwards on screen
/// @param z grows into the pit
record Position(double x, double y, double z) {

    static Position of(final Point p) {
        return new Position(p.x(), p.y(), p.z());
    }

    Position plus(final Position o) {
        return new Position(this.x + o.x, this.y + o.y, this.z + o.z);
    }

    /// The position on the way to `target`: this one at progress 0, the target at progress 1.
    Position towards(final Position target, final double progress) {
        return new Position(
                this.x + (target.x - this.x) * progress,
                this.y + (target.y - this.y) * progress,
                this.z + (target.z - this.z) * progress);
    }
}
