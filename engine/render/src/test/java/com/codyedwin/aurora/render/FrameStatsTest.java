package com.codyedwin.aurora.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FrameStatsTest {
    @Test
    void emptyWindowReturnsZero() {
        FrameStats s = new FrameStats();
        assertEquals(0, s.count());
        assertEquals(0f, s.averageSeconds(), 1e-6f);
        assertEquals(0f, s.fps(), 1e-6f);
        assertEquals(0f, s.p95Seconds(), 1e-6f);
        assertEquals(0f, s.maxSeconds(), 1e-6f);
    }

    @Test
    void computesAverageFpsMaxAndPercentile() {
        FrameStats s = new FrameStats();
        // 10 frames at 20 ms, 10 frames at 40 ms -> avg 30 ms, max 40 ms, p95 40 ms.
        for (int i = 0; i < 10; i++) {
            s.record(0.020f);
        }
        for (int i = 0; i < 10; i++) {
            s.record(0.040f);
        }
        assertEquals(20, s.count());
        assertEquals(0.030f, s.averageSeconds(), 1e-5f);
        assertEquals(1f / 0.030f, s.fps(), 0.01f);
        assertEquals(0.040f, s.maxSeconds(), 1e-6f);
        assertEquals(0.040f, s.p95Seconds(), 1e-6f);
        // Median-ish (50th percentile) lands in the 20 ms bucket (rank 9 / 10 are 20 ms).
        assertEquals(0.020f, s.percentileSeconds(0.5f), 1e-6f);
        assertEquals(0.020f, s.percentileSeconds(0.05f), 1e-6f);
        assertEquals(0.040f, s.percentileSeconds(1.0f), 1e-6f);
    }

    @Test
    void ignoresInvalidSamplesAndResetsCleanly() {
        FrameStats s = new FrameStats();
        s.record(0f);
        s.record(-1f);
        s.record(Float.NaN);
        s.record(Float.POSITIVE_INFINITY);
        assertEquals(0, s.count());
        s.record(0.016f);
        s.record(0.017f);
        assertEquals(2, s.count());
        s.reset();
        assertEquals(0, s.count());
        assertEquals(0f, s.averageSeconds(), 1e-6f);
        s.record(0.050f);
        assertEquals(0.050f, s.averageSeconds(), 1e-6f);
    }

    @Test
    void ringBufferKeepsWindowBounded() {
        FrameStats s = new FrameStats();
        // 600 slow frames fill the ring; 512 fast frames fully replace the window.
        for (int i = 0; i < 600; i++) {
            s.record(0.050f);
        }
        for (int i = 0; i < 100; i++) {
            s.record(0.010f);
        }
        assertEquals(512, s.count());
        // Window still holds 412 slow + 100 fast frames (oldest samples rolled out in order).
        float expected = (412 * 0.050f + 100 * 0.010f) / 512f;
        assertEquals(expected, s.averageSeconds(), 1e-4f);
        for (int i = 0; i < 412; i++) {
            s.record(0.010f);
        }
        assertEquals(512, s.count());
        assertEquals(0.010f, s.averageSeconds(), 1e-5f);
        assertEquals(100f, s.fps(), 0.5f);
    }
}
