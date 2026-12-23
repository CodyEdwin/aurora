package com.codyedwin.aurora.gameplay.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.sandbox.ShipPower;
import org.junit.jupiter.api.Test;

class OrbitPowerInteriorTest {
    private static void freezeRaiders(OrbitSimulation sim) {
        for (OrbitSimulation.Raider rd : sim.raiders) {
            rd.state = 2;
            rd.respawnTimer = 999f;
        }
    }

    private static void step(OrbitSimulation sim, InputState in, float seconds) {
        int n = Math.max(1, Math.round(seconds * 60f));
        for (int i = 0; i < n; i++) {
            sim.update(1f / 60f, in);
            in.endFrame();
        }
    }

    @Test
    void defaultPowerLeavesBalanceIdenticalAndAllocationsScaleSystems() {
        OrbitSimulation base = new OrbitSimulation(77);
        assertEquals(base.baseMaxSpeed, base.maxSpeed, 1e-4f);
        assertEquals(base.baseBoostMult, base.boostMult, 1e-4f);
        assertEquals(base.baseMaxShield, base.maxShield, 1e-4f);
        assertEquals(base.baseShieldRegen, base.shieldRegen, 1e-4f);
        assertEquals(base.baseShotDamage, base.shotDamage, 1e-4f);
        assertEquals(base.baseFireCooldownTime, base.fireCooldownTime, 1e-4f);
        assertTrue(base.weaponsOnline());

        OrbitSimulation boosted = new OrbitSimulation(77);
        boosted.setPower(new ShipPower(16, 4, 4, 4, 4));
        boosted.reset();
        assertTrue(boosted.maxSpeed > base.maxSpeed, "ENG 4 raises top speed");
        assertTrue(boosted.boostMult > base.boostMult, "ENG 4 raises boost");
        assertTrue(boosted.shotDamage > base.shotDamage, "WPN 4 raises damage");
        assertTrue(boosted.fireCooldownTime < base.fireCooldownTime, "WPN 4 shortens cooldown");
        assertTrue(boosted.maxShield > base.maxShield, "SHD 4 raises effective shield capacity");
        assertTrue(boosted.shieldRegen > base.shieldRegen, "SHD 4 raises regen");
        assertEquals(boosted.maxShield, boosted.shield, 1e-3f, "reset/re-apply tops shield to capacity");
        float eng4Speed = boosted.maxSpeed;
        assertTrue(boosted.adjustPower(ShipPower.Channel.ENG, -1));
        assertTrue(boosted.maxSpeed < eng4Speed, "lowering ENG lowers top speed");

        OrbitSimulation low = new OrbitSimulation(77);
        low.setPower(new ShipPower(16, 0, 0, 0, 0));
        assertTrue(low.maxSpeed < base.maxSpeed);
        assertTrue(low.boostMult < base.boostMult);
        assertFalse(low.weaponsOnline());
        assertEquals(0f, low.maxShield, 1e-4f);
        // 0 WPN pips: holding fire fires nothing.
        InputState fire = new InputState();
        fire.press(GameAction.FIRE);
        fire.hold(GameAction.FIRE);
        step(low, fire, 0.5f);
        assertEquals(0, low.shotsFired);
        assertTrue(low.events().stream().noneMatch(e -> e.type == OrbitEvent.Type.SHOT));
        // 0 SHD pips: damage bypasses the offline shield and hits hull directly.
        float hull = low.hull;
        low.damage(10f);
        assertEquals(hull - 10f, low.hull, 1e-3f);
        // 0 GRAV pips never charge the grav drive.
        OrbitSimulation noGrav = new OrbitSimulation(77);
        freezeRaiders(noGrav);
        noGrav.setPower(new ShipPower(16, 4, 4, 4, 0));
        step(noGrav, new InputState(), 1f);
        assertEquals(0f, noGrav.gravCharge, 1e-5f);
    }

    @Test
    void gravDriveChargeRespondsToGravPipsAndBecomesReady() {
        OrbitSimulation slow = new OrbitSimulation(91);
        freezeRaiders(slow);
        step(slow, new InputState(), 2f);
        float slowCharge = slow.gravCharge;
        assertTrue(slowCharge > 0f && slowCharge < 1f);
        assertEquals(0.08f * 2f, slowCharge, 0.01f, "default GRAV 2 charges at 0.08/s");
        assertFalse(slow.gravReady());
        OrbitSimulation fast = new OrbitSimulation(91);
        freezeRaiders(fast);
        fast.setPower(new ShipPower(16, 4, 4, 4, 4));
        step(fast, new InputState(), 2f);
        assertTrue(fast.gravCharge > slowCharge * 1.5f, "GRAV 4 charges much faster");
        step(fast, new InputState(), 6f);
        assertTrue(fast.gravReady());
        assertEquals(1f, fast.gravCharge, 1e-4f);
        fast.reset();
        assertEquals(0f, fast.gravCharge, 1e-4f);
        assertFalse(fast.gravReady());
    }

    @Test
    void interiorModeCoastsHandsOffAndResumesAtTheHelm() {
        OrbitSimulation sim = new OrbitSimulation(55);
        freezeRaiders(sim);
        InputState in = new InputState();
        in.press(GameAction.MOVE_FORWARD);
        in.hold(GameAction.MOVE_FORWARD);
        step(sim, in, 1.5f);
        in.release(GameAction.MOVE_FORWARD);
        float throttle = sim.throttle;
        float speed = sim.speed;
        float yaw = sim.yawDeg;
        sim.position.set(0f, 0f, OrbitSimulation.DOCK_POS.z);
        sim.interior = true;
        InputState walk = new InputState();
        walk.lookDeltaX = 0.08f;
        walk.press(GameAction.FIRE);
        walk.hold(GameAction.FIRE);
        walk.press(GameAction.SPRINT);
        walk.hold(GameAction.SPRINT);
        walk.press(GameAction.INTERACT);
        float z0 = sim.position.z;
        step(sim, walk, 0.5f);
        assertEquals(yaw, sim.yawDeg, 1e-4f, "steering ignored while walking");
        assertEquals(throttle, sim.throttle, 1e-4f, "throttle ignored while walking");
        assertEquals(0, sim.shotsFired, "cannot fire from the cabin");
        assertFalse(sim.boosting, "boost cancelled while walking");
        assertFalse(sim.dockRequested, "interacting inside the cabin never docks the ship");
        assertTrue(Math.abs(sim.position.z - z0) > 10f, "ship keeps coasting in orbit");
        assertEquals(speed, sim.speed, 0.5f, "coasting keeps speed");
        // Sit back down: controls work again.
        sim.interior = false;
        InputState resume = new InputState();
        resume.lookDeltaX = 0.05f;
        resume.press(GameAction.FIRE);
        resume.hold(GameAction.FIRE);
        sim.update(1f / 60f, resume);
        assertTrue(sim.yawDeg > yaw + 0.5f, "steering resumes at the helm");
        assertTrue(sim.shotsFired >= 1 || sim.fireCooldown > 0f);
        sim.reset();
        assertFalse(sim.interior);
    }
}
