package com.codyedwin.aurora.android;

import com.codyedwin.aurora.gameplay.input.MouseButtons;
import com.codyedwin.aurora.gameplay.input.MouseDeltaProvider;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Accumulates raw relative mouse motion delivered by Android's {@code MotionEvent}
 * {@code AXIS_RELATIVE_X / AXIS_RELATIVE_Y} (populated while pointer capture is active) and exposes
 * it to the engine through {@link MouseDeltaProvider}. Events arrive on the UI thread, the game
 * polls on its own thread, so the pending delta is swapped atomically.
 */
final class AndroidMouseDelta implements MouseDeltaProvider, MouseButtons {
    private static final class Delta {
        float dx, dy;
    }

    private final AtomicReference<Delta> pending = new AtomicReference<>(new Delta());
    // Bitset of held buttons indexed by LibGDX Input.Buttons (0=left, 1=right, 2=middle).
    private volatile int buttonsHeld;

    /** Records a captured-pointer button press/release (UI thread). */
    void setButton(int libgdxButton, boolean down) {
        int bit = 1 << Math.max(0, Math.min(7, libgdxButton));
        synchronized (this) {
            if (down) {
                buttonsHeld |= bit;
            } else {
                buttonsHeld &= ~bit;
            }
        }
    }

    /** Drops all held buttons (called when pointer capture is released / gameplay pauses). */
    void clearButtons() {
        buttonsHeld = 0;
    }

    @Override
    public boolean isPressed(int button) {
        return button >= 0 && button < 8 && (buttonsHeld & (1 << button)) != 0;
    }

    /** Called from the view's generic motion listener (UI thread). */
    void add(float dx, float dy) {
        Delta cur = pending.get();
        Delta next = new Delta();
        // Best-effort accumulate; a lost update under extreme contention is imperceptible for look.
        next.dx = cur.dx + dx;
        next.dy = cur.dy + dy;
        pending.set(next);
    }

    /** Called by {@code GdxInputSource} once per frame (game thread). */
    @Override
    public void consume(float[] out) {
        Delta d = pending.getAndSet(new Delta());
        out[0] = d.dx;
        out[1] = d.dy;
    }

    /** Drops pending relative motion (e.g. when pointer capture is released or gameplay pauses). */
    void clear() {
        pending.set(new Delta());
    }
}
