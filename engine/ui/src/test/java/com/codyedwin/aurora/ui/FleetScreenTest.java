package com.codyedwin.aurora.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.sandbox.SandboxWorld;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** v1.0 FLEET tab: row geometry, hit-testing and action button at 1280x720, 1604x720 and 1920x1080. */
class FleetScreenTest {
    private static boolean inside(float[] r, float x, float y, float w, float h) {
        return r[0] >= x - 0.01f && r[1] >= y - 0.01f && r[0] + r[2] <= x + w + 0.01f && r[1] + r[3] <= y + h + 0.01f;
    }

    private static boolean overlaps(float[] a, float[] b) {
        return a[0] < b[0] + b[2] - 0.01f && a[0] + a[2] > b[0] + 0.01f
                && a[1] < b[1] + b[3] - 0.01f && a[1] + a[3] > b[1] + 0.01f;
    }

    private static SandboxWorld fleetWorld() {
        SandboxWorld w = new SandboxWorld("Fleet UI", 1867L, true);
        w.hostId = 0;
        w.join(0, "Alex");
        assertTrue(w.applyCommand(0, "shipstarter"));
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.3", 0f, 10f, 120f)));
        float[] rp = w.npcPose(3);
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.3", rp[0] + 20f, rp[1], rp[2])));
        assertTrue(w.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + 3, 500f));
        assertTrue(w.applyCommand(0, "commandeer:3"));
        return w;
    }

    @Test
    void fleetTabRowsActionsAndEmptyStateAreConsistentAtThreeResolutions() {
        SandboxWorld w = fleetWorld();
        List<SandboxWorld.Ship> fleet = CareerScreen.fleetRows(w, 0);
        assertEquals(2, fleet.size());
        assertEquals(CareerScreen.TAB_FLEET, 5);
        assertEquals(6, CareerScreen.TAB_COUNT);
        assertEquals("FLEET", CareerScreen.TAB_LABELS[CareerScreen.TAB_FLEET]);
        assertEquals(2, CareerScreen.rowCount(w, 0, CareerScreen.TAB_FLEET));
        assertTrue(CareerScreen.title(w, 0, CareerScreen.TAB_FLEET).contains("FLEET"));
        int activeCount = 0;
        float[][] resolution = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        for (float[] res : resolution) {
            float ww = res[0], hh = res[1], s = res[2];
            String tag = (int) ww + "x" + (int) hh;
            // All six tabs stay inside the panel and remain non-overlapping and clickable.
            float[] panel = CareerScreen.panelRect(ww, hh, s);
            float[] prevTab = null;
            for (int i = 0; i < CareerScreen.TAB_COUNT; i++) {
                float[] tr = CareerScreen.tabRect(i, ww, hh, s);
                assertTrue(inside(tr, panel[0], panel[1], panel[2], panel[3]), tag + " tab " + i);
                if (prevTab != null) {
                    assertFalse(overlaps(prevTab, tr), tag + " tabs overlap");
                }
                prevTab = tr;
                assertEquals(i, CareerScreen.tabAt(tr[0] + tr[2] * 0.5f, tr[1] + tr[3] * 0.5f, ww, hh, s), tag + " tab " + i + " hit");
            }
            float[] body = CareerScreen.bodyRect(ww, hh, s);
            float[] prevRow = null;
            activeCount = 0;
            for (int i = 0; i < fleet.size(); i++) {
                SandboxWorld.Ship sh = fleet.get(i);
                assertFalse(CareerScreen.moduleSummary(sh).isBlank());
                if (CareerScreen.isActiveShip(w, 0, sh)) {
                    activeCount++;
                }
                float[] r = CareerScreen.rowRect(CareerScreen.TAB_FLEET, i, ww, hh, s);
                assertTrue(inside(r, body[0], body[1], body[2], body[3]), tag + " fleet row " + i + " inside body");
                assertTrue(r[0] + r[2] <= CareerScreen.rightColX(ww, hh, s) + 0.01f, tag + " fleet row in left column");
                assertTrue(r[3] >= 30f * s, tag + " fleet row tall enough");
                if (prevRow != null) {
                    assertFalse(overlaps(prevRow, r), tag + " fleet rows overlap");
                }
                prevRow = r;
                assertEquals(CareerScreen.HIT_ROW_BASE + i,
                        CareerScreen.hitTest(r[0] + r[2] * 0.5f, r[1] + r[3] * 0.5f, ww, hh, s, w, 0, CareerScreen.TAB_FLEET),
                        tag + " fleet row hit " + i);
            }
            assertEquals(1, activeCount, tag + " exactly one active hull");
            // Single SWITCH button in the right column, below the detail rows, never overlapping the list.
            int[][] counts = CareerScreen.actionCounts(w, 0, CareerScreen.TAB_FLEET);
            assertEquals(1, counts[0][0]);
            float[] action = CareerScreen.actionRect(0, 0, counts[0][0], ww, hh, s);
            assertTrue(inside(action, body[0], body[1], body[2], body[3]), tag + " switch action inside body");
            assertTrue(action[0] >= CareerScreen.rightColX(ww, hh, s) - 0.01f, tag + " switch action in right column");
            assertFalse(overlaps(action, prevRow), tag + " switch action clear of fleet rows");
            assertTrue(action[3] >= 30f * s, tag + " switch action tall enough");
            assertEquals(CareerScreen.HIT_ACTION_BASE,
                    CareerScreen.hitTest(action[0] + action[2] * 0.5f, action[1] + action[3] * 0.5f, ww, hh, s, w, 0,
                            CareerScreen.TAB_FLEET), tag + " switch action hit");
        }
        // Empty fleet: no rows, no crash, title still meaningful.
        SandboxWorld empty = new SandboxWorld("Empty Fleet", 1867L, false);
        empty.join(0, "Alex");
        assertEquals(0, CareerScreen.fleetRows(empty, 0).size());
        assertEquals(0, CareerScreen.rowCount(empty, 0, CareerScreen.TAB_FLEET));
        assertEquals(0, CareerScreen.clampSelection(empty, 0, CareerScreen.TAB_FLEET, 7));
        assertFalse(CareerScreen.title(empty, 0, CareerScreen.TAB_FLEET).isBlank());
        assertFalse(CareerScreen.isActiveShip(empty, 0, null));
        assertEquals("", CareerScreen.moduleSummary(null));
    }
}
