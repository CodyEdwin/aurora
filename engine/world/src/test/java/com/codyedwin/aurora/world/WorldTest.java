package com.codyedwin.aurora.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.physics.CollisionWorld;
import org.junit.jupiter.api.Test;

class WorldTest {
    @Test
    void terrainIsDeterministicAndBounded() {
        TerrainField a = new TerrainField(1867);
        TerrainField b = new TerrainField(1867);
        for (int i = 0; i < 200; i++) {
            float x = -440f + i * 4.4f;
            float z = 300f - i * 3.1f;
            assertEquals(a.height(x, z), b.height(x, z), 0f);
            assertTrue(Float.isFinite(a.height(x, z)));
        }
        // Outpost plateau is flat at the authored height.
        assertEquals(TerrainField.OUTPOST_HEIGHT, a.height(0f, 22f), 0.01f);
        assertEquals(TerrainField.OUTPOST_HEIGHT, a.height(20f, 30f), 0.05f);
        // Mountain rim rises far above the basin.
        float rim = a.height(400f, 0f);
        assertTrue(rim > 15f, "rim height " + rim);
        // Lake basin centre is below the water line.
        assertTrue(a.hasWater(TerrainField.LAKE_X, TerrainField.LAKE_Z));
        assertTrue(a.waterDepth(TerrainField.LAKE_X, TerrainField.LAKE_Z) > 2f);
        assertFalse(a.hasWater(0f, 22f));
    }

    @Test
    void splatWeightsSumToOneAndFavorBiomes() {
        TerrainField field = new TerrainField(1867);
        float[] w = new float[4];
        for (int i = 0; i < 150; i++) {
            float x = -400f + i * 5.3f;
            float z = 260f - i * 3.7f;
            float h = field.height(x, z);
            field.splat(x, z, h, w);
            float sum = w[0] + w[1] + w[2] + w[3];
            assertEquals(1f, sum, 1e-4f);
            for (float v : w) {
                assertTrue(v >= 0f && v <= 1f);
            }
        }
        // Dawn Expanse center should be grass-dominated.
        float h = field.height(128f, -158f);
        field.splat(128f, -158f, h, w);
        assertTrue(w[1] > 0.3f, "grass weight at Dawn Expanse = " + w[1]);
        // Outpost plateau is regolith/concrete apron.
        field.splat(0f, 22f, TerrainField.OUTPOST_HEIGHT, w);
        assertTrue(w[0] > 0.7f, "regolith weight at outpost = " + w[0]);
        // Splat with a precomputed normal produces identical weights (fast terrain build path).
        float[] withNormal = new float[4];
        float[] n = new float[3];
        for (int i = 0; i < 60; i++) {
            float sx = -180f + i * 6.1f, sz = 90f - i * 2.3f;
            float sh = field.height(sx, sz);
            field.normal(sx, sz, n);
            field.splat(sx, sz, sh, w);
            field.splat(sx, sz, sh, n[0], n[1], n[2], withNormal);
            for (int k = 0; k < 4; k++) {
                assertEquals(w[k], withNormal[k], 1e-6f);
            }
        }
    }

    @Test
    void regionsCoverTheWorld() {
        assertEquals(Regions.HELIOS_OUTPOST, Regions.nearest(0f, 22f));
        assertEquals(Regions.DAWN_EXPANSE, Regions.nearest(128f, -158f));
        assertEquals(Regions.COBALT_FLATS, Regions.nearest(-172f, -48f));
        assertEquals(Regions.MERIDIAN_WRECK, Regions.nearest(118f, 178f));
        assertEquals(Regions.MONOLITH_BASIN, Regions.nearest(-120f, 182f));
        for (Regions r : Regions.values()) {
            assertNotNull(r.displayName);
            assertFalse(r.description.isEmpty());
        }
    }

    @Test
    void layoutPlacesLandmarksGroundAndColliders() {
        TerrainField field = new TerrainField(1867);
        CollisionWorld collision = new CollisionWorld(field::height);
        WorldLayout layout = new WorldLayout(field);
        layout.buildColliders(collision);
        assertTrue(layout.props.size() > 80);
        assertTrue(layout.enemySpawns.size() >= 15);
        assertTrue(layout.lights.size() > 10);
        assertTrue(layout.oreNodes.size() >= 5);
        assertTrue(collision.boxes().size() > 30);
        // Key interactables exist.
        boolean ship = false, relay = false, shrine = false;
        for (WorldLayout.Interactable it : layout.interactables) {
            ship |= it.id.equals("ship");
            relay |= it.id.equals("relay");
            shrine |= it.id.equals("shrine");
        }
        assertTrue(ship && relay && shrine);
        // Layout is deterministic.
        WorldLayout again = new WorldLayout(field);
        assertEquals(layout.props.size(), again.props.size());
        assertEquals(layout.props.get(10).x, again.props.get(10).x, 0f);
        // Player spawn stands on the plateau.
        assertTrue(Math.abs(field.height(layout.spawnX, layout.spawnZ) - TerrainField.OUTPOST_HEIGHT) < 0.05f);
    }

    @Test
    void terrainLodTiersAndChunkGridAreConsistent() {
        assertEquals(3, TerrainStreamer.SEGMENTS.length);
        assertTrue(TerrainStreamer.SEGMENTS[0] > TerrainStreamer.SEGMENTS[1]);
        assertTrue(TerrainStreamer.SEGMENTS[1] > TerrainStreamer.SEGMENTS[2]);
        assertEquals(64, TerrainStreamer.CHUNK_SIZE);
        assertTrue(TerrainStreamer.LOD_DISTANCES[0] < TerrainStreamer.LOD_DISTANCES[1]);
        // World radius spans at least 12 chunks across (>= 768 m).
        assertTrue(TerrainField.WORLD_RADIUS * 2f >= 768f);
    }
}
