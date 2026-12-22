package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SandboxTest {
    @Test
    void catalogHasNineModulesWithCostsAndStarterShipValid() {
        assertEquals(9, ShipModule.values().length);
        for (ShipModule m : ShipModule.values()) {
            assertTrue(m.costMap().size() > 0, m + " needs a resource cost");
            assertTrue(m.mass > 0f);
        }
        ShipBlueprint bp = ShipBlueprint.starterShip();
        assertEquals("Aurora-7", bp.name);
        List<String> issues = bp.validate();
        assertTrue(issues.isEmpty(), "starter ship issues: " + issues);
        ShipBlueprint.Stats s = bp.stats();
        assertTrue(s.maxSpeed > 80f && s.maxSpeed <= 420f);
        assertTrue(s.hull > 60f && s.shield > 0f);
        assertTrue(s.dps > 0f);
        assertEquals(1, s.cannons);
        assertEquals(1, bp.count(ShipModule.COCKPIT));
    }

    @Test
    void placementConsumesAndRefundsResourcesAndCreativeIsFree() {
        ShipBlueprint bp = new ShipBlueprint();
        Resource.SimplePool pool = new Resource.SimplePool(10, 2, 2, 10);
        assertTrue(bp.place(0, 0, 0, ShipModule.COCKPIT, pool, false));
        assertEquals(10 - 6, pool.count(Resource.COBALT));
        assertEquals(10 - 2, pool.count(Resource.PLATING));
        // Can't afford a second cockpit anyway, and only one cockpit is allowed.
        pool.add(Resource.COBALT, 100);
        pool.add(Resource.PLATING, 100);
        assertFalse(bp.place(1, 0, 0, ShipModule.COCKPIT, pool, false));
        // Out of bounds / occupied cells are rejected.
        assertFalse(bp.place(99, 0, 0, ShipModule.HULL, pool, false));
        assertFalse(bp.place(0, 0, 0, ShipModule.HULL, pool, false));
        // Poor pool cannot afford an engine.
        Resource.SimplePool poor = new Resource.SimplePool(0, 0, 0, 0);
        assertFalse(bp.place(0, 0, 1, ShipModule.ENGINE, poor, false));
        // Creative ignores cost.
        assertTrue(bp.place(0, 0, 1, ShipModule.ENGINE, poor, true));
        // Removing refunds the full cost in survival mode.
        int before = pool.count(Resource.COBALT);
        ShipModule removed = bp.remove(0, 0, 0, pool, false);
        assertEquals(ShipModule.COCKPIT, removed);
        assertEquals(before + ShipModule.COCKPIT.cost(Resource.COBALT), pool.count(Resource.COBALT));
        assertNull(bp.remove(0, 0, 0, pool, false));
    }

    @Test
    void validationDetectsMissingPartsDisconnectionAndPowerDeficit() {
        ShipBlueprint empty = new ShipBlueprint();
        assertFalse(empty.isValid());
        ShipBlueprint noEngine = new ShipBlueprint();
        noEngine.place(0, 0, 0, ShipModule.COCKPIT, null, true);
        assertTrue(noEngine.validate().stream().anyMatch(s -> s.contains("Engine")));
        ShipBlueprint disconnected = ShipBlueprint.starterShip();
        disconnected.place(5, 3, 5, ShipModule.HULL, null, true);
        assertTrue(disconnected.validate().stream().anyMatch(s -> s.contains("disconnected")));
        ShipBlueprint unpowered = new ShipBlueprint();
        unpowered.place(0, 0, 0, ShipModule.COCKPIT, null, true);
        unpowered.place(0, 0, 1, ShipModule.ENGINE, null, true);
        List<String> issues = unpowered.validate();
        // cockpit 4 + engine 8 = 12 used, 0 produced.
        assertTrue(issues.stream().anyMatch(s -> s.contains("Power deficit")), issues.toString());
    }

    @Test
    void statsScaleWithModulesAndSerializationRoundTrips() {
        ShipBlueprint a = ShipBlueprint.starterShip();
        float baseMass = a.stats().mass;
        assertTrue(a.place(0, 1, 0, ShipModule.HULL, null, true));
        assertTrue(a.stats().mass > baseMass);
        assertFalse(a.place(0, 1, 0, ShipModule.ENGINE, null, false), "occupied cell");
        assertTrue(a.place(2, 0, 0, ShipModule.ENGINE, null, true));
        ShipBlueprint b = ShipBlueprint.deserialize(a.serialize());
        assertEquals(a.serialize(), b.serialize());
        assertEquals(a.moduleCount(), b.moduleCount());
        assertEquals(a.stats().maxSpeed, b.stats().maxSpeed, 1e-4f);
        assertEquals(a.stats().mass, b.stats().mass, 1e-4f);
        assertEquals(a.isValid(), b.isValid());
    }

    @Test
    void worldCommandsPermissionsAndShipyardCosts() {
        SandboxWorld w = new SandboxWorld("Test Yard", 1867L, false);
        w.join(1, "Host");
        w.join(2, "Guest");
        assertTrue(w.canBuild(1) && w.canBuild(2));
        w.locked = true;
        assertTrue(w.canBuild(1));
        assertFalse(w.canBuild(2));
        assertFalse(w.applyCommand(2, "spawn:cargo_container,1,8,1,0"));
        assertFalse(w.applyCommand(2, "build:0,0,0,COCKPIT"));
        // Host builds a ship from resources: cockpit (6 cobalt, 2 plating) + engine (4 cobalt, 1 cell, 2 plating).
        assertTrue(w.applyCommand(1, "build:0,0,0,COCKPIT"));
        SandboxWorld.Player host = w.players().get(1);
        assertEquals(40 - 6, host.resources.count(Resource.COBALT));
        assertTrue(w.applyCommand(1, "build:0,0,1,ENGINE"));
        assertNotNull(w.playerShip(1));
        // Unbuild refunds into the player's pool.
        int cobaltBefore = host.resources.count(Resource.COBALT);
        assertTrue(w.applyCommand(1, "unbuild:0,0,1"));
        assertEquals(cobaltBefore + ShipModule.ENGINE.cost(Resource.COBALT), host.resources.count(Resource.COBALT));
        // Movement allowed for non-host even when locked.
        assertTrue(w.applyCommand(2, "move:1,2,3,45,10"));
        assertEquals(45f, w.players().get(2).yawDeg, 1e-4f);
        // Creative world lets guest build for free.
        w.creative = true;
        w.locked = false;
        SandboxWorld.Player guest = w.players().get(2);
        int guestCobalt = guest.resources.count(Resource.COBALT);
        assertTrue(w.applyCommand(2, "build:0,0,0,COCKPIT"));
        assertEquals(guestCobalt, guest.resources.count(Resource.COBALT));
    }

    @Test
    void propsFallBounceSettleAndReactToExplosions() {
        SandboxWorld w = new SandboxWorld("Props", 1L, true);
        w.join(1, "Host");
        assertTrue(w.applyCommand(1, "spawn:cargo_container,5,12,5,30"));
        SandboxWorld.Prop p = w.props().get(1);
        assertNotNull(p);
        assertFalse(p.settled);
        SandboxWorld.GroundHeight flat = (x, z) -> 2f;
        for (int i = 0; i < 600 && !p.settled; i++) {
            w.step(1f / 60f, flat);
        }
        assertTrue(p.settled, "prop should settle on the ground");
        assertEquals(2f, p.y, 1e-3f);
        // Explosion wakes nearby props and adds velocity; far props are untouched.
        assertTrue(w.applyCommand(1, "spawn:cargo_container,60,2.5,5,0"));
        SandboxWorld.Prop far = w.props().get(2);
        far.settled = true;
        assertTrue(w.explode(5f, 2f, 5f, 10f));
        assertFalse(p.settled);
        assertTrue(p.vy > 0f || p.vx != 0f || p.vz != 0f);
        assertTrue(far.settled);
        // Remove + caps.
        assertTrue(w.applyCommand(1, "remove:1"));
        assertEquals(1, w.props().size());
        assertFalse(w.applyCommand(1, "remove:999"), "removing a missing prop is rejected");
        for (int i = 0; i < SandboxWorld.MAX_PROPS + 20; i++) {
            w.spawnProp(1, "alien_tree", i, 5, 0, 0);
        }
        assertEquals(SandboxWorld.MAX_PROPS, w.props().size());
        // Unknown or path-like model names are rejected (clients cannot make peers load arbitrary assets).
        assertFalse(w.applyCommand(1, "spawn:../../evil,0,5,0,0"));
        assertFalse(w.applyCommand(1, "spawn:not_a_model,0,5,0,0"));
        assertNull(w.spawnProp(1, "../../etc/passwd", 0, 5, 0, 0));
        assertEquals(SandboxWorld.MAX_PROPS, w.props().size());
    }

    @Test
    void worldSaveLoadRoundTripsDeterministically() {
        SandboxWorld w = new SandboxWorld("Vesper Yard", 987654321L, true);
        w.join(1, "Alex");
        w.join(2, "Blake");
        w.movePlayer(2, 10f, 6f, -4f, 90f, 12f);
        w.applyCommand(1, "spawn:habitat_dome,4,9,4,15");
        w.applyCommand(1, "build:0,0,0,COCKPIT");
        w.applyCommand(1, "build:0,0,1,ENGINE");
        w.playerShip(1).blueprint.name = "Alex's Dart";
        w.playerShip(1).inOrbit = true;
        String saved = w.save();
        SandboxWorld loaded = SandboxWorld.load(saved);
        assertEquals("Vesper Yard", loaded.worldName);
        assertEquals(987654321L, loaded.seed);
        assertTrue(loaded.creative);
        assertEquals(2, loaded.players().size());
        assertEquals(90f, loaded.players().get(2).yawDeg, 1e-4f);
        assertEquals(1, loaded.props().size());
        assertEquals("habitat_dome", loaded.props().get(1).model);
        assertNotNull(loaded.playerShip(1));
        assertTrue(loaded.playerShip(1).inOrbit);
        assertEquals("Alex's Dart", loaded.playerShip(1).blueprint.name);
        assertEquals(w.playerShip(1).blueprint.serialize(), loaded.playerShip(1).blueprint.serialize());
        // Saving the loaded world produces the identical snapshot.
        assertEquals(saved, loaded.save());
        // Garbage input degrades to an empty world.
        assertTrue(SandboxWorld.load("not a snapshot").players().isEmpty());
    }
}
