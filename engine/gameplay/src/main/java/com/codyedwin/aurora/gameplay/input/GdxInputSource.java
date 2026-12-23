package com.codyedwin.aurora.gameplay.input;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

/**
 * Hardware keyboard + mouse input via LibGDX. Keys/buttons come from {@link Input}; mouse-look
 * uses relative motion: GLFW cursor deltas on desktop ({@code Gdx.input.getDeltaX/Y} while the
 * cursor is captured) or an injected {@link MouseDeltaProvider} on Android where relative
 * {@code AXIS_RELATIVE_X/Y} events are forwarded by the launcher.
 *
 * <p>Edge detection is done against the previous frame's held set, so sources never need
 * LibGDX-specific listeners.
 */
public final class GdxInputSource implements InputSource {
    private final InputBindings bindings;
    private final InputState previous = new InputState();
    private final float sensitivityDegPerPixel;
    private MouseDeltaProvider mouseDeltaProvider;
    private boolean enabled = true;
    private boolean lookActive = true;
    /**
     * Android's LibGDX backend reports every active touch pointer as mouse button LEFT through
     * {@code Input.isButtonPressed} (touch pointers are stored in the same {@code touched[]/button[]}
     * tables). When true, mouse buttons come exclusively from the injected hardware-mouse provider
     * so touching the screen never counts as holding the trigger.
     */
    private boolean touchPointersReportMouseButtons;
    /** User look-sensitivity multiplier applied to mouse look (1.0 = default). */
    private float lookSensitivity = 1f;
    private final float[] deltaScratch = new float[2];

    public GdxInputSource(InputBindings bindings, float sensitivityDegPerPixel) {
        this.bindings = bindings;
        this.sensitivityDegPerPixel = sensitivityDegPerPixel;
    }

    /** Android (or tests) can inject raw relative mouse motion here. */
    public void setMouseDeltaProvider(MouseDeltaProvider provider) {
        this.mouseDeltaProvider = provider;
    }

    /**
     * Enables the Android backend fix: ignore {@code Input.isButtonPressed} for mouse buttons
     * (touch pointers are reported there as LEFT) and read buttons from the hardware-mouse provider.
     */
    public void setTouchPointersReportMouseButtons(boolean value) {
        this.touchPointersReportMouseButtons = value;
    }

    /** Multiplies mouse look sensitivity (1.0 = default). Clamped to 0.25..4.0. */
    public void setLookSensitivity(float multiplier) {
        this.lookSensitivity = Math.max(0.25f, Math.min(4f, multiplier));
    }

    public void setSensitivityDegPerPixel(float value) {
        // sensitivity is mutable through the session settings in the future; keep field final via wrapper
    }

    public float sensitivity() {
        return sensitivityDegPerPixel;
    }

    /** Disables gameplay polling (menus consume input themselves) while keeping edges consistent. */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            previous.reset();
        }
    }

    /** When false (e.g. mouse not captured / pause overlay open) look deltas are ignored. */
    public void setLookActive(boolean active) {
        this.lookActive = active;
    }

    @Override
    public void poll(InputState state, float dt) {
        if (!enabled) {
            return;
        }
        Input input = Gdx.input;
        // --- keyboard actions ---
        for (GameAction action : GameAction.values()) {
            int key = bindings.key(action);
            boolean down = key >= 0 && input.isKeyPressed(key);
            applyButton(state, action, down);
        }
        // --- mouse buttons ---
        // Android pointer capture delivers mouse buttons through captured-pointer events, not the
        // touch pipeline, so the injected provider may expose them via MouseButtons. OR it with
        // LibGDX's state so desktop / non-captured clicks keep working unchanged.
        MouseButtons hwButtons = mouseDeltaProvider instanceof MouseButtons mb ? mb : null;
        for (GameAction action : GameAction.values()) {
            int button = bindings.mouseButton(action);
            if (button < 0) {
                continue;
            }
            boolean down = touchPointersReportMouseButtons
                    ? (hwButtons != null && hwButtons.isPressed(button))
                    : (input.isButtonPressed(button) || (hwButtons != null && hwButtons.isPressed(button)));
            applyButton(state, action, down);
        }
        // --- analog movement axes ---
        float x = 0f, y = 0f;
        if (input.isKeyPressed(bindings.key(GameAction.MOVE_RIGHT))) x += 1f;
        if (input.isKeyPressed(bindings.key(GameAction.MOVE_LEFT))) x -= 1f;
        if (input.isKeyPressed(bindings.key(GameAction.MOVE_FORWARD))) y += 1f;
        if (input.isKeyPressed(bindings.key(GameAction.MOVE_BACK))) y -= 1f;
        if (x != 0f || y != 0f) {
            state.usingTouch = false;
        }
        if (x != 0f || y != 0f || input.isKeyPressed(bindings.key(GameAction.SPRINT))) {
            state.usingMouse = true;
        }
        // Always write the current hardware axes. Each source owns an isolated InputState in
        // CompositeInputSource, so clearing to 0 on key release is required (a conditional write
        // left the last non-zero axis stuck and made the player walk forever after releasing W).
        state.setMove(x, y);
        // --- relative mouse look ---
        // Always drain the provider so motion accumulated while look is inactive (pause menu,
        // inventory) is discarded instead of jerking the camera on resume.
        float dxPx = 0f, dyPx = 0f;
        if (mouseDeltaProvider != null) {
            mouseDeltaProvider.consume(deltaScratch);
            if (lookActive) {
                dxPx = deltaScratch[0];
                dyPx = deltaScratch[1];
            }
        } else if (lookActive && input.isCursorCatched()) {
            dxPx = input.getDeltaX();
            dyPx = input.getDeltaY();
        }
        if (lookActive && (dxPx != 0f || dyPx != 0f)) {
            state.usingMouse = true;
            float scale = (float) Math.toRadians(sensitivityDegPerPixel) * lookSensitivity;
            // Screen/mouse dy is positive downward (Android AXIS_RELATIVE_Y, GLFW cursor delta);
            // InputState.lookDeltaY is positive upward, so invert Y here.
            state.addLook(dxPx * scale, -dyPx * scale);
        }
    }

    private void applyButton(InputState state, GameAction action, boolean down) {
        boolean was = previous.isHeld(action);
        if (down && !was) {
            state.press(action);
        } else if (down) {
            state.hold(action);
        } else if (was) {
            state.release(action);
        }
        if (down != was) {
            if (down) {
                previous.press(action);
            } else {
                previous.release(action);
            }
        }
    }
}
