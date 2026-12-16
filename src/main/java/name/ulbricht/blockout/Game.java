package name.ulbricht.blockout;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/// Game rules and block kinematics. Timing, scoring and the rotation behaviour follow the
/// original game as measured and documented by BlockOut II. All times are in seconds.
///
/// Field names such as `redMode` or `cursorPos` keep the names used there.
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

    // Score factors measured from the original game
    private static final double[] PIECE_LEVEL_FACTOR = {
        0.066990, 0.139195, 0.219800, 0.308444, 0.403897, 0.507822,
        0.619062, 0.738630, 0.865802, 1.000000, 1.133333
    };
    private static final double[] DEPTH_FACTOR = {
        0, 0, 0, 0, 0, 0,
        1.557692, 1.367521, 1.217949, 1.100427, 1.000000, 0.918803, 0.852564,
        0.788996, 0.737714, 0.691774, 0.651709, 0.614850, 0.583868
    };
    private static final double[] LAYER_LEVEL_FACTOR = {
        0.096478, 0.163873, 0.242913, 0.328261, 0.422329, 0.518394,
        0.630405, 0.747501, 0.867087, 1.000000, 1.131653
    };
    private static final double[] LAYER_COUNT_FACTOR = {
        0, 1.000000, 3.703372, 8.104827, 14.188325, 22.144941
    };

    static final double STEP_TIME_BASE = 5.51;
    static final double STEP_TIME_LEVEL_FACTOR = 0.64;
    static final double DROP_TIME = 0.16;
    static final double SPARK_TIME = 0.5;
    static final double LOCK_TIME = 0.05;
    static final double ANIMATION_TIME = 0.1;
    static final int MAX_LEVEL = 10;

    private final Setup setup;
    private final Pit pit;
    private final List<PolyCube> possible = new ArrayList<>();
    private final RandomGenerator random;
    private final Consumer<Sound> sounds;
    private final Set<Action> pending = EnumSet.noneOf(Action.class);

    private State state = State.PLAYING;
    private int level;
    private long score;
    private int cubesPlayed;
    private double stepTime;
    private final int cubesPerLevel;
    private double now;

    // Current block: logical position and rotation ...
    private PolyCube piece;
    private Point pos;
    private Rot matRot = Rot.IDENTITY;
    private Rot newMatRot = Rot.IDENTITY;
    // ... and the position shown, which follows with an animation
    private double vx;
    private double vy;
    private double vz;
    private double orgX;
    private double orgY;
    private double orgZ;
    private double transX;
    private double transY;
    private double transZ;

    // Running turn animation: the quarter turn, or null; a blocked turn swings back
    private Rot turn;
    private boolean turnBlocked;
    private double turnAngle;

    private double startRotateTime;
    private double startTranslateTime;
    private double startStepTime;
    private double startRedTime;
    private double startPauseTime;
    // redMode: the block has landed and is about to lock
    private boolean stepStarted;
    private boolean dropMode;
    private boolean lastKeyMode;
    private boolean redMode;
    private boolean dropped;
    private int dropPos;
    private int cursorPos;

    // Spark shown where a turn was blocked
    private double startSpark = -1;
    private Point sparkCell;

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
        final var minDim = Math.min(setup.width(), setup.height());
        for (final var p : PolyCubes.ALL) {
            if (setup.blockSet().contains(p) && p.maxDim() <= minDim) {
                this.possible.add(p);
            }
        }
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
    double[] piecePosition() {
        return new double[] {this.vx, this.vy, this.vz};
    }

    /// Block rotation including the running turn animation, row major 3x3.
    double[] pieceRotation() {
        final var animation = this.turn == null ? Rot.IDENTITY.toDouble() : this.turn.partial(this.turnAngle);
        return Rot.multiply(animation, this.matRot.toDouble());
    }

    /// The pit cells the block occupies, once a running turn has finished.
    List<Point> pieceCells() {
        return cubes(this.newMatRot, this.pos);
    }

    /// Spark progress 0..1, or a negative value if no spark is shown. It stands still during a pause.
    double sparkProgress() {
        final var time = this.state == State.PAUSED ? this.startPauseTime : this.now;
        return this.startSpark < 0 ? -1 : (time - this.startSpark) / SPARK_TIME;
    }

    Point sparkCell() {
        return this.sparkCell;
    }

    // ---------------------------------------------------------------- control

    void press(final Action action) {
        this.pending.add(action);
    }

    /// Ends the game immediately (Esc).
    void abort() {
        if (this.state != State.OVER) {
            this.state = State.OVER;
            this.sounds.accept(Sound.GAME_OVER);
        }
    }

    void update(final double time) {
        this.now = time;
        handleKeys();
        if (this.state != State.PLAYING) {
            return;
        }
        animateTurn();
        animateMove();
        if (this.dropMode) {
            animateDrop();
        }
        if (!this.redMode) {
            gravityStep();
        }
        if (this.startSpark >= 0 && this.now - this.startSpark >= SPARK_TIME) {
            this.startSpark = -1;
        }

        // End of move: the block becomes part of the pit
        if (this.redMode && this.now - this.startRedTime > LOCK_TIME) {
            lockPiece();
            newPiece();
        }
    }

    private void animateTurn() {
        this.turnAngle = 0;
        if (this.turn == null) {
            return;
        }
        final var f = (this.now - this.startRotateTime) / ANIMATION_TIME;
        if (f > 1) {
            this.matRot = this.newMatRot;
            this.turn = null;
        } else if (!this.turnBlocked) {
            this.turnAngle = Math.PI / 2 * f;
        } else {
            // Swing a bit and come back
            this.turnAngle = Math.PI / 5 * Math.sin(f * Math.PI);
        }
    }

    private void animateMove() {
        final var f = (this.now - this.startTranslateTime) / ANIMATION_TIME;
        if (f > 1) {
            this.vx = this.pos.x();
            this.vy = this.pos.y();
            this.vz = this.pos.z();
        } else {
            showBetween(f);
        }
    }

    private void animateDrop() {
        final var f = (this.now - this.startTranslateTime) / DROP_TIME;
        this.startStepTime = this.now;
        this.stepStarted = true;
        if (f > 1) {
            this.vz = this.pos.z();
            this.dropMode = false;
            if (!this.lastKeyMode) {
                this.redMode = true;
                this.startRedTime = this.now;
            } else {
                // A move or turn was requested during the drop: leave 100 ms for it
                this.startStepTime = this.now - this.stepTime + 0.1;
                this.lastKeyMode = false;
            }
        } else {
            showBetween(f);
        }
    }

    private void gravityStep() {
        if (!this.stepStarted) {
            this.startStepTime = this.now;
            this.stepStarted = true;
        } else if (this.now - this.startStepTime > this.stepTime) {
            this.startStepTime = this.now;
            this.cursorPos++;
            this.dropPos--;
            if (isAboveCursor()) {
                if (!overlaps(this.newMatRot, this.pos.plus(0, 0, 1))) {
                    moveTo(this.pos.plus(0, 0, 1));
                } else {
                    this.redMode = true;
                    this.startRedTime = this.now;
                }
            }
        }
    }

    private void handleKeys() {
        if (this.pending.remove(Action.PAUSE)) {
            togglePause();
        }
        if (this.state == State.OVER) {
            this.pending.clear();
            return;
        }
        for (final var a : Action.values()) {
            if (a.isMove()) {
                consume(a, () -> translate(a.dx(), a.dy()));
            }
        }
        if (this.pending.remove(Action.DROP)) {
            drop();
        }
        for (final var a : Action.values()) {
            if (a.turn() != null) {
                consume(a, () -> rotate(a.turn()));
            }
        }
    }

    private void togglePause() {
        if (this.state == State.PLAYING) {
            this.state = State.PAUSED;
            this.startPauseTime = this.now;
        } else if (this.state == State.PAUSED) {
            this.state = State.PLAYING;
            final var d = this.now - this.startPauseTime;
            this.startRotateTime += d;
            this.startTranslateTime += d;
            this.startRedTime += d;
            this.startStepTime += d;
            if (this.startSpark >= 0) {
                this.startSpark += d;
            }
        }
    }

    /// Runs the handler of a pending action and keeps the action pending if it returns false.
    private void consume(final Action action, final BooleanSupplier handler) {
        if (this.pending.contains(action) && handler.getAsBoolean()) {
            this.pending.remove(action);
        }
    }

    private boolean translate(final int dx, final int dy) {
        if (this.state != State.PLAYING) {
            return true;
        }
        if (this.dropMode || this.redMode) {
            if (this.dropMode) {
                this.lastKeyMode = true;
            }
            return false;
        }
        // A blocked diagonal move slides along the wall
        final var diagonal = dx != 0 && dy != 0;
        for (final var to : List.of(this.pos.plus(dx, dy, 0), this.pos.plus(dx, 0, 0), this.pos.plus(0, dy, 0))) {
            if (!overlaps(this.newMatRot, to)) {
                moveTo(to);
                break;
            }
            if (!diagonal) {
                break;
            }
        }
        return true;
    }

    private void drop() {
        if (this.state != State.PLAYING || this.dropMode || this.redMode) {
            return;
        }
        this.dropMode = true;
        this.dropped = true;
        var to = this.pos;
        while (!overlaps(this.newMatRot, to.plus(0, 0, 1))) {
            to = to.plus(0, 0, 1);
        }
        this.cursorPos = bottom(to);
        moveTo(to);
    }

    private boolean rotate(final Rot quarter) {
        if (this.state != State.PLAYING) {
            return true;
        }
        if ((this.turn != null && !this.turnBlocked) || this.dropMode || this.redMode) {
            if (this.dropMode) {
                this.lastKeyMode = true;
            }
            return false;
        }
        this.turn = quarter;
        this.turnBlocked = false;
        this.startRotateTime = this.now;
        this.newMatRot = quarter.times(this.matRot);

        final var o = overlap(this.newMatRot, this.pos);
        if (o.blocked) {
            // Try to combine the turn with a move back into the pit
            final var kicked = this.pos.plus(o.back);
            if (overlaps(this.newMatRot, kicked)) {
                this.turnBlocked = true;
                this.newMatRot = this.matRot;
                this.startSpark = this.now;
                this.sparkCell = o.cell;
                this.sounds.accept(Sound.HIT);
            } else {
                moveTo(kicked);
            }
        }
        return true;
    }

    /// Sets the logical position and starts the animation towards it.
    private void moveTo(final Point to) {
        this.pos = to;
        this.startTranslateTime = this.now;
        this.orgX = this.vx;
        this.orgY = this.vy;
        this.orgZ = this.vz;
        this.transX = this.pos.x() - this.vx;
        this.transY = this.pos.y() - this.vy;
        this.transZ = this.pos.z() - this.vz;
    }

    private void showBetween(final double f) {
        this.vx = this.orgX + this.transX * f;
        this.vy = this.orgY + this.transY * f;
        this.vz = this.orgZ + this.transZ * f;
    }

    /// True when every cube of the block is above the gravity cursor.
    private boolean isAboveCursor() {
        return pieceCells().stream().allMatch(c -> c.z() < this.cursorPos);
    }

    private int bottom(final Point at) {
        return cubes(this.newMatRot, at).stream().mapToInt(Point::z).max().orElse(0);
    }

    private void lockPiece() {
        for (final var c : pieceCells()) {
            this.pit.set(c, true);
        }
        final var layers = this.pit.removeFullLayers();
        final var pitEmpty = this.pit.isEmpty();
        if (layers > 0) {
            this.sounds.accept(pitEmpty ? Sound.EMPTY_PIT : Sound.LAYER);
        }
        this.score += score(this.setup, this.level, this.piece, this.dropped ? Math.max(0, this.dropPos) : 0, layers,
                pitEmpty);
        this.cubesPlayed += this.piece.size();
        if (this.level < MAX_LEVEL && this.cubesPlayed >= this.cubesPerLevel * (this.level + 1)) {
            this.level++;
            this.stepTime *= STEP_TIME_LEVEL_FACTOR;
            this.sounds.accept(Sound.LEVEL_UP);
        }
    }

    /// Score for one block.
    ///
    /// @param dropPos  `depth - 1` minus the gravity steps taken until the block locks, so the
    ///                 earlier the drop, the higher; 0 for a block that was not dropped
    /// @param layers   number of layers the block completed
    /// @param pitEmpty whether the pit is empty afterwards (counts like two more layers)
    static int score(final Setup setup, final int level, final PolyCube piece, final int dropPos, final int layers,
            final boolean pitEmpty) {
        final var fPos = (double) dropPos / (setup.depth() - 1);
        final var pScore = (piece.lowScore() + (piece.highScore() - piece.lowScore()) * fPos)
                * PIECE_LEVEL_FACTOR[level];
        final var layerBase = setup.blockSet().lineBase() * LAYER_LEVEL_FACTOR[level];
        final var lineScore = layerBase * LAYER_COUNT_FACTOR[Math.min(layers, 5)];
        final var pitScore = pitEmpty ? layerBase * LAYER_COUNT_FACTOR[2] : 0;
        final var total = (int) Math.floor((lineScore + pScore + pitScore) * DEPTH_FACTOR[setup.depth()] + 0.5);
        return Math.max(1, total);
    }

    private void newPiece() {
        this.matRot = Rot.IDENTITY;
        this.newMatRot = Rot.IDENTITY;
        this.pending.clear();
        this.startRotateTime = 0;
        this.startTranslateTime = 0;
        this.turn = null;
        this.turnAngle = 0;
        this.dropMode = false;
        this.lastKeyMode = false;
        this.redMode = false;
        this.dropped = false;
        this.stepStarted = false;
        this.dropPos = this.pit.depth() - 1;
        this.cursorPos = 0;

        this.piece = this.possible.get(this.random.nextInt(this.possible.size()));
        // New blocks appear in the bottom left corner
        this.pos = new Point(this.pit.width() - this.piece.width(), 0, 0);
        this.vx = this.pos.x();
        this.vy = 0;
        this.vz = 0;
        if (overlaps(this.newMatRot, this.pos)) {
            this.state = State.OVER;
            this.sounds.accept(Sound.GAME_OVER);
        }
    }

    // --------------------------------------------------------------- geometry

    /// Result of placing the block: whether it collides, the largest offset back into the pit
    /// per axis and the last colliding cell.
    private record Overlap(boolean blocked, Point back, Point cell) {
    }

    private boolean overlaps(final Rot rot, final Point at) {
        return overlap(rot, at).blocked;
    }

    private Overlap overlap(final Rot rot, final Point at) {
        var blocked = false;
        Point cell = null;
        var bx = 0;
        var by = 0;
        var bz = 0;
        for (final var c : cubes(rot, at)) {
            if (this.pit.blocked(c)) {
                blocked = true;
                cell = c;
            }
            final var o = this.pit.outOfBounds(c);
            bx = larger(bx, o.x());
            by = larger(by, o.y());
            bz = larger(bz, o.z());
        }
        return new Overlap(blocked, new Point(bx, by, bz), cell);
    }

    private static int larger(final int a, final int b) {
        return Math.abs(b) > Math.abs(a) ? b : a;
    }

    /// Pit cells occupied by the current block with the given rotation and offset.
    List<Point> cubes(final Rot rot, final Point at) {
        return this.piece.cubes().stream().map(c -> this.piece.rotateCell(rot, c).plus(at)).toList();
    }
}
