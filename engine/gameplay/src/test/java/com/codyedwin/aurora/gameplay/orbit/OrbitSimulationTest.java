package com.codyedwin.aurora.gameplay.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.InputState;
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
        assertEquals(40f, sim.yawDeg, 1e-3f);
        Vector3 turned = sim.forward(new Vector3());
        assertEquals((float) Math.sin(Math.toRadians(40)), turned.x, 0.02f);
        assertEquals(-(float) Math.cos(Math.toRadians(40)), turned.z, 0.02f);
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
        assertEquals(53f, sim.shield, 0.01f);
        assertEquals(100f, sim.hull, 0.01f);
        boolean sawHit = sim.events().stream().anyMatch(e -> e.type == OrbitEvent.Type.PLAYER_HIT);
        assertTrue(sawHit);
        sim.damage(60f);
        assertEquals(0f, sim.shield, 1e-4f);
        assertEquals(93f, sim.hull, 1e-3f);
        sim.damage(500f);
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
