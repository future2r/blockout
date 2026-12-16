package name.ulbricht.blockout;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.prefs.Preferences;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import javafx.animation.AnimationTimer;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.stage.Screen;
import javafx.stage.Stage;

/// Window, main loop, menus and keyboard handling.
public final class BlockoutApp extends Application {

    private enum View { MAIN, CHOOSE_SETUP, CHANGE_SETUP, START_LEVEL, GAME, ENTER_NAME, HALL_OF_FAME }

    private enum MainItem { START_GAME, CHOOSE_SETUP, HALL_OF_FAME, SOUND, QUIT }

    // The original's terms: "length" is the horizontal extent, "width" the vertical one
    private enum SetupItem { LENGTH, WIDTH, DEPTH, BLOCK_SET, START_GAME }

    private static final List<Setup> PRESETS = List.of(Setup.FLAT_FUN, Setup.MANIA_3D, Setup.OUT_OF_CONTROL);
    // Keys that act once per press; all others repeat while they are held
    private static final Set<KeyCode> SINGLE_ACTION_KEYS =
            EnumSet.of(KeyCode.ENTER, KeyCode.ESCAPE, KeyCode.SPACE, KeyCode.P, KeyCode.F11);
    private static final Preferences PREFERENCES = Preferences.userRoot().node("name/ulbricht/blockout");

    private final Settings settings = new Settings(PREFERENCES.node("settings"));
    private final HallOfFame hallOfFame = new HallOfFame(PREFERENCES.node("halloffame"));
    private final Speaker speaker = new Speaker(this.settings.sound());
    private final RandomGenerator random = RandomGenerator.getDefault();
    private final Set<KeyCode> heldKeys = EnumSet.noneOf(KeyCode.class);

    private Stage stage;
    private Canvas canvas;
    private Renderer renderer;
    private double startNanos = -1;
    private double time;

    private View screen = View.MAIN;
    private int selected;
    private Game game;
    private int editRank = -1;
    private String editText = "";

    /// Created by the JavaFX launcher.
    public BlockoutApp() {
    }

    @Override
    public void start(final Stage stage) {
        this.stage = stage;
        this.canvas = new Canvas(Renderer.WIDTH, Renderer.HEIGHT);
        this.renderer = new Renderer(this.canvas.getGraphicsContext2D());
        final var root = new Pane(this.canvas);
        root.setStyle("-fx-background-color: black;");
        this.canvas.widthProperty().bind(root.widthProperty());
        this.canvas.heightProperty().bind(root.heightProperty());

        // Largest window scale in steps of 0.5 that fits on the screen
        final var bounds = Screen.getPrimary().getVisualBounds();
        final var scale = Math.max(1, Math.floor(Math.min(bounds.getWidth() / Renderer.WIDTH,
                (bounds.getHeight() - 60) / Renderer.HEIGHT) * 2) / 2);
        final var scene = new Scene(root, Renderer.WIDTH * scale, Renderer.HEIGHT * scale);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::keyPressed);
        scene.addEventFilter(KeyEvent.KEY_RELEASED, e -> this.heldKeys.remove(e.getCode()));
        scene.addEventFilter(KeyEvent.KEY_TYPED, this::keyTyped);

        stage.setTitle("Blockout");
        AppIcons.apply(stage);
        stage.setScene(scene);
        // Esc belongs to the menus and the game; F11 and Alt+Enter leave full screen
        stage.setFullScreenExitKeyCombination(KeyCombination.NO_MATCH);
        stage.setFullScreenExitHint("");
        // A key released in another window is not reported
        stage.focusedProperty().addListener(_ -> this.heldKeys.clear());
        stage.show();

