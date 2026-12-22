package com.codyedwin.aurora.gameplay.input;

/**
 * Per-frame snapshot of player intent consumed by the simulation. Movement axes are analog
 * (-1..1), look deltas are in radians, button state keeps held/pressed/released edges so systems
 * can distinguish taps from holds. {@link #endFrame()} clears one-shot edges after the simulation
 * has processed the frame.
 */
public final class InputState {
    private final int actionCount = GameAction.values().length;
    private final boolean[] held = new boolean[actionCount];
    private final boolean[] pressed = new boolean[actionCount];
    private final boolean[] released = new boolean[actionCount];

    /** +1 strafes right, -1 left. */
    public float moveX;
    /** +1 moves forward, -1 backward. */
    public float moveY;
    /** Look delta around Y in radians (positive turns right). */
    public float lookDeltaX;
    /** Look delta around X in radians (positive looks up). */
    public float lookDeltaY;
    /** Set by input sources when a hardware mouse is driving the camera (hides touch hints etc.). */
    public boolean usingMouse;
    /** Set while the player is touching the on-screen controls. */
    public boolean usingTouch;

    public boolean isHeld(GameAction action) {
        return held[action.ordinal()];
    }

    public boolean wasPressed(GameAction action) {
        return pressed[action.ordinal()];
    }

    public boolean wasReleased(GameAction action) {
        return released[action.ordinal()];
    }

    /** Marks an action as pressed this frame (also sets held). */
    public void press(GameAction action) {
        int i = action.ordinal();
        if (!held[i]) {
            pressed[i] = true;
        }
        held[i] = true;
    }

    /** Marks an action as still held (no edge). */
    public void hold(GameAction action) {
        held[action.ordinal()] = true;
    }

    /** Marks an action as released this frame. */
    public void release(GameAction action) {
        int i = action.ordinal();
        if (held[i]) {
            released[i] = true;
        }
        held[i] = false;
    }

    public void setMove(float x, float y) {
        moveX = clamp(x);
        moveY = clamp(y);
    }

    public void addLook(float dxRadians, float dyRadians) {
        lookDeltaX += dxRadians;
        lookDeltaY += dyRadians;
    }

    private static float clamp(float v) {
        return v < -1f ? -1f : Math.min(v, 1f);
    }

    /** Clears one-shot edges and look deltas; held buttons and move axes persist until the next poll. */
    public void endFrame() {
        java.util.Arrays.fill(pressed, false);
        java.util.Arrays.fill(released, false);
        lookDeltaX = 0f;
        lookDeltaY = 0f;
    }

    /** Clears everything (used when switching screens or releasing capture). */
    public void reset() {
        java.util.Arrays.fill(held, false);
        endFrame();
        moveX = 0f;
        moveY = 0f;
        usingTouch = false;
    }
}
