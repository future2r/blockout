package name.ulbricht.blockout;

import javafx.scene.input.KeyCode;

/// The keys of the original DOS game.
final class GameKeys {

    private GameKeys() {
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
}
