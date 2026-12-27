package name.ulbricht.blockout;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/// Game rules and block kinematics. Timing, scoring and the rotation behaviour follow the
/// original game as measured and documented by BlockOut II. All times are in seconds.
///
/// The fields `dropPos` and `cursorPos` keep the names used there.
final class Game {

    enum State { PLAYING, PAUSED, OVER }

    /// Player commands. A move or turn that arrives during a drop waits until the drop has
    /// ended. Commands still pending when the game is paused or the next block appears are
    /// discarded, and a drop request that cannot run right away is ignored.
    enum Action {
        // Moves, in the order they are handled
        UP(0, 1), DOWN(0, -1), LEFT(1, 0), RIGHT(-1, 0),
        UP_LEFT(1, 1), UP_RIGHT(-1, 1), DOWN_LEFT(1, -1), DOWN_RIGHT(-1, -1),
        DROP,
        // Turns, in the order they are handled
        ROT_Z(Rot.OZ), ROT_Y(Rot.OY), ROT_X(Rot.OX), ROT_NZ(Rot.NOZ), ROT_NY(Rot.NOY), ROT_NX(Rot.NOX),
        PAUSE;

        private final int dx;
        private final int dy;
        private final Rot turn;

        Action() {
            this(0, 0, null);
        }

        Action(final int dx, final int dy) {
            this(dx, dy, null);
        }

        Action(final Rot turn) {
            this(0, 0, turn);
        }

        Action(final int dx, final int dy, final Rot turn) {
            this.dx = dx;
            this.dy = dy;
            this.turn = turn;
        }

        int dx() {
            return this.dx;
        }

        int dy() {
            return this.dy;
        }

        /// The quarter turn of a turn command, `null` otherwise.
        Rot turn() {
            return this.turn;
        }

        boolean isMove() {
            return this.dx != 0 || this.dy != 0;
        }
    }

    enum Sound { HIT, LAYER, EMPTY_PIT, LEVEL_UP, GAME_OVER }

    /// What the current block does.
    private enum Phase {
        /// Falls step by step; only now it takes commands.
        FALLING,
        /// Slides down to the place where it lands.
        DROPPING,
        /// Has landed and is about to lock (the "red mode" of BlockOut II).
        LANDED
    }

    /// The spark shown at the cell where a turn was blocked.
    private record Spark(Point cell, double startTime) {
    }

    static final double STEP_TIME_BASE = 5.51;
    static final double STEP_TIME_LEVEL_FACTOR = 0.64;
    static final double DROP_TIME = 0.16;
    static final double SPARK_TIME = 0.5;
    static final double LOCK_TIME = 0.05;
    static final double ANIMATION_TIME = 0.1;
    /// Time left for a waiting command after a drop, before the next gravity step.
    private static final double COMMAND_TIME = 0.1;
    static final int MAX_LEVEL = 10;

    private final Setup setup;
    private final Pit pit;
    private final List<PolyCube> possible;
    private final RandomGenerator random;
    private final Consumer<Sound> sounds;
    private final Set<Action> pending = EnumSet.noneOf(Action.class);

    private State state = State.PLAYING;
    private int level;
    private long score;
    private int cubesPlayed;
    private double stepTime;
    private final int cubesPerLevel;

    // Game clock: it stands still during a pause
    private double now;
    private double pausedTime;

    // Current block: position and rotation used by the rules, and their animations
    private PolyCube piece;
    private Point pos;
    private Slide slide;
    private Turn turn;
    private Spark spark;

    private Phase phase;
    private double landedTime;
    /// The block was dropped, which raises its score.
    private boolean dropped;
    /// `depth - 1` minus the gravity steps taken, see [Scoring.Landing].
    private int dropPos;
    /// A move or turn was requested during the drop.
    private boolean commandWaiting;

    // Gravity: the first step starts with the first update after the block has appeared
    private boolean stepStarted;
    private double stepStartTime;
    /// The layer gravity has reached. The block falls only when it is completely above it, so a
    /// block that a turn has brought further down waits.
    private int cursorPos;

    Game(final Setup setup, final int startLevel, final RandomGenerator random, final Consumer<Sound> sounds,
            final double now) {
        this.setup = setup;
        this.pit = new Pit(setup.width(), setup.height(), setup.depth());
        this.random = random;
        this.sounds = sounds;
        this.now = now;
        this.level = Math.clamp(startLevel, 0, MAX_LEVEL);
        this.stepTime = STEP_TIME_BASE * Math.pow(STEP_TIME_LEVEL_FACTOR, this.level);
        this.cubesPerLevel = (setup.width() + setup.height()) * 15;
        final var shorterSide = Math.min(setup.width(), setup.height());
        this.possible = PolyCubes.ALL.stream()
                .filter(p -> setup.blockSet().contains(p) && p.maxDim() <= shorterSide)
                .toList();
        newPiece();
    }

