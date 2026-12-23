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
        assertEquals(11, ShipModule.values().length, "v0.9 adds Shielded Cargo to the ten v0.8 modules");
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
        // v0.5: survival worlds reject the legacy grid builder and the free starter ship command.
        assertFalse(w.applyCommand(1, "build:0,0,0,COCKPIT"));
        assertFalse(w.applyCommand(1, "shipstarter"));
        assertFalse(w.applyCommand(1, "orbit:0,10,0,0,0,0,0"));
        // Movement allowed for non-host even when locked.
        assertTrue(w.applyCommand(2, "move:1,2,3,45,10"));
        assertEquals(45f, w.players().get(2).yawDeg, 1e-4f);
        // Creative mode keeps the legacy grid builder for free-form tooling and scripts.
        w.creative = true;
        w.locked = false;
        assertTrue(w.applyCommand(1, "build:0,0,0,COCKPIT"));
        SandboxWorld.Player host = w.players().get(1);
        assertEquals(40, host.resources.count(Resource.COBALT), "creative build is free");
        assertTrue(w.applyCommand(1, "build:0,0,1,ENGINE"));
        assertNotNull(w.playerShip(1));
        assertTrue(w.applyCommand(1, "unbuild:0,0,1"));
        assertEquals(40, host.resources.count(Resource.COBALT), "creative build/unbuild never touches the legacy pool");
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
    void sharedOrbitRaidersStepRespawnHitCommandsAndPersist() {
        SandboxWorld w = new SandboxWorld("Orbit", 1867L, true);
        w.join(1, "Alex");
        // Creative worlds can grant the starter Aurora-7 via shipstarter; survival must craft.
        assertTrue(w.applyCommand(1, "shipstarter"));
        assertTrue(w.applyCommand(1, "orbit:10,20,30,45,5,-10,0.6"));
        SandboxWorld.Ship ship = w.playerShip(1);
        assertNotNull(ship);
        assertTrue(ship.inOrbit);
        assertEquals(10f, ship.x, 1f);
        assertEquals(0.6f, ship.throttle, 1e-4f);
        assertTrue(ship.blueprint.isValid(), "starter ship is flight-ready");
        // Shared raider wing exists deterministically and patrols with the orbital clock.
        assertEquals(4, w.orbitRaiders().size());
        SandboxWorld.OrbitRaider r1 = w.orbitRaiders().get(1);
        float[] pose1 = new float[4];
        float[] pose2 = new float[4];
        SandboxWorld.orbitRaiderPose(r1, 0f, pose1);
        for (int i = 0; i < 4; i++) {
            w.stepOrbit(0.25f); // stepOrbit clamps large frames to 0.25 s
        }
        SandboxWorld.orbitRaiderPose(r1, w.orbitTime, pose2);
        assertEquals(1f, w.orbitTime, 1e-4f);
        float moved = (float) Math.sqrt((pose2[0] - pose1[0]) * (pose2[0] - pose1[0]) + (pose2[2] - pose1[2]) * (pose2[2] - pose1[2]));
        assertTrue(moved > 5f, "raider patrol moved " + moved);
        // Damage + kill + respawn.
        assertTrue(w.applyCommand(1, "orbithit:1,14"));
        assertEquals(28f, r1.hp, 1e-3f);
        assertFalse(w.applyCommand(1, "orbithit:999,10"), "unknown raider rejected");
        assertFalse(w.applyCommand(1, "orbithit:1,0"), "non-positive damage rejected");
        assertFalse(w.applyOrbitHit(99, 1, 10f), "unknown player rejected");
        assertTrue(w.applyCommand(1, "orbithit:1,14"));
        assertTrue(w.applyCommand(1, "orbithit:1,9999"), "damage is clamped, not trusted");
        assertFalse(r1.alive);
        assertEquals(0f, r1.hp, 1e-4f);
        assertEquals(SandboxWorld.ORBIT_RAIDER_RESPAWN, r1.respawnTimer, 1e-4f);
        assertEquals(1, w.orbitKills);
        assertFalse(w.applyOrbitHit(1, 1, 10f), "dead raider ignores hits");
        for (int i = 0; i < 150; i++) {
            w.stepOrbit(0.1f);
        }
        assertTrue(r1.alive, "raider respawns after 14 s");
        assertEquals(r1.maxHp, r1.hp, 1e-4f);
        // A second player gets a free starter ship and can dock.
        w.join(2, "Blake");
        assertTrue(w.applyCommand(2, "shipstarter"));
        assertTrue(w.playerShip(2).blueprint.isValid());
        assertTrue(w.applyCommand(2, "orbit:0,10,120,0,0,0,0.3"));
        assertTrue(w.playerShip(2).inOrbit);
        assertTrue(w.applyCommand(2, "orbitdock"));
        assertFalse(w.playerShip(2).inOrbit);
        // Snapshot round-trip preserves ships, orbit clock, kills and raiders.
        String saved = w.save();
        SandboxWorld loaded = SandboxWorld.load(saved);
        assertEquals(w.orbitTime, loaded.orbitTime, 1e-3f);
        assertEquals(w.orbitKills, loaded.orbitKills);
        assertTrue(loaded.playerShip(1).inOrbit);
        assertEquals(w.playerShip(1).throttle, loaded.playerShip(1).throttle, 1e-4f);
        assertEquals(w.playerShip(1).blueprint.serialize(), loaded.playerShip(1).blueprint.serialize());
        assertEquals(w.orbitRaiders().get(1).hp, loaded.orbitRaiders().get(1).hp, 1e-4f);
        assertEquals(w.orbitRaiders().get(1).alive, loaded.orbitRaiders().get(1).alive);
        assertEquals(saved, loaded.save(), "orbit snapshot save is deterministic");
    }

    @Test
    void hostPreparedSnapshotRecoversHostPlayerClearsOrbitAndReadsLegacyFormat() {
        SandboxWorld w = new SandboxWorld("Orbit", 1867L, true);
        w.join(1, "Alex");
        assertTrue(w.applyCommand(1, "shipstarter"));
        w.applyCommand(1, "orbit:10,20,30,45,0,0,0.8");
        w.stepOrbit(0.25f);
        w.stepOrbit(0.25f);
        w.applyCommand(1, "orbithit:2,10");
        String saved = w.save();
        // Loaded snapshot has no player 0 (the old host left): prepareForHost recreates the host.
        SandboxWorld loaded = SandboxWorld.load(saved).prepareForHost("Pathfinder");
        assertEquals(0, loaded.hostId);
        assertTrue(loaded.players().containsKey(0));
        assertEquals("Pathfinder", loaded.players().get(0).name);
        assertEquals("Alex", loaded.players().get(1).name);
        assertTrue(loaded.players().get(0).id == 0);
        // Orbital flight does not survive a save: ships return to the pad with zero throttle.
        assertFalse(loaded.playerShip(1).inOrbit);
        assertEquals(0f, loaded.playerShip(1).throttle, 1e-4f);
        assertTrue(loaded.playerShip(1).blueprint.isValid());
        // Shared orbit progress (raider damage, clock) is preserved.
        assertEquals(0.5f, loaded.orbitTime, 1e-4f);
        assertEquals(32f, loaded.orbitRaiders().get(2).hp, 1e-3f);
        // Existing host player 0 keeps its name and a new player id never collides.
        SandboxWorld again = SandboxWorld.load(loaded.save()).prepareForHost("SomeoneElse");
        assertEquals("Pathfinder", again.players().get(0).name);
        assertNotNull(again.playerShip(1));
        // A missing snapshot player 0 gets joined with nextPlayerId kept safe.
        SandboxWorld noHost = new SandboxWorld("NoHost", 7L, false);
        noHost.join(5, "Five");
        SandboxWorld imported = SandboxWorld.load(noHost.save()).prepareForHost("Pathfinder");
        assertEquals(0, imported.hostId);
        assertTrue(imported.players().containsKey(0));
        assertTrue(imported.players().containsKey(5));
        assertEquals("Five", imported.players().get(5).name);
        // Legacy v0.3.0 snapshot (no orbit header, no O| rows, S| without throttle column) loads.
        StringBuilder legacy = new StringBuilder();
        for (String line : saved.split("\n")) {
            if (line.startsWith("orbit=") || line.startsWith("O|")) {
                continue;
            }
            if (line.startsWith("S|")) {
                String[] cols = line.split("\\|", -1);
                // id owner x y z yaw pitch roll inOrbit throttle blueprint -> drop throttle (10)
                legacy.append(cols[0]).append('|').append(cols[1]).append('|').append(cols[2]).append('|')
                        .append(cols[3]).append('|').append(cols[4]).append('|').append(cols[5]).append('|')
                        .append(cols[6]).append('|').append(cols[7]).append('|').append(cols[8]).append('|')
                        .append(cols[9]).append('|').append(cols[11]).append('\n');
            } else {
                legacy.append(line).append('\n');
            }
        }
        SandboxWorld old = SandboxWorld.load(legacy.toString());
        assertNotNull(old.playerShip(1));
        assertEquals(0f, old.playerShip(1).throttle, 1e-4f);
        assertTrue(old.playerShip(1).inOrbit);
        assertEquals(4, old.orbitRaiders().size(), "missing raider rows seed the default wing");
        assertEquals(0f, old.orbitTime, 1e-4f);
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
