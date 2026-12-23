package com.codyedwin.aurora.gameplay.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.gameplay.orbit.OrbitSimulation;
import org.junit.jupiter.api.Test;

class OrbitTouchInputTest {

    private static OrbitTouchInput at(float w, float h) {
        OrbitTouchInput t = new OrbitTouchInput();
        t.layout(w, h, h / 720f);
        return t;
    }

    @Test
    void layoutFitsViewportAndButtonsNeverOverlapAtPhoneScales() {
        float[][] viewports = {{1280f, 720f}, {1604f, 720f}, {2400f, 1080f}, {866f, 389f}};
        for (float[] vp : viewports) {
            OrbitTouchInput t = at(vp[0], vp[1]);
            OrbitTouchInput.Stick st = t.stick();
            assertTrue(st.radius > 0f);
            assertTrue(st.homeX - st.radius >= 0f && st.homeX + st.radius <= vp[0], "stick inside viewport");
            assertTrue(st.homeY - st.radius >= 0f && st.homeY + st.radius <= vp[1], "stick inside viewport");
            assertTrue(st.homeX < vp[0] * OrbitTouchInput.STICK_ZONE, "stick sits in the left steer zone");
            for (OrbitTouchInput.Button b : t.buttons()) {
                assertTrue(b.radius > 0f);
                assertTrue(b.cx - b.radius >= 0f && b.cx + b.radius <= vp[0], b.label + " outside horizontally at " + vp[0] + "x" + vp[1]);
                assertTrue(b.cy - b.radius >= 0f && b.cy + b.radius <= vp[1], b.label + " outside vertically at " + vp[0] + "x" + vp[1]);
                assertTrue(b.cx > vp[0] * 0.5f, b.label + " lives on the right half");
                assertTrue(b.cy > 90f * t.uiScale(), b.label + " must not cover the top HUD");
            }
            for (int i = 0; i < t.buttons().size(); i++) {
                for (int j = i + 1; j < t.buttons().size(); j++) {
                    OrbitTouchInput.Button a = t.buttons().get(i), b = t.buttons().get(j);
                    float dx = a.cx - b.cx, dy = a.cy - b.cy;
                    float dist = (float) Math.sqrt(dx * dx + dy * dy);
                    assertTrue(dist >= a.radius + b.radius, a.label + " overlaps " + b.label + " at " + vp[0] + "x" + vp[1]);
                }
            }
            // Every logical control is present exactly once and mapped to the expected GameAction.
            assertEquals(OrbitTouchInput.Control.values().length, t.buttons().size());
            assertEquals(GameAction.FIRE, t.button(OrbitTouchInput.Control.FIRE).control.action);
            assertEquals(GameAction.SPRINT, t.button(OrbitTouchInput.Control.BOOST).control.action);
            assertEquals(GameAction.INTERACT, t.button(OrbitTouchInput.Control.DOCK).control.action);
            assertEquals(GameAction.MOVE_FORWARD, t.button(OrbitTouchInput.Control.THR_UP).control.action);
            assertEquals(GameAction.MOVE_BACK, t.button(OrbitTouchInput.Control.THR_DOWN).control.action);
            assertEquals(GameAction.MOVE_LEFT, t.button(OrbitTouchInput.Control.ROLL_L).control.action);
            assertEquals(GameAction.MOVE_RIGHT, t.button(OrbitTouchInput.Control.ROLL_R).control.action);
        }
    }

    @Test
    void stickProducesAnalogSteeringLookDeltasAndTurnsTheShip() {
        OrbitTouchInput t = at(1280f, 720f);
        assertFalse(t.isVisible());
        // Grab the floating stick on the left half; it centres on the finger.
        assertTrue(t.touchDown(0, 180f, 560f));
        assertTrue(t.isVisible());
        assertTrue(t.isTouched(0));
        assertTrue(t.stick().active);
        assertEquals(180f, t.stick().homeX, 1e-3f);
        assertEquals(560f, t.stick().homeY, 1e-3f);
        // Drag fully right => positive yaw look delta, no pitch.
        assertTrue(t.touchDragged(0, 180f + t.stick().radius, 560f));
        assertEquals(1f, t.stick().axisX, 1e-3f);
        assertEquals(0f, t.stick().axisY, 1e-3f);
        InputState state = new InputState();
        t.poll(state, 0.05f);
        assertEquals(OrbitTouchInput.STEER_YAW_RAD_PER_SEC * 0.05f, state.lookDeltaX, 1e-5f);
        assertEquals(0f, state.lookDeltaY, 1e-5f);
        assertTrue(state.usingTouch);
        OrbitSimulation sim = new OrbitSimulation(4242);
        float yaw0 = sim.yawDeg;
        sim.update(0.05f, state);
        assertEquals(yaw0 + (float) Math.toDegrees(OrbitTouchInput.STEER_YAW_RAD_PER_SEC * 0.05f) * (sim.turnRate / 102f), sim.yawDeg, 1e-3f);
        // Drag fully up => positive pitch look delta (nose up), no yaw on the stick.
        state = new InputState();
        t.touchDragged(0, 180f, 560f - t.stick().radius);
        t.poll(state, 0.05f);
        assertEquals(0f, state.lookDeltaX, 1e-5f);
        assertEquals(OrbitTouchInput.STEER_PITCH_RAD_PER_SEC * 0.05f, state.lookDeltaY, 1e-5f);
        float pitch0 = sim.pitchDeg;
        sim.update(0.05f, state);
        assertTrue(sim.pitchDeg > pitch0, "stick up pitches the nose up");
        // Diagonal drags are clamped to the unit circle.
        t.touchDragged(0, 180f + 900f, 560f - 900f);
        float len = (float) Math.sqrt(t.stick().axisX * t.stick().axisX + t.stick().axisY * t.stick().axisY);
        assertEquals(1f, len, 1e-3f);
        // Releasing recentres the stick and stops steering.
        t.touchUp(0);
        assertFalse(t.stick().active);
        assertEquals(0f, t.stick().axisX, 1e-5f);
        assertEquals(0f, t.stick().axisY, 1e-5f);
        state = new InputState();
        t.poll(state, 0.05f);
        assertEquals(0f, state.lookDeltaX, 1e-6f);
        assertEquals(0f, state.lookDeltaY, 1e-6f);
    }

