package com.codyedwin.aurora.gameplay.input;

/**
 * Supplies raw relative mouse motion in pixels since the last frame. Desktop reads GLFW's captured
 * cursor deltas; Android forwards {@code MotionEvent.AXIS_RELATIVE_X/Y} (with pointer capture) into
 * this provider from the platform launcher.
 */
@FunctionalInterface
public interface MouseDeltaProvider {
    /** Writes dx (right positive) and dy (down positive) into {@code out[0]} / {@code out[1]} and resets the accumulator. */
    void consume(float[] out);
}
