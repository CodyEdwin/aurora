package com.codyedwin.aurora.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.sandbox.Background;
import com.codyedwin.aurora.sandbox.Contract;
import com.codyedwin.aurora.sandbox.ContractType;
import com.codyedwin.aurora.sandbox.CrewStation;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import java.util.List;
import org.junit.jupiter.api.Test;

/** v0.9 CareerScreen geometry / hit-test coverage at 1280x720, 1604x720 and 1920x1080. */
class CareerScreenTest {
    private static SandboxWorld demoWorld() {
        SandboxWorld w = new SandboxWorld("Career UI", 1867L, false);
        w.join(0, "Alex");
        assertTrue(w.chooseBackground(0, Background.SMUGGLER));
        String offer = null;
        for (Contract c : w.contractOffers(0)) {
            if (c.type == ContractType.BOUNTY) {
                offer = c.id;
            }
        }
        assertNotNull(offer);
        assertTrue(w.acceptContract(0, offer));
        w.progressContracts(0, "bounty_kills", 1);
        // Smuggler starts with 400 cr; hire one crew member (level 1 = 125 cr) and assign them.
        assertTrue(w.hireCrew(0, 0));
        int crewId = w.players().get(0).career.crew().keySet().iterator().next();
        assertTrue(w.assignCrew(0, crewId, CrewStation.GUNNER));
        return w;
    }

    private static boolean inside(float[] r, float x, float y, float w, float h) {
        return r[0] >= x - 0.01f && r[1] >= y - 0.01f && r[0] + r[2] <= x + w + 0.01f && r[1] + r[3] <= y + h + 0.01f;
    }

    private static boolean overlaps(float[] a, float[] b) {
        return a[0] < b[0] + b[2] - 0.01f && a[0] + a[2] > b[0] + 0.01f
                && a[1] < b[1] + b[3] - 0.01f && a[1] + a[3] > b[1] + 0.01f;
    }

