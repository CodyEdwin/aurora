package com.codyedwin.aurora.gameplay.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipModule;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrbitSimulationTest {
    private static void step(OrbitSimulation sim, InputState in, float seconds) {
        int n = Math.max(1, Math.round(seconds * 60f));
        for (int i = 0; i < n; i++) {
            sim.update(1f / 60f, in);
            in.endFrame();
        }
    }

    @Test
    void startsNearDockFacingStationAndMovesForward() {
        OrbitSimulation sim = new OrbitSimulation(4242);
        assertEquals(0f, sim.position.x, 1e-4f);
        assertEquals(120f, sim.position.z, 1e-4f);
        Vector3 f = sim.forward(new Vector3());
        assertEquals(0f, f.x, 1e-4f);
        assertEquals(-1f, f.z, 1e-4f);
        InputState in = new InputState();
        step(sim, in, 0.5f); // idle drifts forward along -Z
        assertTrue(sim.position.z < 120f);
        float throttleBefore = sim.throttle;
        in.press(GameAction.MOVE_FORWARD);
        in.hold(GameAction.MOVE_FORWARD);
        step(sim, in, 1.5f);
        assertTrue(sim.throttle > throttleBefore);
        assertTrue(sim.speed > 100f);
        // Persistent throttle: releasing W keeps the throttle setting (arcade ship throttle).
        in.release(GameAction.MOVE_FORWARD);
        step(sim, in, 0.5f);
        assertTrue(sim.throttle > 0.9f);
    }

    @Test
    void steeringRollAndPitchClamp() {
        OrbitSimulation sim = new OrbitSimulation(7);
        InputState in = new InputState();
        in.lookDeltaX = (float) Math.toRadians(40);
        sim.update(1f / 60f, in);
        float expectedYaw = 40f * sim.turnRate / 102f;
        assertEquals(expectedYaw, sim.yawDeg, 1e-3f);
        Vector3 turned = sim.forward(new Vector3());
        double yr = Math.toRadians(expectedYaw);
        assertEquals((float) Math.sin(yr), turned.x, 0.02f);
        assertEquals(-(float) Math.cos(yr), turned.z, 0.02f);
        in.endFrame();
        in.lookDeltaY = (float) Math.toRadians(500);
        sim.update(1f / 60f, in);
        assertEquals(70f, sim.pitchDeg, 1e-3f);
        in.endFrame();
        in.lookDeltaY = (float) Math.toRadians(-500);
        sim.update(1f / 60f, in);
        assertEquals(-70f, sim.pitchDeg, 1e-3f);
        in.endFrame();
        in.press(GameAction.MOVE_RIGHT);
        in.hold(GameAction.MOVE_RIGHT);
        step(sim, in, 0.6f);
        assertTrue(sim.rollDeg > 5f);
    }

    @Test
    void boostDrainsEnergyAndRechargesWhenReleased() {
        OrbitSimulation sim = new OrbitSimulation(11);
        InputState in = new InputState();
        sim.throttle = 1f;
        step(sim, in, 2f);
        float cruise = sim.speed;
        in.press(GameAction.SPRINT);
        in.hold(GameAction.SPRINT);
        step(sim, in, 2f);
        assertTrue(sim.boosting);
        assertTrue(sim.boostEnergy < 60f);
        assertTrue(sim.speed > cruise * 1.3f, "boost speed " + sim.speed + " vs " + cruise);
        in.release(GameAction.SPRINT);
        float e = sim.boostEnergy;
        step(sim, in, 1.5f);
        assertFalse(sim.boosting);
        assertTrue(sim.boostEnergy > e);
        // Exhausted boost cannot boost until recharged.
        sim.boostEnergy = 0f;
        in.press(GameAction.SPRINT);
        in.hold(GameAction.SPRINT);
        sim.update(1f / 60f, in);
        assertFalse(sim.boosting);
    }

    @Test
    void cannonsHitAndKillRaiderInAimCone() {
        OrbitSimulation sim = new OrbitSimulation(3);
        OrbitSimulation.Raider target = sim.raiders.get(0);
        target.position.set(sim.position.x, sim.position.y, sim.position.z - 100f);
        target.state = 0; // force idle so it does not chase this frame
        for (int i = 1; i < sim.raiders.size(); i++) {
            sim.raiders.get(i).position.set(900f, 300f, 900f);
        }
        InputState in = new InputState();
        in.press(GameAction.FIRE);
        in.hold(GameAction.FIRE);
        boolean sawHit = false, sawKill = false;
        for (int i = 0; i < 40 && !sawKill; i++) {
            sim.update(1f / 60f, in);
            in.endFrame();
            for (OrbitEvent ev : sim.events()) {
                sawHit |= ev.type == OrbitEvent.Type.HIT_RAIDER;
                sawKill |= ev.type == OrbitEvent.Type.KILL;
            }
        }
        assertTrue(sawHit);
        assertTrue(sawKill);
        assertEquals(1, sim.kills);
        assertEquals(2, target.state);
        assertTrue(sim.shotsFired >= 3);
        // Cooldown limits fire rate: 40 frames (0.66 s) holds at most 5 shots at 0.14 s cooldown.
        assertTrue(sim.shotsFired <= 6);
    }

    @Test
    void raidersDamageShieldThenHullAndKill() {
        OrbitSimulation sim = new OrbitSimulation(5);
        OrbitSimulation.Raider r = sim.raiders.get(0);
        r.position.set(sim.position.x, sim.position.y, sim.position.z - 120f);
        r.state = 1;
        r.fireCooldown = 0f;
        InputState in = new InputState();
        sim.update(1f / 60f, in);
        in.endFrame();
        assertEquals(sim.maxShield - 7f, sim.shield, 0.01f);
        assertEquals(sim.maxHull, sim.hull, 0.01f);
        boolean sawHit = sim.events().stream().anyMatch(e -> e.type == OrbitEvent.Type.PLAYER_HIT);
        assertTrue(sawHit);
        // Shield absorbs damage first, then hull takes the remainder.
        float shieldLeft = sim.shield;
        sim.damage(shieldLeft);
        assertEquals(0f, sim.shield, 1e-4f);
        assertEquals(sim.maxHull, sim.hull, 1e-3f);
        sim.damage(30f);
        assertEquals(sim.maxHull - 30f, sim.hull, 1e-3f);
        sim.damage(9999f);
        assertFalse(sim.alive);
        sim.update(1f / 60f, new InputState());
        assertFalse(sim.alive);
    }

    @Test
    void dockingRequiresInteractInsideBeacon() {
        OrbitSimulation sim = new OrbitSimulation(9);
        InputState in = new InputState();
        sim.position.set(0f, 0f, -100f);
        in.press(GameAction.INTERACT);
        sim.update(1f / 60f, in);
        in.endFrame();
        assertFalse(sim.dockRequested, "far from the beacon: no dock");
        sim.position.set(OrbitSimulation.DOCK_POS);
        InputState second = new InputState();
        second.press(GameAction.INTERACT);
        sim.update(1f / 60f, second);
        second.endFrame();
        assertTrue(sim.dockRequested);
        assertTrue(sim.events().stream().anyMatch(e -> e.type == OrbitEvent.Type.DOCK));
    }

    @Test
    void asteroidCollisionPushesShipOutAndDamages() {
        OrbitSimulation sim = new OrbitSimulation(13);
        OrbitSimulation.Asteroid a = sim.asteroids.get(0);
        sim.position.set(a.position.x + 1f, a.position.y, a.position.z);
        sim.shield = 60f;
        sim.update(1f / 60f, new InputState());
        float dist = sim.position.dst(a.position);
        assertTrue(dist >= a.radius + 4.4f, "pushed out: " + dist);
        assertTrue(sim.shield < 60f);
        assertTrue(sim.events().stream().anyMatch(e -> e.type == OrbitEvent.Type.HIT_ASTEROID));
    }

    @Test
    void blueprintStatsDriveSpeedHullShieldWeaponsAndShieldRegen() {
        OrbitSimulation starter = new OrbitSimulation(31);
        assertEquals("Aurora-7", starter.shipName);
        assertTrue(starter.maxSpeed > 90f);
        assertTrue(starter.cannons == 1);
        // Heavy armour: more mass, no extra thrust -> slower but much tougher.
        ShipBlueprint heavy = ShipBlueprint.starterShip();
        heavy.name = "Bulwark";
        heavy.place(0, 1, 0, ShipModule.HULL, null, true);
        heavy.place(0, -1, 0, ShipModule.HULL, null, true);
        heavy.place(1, 0, 1, ShipModule.HULL, null, true);
        heavy.place(-1, 0, 1, ShipModule.SHIELD, null, true);
        heavy.place(0, 0, -2, ShipModule.POWER, null, true);
        heavy.place(1, 0, 2, ShipModule.ENGINE, null, true);
        OrbitSimulation tank = new OrbitSimulation(31, heavy);
        assertEquals("Bulwark", tank.shipName);
        assertTrue(tank.maxHull > starter.maxHull + 60f, "hull " + tank.maxHull + " vs " + starter.maxHull);
        assertTrue(tank.maxShield > starter.maxShield, "shield " + tank.maxShield + " vs " + starter.maxShield);
        // Extra engines on a light frame -> faster than the starter.
        ShipBlueprint racer = ShipBlueprint.starterShip();
        racer.name = "Dart";
        racer.remove(0, 0, 1, null, true);
        racer.remove(0, 0, -1, null, true);
        racer.remove(1, 0, 0, null, true);
        racer.remove(-1, 0, 0, null, true);
        racer.remove(1, 0, -1, null, true);
        racer.place(0, 0, 1, ShipModule.ENGINE, null, true);
        racer.place(0, 0, -1, ShipModule.POWER, null, true);
        // The starter engine at (0,0,2) plus the new one at (0,0,1) give twin thrust.
        assertTrue(racer.isValid(), racer.validate().toString());
        OrbitSimulation fast = new OrbitSimulation(31, racer);
        assertEquals("Dart", fast.shipName);
        assertTrue(fast.maxSpeed > starter.maxSpeed, "fast " + fast.maxSpeed + " vs " + starter.maxSpeed);
        assertTrue(fast.turnRate > tank.turnRate);
        // Unarmed ship cannot fire; extra cannons increase per-shot output.
        ShipBlueprint unarmed = ShipBlueprint.starterShip();
        unarmed.remove(1, 0, -1, null, true);
        assertTrue(unarmed.isValid());
        OrbitSimulation noGun = new OrbitSimulation(31, unarmed);
        assertEquals(0, noGun.cannons);
        InputState in = new InputState();
        in.press(GameAction.FIRE);
        in.hold(GameAction.FIRE);
        step(noGun, in, 0.5f);
        assertEquals(0, noGun.shotsFired);
        assertTrue(noGun.events().stream().noneMatch(e -> e.type == OrbitEvent.Type.SHOT));
        ShipBlueprint twin = ShipBlueprint.starterShip();
        twin.place(-1, 0, -1, ShipModule.CANNON, null, true);
        twin.place(2, 0, 0, ShipModule.POWER, null, true);
        assertTrue(twin.isValid(), twin.validate().toString());
        OrbitSimulation twoGuns = new OrbitSimulation(31, twin);
        assertEquals(2, twoGuns.cannons);
        assertTrue(twoGuns.shotDamage > starter.shotDamage, "two cannons fold damage into stats");
        // One volley splits folded damage across both cannons so effective DPS equals Stats.dps.
        OrbitSimulation.Raider dummy = twoGuns.raiders.get(0);
        dummy.position.set(twoGuns.position.x, twoGuns.position.y, twoGuns.position.z - 100f);
        dummy.state = 2;
        dummy.respawnTimer = 99f;
        dummy.hp = 100f;
        dummy.state = 0;
        for (int i = 1; i < twoGuns.raiders.size(); i++) {
            twoGuns.raiders.get(i).position.set(900f, 300f, 900f);
        }
        InputState volley = new InputState();
        volley.press(GameAction.FIRE);
        volley.hold(GameAction.FIRE);
        twoGuns.update(1f / 60f, volley);
        assertEquals(100f - twoGuns.shotDamage / 2f, dummy.hp, 1e-3f);
        assertEquals(twoGuns.shotDamage * 7f, twoGuns.blueprint.stats().dps, 0.5f);
        // Shield regenerates after 4 s without taking damage.
        OrbitSimulation regen = new OrbitSimulation(31);
        for (OrbitSimulation.Raider rd : regen.raiders) {
            rd.state = 2;
            rd.respawnTimer = 999f;
        }
        regen.damage(15f);
        float afterHit = regen.shield;
        step(regen, new InputState(), 3.5f);
        assertTrue(regen.shield <= afterHit + 0.01f, "no regen inside the 4 s delay");
        step(regen, new InputState(), 1.5f);
        assertTrue(regen.shield > afterHit, "shield regen after delay");
    }

    @Test
    void sharedTargetModeReportsHitsWithoutLocalDamageOrRaiderAttacks() {
        OrbitSimulation sim = new OrbitSimulation(21);
        List<OrbitTarget> targets = new ArrayList<>();
        OrbitTarget near = new OrbitTarget(7);
        near.x = sim.position.x;
        near.y = sim.position.y;
        near.z = sim.position.z - 100f;
        near.hp = 42f;
        near.maxHp = 42f;
        targets.add(near);
        OrbitTarget behind = new OrbitTarget(8);
        behind.x = sim.position.x;
        behind.y = sim.position.y;
        behind.z = sim.position.z + 150f;
        targets.add(behind);
        sim.setExternalTargets(targets);
        assertTrue(sim.usesExternalTargets());
        // One volley reports a host-authoritative SHARED_HIT with the blueprint damage split.
        InputState in = new InputState();
        in.press(GameAction.FIRE);
        in.hold(GameAction.FIRE);
        boolean sawShared = false;
        int hitId = -1;
        float hitDamage = 0f;
        for (int i = 0; i < 6; i++) {
            sim.update(1f / 60f, in);
            in.endFrame();
            for (OrbitEvent ev : sim.events()) {
                assertFalse(ev.type == OrbitEvent.Type.HIT_RAIDER || ev.type == OrbitEvent.Type.KILL
                        || ev.type == OrbitEvent.Type.ENEMY_SHOT || ev.type == OrbitEvent.Type.PLAYER_HIT,
                        "standalone raider events must not fire in shared mode: " + ev.type);
                if (ev.type == OrbitEvent.Type.SHARED_HIT) {
                    sawShared = true;
                    hitId = ev.a;
                    hitDamage = ev.value;
                }
            }
        }
        assertTrue(sawShared);
        assertEquals(7, hitId, "nearest target in the aim cone is reported");
        assertEquals(sim.shotDamage / Math.max(1, sim.cannons), hitDamage, 1e-4f);
        assertEquals(42f, near.hp, 1e-4f, "simulation never mutates authoritative target hp");
        assertEquals(0, sim.kills, "kills are tracked by the host world");
        // Internal raiders are frozen in shared mode, so nobody takes damage while idle.
        for (int i = 0; i < 300; i++) {
            sim.update(1f / 60f, new InputState());
        }
        assertEquals(sim.maxShield, sim.shield, 1e-4f);
        assertEquals(sim.maxHull, sim.hull, 1e-4f);
        // No targets in the cone -> no shared hit.
        sim.setExternalTargets(new ArrayList<>());
        InputState again = new InputState();
        again.press(GameAction.FIRE);
        again.hold(GameAction.FIRE);
        for (int i = 0; i < 12; i++) {
            sim.update(1f / 60f, again);
            again.endFrame();
            for (OrbitEvent ev : sim.events()) {
                assertFalse(ev.type == OrbitEvent.Type.SHARED_HIT);
            }
        }
        // Leaving shared mode restores the standalone raider simulation.
        sim.setExternalTargets(null);
        assertFalse(sim.usesExternalTargets());
    }

    @Test
    void arenaBoundaryAndDeterministicReset() {
        OrbitSimulation sim = new OrbitSimulation(21);
        sim.position.set(2500f, 0f, 0f);
        sim.update(1f / 60f, new InputState());
        assertTrue(sim.position.len() <= OrbitSimulation.ARENA_RADIUS + 1f);
        OrbitSimulation a = new OrbitSimulation(77);
        OrbitSimulation b = new OrbitSimulation(77);
        InputState in = new InputState();
        in.press(GameAction.MOVE_FORWARD);
        in.hold(GameAction.MOVE_FORWARD);
        in.lookDeltaX = 0.01f;
        for (int i = 0; i < 60; i++) {
            a.update(1f / 60f, in);
            b.update(1f / 60f, in);
            in.endFrame();
            in.lookDeltaX = 0.01f;
        }
        assertEquals(a.position.x, b.position.x, 1e-5f);
        assertEquals(a.position.z, b.position.z, 1e-5f);
        assertEquals(a.kills, b.kills);
        for (int i = 0; i < a.raiders.size(); i++) {
            assertEquals(a.raiders.get(i).position.x, b.raiders.get(i).position.x, 1e-5f);
        }
        a.kills = 9;
        a.reset();
        assertEquals(0, a.kills);
        assertEquals(120f, a.position.z, 1e-4f);
        assertNotNull(a.events());
    }
}
