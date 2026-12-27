package name.ulbricht.blockout;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import javafx.scene.input.KeyCode;

/// The menus: which one is open, its items, and what the keys do in it. Changes go directly into
/// the settings.
final class Menus {

    /// What the application does when a menu is left.
    interface Commands {

        /// Starts a game with the current settings.
        void startGame();

        void showHallOfFame();

        void quit();
    }

    private enum Menu { MAIN, CHOOSE_SETUP, CHANGE_SETUP, START_LEVEL }

    private enum MainItem { START_GAME, CHOOSE_SETUP, HALL_OF_FAME, SOUND, QUIT }

    // The original's terms: "length" is the horizontal extent, "width" the vertical one
    private enum SetupItem { LENGTH, WIDTH, DEPTH, BLOCK_SET, START_GAME }

    private static final List<Setup> PRESETS = List.of(Setup.FLAT_FUN, Setup.MANIA_3D, Setup.OUT_OF_CONTROL);

    private final Settings settings;
    private final Speaker speaker;
    private final Commands commands;

    private Menu menu = Menu.MAIN;
    private int selected;

    Menus(final Settings settings, final Speaker speaker, final Commands commands) {
        this.settings = settings;
        this.speaker = speaker;
        this.commands = commands;
    }

    void openMainMenu() {
        open(Menu.MAIN, 0);
    }

    private void open(final Menu newMenu, final int newSelected) {
        this.menu = newMenu;
        this.selected = newSelected;
    }

    void draw(final Renderer renderer) {
        final var title = switch (this.menu) {
            case MAIN -> "MAIN MENU";
            case CHOOSE_SETUP -> "CHOOSE SETUP";
            case CHANGE_SETUP -> "CHANGE SETUP";
            case START_LEVEL -> "STARTING LEVEL";
        };
        renderer.drawMenu(title, items(), this.selected);
    }

    // ------------------------------------------------------------------ items

    /// The items of the open menu, with their values after a tab.
    private List<String> items() {
        return switch (this.menu) {
            case MAIN -> labels(MainItem.values(), this::label);
            case CHOOSE_SETUP -> Stream.concat(
                    PRESETS.stream().map(s -> s.name() + "\t" + s.description()),
                    Stream.of("Change Setup")).toList();
            case CHANGE_SETUP -> labels(SetupItem.values(), this::label);
            case START_LEVEL -> IntStream.rangeClosed(0, Game.MAX_LEVEL).mapToObj(i -> "Level " + i).toList();
        };
    }

    private static <T> List<String> labels(final T[] items, final Function<T, String> label) {
        return Arrays.stream(items).map(label).toList();
    }

    private String label(final MainItem item) {
        return switch (item) {
            case START_GAME -> "Start Game";
            case CHOOSE_SETUP -> "Choose Setup";
            case HALL_OF_FAME -> "Hall of Fame";
            case SOUND -> "Sound\t" + (this.settings.sound() ? "ON" : "OFF");
            case QUIT -> "Quit";
        };
    }

    private String label(final SetupItem item) {
        final var setup = this.settings.setup();
        return switch (item) {
            case LENGTH -> "Pit Length\t" + setup.width();
            case WIDTH -> "Pit Width\t" + setup.height();
            case DEPTH -> "Pit Depth\t" + setup.depth();
            case BLOCK_SET -> "Block Set\t" + setup.blockSet();
            case START_GAME -> "Start Game";
        };
    }

    // ------------------------------------------------------------------- keys

    void keyPressed(final KeyCode code) {
        switch (code) {
            case UP, KP_UP, NUMPAD8 -> moveSelection(-1);
            case DOWN, KP_DOWN, NUMPAD2 -> moveSelection(1);
            case LEFT, KP_LEFT, NUMPAD4 -> changeValue(-1);
            case RIGHT, KP_RIGHT, NUMPAD6 -> changeValue(1);
            case ENTER, SPACE -> select();
            case ESCAPE -> back();
            default -> { }
        }
    }

    private void moveSelection(final int step) {
        this.selected = wrap(this.selected + step, 0, items().size() - 1);
        playMenuSound();
    }

    private void select() {
        switch (this.menu) {
            case MAIN -> selectInMainMenu();
            case CHOOSE_SETUP -> selectPreset();
            case CHANGE_SETUP -> selectInChangeSetup();
            case START_LEVEL -> startGame();
            default -> { }
        }
    }

    private void selectInMainMenu() {
        playMenuSound();
        switch (MainItem.values()[this.selected]) {
            case START_GAME -> openStartLevel();
            case CHOOSE_SETUP -> open(Menu.CHOOSE_SETUP, 0);
            case HALL_OF_FAME -> this.commands.showHallOfFame();
            case SOUND -> toggleSound();
            case QUIT -> this.commands.quit();
            default -> { }
        }
    }

    private void selectPreset() {
        playMenuSound();
        if (this.selected < PRESETS.size()) {
            this.settings.setSetup(PRESETS.get(this.selected));
            openMainMenu();
        } else {
            open(Menu.CHANGE_SETUP, 0);
        }
    }

    private void selectInChangeSetup() {
        if (SetupItem.values()[this.selected] == SetupItem.START_GAME) {
            playMenuSound();
            openStartLevel();
        } else {
            changeValue(1);
        }
    }

    private void openStartLevel() {
        open(Menu.START_LEVEL, this.settings.startLevel());
    }

    private void startGame() {
        playMenuSound();
        this.settings.setStartLevel(this.selected);
        this.settings.save();
        this.commands.startGame();
    }

    private void back() {
        switch (this.menu) {
            case CHOOSE_SETUP, START_LEVEL -> openMainMenu();
            case CHANGE_SETUP -> open(Menu.CHOOSE_SETUP, PRESETS.size());
            default -> { }
        }
    }

    // ----------------------------------------------------------------- values

    /// Changes the selected setup value by one step or switches the sound.
    private void changeValue(final int step) {
        if (this.menu == Menu.CHANGE_SETUP) {
            changeSetup(SetupItem.values()[this.selected], step);
        } else if (this.menu == Menu.MAIN && MainItem.values()[this.selected] == MainItem.SOUND) {
            toggleSound();
        }
    }

    private void changeSetup(final SetupItem item, final int step) {
        final var setup = this.settings.setup();
        final var changed = switch (item) {
            case LENGTH -> setup.withWidth(wrap(setup.width() + step, Setup.MIN_SIDE, Setup.MAX_SIDE));
            case WIDTH -> setup.withHeight(wrap(setup.height() + step, Setup.MIN_SIDE, Setup.MAX_SIDE));
            case DEPTH -> setup.withDepth(wrap(setup.depth() + step, Setup.MIN_DEPTH, Setup.MAX_DEPTH));
            case BLOCK_SET -> {
                final var sets = BlockSet.values();
                yield setup.withBlockSet(sets[wrap(setup.blockSet().ordinal() + step, 0, sets.length - 1)]);
            }
            case START_GAME -> setup;
        };
        if (!changed.equals(setup)) {
            this.settings.setSetup(changed);
            playMenuSound();
        }
    }

    private void toggleSound() {
        this.settings.setSound(!this.settings.sound());
        this.speaker.setEnabled(this.settings.sound());
    }

    private void playMenuSound() {
        this.speaker.play(Speaker.Effect.MENU);
    }

    /// Steps through `min..max` and wraps around at both ends.
    private static int wrap(final int value, final int min, final int max) {
        if (value < min) {
            return max;
        }
        return value > max ? min : value;
    }
}
