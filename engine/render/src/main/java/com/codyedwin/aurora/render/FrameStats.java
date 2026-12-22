package com.codyedwin.aurora.render;

import java.util.Arrays;

/**
 * Lightweight frame-time window used for on-device performance telemetry. Pure logic (no GL/Gdx),
 * so it is unit-tested and can be fed raw frame times from any backend without allocation per
 * frame beyond the fixed ring buffer.
 *
 * <p>Typical use: record every interactive frame with {@link #record(float)}, then every couple of
 * seconds read {@link #fps()}, {@link #averageSeconds()}, {@link #p95Seconds()} and
 * {@link #maxSeconds()} for a log line, and call {@link #reset()} to start a fresh window.
 */
public final class FrameStats {
    private static final int CAPACITY = 512;
    private final float[] samples = new float[CAPACITY];
    private int count;
    private int cursor;
    private double sum;

    /** Records one frame duration in seconds. Non-positive samples (clock glitches) are ignored. */
    public void record(float frameSeconds) {
        if (!(frameSeconds > 0f) || Float.isInfinite(frameSeconds)) {
            return;
        }
        if (count == CAPACITY) {
            // Ring buffer: drop the oldest sample from the running sum before overwriting it.
            sum -= samples[cursor];
        } else {
            count++;
        }
        samples[cursor] = frameSeconds;
        sum += frameSeconds;
        cursor = (cursor + 1) % CAPACITY;
    }

    public void reset() {
        count = 0;
        cursor = 0;
        sum = 0.0;
    }

    public int count() {
        return count;
    }

    public float averageSeconds() {
        return count == 0 ? 0f : (float) (sum / count);
    }

    /** Frames per second implied by the average frame time over this window. */
    public float fps() {
        float avg = averageSeconds();
        return avg > 0f ? 1f / avg : 0f;
    }

    public float maxSeconds() {
        float max = 0f;
        for (int i = 0; i < count; i++) {
            if (samples[i] > max) {
                max = samples[i];
            }
        }
        return max;
    }

    /**
     * Nearest-rank percentile (e.g. {@code percentileSeconds(0.95f)} for the 95th percentile).
     * Returns 0 when no samples were recorded.
     */
    public float percentileSeconds(float percentile) {
        if (count == 0) {
            return 0f;
        }
        float[] sorted = Arrays.copyOf(samples, count);
        Arrays.sort(sorted);
        float p = Math.max(0f, Math.min(1f, percentile));
        int rank = (int) Math.ceil(p * count) - 1;
        return sorted[Math.max(0, Math.min(count - 1, rank))];
    }

    /** Convenience wrapper for the 95th percentile in seconds. */
    public float p95Seconds() {
        return percentileSeconds(0.95f);
    }
}