    // ------------------------------------------------------------------ state

    Setup setup() {
        return this.setup;
    }

    Pit pit() {
        return this.pit;
    }

    State state() {
        return this.state;
    }

    int level() {
        return this.level;
    }

    long score() {
        return this.score;
    }

    int cubesPlayed() {
        return this.cubesPlayed;
    }

    PolyCube piece() {
        return this.piece;
    }

    /// Block position (in cells), including the running move animation.
    Position piecePosition() {
        return this.slide.shown();
    }

    /// Block rotation including the running turn animation, row major 3x3.
    double[] pieceRotation() {
        return this.turn.shown();
    }

    /// The pit cells the block occupies, once a running turn has finished.
    List<Point> pieceCells() {
        return this.piece.cellsAt(this.turn.rotation(), this.pos);
    }

    /// Spark progress 0..1, or a negative value if no spark is shown. It stands still during a pause.
    double sparkProgress() {
        return this.spark == null ? -1 : (this.now - this.spark.startTime()) / SPARK_TIME;
    }

    /// The cell of the spark, or `null` if no spark is shown.
    Point sparkCell() {
        return this.spark == null ? null : this.spark.cell();
    }

    // ---------------------------------------------------------------- control

    void press(final Action action) {
        this.pending.add(action);
    }

    /// Ends the game immediately (Esc).
    void abort() {
        if (this.state != State.OVER) {
            gameOver();
        }
    }

    private void gameOver() {
        this.state = State.OVER;
        this.sounds.accept(Sound.GAME_OVER);
    }

    void update(final double time) {
        advanceClock(time);
        handleKeys();
        if (this.state != State.PLAYING) {
            return;
        }
        this.turn.update(this.now);
        if (this.phase == Phase.DROPPING) {
            animateDrop();
        } else {
            this.slide.update(this.now, ANIMATION_TIME);
        }
        if (this.phase != Phase.LANDED) {
            gravityStep();
        }
        if (sparkProgress() >= 1) {
            this.spark = null;
        }
        if (this.phase == Phase.LANDED && this.now - this.landedTime > LOCK_TIME) {
            lockPiece();
            newPiece();
        }
    }

    private void advanceClock(final double time) {
        if (this.state == State.PAUSED) {
            this.pausedTime = time - this.now;
        } else {
            this.now = time - this.pausedTime;
        }
    }

    private void animateDrop() {
        final var arrived = this.slide.update(this.now, DROP_TIME);
        // Gravity waits during the drop
        startStep(this.now);
        if (!arrived) {
            return;
        }
        if (this.commandWaiting) {
            this.commandWaiting = false;
            this.phase = Phase.FALLING;
            startStep(this.now - this.stepTime + COMMAND_TIME);
        } else {
            land();
        }
    }

    private void gravityStep() {
        if (!this.stepStarted) {
            startStep(this.now);
        } else if (this.now - this.stepStartTime > this.stepTime) {
            startStep(this.now);
            this.cursorPos++;
            this.dropPos--;
            if (isAboveCursor()) {
                fallOneLayer();
            }
        }
    }

    private void startStep(final double time) {
        this.stepStarted = true;
        this.stepStartTime = time;
    }

    private void fallOneLayer() {
        final var below = this.pos.plus(Point.Z);
        if (overlaps(this.turn.rotation(), below)) {
            land();
        } else {
            moveTo(below);
        }
    }

    private void land() {
        this.phase = Phase.LANDED;
        this.landedTime = this.now;
    }

    // --------------------------------------------------------------- commands

    private void handleKeys() {
        if (this.pending.remove(Action.PAUSE)) {
            togglePause();
        }
        if (this.state != State.PLAYING) {
            this.pending.clear();
            return;
        }
        for (final var action : Action.values()) {
            if (action.isMove() && takeCommand(action)) {
                translate(action.dx(), action.dy());
            }
        }
        if (this.pending.remove(Action.DROP) && this.phase == Phase.FALLING) {
            drop();
        }
        for (final var action : Action.values()) {
            if (action.turn() != null && takeCommand(action)) {
                rotate(action.turn());
            }
        }
    }

    private void togglePause() {
        if (this.state == State.PLAYING) {
            this.state = State.PAUSED;
        } else if (this.state == State.PAUSED) {
            this.state = State.PLAYING;
        }
    }

    /// Takes a move or turn from the pending actions if it is there and can run now. Otherwise it
    /// stays pending.
    private boolean takeCommand(final Action action) {
        if (!this.pending.contains(action)) {
            return false;
        }
        if (this.phase == Phase.DROPPING) {
            this.commandWaiting = true;
        }
        final var waitsForTurn = action.turn() != null && this.turn.isRunning();
        if (this.phase != Phase.FALLING || waitsForTurn) {
            return false;
        }
        this.pending.remove(action);
        return true;
    }

