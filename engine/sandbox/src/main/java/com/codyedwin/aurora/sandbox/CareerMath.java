package com.codyedwin.aurora.sandbox;

/** Small deterministic seed-mixing helpers shared by the v0.9 career generators. */
public final class CareerMath {
    private CareerMath() {
    }

    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public static long hash(long a, long b) {
        return mix(a ^ (b * 0x9E3779B97F4A7C15L));
    }

    public static long hash(long a, long b, long c) {
        return hash(hash(a, b), c);
    }

    public static long hash(long a, long b, long c, long d) {
        return hash(hash(a, b, c), d);
    }
}
