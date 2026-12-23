package com.codyedwin.aurora.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.StarSystem;
import com.codyedwin.aurora.sandbox.Universe;
import org.junit.jupiter.api.Test;

class StarMapScreenTest {
    private static StarMapScreen.State state(long seed) {
        StarMapScreen.State st = new StarMapScreen.State();
        st.universe = Universe.fromSeed(seed);
        st.currentSystem = 0;
        st.currentPlanet = 0;
        st.selectedSystem = 0;
        st.selectedPlanet = 1;
        st.hasGrav = true;
        st.gravPips = 2;
        st.jumpRangeLy = 12f;
        st.gravCharge = 1f;
        st.jumpCooldown = 0f;
        return st;
    }

    @Test
    void geometryHitTestingAndOverlayFitPhoneAndDesktopViewports() {
        StarMapScreen.State st = state(1867L);
        for (float[] cfg : new float[][] {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}, {866f, 389f, 389f / 720f}}) {
            float w = cfg[0], h = cfg[1], s = cfg[2];
            float[] p = StarMapScreen.panelRect(w, h, s);
            assertTrue(p[0] >= 0f && p[1] >= 0f);
            assertTrue(p[0] + p[2] <= w + 0.01f && p[1] + p[3] <= h + 0.01f);
            assertTrue(p[2] > 0f && p[3] > 0f);
            // System rows sit inside the left column, never overlapping.
            int n = st.universe.systems().size();
            assertTrue(n >= 3 && n <= 5);
            float prevBottom = -1f;
            for (int i = 0; i < n; i++) {
                float[] r = StarMapScreen.systemRowRect(i, w, h, s);
                assertTrue(r[0] >= p[0] && r[0] + r[2] <= p[0] + p[2]);
                assertTrue(r[1] >= p[1] && r[1] + r[3] <= p[0] + p[3]);
                if (i > 0) {
                    assertTrue(r[1] >= prevBottom - 0.01f, "system rows overlap");
                }
                prevBottom = r[1] + r[3];
                float cx = r[0] + r[2] * 0.5f, cy = r[1] + r[3] * 0.5f;
                assertEquals(StarMapScreen.HIT_SYSTEM_BASE + i, StarMapScreen.hitTest(cx, cy, w, h, s, st));
            }
            // Body rows (planets + belt) map back to HIT_BODY_BASE + index.
            int bodies = StarMapScreen.bodyRowCount(st);
            StarSystem sys = st.universe.system(st.selectedSystem);
            assertEquals(sys.planets().size() + 1, bodies);
            prevBottom = -1f;
            for (int i = 0; i < bodies; i++) {
                float[] r = StarMapScreen.bodyRowRect(i, w, h, s);
                assertTrue(r[0] >= p[0] && r[0] + r[2] <= p[0] + p[2]);
                assertTrue(r[1] >= p[1] && r[1] + r[3] <= p[0] + p[3]);
                if (i > 0) {
                    assertTrue(r[1] >= prevBottom - 0.01f, "body rows overlap");
                }
                prevBottom = r[1] + r[3];
                assertEquals(StarMapScreen.HIT_BODY_BASE + i,
                        StarMapScreen.hitTest(r[0] + r[2] * 0.5f, r[1] + r[3] * 0.5f, w, h, s, st));
            }
            // Close + jump buttons hit-test and stay inside the panel.
            float[] close = StarMapScreen.closeButtonRect(w, h, s);
            float[] jump = StarMapScreen.jumpButtonRect(w, h, s);
            assertTrue(close[0] >= p[0] && close[0] + close[2] <= p[0] + p[2]);
            assertTrue(jump[0] >= p[0] && jump[0] + jump[2] <= p[0] + p[2]);
            assertTrue(jump[1] + jump[3] <= p[1] + p[3]);
            assertEquals(StarMapScreen.HIT_CLOSE, StarMapScreen.hitTest(close[0] + 5f, close[1] + 5f, w, h, s, st));
            assertEquals(StarMapScreen.HIT_JUMP, StarMapScreen.hitTest(jump[0] + jump[2] * 0.5f, jump[1] + jump[3] * 0.5f, w, h, s, st));
            assertEquals(StarMapScreen.HIT_NONE, StarMapScreen.hitTest(p[0] + 3f, p[1] + 3f, w, h, s, st));
            // Changes to selection resize body rows without leaking outside the panel.
            st.selectedSystem = n - 1;
            st.selectedPlanet = 0;
            assertTrue(StarMapScreen.bodyRowCount(st) >= 3);
            assertEquals(StarMapScreen.selectedPlanet(st), st.universe.system(st.selectedSystem).planet(0));
            st.selectedSystem = 0;
        }
        // Star Map button rect is below the interior button and inside all viewports.
        for (float[] cfg : new float[][] {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}}) {
            float w = cfg[0], h = cfg[1], s = cfg[2];
            float[] map = OrbitHud.starMapButtonRect(w, h, s);
            float[] interior = OrbitHud.interiorButtonRect(w, h, s);
            assertTrue(map[1] >= interior[1] + interior[3], "map button sits below interior button");
            assertTrue(map[0] >= 0f && map[0] + map[2] <= w && map[1] + map[3] <= h);
            assertTrue(OrbitHud.starMapButtonAt(map[0] + map[2] * 0.5f, map[1] + map[3] * 0.5f, w, h, s));
            assertFalse(OrbitHud.starMapButtonAt(4f, 4f, w, h, s));
        }
    }

    @Test
    void jumpReasoningCoversDrivePowerRangeCooldownChargeAndBelt() {
        Universe u = Universe.fromSeed(1867L);
        StarMapScreen.State st = state(1867L);
        // Ready intra-system jump to another planet.
        assertNull(StarMapScreen.jumpBlockReason(st));
        assertTrue(StarMapScreen.canJump(st));
        assertEquals(SandboxWorld.JUMP_INTRA_SECONDS, StarMapScreen.travelSeconds(st), 1e-4f);
        // Same planet already here.
        st.selectedPlanet = 0;
        assertTrue(StarMapScreen.jumpBlockReason(st).contains("ALREADY HERE"));
        assertFalse(StarMapScreen.canJump(st));
        // Asteroid belt cannot be jumped to but is selectable for dossier.
        st.selectedPlanet = u.startSystem().planets().size();
        assertTrue(StarMapScreen.isBeltSelected(st));
        assertNull(StarMapScreen.selectedPlanet(st));
        assertTrue(StarMapScreen.jumpBlockReason(st).contains("ASTEROID BELT"));
        // No grav drive.
        st.selectedPlanet = 1;
        st.hasGrav = false;
        assertTrue(StarMapScreen.jumpBlockReason(st).contains("GRAV DRIVE"));
        st.hasGrav = true;
        // Zero GRAV pips.
        st.gravPips = 0;
        assertTrue(StarMapScreen.jumpBlockReason(st).contains("ROUTE GRAV POWER"));
        st.gravPips = 2;
        // Cooldown and charge.
        st.jumpCooldown = 3.2f;
        assertTrue(StarMapScreen.jumpBlockReason(st).contains("COOLDOWN"));
        st.jumpCooldown = 0f;
        st.gravCharge = 0.42f;
        assertTrue(StarMapScreen.jumpBlockReason(st).contains("GRAV CHARGE 42%"));
        st.gravCharge = 1f;
        assertNull(StarMapScreen.jumpBlockReason(st));
        // Inter-system route: within range then out of range.
        assertTrue(u.systems().size() >= 2);
        st.selectedSystem = 1;
        st.selectedPlanet = 0;
        float dist = u.distanceLy(0, 1);
        st.jumpRangeLy = Math.max(12f, dist + 1f);
        assertNull(StarMapScreen.jumpBlockReason(st), "in-range interstellar jump should be ready");
        float interTime = StarMapScreen.travelSeconds(st);
        assertTrue(interTime > SandboxWorld.JUMP_INTRA_SECONDS && interTime >= SandboxWorld.JUMP_INTER_SECONDS);
        assertTrue(Math.abs(interTime - (SandboxWorld.JUMP_INTER_SECONDS + dist * 0.5f)) < 0.05f);
        st.jumpRangeLy = Math.max(0.5f, dist - 1.5f);
        String reason = StarMapScreen.jumpBlockReason(st);
        assertNotNull(reason);
        assertTrue(reason.contains("OUT OF RANGE"), reason);
        assertFalse(StarMapScreen.canJump(st));
        // Offline universe.
        st.universe = null;
        assertTrue(StarMapScreen.jumpBlockReason(st).contains("OFFLINE"));
        assertTrue(StarMapScreen.travelSeconds(st) == 0f);
        // Every catalog body has scan/survey copy shown by the map dossier.
        for (com.codyedwin.aurora.sandbox.Planet p : u.allBodies()) {
            assertFalse(p.scanLine.isBlank());
            assertFalse(p.surveyLine.isBlank());
        }
    }
}
