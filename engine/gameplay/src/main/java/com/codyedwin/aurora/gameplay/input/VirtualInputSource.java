package com.codyedwin.aurora.gameplay.input;

/**
 * Scriptable input source for unit tests, headless simulations and the screenshot harness. Callers
 * drive the exposed {@link InputState} directly (hold/press/release/move/look) and the poll simply
 * keeps those values; edges are cleared by the simulation's end-of-frame call.
 */
public final class VirtualInputSource implements InputSource {
    private final InputState state = new InputState();

    public InputState state() {
        return state;
    }

    @Override
    public void poll(InputState target, float dt) {
        // Copy persistent values (held buttons, analog axes) from our state into the target,
        // preserving any edges the target has not consumed yet.
        for (GameAction a : GameAction.values()) {
            if (state.isHeld(a)) {
                if (!target.isHeld(a)) {
                    target.press(a);
                }
            } else if (target.isHeld(a)) {
                target.release(a);
            }
        }
        target.moveX = state.moveX;
        target.moveY = state.moveY;
    }

    // ---- convenience helpers for tests/harness ----

    public VirtualInputSource hold(GameAction a) {
        state.press(a);
        return this;
    }

    public VirtualInputSource release(GameAction a) {
        state.release(a);
        return this;
    }

    public VirtualInputSource tap(GameAction a) {
        state.press(a);
        return this;
    }

    public VirtualInputSource move(float x, float y) {
        state.setMove(x, y);
        return this;
    }

    public VirtualInputSource look(float dxRadians, float dyRadians) {
        state.addLook(dxRadians, dyRadians);
        return this;
    }
}