    @Test
    void buttonsDriveThrottleRollFireBoostAndDockWithMultiTouch() {
        OrbitTouchInput t = at(1280f, 720f);
        // Right-side empty space is not captured (no accidental steering).
        assertFalse(t.touchDown(0, 900f, 300f));
        assertFalse(t.isTouched(0));

        // Hold THR+ with finger 3 while finger 1 already holds the stick: multi-touch works.
        assertTrue(t.touchDown(1, 200f, 560f));
        OrbitTouchInput.Button thrUp = t.button(OrbitTouchInput.Control.THR_UP);
        assertTrue(t.touchDown(3, thrUp.cx, thrUp.cy));
        assertTrue(thrUp.down);
        assertTrue(t.isTouched(1) && t.isTouched(3));
        OrbitSimulation sim = new OrbitSimulation(7);
        InputState state = new InputState();
        float thr0 = sim.throttle;
        for (int i = 0; i < 20; i++) {
            state.endFrame();
            t.poll(state, 1f / 60f);
            sim.update(1f / 60f, state);
        }
        assertTrue(sim.throttle > thr0 + 0.15f, "THR+ raises throttle: " + sim.throttle);
        assertEquals(0, sim.shotsFired, "no shots without FIRE");
        // THR- lowers throttle.
        t.touchUp(3);
        assertFalse(thrUp.down);
        OrbitTouchInput.Button thrDown = t.button(OrbitTouchInput.Control.THR_DOWN);
        assertTrue(t.touchDown(4, thrDown.cx, thrDown.cy));
        float thr1 = sim.throttle;
        for (int i = 0; i < 20; i++) {
            state.endFrame();
            t.poll(state, 1f / 60f);
            sim.update(1f / 60f, state);
        }
        assertTrue(sim.throttle < thr1 - 0.15f, "THR- lowers throttle: " + sim.throttle);
        t.touchUp(4);
        // ROLL R rolls the ship while held.
        OrbitTouchInput.Button rollR = t.button(OrbitTouchInput.Control.ROLL_R);
        assertTrue(t.touchDown(5, rollR.cx, rollR.cy));
        float roll0 = sim.rollDeg;
        for (int i = 0; i < 12; i++) {
            state.endFrame();
            t.poll(state, 1f / 60f);
            sim.update(1f / 60f, state);
        }
        assertTrue(sim.rollDeg > roll0 + 3f, "ROLL R rolls right: " + sim.rollDeg);
        t.touchUp(5);
        // FIRE fires the pulse cannons while held.
        OrbitTouchInput.Button fire = t.button(OrbitTouchInput.Control.FIRE);
        assertTrue(t.touchDown(6, fire.cx, fire.cy));
        int before = sim.shotsFired;
        for (int i = 0; i < 30; i++) {
            state.endFrame();
            t.poll(state, 1f / 60f);
            sim.update(1f / 60f, state);
        }
        assertTrue(sim.shotsFired > before, "FIRE shoots while held");
        t.touchUp(6);
        state.endFrame();
        t.poll(state, 1f / 60f);
        assertTrue(state.wasReleased(GameAction.FIRE));
        // BOOST sets boosting (SPRINT held) and drains boost energy.
        sim.boostEnergy = 100f;
        OrbitTouchInput.Button boost = t.button(OrbitTouchInput.Control.BOOST);
        assertTrue(t.touchDown(7, boost.cx, boost.cy));
        state.endFrame();
        t.poll(state, 1f / 60f);
        assertTrue(state.isHeld(GameAction.SPRINT));
        sim.update(1f / 60f, state);
        assertTrue(sim.boosting);
        t.touchUp(7);
        // DOCK is an edge-triggered INTERACT press while held.
        OrbitTouchInput.Button dock = t.button(OrbitTouchInput.Control.DOCK);
        assertTrue(t.touchDown(8, dock.cx, dock.cy));
        state.endFrame();
        t.poll(state, 1f / 60f);
        assertTrue(state.wasPressed(GameAction.INTERACT));
        state.endFrame();
        t.poll(state, 1f / 60f);
        assertTrue(state.isHeld(GameAction.INTERACT));
        assertFalse(state.wasPressed(GameAction.INTERACT), "dock tap fires its edge once");
        t.touchUp(8);
        state.endFrame();
        t.poll(state, 1f / 60f);
        assertTrue(state.wasReleased(GameAction.INTERACT));
        // The original stick pointer is still captured and steering until released.
        assertTrue(t.isTouched(1));
        t.touchDragged(1, 200f + t.stick().radius, 560f);
        state.endFrame();
        t.poll(state, 1f / 60f);
        assertTrue(state.lookDeltaX > 0f);
        t.touchUp(1);
        assertFalse(t.isTouched(1));
    }