    @Test
    void overlayGeometryIsReadableAndHitTestableAtThreeResolutions() {
        SandboxWorld w = demoWorld();
        float[][] resolutions = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        for (float[] res : resolutions) {
            float ww = res[0], hh = res[1], s = res[2];
            String tag = (int) ww + "x" + (int) hh;
            float[] p = CareerScreen.panelRect(ww, hh, s);
            assertTrue(inside(p, 0f, 0f, ww, hh), tag + " panel inside screen");
            assertTrue(p[2] >= 640f * s - 0.1f && p[3] >= 420f * s - 0.1f, tag + " panel minimum size");
            float[] body = CareerScreen.bodyRect(ww, hh, s);
            assertTrue(inside(body, p[0], p[1], p[2], p[3]), tag + " body inside panel");

            // Tabs: 5 non-overlapping tabs inside the panel, hit-test round-trip.
            java.util.Set<Integer> labels = new java.util.HashSet<>();
            float[] prevTab = null;
            for (int i = 0; i < CareerScreen.TAB_COUNT; i++) {
                float[] tr = CareerScreen.tabRect(i, ww, hh, s);
                assertTrue(inside(tr, p[0], p[1], p[2], p[3]), tag + " tab " + i + " inside panel");
                if (prevTab != null) {
                    assertFalse(overlaps(prevTab, tr), tag + " tabs overlap");
                    assertTrue(tr[0] >= prevTab[0] + prevTab[2] - 0.01f);
                }
                prevTab = tr;
                float cx = tr[0] + tr[2] * 0.5f, cy = tr[1] + tr[3] * 0.5f;
                assertEquals(i, CareerScreen.tabAt(cx, cy, ww, hh, s), tag + " tabAt " + i);
                assertTrue(labels.add(CareerScreen.TAB_LABELS[i].hashCode()));
                assertFalse(CareerScreen.TAB_LABELS[i].isBlank());
                assertFalse(CareerScreen.title(w, 0, i).isBlank(), tag + " title tab " + i);
            }
            assertEquals(-1, CareerScreen.tabAt(p[0] + 2f, p[1] + 2f, ww, hh, s));
            assertEquals(-1, CareerScreen.tabAt(2f, hh - 2f, ww, hh, s));

            // Background cards: 6 cards, grid inside body, detail panel beside grid, hit tests map back.
            float[] grid = CareerScreen.backgroundGrid(ww, hh, s);
            assertTrue(inside(grid, body[0], body[1], body[2], body[3]), tag + " background grid");
            float[] detail = CareerScreen.backgroundDetailRect(ww, hh, s);
            assertTrue(inside(detail, body[0], body[1], body[2], body[3]), tag + " background detail");
            assertTrue(detail[0] >= grid[0] + grid[2] - 0.01f);
            float[][] cards = new float[Background.values().length][];
            for (int i = 0; i < cards.length; i++) {
                cards[i] = CareerScreen.rowRect(CareerScreen.TAB_BACKGROUND, i, ww, hh, s);
                assertTrue(inside(cards[i], grid[0], grid[1], grid[2], grid[3]), tag + " card " + i);
                for (int j = 0; j < i; j++) {
                    assertFalse(overlaps(cards[i], cards[j]), tag + " cards overlap " + i + "/" + j);
                }
                float cx = cards[i][0] + cards[i][2] * 0.5f, cy = cards[i][1] + cards[i][3] * 0.5f;
                assertEquals(CareerScreen.HIT_ROW_BASE + i,
                        CareerScreen.hitTest(cx, cy, ww, hh, s, w, 0, CareerScreen.TAB_BACKGROUND));
            }
            assertTrue(cards[0][3] >= 100f * s, tag + " background card height");

            // List tabs: rows fit in the left column, never overlap, hit tests map back.
            for (int tab : new int[] {CareerScreen.TAB_CONTRACTS, CareerScreen.TAB_CREW, CareerScreen.TAB_MARKET}) {
                int rows = CareerScreen.rowCount(w, 0, tab);
                assertTrue(rows > 0, tag + " rows tab " + tab);
                float[] prev = null;
                for (int i = 0; i < rows; i++) {
                    float[] r = CareerScreen.rowRect(tab, i, ww, hh, s);
                    assertTrue(inside(r, body[0], body[1], body[2], body[3]), tag + " tab " + tab + " row " + i);
                    assertTrue(r[0] + r[2] <= CareerScreen.rightColX(ww, hh, s) + 0.01f, tag + " row width");
                    if (prev != null) {
                        assertFalse(overlaps(prev, r), tag + " rows overlap");
                    }
                    prev = r;
                    float cx = r[0] + r[2] * 0.5f, cy = r[1] + r[3] * 0.5f;
                    assertEquals(CareerScreen.HIT_ROW_BASE + i,
                            CareerScreen.hitTest(cx, cy, ww, hh, s, w, 0, tab), tag + " hit row " + tab + "/" + i);
                }
                assertTrue(CareerScreen.clampSelection(w, 0, tab, 999) == rows - 1, tag + " clamp selection");
            }
            assertEquals(6, CareerScreen.rowCount(w, 0, CareerScreen.TAB_CONTRACTS), "1 active + 5 remaining board offers");
            assertEquals(4, CareerScreen.rowCount(w, 0, CareerScreen.TAB_CREW), "1 crew + 3 remaining candidates");
            assertEquals(4, CareerScreen.rowCount(w, 0, CareerScreen.TAB_MARKET), "4 trade goods");

            // Action buttons per tab: inside the right column, non-overlapping, hit tests map back.
            for (int tab : new int[] {CareerScreen.TAB_BACKGROUND, CareerScreen.TAB_CONTRACTS, CareerScreen.TAB_CREW, CareerScreen.TAB_MARKET}) {
                int[][] counts = CareerScreen.actionCounts(w, 0, tab);
                java.util.List<float[]> rects = new java.util.ArrayList<>();
                for (int row = 0; row < counts.length; row++) {
                    for (int i = 0; i < counts[row].length; i++) {
                        if (counts[row][i] <= 0) {
                            continue;
                        }
                        float[] r = CareerScreen.actionRect(row, i, counts[row][i], ww, hh, s);
                        assertTrue(inside(r, body[0], body[1], body[2], body[3]), tag + " action " + tab + "/" + row + "/" + i);
                        assertTrue(r[0] >= CareerScreen.rightColX(ww, hh, s) - 0.01f, tag + " action in right column");
                        for (float[] other : rects) {
                            assertFalse(overlaps(r, other), tag + " actions overlap " + tab);
                        }
                        rects.add(r);
                        float cx = r[0] + r[2] * 0.5f, cy = r[1] + r[3] * 0.5f;
                        assertEquals(CareerScreen.HIT_ACTION_BASE + row * 10 + i,
                                CareerScreen.hitTest(cx, cy, ww, hh, s, w, 0, tab), tag + " action hit " + tab + "/" + row + "/" + i);
                    }
                }
                assertFalse(rects.isEmpty(), tag + " actions present for tab " + tab);
            }
            assertEquals(CareerScreen.HIT_NONE, CareerScreen.hitTest(2f, hh - 2f, ww, hh, s, w, 0, CareerScreen.TAB_CONTRACTS));

            // Career tab: faction cards + skill rows fit side by side.
            float[] prevFaction = null;
            for (int i = 0; i < 3; i++) {
                float[] r = CareerScreen.factionCardRect(i, ww, hh, s);
                assertTrue(inside(r, body[0], body[1], body[2], body[3]), tag + " faction card " + i);
                if (prevFaction != null) {
                    assertFalse(overlaps(prevFaction, r));
                }
                prevFaction = r;
            }
            float[] prevSkill = null;
            for (int i = 0; i < com.codyedwin.aurora.sandbox.Skill.values().length; i++) {
                float[] r = CareerScreen.skillRowRect(i, ww, hh, s);
                assertTrue(inside(r, body[0], body[1], body[2], body[3]), tag + " skill row " + i);
                assertTrue(r[0] >= CareerScreen.factionCardRect(0, ww, hh, s)[0]
                        + CareerScreen.factionCardRect(0, ww, hh, s)[2] - 0.01f, tag + " skills right column");
                if (prevSkill != null) {
                    assertFalse(overlaps(prevSkill, r));
                }
                prevSkill = r;
            }
        }
    }

