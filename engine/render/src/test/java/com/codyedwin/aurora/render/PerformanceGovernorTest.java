package com.codyedwin.aurora.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PerformanceGovernorTest {
    private static float run(PerformanceGovernor g, float frameSeconds, float base, float seconds) {
        int steps = Math.round(seconds / frameSeconds);
        float scale = g.currentScale();
        for (int i = 0; i < steps; i++) {
            scale = g.update(frameSeconds, base);
        }
        return scale;
    }

    @Test
    void steadyFastFramesKeepNominalScale() {
        PerformanceGovernor g = new PerformanceGovernor(0.45f, 42f);
        g.reset(0.85f);
        float scale = run(g, 1f / 60f, 0.85f, 4f);
        assertEquals(0.85f, scale, 1e-4f);
        assertEquals(0, g.dropCount());
        assertFalse(g.isAtMinimum());
    }

    @Test
    void slowFramesDropScaleOncePerWindowAndClampAtMinimum() {
        PerformanceGovernor g = new PerformanceGovernor(0.45f, 42f); // target frame 23.8 ms
        g.reset(1.0f);
        // 30 fps (33.3 ms) -> one drop step (0.08) per 1 s window.
        float afterOne = run(g, 1f / 30f, 1.0f, 1.0f);
        assertEquals(0.92f, afterOne, 1e-4f);
        float afterTwo = run(g, 1f / 30f, 1.0f, 1.0f);
        assertEquals(0.84f, afterTwo, 1e-4f);
        assertTrue(g.dropCount() >= 2);
        // Many slow seconds clamp at minScale and stay there.
        float clamped = run(g, 1f / 20f, 1.0f, 20f);
        assertEquals(0.45f, clamped, 1e-4f);
        assertTrue(g.isAtMinimum());
        assertEquals(0.45f, run(g, 1f / 20f, 1.0f, 2f), 1e-4f);
    }

    @Test
    void fastFramesRecoverGraduallyUpToBaseAndRespectHysteresis() {
        PerformanceGovernor g = new PerformanceGovernor(0.45f, 42f);
        g.reset(1.0f);
        for (int i = 0; i < 8; i++) {
            run(g, 1f / 25f, 1.0f, 1.0f); // drop to minimum
        }
        assertTrue(g.isAtMinimum());
        int raisesBefore = g.raiseCount();
        // Very fast frames (120 fps, 8.3 ms) are well below the 0.78 * target hysteresis band.
        float recovered = run(g, 1f / 120f, 1.0f, 20f);
        assertEquals(1.0f, recovered, 1e-4f);
        assertTrue(g.raiseCount() > raisesBefore);
        // Frames in the hysteresis band (target * 0.9) neither drop nor raise.
        PerformanceGovernor band = new PerformanceGovernor(0.45f, 42f);
        band.reset(0.8f);
        float bandFrame = band.targetFrameSeconds() * 0.9f;
        assertEquals(0.8f, run(band, bandFrame, 0.8f, 3f), 1e-4f);
        assertEquals(0, band.dropCount());
        assertEquals(0, band.raiseCount());
    }

    @Test
    void singleLongHitchesAreIgnored() {
        PerformanceGovernor g = new PerformanceGovernor(0.45f, 42f);
        g.reset(1.0f);
        // 60 fps steady, with occasional 0.8 s hitches (asset load) that must not trigger a drop.
        float scale = 1.0f;
        for (int i = 0; i < 300; i++) {
            scale = g.update((i % 50 == 0) ? 0.8f : 1f / 60f, 1.0f);
        }
        assertEquals(1.0f, scale, 1e-4f);
        assertEquals(0, g.dropCount());
        // Invalid (zero/negative) frame times are ignored too.
        assertEquals(1.0f, g.update(0f, 1.0f), 1e-4f);
        assertEquals(1.0f, g.update(-1f, 1.0f), 1e-4f);
    }

    @Test
    void baseScaleChangesAndResetClampCurrentScale() {
        PerformanceGovernor g = new PerformanceGovernor(0.45f, 42f);
        g.reset(1.0f);
        run(g, 1f / 25f, 1.0f, 2f);
        assertTrue(g.currentScale() < 1.0f);
        // Lowering the quality base scale pulls the current scale down to at most base.
        float s = g.update(1f / 60f, 0.62f);
        assertTrue(s <= 0.62f + 1e-4f, "scale " + s);
        assertTrue(s >= 0.45f);
        // Reset restores the base and clears counters/window.
        g.reset(0.8f);
        assertEquals(0.8f, g.currentScale(), 1e-4f);
        assertEquals(0, g.dropCount());
        assertEquals(0, g.raiseCount());
        // Reset below min clamps to min (e.g. misconfigured preset).
        g.reset(0.1f);
        assertEquals(0.45f, g.currentScale(), 1e-4f);
    }
}
