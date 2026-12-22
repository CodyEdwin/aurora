package com.codyedwin.aurora.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.core.math.Aabb;
import com.codyedwin.aurora.core.math.Easing;
import com.codyedwin.aurora.core.math.Frustum;
import com.codyedwin.aurora.core.math.Noise;
import com.codyedwin.aurora.core.math.Rng;
import org.junit.jupiter.api.Test;

class MathNoiseRngTest {
    @Test
    void rngIsDeterministicAndBounded() {
        Rng a = new Rng(12345L);
        Rng b = new Rng(12345L);
        for (int i = 0; i < 1000; i++) {
            assertEquals(a.nextLong(), b.nextLong());
        }
        Rng c = new Rng(12345L);
        boolean[] seen = new boolean[7];
        for (int i = 0; i < 5000; i++) {
            int v = c.nextInt(7);
            assertTrue(v >= 0 && v < 7);
            seen[v] = true;
            float f = c.nextFloat();
            assertTrue(f >= 0f && f < 1f);
            float r = c.range(-2f, 3f);
            assertTrue(r >= -2f && r < 3f);
            int ri = c.range(10, 13);
            assertTrue(ri >= 10 && ri < 13);
        }
        for (boolean s : seen) {
            assertTrue(s);
        }
        Rng g = new Rng(99L);
        double sum = 0;
        double sumSq = 0;
        int n = 20000;
        for (int i = 0; i < n; i++) {
            float v = g.nextGaussian();
            sum += v;
            sumSq += v * v;
        }
        double mean = sum / n;
        double variance = sumSq / n - mean * mean;
        assertTrue(Math.abs(mean) < 0.05, "mean=" + mean);
        assertTrue(variance > 0.9 && variance < 1.1, "var=" + variance);
        assertEquals(5, new Rng(3).fork(11).nextInt(10) == new Rng(3).fork(11).nextInt(10) ? 5 : -1);
        assertNotEquals(new Rng(3).fork(1).nextLong(), new Rng(3).fork(2).nextLong());
    }

    @Test
    void noiseIsDeterministicBoundedAndTileable() {
        assertEquals(Noise.fbm2(1.3f, -2.7f, 5, 2f, 0.5f, 42), Noise.fbm2(1.3f, -2.7f, 5, 2f, 0.5f, 42));
        assertEquals(0f, Noise.gradient2(0.5f, 0.25f, 7) - Noise.gradient2(0.5f, 0.25f, 7), 0f);
        float min = Float.MAX_VALUE;
        float max = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 4000; i++) {
            float x = i * 0.137f;
            float y = i * -0.071f;
            float v = Noise.fbm2(x, y, 5, 2f, 0.5f, 9);
            min = Math.min(min, v);
            max = Math.max(max, v);
            float r = Noise.ridged2(x, y, 5, 2.1f, 0.5f, 9);
            assertTrue(r >= -1e-4f && r <= 1.0001f, "ridged=" + r);
            float b = Noise.billow2(x, y, 4, 2f, 0.5f, 9);
            assertTrue(b >= -1e-4f && b <= 1.0001f, "billow=" + b);
        }
        assertTrue(min > -1.01f && max < 1.01f && max - min > 0.4f, "fbm range " + min + ".." + max);

        // Tileable gradient noise repeats exactly after `period` cells.
        for (int period : new int[] {4, 7, 16}) {
            assertEquals(Noise.gradient2Tiled(1.25f, 2.5f, period, 5), Noise.gradient2Tiled(1.25f + period, 2.5f, period, 5), 1e-5f);
            assertEquals(Noise.gradient2Tiled(1.25f, 2.5f, period, 5), Noise.gradient2Tiled(1.25f, 2.5f + period, period, 5), 1e-5f);
            // fBm tile: u,v in [0,1) wrap around.
            float a = Noise.fbm2Tiled(0.13f, 0.77f, 4, 4, 0.5f, 11);
            float b2 = Noise.fbm2Tiled(1.13f, 0.77f, 4, 4, 0.5f, 11);
            assertEquals(a, b2, 1e-5f);
        }

