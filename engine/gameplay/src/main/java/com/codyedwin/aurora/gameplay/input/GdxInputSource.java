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
    private final float[] deltaScratch = new float[2];

    public GdxInputSource(InputBindings bindings, float sensitivityDegPerPixel) {
        this.bindings = bindings;
        this.sensitivityDegPerPixel = sensitivityDegPerPixel;
    }

    /** Android (or tests) can inject raw relative mouse motion here. */
    public void setMouseDeltaProvider(MouseDeltaProvider provider) {
        this.mouseDeltaProvider = provider;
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
        for (GameAction action : GameAction.values()) {
            int button = bindings.mouseButton(action);
            if (button < 0) {
                continue;
            }
            boolean down = input.isButtonPressed(button);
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
        // Only override axes when the hardware keyboard is actively driving them; touch input may
        // have already set analog values earlier in the composite poll.
        if (x != 0f || y != 0f || state.moveX == 0f && state.moveY == 0f) {
            state.setMove(x, y);
        }
        // --- relative mouse look ---
        if (lookActive) {
            float dxPx, dyPx;
            if (mouseDeltaProvider != null) {
                mouseDeltaProvider.consume(deltaScratch);
                dxPx = deltaScratch[0];
                dyPx = deltaScratch[1];
            } else if (input.isCursorCatched()) {
                dxPx = input.getDeltaX();
                dyPx = input.getDeltaY();
            } else {
                dxPx = 0f;
                dyPx = 0f;
            }
            if (dxPx != 0f || dyPx != 0f) {
                state.usingMouse = true;
                float scale = (float) Math.toRadians(sensitivityDegPerPixel);
                state.addLook(dxPx * scale, dyPx * scale);
            }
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
