package com.codyedwin.aurora.core.math;

/** Interpolation and easing helpers. */
public final class Easing {
    private Easing() {
    }

    public static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    public static float clamp(float v, float min, float max) {
        return v < min ? min : Math.min(v, max);
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** Frame-rate independent exponential smoothing factor for a rate constant (1/seconds). */
    public static float dampFactor(float rate, float dt) {
        return 1f - (float) Math.exp(-rate * dt);
    }

    /** Frame-rate independent smoothing toward a target value. */
    public static float damp(float current, float target, float rate, float dt) {
        return lerp(current, target, dampFactor(rate, dt));
    }

    public static float smoothstep(float edge0, float edge1, float x) {
        float t = clamp01((x - edge0) / (edge1 - edge0));
        return t * t * (3f - 2f * t);
    }

    public static float smootherstep(float edge0, float edge1, float x) {
        float t = clamp01((x - edge0) / (edge1 - edge0));
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    public static float easeInOutCubic(float t) {
        t = clamp01(t);
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    public static float easeOutCubic(float t) {
        t = clamp01(t);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    public static float easeInCubic(float t) {
        t = clamp01(t);
        return t * t * t;
    }

    public static float easeOutExpo(float t) {
        t = clamp01(t);
        return t >= 1f ? 1f : 1f - (float) Math.pow(2f, -10f * t);
    }

    /** Shortest angular difference from {@code from} to {@code to} in radians. */
    public static float angleDelta(float from, float to) {
        float d = (to - from) % 6.2831855f;
        if (d > 3.1415927f) d -= 6.2831855f;
        if (d < -3.1415927f) d += 6.2831855f;
        return d;
    }

    /** Moves {@code current} toward {@code target} by at most {@code maxDelta}. */
    public static float moveToward(float current, float target, float maxDelta) {
        float d = target - current;
        if (Math.abs(d) <= maxDelta) {
            return target;
        }
        return current + Math.signum(d) * maxDelta;
    }
}
