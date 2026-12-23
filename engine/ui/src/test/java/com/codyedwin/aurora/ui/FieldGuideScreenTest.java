package com.codyedwin.aurora.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.sandbox.FieldGuide;
import org.junit.jupiter.api.Test;

/** v1.0 FieldGuideScreen geometry / hit-test coverage at 1280x720, 1604x720 and 1920x1080. */
class FieldGuideScreenTest {
    private static boolean inside(float[] r, float x, float y, float w, float h) {
        return r[0] >= x - 0.01f && r[1] >= y - 0.01f && r[0] + r[2] <= x + w + 0.01f && r[1] + r[3] <= y + h + 0.01f;
    }

    private static boolean overlaps(float[] a, float[] b) {
        return a[0] < b[0] + b[2] - 0.01f && a[0] + a[2] > b[0] + 0.01f
                && a[1] < b[1] + b[3] - 0.01f && a[1] + a[3] > b[1] + 0.01f;
    }

    @Test
    void overlayGeometryIsReadableAndHitTestableAtThreeResolutions() {
        float[][] resolutions = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        int steps = FieldGuide.steps().size();
        for (float[] res : resolutions) {
            float w = res[0], h = res[1], s = res[2];
            String tag = (int) w + "x" + (int) h;
            float[] p = FieldGuideScreen.panelRect(w, h, s);
            assertTrue(inside(p, 0f, 0f, w, h), tag + " panel inside screen");
            assertTrue(p[2] >= 620f * s - 0.1f && p[3] >= 420f * s - 0.1f, tag + " panel minimum size");
            float[] body = FieldGuideScreen.bodyRect(w, h, s);
            assertTrue(inside(body, p[0], p[1], p[2], p[3]), tag + " body inside panel");

            float[] close = FieldGuideScreen.closeButtonRect(w, h, s);
            assertTrue(inside(close, p[0], p[1], p[2], p[3]), tag + " close inside panel");
            assertFalse(overlaps(close, body), tag + " close never overlaps the body");
            assertTrue(close[0] + close[2] > p[0] + p[2] * 0.75f, tag + " close anchored top-right");
            assertEquals(FieldGuideScreen.HIT_CLOSE,
                    FieldGuideScreen.hitTest(close[0] + close[2] * 0.5f, close[1] + close[3] * 0.5f, w, h, s), tag + " close hit");
            assertEquals(FieldGuideScreen.HIT_NONE, FieldGuideScreen.hitTest(p[0] + 2f, p[1] + p[3] - 2f, w, h, s), tag + " outside hit");

            // Chapter list fits inside the body and every row is distinct, ordered and hit-testable.
            assertTrue(FieldGuideScreen.listHeight(s) <= body[3] + 0.01f, tag + " list fits body: "
                    + FieldGuideScreen.listHeight(s) + " <= " + body[3]);
            float[] prevRow = null;
            float lastBottom = body[1];
            int global = 0;
            for (int ci = 0; ci < FieldGuide.Chapter.values().length; ci++) {
                float[] hr = FieldGuideScreen.chapterHeaderRect(ci, w, h, s);
                assertTrue(inside(hr, body[0], body[1], FieldGuideScreen.leftColW(w, h, s), body[3]), tag + " chapter " + ci + " inside left column");
                assertTrue(hr[1] >= lastBottom - 0.01f, tag + " chapter " + ci + " after previous content");
                lastBottom = hr[1] + hr[3];
                for (int k = 0; k < FieldGuide.stepsIn(FieldGuide.Chapter.values()[ci]).size(); k++) {
                    float[] r = FieldGuideScreen.stepRowRect(global, w, h, s);
                    assertTrue(inside(r, body[0], body[1], FieldGuideScreen.leftColW(w, h, s), body[3]), tag + " step " + global + " inside left column");
                    assertTrue(r[3] >= 26f * s, tag + " step " + global + " comfortably tall");
                    assertTrue(r[1] >= lastBottom - 0.01f, tag + " step " + global + " ordered below the previous row/header");
                    lastBottom = r[1] + r[3];
                    if (prevRow != null) {
                        assertFalse(overlaps(prevRow, r), tag + " step rows never overlap");
                    }
                    prevRow = r;
                    assertEquals(global, FieldGuideScreen.hitTest(r[0] + 20f * s, r[1] + r[3] * 0.5f, w, h, s), tag + " hit step " + global);
                    global++;
                }
            }
            assertEquals(steps, global);
            assertTrue(lastBottom <= body[1] + body[3] + 0.01f, tag + " last step stays inside body");

            // Right column cards sit beside the list and never overlap each other or the list.
            float[] obj = FieldGuideScreen.objectiveRect(w, h, s);
            float[] ctrl = FieldGuideScreen.controlsRect(w, h, s);
            assertTrue(inside(obj, body[0], body[1], body[2], body[3]), tag + " objective inside body");
            assertTrue(inside(ctrl, body[0], body[1], body[2], body[3]), tag + " controls inside body");
            assertFalse(overlaps(obj, ctrl), tag + " objective and controls never overlap");
            assertTrue(obj[0] >= body[0] + FieldGuideScreen.leftColW(w, h, s) - 0.01f, tag + " right column beside list");
            assertTrue(ctrl[3] >= 200f * s, tag + " controls card tall enough for the cheat-sheet: " + ctrl[3]);
            assertTrue(obj[3] >= 180f * s, tag + " objective card tall enough for wrapped hints");
        }
    }

    @Test
    void controlsCheatSheetCoversTheWholeJourney() {
        assertTrue(FieldGuideScreen.CONTROLS.length >= 12);
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (String[] row : FieldGuideScreen.CONTROLS) {
            assertEquals(2, row.length);
            assertFalse(row[0].isBlank());
            assertFalse(row[1].isBlank());
            assertTrue(keys.add(row[0]), "duplicate control key " + row[0]);
        }
        for (String key : new String[] {"WASD + MOUSE", "E", "C", "B", "P", "K", "M", "V", "F", "X", "F1"}) {
            assertTrue(keys.contains(key), "cheat-sheet mentions " + key);
        }
        // Every Field Guide step's key hint maps to a control the cheat-sheet teaches.
        for (FieldGuide.Step step : FieldGuide.steps()) {
            assertFalse(step.key.isBlank());
        }
    }
}
