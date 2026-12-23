package com.codyedwin.aurora.world;

import com.codyedwin.aurora.core.math.Easing;
import com.codyedwin.aurora.core.math.Noise;
import com.codyedwin.aurora.core.math.Rng;
import com.codyedwin.aurora.world.Regions;

/**
 * Analytic, deterministic terrain of Vesper Frontier: heights, normals, splat weights (regolith,
 * alien grass, basalt rock, cobalt ore) and the cobalt lake. Pure functions of (x, z) so terrain
 * meshes, collisions, AI navigation and scattering all agree without storing heightmaps.
 *
 * <p>Layout (world centred at 0,0; playable radius ~420 m): Helios Outpost plateau at the centre,
 * Dawn Expanse grasslands to the north-east, Cobalt Flats lake basin to the west, Meridian canyon
 * to the south-east, Monolith Basin to the south-west and a mountain ring around the rim.
 */
public final class TerrainField {
    public static final float WORLD_RADIUS = 448f;
    public static final float WATER_LEVEL = 2.6f;
    public static final float OUTPOST_X = 0f;
    public static final float OUTPOST_Z = 22f;
    public static final float OUTPOST_HEIGHT = 6.0f;
    public static final float LAKE_X = -172f;
    public static final float LAKE_Z = -48f;
    public static final float LAKE_RADIUS = 92f;
    public static final float CANYON_AX = 84f;
    public static final float CANYON_AZ = 108f;
    public static final float CANYON_BX = 150f;
    public static final float CANYON_BZ = 236f;

    private final int seed;
    /** v0.8 terrain profile (null/Vesper = authored starter world; frontier = seeded biome). */
    public final TerrainProfile profile;
    public final boolean hasWater;
    public final float lakeCenterX, lakeCenterZ, lakeRadius;

    public TerrainField(int seed) {
        this.seed = seed;
        this.profile = TerrainProfile.VESPER;
        this.hasWater = true;
        this.lakeCenterX = LAKE_X;
        this.lakeCenterZ = LAKE_Z;
        this.lakeRadius = LAKE_RADIUS;
    }

    /** v0.8: seeded frontier terrain using a planet profile while keeping the outpost plateau anchor. */
    public TerrainField(int seed, TerrainProfile profile) {
        this.seed = profile != null && profile.seed != 0 ? profile.seed : seed;
        this.profile = profile == null ? TerrainProfile.VESPER : profile;
        this.hasWater = this.profile.frontier ? this.profile.hasWater : true;
        this.lakeCenterX = this.profile.frontier ? this.profile.lakeX : LAKE_X;
        this.lakeCenterZ = this.profile.frontier ? this.profile.lakeZ : LAKE_Z;
        this.lakeRadius = this.profile.frontier ? this.profile.lakeRadius : LAKE_RADIUS;
    }

    public int seed() {
        return seed;
    }

    public boolean isFrontier() {
        return profile != null && profile.frontier;
    }

    // ------------------------------------------------------------------ height

    /** Terrain height in metres at world (x, z). */
    public float height(float x, float z) {
        if (profile != null && profile.frontier) {
            return frontierHeight(x, z);
        }
        return vesperHeight(x, z);
    }

