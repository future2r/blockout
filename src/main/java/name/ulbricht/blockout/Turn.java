package name.ulbricht.blockout;

/// The rotation of the block and its turn animation. The rules turn the block at once by a quarter;
/// the rotation shown follows. A blocked turn swings a bit and comes back.
final class Turn {

    private static final double SWING_ANGLE = Math.PI / 5;

    /// The rotation used by the rules.
    private Rot rotation = Rot.IDENTITY;

    // Running animation: it turns by `quarter` (null = no animation), starting from `shownBefore`
    private Rot quarter;
    private Rot shownBefore = Rot.IDENTITY;
    private boolean blocked;
    private double startTime;
    private double angle;

    /// Turns the block by a quarter.
    void start(final Rot newQuarter, final double now) {
        animate(newQuarter, now, false);
        this.rotation = newQuarter.times(this.rotation);
    }

    /// Shows a blocked turn, which leaves the rotation as it is.
    void startBlocked(final Rot newQuarter, final double now) {
        animate(newQuarter, now, true);
    }

    private void animate(final Rot newQuarter, final double now, final boolean isBlocked) {
        this.quarter = newQuarter;
        this.shownBefore = this.rotation;
        this.blocked = isBlocked;
        this.startTime = now;
        this.angle = 0;
    }

    void update(final double now) {
        if (this.quarter == null) {
            return;
        }
        final var progress = (now - this.startTime) / Game.ANIMATION_TIME;
        if (progress > 1) {
            this.quarter = null;
        } else if (this.blocked) {
            this.angle = SWING_ANGLE * Math.sin(progress * Math.PI);
        } else {
            this.angle = Math.PI / 2 * progress;
        }
    }

    /// Whether a turn is running that is not blocked; the next one has to wait for its end.
    boolean isRunning() {
        return this.quarter != null && !this.blocked;
    }

    Rot rotation() {
        return this.rotation;
    }

    /// The rotation shown, row major 3x3.
    double[] shown() {
        return this.quarter == null
                ? this.rotation.toDouble()
                : Rot.multiply(this.quarter.partial(this.angle), this.shownBefore.toDouble());
    }
}
