package name.ulbricht.blockout;

import java.util.EnumSet;
import java.util.Set;
import java.util.prefs.Preferences;
import java.util.random.RandomGenerator;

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

/// Window, main loop, and the way from the menus through the game to the hall of fame.
public final class BlockoutApp extends Application {

    private enum View { MENU, GAME, ENTER_NAME, HALL_OF_FAME }

    // Keys that act once per press; all others repeat while they are held
    private static final Set<KeyCode> SINGLE_ACTION_KEYS =
            EnumSet.of(KeyCode.ENTER, KeyCode.ESCAPE, KeyCode.SPACE, KeyCode.P, KeyCode.F11);
    private static final char DELETE_CHARACTER = 127;
    private static final Preferences PREFERENCES = Preferences.userRoot().node("name/ulbricht/blockout");
    /// Space left on the screen for the title bar of the window.
    private static final double TITLE_BAR_HEIGHT = 60;

    private final Settings settings = new Settings(PREFERENCES.node("settings"));
    private final HallOfFame hallOfFame = new HallOfFame(PREFERENCES.node("halloffame"));
    private final Speaker speaker = new Speaker(this.settings.sound());
    private final RandomGenerator random = RandomGenerator.getDefault();
    private final Set<KeyCode> heldKeys = EnumSet.noneOf(KeyCode.class);
    private final Menus menus = new Menus(this.settings, this.speaker, new Menus.Commands() {
        @Override
        public void startGame() {
            BlockoutApp.this.startGame();
        }

        @Override
        public void showHallOfFame() {
            BlockoutApp.this.view = View.HALL_OF_FAME;
        }

        @Override
        public void quit() {
            Platform.exit();
        }
    });

    private Stage stage;
    private Canvas canvas;
    private Renderer renderer;
    private double startNanos = -1;
    private double time;

    private View view = View.MENU;
    /// The running or finished game, `null` in the menus.
    private Game game;
    // Name entry: the row in the hall of fame and the name typed so far
    private int editRank = -1;
    private String editText = "";

    /// Created by the JavaFX launcher.
    public BlockoutApp() {
    }

    @Override
    public void start(final Stage primaryStage) {
        this.stage = primaryStage;
        this.canvas = new Canvas(Renderer.WIDTH, Renderer.HEIGHT);
        this.renderer = new Renderer(this.canvas.getGraphicsContext2D());

        this.stage.setTitle("Blockout");
        AppIcons.apply(this.stage);
        this.stage.setScene(createScene());
        // Esc belongs to the menus and the game; F11 and Alt+Enter leave full screen
        this.stage.setFullScreenExitKeyCombination(KeyCombination.NO_MATCH);
        this.stage.setFullScreenExitHint("");
        // A key released in another window is not reported
        this.stage.focusedProperty().addListener(_ -> this.heldKeys.clear());
        this.stage.show();

        startMainLoop();
    }

