package com.codyedwin.aurora.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class UiLogicTest {
    @Test
    void wordWrapRespectsWidthAndNewlines() {
        TextUtil.Width mono = (text, scale) -> text.length() * 10f * scale;
        List<String> lines = TextUtil.wrap(mono, "the quick brown fox jumps over the lazy dog", 1f, 160f);
        assertTrue(lines.size() >= 3);
        for (String line : lines) {
            assertTrue(line.length() <= 16, "line too long: " + line);
        }
        assertEquals("the quick brown", lines.get(0));
        assertEquals("fox jumps over", lines.get(1));
        List<String> explicit = TextUtil.wrap(mono, "one\n\ntwo", 1f, 500f);
        assertEquals(List.of("one", "", "two"), explicit);
        assertTrue(TextUtil.wrap(mono, "", 1f, 100f).isEmpty());
        // Very long word still gets placed on its own line rather than looped forever.
        List<String> longWord = TextUtil.wrap(mono, "short supercalifragilisticexpialidocious", 1f, 100f);
        assertEquals(2, longWord.size());
    }

    @Test
    void pauseMenuHitTestingMatchesLayoutGeometry() {
        float w = 1280f, h = 720f, s = 1f;
        int count = Screens.PAUSE_ITEMS.length;
        for (int i = 0; i < count; i++) {
            float cx = Screens.menuItemX(w, s) + Screens.menuItemW(s) * 0.5f;
            float cy = Screens.menuItemY(i, count, h, s) + Screens.menuItemH(s) * 0.5f;
            assertEquals(i, Screens.menuItemAt(cx, cy, w, h, s, count));
        }
        // Outside any item.
        assertEquals(-1, Screens.menuItemAt(5f, 5f, w, h, s, count));
        // Scaled layout (phone landscape at 2400x1080 -> s = 1.5).
        float s2 = 1080f / 720f;
        float cx = Screens.menuItemX(2400f, s2) + Screens.menuItemW(s2) * 0.5f;
        float cy = Screens.menuItemY(2, count, 1080f, s2) + Screens.menuItemH(s2) * 0.5f;
        assertEquals(2, Screens.menuItemAt(cx, cy, 2400f, 1080f, s2, count));
        // Items stack downward without overlap.
        float y0 = Screens.menuItemY(0, count, h, s);
        float y1 = Screens.menuItemY(1, count, h, s);
        assertTrue(y1 - y0 >= Screens.menuItemH(s));
        assertFalse(Screens.menuItemW(s) <= 0f);
        assertEquals(4, count);
    }

    @Test
    void sandboxMainMenuAndShipyardGridGeometryAreConsistent() {
        float w = 1280f, h = 720f, s = 1f;
        // Main menu items hit-test through the shared overlay geometry helper.
        for (int i = 0; i < SandboxScreens.MAIN_ITEMS.length; i++) {
            float cx = Screens.menuItemX(w, s) + 60f;
            float cy = SandboxScreens.menuItemY(i, SandboxScreens.MAIN_ITEMS.length, h, s, SandboxScreens.MAIN_MENU_CENTER_Y) + 20f * s;
            assertEquals(i, SandboxScreens.mainItemAt(cx, cy, w, h, s));
        }
        assertEquals(-1, SandboxScreens.mainItemAt(5f, 5f, w, h, s));
        // CONTINUE SANDBOX is the first row and only enabled when a save exists.
        assertEquals(6, SandboxScreens.MAIN_ITEMS.length);
        assertEquals("CONTINUE SANDBOX", SandboxScreens.MAIN_ITEMS[SandboxScreens.MAIN_CONTINUE]);
        assertEquals(0, SandboxScreens.MAIN_CONTINUE);
        assertEquals(1, SandboxScreens.MAIN_SINGLE);
        assertEquals(2, SandboxScreens.MAIN_HOST);
        assertEquals(3, SandboxScreens.MAIN_JOIN);
        assertEquals(4, SandboxScreens.MAIN_DIRECT);
        assertEquals(5, SandboxScreens.MAIN_QUIT);
        assertFalse(SandboxScreens.mainItemEnabled(SandboxScreens.MAIN_CONTINUE, false));
        assertTrue(SandboxScreens.mainItemEnabled(SandboxScreens.MAIN_CONTINUE, true));
        for (int i = 1; i < SandboxScreens.MAIN_ITEMS.length; i++) {
            assertTrue(SandboxScreens.mainItemEnabled(i, false), "item " + i + " is always enabled");
        }
        assertFalse(SandboxScreens.mainItemEnabled(-1, true));
        assertFalse(SandboxScreens.mainItemEnabled(SandboxScreens.MAIN_ITEMS.length, true));
        // Six rows must fit above the footer at 720p and at phone scale (scaled 1080p / 720p = 1.5).
        for (float scale : new float[] {1f, 1080f / 720f}) {
            float hh = 720f * scale;
            float lastBottom = SandboxScreens.menuItemY(SandboxScreens.MAIN_ITEMS.length - 1, SandboxScreens.MAIN_ITEMS.length,
                    hh, scale, SandboxScreens.MAIN_MENU_CENTER_Y) + SandboxScreens.MAIN_MENU_ITEM_H * scale;
            assertTrue(lastBottom <= hh - 26f * scale, "last menu row overlaps the footer at scale " + scale);
            float firstY = SandboxScreens.menuItemY(0, SandboxScreens.MAIN_ITEMS.length, hh, scale, SandboxScreens.MAIN_MENU_CENTER_Y);
            assertTrue(firstY > 0f);
            float gap = SandboxScreens.menuItemY(1, SandboxScreens.MAIN_ITEMS.length, hh, scale, SandboxScreens.MAIN_MENU_CENTER_Y) - firstY;
            assertTrue(gap >= SandboxScreens.MAIN_MENU_ITEM_H * scale, "rows must not overlap");
        }
        // Shipyard grid: every cell centre maps back to its blueprint coordinates and outside is null.
        float cell = ShipyardScreen.cellPx(s);
        float gx = ShipyardScreen.gridX(w, s), gy = ShipyardScreen.gridY(h, s);
        for (int r = 0; r < ShipyardScreen.ROWS; r++) {
            for (int c = 0; c < ShipyardScreen.COLS; c++) {
                int[] hit = ShipyardScreen.cellAt(gx + (c + 0.5f) * cell, gy + (r + 0.5f) * cell, w, h, s);
                assertTrue(hit != null);
                assertEquals(c + ShipyardScreen.GRID_X0, hit[0]);
                assertEquals(r + ShipyardScreen.GRID_Z0, hit[1]);
            }
        }
        assertEquals(null, ShipyardScreen.cellAt(gx - 10f, gy + 10f, w, h, s));
        assertEquals(null, ShipyardScreen.cellAt(gx + ShipyardScreen.COLS * cell + 10f, gy, w, h, s));
        // Every module has a distinct palette colour.
        java.util.Set<Integer> colors = new java.util.HashSet<>();
        for (com.codyedwin.aurora.sandbox.ShipModule m : com.codyedwin.aurora.sandbox.ShipModule.values()) {
            float[] col = ShipyardScreen.moduleColor(m);
            colors.add(java.util.Arrays.hashCode(col));
            assertTrue(col.length == 3);
        }
        assertEquals(com.codyedwin.aurora.sandbox.ShipModule.values().length, colors.size());
    }

    @Test
    void pauseGraphicsItemShowsLivePresetAndKeepsStableIndices() {
        assertEquals("RESUME", Screens.pauseItemLabel(Screens.PAUSE_RESUME, "MOBILE"));
        assertEquals("GRAPHICS: MOBILE", Screens.pauseItemLabel(Screens.PAUSE_GRAPHICS, "MOBILE"));
        assertEquals("SAVE GAME", Screens.pauseItemLabel(Screens.PAUSE_SAVE, "MOBILE"));
        assertEquals("QUIT TO TITLE", Screens.pauseItemLabel(Screens.PAUSE_QUIT, "MOBILE"));
        String[] labels = Screens.pauseItemLabels("ULTRA");
        assertEquals(4, labels.length);
        assertEquals("GRAPHICS: ULTRA", labels[Screens.PAUSE_GRAPHICS]);
        // The static constant is not mutated by label building.
        assertEquals("GRAPHICS", Screens.PAUSE_ITEMS[Screens.PAUSE_GRAPHICS]);
        // Every pause item remains clickable with the 4-item layout.
        for (int i = 0; i < labels.length; i++) {
            float cx = Screens.menuItemX(1280f, 1f) + Screens.menuItemW(1f) * 0.5f;
            float cy = Screens.menuItemY(i, labels.length, 720f, 1f) + Screens.menuItemH(1f) * 0.5f;
            assertEquals(i, Screens.menuItemAt(cx, cy, 1280f, 720f, 1f, labels.length));
        }
    }
}
