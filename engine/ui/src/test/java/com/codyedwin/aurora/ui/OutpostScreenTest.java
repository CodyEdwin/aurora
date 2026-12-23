package com.codyedwin.aurora.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.sandbox.Planet;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.StructureType;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** v1.1 OutpostScreen geometry / sync coverage at 1280x720, 1604x720 and 1920x1080. */
class OutpostScreenTest {
    private static boolean inside(float[] r, float x, float y, float w, float h) {
        return r[0] >= x - 0.01f && r[1] >= y - 0.01f && r[0] + r[2] <= x + w + 0.01f && r[1] + r[3] <= y + h + 0.01f;
    }

    private static boolean overlaps(float[] a, float[] b) {
        return a[0] < b[0] + b[2] - 0.01f && a[0] + a[2] > b[0] + 0.01f
                && a[1] < b[1] + b[3] - 0.01f && a[1] + a[3] > b[1] + 0.01f;
    }

    private static SandboxWorld world() {
        SandboxWorld w = new SandboxWorld("Outpost UI", 1867L, true);
        w.hostId = 0;
        w.join(0, "Alex");
        w.chooseBackground(0, com.codyedwin.aurora.sandbox.Background.COLONIST);
        return w;
    }

    private static void place(SandboxWorld w, StructureType type, float tx, float tz) {
        w.players().get(0).addItem(type.item, 1);
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "move:%.2f,6.00,%.2f,0,0", tx, tz + 2.8f)));
        assertTrue(w.applyCommand(0, "place:" + type.item.name()));
    }

    private static SandboxWorld.Structure rig(SandboxWorld w, int index) {
        return w.extractorRigs(0, 0).get(index);
    }

    @Test
    void syncShowsRigsResourcesPowerAndStorageAtThreeResolutions() {
        SandboxWorld w = world();
        Planet planet = w.universe().startPlanet();
        place(w, StructureType.EXTRACTOR, 10f, 10f);
        place(w, StructureType.SOLAR_ARRAY, 20f, 10f);
        place(w, StructureType.EXTRACTOR, 10f, 30f);
        place(w, StructureType.CARGO_LINK, 30f, 10f);
        SandboxWorld.Structure first = rig(w, 0);
        assertTrue(w.applyCommand(0, "rig:" + first.id + "," + planet.resourceProfile().get(1).id()));
        assertTrue(w.stepOutposts(120f));
        OutpostScreen.State st = new OutpostScreen.State();
        OutpostScreen.sync(st, w, 0);
        assertEquals(planet, st.planet);
        assertEquals(2, st.rigs.size());
        assertTrue(st.rigs.get(0).powered);
        assertFalse(st.rigs.get(1).powered);
        assertEquals(planet.resourceProfile().get(1), st.rigs.get(0).resource);
        assertEquals(planet.primaryResource(), st.rigs.get(1).resource);
        assertEquals(1, st.powered);
        assertEquals(2, st.extractors);
        assertEquals(1, st.links);
        assertTrue(st.storageLines.size() >= 1, "produced resources listed in storage");
        assertTrue(st.selectedResource.contains(planet.resourceProfile().get(1).displayName.toUpperCase(Locale.ROOT)));
        assertTrue(st.selectedRate.contains("POWERED"));
        assertFalse(st.summary.isEmpty());

        // Selecting the second rig updates the detail copy.
        st.selected = 1;
        OutpostScreen.sync(st, w, 0);
        assertTrue(st.selectedResource.contains(planet.primaryResource().displayName.toUpperCase(Locale.ROOT)));
        assertTrue(st.selectedRate.contains("UNPOWERED"), "second rig has no solar power yet");

        float[][] resolutions = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        for (float[] res : resolutions) {
            float ww = res[0], hh = res[1], s = res[2];
            String tag = (int) ww + "x" + (int) hh;
            float[] p = OutpostScreen.panelRect(ww, hh, s);
            assertTrue(inside(p, 0f, 0f, ww, hh), tag + " panel inside screen");
            float[] close = OutpostScreen.closeButtonRect(ww, hh, s);
            assertTrue(inside(close, p[0], p[1], p[2], p[3]), tag + " close inside panel");
            assertEquals(OutpostScreen.HIT_CLOSE,
                    OutpostScreen.hitTest(close[0] + close[2] * 0.5f, close[1] + close[3] * 0.5f, ww, hh, s, st), tag + " close hit");
            float[] cycle = OutpostScreen.cycleButtonRect(ww, hh, s);
            assertTrue(inside(cycle, p[0], p[1], p[2], p[3]), tag + " cycle inside panel");
            assertFalse(overlaps(cycle, close), tag + " cycle clear of close");
            assertTrue(cycle[3] >= 36f * s, tag + " cycle comfortably tappable");
            assertEquals(OutpostScreen.HIT_CYCLE,
                    OutpostScreen.hitTest(cycle[0] + cycle[2] * 0.5f, cycle[1] + cycle[3] * 0.5f, ww, hh, s, st), tag + " cycle hit");
            float[] prev = null;
            for (int i = 0; i < st.rigs.size(); i++) {
                float[] r = OutpostScreen.rigRowRect(st, i, ww, hh, s);
                assertTrue(inside(r, p[0], p[1], p[2], p[3]), tag + " rig row " + i + " inside panel");
                assertTrue(r[3] >= 18f * s, tag + " rig row " + i + " readable");
                if (prev != null) {
                    assertFalse(overlaps(prev, r), tag + " rig rows never overlap");
                }
                assertFalse(overlaps(r, close), tag + " rig row clear of close");
                prev = r;
                assertEquals(OutpostScreen.HIT_RIG_BASE + i,
                        OutpostScreen.hitTest(r[0] + 20f * s, r[1] + r[3] * 0.5f, ww, hh, s, st), tag + " rig row " + i + " hit");
            }
            assertEquals(OutpostScreen.HIT_NONE, OutpostScreen.hitTest(p[0] + 2f * s, p[1] + p[3] - 2f * s, ww, hh, s, st), tag + " empty hit");
            // Many rigs compact to fit without leaving the panel.
            OutpostScreen.State many = new OutpostScreen.State();
            many.planet = planet;
            for (int i = 0; i < 12; i++) {
                OutpostScreen.RigRow row = new OutpostScreen.RigRow();
                row.structureId = i + 1;
                row.resource = planet.primaryResource();
                many.rigs.add(row);
            }
            assertTrue(OutpostScreen.rigRowHeight(many, ww, hh, s) >= 22f * s - 0.01f);
            float[] last = OutpostScreen.rigRowRect(many, 11, ww, hh, s);
            assertTrue(last[1] + last[3] <= p[1] + p[3] + 0.01f, tag + " 12 rigs fit the panel");
        }
    }

    @Test
    void touchOutpostShortcutFitsTheSixButtonColumnClearOfVitals() {
        float[][] resolutions = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        for (float[] res : resolutions) {
            float w = res[0], h = res[1], s = res[2];
            float[][] buttons = {SandboxHud.craftTouchRect(w, h, s), SandboxHud.shipTouchRect(w, h, s),
                    SandboxHud.collectTouchRect(w, h, s), SandboxHud.careerTouchRect(w, h, s),
                    SandboxHud.guideTouchRect(w, h, s), SandboxHud.outpostTouchRect(w, h, s)};
            for (int i = 0; i < buttons.length; i++) {
                assertTrue(inside(buttons[i], 0f, 0f, w, h), "touch button " + i + " inside screen");
                assertTrue(buttons[i][3] >= 30f * s, "touch button " + i + " tappable");
                for (int j = i + 1; j < buttons.length; j++) {
                    assertFalse(overlaps(buttons[i], buttons[j]), "touch buttons " + i + "/" + j + " do not overlap");
                }
            }
            float[] outpost = buttons[5];
            assertTrue(outpost[1] >= buttons[4][1] + buttons[4][3], "OUTPOST sits below GUIDE");
            // Touch vitals begin at h - 342*s; the six-button column ends at 368*s.
            assertTrue(outpost[1] + outpost[3] <= h - 350f * s, "shortcut column stays clear of the vitals block");
            // On-foot touch stick sits at (150*s, h-150*s) with radius 96*s: top at h-246*s.
            assertTrue(outpost[1] + outpost[3] <= h - 246f * s, "shortcut column stays clear of the stick");
            assertTrue(outpost[1] >= 132f * s - 0.01f, "column starts below the join-code box");
        }
    }

    @Test
    void emptyOutpostStillReportsClearlyAndHasNoCycleTarget() {
        SandboxWorld w = world();
        OutpostScreen.State st = new OutpostScreen.State();
        OutpostScreen.sync(st, w, 0);
        assertNotNull(st.planet);
        assertTrue(st.rigs.isEmpty());
        assertEquals(0, st.powered);
        assertTrue(st.selectedResource.isEmpty());
        float ww = 1280f, hh = 720f, s = 1f;
        float[] cycle = OutpostScreen.cycleButtonRect(ww, hh, s);
        assertEquals(OutpostScreen.HIT_NONE,
                OutpostScreen.hitTest(cycle[0] + cycle[2] * 0.5f, cycle[1] + cycle[3] * 0.5f, ww, hh, s, st));
        // No planet (unknown player) never crashes.
        OutpostScreen.sync(st, w, 999);
        assertTrue(st.planet == null);
        assertTrue(st.rigs.isEmpty());
    }
}