        Noise.Worley w = new Noise.Worley();
        Noise.worley2(3.3f, 1.7f, 8, 3, w);
        float f1 = w.f1;
        float f2 = w.f2;
        assertTrue(f1 >= 0f && f1 <= f2 && f2 < 2.5f, "worley " + f1 + " " + f2);
        Noise.worley2(3.3f + 8, 1.7f, 8, 3, w);
        assertEquals(f1, w.f1, 1e-5f);
        float[] warped = new float[2];
        Noise.warp2(0.3f, 0.4f, 0.1f, 2, warped);
        assertTrue(Math.abs(warped[0] - 0.3f) < 0.2f);
    }

    @Test
    void aabbBasics() {
        Aabb a = new Aabb(0, 0, 0, 10, 10, 10);
        Aabb b = new Aabb(5, 5, 5, 20, 20, 20);
        Aabb c = new Aabb(11, 0, 0, 12, 1, 1);
        assertTrue(a.intersects(b));
        assertFalse(a.intersects(c));
        assertTrue(a.contains(5, 5, 5));
        assertEquals(4f, a.distanceSquared(new Vector3(12, 6, 6)), 1e-4f);
        assertEquals(0f, a.distanceSquared(new Vector3(1, 2, 3)), 0f);
        Aabb d = new Aabb();
        assertTrue(d.isEmpty());
        d.expand(1, 2, 3).expand(-1, 5, 0);
        assertEquals(-1f, d.minX, 0f);
        assertEquals(0f, d.minZ, 0f);
        assertEquals(3f, d.maxZ, 0f);
        assertEquals(5f, d.maxY, 0f);
        float t = a.intersectRay(new Vector3(-5, 5, 5), new Vector3(1, 0, 0), 100f);
        assertEquals(5f, t, 1e-5f);
        assertEquals(-1f, a.intersectRay(new Vector3(-5, 50, 5), new Vector3(1, 0, 0), 100f), 0f);
        assertEquals(-1f, a.intersectRay(new Vector3(-5, 5, 5), new Vector3(1, 0, 0), 3f), 0f);
        assertEquals(0f, a.intersectRay(new Vector3(5, 5, 5), new Vector3(1, 0, 0), 1f), 0f);
    }

    @Test
    void frustumCullingMatchesPerspectiveCamera() {
        Matrix4 proj = new Matrix4().setToProjection(1f, 100f, 60f, 16f / 9f);
        Matrix4 view = new Matrix4().setToLookAt(new Vector3(0, 0, 0), new Vector3(0, 0, -1), new Vector3(0, 1, 0));
        Frustum frustum = new Frustum(new Matrix4().set(proj).mul(view));
        assertTrue(frustum.containsPoint(0, 0, -10));
        assertFalse(frustum.containsPoint(0, 0, 10));
        assertFalse(frustum.containsPoint(0, 0, -200));
        assertTrue(frustum.intersectsSphere(new Vector3(0, 0, -20), 1f));
        assertFalse(frustum.intersectsSphere(new Vector3(50, 0, -20), 1f));
        // Sphere mostly outside but large enough to touch the frustum still passes.
        assertTrue(frustum.intersectsSphere(new Vector3(0, -30f, -20), 40f));
        Aabb visible = new Aabb(-1, -1, -15, 1, 1, -5);
        Aabb behind = new Aabb(-1, -1, 5, 1, 1, 15);
        Aabb outside = new Aabb(40, 0, -15, 45, 1, -5);
        assertTrue(frustum.intersectsAabb(visible));
        assertFalse(frustum.intersectsAabb(behind));
        assertFalse(frustum.intersectsAabb(outside));
    }

    @Test
    void easingHelpers() {
        assertEquals(0f, Easing.clamp01(-1f), 0f);
        assertEquals(1f, Easing.clamp01(2f), 0f);
        assertEquals(0.5f, Easing.smoothstep(0f, 2f, 1f), 1e-6f);
        assertEquals(0.5f, Easing.smoothstep(4f, 0f, 2f), 1e-6f);
        assertEquals(0.5f, Easing.easeInOutCubic(0.5f), 1e-6f);
        assertEquals(1f, Easing.easeOutCubic(1f), 1e-6f);
        assertEquals(0f, Easing.easeInOutCubic(-1f), 0f);
        assertEquals(0.125f, Easing.easeInCubic(0.5f), 1e-6f);
        float curved = Easing.easeOutExpo(0.5f);
        assertTrue(curved > 0.5f && curved < 1f);
        assertEquals(0.2831855f, Easing.angleDelta(3f, -3f), 1e-4f);
        assertEquals(5f, Easing.moveToward(0f, 10f, 5f), 1e-6f);
        assertEquals(10f, Easing.moveToward(8f, 10f, 5f), 1e-6f);
        float a = 0f;
        for (int i = 0; i < 200; i++) {
            a = Easing.damp(a, 10f, 5f, 0.016f);
        }
        assertTrue(Math.abs(a - 10f) < 0.05f, "damp=" + a);
        assertEquals(0f, Easing.dampFactor(0f, 0.016f), 0f);
        assertEquals(1f, Easing.dampFactor(1000f, 0.016f), 0.001f);
    }
}
