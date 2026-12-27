package name.ulbricht.blockout;

/// The position at which the block is shown. The rules move the block at once from cell to cell;
/// the shown position follows at a steady speed.
final class Slide {

    private Position from;
    private Position to;
    private Position shown;
    private double startTime;

    /// Shows the block at rest.
    Slide(final Point at) {
        this.shown = Position.of(at);
        this.from = this.shown;
        this.to = this.shown;
    }

    /// Starts to slide from the position shown to `target`.
    void start(final Point target, final double now) {
        this.from = this.shown;
        this.to = Position.of(target);
        this.startTime = now;
    }

    /// Advances the shown position of a slide that takes `duration` seconds and returns whether
    /// it has reached the target.
    boolean update(final double now, final double duration) {
        final var progress = (now - this.startTime) / duration;
        final var arrived = progress > 1;
        this.shown = arrived ? this.to : this.from.towards(this.to, progress);
        return arrived;
    }

    Position shown() {
        return this.shown;
    }
}