    @Test
    void interiorWalkModeTurnsTheStickIntoAMovementPad() {
        OrbitTouchInput t = at(1280f, 720f);
        t.setWalkMode(true);
        assertTrue(t.isWalkMode());
        assertTrue(t.touchDown(0, 180f, 560f));
        assertTrue(t.touchDragged(0, 180f + t.stick().radius * 0.5f, 560f - t.stick().radius));
        InputState state = new InputState();
        t.poll(state, 0.05f);
        assertEquals(0f, state.lookDeltaX, 1e-6f, "stick no longer steers the ship in walk mode");
        // Diagonal deflection is normalised onto the unit circle by the stick.
        assertEquals(0.4472136f, state.moveX, 1e-3f);
        assertEquals(0.8944272f, state.moveY, 1e-3f);
        assertTrue(state.usingTouch);
        // Releasing the stick zeroes the walk axes; returning to flight restores look steering.
        t.touchUp(0);
        state = new InputState();
        t.poll(state, 0.05f);
        assertEquals(0f, state.moveX, 1e-6f);
        assertEquals(0f, state.moveY, 1e-6f);
        t.setWalkMode(false);
        assertTrue(t.touchDown(1, 200f, 560f));
        assertTrue(t.touchDragged(1, 200f + t.stick().radius, 560f));
        state = new InputState();
        t.poll(state, 0.05f);
        assertTrue(state.lookDeltaX > 0f);
        assertEquals(0f, state.moveX, 1e-6f);
    }

    @Test
    void cancelAllHiddenSourceAndReGrabBehaveCleanly() {
        OrbitTouchInput t = at(1280f, 720f);
        OrbitTouchInput.Button fire = t.button(OrbitTouchInput.Control.FIRE);
        t.touchDown(0, 160f, 560f);
        t.touchDragged(0, 160f + 80f, 560f - 80f);
        t.touchDown(1, fire.cx, fire.cy);
        t.cancelAll();
        assertFalse(t.stick().active);
        assertFalse(fire.down);
        assertFalse(t.isTouched(0) || t.isTouched(1));
        InputState state = new InputState();
        state.press(GameAction.FIRE);
        t.poll(state, 0.05f);
        // cancelAll only clears the source; polling releases actions that were previously held.
        assertTrue(state.wasReleased(GameAction.FIRE));
        assertFalse(state.isHeld(GameAction.FIRE));
        assertEquals(0f, state.lookDeltaX, 1e-6f);
        // Hidden source is inert even when polled with an active pointer.
        t.setVisible(false);
        assertTrue(t.touchDown(2, 160f, 560f));
        state = new InputState();
        t.poll(state, 0.05f);
        assertFalse(state.isHeld(GameAction.FIRE));
        assertEquals(0f, state.lookDeltaX, 1e-6f);
        // Duplicate pointer-down keeps the existing capture; grabbing the stick elsewhere re-centres.
        t.cancelAll();
        t.setVisible(true);
        assertTrue(t.touchDown(5, 220f, 500f));
        assertEquals(220f, t.stick().homeX, 1e-3f);
        assertTrue(t.touchDown(5, 900f, 200f), "already-captured pointer stays captured");
        assertFalse(t.button(OrbitTouchInput.Control.FIRE).down);
        t.touchUp(5);
        assertTrue(t.touchDown(9, 300f, 600f));
        assertEquals(300f, t.stick().homeX, 1e-3f);
        assertEquals(600f, t.stick().homeY, 1e-3f);
        assertFalse(t.isTouched(5), "released pointer is not captured");
        t.touchUp(9);
        // Two fingers on the same button: lifting one keeps it held until the second lifts.
        OrbitTouchInput.Button dock = t.button(OrbitTouchInput.Control.DOCK);
        assertTrue(t.touchDown(10, dock.cx, dock.cy));
        assertTrue(t.touchDown(11, dock.cx, dock.cy));
        t.touchUp(10);
        assertTrue(dock.down);
        t.touchUp(11);
        assertFalse(dock.down);
    }
}