    /** Seeded frontier height: rolling relief, mountain ring and the shared outpost plateau + optional basin. */
    private float frontierHeight(float x, float z) {
        float d = (float) Math.sqrt(x * x + z * z);
        float h = 6.2f
                + Noise.fbm2(x * 0.0062f, z * 0.0062f, 5, 2.0f, 0.5f, seed + 1) * 8.5f * profile.relief
                + Noise.fbm2(x * 0.021f + 4.1f, z * 0.021f - 2.3f, 4, 2.0f, 0.5f, seed + 2) * 2.4f * profile.roughness
                + Noise.fbm2(x * 0.085f, z * 0.085f, 3, 2.0f, 0.5f, seed + 3) * 0.4f * profile.roughness;
        float ring = Easing.smoothstep(235f, 430f, d);
        float ridges = Noise.ridged2(x * 0.0052f + 3.1f, z * 0.0052f - 1.7f, 5, 2.05f, 0.7f, seed + 11);
        h += ridges * 82f * ring * profile.mountains + ring * ring * 32f * profile.mountains * profile.relief;
        h += Noise.fbm2(x * 0.004f, z * 0.004f, 3, 2f, 0.7f, seed + 13) * 20f * ring * profile.roughness;
        // Optional liquid basin carved below the water line around the seeded lake centre.
        if (hasWater && lakeRadius > 1f) {
            float lakeD = dist(x, z, lakeCenterX, lakeCenterZ);
            float basin = 1f - Easing.smoothstep(8f, lakeRadius, lakeD);
            float target = WATER_LEVEL - 1.5f - 5f * basin;
            h = Easing.lerp(h, Math.min(h, target), Easing.smoothstep(0.15f, 0.80f, basin));
        }
        // Shared outpost plateau anchor so collisions/spawn/landing pad agree on every world.
        float outpostD = dist(x, z, OUTPOST_X, OUTPOST_Z);
        float outpost = 1f - Easing.smoothstep(48f, 96f, outpostD);
        h = Easing.lerp(h, OUTPOST_HEIGHT, outpost);
        return h;
    }

    private float vesperHeight(float x, float z) {
        float d = (float) Math.sqrt(x * x + z * z);
        // Rolling base landscape.
        float h = 6.2f
                + Noise.fbm2(x * 0.0062f, z * 0.0062f, 5, 2.0f, 0.5f, seed + 1) * 8.5f
                + Noise.fbm2(x * 0.021f + 4.1f, z * 0.021f - 2.3f, 4, 2.0f, 0.5f, seed + 2) * 2.4f
                + Noise.fbm2(x * 0.085f, z * 0.085f, 3, 2.0f, 0.5f, seed + 3) * 0.4f;

        // Mountain ring around the playable basin.
        float ring = Easing.smoothstep(235f, 430f, d);
        float ridges = Noise.ridged2(x * 0.0052f + 3.1f, z * 0.0052f - 1.7f, 5, 2.05f, 0.5f, seed + 11);
        float mountains = ridges * 84f * ring + ring * ring * 34f;
        float terrace = Noise.fbm2(x * 0.004f, z * 0.004f, 3, 2f, 0.5f, seed + 13) * 22f * ring;
        h += mountains + terrace;

        // Dawn Expanse: softer swells and a couple of flat-topped mesas.
        float dawn = (1f - Easing.smoothstep(60f, 210f, dist(x, z, 128f, -158f)));
        h += dawn * (Noise.fbm2(x * 0.0045f + 9f, z * 0.0045f, 4, 2f, 0.5f, seed + 21) * 13f + 4f);
        h += mesa(x, z, 196f, -176f, 30f, 14f, 13f, 26f);

        // Cobalt Flats: stepped mineral terraces opening into the lake basin.
        float lakeD = dist(x, z, LAKE_X, LAKE_Z);
        float flats = 1f - Easing.smoothstep(70f, 185f, lakeD);
        h += flats * (Noise.fbm2(x * 0.011f, z * 0.011f, 4, 2f, 0.5f, seed + 31) * 5.5f + 1.5f);
        float step = 1.5f;
        float stepped = (float) Math.floor(h / step) * step + step * Easing.smoothstep(0.35f, 0.65f, (h / step) - (float) Math.floor(h / step)) - step * 0.5f;
        h = Easing.lerp(h, stepped, flats * 0.78f);
        float basin = 1f - Easing.smoothstep(8f, LAKE_RADIUS, lakeD);
        h -= basin * 11.5f * Easing.smoothstep(0.0f, 0.55f, basin);

        // Meridian canyon: a broad channel running from the outpost side toward the wreck.
        float canyon = canyonMask(x, z);
        h -= canyon * 15f;

        // Monolith Basin: flat dark pan surrounded by rock shelves.
        float monD = dist(x, z, Regions.MONOLITH_BASIN.centerX, Regions.MONOLITH_BASIN.centerZ);
        float pan = 1f - Easing.smoothstep(26f, 76f, monD);
        h = Easing.lerp(h, 8.4f + Noise.fbm2(x * 0.04f, z * 0.04f, 3, 2f, 0.5f, seed + 41) * 1.1f, pan * 0.9f);
        h += (1f - Easing.smoothstep(60f, 110f, monD)) * 0f + mesa(x, z, -196f, 226f, 34f, 22f, 19f, 38f) + mesa(x, z, -44f, 236f, 26f, 16f, 15f, 24f);

        // Helios Outpost plateau.
        float outpostD = dist(x, z, OUTPOST_X, OUTPOST_Z);
        float outpost = 1f - Easing.smoothstep(48f, 96f, outpostD);
        h = Easing.lerp(h, OUTPOST_HEIGHT, outpost);

        // Keep terrain just outside the lake above the water line so the shoreline exists.
        float shore = (1f - Easing.smoothstep(LAKE_RADIUS - 14f, LAKE_RADIUS + 26f, lakeD)) * (1f - basin);
        // (shore is handled implicitly by the basin depression; no clamp needed here)
        if (shore < 0f) {
            h += shore;
        }
        return h;
    }

