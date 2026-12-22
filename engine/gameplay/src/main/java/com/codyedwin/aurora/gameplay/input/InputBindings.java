package com.codyedwin.aurora.gameplay.input;

import com.badlogic.gdx.Input;
import java.util.EnumMap;
import java.util.Map;

/**
 * Keyboard + mouse bindings (the primary control scheme on desktop and on Android with a hardware
 * keyboard/mouse). Bindings are data so a future settings screen can remap them.
 */
public final class InputBindings {
    private final Map<GameAction, Integer> keys = new EnumMap<>(GameAction.class);
    private final Map<GameAction, Integer> mouseButtons = new EnumMap<>(GameAction.class);

    public InputBindings() {
        keys.put(GameAction.MOVE_FORWARD, Input.Keys.W);
        keys.put(GameAction.MOVE_BACK, Input.Keys.S);
        keys.put(GameAction.MOVE_LEFT, Input.Keys.A);
        keys.put(GameAction.MOVE_RIGHT, Input.Keys.D);
        keys.put(GameAction.SPRINT, Input.Keys.SHIFT_LEFT);
        keys.put(GameAction.JUMP, Input.Keys.SPACE);
        keys.put(GameAction.CROUCH, Input.Keys.CONTROL_LEFT);
        keys.put(GameAction.DASH, Input.Keys.X);
        keys.put(GameAction.ALT_FIRE, Input.Keys.F);
        keys.put(GameAction.RELOAD, Input.Keys.R);
        keys.put(GameAction.INTERACT, Input.Keys.E);
        keys.put(GameAction.SCANNER, Input.Keys.Q);
        keys.put(GameAction.INVENTORY, Input.Keys.TAB);
        keys.put(GameAction.PAUSE, Input.Keys.ESCAPE);
        keys.put(GameAction.CONFIRM, Input.Keys.ENTER);
        keys.put(GameAction.CANCEL, Input.Keys.BACKSPACE);
        mouseButtons.put(GameAction.FIRE, Input.Buttons.LEFT);
        mouseButtons.put(GameAction.ADS, Input.Buttons.RIGHT);
    }

    public int key(GameAction action) {
        Integer k = keys.get(action);
        return k == null ? -1 : k;
    }

    public int mouseButton(GameAction action) {
        Integer b = mouseButtons.get(action);
        return b == null ? -1 : b;
    }

    /** Replaces a keyboard binding (for future remapping support). */
    public InputBindings bind(GameAction action, int keycode) {
        keys.put(action, keycode);
        return this;
    }

    public String describe(GameAction action) {
        int k = key(action);
        int b = mouseButton(action);
        StringBuilder sb = new StringBuilder();
        if (b >= 0) {
            sb.append(b == Input.Buttons.LEFT ? "Mouse Left" : b == Input.Buttons.RIGHT ? "Mouse Right" : "Mouse " + b);
        }
        if (k >= 0) {
            if (sb.length() > 0) {
                sb.append(" / ");
            }
            sb.append(Input.Keys.toString(k));
        }
        return sb.length() == 0 ? "-" : sb.toString();
    }
}
