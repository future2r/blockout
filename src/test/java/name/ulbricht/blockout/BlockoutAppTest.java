package name.ulbricht.blockout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import javafx.event.Event;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/// Operates the application with key events on the headless JavaFX platform and checks what it stores.
class BlockoutAppTest {

    // BlockoutApp keeps its node in a constant, so the node is cleared instead of replaced
    private static final Preferences ROOT = Preferences.userRoot().node("name/ulbricht/blockout");

    private final Preferences settings = ROOT.node("settings");
    private final Preferences hallOfFame = ROOT.node("halloffame");

    private BlockoutApp app;
    private Stage stage;

    @BeforeEach
    void startSilently() throws Exception {
        clearPreferences();
        this.settings.putBoolean("sound", false);
        FxThread.run(() -> {
            this.app = new BlockoutApp();
            this.stage = new Stage();
            this.app.start(this.stage);
        });
    }

    @AfterEach
    void close() throws Exception {
        FxThread.run(this.stage::close);
        clearPreferences();
    }

    private void clearPreferences() throws BackingStoreException {
        this.settings.clear();
        this.hallOfFame.clear();
    }

    @Test
    void soundIsSwitchedInTheMainMenu() throws Exception {
        // Upwards from the first item: Quit, Sound
        press(KeyCode.UP, KeyCode.UP, KeyCode.RIGHT);
        assertTrue(storedSettings().sound());
        press(KeyCode.LEFT);
        assertFalse(storedSettings().sound());
    }

    @Test
    void presetIsChosen() throws Exception {
        press(KeyCode.DOWN, KeyCode.ENTER, KeyCode.DOWN, KeyCode.ENTER);
        assertEquals(Setup.MANIA_3D, storedSettings().setup());
    }

    @Test
    void changedSetupValuesWrapAround() throws Exception {
        press(KeyCode.DOWN, KeyCode.ENTER, KeyCode.UP, KeyCode.ENTER);
        // Length 5 -> 6 -> 7 -> 3, width 5 -> 4 -> 3 -> 7, depth 12 -> 13, block set FLAT -> EXTENDED
        press(KeyCode.RIGHT, KeyCode.RIGHT, KeyCode.RIGHT, KeyCode.DOWN);
        press(KeyCode.LEFT, KeyCode.LEFT, KeyCode.LEFT, KeyCode.DOWN);
        press(KeyCode.ENTER, KeyCode.DOWN);
        press(KeyCode.LEFT);
        assertEquals(new Setup(3, 7, 13, BlockSet.EXTENDED), storedSettings().setup());
    }

    @Test
    void escapeLeadsBackThroughTheMenus() throws Exception {
        // Change Setup -> Choose Setup -> main menu, where the first item starts a game
        press(KeyCode.DOWN, KeyCode.ENTER, KeyCode.UP, KeyCode.ENTER);
        press(KeyCode.ESCAPE, KeyCode.ESCAPE);
        press(KeyCode.ENTER, KeyCode.DOWN, KeyCode.DOWN, KeyCode.ENTER);
        assertEquals(2, storedSettings().startLevel());
    }

    @Test
    void nameIsEnteredAfterAGameWithAScore() throws Exception {
        assertEquals(List.of("Tommy; and"), playUntilANameIsStored(() -> {
            type("Tom", "\b", "my; and friends", "\r");
            press(KeyCode.BACK_SPACE);
            type("d");
            press(KeyCode.ENTER);
        }));
    }

    @Test
    void closingTheWindowDuringTheNameEntryKeepsTheScore() throws Exception {
        assertEquals(List.of("Tom"), playUntilANameIsStored(() -> {
            type("Tom");
            FxThread.run(this.app::stop);
            final var stored = this.hallOfFame.keys().length;
            press(KeyCode.ENTER);
            assertEquals(stored, this.hallOfFame.keys().length, "Enter had to store the score");
        }));
    }

