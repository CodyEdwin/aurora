package com.codyedwin.aurora.core.time;

/**
 * Frame clock with delta clamping, smoothed/unsmoothed deltas, time scaling, an accumulator for
 * fixed-step simulation and a simple rolling FPS estimate.
 */
public final class FrameTime {
    private final float maxDelta;
    private final float fixedStep;
    private float rawDelta;
    private float delta;
    private float elapsed;
    private float fixedAccumulator;
    private long frame;
    private float fpsSmoothing = 0.1f;
    private float smoothedFps = 60f;
    private float timeScale = 1f;

    public FrameTime() {
        this(0.1f, 1f / 60f);
    }

    public FrameTime(float maxDelta, float fixedStep) {
        this.maxDelta = maxDelta;
        this.fixedStep = fixedStep;
    }

    /** Advances the clock with the raw frame delta in seconds. Returns the scaled, clamped delta. */
    public float tick(float rawDeltaSeconds) {
        float raw = Math.max(0f, rawDeltaSeconds);
        rawDelta = raw;
        float clamped = Math.min(raw, maxDelta);
        delta = clamped * timeScale;
        elapsed += delta;
        fixedAccumulator += delta;
        frame++;
        if (raw > 0f) {
            float instantaneous = 1f / raw;
            smoothedFps += (instantaneous - smoothedFps) * fpsSmoothing;
        }
        return delta;
    }

    /** Consumes one fixed step from the accumulator if available. */
    public boolean nextFixedStep() {
        if (fixedAccumulator >= fixedStep) {
            fixedAccumulator -= fixedStep;
            return true;
        }
        return false;
    }

    /** Number of whole fixed steps currently available (capped to avoid spiral of death). */
    public int consumeFixedSteps(int maxSteps) {
        int steps = 0;
        while (steps < maxSteps && fixedAccumulator >= fixedStep) {
            fixedAccumulator -= fixedStep;
            steps++;
        }
        if (steps == maxSteps) {
            fixedAccumulator = Math.min(fixedAccumulator, fixedStep);
        }
        return steps;
    }

    public float rawDelta() {
        return rawDelta;
    }

    /** Scaled and clamped delta in seconds. */
    public float delta() {
        return delta;
    }

    public float fixedStep() {
        return fixedStep;
    }

    public float elapsed() {
        return elapsed;
    }

    public long frame() {
        return frame;
    }

    public float fps() {
        return smoothedFps;
    }

    public float timeScale() {
        return timeScale;
    }

    public void setTimeScale(float timeScale) {
        this.timeScale = Math.max(0f, timeScale);
    }

    public void reset() {
        rawDelta = 0f;
        delta = 0f;
        elapsed = 0f;
        fixedAccumulator = 0f;
        frame = 0;
        smoothedFps = 60f;
    }
}
