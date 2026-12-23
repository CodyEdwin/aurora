package com.codyedwin.aurora.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.sandbox.Traffic;
import org.junit.jupiter.api.Test;

/** v1.1 CommsScreen geometry / hit-test coverage at 1280x720, 1604x720 and 1920x1080. */
class CommsScreenTest {
    private static boolean inside(float[] r, float x, float y, float w, float h) {
        return r[0] >= x - 0.01f && r[1] >= y - 0.01f && r[0] + r[2] <= x + w + 0.01f && r[1] + r[3] <= y + h + 0.01f;
    }

    private static boolean overlaps(float[] a, float[] b) {
        return a[0] < b[0] + b[2] - 0.01f && a[0] + a[2] > b[0] + 0.01f
                && a[1] < b[1] + b[3] - 0.01f && a[1] + a[3] > b[1] + 0.01f;
    }

    private static CommsScreen.State state(boolean raiderSelected) {
        CommsScreen.State st = new CommsScreen.State();
        st.online = true;
        Traffic.Kind[] kinds = {Traffic.Kind.TRADER, Traffic.Kind.PATROL, Traffic.Kind.MINER,
                Traffic.Kind.SMUGGLER, Traffic.Kind.RAIDER};
        for (int i = 0; i < kinds.length; i++) {
            CommsScreen.Row r = new CommsScreen.Row();
            r.contactId = i + 1;
            r.kind = kinds[i];
            r.name = "Contact " + (i + 1);
            r.role = kinds[i].label.toUpperCase(java.util.Locale.ROOT);
            r.callSign = "CS-" + (100 + i);
            r.dist = 200f + i * 50f;
            st.rows.add(r);
        }
        st.selected = raiderSelected ? 4 : 0;
        st.title = st.rows.get(st.selected).name;
        st.role = st.rows.get(st.selected).role;
        st.faction = "FACTION";
        st.detail = "Hail copy";
        st.offer = "OFFER";
        st.actionLabel = raiderSelected ? "PAY TOLL  [ENTER]" : "TRADE  [ENTER]";
        st.altLabel = raiderSelected ? "DEFY CORSAIRS  [2]" : "";
        return st;
    }

    @Test
    void panelRowsAndButtonsAreHitTestableAtThreeResolutions() {
        float[][] resolutions = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        for (float[] res : resolutions) {
            float w = res[0], h = res[1], s = res[2];
            String tag = (int) w + "x" + (int) h;
            CommsScreen.State st = state(true);
            float[] p = CommsScreen.panelRect(w, h, s);
            assertTrue(inside(p, 0f, 0f, w, h), tag + " panel inside screen");
            assertTrue(p[2] >= 560f * s - 0.1f && p[3] >= 380f * s - 0.1f, tag + " panel minimum size");
            float[] close = CommsScreen.closeButtonRect(w, h, s);
            assertTrue(inside(close, p[0], p[1], p[2], p[3]), tag + " close inside panel");
            assertEquals(CommsScreen.HIT_CLOSE,
                    CommsScreen.hitTest(close[0] + close[2] * 0.5f, close[1] + close[3] * 0.5f, w, h, s, st), tag + " close hit");
            float[] prev = null;
            for (int i = 0; i < st.rows.size(); i++) {
                float[] r = CommsScreen.contactRowRect(i, w, h, s);
                assertTrue(inside(r, p[0], p[1], p[2], p[3]), tag + " row " + i + " inside panel");
                assertTrue(r[3] >= 38f * s, tag + " row " + i + " comfortably tappable");
                if (prev != null) {
                    assertFalse(overlaps(prev, r), tag + " rows never overlap");
                }
                assertFalse(overlaps(r, close), tag + " row clear of close");
                prev = r;
                assertEquals(CommsScreen.HIT_ROW_BASE + i,
                        CommsScreen.hitTest(r[0] + 20f * s, r[1] + r[3] * 0.5f, w, h, s, st), tag + " row " + i + " hit");
            }
            float[] d = CommsScreen.detailRect(w, h, s);
            assertTrue(inside(d, p[0], p[1], p[2], p[3]), tag + " detail inside panel");
            assertFalse(overlaps(d, prev), tag + " detail clear of contact rows");
            float[] a = CommsScreen.actionButtonRect(st, w, h, s);
            float[] b = CommsScreen.altButtonRect(st, w, h, s);
            assertTrue(inside(a, p[0], p[1], p[2], p[3]), tag + " action inside panel");
            assertTrue(inside(b, p[0], p[1], p[2], p[3]), tag + " alt inside panel");
            assertFalse(overlaps(a, b), tag + " action and alt never overlap");
            assertTrue(a[3] >= 36f * s && b[3] >= 36f * s, tag + " buttons comfortably tappable");
            assertEquals(CommsScreen.HIT_ACTION,
                    CommsScreen.hitTest(a[0] + a[2] * 0.5f, a[1] + a[3] * 0.5f, w, h, s, st), tag + " action hit");
            assertEquals(CommsScreen.HIT_ALT,
                    CommsScreen.hitTest(b[0] + b[2] * 0.5f, b[1] + b[3] * 0.5f, w, h, s, st), tag + " alt hit");
            // Non-raider contacts have one full-width primary action and no alt button.
            CommsScreen.State single = state(false);
            float[] only = CommsScreen.actionButtonRect(single, w, h, s);
            assertEquals(CommsScreen.rightColW(w, h, s), only[2], 0.01f);
            assertEquals(CommsScreen.HIT_ACTION,
                    CommsScreen.hitTest(only[0] + only[2] - 4f * s, only[1] + only[3] * 0.5f, w, h, s, single), tag + " full-width action for non-raiders");
            assertEquals(CommsScreen.HIT_NONE, CommsScreen.hitTest(p[0] + 2f * s, p[1] + p[3] - 2f * s, w, h, s, st), tag + " empty hit");
        }
    }

    @Test
    void commsButtonSitsBelowGuideAndClearOfOtherOrbitButtons() {
        float[][] resolutions = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        for (float[] res : resolutions) {
            float w = res[0], h = res[1], s = res[2];
            float[] c = OrbitHud.commsButtonRect(w, h, s);
            assertTrue(inside(c, 0f, 0f, w, h));
            assertTrue(c[3] >= 30f * s && c[2] >= 100f * s);
            float[][] others = {OrbitHud.viewButtonRect(w, h, s), OrbitHud.interiorButtonRect(w, h, s),
                    OrbitHud.starMapButtonRect(w, h, s), OrbitHud.careerButtonRect(w, h, s), OrbitHud.guideButtonRect(w, h, s)};
            for (float[] o : others) {
                assertFalse(overlaps(c, o), "COMMS button never overlaps the top-right HUD stack");
            }
            assertTrue(OrbitHud.commsButtonAt(c[0] + c[2] * 0.5f, c[1] + c[3] * 0.5f, w, h, s));
            assertTrue(c[1] + c[3] <= h, "COMMS button remains on screen");
        }
    }
}