    /// Plays short games until one has a score, and returns the names in the hall of fame. The name
    /// entry must press Enter once at its end: without a score it leaves the list shown instead.
    private List<String> playUntilANameIsStored(final FxThread.Work nameEntry) throws Exception {
        // The game runs in real time: give it more time until the dropped block has scored
        final var deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        var wait = 400;
        while (this.hallOfFame.keys().length == 0 && System.nanoTime() < deadline) {
            press(KeyCode.ENTER, KeyCode.ENTER, KeyCode.SPACE);
            Thread.sleep(wait);
            press(KeyCode.ESCAPE);
            nameEntry.run();
            wait *= 2;
        }
        return storedNames(Setup.FLAT_FUN);
    }

    private List<String> storedNames(final Setup setup) {
        return new HallOfFame(this.hallOfFame).entries(setup).stream().map(HallOfFame.Entry::name).toList();
    }

    @Test
    void enterLeadsFromGameOverToTheNameEntry() throws Exception {
        startGameInTheSmallestPit();
        dropBlocksUntilANameIsStored(() -> {
            // Enter and typed characters have no effect before the game is over
            press(KeyCode.ENTER);
            type("Tom");
            press(KeyCode.ENTER);
        });
        assertEquals(List.of("Tom"),
                storedNames(new Setup(Setup.MIN_SIDE, Setup.MIN_SIDE, Setup.MIN_DEPTH, BlockSet.FLAT)));
    }

    @Test
    void closingTheWindowDuringAGameKeepsTheScore() throws Exception {
        press(KeyCode.ENTER, KeyCode.ENTER);
        dropBlocksUntilANameIsStored(() -> {
            FxThread.run(this.app::stop);
            if (this.hallOfFame.keys().length == 0) {
                // Closed before the block had scored: start again from the list shown
                press(KeyCode.ENTER, KeyCode.ENTER, KeyCode.ENTER);
                assertEquals(0, this.hallOfFame.keys().length, "Enter had to store the score");
            }
        });
        assertEquals(List.of("Anonymous"), storedNames(Setup.FLAT_FUN));
    }

    private void startGameInTheSmallestPit() throws Exception {
        press(KeyCode.DOWN, KeyCode.ENTER, KeyCode.UP, KeyCode.ENTER);
        press(KeyCode.LEFT, KeyCode.LEFT, KeyCode.DOWN, KeyCode.LEFT, KeyCode.LEFT, KeyCode.DOWN);
        hold(KeyCode.LEFT, Setup.FLAT_FUN.depth() - Setup.MIN_DEPTH);
        press(KeyCode.DOWN, KeyCode.DOWN, KeyCode.ENTER, KeyCode.ENTER);
    }

    /// Drops blocks in real time, all at the same place, until a name is in the hall of fame.
    private void dropBlocksUntilANameIsStored(final FxThread.Work afterDrop) throws Exception {
        final var deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (this.hallOfFame.keys().length == 0 && System.nanoTime() < deadline) {
            press(KeyCode.SPACE);
            Thread.sleep(400);
            afterDrop.run();
        }
    }

    @Test
    void spaceSelectsMenuItemsAndClosesTheHallOfFame() throws Exception {
        press(KeyCode.DOWN, KeyCode.DOWN, KeyCode.SPACE, KeyCode.SPACE);
        // Back in the main menu: start a game at level 1
        press(KeyCode.SPACE, KeyCode.DOWN, KeyCode.SPACE);
        assertEquals("1", this.settings.get("level", null));
    }

    @Test
    void altEnterSwitchesFullScreen() throws Exception {
        fire(keyPressed(KeyCode.ENTER, true));
        FxThread.run(() -> assertTrue(this.stage.isFullScreen()));
    }

    @Test
    void heldEnterActsOnlyOnce() throws Exception {
        // The start level menu would start a game, which stores the settings
        hold(KeyCode.ENTER, 3);
        assertNull(this.settings.get("level", null));
        press(KeyCode.ENTER);
        assertEquals("0", this.settings.get("level", null));
    }

    @Test
    void heldArrowKeyRepeats() throws Exception {
        press(KeyCode.ENTER);
        hold(KeyCode.DOWN, 3);
        press(KeyCode.ENTER);
        assertEquals(3, storedSettings().startLevel());
    }

