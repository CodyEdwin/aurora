package com.codyedwin.aurora.render;

import com.codyedwin.aurora.core.math.Easing;

/**
 * Adaptive resolution controller: watches raw frame times over fixed sampling windows and adjusts
 * the renderer's internal resolution scale to hold a playable frame rate. Pure logic (no GL), so it
 * is unit-tested and can drive any backend.
 *
 * <p>Policy: once per {@code windowSeconds} the average frame time is compared with
 * {@code targetFrameSeconds}; slower than target reduces the scale by {@code dropStep}, faster than
 * {@code fastRatio * target} raises it by {@code raiseStep} (hysteresis band in between). Single
 * long frames (asset loads, GC pauses, level streaming) are ignored so they do not cause false
 * drops. The scale is always clamped to [{@code minScale}, {@code baseScale}].
 */
public final class PerformanceGovernor {
    private final float minScale;
    private final float targetFrameSeconds;
    private final float windowSeconds;
    private final float dropStep;
    private final float raiseStep;
    private final float fastRatio;
    private final float hitchSeconds;

    private float currentScale;
    private float windowTime;
    private int windowFrames;
    private float lastAverageFrameSeconds;
    private int drops;
    private int raises;

    /**
     * @param minScale  lowest allowed resolution scale (e.g. 0.45)
     * @param targetFps frame rate the governor tries to hold (e.g. 42 on mobile, 55 on desktop)
     */
    public PerformanceGovernor(float minScale, float targetFps) {
        this(minScale, 1f / targetFps, 1.0f, 0.08f, 0.05f, 0.78f, 0.5f);
    }

    public PerformanceGovernor(float minScale, float targetFrameSeconds, float windowSeconds, float dropStep,
                               float raiseStep, float fastRatio, float hitchSeconds) {
        this.minScale = Math.max(0.2f, minScale);
        this.targetFrameSeconds = targetFrameSeconds;
        this.windowSeconds = Math.max(0.1f, windowSeconds);
        this.dropStep = dropStep;
        this.raiseStep = raiseStep;
        this.fastRatio = fastRatio;
        this.hitchSeconds = hitchSeconds;
        this.currentScale = 1f;
    }

    /** Resets the governor to a new base resolution scale (call on start, respawn or quality change). */
    public void reset(float baseScale) {
        this.currentScale = Easing.clamp(baseScale, minScale, 1f);
        this.windowTime = 0f;
        this.windowFrames = 0;
        this.lastAverageFrameSeconds = 0f;
        this.drops = 0;
        this.raises = 0;
    }

    /**
     * Records one frame's raw duration and returns the effective render scale to use next frame.
     *
     * @param frameSeconds raw (unclamped) frame time in seconds
     * @param baseScale    the quality preset's nominal render scale
     */
    public float update(float frameSeconds, float baseScale) {
        float base = Easing.clamp(baseScale, minScale, 1f);
        if (currentScale <= 0f || currentScale > base) {
            // First call or base scale lowered: snap into range.
            currentScale = Math.min(currentScale <= 0f ? base : currentScale, base);
            if (currentScale < minScale) {
                currentScale = minScale;
            }
        }
        if (frameSeconds <= 0f || frameSeconds > hitchSeconds) {
            return currentScale; // invalid sample or one-off hitch: ignore
        }
        windowTime += frameSeconds;
        windowFrames++;
        if (windowFrames <= 0 || windowTime < windowSeconds) {
            return currentScale;
        }
        float average = windowTime / windowFrames;
        lastAverageFrameSeconds = average;
        if (average > targetFrameSeconds) {
            float next = Math.max(minScale, currentScale - dropStep);
            if (next < currentScale) {
                drops++;
            }
            currentScale = next;
        } else if (average < targetFrameSeconds * fastRatio) {
            float next = Math.min(base, currentScale + raiseStep);
            if (next > currentScale) {
                raises++;
            }
            currentScale = next;
        }
        windowTime = 0f;
        windowFrames = 0;
        return currentScale;
    }

    public float currentScale() {
        return currentScale;
    }

    public float minScale() {
        return minScale;
    }

    public float targetFrameSeconds() {
        return targetFrameSeconds;
    }

    /** Average frame time measured over the last completed sampling window (seconds). */
    public float lastAverageFrameSeconds() {
        return lastAverageFrameSeconds;
    }

    public boolean isAtMinimum() {
        return currentScale <= minScale + 1e-5f;
    }

    public int dropCount() {
        return drops;
    }

    public int raiseCount() {
        return raises;
    }
}