        new AnimationTimer() {
            @Override
            public void handle(final long now) {
                if (BlockoutApp.this.startNanos < 0) {
                    BlockoutApp.this.startNanos = now;
                }
                BlockoutApp.this.time = (now - BlockoutApp.this.startNanos) / 1e9;
                frame();
            }
        }.start();
    }

    @Override
    public void stop() {
        // Closing the window ends a game like Esc: its score counts
        if (this.screen == View.GAME) {
            endGame();
        }
        if (this.screen == View.ENTER_NAME) {
            saveName();
        }
        this.settings.save();
    }

    // -------------------------------------------------------------- main loop

    /// Advances the running game and draws the current screen.
    void frame() {
        if (this.game != null && this.screen == View.GAME) {
            this.game.update(this.time);
        }

        // Scale the 640x480 frame to the window, centered, keeping the aspect ratio
        final var gc = this.canvas.getGraphicsContext2D();
        final var w = this.canvas.getWidth();
        final var h = this.canvas.getHeight();
        gc.setTransform(1, 0, 0, 1, 0, 0);
        gc.setFill(Ega.BLACK);
        gc.fillRect(0, 0, w, h);
        final var scale = Math.min(w / Renderer.WIDTH, h / Renderer.HEIGHT);
        gc.setTransform(scale, 0, 0, scale, (w - Renderer.WIDTH * scale) / 2, (h - Renderer.HEIGHT * scale) / 2);

        final var setup = this.settings.setup();
        final var high = this.hallOfFame.highScore(setup);
        if (this.game != null) {
            this.renderer.drawGame(this.game, high);
        } else {
            this.renderer.drawScreen(setup, null, this.settings.startLevel(), 0, 0, high);
        }
        switch (this.screen) {
            case MAIN -> this.renderer.drawMenu("MAIN MENU", mainItems(), this.selected);
            case CHOOSE_SETUP -> this.renderer.drawMenu("CHOOSE SETUP", chooseItems(), this.selected);
            case CHANGE_SETUP -> this.renderer.drawMenu("CHANGE SETUP", changeItems(), this.selected);
            case START_LEVEL -> this.renderer.drawMenu("STARTING LEVEL", levelItems(), this.selected);
            case ENTER_NAME -> this.renderer.drawHallOfFame(setup, this.hallOfFame.entries(setup), this.editRank,
                    this.editText, ((int) (this.time * 3)) % 2 == 0);
            case HALL_OF_FAME -> this.renderer.drawHallOfFame(setup, this.hallOfFame.entries(setup), -1, "", false);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ menus

    private List<String> mainItems() {
        return labels(MainItem.values(), item -> switch (item) {
            case START_GAME -> "Start Game";
            case CHOOSE_SETUP -> "Choose Setup";
            case HALL_OF_FAME -> "Hall of Fame";
            case SOUND -> "Sound\t" + (this.settings.sound() ? "ON" : "OFF");
            case QUIT -> "Quit";
        });
    }

    private List<String> chooseItems() {
        return Stream.concat(PRESETS.stream().map(s -> s.name() + "\t" + s.description()), Stream.of("Change Setup"))
                .toList();
    }

    private List<String> changeItems() {
        final var s = this.settings.setup();
        return labels(SetupItem.values(), item -> switch (item) {
            case LENGTH -> "Pit Length\t" + s.width();
            case WIDTH -> "Pit Width\t" + s.height();
            case DEPTH -> "Pit Depth\t" + s.depth();
            case BLOCK_SET -> "Block Set\t" + s.blockSet();
            case START_GAME -> "Start Game";
        });
    }

    private List<String> levelItems() {
        return IntStream.rangeClosed(0, Game.MAX_LEVEL).mapToObj(i -> "Level " + i).toList();
    }

    private static <T> List<String> labels(final T[] items, final Function<T, String> label) {
        return Arrays.stream(items).map(label).toList();
    }

    private int itemCount() {
        return switch (this.screen) {
            case MAIN -> MainItem.values().length;
            case CHOOSE_SETUP -> PRESETS.size() + 1;
            case CHANGE_SETUP -> SetupItem.values().length;
            case START_LEVEL -> Game.MAX_LEVEL + 1;
            default -> 0;
        };
    }

    private void show(final View s, final int sel) {
        this.screen = s;
        this.selected = sel;
    }

    private void menuKey(final KeyCode code) {
        final var n = itemCount();
        switch (code) {
            case UP, KP_UP, NUMPAD8 -> {
                this.selected = (this.selected + n - 1) % n;
                this.speaker.play(Speaker.Effect.MENU);
            }
            case DOWN, KP_DOWN, NUMPAD2 -> {
                this.selected = (this.selected + 1) % n;
                this.speaker.play(Speaker.Effect.MENU);
            }
            case LEFT, KP_LEFT, NUMPAD4 -> change(-1);
            case RIGHT, KP_RIGHT, NUMPAD6 -> change(1);
            case ENTER, SPACE -> select();
            case ESCAPE -> back();
            default -> { }
        }
    }

    private void select() {
        // In this menu most items lead to change(), which plays the sound itself
        if (this.screen != View.CHANGE_SETUP) {
            this.speaker.play(Speaker.Effect.MENU);
        }
        switch (this.screen) {
            case MAIN -> {
                switch (MainItem.values()[this.selected]) {
                    case START_GAME -> show(View.START_LEVEL, this.settings.startLevel());
                    case CHOOSE_SETUP -> show(View.CHOOSE_SETUP, 0);
                    case HALL_OF_FAME -> show(View.HALL_OF_FAME, 0);
                    case SOUND -> toggleSound();
                    case QUIT -> Platform.exit();
                    default -> { }
                }
            }
            case CHOOSE_SETUP -> {
                if (this.selected < PRESETS.size()) {
                    this.settings.setSetup(PRESETS.get(this.selected));
                    show(View.MAIN, 0);
                } else {
                    show(View.CHANGE_SETUP, 0);
                }
            }
            case CHANGE_SETUP -> {
                if (SetupItem.values()[this.selected] == SetupItem.START_GAME) {
                    this.speaker.play(Speaker.Effect.MENU);
                    show(View.START_LEVEL, this.settings.startLevel());
                } else {
                    change(1);
                }
            }
            case START_LEVEL -> {
                this.settings.setStartLevel(this.selected);
                this.settings.save();
                this.game = new Game(this.settings.setup(), this.selected, this.random, this.speaker::play, this.time);
                this.screen = View.GAME;
            }
            default -> { }
        }
    }

    /// Left/right in a menu: changes the selected setup value or switches the sound.
    private void change(final int d) {
        if (this.screen == View.CHANGE_SETUP) {
            final var s = this.settings.setup();
            final var sets = BlockSet.values();
            final var item = SetupItem.values()[this.selected];
            this.settings.setSetup(switch (item) {
                case LENGTH -> s.withWidth(wrap(s.width() + d, Setup.MIN_SIDE, Setup.MAX_SIDE));
                case WIDTH -> s.withHeight(wrap(s.height() + d, Setup.MIN_SIDE, Setup.MAX_SIDE));
                case DEPTH -> s.withDepth(wrap(s.depth() + d, Setup.MIN_DEPTH, Setup.MAX_DEPTH));
                case BLOCK_SET -> s.withBlockSet(sets[wrap(s.blockSet().ordinal() + d, 0, sets.length - 1)]);
                case START_GAME -> s;
            });
            if (item != SetupItem.START_GAME) {
                this.speaker.play(Speaker.Effect.MENU);
            }
        } else if (this.screen == View.MAIN && MainItem.values()[this.selected] == MainItem.SOUND) {
            toggleSound();
        }
    }

    private void toggleSound() {
        this.settings.setSound(!this.settings.sound());
        this.speaker.setEnabled(this.settings.sound());
    }

    /// Steps through `min..max` and wraps around at both ends.
    private static int wrap(final int v, final int min, final int max) {
        return v < min ? max : v > max ? min : v;
    }

    private void back() {
        switch (this.screen) {
            case CHOOSE_SETUP, START_LEVEL -> show(View.MAIN, 0);
            case CHANGE_SETUP -> show(View.CHOOSE_SETUP, PRESETS.size());
            default -> { }
        }
    }

    // --------------------------------------------------------------- keyboard

    private void keyPressed(final KeyEvent e) {
        final var code = e.getCode();
        e.consume();
        final var repeated = !this.heldKeys.add(code);
        if (repeated && SINGLE_ACTION_KEYS.contains(code)) {
            return;
        }
        if (code == KeyCode.F11 || (code == KeyCode.ENTER && e.isAltDown())) {
            this.stage.setFullScreen(!this.stage.isFullScreen());
            return;
        }
        switch (this.screen) {
            case GAME -> gameKey(code);
            case ENTER_NAME -> {
                if (code == KeyCode.ENTER) {
                    saveName();
                    show(View.HALL_OF_FAME, 0);
                } else if (code == KeyCode.BACK_SPACE && !this.editText.isEmpty()) {
                    this.editText = this.editText.substring(0, this.editText.length() - 1);
                }
            }
            case HALL_OF_FAME -> {
                if (code == KeyCode.ENTER || code == KeyCode.ESCAPE || code == KeyCode.SPACE) {
                    this.game = null;
                    show(View.MAIN, 0);
                }
            }
            default -> menuKey(code);
        }
    }

    /// Stores the new hall of fame entry with the name typed so far.
    private void saveName() {
        this.hallOfFame.rename(this.settings.setup(), this.editRank, this.editText);
    }

    private void keyTyped(final KeyEvent e) {
        if (this.screen != View.ENTER_NAME) {
            return;
        }
        final var c = e.getCharacter();
        // Printable characters only
        if (c.length() == 1 && c.charAt(0) >= ' ' && c.charAt(0) != 127
                && this.editText.length() < HallOfFame.NAME_LENGTH) {
            this.editText += c;
        }
    }

    private void gameKey(final KeyCode code) {
        if (this.game.state() == Game.State.OVER) {
            if (code == KeyCode.ENTER || code == KeyCode.ESCAPE) {
                endGame();
            }
            return;
        }
        final var action = action(code);
        if (action != null) {
            this.game.press(action);
        } else if (code == KeyCode.ESCAPE) {
            this.game.abort();
            endGame();
        }
    }

    /// The command of a key during the game, or `null`.
    static Game.Action action(final KeyCode code) {
        return switch (code) {
            case LEFT, KP_LEFT, NUMPAD4 -> Game.Action.LEFT;
            case RIGHT, KP_RIGHT, NUMPAD6 -> Game.Action.RIGHT;
            case UP, KP_UP, NUMPAD8 -> Game.Action.UP;
            case DOWN, KP_DOWN, NUMPAD2 -> Game.Action.DOWN;
            case HOME, NUMPAD7 -> Game.Action.UP_LEFT;
            case PAGE_UP, NUMPAD9 -> Game.Action.UP_RIGHT;
            case END, NUMPAD1 -> Game.Action.DOWN_LEFT;
            case PAGE_DOWN, NUMPAD3 -> Game.Action.DOWN_RIGHT;
            case SPACE -> Game.Action.DROP;
            case Q -> Game.Action.ROT_NX;
            case W -> Game.Action.ROT_NY;
            case E -> Game.Action.ROT_NZ;
            case A -> Game.Action.ROT_X;
            case S -> Game.Action.ROT_Y;
            case D -> Game.Action.ROT_Z;
            case P -> Game.Action.PAUSE;
            default -> null;
        };
    }

    /// After game over: name entry if the score made it into the hall of fame, else the list.
    private void endGame() {
        this.editRank = this.hallOfFame.insert(this.settings.setup(), this.game.score());
        this.editText = "";
        if (this.editRank >= 0) {
            this.speaker.play(Speaker.Effect.WELL_DONE);
            show(View.ENTER_NAME, 0);
        } else {
            show(View.HALL_OF_FAME, 0);
        }
    }
}
