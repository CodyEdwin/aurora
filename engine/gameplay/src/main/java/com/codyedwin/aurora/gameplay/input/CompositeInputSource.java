package com.codyedwin.aurora.gameplay.input;

import java.util.List;

/**
 * Polls several input sources into isolated per-source states and merges them into the target
 * state: buttons are OR-ed with proper edge detection, analog movement prefers the touch stick
 * while touch is active, look deltas from all sources are summed. Isolating sources prevents one
 * device from releasing a button another device is still holding (e.g. hardware mouse + touch).
 */
public final class CompositeInputSource implements InputSource {
    private final InputSource[] sources;
    private final InputState[] states;

    public CompositeInputSource(InputSource... sources) {
        this.sources = sources.clone();
        this.states = new InputState[sources.length];
        for (int i = 0; i < sources.length; i++) {
            states[i] = new InputState();
        }
    }

    @Override
    public void poll(InputState target, float dt) {
        for (int i = 0; i < sources.length; i++) {
            states[i].endFrame();
            sources[i].poll(states[i], dt);
        }
        // --- buttons: OR of held state with edge detection against the target's previous state ---
        for (GameAction action : GameAction.values()) {
            boolean heldAny = false;
            boolean pressedAny = false;
            for (InputState s : states) {
                heldAny |= s.isHeld(action);
                pressedAny |= s.wasPressed(action);
            }
            if (heldAny) {
                if (!target.isHeld(action) || pressedAny) {
                    target.press(action);
                } else {
                    target.hold(action);
                }
            } else if (target.isHeld(action)) {
                target.release(action);
            }
        }
        // --- analog movement / look ---
        float mx = 0f, my = 0f;
        boolean touchDrivingMove = false;
        for (InputState s : states) {
            if (s.usingTouch && (s.moveX != 0f || s.moveY != 0f)) {
                mx += s.moveX;
                my += s.moveY;
                touchDrivingMove = true;
            }
        }
        if (!touchDrivingMove) {
            for (InputState s : states) {
                if (!s.usingTouch) {
                    mx += s.moveX;
                    my += s.moveY;
                }
            }
        }
        target.setMove(mx, my);
        for (InputState s : states) {
            target.addLook(s.lookDeltaX, s.lookDeltaY);
            target.usingMouse |= s.usingMouse;
            target.usingTouch |= s.usingTouch;
        }
        if (touchDrivingMove || target.usingTouch && target.lookDeltaX != 0f && !target.usingMouse) {
            // Look dragged on the touch overlay counts as touch usage.
        }
    }
}
