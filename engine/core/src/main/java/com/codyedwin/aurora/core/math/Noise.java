package com.codyedwin.aurora.core.math;

/**
 * Deterministic gradient/value/Worley noise with optional lattice tiling, plus fractal helpers.
 * All functions are pure and seeded: the same inputs always produce the same outputs on every
 * platform (only integer hashing, +, *, floor and sqrt are used for lattice selection).
 */
public final class Noise {
    private static final float[] GRAD_X = {1f, -1f, 0f, 0f, 0.70710677f, -0.70710677f, 0.70710677f, -0.70710677f,
            0.9238795f, -0.9238795f, 0.38268343f, -0.38268343f, 0.38268343f, -0.38268343f, 0.9238795f, -0.9238795f};
    private static final float[] GRAD_Y = {0f, 0f, 1f, -1f, 0.70710677f, 0.70710677f, -0.70710677f, -0.70710677f,
            0.38268343f, 0.38268343f, 0.9238795f, 0.9238795f, -0.9238795f, -0.9238795f, -0.38268343f, -0.38268343f};

    private Noise() {
    }

    // ------------------------------------------------------------------ hashing

    public static int hash(int x, int y, int seed) {
        int h = seed * 0x9E3779B9 + x * 0x85EBCA6B + y * 0xC2B2AE35;
        h ^= h >>> 16;
        h *= 0x7FEB352D;
        h ^= h >>> 15;
        h *= 0x846CA68B;
        h ^= h >>> 16;
        return h;
    }

    public static int hash(int x, int y, int z, int seed) {
        int h = seed * 0x9E3779B9 + x * 0x85EBCA6B + y * 0xC2B2AE35 + z * 0x27D4EB2F;
        h ^= h >>> 16;
        h *= 0x7FEB352D;
        h ^= h >>> 15;
        h *= 0x846CA68B;
        h ^= h >>> 16;
        return h;
    }

    /** Uniform float in [0,1) from integer lattice coordinates. */
    public static float hashFloat(int x, int y, int seed) {
        return (hash(x, y, seed) >>> 8) * 0x1.0p-24f;
    }

    public static float hashFloat(int x, int y, int z, int seed) {
        return (hash(x, y, z, seed) >>> 8) * 0x1.0p-24f;
    }

