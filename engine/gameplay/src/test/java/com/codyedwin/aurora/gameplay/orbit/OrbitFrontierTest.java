package com.codyedwin.aurora.gameplay.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.sandbox.Planet;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipModule;
import com.codyedwin.aurora.sandbox.ShipPower;
import com.codyedwin.aurora.sandbox.Universe;
import org.junit.jupiter.api.Test;

class OrbitFrontierTest {
    @Test
    void vesperDestinationPreservesV07OrbitTimingGeometryAndWing() {
        OrbitSimulation sim = new OrbitSimulation(20261L, ShipBlueprint.starterShip());
        assertEquals("Vesper", sim.planetName);
        assertEquals("Helios", sim.systemName);
        assertTrue(sim.isVesperDestination());
        assertEquals(OrbitSimulation.PLANET_RADIUS, sim.planetRadius, 1e-3f);
        assertEquals(OrbitSimulation.PLANET_CENTER.y, sim.planetCenterY, 1e-3f);
        assertEquals(4, sim.raiders.size());
        assertEquals(34, sim.asteroids.size());
        assertTrue(sim.stationPresent);
        assertTrue(sim.setDestination(Universe.fromSeed(1867L), 0, 0));
        assertTrue(sim.isVesperDestination());
        assertEquals(1f, sim.planetTintR, 1e-6f);
        assertEquals(1f, sim.asteroidTintB, 1e-6f);
        assertEquals(4, sim.raiders.size());
        // Travel cooldown decays in update and grav charge still fills at the GRAV rate.
        sim.jumpCooldown = 1f;
        sim.gravCharge = 0f;
        InputState in = new InputState();
        for (int i = 0; i < 60; i++) {
            sim.update(1f / 60f, in);
            in.endFrame();
        }
        assertEquals(0f, sim.jumpCooldown, 1e-4f);
        assertEquals(0.08f, sim.gravCharge, 1e-3f);
    }

    @Test
    void frontierDestinationParameterizesPlanetTintStationRaidersAndJumpRange() {
        Universe u = Universe.fromSeed(1867L);
        OrbitSimulation sim = new OrbitSimulation(20261L, ShipBlueprint.starterShip());
        // Find a frontier planet with distinct profile (prefer no station to test station flag).
        Planet target = null;
        for (Planet p : u.allPlanets()) {
            if (p.systemId != 0 || p.id != 0) {
                target = p;
                if (!p.hasStation) {
                    break;
                }
            }
        }
        assertTrue(target != null);
        assertTrue(sim.setDestination(u, target.systemId, target.id));
        assertFalse(sim.isVesperDestination());
        assertEquals(target.name, sim.planetName);
        assertEquals(u.system(target.systemId).name, sim.systemName);
        assertEquals(target.systemId, sim.systemId);
        assertEquals(target.id, sim.planetId);
        assertNotEquals(1f, sim.planetTintR, 1e-4f);
        assertNotEquals(1f, sim.skyTintR, 1e-4f);
        assertTrue(sim.planetRadius >= 1500f && sim.planetRadius <= 3900f);
        assertEquals(-(sim.planetRadius + 160f), sim.planetCenterY, 1e-3f);
        assertEquals(target.hasStation, sim.stationPresent);
        assertEquals(Math.min(4, target.raiderCount), sim.raiders.size());
        // Reset restores the destination's raider wing (not the Vesper four).
        sim.reset();
        assertEquals(Math.min(4, target.raiderCount), sim.raiders.size());
        assertEquals(34, sim.asteroids.size(), "shared belt grid stays aligned for host mining");
        // Invalid destination rejected.
        assertFalse(sim.setDestination(null, 0, 0));
        assertFalse(sim.setDestination(u, 99, 0));
        // Jump range helper follows grav drives + GRAV power allocation.
        assertEquals(0f, sim.jumpRangeLy(), 1e-4f);
        ShipBlueprint bp = ShipBlueprint.starterShip();
        bp.place(0, 0, -2, ShipModule.GRAV, null, true);
        bp.place(2, 0, 0, ShipModule.POWER, null, true);
        OrbitSimulation jumper = new OrbitSimulation(20261L, bp);
        assertEquals(12f, jumper.jumpRangeLy(), 1e-3f);
        jumper.setPower(new ShipPower(jumper.power.capacity(), 1, 2, 2, 4));
        assertEquals(13.8f, jumper.jumpRangeLy(), 1e-3f);
        jumper.setPower(new ShipPower(jumper.power.capacity(), 2, 2, 2, 0));
        assertEquals(0f, jumper.jumpRangeLy(), 1e-4f);
    }
}
