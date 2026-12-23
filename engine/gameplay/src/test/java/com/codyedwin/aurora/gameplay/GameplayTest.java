package com.codyedwin.aurora.gameplay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.core.math.Rng;
import com.codyedwin.aurora.gameplay.combat.HitResult;
import com.codyedwin.aurora.gameplay.combat.Weapon;
import com.codyedwin.aurora.gameplay.enemy.Enemy;
import com.codyedwin.aurora.gameplay.enemy.EnemySystem;
import com.codyedwin.aurora.gameplay.enemy.EnemyType;
import com.codyedwin.aurora.gameplay.input.CompositeInputSource;
import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.GdxInputSource;
import com.codyedwin.aurora.gameplay.input.InputBindings;
import com.codyedwin.aurora.gameplay.input.InputSource;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.gameplay.input.MouseButtons;
import com.codyedwin.aurora.gameplay.input.MouseDeltaProvider;
import com.codyedwin.aurora.gameplay.input.OrbitTouchInput;
import com.codyedwin.aurora.gameplay.input.TouchInputSource;
import com.codyedwin.aurora.gameplay.input.VirtualInputSource;
import com.codyedwin.aurora.gameplay.player.PlayerController;
import com.codyedwin.aurora.gameplay.rpg.Inventory;
import com.codyedwin.aurora.gameplay.rpg.ItemType;
import com.codyedwin.aurora.gameplay.rpg.PlayerStats;
import com.codyedwin.aurora.gameplay.rpg.QuestLog;
import com.codyedwin.aurora.gameplay.rpg.SaveCodec;
import com.codyedwin.aurora.gameplay.rpg.SaveData;
import com.codyedwin.aurora.gameplay.sim.SimEvent;
import com.codyedwin.aurora.gameplay.sim.SurfaceSimulation;
import com.codyedwin.aurora.physics.CollisionWorld;
import com.codyedwin.aurora.physics.Obb;
import com.codyedwin.aurora.world.TerrainField;
import com.codyedwin.aurora.world.WorldLayout;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GameplayTest {
    // ------------------------------------------------------------------ input

    @Test
    void bindingsExposeKbmDefaults() {
        InputBindings b = new InputBindings();
        assertEquals(Input.Keys.W, b.key(GameAction.MOVE_FORWARD));
        assertEquals(Input.Keys.SPACE, b.key(GameAction.JUMP));
        assertEquals(Input.Keys.E, b.key(GameAction.INTERACT));
        assertEquals(Input.Keys.Q, b.key(GameAction.SCANNER));
        assertEquals(Input.Keys.R, b.key(GameAction.RELOAD));
        assertEquals(Input.Buttons.LEFT, b.mouseButton(GameAction.FIRE));
        assertEquals(Input.Buttons.RIGHT, b.mouseButton(GameAction.ADS));
        assertTrue(b.describe(GameAction.FIRE).contains("Mouse Left"));
        b.bind(GameAction.INTERACT, Input.Keys.F);
        assertEquals(Input.Keys.F, b.key(GameAction.INTERACT));
    }

    @Test
    void touchStickLookAndButtonsProduceAnalogIntent() {
        TouchInputSource touch = new TouchInputSource();
        touch.layout(1280f, 720f, 1f);
        InputState state = new InputState();
        // Left side stick: drag right by the full radius and up by half.
        assertTrue(touch.touchDown(1, 100f, 600f));
        float r = touch.stick().radius;
        touch.touchDragged(1, 100f + r, 600f - r * 0.5f);
        // Right side look drag: dragging up (screen Y decreases) must look up (positive delta) and
        // dragging right must turn right — the same convention as mouse look.
        assertTrue(touch.touchDown(2, 700f, 300f));
        touch.touchDragged(2, 800f, 290f);
        state.endFrame();
        touch.poll(state, 0.016f);
        assertTrue(state.moveX > 0.85f && state.moveY > 0.4f);
        assertEquals(1f, (float) Math.sqrt(state.moveX * state.moveX + state.moveY * state.moveY), 1e-3f);
        assertTrue(state.lookDeltaX > 0.1f);
        assertTrue(state.lookDeltaY > 0.01f, "drag up looks up");
        assertTrue(state.usingTouch);
        // Dragging the same finger down looks down (negative pitch delta), not up.
        state.endFrame();
        touch.touchDragged(2, 800f, 310f);
        touch.poll(state, 0.016f);
        assertTrue(state.lookDeltaY < -0.01f, "drag down looks down");
        assertEquals(0f, state.lookDeltaX, 1e-5f, "pure vertical drag only pitches");
        // Overlay visibility: poll is inert while hidden (releases nothing into a fresh frame) and
        // resumes reporting the still-held stick as soon as it is shown.
        touch.setVisible(false);
        state.reset();
        state.endFrame();
        touch.poll(state, 0.016f);
        assertEquals(0f, state.moveX, 1e-5f);
        assertFalse(state.isHeld(GameAction.FIRE));
        assertFalse(state.usingTouch);
        touch.setVisible(true);
        assertTrue(touch.isVisible(), "overlay can start visible on Android");
        state.endFrame();
        touch.poll(state, 0.016f);
        assertTrue(state.moveX > 0.8f, "already-held stick keeps steering once visible");
        assertTrue(state.usingTouch);
        // Fire button press.
        TouchInputSource.Button fire = null;
        for (TouchInputSource.Button b : touch.buttons()) {
            if (b.action == GameAction.FIRE) fire = b;
        }
        assertNotNull(fire);
        assertTrue(touch.touchDown(3, fire.cx, fire.cy));
        touch.poll(state, 0.016f);
        assertTrue(state.isHeld(GameAction.FIRE));
        assertTrue(state.wasPressed(GameAction.FIRE));
        state.endFrame();
        touch.touchUp(3);
        touch.touchUp(1);
        touch.touchUp(2);
        touch.poll(state, 0.016f);
        assertTrue(state.wasReleased(GameAction.FIRE));
        assertEquals(0f, state.moveX, 1e-4f);

        // Look sensitivity setting scales touch drag deltas (0.5x .. 2.0x, clamped to 0.25..4).
        TouchInputSource base = new TouchInputSource();
        base.layout(1280f, 720f, 1f);
        InputState bs = new InputState();
        base.touchDown(1, 700f, 300f);
        base.touchDragged(1, 760f, 300f);
        base.poll(bs, 0.016f);
        float normal = bs.lookDeltaX;
        assertTrue(normal > 0f);
        TouchInputSource fast = new TouchInputSource();
        fast.layout(1280f, 720f, 1f);
        fast.setLookSensitivity(2f);
        InputState fs = new InputState();
        fast.touchDown(1, 700f, 300f);
        fast.touchDragged(1, 760f, 300f);
        fast.poll(fs, 0.016f);
        assertEquals(normal * 2f, fs.lookDeltaX, 1e-5f);
        assertEquals(0f, fs.lookDeltaY, 1e-5f, "pure horizontal drag only yaws");
        fast.setLookSensitivity(0.5f);
        assertEquals(0.5f, fast.lookSensitivity(), 1e-5f);
        fast.setLookSensitivity(99f);
        assertEquals(4f, fast.lookSensitivity(), 1e-5f);
        fast.setLookSensitivity(-3f);
        assertEquals(0.25f, fast.lookSensitivity(), 1e-5f);

        // A sub-frame tap (down + up between two polls) still produces a one-frame press edge.
        TouchInputSource tapper = new TouchInputSource();
        tapper.layout(1280f, 720f, 1f);
        InputState tapState = new InputState();
        TouchInputSource.Button tapFire = null;
        for (TouchInputSource.Button b : tapper.buttons()) {
            if (b.action == GameAction.FIRE) tapFire = b;
        }
        assertNotNull(tapFire);
        assertTrue(tapper.touchDown(1, tapFire.cx, tapFire.cy));
        tapper.touchUp(1);
        tapper.poll(tapState, 0.016f);
        assertTrue(tapState.wasPressed(GameAction.FIRE), "sub-frame tap fires once");
        assertTrue(tapState.isHeld(GameAction.FIRE));
        tapState.endFrame();
        tapper.poll(tapState, 0.016f);
        assertFalse(tapState.isHeld(GameAction.FIRE), "latched tap releases on the next poll");
        assertTrue(tapState.wasReleased(GameAction.FIRE));
    }

    @Test
    void compositeMergesHeldButtonsAndPrefersTouchMove() {
        InputState keyboard = new InputState();
        InputState touch = new InputState();
        InputSource a = (s, dt) -> {
            s.press(GameAction.FIRE);
            s.setMove(0f, 1f);
        };
        InputSource b = (s, dt) -> {
            s.press(GameAction.ADS);
            s.setMove(1f, 0f);
            s.usingTouch = true;
        };
        CompositeInputSource comp = new CompositeInputSource(a, b);
        InputState target = new InputState();
        comp.poll(target, 0.016f);
        assertTrue(target.isHeld(GameAction.FIRE));
        assertTrue(target.isHeld(GameAction.ADS));
        assertTrue(target.wasPressed(GameAction.FIRE));
        assertEquals(1f, target.moveX, 1e-4f);
        assertEquals(0f, target.moveY, 1e-4f);
        assertTrue(target.usingTouch);
        // Source b stops firing ADS -> release edge; FIRE stays held.
        b = (s, dt) -> s.hold(GameAction.FIRE);
        comp = new CompositeInputSource(a, b);
        target.endFrame();
        comp.poll(target, 0.016f);
        assertTrue(target.wasReleased(GameAction.ADS));
        assertTrue(target.isHeld(GameAction.FIRE));
        assertFalse(target.wasPressed(GameAction.FIRE));
    }

    private static final class FakeHardwareMouse implements MouseDeltaProvider, MouseButtons {
        final boolean[] buttons = new boolean[5];
        float dx, dy;
        boolean lookHidden;

        @Override
        public void consume(float[] out) {
            out[0] = dx;
            out[1] = dy;
            dx = 0f;
            dy = 0f;
        }

        @Override
        public boolean isPressed(int button) {
            return button >= 0 && button < buttons.length && buttons[button];
        }
    }

    @Test
    void gdxInputSourceClearsAxesOnReleaseAndReadsCapturedMouse() {
        Input old = Gdx.input;
        Set<Integer> keys = new HashSet<>();
        boolean[] pointerButtons = {false};
        Input fake = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(), new Class<?>[] {Input.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "isKeyPressed": return keys.contains((Integer) args[0]);
                        case "isButtonPressed": return pointerButtons[0];
                        case "isCursorCatched": return false;
                        case "getDeltaX", "getDeltaY": return 0;
                        default:
                            Class<?> rt = method.getReturnType();
                            if (rt == boolean.class) return false;
                            if (rt == int.class) return 0;
                            if (rt == float.class) return 0f;
                            if (rt == long.class) return 0L;
                            return null;
                    }
                });
        try {
            Gdx.input = fake;
            InputBindings bindings = new InputBindings();
            GdxInputSource src = new GdxInputSource(bindings, 0.1f);
            FakeHardwareMouse mouse = new FakeHardwareMouse();
            src.setMouseDeltaProvider(mouse);
            InputState state = new InputState();

            // Hold W, keep holding, then release: movement axis must clear (regression: stuck walk).
            keys.add(Input.Keys.W);
            src.poll(state, 1f / 60f);
            assertEquals(1f, state.moveY, 1e-4f);
            assertTrue(state.wasPressed(GameAction.MOVE_FORWARD));
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertEquals(1f, state.moveY, 1e-4f);
            keys.remove(Input.Keys.W);
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertEquals(0f, state.moveY, 1e-4f);
            assertEquals(0f, state.moveX, 1e-4f);
            assertTrue(state.wasReleased(GameAction.MOVE_FORWARD));

            // Captured-pointer mouse buttons come from the provider and produce press/release edges.
            mouse.buttons[Input.Buttons.LEFT] = true;
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertTrue(state.isHeld(GameAction.FIRE));
            assertTrue(state.wasPressed(GameAction.FIRE));
            mouse.buttons[Input.Buttons.LEFT] = false;
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertFalse(state.isHeld(GameAction.FIRE));
            assertTrue(state.wasReleased(GameAction.FIRE));

            // Relative look is applied when active and discarded (not banked) while inactive.
            // Screen dy is positive downward; moving the mouse up (dy < 0) must look up (lookDeltaY > 0).
            mouse.dx = 25f;
            mouse.dy = -10f;
            src.setLookActive(true);
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertTrue(state.lookDeltaX > 0f);
            assertTrue(state.lookDeltaY > 0f, "mouse up must look up (Y axis not inverted)");
            assertTrue(state.usingMouse);
            src.setLookActive(false);
            mouse.dx = 50f;
            mouse.dy = 50f;
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertEquals(0f, state.lookDeltaX, 1e-6f);
            src.setLookActive(true);
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertEquals(0f, state.lookDeltaX, 1e-6f, "stale look delta must not bank across pause");
            // While disabled the source writes nothing (menus own input); re-enabling resumes polling.
            keys.add(Input.Keys.W);
            src.setEnabled(false);
            state.endFrame();
            state.setMove(0f, 0f);
            src.poll(state, 1f / 60f);
            assertEquals(0f, state.moveY, 1e-4f);
            src.setEnabled(true);
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertEquals(1f, state.moveY, 1e-4f);

            // Look sensitivity scales relative mouse look too.
            src.setLookSensitivity(2f);
            mouse.dx = 20f;
            mouse.dy = -10f;
            state.endFrame();
            src.poll(state, 1f / 60f);
            float fastDx = state.lookDeltaX;
            assertTrue(fastDx > 0f);
            src.setLookSensitivity(1f);
            mouse.dx = 20f;
            mouse.dy = -10f;
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertEquals(fastDx * 0.5f, state.lookDeltaX, 1e-5f);

            // Android backend fix: LibGDX reports touch pointers as Input.isButtonPressed(LEFT).
            // With touchPointersReportMouseButtons enabled only the hardware-mouse provider may fire.
            pointerButtons[0] = true;
            mouse.buttons[Input.Buttons.LEFT] = false;
            src.setTouchPointersReportMouseButtons(true);
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertFalse(state.isHeld(GameAction.FIRE), "touch pointers must never count as mouse FIRE");
            mouse.buttons[Input.Buttons.LEFT] = true;
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertTrue(state.isHeld(GameAction.FIRE), "real hardware-mouse button still fires");
            mouse.buttons[Input.Buttons.LEFT] = false;
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertTrue(state.wasReleased(GameAction.FIRE));
            // Desktop-like mode still reads Input.isButtonPressed directly.
            src.setTouchPointersReportMouseButtons(false);
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertTrue(state.isHeld(GameAction.FIRE));
            pointerButtons[0] = false;
            src.setTouchPointersReportMouseButtons(true);
            state.endFrame();
            src.poll(state, 1f / 60f);
            assertTrue(state.wasReleased(GameAction.FIRE));

            // Interior/orbit touch steering sensitivity is applied through the orbit touch source.
            OrbitTouchInput orbitTouch = new OrbitTouchInput();
            orbitTouch.layout(1280f, 720f, 1f);
            orbitTouch.setVisible(true);
            OrbitTouchInput.Button fireButton = orbitTouch.button(OrbitTouchInput.Control.FIRE);
            orbitTouch.touchDown(1, fireButton.cx, fireButton.cy);
            InputState fastOrbit = new InputState();
            orbitTouch.setSteerSensitivity(2f);
            orbitTouch.poll(fastOrbit, 0.016f);
            assertTrue(fastOrbit.isHeld(GameAction.FIRE));
        } finally {
            Gdx.input = old;
        }
    }

    // ------------------------------------------------------------------ player controller

    private static void stepController(PlayerController c, InputState in, CollisionWorld world, float seconds) {
        int steps = Math.round(seconds * 60f);
        for (int i = 0; i < steps; i++) {
            c.update(1f / 60f, in, world, true, 1f, true);
            in.endFrame();
        }
    }

    @Test
    void playerWalksSprintsJumpsAndCrouches() {
        CollisionWorld world = new CollisionWorld((x, z) -> 0f);
        PlayerController c = new PlayerController();
        c.teleport(0f, 0f, 0f, 0f, 0f);
        InputState in = new InputState();
        in.setMove(0f, 1f);
        stepController(c, in, world, 1f);
        assertEquals(-PlayerController.WALK_SPEED, c.position.z, 0.4f);
        assertEquals(0f, c.position.x, 0.05f);
        assertTrue(c.onGround);
        // Sprint.
        c.teleport(0f, 0f, 0f, 0f, 0f);
        in.press(GameAction.SPRINT);
        stepController(c, in, world, 1f);
        assertTrue(c.sprinting);
        assertEquals(-PlayerController.SPRINT_SPEED, c.position.z, 0.7f);
        // Jump: leaves the ground, peaks and lands again.
        c.teleport(0f, 0f, 0f, 0f, 0f);
        in.release(GameAction.SPRINT);
        in.setMove(0f, 0f);
        in.press(GameAction.JUMP);
        c.update(1f / 60f, in, world, true, 1f, true);
        in.endFrame();
        assertTrue(c.jumpedThisFrame);
        assertFalse(c.onGround);
        float peak = 0f;
        for (int i = 0; i < 120; i++) {
            c.update(1f / 60f, in, world, true, 1f, true);
            in.endFrame();
            peak = Math.max(peak, c.position.y);
        }
        assertTrue(peak > 1.0f && peak < 1.6f, "jump peak " + peak);
        assertTrue(c.onGround);
        assertEquals(0f, c.position.y, 1e-3f);
        // Crouch lowers the eye.
        float standEye = c.eyeHeight();
        in.press(GameAction.CROUCH);
        stepController(c, in, world, 0.4f);
        assertTrue(c.crouching);
        assertTrue(c.eyeHeight() < standEye - 0.4f);
        in.release(GameAction.CROUCH);
        stepController(c, in, world, 0.4f);
        assertFalse(c.crouching);
        // Look changes yaw/pitch.
        InputState look = new InputState();
        look.addLook((float) Math.toRadians(20f), (float) Math.toRadians(5f));
        c.update(1f / 60f, look, world, true, 1f, true);
        assertEquals(20f, c.yawDeg, 0.5f);
        assertEquals(5f, c.pitchDeg, 0.5f);
    }

    @Test
    void playerStopsAtWallAndStepsOntoLowLedge() {
        CollisionWorld world = new CollisionWorld((x, z) -> 0f);
        world.addBox(new Obb(0f, 2f, -4f, 4f, 4f, 1f, 0f)); // wall from z=-4.5..-3.5
        PlayerController c = new PlayerController();
        c.teleport(0f, 0f, 0f, 0f, 0f);
        InputState in = new InputState();
        in.setMove(0f, 1f);
        stepController(c, in, world, 1.5f);
        // Capsule radius 0.42 stops at z = -3.5 + 0.42 = -3.08.
        assertEquals(-3.5f + PlayerController.RADIUS, c.position.z, 0.08f);
        // Low ledge (top at 0.45) is walkable via step-up.
        CollisionWorld ledge = new CollisionWorld((x, z) -> 0f);
        ledge.addBox(new Obb(0f, 0.225f, -4f, 4f, 0.45f, 3f, 0f));
        c.teleport(0f, 0f, 0f, 0f, 0f);
        stepController(c, in, ledge, 0.8f);
        assertTrue(c.position.z < -3.5f, "should have climbed onto the ledge, z=" + c.position.z);
        assertEquals(0.45f, c.position.y, 0.02f);
        // Dash moves faster than sprint for its duration.
        c.teleport(0f, 0f, 0f, 0f, 0f);
        InputState dash = new InputState();
        assertTrue(c.startDash(dash));
        float before = c.position.z;
        for (int i = 0; i < 10; i++) {
            c.update(1f / 60f, dash, world, true, 1f, true);
            dash.endFrame();
        }
        assertTrue(before - c.position.z > 1.6f, "dash distance " + (before - c.position.z));
    }

    // ------------------------------------------------------------------ weapon

    @Test
    void weaponFiresBloomsReloadsAndAltFires() {
        Weapon w = new Weapon();
        InputState in = new InputState();
        in.press(GameAction.FIRE);
        assertTrue(w.canFire());
        float s1 = w.consumePrimaryShot();
        assertEquals(23, w.ammoInMagazine);
        assertTrue(w.bloom > 0f);
        assertFalse(w.canFire()); // fire interval not elapsed yet
        for (int i = 0; i < 2; i++) w.update(0.05f, in, true);
        float s2 = w.consumePrimaryShot();
        assertTrue(s2 > s1, "bloom should widen spread");
        // Alt-fire costs four rounds and triggers a cooldown.
        in.endFrame();
        in.press(GameAction.ALT_FIRE);
        assertTrue(w.wantAlt(in, true, false));
        w.consumeAltShot();
        assertEquals(18, w.ammoInMagazine);
        assertFalse(w.wantAlt(in, true, false));
        // Reload refills from the reserve.
        in.endFrame();
        assertTrue(w.startReload());
        assertFalse(w.canFire());
        for (int i = 0; i < 40; i++) w.update(0.05f, in, true);
        assertFalse(w.reloading);
        assertEquals(Weapon.MAGAZINE_SIZE, w.ammoInMagazine);
        assertEquals(96 - (Weapon.MAGAZINE_SIZE - 18), w.reserveAmmo);
        // ADS narrows the crosshair.
        float hip = w.crosshairSpreadDegrees();
        in.press(GameAction.ADS);
        for (int i = 0; i < 20; i++) w.update(0.05f, in, true);
        assertTrue(w.adsBlend > 0.9f);
        assertTrue(w.crosshairSpreadDegrees() < hip);
    }

    // ------------------------------------------------------------------ enemy AI

    @Test
    void sentinelAlertsChasesAttacksAndDies() {
        CollisionWorld world = new CollisionWorld((x, z) -> 0f);
        EnemySystem sys = new EnemySystem(new Rng(7));
        Enemy sentinel = sys.spawn(EnemyType.SENTINEL, 0f, 0f, -9f, 180f);
        Vector3 feet = new Vector3(0f, 0f, 0f);
        Vector3 eye = new Vector3(0f, 1.68f, 0f);
        int[] attacks = {0};
        EnemySystem.AttackListener listener = (enemy, dmg, ranged, origin) -> attacks[0]++;
        boolean sawAlert = false;
        for (int i = 0; i < 360; i++) {
            sys.update(1f / 60f, feet, eye, true, world, listener, null);
            sawAlert |= sentinel.state == Enemy.State.ALERT;
            if (attacks[0] > 0) break;
        }
        assertTrue(sawAlert, "sentinel should pass through ALERT");
        assertTrue(attacks[0] > 0, "sentinel should land a slam when the player stands still");
        assertTrue(sentinel.horizontalDistanceTo(0f, 0f) <= EnemyType.SENTINEL.maxAttackRange + 0.1f);
        // Hit query finds the capsule; head height marks a crit.
        HitResult hit = new HitResult();
        int idx = sys.raycast(new Vector3(0f, 1.0f, 4f), new Vector3(0f, 0f, -1f), 20f, hit);
        assertEquals(0, idx);
        assertFalse(hit.crit);
        HitResult headHit = new HitResult();
        int headIdx = sys.raycast(new Vector3(0f, 2.35f, 4f), new Vector3(0f, 0f, -1f), 20f, headHit);
        assertEquals(0, headIdx);
        assertTrue(headHit.crit);
        // Kill it.
        boolean died = false;
        for (int i = 0; i < 6 && !died; i++) died = sys.damage(sentinel, 26f, false);
        assertTrue(died);
        assertTrue(sentinel.isDead());
        assertEquals(Enemy.State.DEAD, sentinel.state);
        assertEquals("death", sentinel.animation);
        assertEquals(-1, sys.raycast(new Vector3(0f, 1.0f, 4f), new Vector3(0f, 0f, -1f), 20f, hit));
    }

    @Test
    void wispHoversStrafesAndFiresBolts() {
        CollisionWorld world = new CollisionWorld((x, z) -> 0f);
        EnemySystem sys = new EnemySystem(new Rng(11));
        Enemy wisp = sys.spawn(EnemyType.WISP, 0f, EnemyType.WISP.hoverHeight, -10f, 180f);
        Vector3 feet = new Vector3(0f, 0f, 0f);
        Vector3 eye = new Vector3(0f, 1.68f, 0f);
        int[] ranged = {0};
        boolean moved = false;
        float startX = wisp.position.x;
        for (int i = 0; i < 240; i++) {
            sys.update(1f / 60f, feet, eye, true, world, (e, dmg, isRanged, origin) -> {
                if (isRanged) ranged[0]++;
            }, null);
            moved |= Math.abs(wisp.position.x - startX) > 0.5f;
            assertTrue(wisp.position.y > 1.0f);
        }
        assertTrue(moved, "wisp should strafe around the player");
        assertTrue(ranged[0] >= 1, "wisp should fire bolts");
        assertFalse(wisp.isDead());
        HitResult hit = new HitResult();
        int idx = sys.raycast(new Vector3(wisp.position.x, wisp.position.y, wisp.position.z + 6f), new Vector3(0f, 0f, -1f), 40f, hit);
        assertEquals(0, idx);
        assertTrue(sys.damage(wisp, 48f, false));
    }

    // ------------------------------------------------------------------ RPG rules

    @Test
    void statsShieldEnergyAndLevelUps() {
        PlayerStats s = new PlayerStats();
        float lost = s.damage(80f);
        assertEquals(20f, lost, 1e-4f);
        assertEquals(0f, s.shield, 1e-4f);
        assertEquals(80f, s.health, 1e-4f);
        // Shield does not regenerate during the delay, then recharges.
        for (int i = 0; i < 120; i++) s.update(1f / 60f);
        assertEquals(0f, s.shield, 0.5f);
        for (int i = 0; i < 300; i++) s.update(1f / 60f);
        assertTrue(s.shield > 30f);
        assertTrue(s.spendEnergy(PlayerController.DASH_ENERGY_COST));
        float e = s.energy;
        for (int i = 0; i < 120; i++) s.update(1f / 60f);
        assertTrue(s.energy > e);
        // Level up refills and raises caps.
        int gained = s.addXp(PlayerStats.xpForLevel(1) + 10);
        assertEquals(1, gained);
        assertEquals(2, s.level);
        assertEquals(1, s.skillPoints);
        assertEquals(s.maxHealth, s.health, 1e-4f);
        assertEquals(s.maxShield, s.shield, 1e-4f);
        assertTrue(s.maxHealth > PlayerStats.BASE_HEALTH);
        assertTrue(s.isDead() == false);
        s.damage(9999f);
        assertTrue(s.isDead());
    }

    @Test
    void questChainUnlocksSequentially() {
        QuestLog log = new QuestLog();
        assertEquals("signal_lost", log.activeQuest().id);
        assertTrue(log.notify("ore", 2).isEmpty(), "inactive quest events are ignored");
        var u = log.notify("relay", 1);
        assertEquals(2, u.size());
        assertTrue(u.get(0).questCompleted);
        assertEquals("survey", log.activeQuest().id);
        log.notify("beacon_dawn", 1);
        log.notify("beacon_cobalt", 1);
        log.notify("beacon_wreck", 1);
        assertEquals("survey", log.activeQuest().id);
        var doneSurvey = log.notify("beacon_monolith", 1);
        assertTrue(doneSurvey.get(0).questCompleted);
        assertEquals("ore_run", log.activeQuest().id);
        log.notify("ore", 2);
        assertEquals("ore_run", log.activeQuest().id);
        log.notify("ore", 1);
        assertEquals("attune", log.activeQuest().id);
        log.notify("shrine", 1);
        assertEquals("clear_basin", log.activeQuest().id);
        for (int i = 0; i < 5; i++) log.notify("sentinel", 1);
        assertFalse(log.allCompleted());
        log.notify("sentinel", 1);
        assertTrue(log.allCompleted());
        assertNull(log.activeQuest());
        // Save/restore round trip.
        QuestLog log2 = new QuestLog();
        log2.notify("relay", 1);
        log2.notify("beacon_dawn", 1);
        QuestLog restored = new QuestLog();
        restored.restore(log2.activeIndex(), snapshotProgress(log2));
        assertEquals("survey", restored.activeQuest().id);
        assertEquals(1, restored.activeQuest().objectives.get(0).progress);
    }

    private static int[][] snapshotProgress(QuestLog log) {
        int[][] out = new int[log.quests().size()][];
        for (int i = 0; i < out.length; i++) {
            var objs = log.quests().get(i).objectives;
            out[i] = new int[objs.size()];
            for (int j = 0; j < objs.size(); j++) out[i][j] = objs.get(j).progress;
        }
        return out;
    }

    @Test
    void inventoryAddsAndRemovesStacks() {
        Inventory inv = new Inventory();
        assertEquals(3, inv.add(ItemType.COBALT, 3));
        assertEquals(3, inv.count(ItemType.COBALT));
        assertEquals(3, inv.remove(ItemType.COBALT, 10));
        assertEquals(0, inv.count(ItemType.COBALT));
        assertEquals(0, inv.distinctItems());
        inv.set(ItemType.CELL, 4);
        assertEquals(4, inv.count(ItemType.CELL));
    }

    // ------------------------------------------------------------------ simulation integration

    private static SurfaceSimulation newSim() {
        TerrainField terrain = new TerrainField(1867);
        CollisionWorld collision = new CollisionWorld(terrain::height);
        WorldLayout layout = new WorldLayout(terrain);
        layout.buildColliders(collision);
        return new SurfaceSimulation(collision, layout, new Rng(42));
    }

    private static void aimAt(SurfaceSimulation sim, float tx, float ty, float tz) {
        Vector3 eye = new Vector3();
        sim.player.eye(eye);
        float dx = tx - eye.x, dy = ty - eye.y, dz = tz - eye.z;
        float yaw = (float) Math.toDegrees(Math.atan2(dx, -dz));
        float pitch = (float) Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        sim.player.yawDeg = yaw;
        sim.player.pitchDeg = pitch;
        sim.player.recoilPitch = 0f;
        sim.player.recoilYaw = 0f;
    }

    @Test
    void simulationCombatKillsSentinelDropsLootAndGrantsXp() {
        SurfaceSimulation sim = newSim();
        Enemy target = sim.enemies.enemies().get(0);
        target.type.getClass(); // sanity
        // Place a Sentinel 7 m in front of the player on the outpost plateau.
        Vector3 eye = new Vector3();
        sim.player.eye(eye);
        float groundY = sim.terrain.height(sim.player.position.x, sim.player.position.z - 7f);
        target.position.set(sim.player.position.x, groundY, sim.player.position.z - 7f);
        target.attackCooldown = 99f;
        int xpBefore = sim.stats.xp;
        boolean killed = false;
        boolean hitEvent = false;
        InputState in = new InputState();
        for (int i = 0; i < 900 && !killed; i++) {
            // Track the enemy's aim point with the mouse-look inputs (simulating a human aiming).
            Vector3 aim = new Vector3();
            target.aimPoint(aim);
            aimAt(sim, aim.x, aim.y, aim.z);
            if (target.hp < target.maxHp) {
                // compensate recoil recently added so the test stays on target
                sim.player.pitchDeg += 0.5f;
            }
            in.press(GameAction.FIRE);
            sim.update(1f / 60f, in);
            in.endFrame();
            for (SimEvent e : sim.events()) {
                hitEvent |= e.type == SimEvent.Type.HIT_ENEMY;
                killed |= e.type == SimEvent.Type.ENEMY_DIED;
            }
            if (sim.stats.health < sim.stats.maxHealth * 0.5f) {
                sim.stats.health = sim.stats.maxHealth; // keep the test focused on offence
            }
        }
        assertTrue(hitEvent, "expected HIT_ENEMY events");
        assertTrue(killed, "sentinel should die within 15 simulated seconds of sustained fire");
        assertTrue(target.isDead());
        assertTrue(sim.stats.xp > xpBefore || sim.stats.level > 1, "kill should award XP");
        // Advance a little so dropped pickups get magnetised and collected.
        for (int i = 0; i < 240; i++) {
            sim.update(1f / 60f, in);
            in.endFrame();
        }
        int loot = sim.inventory.count(ItemType.COBALT) + sim.inventory.count(ItemType.CELL) + sim.inventory.count(ItemType.PLATING);
        boolean collected = false;
        // Loot may have been collected during the kill loop already; re-check counts via inventory OR remaining pickups.
        for (int i = 0; i < 400 && loot == 0; i++) {
            // Move the player onto the drop location.
            sim.player.teleport(target.position.x, target.position.y, target.position.z, 0f, 0f);
            sim.update(1f / 60f, in);
            in.endFrame();
            loot = sim.inventory.count(ItemType.COBALT) + sim.inventory.count(ItemType.CELL) + sim.inventory.count(ItemType.PLATING);
            collected = loot > 0 || !sim.pickups.isEmpty();
        }
        assertTrue(collected || loot > 0, "loot should be spawned/collected");
    }

    @Test
    void simulationMiningDepletesOreAndAdvancesQuest() {
        SurfaceSimulation sim = newSim();
        // Complete Signal Lost first so the Survey quest (beacons) is active; ore quest comes after:
        // here we mine during Signal Lost, which must still deplete the node and grant cobalt.
        WorldLayout.Interactable ore = null;
        for (WorldLayout.Interactable it : sim.layout.interactables) {
            if (it.id.equals("ore_outpost")) {
                ore = it;
            }
        }
        assertNotNull(ore);
        float ground = sim.terrain.height(ore.x, ore.z + 3.2f);
        sim.player.teleport(ore.x, ground, ore.z + 3.2f, 0f, 0f);
        aimAt(sim, ore.x, ore.y + 0.4f, ore.z);
        InputState in = new InputState();
        in.press(GameAction.FIRE);
        boolean depleted = false;
        boolean tick = false;
        for (int i = 0; i < 260 && !depleted; i++) {
            aimAt(sim, ore.x, ore.y + 0.4f, ore.z);
            sim.update(1f / 60f, in);
            in.endFrame();
            for (SimEvent e : sim.events()) {
                tick |= e.type == SimEvent.Type.MINE_TICK;
                depleted |= e.type == SimEvent.Type.ORE_DEPLETED;
            }
        }
        assertTrue(tick, "mining should emit MINE_TICK while the cutter runs");
        assertTrue(depleted, "ore node should deplete after ~2.8 s of cutting");
        assertTrue(sim.inventory.count(ItemType.COBALT) >= 2);
        assertTrue(sim.interactions.isUsed(ore.id));
        assertEquals(0, sim.weapon.ammoInMagazine - Weapon.MAGAZINE_SIZE, "mining must not consume rifle ammo");
    }

    @Test
    void simulationInteractRelayCompletesQuestAndSaveRoundTrips() {
        SurfaceSimulation sim = newSim();
        WorldLayout.Interactable relay = null;
        for (WorldLayout.Interactable it : sim.layout.interactables) {
            if (it.id.equals("relay")) {
                relay = it;
            }
        }
        assertNotNull(relay);
        float ground = sim.terrain.height(relay.x, relay.z + 2.4f);
        sim.player.teleport(relay.x, ground, relay.z + 2.4f, 0f, 0f);
        aimAt(sim, relay.x, relay.y + 0.6f, relay.z);
        InputState in = new InputState();
        sim.update(1f / 60f, in);
        in.endFrame();
        assertTrue(sim.promptVisible, "relay prompt should be visible when looking at the terminal");
        assertEquals("terminal", sim.promptKind);
        in.press(GameAction.INTERACT);
        sim.update(1f / 60f, in);
        in.endFrame();
        boolean interactEvent = false;
        for (SimEvent e : sim.events()) {
            interactEvent |= e.type == SimEvent.Type.INTERACT;
        }
        assertTrue(interactEvent);
        assertTrue(sim.interactions.isUsed("relay"));
        assertEquals("survey", sim.quests.activeQuest().id);
        assertTrue(sim.stats.xp > 0 || sim.stats.level > 1);
        // Save -> JSON -> restore into a fresh simulation.
        sim.inventory.add(ItemType.CRYSTAL_CORE, 3);
        sim.weapon.ammoInMagazine = 11;
        String json = SaveCodec.toJson(sim.captureSave());
        SaveData decoded = SaveCodec.fromJson(json);
        SurfaceSimulation restored = newSim();
        restored.applySave(decoded);
        assertEquals(sim.stats.level, restored.stats.level);
        assertEquals(sim.stats.xp, restored.stats.xp);
        assertEquals("survey", restored.quests.activeQuest().id);
        assertTrue(restored.interactions.isUsed("relay"));
        assertEquals(3, restored.inventory.count(ItemType.CRYSTAL_CORE));
        assertEquals(11, restored.weapon.ammoInMagazine);
        assertEquals(sim.player.position.x, restored.player.position.x, 1e-3f);
        assertEquals(sim.player.position.z, restored.player.position.z, 1e-3f);
        assertEquals(SurfaceSimulation.Mode.PLAYING, restored.mode);
    }

    @Test
    void simulationPlayerDeathAndReset() {
        SurfaceSimulation sim = newSim();
        assertTrue(sim.stats.damage(500f) > 0f);
        InputState in = new InputState();
        sim.update(1f / 60f, in);
        in.endFrame();
        assertEquals(SurfaceSimulation.Mode.DEAD, sim.mode);
        boolean died = false;
        for (SimEvent e : sim.events()) {
            died |= e.type == SimEvent.Type.PLAYER_DIED;
        }
        assertTrue(died);
        // Reset restores a fresh playable session.
        sim.reset();
        assertEquals(SurfaceSimulation.Mode.PLAYING, sim.mode);
        assertEquals(PlayerStats.BASE_HEALTH, sim.stats.health, 1e-3f);
        verifyBotDriver(sim);
    }

    private void verifyBotDriver(SurfaceSimulation sim) {
        VirtualInputSource v = new VirtualInputSource();
        Enemy target = sim.nearestLivingEnemy(400f);
        assertNotNull(target);
        // driveBot should steer the camera toward the nearest enemy once arrived.
        float px = sim.player.position.x, pz = sim.player.position.z;
        for (int i = 0; i < 30; i++) {
            sim.driveBot(v.state(), px, pz + 3f, 1f, target.id, false);
            v.poll(new InputState(), 1f / 60f);
            sim.update(1f / 60f, v.state());
            v.state().endFrame();
        }
        assertTrue(sim.player.position.z > pz + 0.5f || sim.player.yawDeg != sim.layout.spawnYawDeg);
    }
}