    private void translate(final int dx, final int dy) {
        final var diagonal = dx != 0 && dy != 0;
        final var target = this.pos.plus(dx, dy, 0);
        // A blocked diagonal move slides along the wall
        final var targets = diagonal
                ? List.of(target, this.pos.plus(dx, 0, 0), this.pos.plus(0, dy, 0))
                : List.of(target);
        targets.stream()
                .filter(to -> !overlaps(this.turn.rotation(), to))
                .findFirst()
                .ifPresent(this::moveTo);
    }

    private void drop() {
        this.phase = Phase.DROPPING;
        this.dropped = true;
        var to = this.pos;
        while (!overlaps(this.turn.rotation(), to.plus(Point.Z))) {
            to = to.plus(Point.Z);
        }
        moveTo(to);
        this.cursorPos = pieceCells().stream().mapToInt(Point::z).max().orElseThrow();
    }

    private void rotate(final Rot quarter) {
        final var turned = quarter.times(this.turn.rotation());
        final var overlap = overlap(turned, this.pos);
        // A block that would stick out of the pit moves back into it while it turns
        final var kicked = this.pos.plus(overlap.back());
        if (!overlap.blocked()) {
            this.turn.start(quarter, this.now);
        } else if (!overlaps(turned, kicked)) {
            this.turn.start(quarter, this.now);
            moveTo(kicked);
        } else {
            this.turn.startBlocked(quarter, this.now);
            this.spark = new Spark(overlap.cell(), this.now);
            this.sounds.accept(Sound.HIT);
        }
    }

    /// Moves the block and starts the animation towards the new position.
    private void moveTo(final Point to) {
        this.pos = to;
        this.slide.start(to, this.now);
    }

    /// True when every cube of the block is above the gravity cursor.
    private boolean isAboveCursor() {
        return pieceCells().stream().allMatch(c -> c.z() < this.cursorPos);
    }

    // ------------------------------------------------------------- next block

    /// Makes the block a part of the pit and counts it.
    private void lockPiece() {
        for (final var c : pieceCells()) {
            this.pit.set(c, true);
        }
        final var layers = this.pit.removeFullLayers();
        final var pitEmpty = this.pit.isEmpty();
        if (layers > 0) {
            this.sounds.accept(pitEmpty ? Sound.EMPTY_PIT : Sound.LAYER);
        }
        final var scoredDropPos = this.dropped ? Math.max(0, this.dropPos) : 0;
        this.score += Scoring.score(this.setup, this.level, this.piece,
                new Scoring.Landing(scoredDropPos, layers, pitEmpty));
        this.cubesPlayed += this.piece.size();
        if (this.level < MAX_LEVEL && this.cubesPlayed >= this.cubesPerLevel * (this.level + 1)) {
            this.level++;
            this.stepTime *= STEP_TIME_LEVEL_FACTOR;
            this.sounds.accept(Sound.LEVEL_UP);
        }
    }

    private void newPiece() {
        this.piece = this.possible.get(this.random.nextInt(this.possible.size()));
        // New blocks appear in the bottom left corner
        this.pos = new Point(this.pit.width() - this.piece.width(), 0, 0);
        this.slide = new Slide(this.pos);
        this.turn = new Turn();

        this.pending.clear();
        this.phase = Phase.FALLING;
        this.dropped = false;
        this.dropPos = this.pit.depth() - 1;
        this.commandWaiting = false;
        this.stepStarted = false;
        this.cursorPos = 0;

        if (overlaps(this.turn.rotation(), this.pos)) {
            gameOver();
        }
    }

    // --------------------------------------------------------------- geometry

    /// Result of placing the block.
    ///
    /// @param back the largest offset back into the pit per axis
    /// @param cell the last colliding cell, `null` if the block fits
    private record Overlap(Point back, Point cell) {

        boolean blocked() {
            return this.cell != null;
        }
    }

    private boolean overlaps(final Rot rot, final Point at) {
        return overlap(rot, at).blocked();
    }

    private Overlap overlap(final Rot rot, final Point at) {
        var back = new Point(0, 0, 0);
        Point cell = null;
        for (final var c : this.piece.cellsAt(rot, at)) {
            if (this.pit.blocked(c)) {
                cell = c;
            }
            final var o = this.pit.outOfBounds(c);
            back = new Point(larger(back.x(), o.x()), larger(back.y(), o.y()), larger(back.z(), o.z()));
        }
        return new Overlap(back, cell);
    }

    /// The value that is further away from 0.
    private static int larger(final int a, final int b) {
        return Math.abs(b) > Math.abs(a) ? b : a;
    }
}
