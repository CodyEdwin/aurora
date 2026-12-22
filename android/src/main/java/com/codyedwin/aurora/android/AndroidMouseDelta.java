package com.codyedwin.aurora.android;

import com.codyedwin.aurora.gameplay.input.MouseDeltaProvider;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Accumulates raw relative mouse motion delivered by Android's {@code MotionEvent}
 * {@code AXIS_RELATIVE_X / AXIS_RELATIVE_Y} (populated while pointer capture is active) and exposes
 * it to the engine through {@link MouseDeltaProvider}. Events arrive on the UI thread, the game
 * polls on its own thread, so the pending delta is swapped atomically.
 */
final class AndroidMouseDelta implements MouseDeltaProvider {
    private static final class Delta {
        float dx, dy;
    }

    private final AtomicReference<Delta> pending = new AtomicReference<>(new Delta());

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
}
