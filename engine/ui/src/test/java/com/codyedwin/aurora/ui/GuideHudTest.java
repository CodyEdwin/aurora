package com.codyedwin.aurora.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** v1.0 guide HUD geometry: objective cards and GUIDE touch buttons never collide with existing controls. */
class GuideHudTest {
    private static boolean inside(float[] r, float x, float y, float w, float h) {
        return r[0] >= x - 0.01f && r[1] >= y - 0.01f && r[0] + r[2] <= x + w + 0.01f && r[1] + r[3] <= y + h + 0.01f;
    }

    private static boolean overlaps(float[] a, float[] b) {
        return a[0] < b[0] + b[2] - 0.01f && a[0] + a[2] > b[0] + 0.01f
                && a[1] < b[1] + b[3] - 0.01f && a[1] + a[3] > b[1] + 0.01f;
    }

    @Test
    void sandboxGuideCardAndTouchButtonLeaveExistingHudClear() {
        float[][] resolutions = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        for (float[] res : resolutions) {
            float w = res[0], h = res[1], s = res[2];
            String tag = (int) w + "x" + (int) h;
            float[] card = SandboxHud.guideCardRect(w, h, s);
            assertTrue(inside(card, 0f, 0f, w, h), tag + " guide card inside screen");
            assertTrue(card[3] >= 52f * s, tag + " card comfortably tall");
            // Touch shortcut column: GUIDE sits below CAREER and stays inside the screen.
            float[] craft = SandboxHud.craftTouchRect(w, h, s);
            float[] ship = SandboxHud.shipTouchRect(w, h, s);
            float[] collect = SandboxHud.collectTouchRect(w, h, s);
            float[] career = SandboxHud.careerTouchRect(w, h, s);
            float[] guide = SandboxHud.guideTouchRect(w, h, s);
            float[][] buttons = {craft, ship, collect, career, guide};
            for (int i = 0; i < buttons.length; i++) {
                assertTrue(inside(buttons[i], 0f, 0f, w, h), tag + " touch button " + i + " inside screen");
                assertFalse(overlaps(buttons[i], card), tag + " touch button " + i + " clear of the guide card");
                for (int j = i + 1; j < buttons.length; j++) {
                    assertFalse(overlaps(buttons[i], buttons[j]), tag + " touch buttons " + i + "/" + j + " overlap");
                }
            }
            assertTrue(guide[1] >= career[1] + career[3], tag + " GUIDE below CAREER");
            // Card sits top-centre: clear of the header/join-code column and the crew roster.
            assertTrue(card[0] > 280f * s, tag + " card clear of the top-left header column");
            assertTrue(card[0] + card[2] < w - 250f * s, tag + " card clear of the top-right crew roster");
            assertTrue(SandboxHud.inRect(card[0] + 5f, card[1] + 5f, card), "rect helper agrees");
        }
    }

    @Test
    void orbitGuideButtonAndCardLeaveExistingHudClear() {
        float[][] resolutions = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        for (float[] res : resolutions) {
            float w = res[0], h = res[1], s = res[2];
            String tag = (int) w + "x" + (int) h;
            float[] view = OrbitHud.viewButtonRect(w, h, s);
            float[] interior = OrbitHud.interiorButtonRect(w, h, s);
            float[] map = OrbitHud.starMapButtonRect(w, h, s);
            float[] career = OrbitHud.careerButtonRect(w, h, s);
            float[] guide = OrbitHud.guideButtonRect(w, h, s);
            float[][] buttons = {view, interior, map, career, guide};
            for (int i = 0; i < buttons.length; i++) {
                assertTrue(inside(buttons[i], 0f, 0f, w, h), tag + " orbit button " + i + " inside screen");
                for (int j = i + 1; j < buttons.length; j++) {
                    assertFalse(overlaps(buttons[i], buttons[j]), tag + " orbit buttons " + i + "/" + j + " overlap");
                }
            }
            assertTrue(guide[1] >= career[1] + career[3], tag + " GUIDE below CAREER");
            assertTrue(OrbitHud.guideButtonAt(guide[0] + guide[2] * 0.5f, guide[1] + guide[3] * 0.5f, w, h, s), tag + " guide hit");
            assertFalse(OrbitHud.guideButtonAt(guide[0] - 5f, guide[1] + guide[3] * 0.5f, w, h, s), tag + " guide miss");
            assertFalse(OrbitHud.careerButtonAt(guide[0] + guide[2] * 0.5f, guide[1] + guide[3] * 0.5f, w, h, s), tag + " career misses guide");

            for (boolean cockpit : new boolean[] {false, true}) {
                String mode = cockpit ? "cockpit" : "chase";
                float[] card = OrbitHud.guideCardRect(w, h, s, cockpit);
                assertTrue(inside(card, 0f, 0f, w, h), tag + " " + mode + " guide card inside screen");
                assertTrue(card[3] >= 52f * s, tag + " " + mode + " card tall enough");
                for (float[] b : buttons) {
                    assertFalse(overlaps(card, b), tag + " " + mode + " guide card overlaps an orbit button");
                }
                float[] power = OrbitHud.powerPanelRect(w, h, s, cockpit);
                assertFalse(overlaps(card, power), tag + " " + mode + " guide card clear of the power widget");
                if (!cockpit) {
                    // Chase: clear of the top-centre speed panel (+ heading line) and the top-left ship panel.
                    assertFalse(card[1] < 118f * s - 0.01f, tag + " chase card below the speed panel");
                    assertTrue(card[0] > 340f * s, tag + " chase card clear of the top-left ship panel");
                } else {
                    assertTrue(card[1] >= 190f * s, tag + " cockpit card below the ship tag block");
                }
            }
            assertTrue(OrbitHud.guideCardRect(w, h, s, true)[1] > OrbitHud.guideCardRect(w, h, s, false)[1],
                    tag + " cockpit card sits below the ship tag block, chase card below the speed panel");
        }
    }
}
