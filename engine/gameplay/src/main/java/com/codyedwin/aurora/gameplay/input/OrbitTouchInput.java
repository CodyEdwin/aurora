package com.codyedwin.aurora.gameplay.input;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Touch flight controls for Vesper Orbit on Android: a floating left virtual stick steers
 * yaw/pitch (converted to per-frame look deltas in radians, scaled by the blueprint's turn rate in
 * {@link com.codyedwin.aurora.gameplay.orbit.OrbitSimulation}), while seven right-side buttons cover
 * throttle up/down, roll left/right, fire, boost and dock.
 *
 * <p>Pure logic: it implements {@link InputSource}, exposes its geometry for
 * {@link com.codyedwin.aurora.ui.OrbitHud} to draw the overlay, and never touches GL or libGDX.
 * Hardware keyboard + mouse remain the primary scheme; the overlay auto-shows on the first touch
 * (and is enabled by default on Android by the host game).
 */
public final class OrbitTouchInput implements InputSource {
    /** Logical actions offered by the orbit overlay, in draw order. */
    public enum Control {
        FIRE("FIRE", GameAction.FIRE, 64f, -118f, -132f),
        BOOST("BOOST", GameAction.SPRINT, 44f, -250f, -100f),
        DOCK("DOCK", GameAction.INTERACT, 44f, -374f, -100f),
        THR_UP("THR +", GameAction.MOVE_FORWARD, 40f, -112f, -292f),
        THR_DOWN("THR -", GameAction.MOVE_BACK, 40f, -112f, -396f),
        ROLL_L("ROLL L", GameAction.MOVE_LEFT, 36f, -246f, -220f),
        ROLL_R("ROLL R", GameAction.MOVE_RIGHT, 36f, -246f, -316f),
        MINE("MINE", GameAction.ALT_FIRE, 40f, -374f, -220f);

        public final String label;
        public final GameAction action;
        /** Design radius and anchor offset from the bottom-right viewport corner (at 720p, s = 1). */
        public final float radius, offsetX, offsetY;

        Control(String label, GameAction action, float radius, float offsetX, float offsetY) {
            this.label = label;
            this.action = action;
            this.radius = radius;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
        }
    }

    /** A round on-screen button; the HUD reads {@link #cx}/{@link #cy}/{@link #radius}. */
    public static final class Button {
        public final Control control;
        public final String label;
        public float cx, cy, radius;
        public boolean down;

        Button(Control control) {
            this.control = control;
            this.label = control.label;
        }
    }

    /** Floating virtual stick on the left half of the screen. */
    public static final class Stick {
        public float homeX, homeY, x, y, radius;
        public boolean active;
        /** Normalised deflection: x right positive, y up positive, clamped to the unit circle. */
        public float axisX, axisY;
    }

    private static final int ROLE_STICK = 1, ROLE_BUTTON = 2;
    /** Full-deflection steering rates (radians per second of look delta). */
    public static final float STEER_YAW_RAD_PER_SEC = 1.75f;
    public static final float STEER_PITCH_RAD_PER_SEC = 1.30f;
    /** Fraction of the viewport width that acts as the stick zone. */
    public static final float STICK_ZONE = 0.46f;

    private final List<Button> buttons = new ArrayList<>();
    private final Map<Control, Button> byControl = new EnumMap<>(Control.class);
    private final Stick stick = new Stick();
    private final Map<Integer, Integer> pointerRole = new HashMap<>();
    private final Map<Integer, Button> pointerButton = new HashMap<>();
    private int stickPointer = -1;
    private float width = 1280f, height = 720f, uiScale = 1f;
    private boolean visible;
    /** Interior walking: the stick drives walk movement instead of flight look. */
    private boolean walkMode;
    /** User look-sensitivity multiplier applied to analog steering (1.0 = default). */
    private float steerSensitivity = 1f;
    /** Controls tapped since the last poll (sub-frame taps still produce a press edge). */
    private final java.util.EnumSet<Control> latchedPresses = java.util.EnumSet.noneOf(Control.class);

    /** Multiplies analog steering sensitivity (1.0 = default). Clamped to 0.25..4.0. */
    public void setSteerSensitivity(float multiplier) {
        this.steerSensitivity = Math.max(0.25f, Math.min(4f, multiplier));
    }

    public OrbitTouchInput() {
        for (Control c : Control.values()) {
            Button b = new Button(c);
            buttons.add(b);
            byControl.put(c, b);
        }
        layout(1280f, 720f, 1f);
    }

    /** Recomputes overlay geometry for the current viewport (pixels, origin top-left). */
    public void layout(float viewportWidth, float viewportHeight, float scale) {
        this.width = Math.max(1f, viewportWidth);
        this.height = Math.max(1f, viewportHeight);
        this.uiScale = Math.max(0.6f, Math.min(scale, 2.2f));
        float s = uiScale;
        stick.radius = 96f * s;
        stick.homeX = 150f * s;
        stick.homeY = height - 150f * s;
        for (Button b : buttons) {
            b.radius = b.control.radius * s;
            b.cx = width + b.control.offsetX * s;
            b.cy = height + b.control.offsetY * s;
        }
        if (!stick.active) {
            stick.x = stick.homeX;
            stick.y = stick.homeY;
        }
    }

    public Stick stick() {
        return stick;
    }

    public List<Button> buttons() {
        return buttons;
    }

    public Button button(Control control) {
        return byControl.get(control);
    }

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    /** Switches the stick between flight look (false) and interior walk movement (true). */
    public void setWalkMode(boolean walkMode) {
        this.walkMode = walkMode;
    }

