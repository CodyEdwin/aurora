package com.codyedwin.aurora.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FrontierTerrainTest {
    private static TerrainProfile profile(int seed, boolean water) {
        float[] rw = {0.85f, 0.35f, 0.92f, 0.45f, 0.18f, 0.95f};
        return TerrainProfile.frontier(seed, seed * 977L + 3L, 0.8f, 0.3f, water,
                new float[] {0.65f, 0.45f, 0.28f}, new float[] {0.8f, 0.55f, 0.25f},
                new float[] {0.75f, 0.55f, 0.35f}, new float[] {0.25f, 0.18f, 0.1f}, rw, 3);
    }

    @Test
    void vesperProfileKeepsAuthoredTerrainBitIdentical() {
        TerrainField authored = new TerrainField(1867);
        TerrainField viaProfile = new TerrainField(1867, TerrainProfile.VESPER);
        assertFalse(authored.isFrontier());
        assertFalse(viaProfile.isFrontier());
        for (int i = 0; i < 120; i++) {
            float x = -420f + i * 7.1f, z = 300f - i * 5.3f;
            assertEquals(authored.height(x, z), viaProfile.height(x, z), 0f);
        }
        assertEquals(TerrainProfile.VESPER.lakeX, authored.lakeCenterX, 0f);
        assertEquals(TerrainProfile.VESPER.lakeZ, authored.lakeCenterZ, 0f);
        assertEquals(TerrainProfile.VESPER.lakeRadius, authored.lakeRadius, 0f);
        assertTrue(authored.hasWater(TerrainField.LAKE_X, TerrainField.LAKE_Z));
    }

    @Test
    void frontierWorldsAreSeededWithPlateauPaletteWaterSlopeAndValidSplat() {
        TerrainProfile tpA = profile(41, true);
        TerrainProfile tpB = profile(42, true);
        TerrainField a1 = new TerrainField(tpA.seed, tpA);
        TerrainField a2 = new TerrainField(tpA.seed, tpA);
        TerrainField b = new TerrainField(tpB.seed, tpB);
        TerrainField dry = new TerrainField(55, profile(55, false));
        assertTrue(a1.isFrontier());
        assertEquals(a1.profile.seed, a1.seed());
        // Deterministic per seed, different between seeds.
        double diffSeeds = 0;
        for (int i = 0; i < 80; i++) {
            float x = -300f + i * 7.5f, z = 240f - i * 6.1f;
            assertEquals(a1.height(x, z), a2.height(x, z), 0f);
            diffSeeds += Math.abs(a1.height(x, z) - b.height(x, z));
            assertTrue(Float.isFinite(a1.height(x, z)));
        }
        assertTrue(diffSeeds > 1f, "different frontier seeds should sculpt different terrain");
        // Outpost plateau remains at the shared anchor height so landing pad/layout/spawn agree.
        assertEquals(TerrainField.OUTPOST_HEIGHT, a1.height(0f, 22f), 0.01f);
        assertEquals(TerrainField.OUTPOST_HEIGHT, dry.height(0f, 22f), 0.01f);
        assertNotNull(a1.profile);
        // Water basin exists only on ocean worlds and covers its seeded lake centre.
        assertTrue(a1.hasWater);
        assertTrue(a1.hasWater(a1.lakeCenterX, a1.lakeCenterZ));
        assertTrue(a1.waterDepth(a1.lakeCenterX, a1.lakeCenterZ) > 2f);
        assertFalse(a1.hasWater(0f, 22f));
        assertFalse(dry.hasWater);
        assertFalse(dry.hasWater(dry.lakeCenterX, dry.lakeCenterZ));
        assertEquals(0f, dry.waterDepth(dry.lakeCenterX, dry.lakeCenterZ), 1e-4f);
        // Splat weights are normalized everywhere and respond to the biome profile.
        float[] w = new float[4];
        float grassSumA = 0, rockSumDry = 0;
        for (int i = 0; i < 60; i++) {
            float x = -180f + i * 6.3f, z = -110f + i * 4.7f;
            float h = a1.height(x, z);
            a1.splat(x, z, h, w);
            float sum = w[0] + w[1] + w[2] + w[3];
            assertEquals(1f, sum, 1e-4f);
            for (float v : w) {
                assertTrue(v >= 0f && v <= 1f);
            }
            grassSumA += w[1];
            dry.splat(x, z, dry.height(x, z), w);
            rockSumDry += w[2];
            assertEquals(1f, w[0] + w[1] + w[2] + w[3], 1e-4f);
        }
        TerrainProfile grassy = TerrainProfile.frontier(9, 9L, 1f, 0f, false,
                new float[] {0.4f, 0.5f, 0.3f}, new float[] {0.3f, 0.8f, 0.4f}, new float[] {0.4f, 0.6f, 0.9f},
                new float[] {0.05f, 0.2f, 0.3f}, new float[] {0.2f, 0.2f, 0.4f, 0.2f, 0.95f, 0.2f}, 1);
        TerrainField green = new TerrainField(9, grassy);
        float grassSumGreen = 0;
        for (int i = 0; i < 60; i++) {
            float x = -180f + i * 6.3f, z = -110f + i * 4.7f;
            green.splat(x, z, green.height(x, z), w);
            grassSumGreen += w[1];
        }
        assertTrue(grassSumGreen > grassSumA, "high-vegetation profile has more grass coverage");
        assertTrue(rockSumDry > 0f);
        // Grass weight convenience matches splat output.
        float gx = 48f, gz = -24f;
        green.splat(gx, gz, green.height(gx, gz), w);
        assertEquals(w[1], green.grassWeight(gx, gz), 1e-6f);
    }

    @Test
    void frontierWorldLayoutIsSeededAndPlayable() {
        TerrainProfile tp = profile(77, true);
        TerrainField terrain = new TerrainField(tp.seed, tp);
        float[] rw = {0.85f, 0.35f, 0.92f, 0.45f, 0.18f, 0.95f};
        WorldLayout a = new WorldLayout(terrain, true, 77L, rw, 3);
        WorldLayout b = new WorldLayout(new TerrainField(tp.seed, tp), true, 77L, rw, 3);
        WorldLayout other = new WorldLayout(new TerrainField(tp.seed, tp), true, 78L, rw, 3);
        assertTrue(a.frontier);
        assertEquals(a.props.size(), b.props.size());
        assertEquals(a.oreNodes.size(), b.oreNodes.size());
        assertEquals(a.enemySpawns.size(), b.enemySpawns.size());
        assertEquals(3, a.enemySpawns.size());
        assertTrue(a.oreNodes.size() >= 4, "frontier outcrops seeded");
        for (int i = 0; i < a.props.size(); i++) {
            assertEquals(a.props.get(i).x, b.props.get(i).x, 0f);
            assertEquals(a.props.get(i).z, b.props.get(i).z, 0f);
            assertEquals(a.props.get(i).model, b.props.get(i).model);
        }
        assertTrue(a.props.stream().anyMatch(p -> p.model.equals("landing_pad")));
        assertTrue(a.props.stream().anyMatch(p -> p.model.equals("starship_aurora")));
        assertTrue(a.interactables.stream().anyMatch(it -> it.kind.equals("ship")));
        assertTrue(a.interactables.stream().anyMatch(it -> it.kind.equals("beacon")));
        assertNotNull(a.props.stream().filter(p -> p.model.equals("crystal_cluster")).findFirst().orElse(null));
        // Different layout seed scatters differently.
        boolean differs = a.props.size() != other.props.size();
        for (int i = 0; i < Math.min(a.props.size(), other.props.size()); i++) {
            if (Math.abs(a.props.get(i).x - other.props.get(i).x) > 0.1f) {
                differs = true;
                break;
            }
        }
        assertTrue(differs);
        // Authored Vesper layout stays non-frontier with its landmarks intact.
        WorldLayout vesper = new WorldLayout(new TerrainField(1867));
        assertFalse(vesper.frontier);
        assertTrue(vesper.interactables.stream().anyMatch(it -> it.id.equals("shrine")));
        assertTrue(vesper.props.stream().anyMatch(p -> p.model.equals("monolith")));
        assertNotEquals(a.props.size(), vesper.props.size());
    }
}
