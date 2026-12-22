package com.codyedwin.aurora.core.math;

/**
 * Deterministic, platform-independent pseudo random number generator (xoshiro256** seeded through
 * SplitMix64). Identical seeds produce identical sequences on every JVM and on Android.
 */
public final class Rng {
    private long seed;
    private long s0;
    private long s1;
    private long s2;
    private long s3;
    private boolean hasGaussian;
    private float gaussian;

    public Rng(long seed) {
        reseed(seed);
    }

    public void reseed(long seed) {
        this.seed = seed;
        long x = seed;
        x += 0x9E3779B97F4A7C15L;
        s0 = mix(x);
        x += 0x9E3779B97F4A7C15L;
        s1 = mix(x);
        x += 0x9E3779B97F4A7C15L;
        s2 = mix(x);
        x += 0x9E3779B97F4A7C15L;
        s3 = mix(x);
        hasGaussian = false;
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public long seed() {
        return seed;
    }

    /** Independent child stream derived from this generator's seed and a salt. */
    public Rng fork(long salt) {
        return new Rng(mix(seed ^ (salt * 0x9E3779B97F4A7C15L)));
    }

    public long nextLong() {
        long result = Long.rotateLeft(s1 * 5, 7) * 9;
        long t = s1 << 17;
        s2 ^= s0;
        s3 ^= s1;
        s1 ^= s2;
        s0 ^= s3;
        s2 ^= t;
        s3 = Long.rotateLeft(s3, 45);
        return result;
    }

    /** Uniform int in [-2^31, 2^31-1]. */
    public int nextInt() {
        return (int) (nextLong() >>> 32);
    }

    /** Uniform int in [0, bound) without modulo bias. */
    public int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("bound must be positive: " + bound);
        }
        long r = nextLong() >>> 33; // 31 random bits
        int m = bound - 1;
        if ((bound & m) == 0) {
            return (int) ((bound * r) >> 31);
        }
        for (long u = r; u - (r = u % bound) + m < 0; u = nextLong() >>> 33) {
            // rejection sampling until unbiased
        }
        return (int) r;
    }

    /** Uniform int in [minInclusive, maxExclusive). */
    public int range(int minInclusive, int maxExclusive) {
        if (maxExclusive <= minInclusive) {
            throw new IllegalArgumentException("empty range " + minInclusive + ".." + maxExclusive);
        }
        return minInclusive + nextInt(maxExclusive - minInclusive);
    }

    /** Uniform float in [0, 1). */
    public float nextFloat() {
        return (nextLong() >>> 40) * 0x1.0p-24f;
    }

    /** Uniform float in [min, max). */
    public float range(float min, float max) {
        return min + nextFloat() * (max - min);
    }

    /** Uniform float in [-1, 1). */
    public float signed() {
        return nextFloat() * 2f - 1f;
    }

    /** Uniform double in [0, 1). */
    public double nextDouble() {
        return (nextLong() >>> 11) * 0x1.0p-53;
    }

    /** True with probability {@code p} (0..1). */
    public boolean chance(float p) {
        return nextFloat() < p;
    }

    /** Standard normal via Box-Muller (cached second value). */
    public float nextGaussian() {
        if (hasGaussian) {
            hasGaussian = false;
            return gaussian;
        }
        float u1;
        float u2;
        do {
            u1 = nextFloat();
        } while (u1 <= 1e-7f);
        u2 = nextFloat();
        float mag = (float) Math.sqrt(-2.0 * Math.log(u1));
        gaussian = mag * (float) Math.sin(2.0 * Math.PI * u2);
        hasGaussian = true;
        return mag * (float) Math.cos(2.0 * Math.PI * u2);
    }

    /** Random unit vector components written into {@code out} (three floats). */
    public void unitVector(float[] out) {
        float z = signed();
        float a = nextFloat() * 6.2831855f;
        float r = (float) Math.sqrt(Math.max(0f, 1f - z * z));
        out[0] = r * (float) Math.cos(a);
        out[1] = r * (float) Math.sin(a);
        out[2] = z;
    }
}