    private static int wrap(int v, int period) {
        if (period <= 0) {
            return v;
        }
        int r = v % period;
        return r < 0 ? r + period : r;
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    private static float fade(float t) {
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    // ------------------------------------------------------------------ gradient noise 2D

    private static float gradDot(int ix, int iy, int period, int seed, float dx, float dy) {
        int h = hash(wrap(ix, period), wrap(iy, period), seed) & 15;
        return GRAD_X[h] * dx + GRAD_Y[h] * dy;
    }

    /** 2D gradient noise in roughly [-1, 1]. */
    public static float gradient2(float x, float y, int seed) {
        return gradient2Tiled(x, y, 0, seed);
    }

    /**
     * 2D gradient noise that tiles every {@code period} lattice cells (period <= 0 disables tiling).
     * Sampling x,y in [0, period) produces a seamlessly repeating tile.
     */
    public static float gradient2Tiled(float x, float y, int period, int seed) {
        int ix = floor(x);
        int iy = floor(y);
        float fx = x - ix;
        float fy = y - iy;
        float u = fade(fx);
        float v = fade(fy);
        float n00 = gradDot(ix, iy, period, seed, fx, fy);
        float n10 = gradDot(ix + 1, iy, period, seed, fx - 1f, fy);
        float n01 = gradDot(ix, iy + 1, period, seed, fx, fy - 1f);
        float n11 = gradDot(ix + 1, iy + 1, period, seed, fx - 1f, fy - 1f);
        return lerp(lerp(n00, n10, u), lerp(n01, n11, u), v) * 1.4142135f;
    }

    // ------------------------------------------------------------------ value noise 2D/3D

    public static float value2(float x, float y, int seed) {
        int ix = floor(x);
        int iy = floor(y);
        float u = fade(x - ix);
        float v = fade(y - iy);
        float a = hashFloat(ix, iy, seed);
        float b = hashFloat(ix + 1, iy, seed);
        float c = hashFloat(ix, iy + 1, seed);
        float d = hashFloat(ix + 1, iy + 1, seed);
        return lerp(lerp(a, b, u), lerp(c, d, u), v);
    }

    /** 3D value noise in [0,1]. */
    public static float value3(float x, float y, float z, int seed) {
        int ix = floor(x);
        int iy = floor(y);
        int iz = floor(z);
        float u = fade(x - ix);
        float v = fade(y - iy);
        float w = fade(z - iz);
        float c000 = hashFloat(ix, iy, iz, seed);
        float c100 = hashFloat(ix + 1, iy, iz, seed);
        float c010 = hashFloat(ix, iy + 1, iz, seed);
        float c110 = hashFloat(ix + 1, iy + 1, iz, seed);
        float c001 = hashFloat(ix, iy, iz + 1, seed);
        float c101 = hashFloat(ix + 1, iy, iz + 1, seed);
        float c011 = hashFloat(ix, iy + 1, iz + 1, seed);
        float c111 = hashFloat(ix + 1, iy + 1, iz + 1, seed);
        float x00 = lerp(c000, c100, u);
        float x10 = lerp(c010, c110, u);
        float x01 = lerp(c001, c101, u);
        float x11 = lerp(c011, c111, u);
        return lerp(lerp(x00, x10, v), lerp(x01, x11, v), w);
    }

    // ------------------------------------------------------------------ fractals

    /** Fractal Brownian motion of gradient noise, normalised to roughly [-1, 1]. */
    public static float fbm2(float x, float y, int octaves, float lacunarity, float gain, int seed) {
        float sum = 0f;
        float amp = 1f;
        float norm = 0f;
        float fx = x;
        float fy = y;
        for (int o = 0; o < octaves; o++) {
            sum += gradient2(fx, fy, seed + o * 1013) * amp;
            norm += amp;
            amp *= gain;
            fx *= lacunarity;
            fy *= lacunarity;
        }
        return norm > 0f ? sum / norm : 0f;
    }

    /**
     * Tileable fBm. Sample u,v in [0,1); the result repeats seamlessly. {@code basePeriod} is the
     * number of lattice cells across the tile for the first octave (integer >= 1).
     */
    public static float fbm2Tiled(float u, float v, int basePeriod, int octaves, float gain, int seed) {
        float sum = 0f;
        float amp = 1f;
        float norm = 0f;
        int period = Math.max(1, basePeriod);
        for (int o = 0; o < octaves; o++) {
            sum += gradient2Tiled(u * period, v * period, period, seed + o * 1013) * amp;
            norm += amp;
            amp *= gain;
            period *= 2;
        }
        return norm > 0f ? sum / norm : 0f;
    }

    /** Ridged multifractal noise in [0,1] (sharp ridges, good for mountains). */
    public static float ridged2(float x, float y, int octaves, float lacunarity, float gain, int seed) {
        float sum = 0f;
        float amp = 1f;
        float norm = 0f;
        float fx = x;
        float fy = y;
        for (int o = 0; o < octaves; o++) {
            float n = 1f - Math.abs(gradient2(fx, fy, seed + o * 7919));
            n *= n;
            sum += n * amp;
            norm += amp;
            amp *= gain;
            fx *= lacunarity;
            fy *= lacunarity;
        }
        return norm > 0f ? sum / norm : 0f;
    }

    /** Billowy fBm in [0,1]. */
    public static float billow2(float x, float y, int octaves, float lacunarity, float gain, int seed) {
        float sum = 0f;
        float amp = 1f;
        float norm = 0f;
        float fx = x;
        float fy = y;
        for (int o = 0; o < octaves; o++) {
            float n = Math.abs(gradient2(fx, fy, seed + o * 3571));
            sum += n * amp;
            norm += amp;
            amp *= gain;
            fx *= lacunarity;
            fy *= lacunarity;
        }
        return norm > 0f ? sum / norm : 0f;
    }

    /** 3D fBm of value noise remapped to roughly [-1, 1]. */
    public static float fbm3(float x, float y, float z, int octaves, float lacunarity, float gain, int seed) {
        float sum = 0f;
        float amp = 1f;
        float norm = 0f;
        float fx = x;
        float fy = y;
        float fz = z;
        for (int o = 0; o < octaves; o++) {
            sum += (value3(fx, fy, fz, seed + o * 1013) * 2f - 1f) * amp;
            norm += amp;
            amp *= gain;
            fx *= lacunarity;
            fy *= lacunarity;
            fz *= lacunarity;
        }
        return norm > 0f ? sum / norm : 0f;
    }

    // ------------------------------------------------------------------ Worley / cellular

    /** Result of a 2D Worley query: distances to the nearest and second nearest feature points. */
    public static final class Worley {
        public float f1;
        public float f2;
        public float cellHash;
    }

    /**
     * 2D Worley noise. {@code period} > 0 tiles the cell lattice with that period. Distances are in
     * cell units.
     */
    public static void worley2(float x, float y, int period, int seed, Worley out) {
        int cx = floor(x);
        int cy = floor(y);
        float f1 = Float.MAX_VALUE;
        float f2 = Float.MAX_VALUE;
        float nearestHash = 0f;
        for (int oy = -1; oy <= 1; oy++) {
            for (int ox = -1; ox <= 1; ox++) {
                int ix = cx + ox;
                int iy = cy + oy;
                int hx = wrap(ix, period);
                int hy = wrap(iy, period);
                float px = ix + hashFloat(hx, hy, seed);
                float py = iy + hashFloat(hx, hy, seed + 7919);
                float dx = px - x;
                float dy = py - y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < f1) {
                    f2 = f1;
                    f1 = d;
                    nearestHash = hashFloat(hx, hy, seed + 15485);
                } else if (d < f2) {
                    f2 = d;
                }
            }
        }
        out.f1 = f1;
        out.f2 = f2;
        out.cellHash = nearestHash;
    }

    /** Warps coordinates with a smooth fBm offset. */
    public static void warp2(float x, float y, float strength, int seed, float[] out) {
        float wx = fbm2(x + 5.2f, y + 1.3f, 3, 2f, 0.5f, seed + 17);
        float wy = fbm2(x - 3.7f, y + 8.1f, 3, 2f, 0.5f, seed + 31);
        out[0] = x + wx * strength;
        out[1] = y + wy * strength;
    }
}
