package com.codyedwin.aurora.world;

import com.codyedwin.aurora.core.math.Rng;

/**
 * Immutable terrain/palette descriptor for a world. {@link #VESPER} is the authored v0.1-v0.7
 * starter world and keeps every analytic TerrainField feature bit-identical; frontier profiles
 * derive seeded relief/roughness/water/palette from a seeded planet so SurfaceSimulation,
 * SurfaceScene and renderer/sky agree on the generated biome.
 */
public final class TerrainProfile {
    public final int seed;
    public final boolean frontier;
    public final long layoutSeed;
    /** Relief amplitude multiplier (1 = Vesper-like rolling hills). */
    public final float relief;
    public final float roughness;
    public final float mountains;
    public final float grassAmount;
    public final float oreAmount;
    public final boolean hasWater;
    public final float lakeX, lakeZ, lakeRadius;
    public final float waterR, waterG, waterB;
    public final float skyTintR, skyTintG, skyTintB;
    public final float accentR, accentG, accentB;
    public final float fogBoost;
    public final int enemyCount;
    /** Six raw-resource richness weights used for deterministic outcrop/ore scattering. */
    public final float[] rawWeights;

    public TerrainProfile(int seed, boolean frontier, long layoutSeed, float relief, float roughness, float mountains,
                          float grassAmount, float oreAmount, boolean hasWater, float lakeX, float lakeZ, float lakeRadius,
                          float waterR, float waterG, float waterB, float skyTintR, float skyTintG, float skyTintB,
                          float accentR, float accentG, float accentB, float fogBoost, int enemyCount, float[] rawWeights) {
        this.seed = seed;
        this.frontier = frontier;
        this.layoutSeed = layoutSeed;
        this.relief = relief;
        this.roughness = roughness;
        this.mountains = mountains;
        this.grassAmount = grassAmount;
        this.oreAmount = oreAmount;
        this.hasWater = hasWater;
        this.lakeX = lakeX;
        this.lakeZ = lakeZ;
        this.lakeRadius = lakeRadius;
        this.waterR = waterR;
        this.waterG = waterG;
        this.waterB = waterB;
        this.skyTintR = skyTintR;
        this.skyTintG = skyTintG;
        this.skyTintB = skyTintB;
        this.accentR = accentR;
        this.accentG = accentG;
        this.accentB = accentB;
        this.fogBoost = fogBoost;
        this.enemyCount = enemyCount;
        this.rawWeights = rawWeights == null ? new float[6] : rawWeights.clone();
    }

    /** Authored Vesper Frontier baseline (matches TerrainField constants and SurfaceScene water palette). */
    public static final TerrainProfile VESPER = new TerrainProfile(1867, false, 1867L, 1f, 1f, 1f, 0.72f, 0.85f,
            true, TerrainField.LAKE_X, TerrainField.LAKE_Z, TerrainField.LAKE_RADIUS,
            0.015f, 0.075f, 0.11f, 1f, 1f, 1f, 0.72f, 0.75f, 0.55f, 1f, 4,
            new float[] {0.92f, 0.72f, 0.82f, 0.55f, 0.62f, 0.52f});

    /**
     * Builds a seeded frontier world profile: palette drives sky/water/particles, gravity and
     * hazard shape hills/mountains/grass/ore density, and the biome seed picks the lake basin.
     */
    public static TerrainProfile frontier(int seed, long layoutSeed, float gravity, float hazardSeverity,
                                          boolean hasOcean, float[] terrain, float[] accent, float[] sky, float[] ocean,
                                          float[] rawWeights, int enemyCount) {
        Rng r = new Rng(layoutSeed ^ 0xF20A71E2L);
        float grav = Math.max(0.25f, Math.min(2.0f, gravity));
        float relief = 0.7f + grav * 0.45f;
        float roughness = 0.75f + r.range(0f, 0.55f);
        float mountains = 0.75f + grav * 0.35f;
        float grass = Math.max(0.05f, Math.min(1f, (rawWeights != null && rawWeights.length > 4 ? rawWeights[4] : 0.4f) * 0.9f))
                * (1f - Math.min(0.6f, hazardSeverity));
        float ore = Math.max(0.25f, Math.min(1f, (rawWeights != null && rawWeights.length > 1
                ? (rawWeights[0] + rawWeights[1]) * 0.6f : 0.6f)));
        float lakeRadius = hasOcean ? 66f + r.range(0f, 26f) : 0f;
        // Basin placement seeded outside the 96 m outpost plateau apron so the lake centre stays submerged.
        double ang = r.range(0.9f, 2.2f);
        float lakeDist = 138f + r.range(0f, 26f);
        float lakeX = (float) Math.cos(ang) * lakeDist;
        float lakeZ = 22f + (float) Math.sin(ang) * lakeDist;
        float wr = ocean != null ? Math.max(0.02f, ocean[0]) : 0.04f;
        float wg = ocean != null ? Math.max(0.03f, ocean[1]) : 0.16f;
        float wb = ocean != null ? Math.max(0.04f, ocean[2]) : 0.24f;
        float skyR = sky != null ? Math.max(0.25f, Math.min(1.5f, sky[0] * 1.35f + 0.15f)) : 1f;
        float skyG = sky != null ? Math.max(0.25f, Math.min(1.5f, sky[1] * 1.35f + 0.15f)) : 1f;
        float skyB = sky != null ? Math.max(0.25f, Math.min(1.5f, sky[2] * 1.35f + 0.15f)) : 1f;
        int enemies = Math.max(0, Math.min(6, enemyCount));
        return new TerrainProfile(seed, true, layoutSeed, relief, roughness, mountains, grass, ore, hasOcean, lakeX, lakeZ,
                lakeRadius, wr, wg, wb, skyR, skyG, skyB,
                accent != null ? accent[0] : 0.7f, accent != null ? accent[1] : 0.75f, accent != null ? accent[2] : 0.6f,
                0.85f + hazardSeverity * 0.55f, enemies, rawWeights);
    }
}