    private Scene createScene() {
        final var root = new Pane(this.canvas);
        root.setStyle("-fx-background-color: black;");
        this.canvas.widthProperty().bind(root.widthProperty());
        this.canvas.heightProperty().bind(root.heightProperty());

        final var scale = initialScale();
        final var scene = new Scene(root, Renderer.WIDTH * scale, Renderer.HEIGHT * scale);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::keyPressed);
        scene.addEventFilter(KeyEvent.KEY_RELEASED, e -> this.heldKeys.remove(e.getCode()));
        scene.addEventFilter(KeyEvent.KEY_TYPED, this::keyTyped);
        return scene;
    }

    /// The largest window scale in steps of 0.5 that fits on the screen, but at least 1.
    private static double initialScale() {
        final var bounds = Screen.getPrimary().getVisualBounds();
        final var largest = Math.min(bounds.getWidth() / Renderer.WIDTH,
                (bounds.getHeight() - TITLE_BAR_HEIGHT) / Renderer.HEIGHT);
        return Math.max(1, Math.floor(largest * 2) / 2);
    }

    private void startMainLoop() {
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
        if (this.view == View.GAME) {
            endGame();
        }
        if (this.view == View.ENTER_NAME) {
            saveName();
        }
        this.settings.save();
    }

    // -------------------------------------------------------------- main loop

    /// Advances the running game and draws the current screen.
    void frame() {
        if (this.view == View.GAME) {
            this.game.update(this.time);
        }
        clearAndScaleCanvas();
        drawBackground();
        drawView();
    }

    /// Scales the 640x480 frame to the window, centered, keeping the aspect ratio.
    private void clearAndScaleCanvas() {
        final var gc = this.canvas.getGraphicsContext2D();
        final var w = this.canvas.getWidth();
        final var h = this.canvas.getHeight();
        gc.setTransform(1, 0, 0, 1, 0, 0);
        gc.setFill(Ega.BLACK);
        gc.fillRect(0, 0, w, h);
        final var scale = Math.min(w / Renderer.WIDTH, h / Renderer.HEIGHT);
        gc.setTransform(scale, 0, 0, scale, (w - Renderer.WIDTH * scale) / 2, (h - Renderer.HEIGHT * scale) / 2);
    }

    /// Draws the game, which stays visible behind the hall of fame, or an empty pit.
    private void drawBackground() {
        final var setup = this.settings.setup();
        final var highScore = this.hallOfFame.highScore(setup);
        if (this.game != null) {
            this.renderer.drawGame(this.game, highScore);
        } else {
            this.renderer.drawEmptyScreen(setup, this.settings.startLevel(), highScore);
        }
    }

    private void drawView() {
        final var setup = this.settings.setup();
        switch (this.view) {
            case MENU -> this.menus.draw(this.renderer);
            case ENTER_NAME -> {
                final var cursorOn = ((int) (this.time * 3)) % 2 == 0;
                this.renderer.drawNameEntry(setup, this.hallOfFame.entries(setup), this.editRank, this.editText,
                        cursorOn);
            }
            case HALL_OF_FAME -> this.renderer.drawHallOfFame(setup, this.hallOfFame.entries(setup));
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
        switch (this.view) {
            case MENU -> this.menus.keyPressed(code);
            case GAME -> gameKey(code);
            case ENTER_NAME -> nameEntryKey(code);
            case HALL_OF_FAME -> hallOfFameKey(code);
            default -> { }
        }
    }

    private void gameKey(final KeyCode code) {
        if (this.game.state() == Game.State.OVER) {
            if (code == KeyCode.ENTER || code == KeyCode.ESCAPE) {
                endGame();
            }
            return;
        }
        final var action = GameKeys.action(code);
        if (action != null) {
            this.game.press(action);
        } else if (code == KeyCode.ESCAPE) {
            this.game.abort();
            endGame();
        }
    }

    private void nameEntryKey(final KeyCode code) {
        if (code == KeyCode.ENTER) {
            saveName();
            this.view = View.HALL_OF_FAME;
        } else if (code == KeyCode.BACK_SPACE && !this.editText.isEmpty()) {
            this.editText = this.editText.substring(0, this.editText.length() - 1);
        }
    }

    private void hallOfFameKey(final KeyCode code) {
        if (code == KeyCode.ENTER || code == KeyCode.ESCAPE || code == KeyCode.SPACE) {
            this.game = null;
            this.view = View.MENU;
            this.menus.openMainMenu();
        }
    }

    private void keyTyped(final KeyEvent e) {
        if (this.view == View.ENTER_NAME && isPrintable(e.getCharacter())
                && this.editText.length() < HallOfFame.NAME_LENGTH) {
            this.editText += e.getCharacter();
        }
    }

    private static boolean isPrintable(final String character) {
        return character.length() == 1 && character.charAt(0) >= ' ' && character.charAt(0) != DELETE_CHARACTER;
    }

    // ------------------------------------------------------------------- game

    private void startGame() {
        this.game = new Game(this.settings.setup(), this.settings.startLevel(), this.random, this.speaker::play,
                this.time);
        this.view = View.GAME;
    }

    /// After game over: name entry if the score made it into the hall of fame, else the list.
    private void endGame() {
        this.editRank = this.hallOfFame.insert(this.settings.setup(), this.game.score());
        this.editText = "";
        if (this.editRank >= 0) {
            this.speaker.play(Speaker.Effect.WELL_DONE);
            this.view = View.ENTER_NAME;
        } else {
            this.view = View.HALL_OF_FAME;
        }
    }

    /// Stores the new hall of fame entry with the name typed so far.
    private void saveName() {
        this.hallOfFame.rename(this.settings.setup(), this.editRank, this.editText);
    }
}