    private static float dist(float x, float z, float cx, float cz) {
        float dx = x - cx, dz = z - cz;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    /** Flat-topped mesa with noisy rim: raises terrain to a plateau with steep sides. */
    private float mesa(float x, float z, float cx, float cz, float radius, float height, float topRadius, float rimNoise) {
        float dx = x - cx, dz = z - cz;
        float ang = (float) Math.atan2(dz, dx);
        float wobble = 1f + Noise.fbm2((float) Math.cos(ang) * 1.7f + cx * 0.01f, (float) Math.sin(ang) * 1.7f + cz * 0.01f, 3, 2f, 0.5f, seed + 77) * 0.22f;
        float d = (float) Math.sqrt(dx * dx + dz * dz) / (radius * wobble);
        float top = 1f - Easing.smoothstep(topRadius / radius, 1f, d);
        return top * height + Noise.fbm2(x * 0.05f, z * 0.05f, 3, 2f, 0.5f, seed + 91) * rimNoise * 0.25f * top;
    }

    /** 1 in the canyon channel, 0 outside (Vesper only; frontier worlds have no authored canyon). */
    public float canyonMask(float x, float z) {
        if (isFrontier()) {
            return 0f;
        }
        float ex = CANYON_BX - CANYON_AX, ez = CANYON_BZ - CANYON_AZ;
        float len2 = ex * ex + ez * ez;
        float t = ((x - CANYON_AX) * ex + (z - CANYON_AZ) * ez) / len2;
        t = Easing.clamp01(t);
        float px = CANYON_AX + ex * t, pz = CANYON_AZ + ez * t;
        // Wobble the canyon centre line.
        float off = Noise.fbm2(t * 3.5f + 1.7f, 0.3f, 3, 2f, 0.5f, seed + 51) * 22f;
        float sign = (ex * (z - CANYON_AZ) - ez * (x - CANYON_AX)) >= 0 ? 1f : -1f;
        float d = dist(x, z, px, pz);
        float width = 24f + 10f * (float) Math.sin(t * 6.2f + 0.8f) + off * 0.25f * sign;
        float endFade = Easing.smoothstep(0f, 0.12f, t) * (1f - Easing.smoothstep(0.86f, 1f, t));
        return (1f - Easing.smoothstep(width * 0.35f, width, d)) * endFade;
    }

    // ------------------------------------------------------------------ normals & queries

    /** Writes the terrain normal into {@code out} (x, y, z). */
    public void normal(float x, float z, float[] out) {
        float e = 0.6f;
        float hL = height(x - e, z);
        float hR = height(x + e, z);
        float hD = height(x, z - e);
        float hU = height(x, z + e);
        float nx = hL - hR;
        float nz = hD - hU;
        float ny = 2f * e;
        float inv = 1f / (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        out[0] = nx * inv;
        out[1] = ny * inv;
        out[2] = nz * inv;
    }

    /** True where the world's liquid covers the terrain. */
    public boolean hasWater(float x, float z) {
        if (isFrontier()) {
            if (!hasWater) {
                return false;
            }
            if (dist(x, z, lakeCenterX, lakeCenterZ) > lakeRadius + 18f) {
                return false;
            }
            return height(x, z) < WATER_LEVEL;
        }
        return height(x, z) < WATER_LEVEL;
    }

    /** Water depth (0 when dry). */
    public float waterDepth(float x, float z) {
        return hasWater(x, z) ? Math.max(0f, WATER_LEVEL - height(x, z)) : 0f;
    }

    /** Surface height used for walking: terrain or water bed exclusion (water is not walkable). */
    public float groundHeight(float x, float z) {
        return height(x, z);
    }

    public Regions regionAt(float x, float z) {
        return Regions.nearest(x, z);
    }

    // ------------------------------------------------------------------ splat weights

    private final float[] tmpNormal = new float[3];

    /**
     * Computes splat weights into {@code out} as {regolith, alien grass, basalt rock, cobalt ore}.
     * Biases: grass dominates the Dawn Expanse and gentle lowlands, rock steep slopes/mountains,
     * cobalt the Cobalt Flats and ore patches, regolith the outpost apron and lake shores.
     */
    public void splat(float x, float z, float h, float[] out) {
        normal(x, z, tmpNormal);
        splat(x, z, h, tmpNormal[0], tmpNormal[1], tmpNormal[2], out);
    }

    /**
     * Splat weights using an already-computed surface normal (lets mesh builders reuse the grid
     * normal instead of re-sampling four heights per vertex).
     */
    public void splat(float x, float z, float h, float nx, float ny, float nz, float[] out) {
        if (isFrontier()) {
            frontierSplat(x, z, h, nx, ny, nz, out);
            return;
        }
        float slope = 1f - ny;
        float outpostD = dist(x, z, OUTPOST_X, OUTPOST_Z);
        float outpost = 1f - Easing.smoothstep(52f, 92f, outpostD);
        float mountains = Easing.smoothstep(230f, 380f, dist(x, z, 0f, 0f));
        float lakeD = dist(x, z, LAKE_X, LAKE_Z);
        float flats = 1f - Easing.smoothstep(80f, 180f, lakeD);
        float dawnBiome = 1f - Easing.smoothstep(70f, 240f, dist(x, z, 128f, -158f));
        float canyon = canyonMask(x, z);
        float monD = dist(x, z, Regions.MONOLITH_BASIN.centerX, Regions.MONOLITH_BASIN.centerZ);
        float monolith = 1f - Easing.smoothstep(40f, 120f, monD);

        float rock = Easing.smoothstep(0.14f, 0.38f, slope) * 0.95f + mountains * 0.55f + monolith * 0.4f + canyon * Easing.smoothstep(0.05f, 0.25f, slope);
        // Terraced flats expose rock bands on every step edge.
        rock += flats * Easing.smoothstep(0.04f, 0.14f, slope) * 0.8f;

        float grassBiome = 0.22f + dawnBiome * 0.9f;
        grassBiome *= (1f - Easing.smoothstep(0.25f, 0.5f, slope));
        grassBiome *= 1f - outpost * 0.85f;
        grassBiome *= 1f - canyon * 0.8f;
        grassBiome *= 1f - flats * 0.75f;
        grassBiome *= 1f - monolith * 0.55f;
        grassBiome *= Easing.smoothstep(WATER_LEVEL + 0.7f, WATER_LEVEL + 2.4f, h);
        float grass = Easing.clamp01(grassBiome) * (1f - rock * 0.7f);

        float oreNoise = Noise.fbm2(x * 0.028f + 3.3f, z * 0.028f - 5.1f, 4, 2f, 0.5f, seed + 61);
        float orePatches = Easing.smoothstep(0.18f, 0.42f, oreNoise * 0.5f + 0.5f);
        float cobalt = (flats * 0.85f + 0.12f) * orePatches * (0.35f + 0.65f * (1f - Easing.smoothstep(0.08f, 0.3f, slope)));
        cobalt *= 1f - outpost;
        cobalt += (1f - Easing.smoothstep(8f, 26f, lakeD - LAKE_RADIUS)) * 0.0f;

        float regolith = 1f;
        regolith = Math.max(regolith * (outpost * 1.0f) + Easing.smoothstep(WATER_LEVEL + 1.6f, WATER_LEVEL + 0.1f, h) * 0.8f, outpost * 0.9f);
        regolith = Math.max(regolith, (1f - dawnBiome) * 0.22f * (1f - flats * 0.3f));

        regolith = Math.max(regolith, 0.02f);
        grass = Math.max(grass, 0f);
        rock = Math.max(rock, 0f);
        cobalt = Math.max(cobalt, 0f);
        float sum = regolith + grass + rock + cobalt;
        out[0] = regolith / sum;
        out[1] = grass / sum;
        out[2] = rock / sum;
        out[3] = cobalt / sum;
    }

    private void frontierSplat(float x, float z, float h, float nx, float ny, float nz, float[] out) {
        float slope = 1f - ny;
        float outpostD = dist(x, z, OUTPOST_X, OUTPOST_Z);
        float outpost = 1f - Easing.smoothstep(52f, 92f, outpostD);
        float rock = Easing.smoothstep(0.13f, 0.36f, slope) * 0.92f + (1f - profile.grassAmount) * 0.30f;
        float oreNoise = Noise.fbm2(x * 0.028f + 3.3f, z * 0.028f - 5.1f, 4, 2f, 0.5f, seed + 61) * 0.5f + 0.5f;
        float orePatches = Easing.smoothstep(0.30f, 0.58f, oreNoise);
        float cobalt = Math.max(0f, profile.oreAmount * (0.10f + 0.90f * orePatches) * (1f - Easing.smoothstep(0.10f, 0.34f, slope)));
        cobalt *= 1f - outpost * 0.85f;
        float grassBiome = profile.grassAmount * (1f - Easing.smoothstep(0.24f, 0.50f, slope));
        grassBiome *= 0.55f + 0.45f * (1f - oreNoise);
        grassBiome *= 1f - outpost * 0.92f;
        if (!hasWater) {
            grassBiome *= 0.8f;
        } else {
            float lakeD = dist(x, z, lakeCenterX, lakeCenterZ);
            grassBiome *= 1f - (1f - Easing.smoothstep(lakeRadius * 0.7f, lakeRadius + 24f, lakeD)) * 0.75f;
        }
        float grass = Easing.clamp01(grassBiome) * (1f - Math.min(0.75f, rock * 0.6f));
        float regolith = Math.max(outpost * 1.0f, 0.18f);
        regolith = Math.max(regolith, Easing.smoothstep(WATER_LEVEL + 1.4f, WATER_LEVEL, h) * 0.6f);
        rock = Easing.clamp01(rock);
        cobalt = Easing.clamp01(cobalt);
        float sum = Math.max(1e-4f, regolith + grass + rock + cobalt);
        out[0] = regolith / sum;
        out[1] = grass / sum;
        out[2] = rock / sum;
        out[3] = cobalt / sum;
    }

    /** Convenience: grass coverage 0..1 at a point (used for foliage scattering). */
    public float grassWeight(float x, float z) {
        float[] w = new float[4];
        splat(x, z, height(x, z), w);
        return w[1];
    }

    /** Treasures / landmarks helper: distance from the outpost centre. */
    public float outpostDistance(float x, float z) {
        return dist(x, z, OUTPOST_X, OUTPOST_Z);
    }
}
