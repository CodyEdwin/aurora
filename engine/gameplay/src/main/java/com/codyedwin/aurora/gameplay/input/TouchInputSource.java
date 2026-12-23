package com.codyedwin.aurora.gameplay.input;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Secondary touch control scheme for Android: a floating left virtual stick for movement, drag
 * anywhere on the right side to look, and six action buttons (fire, ADS, jump, reload, dash,
 * interact, scanner, pause). Pure logic - the UI layer reads the public geometry to draw the
 * overlay, and the session forwards pointer events into {@link #touchDown}/{@link #touchDragged}/
 * {@link #touchUp}. Hardware keyboard + mouse remain the primary scheme; touch input auto-shows
 * the overlay when the first touch arrives.
 */
public final class TouchInputSource implements InputSource {
    private static final int ROLE_NONE = 0, ROLE_STICK = 1, ROLE_LOOK = 2, ROLE_BUTTON = 3;

    public static final class Button {
        public final GameAction action;
        public final String label;
        public float cx, cy, radius;
        public boolean down;

        Button(GameAction action, String label) {
            this.action = action;
            this.label = label;
        }
    }

    public static final class Stick {
        public float homeX, homeY, x, y, radius;
        public boolean active;
    }

    private final List<Button> buttons = new ArrayList<>();
    private final Map<GameAction, Button> buttonByAction = new EnumMap<>(GameAction.class);
    private final Stick stick = new Stick();
    private final Map<Integer, Integer> pointerRole = new java.util.HashMap<>();
    private final Map<Integer, Button> pointerButton = new java.util.HashMap<>();
    /** Buttons tapped since the last poll: guarantees a press edge even for sub-frame taps. */
    private final java.util.EnumSet<GameAction> latchedPresses = java.util.EnumSet.noneOf(GameAction.class);
    private int stickPointer = -1;
    private int lookPointer = -1;
    private float lookLastX, lookLastY;
    private float stickX, stickY;
    private float lookSensitivityRadPerPx = (float) Math.toRadians(0.085);
    /** User look-sensitivity multiplier (pause menu: 0.5x .. 2.0x). */
    private float lookSensitivity = 1f;
    private float width = 1280f, height = 720f, uiScale = 1f;
    private boolean visible;

    public TouchInputSource() {
        addButton(GameAction.FIRE, "FIRE");
        addButton(GameAction.ADS, "ADS");
        addButton(GameAction.JUMP, "JUMP");
        addButton(GameAction.RELOAD, "RELOAD");
        addButton(GameAction.DASH, "DASH");
        addButton(GameAction.INTERACT, "USE");
        addButton(GameAction.SCANNER, "SCAN");
        addButton(GameAction.PAUSE, "II");
        layout(1280f, 720f, 1f);
    }

    private void addButton(GameAction action, String label) {
        Button b = new Button(action, label);
        buttons.add(b);
        buttonByAction.put(action, b);
    }

    /** Recomputes on-screen control geometry for the current viewport (pixel coordinates, origin top-left). */
    public void layout(float viewportWidth, float viewportHeight, float scale) {
        this.width = viewportWidth;
        this.height = viewportHeight;
        this.uiScale = Math.max(0.6f, Math.min(scale, 2.2f));
        float s = uiScale;
        stick.radius = 96f * s;
        stick.homeX = 150f * s;
        stick.homeY = viewportHeight - 150f * s;
        if (!stick.active) {
            stick.x = stick.homeX;
            stick.y = stick.homeY;
        }
        place(GameAction.FIRE, viewportWidth - 118f * s, viewportHeight - 132f * s, 64f * s, "FIRE");
        place(GameAction.ADS, viewportWidth - 250f * s, viewportHeight - 100f * s, 44f * s, "ADS");
        place(GameAction.JUMP, viewportWidth - 118f * s, viewportHeight - 286f * s, 46f * s, "JUMP");
        place(GameAction.RELOAD, viewportWidth - 252f * s, viewportHeight - 214f * s, 40f * s, "RELOAD");
        place(GameAction.DASH, viewportWidth - 372f * s, viewportHeight - 108f * s, 40f * s, "DASH");
        place(GameAction.INTERACT, viewportWidth - 252f * s, viewportHeight - 336f * s, 40f * s, "USE");
        place(GameAction.SCANNER, viewportWidth - 122f * s, viewportHeight - 430f * s, 40f * s, "SCAN");
        place(GameAction.PAUSE, viewportWidth - 42f * s, 42f * s, 26f * s, "II");
    }

    private void place(GameAction action, float x, float y, float r, String label) {
        Button b = buttonByAction.get(action);
        b.cx = x;
        b.cy = y;
        b.radius = r;
    }

    public Stick stick() {
        return stick;
    }

    public List<Button> buttons() {
        return buttons;
    }

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    /** Multiplies touch look drag sensitivity (1.0 = default). Clamped to 0.25..4.0. */
    public void setLookSensitivity(float multiplier) {
        this.lookSensitivity = Math.max(0.25f, Math.min(4f, multiplier));
    }

    public float lookSensitivity() {
        return lookSensitivity;
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    private Button hitButton(float x, float y) {
        for (Button b : buttons) {
            float dx = x - b.cx, dy = y - b.cy;
            float rr = b.radius * 1.15f;
            if (dx * dx + dy * dy <= rr * rr) {
                return b;
            }
        }
        return null;
    }

    /** Forwards a touch-down event. Returns true when the touch was captured by the overlay. */
    public boolean touchDown(int pointer, float x, float y) {
        visible = true;
        Button b = hitButton(x, y);
        if (b != null) {
            pointerRole.put(pointer, ROLE_BUTTON);
            pointerButton.put(pointer, b);
            if (!b.down) {
                b.down = true;
            }
            latchedPresses.add(b.action);
            return true;
        }
        if (x < width * 0.42f && stickPointer < 0) {
            pointerRole.put(pointer, ROLE_STICK);
            stickPointer = pointer;
            stick.active = true;
            stick.x = x;
            stick.y = y;
            stick.homeX = Math.max(stick.radius + 10f, Math.min(x, width * 0.42f));
            stick.homeY = y;
            stickX = 0f;
            stickY = 0f;
            return true;
        }
        if (lookPointer < 0) {
            pointerRole.put(pointer, ROLE_LOOK);
            lookPointer = pointer;
            lookLastX = x;
            lookLastY = y;
            return true;
        }
        return false;
    }

    /** Forwards a drag; look deltas are accumulated directly into the pending look fields. */
    public void touchDragged(int pointer, float x, float y) {
        Integer role = pointerRole.get(pointer);
        if (role == null) {
            return;
        }
        if (role == ROLE_STICK) {
            float dx = x - stick.homeX, dy = y - stick.homeY;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            float max = stick.radius;
            if (len > max) {
                dx *= max / len;
                dy *= max / len;
            }
            stick.x = stick.homeX + dx;
            stick.y = stick.homeY + dy;
            stickX = dx / max;
            stickY = -dy / max; // screen Y grows downward; forward is up
        } else if (role == ROLE_LOOK) {
            // Screen Y grows downward, but InputState.lookDeltaY is positive upward (same convention
            // as mouse look), so a finger dragged up must produce a positive pitch delta.
            float scale = lookSensitivityRadPerPx * lookSensitivity;
            pendingLookX += (x - lookLastX) * scale;
            pendingLookY -= (y - lookLastY) * scale;
            lookLastX = x;
            lookLastY = y;
        }
    }

    /** Forwards a touch-up/cancel event. */
    public void touchUp(int pointer) {
        Integer role = pointerRole.remove(pointer);
        if (role == null) {
            return;
        }
        if (role == ROLE_STICK && pointer == stickPointer) {
            stickPointer = -1;
            stick.active = false;
            stick.x = stick.homeX;
            stick.y = stick.homeY;
            stickX = 0f;
            stickY = 0f;
        } else if (role == ROLE_LOOK && pointer == lookPointer) {
            lookPointer = -1;
        } else if (role == ROLE_BUTTON) {
            Button b = pointerButton.remove(pointer);
            if (b != null) {
                b.down = false;
            }
        }
    }

    /** Releases every active touch (called on pause / focus loss). */
    public void cancelAll() {
        for (Button b : buttons) {
            b.down = false;
        }
        pointerRole.clear();
        pointerButton.clear();
        stickPointer = -1;
        lookPointer = -1;
        stick.active = false;
        stickX = 0f;
        stickY = 0f;
        pendingLookX = 0f;
        pendingLookY = 0f;
        latchedPresses.clear();
    }

    private float pendingLookX, pendingLookY;

    @Override
    public void poll(InputState state, float dt) {
        if (!visible) {
            return;
        }
        boolean anyTouch = stick.active || lookPointer >= 0 || !pointerRole.isEmpty() || !latchedPresses.isEmpty();
        state.setMove(stick.active ? stickX : 0f, stick.active ? stickY : 0f);
        if (pendingLookX != 0f || pendingLookY != 0f) {
            state.addLook(pendingLookX, pendingLookY);
            pendingLookX = 0f;
            pendingLookY = 0f;
        }
        for (Button b : buttons) {
            // A tap may go down and up inside one frame; the latch makes it a one-frame press.
            if (b.down || latchedPresses.contains(b.action)) {
                if (!state.isHeld(b.action)) {
                    state.press(b.action);
                } else {
                    state.hold(b.action);
                }
            } else if (state.isHeld(b.action)) {
                state.release(b.action);
            }
        }
        latchedPresses.clear();
        if (anyTouch) {
            state.usingTouch = true;
            state.usingMouse = false;
        }
    }
}
