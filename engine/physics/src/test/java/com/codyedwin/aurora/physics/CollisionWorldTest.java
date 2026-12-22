package com.codyedwin.aurora.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.math.Vector3;
import org.junit.jupiter.api.Test;

class CollisionWorldTest {
    private static final HeightSampler FLAT = (x, z) -> 0f;

    @Test
    void raycastHitsTerrainAndRespectsMaxDistance() {
        CollisionWorld world = new CollisionWorld((x, z) -> 0.1f * x);
        RayHit hit = new RayHit();
        // From above, pointing straight down at x=10 -> terrain height 1.0.
        assertTrue(world.raycast(new Vector3(10f, 5f, 0f), new Vector3(0f, -1f, 0f), 20f, hit));
        assertEquals(1, hit.kind);
        assertEquals(4.0f, hit.t, 0.08f);
        assertEquals(1.0f, hit.point.y, 0.08f);
        assertTrue(hit.normal.y > 0.9f);
        // Too short a ray misses.
        assertFalse(world.raycast(new Vector3(10f, 5f, 0f), new Vector3(0f, -1f, 0f), 2f, hit));
        // Horizontal ray above flat ground misses.
        CollisionWorld flat = new CollisionWorld(FLAT);
        assertFalse(flat.raycast(new Vector3(0f, 2f, 0f), new Vector3(1f, 0f, 0f), 50f, hit));
        // Diagonal ray hits the ground at the expected distance (y=2, 45 degrees -> ~2.83).
        assertTrue(flat.raycast(new Vector3(0f, 2f, 0f), new Vector3(0.7071f, -0.7071f, 0f), 50f, hit));
        assertEquals(2.83f, hit.t, 0.12f);
    }

    @Test
    void raycastHitsOrientedBoxWithCorrectNormal() {
        CollisionWorld world = new CollisionWorld(FLAT);
        world.addBox(new Obb(0f, 1f, 10f, 2f, 2f, 2f, 45f));
        RayHit hit = new RayHit();
        assertTrue(world.raycast(new Vector3(0f, 1f, 0f), new Vector3(0f, 0f, 1f), 30f, hit));
        assertEquals(2, hit.kind);
        assertEquals(0, hit.boxIndex);
        // The 45-degree rotated square projects a diamond: along x=0 the near face sits at z = 10 - sqrt(2) ~ 8.586.
        assertEquals(8.586f, hit.t, 0.02f);
        assertTrue(hit.normal.z < -0.5f);
        // Grazing ray above the box misses.
        assertFalse(world.raycast(new Vector3(0f, 2.5f, 0f), new Vector3(0f, 0f, 1f), 30f, hit));
    }

    @Test
    void groundHeightIncludesWalkableBoxTopsOnly() {
        CollisionWorld world = new CollisionWorld(FLAT);
        world.addBox(new Obb(4f, 0.25f, 0f, 2f, 0.5f, 2f, 0f)); // top at 0.5 (step-up-able)
        world.addBox(new Obb(10f, 2f, 0f, 2f, 4f, 2f, 0f));    // tall wall top at 4
        assertEquals(0.5f, world.groundHeight(4f, 0f, 0f, 0.4f, 0.55f), 1e-4f);
        assertEquals(0f, world.groundHeight(4f, 0f, 0f, 0.4f, 0.3f), 1e-4f); // step too high when stepHeight is low
        assertEquals(0f, world.groundHeight(10f, 0f, 0f, 0.4f, 0.55f), 1e-4f);
    }

    @Test
    void resolveHorizontalPushesCapsuleOutOfBox() {
        CollisionWorld world = new CollisionWorld(FLAT);
        world.addBox(new Obb(0f, 1.5f, 0f, 2f, 3f, 2f, 0f)); // x in [-1,1], z in [-1,1]
        Vector3 pos = new Vector3(0.9f, 0f, 0.2f); // 0.5m inside the +X face (radius 0.4)
        assertTrue(world.resolveHorizontal(pos, 0.4f, 1.8f));
        assertEquals(1.4f, pos.x, 1e-4f);
        assertEquals(0.2f, pos.z, 1e-4f);
        // Standing on top (feet at y=3) does not collide.
        Vector3 onTop = new Vector3(0f, 3.0f, 0f);
        assertFalse(world.resolveHorizontal(onTop, 0.4f, 1.8f));
        // Low step (top 0.5) is ignored when feet are at 0 (step-up).
        CollisionWorld stepWorld = new CollisionWorld(FLAT);
        stepWorld.addBox(new Obb(3f, 0.25f, 0f, 2f, 0.5f, 2f, 0f));
        Vector3 atStep = new Vector3(1.85f, 0f, 0f);
        stepWorld.resolveHorizontal(atStep, 0.4f, 1.8f);
        assertEquals(1.85f, atStep.x, 1e-4f);
    }

    @Test
    void lineOfSightBlockedByBox() {
        CollisionWorld world = new CollisionWorld(FLAT);
        world.addBox(new Obb(5f, 1f, 0f, 1f, 2f, 1f, 0f));
        assertFalse(world.lineOfSight(new Vector3(0f, 1f, 0f), new Vector3(10f, 1f, 0f)));
        assertTrue(world.lineOfSight(new Vector3(0f, 3f, 0f), new Vector3(10f, 3f, 0f)));
    }
}
