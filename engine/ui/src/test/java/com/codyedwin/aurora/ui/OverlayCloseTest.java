package com.codyedwin.aurora.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.sandbox.SandboxWorld;
import org.junit.jupiter.api.Test;

/** v1.0.x touch UX: every full-screen gameplay overlay exposes a tappable CLOSE button. */
class OverlayCloseTest {
    private static boolean inside(float[] r, float x, float y, float w, float h) {
        return r[0] >= x - 0.01f && r[1] >= y - 0.01f && r[0] + r[2] <= x + w + 0.01f && r[1] + r[3] <= y + h + 0.01f;
    }

    private static boolean overlaps(float[] a, float[] b) {
        return a[0] < b[0] + b[2] - 0.01f && a[0] + a[2] > b[0] + 0.01f
                && a[1] < b[1] + b[3] - 0.01f && a[1] + a[3] > b[1] + 0.01f;
    }

    @Test
    void careerCraftingAndShipyardHaveTappableCloseButtonsAtThreeResolutions() {
        SandboxWorld world = new SandboxWorld("Close UI", 1867L, false);
        world.join(0, "Alex");
        float[][] resolutions = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        for (float[] res : resolutions) {
            float w = res[0], h = res[1], s = res[2];
            String tag = (int) w + "x" + (int) h;

            // Career overlay: close in the header, clear of the tabs and the body.
            float[] cp = CareerScreen.panelRect(w, h, s);
            float[] cc = CareerScreen.closeButtonRect(w, h, s);
            assertTrue(inside(cc, cp[0], cp[1], cp[2], cp[3]), tag + " career close inside panel");
            assertTrue(inside(cc, 0f, 0f, w, h), tag + " career close inside screen");
            assertTrue(cc[2] >= 80f * s && cc[3] >= 26f * s, tag + " career close comfortably tappable");
            assertEquals(CareerScreen.HIT_CLOSE,
                    CareerScreen.hitTest(cc[0] + cc[2] * 0.5f, cc[1] + cc[3] * 0.5f, w, h, s, world, 0, CareerScreen.TAB_FLEET),
                    tag + " career close hit");
            for (int i = 0; i < CareerScreen.TAB_COUNT; i++) {
                assertFalse(overlaps(cc, CareerScreen.tabRect(i, w, h, s)), tag + " career close overlaps tab " + i);
            }
            assertFalse(overlaps(cc, CareerScreen.bodyRect(w, h, s)), tag + " career close clear of body");

            // Field Fabricator: close in the top-right header, clear of the tabs and panel top row.
            float[] crc = CraftingScreen.closeButtonRect(w, h, s);
            assertTrue(inside(crc, 0f, 0f, w, h), tag + " crafting close inside screen");
            assertTrue(crc[2] >= 80f * s && crc[3] >= 26f * s, tag + " crafting close comfortably tappable");
            assertEquals(CraftingScreen.HIT_CLOSE, CraftingScreen.hitTest(crc[0] + crc[2] * 0.5f, crc[1] + crc[3] * 0.5f, w, h, s, 8),
                    tag + " crafting close hit");
            for (int i = 0; i < CraftingScreen.TABS.length; i++) {
                float[] tab = {CraftingScreen.tabX(i, s), CraftingScreen.tabY(s), CraftingScreen.tabW(s), CraftingScreen.tabH(s)};
                assertFalse(overlaps(crc, tab), tag + " crafting close overlaps tab " + i);
            }
            assertEquals(CraftingScreen.HIT_CRAFT,
                    CraftingScreen.hitTest(CraftingScreen.craftButtonRect(w, h, s)[0] + 4f,
                            CraftingScreen.craftButtonRect(w, h, s)[1] + 4f, w, h, s, 8), tag + " CRAFT still hit-testable");

            // STARBASE SHIPWORKS: close in the top-right corner above the hangar bay and install row.
            float[] sc = ShipyardScreen.closeButtonRect(w, h, s);
            assertTrue(inside(sc, 0f, 0f, w, h), tag + " shipyard close inside screen");
            assertTrue(sc[2] >= 88f * s && sc[3] >= 28f * s, tag + " shipyard close comfortably tappable");
            assertEquals(ShipyardScreen.HIT_CLOSE,
                    ShipyardScreen.systemOrInstallAt(sc[0] + sc[2] * 0.5f, sc[1] + sc[3] * 0.5f, w, h, s),
                    tag + " shipyard close hit");
            assertFalse(overlaps(sc, ShipyardScreen.installButtonRect(w, h, s)), tag + " shipyard close clear of INSTALL");
            float bayTop = ShipyardScreen.bayY(h, s);
            assertTrue(sc[1] + sc[3] <= bayTop + 0.01f, tag + " shipyard close above the hangar bay caption");
            for (int i = 0; i < ShipyardScreen.SYSTEMS.length; i++) {
                float[] row = {ShipyardScreen.rowX(s), ShipyardScreen.rowTop(i, s), ShipyardScreen.rowW(s), ShipyardScreen.rowH(s)};
                assertFalse(overlaps(sc, row), tag + " shipyard close overlaps system row " + i);
            }
        }
    }
}