    public boolean isWalkMode() {
        return walkMode;
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    public float uiScale() {
        return uiScale;
    }

    /** True while a pointer is captured by the orbit overlay (stick or button). */
    public boolean isTouched(int pointer) {
        return pointerRole.containsKey(pointer);
    }

    private Button hitButton(float x, float y) {
        for (Button b : buttons) {
            float dx = x - b.cx, dy = y - b.cy;
            float rr = b.radius * 1.18f;
            if (dx * dx + dy * dy <= rr * rr) {
                return b;
            }
        }
        return null;
    }

    /**
     * Forwards a touch-down. Buttons capture immediately; a touch on the left stick zone grabs a
     * floating stick centred on the finger. Returns true when the overlay consumed the touch.
     */
    public boolean touchDown(int pointer, float x, float y) {
        visible = true;
        if (pointerRole.containsKey(pointer)) {
            return true;
        }
        Button b = hitButton(x, y);
        if (b != null) {
            pointerRole.put(pointer, ROLE_BUTTON);
            pointerButton.put(pointer, b);
            b.down = true;
            latchedPresses.add(b.control);
            return true;
        }
        if (x < width * STICK_ZONE && stickPointer < 0) {
            pointerRole.put(pointer, ROLE_STICK);
            stickPointer = pointer;
            stick.active = true;
            stick.homeX = Math.max(stick.radius + 10f, Math.min(x, width * STICK_ZONE - 10f));
            stick.homeY = Math.max(stick.radius + 10f, Math.min(y, height - stick.radius - 10f));
            stick.x = stick.homeX;
            stick.y = stick.homeY;
            stick.axisX = 0f;
            stick.axisY = 0f;
            return true;
        }
        return false;
    }

    /** Forwards a drag: moves the captured stick (clamped to its radius) or ignores non-overlay touches. */
    public boolean touchDragged(int pointer, float x, float y) {
        Integer role = pointerRole.get(pointer);
        if (role == null) {
            return false;
        }
        if (role == ROLE_STICK && pointer == stickPointer) {
            float dx = x - stick.homeX, dy = y - stick.homeY;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            float max = stick.radius;
            if (len > max) {
                dx *= max / len;
                dy *= max / len;
            }
            stick.x = stick.homeX + dx;
            stick.y = stick.homeY + dy;
            stick.axisX = dx / max;
            stick.axisY = -dy / max; // screen Y grows downward; stick up = pitch up
        }
        return true;
    }

    /** Forwards a touch-up/cancel: releases the captured button or recentres the floating stick. */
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
            stick.axisX = 0f;
            stick.axisY = 0f;
        } else if (role == ROLE_BUTTON) {
            Button b = pointerButton.remove(pointer);
            if (b != null) {
                b.down = false;
                // A second finger may still be holding the same control (unlikely but handled).
                for (Button other : pointerButton.values()) {
                    if (other == b) {
                        b.down = true;
                        break;
                    }
                }
            }
        }
    }

    /** Releases every captured touch (called when leaving orbit, pausing, or on focus loss). */
    public void cancelAll() {
        pointerRole.clear();
        pointerButton.clear();
        for (Button b : buttons) {
            b.down = false;
        }
        stickPointer = -1;
        stick.active = false;
        stick.x = stick.homeX;
        stick.y = stick.homeY;
        stick.axisX = 0f;
        stick.axisY = 0f;
        latchedPresses.clear();
    }

    private boolean isDown(Control c) {
        return byControl.get(c).down || latchedPresses.contains(c);
    }

    @Override
    public void poll(InputState state, float dt) {
        if (!visible) {
            return;
        }
        float step = Math.max(0f, Math.min(dt, 0.1f));
        if (walkMode) {
            // Interior walking: the floating stick becomes a walk pad (x strafe, y forward).
            state.setMove(stick.active ? stick.axisX : 0f, stick.active ? stick.axisY : 0f);
        } else if (stick.active && (stick.axisX != 0f || stick.axisY != 0f)) {
            // Analog steering: full deflection turns at the designed rad/s; OrbitSimulation scales
            // by the ship's turn rate, exactly like mouse look deltas.
            state.addLook(stick.axisX * STEER_YAW_RAD_PER_SEC * step * steerSensitivity,
                    stick.axisY * STEER_PITCH_RAD_PER_SEC * step * steerSensitivity);
        }
        // Throttle, roll, fire, boost and dock are held actions; pressing edges are generated on the
        // first poll after touch-down so INTERACT (dock) fires once per tap.
        apply(state, GameAction.FIRE, isDown(Control.FIRE));
        apply(state, GameAction.SPRINT, isDown(Control.BOOST));
        apply(state, GameAction.INTERACT, isDown(Control.DOCK));
        apply(state, GameAction.MOVE_FORWARD, isDown(Control.THR_UP));
        apply(state, GameAction.MOVE_BACK, isDown(Control.THR_DOWN));
        apply(state, GameAction.MOVE_LEFT, isDown(Control.ROLL_L));
        apply(state, GameAction.MOVE_RIGHT, isDown(Control.ROLL_R));
        apply(state, GameAction.ALT_FIRE, isDown(Control.MINE));
        boolean tapped = !latchedPresses.isEmpty();
        latchedPresses.clear();
        if (stick.active || !pointerRole.isEmpty() || tapped) {
            state.usingTouch = true;
            state.usingMouse = false;
        }
    }

    private static void apply(InputState state, GameAction action, boolean down) {
        if (down) {
            if (!state.isHeld(action)) {
                state.press(action);
            } else {
                state.hold(action);
            }
        } else if (state.isHeld(action)) {
            state.release(action);
        }
    }
}