    @Test
    void heldPauseKeyPausesOnlyOnce() throws Exception {
        press(KeyCode.ENTER, KeyCode.ENTER);
        hold(KeyCode.P, 2);
        // No block can score while the game is paused
        press(KeyCode.SPACE);
        Thread.sleep(600);
        press(KeyCode.ESCAPE);
        FxThread.run(this.app::stop);
        assertEquals(0, this.hallOfFame.keys().length);
    }

    @Test
    void fullScreenIsSwitchedOncePerPressAndNotByEscape() throws Exception {
        hold(KeyCode.F11, 2);
        FxThread.run(() -> {
            assertTrue(this.stage.isFullScreen());
            assertEquals(KeyCombination.NO_MATCH, this.stage.getFullScreenExitKeyCombination());
        });
        press(KeyCode.F11);
        FxThread.run(() -> assertFalse(this.stage.isFullScreen()));
    }

    @Test
    void gameKeysRunTheirCommands() {
        assertKeys(Game.Action.LEFT, KeyCode.LEFT, KeyCode.KP_LEFT, KeyCode.NUMPAD4);
        assertKeys(Game.Action.RIGHT, KeyCode.RIGHT, KeyCode.KP_RIGHT, KeyCode.NUMPAD6);
        assertKeys(Game.Action.UP, KeyCode.UP, KeyCode.KP_UP, KeyCode.NUMPAD8);
        assertKeys(Game.Action.DOWN, KeyCode.DOWN, KeyCode.KP_DOWN, KeyCode.NUMPAD2);
        assertKeys(Game.Action.UP_LEFT, KeyCode.HOME, KeyCode.NUMPAD7);
        assertKeys(Game.Action.UP_RIGHT, KeyCode.PAGE_UP, KeyCode.NUMPAD9);
        assertKeys(Game.Action.DOWN_LEFT, KeyCode.END, KeyCode.NUMPAD1);
        assertKeys(Game.Action.DOWN_RIGHT, KeyCode.PAGE_DOWN, KeyCode.NUMPAD3);
        assertKeys(Game.Action.DROP, KeyCode.SPACE);
        assertKeys(Game.Action.PAUSE, KeyCode.P);
        assertKeys(Game.Action.ROT_NX, KeyCode.Q);
        assertKeys(Game.Action.ROT_NY, KeyCode.W);
        assertKeys(Game.Action.ROT_NZ, KeyCode.E);
        assertKeys(Game.Action.ROT_X, KeyCode.A);
        assertKeys(Game.Action.ROT_Y, KeyCode.S);
        assertKeys(Game.Action.ROT_Z, KeyCode.D);
        assertNull(BlockoutApp.action(KeyCode.ESCAPE));
    }

    private static void assertKeys(final Game.Action action, final KeyCode... codes) {
        for (final var code : codes) {
            assertEquals(action, BlockoutApp.action(code), code.name());
        }
    }

    /// The settings as the application stores them at its end.
    private Settings storedSettings() throws Exception {
        FxThread.run(this.app::stop);
        return new Settings(this.settings);
    }

    private void press(final KeyCode... codes) throws Exception {
        for (final var code : codes) {
            hold(code, 1);
        }
    }

    /// Holds a key until it has been reported the given number of times, then releases it.
    private void hold(final KeyCode code, final int times) throws Exception {
        for (var i = 0; i < times; i++) {
            fire(keyPressed(code, false));
        }
        fire(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, false, false, false, false));
    }

    private static KeyEvent keyPressed(final KeyCode code, final boolean alt) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, alt, false);
    }

    /// Sends every character as a typed key.
    private void type(final String... texts) throws Exception {
        for (final var c : String.join("", texts).split("")) {
            fire(new KeyEvent(KeyEvent.KEY_TYPED, c, "", KeyCode.UNDEFINED, false, false, false, false));
        }
    }

    private void fire(final KeyEvent event) throws Exception {
        FxThread.run(() -> {
            Event.fireEvent(this.stage.getScene(), event);
            // Draw every state at once; errors in the animation timer would not reach the test
            this.app.frame();
        });
    }
}