    @Test
    void hudLinesCareerButtonAndTouchRectAreConsistent() {
        SandboxWorld w = demoWorld();
        String line = CareerScreen.hudLine(w, 0, 0);
        assertTrue(line.contains("CR "), line);
        assertTrue(line.contains("SMUGGLER"), line);
        assertTrue(line.contains("CONTRACTS") || line.contains("Bounty"), line);
        String clipped = CareerScreen.hudLine(w, 0, 24);
        assertTrue(clipped.length() <= 24);
        assertTrue(clipped.endsWith("..."));
        w.players().get(0).career.credits = 7;
        assertTrue(CareerScreen.hudLine(w, 0, 0).contains("CR 7"));
        // Orbit career button sits below STAR MAP and never overlaps the other orbit buttons.
        for (float[] res : new float[][] {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}}) {
            float ww = res[0], hh = res[1], s = res[2];
            float[] cb = OrbitHud.careerButtonRect(ww, hh, s);
            assertTrue(inside(cb, 0f, 0f, ww, hh));
            assertFalse(overlaps(cb, OrbitHud.viewButtonRect(ww, hh, s)));
            assertFalse(overlaps(cb, OrbitHud.interiorButtonRect(ww, hh, s)));
            assertFalse(overlaps(cb, OrbitHud.starMapButtonRect(ww, hh, s)));
            assertTrue(OrbitHud.careerButtonAt(cb[0] + cb[2] * 0.5f, cb[1] + cb[3] * 0.5f, ww, hh, s));
            assertFalse(OrbitHud.careerButtonAt(cb[0] - 4f, cb[1], ww, hh, s));
            // On-foot Android career shortcut sits below COLLECT with no overlap.
            float[] ct = SandboxHud.careerTouchRect(ww, hh, s);
            assertTrue(inside(ct, 0f, 0f, ww, hh));
            assertFalse(overlaps(ct, SandboxHud.craftTouchRect(ww, hh, s)));
            assertFalse(overlaps(ct, SandboxHud.shipTouchRect(ww, hh, s)));
            assertFalse(overlaps(ct, SandboxHud.collectTouchRect(ww, hh, s)));
        }
        // Tab enum constants are ordered for keyboard shortcuts.
        assertEquals(0, CareerScreen.TAB_BACKGROUND);
        assertEquals(1, CareerScreen.TAB_CONTRACTS);
        assertEquals(2, CareerScreen.TAB_CREW);
        assertEquals(3, CareerScreen.TAB_MARKET);
        assertEquals(4, CareerScreen.TAB_CAREER);
        assertTrue(com.codyedwin.aurora.sandbox.ContractBoard.rotationCountdown(0f).matches("\\d\\d:\\d\\d"));
    }
}
