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
        // STARBASE SHIPWORKS layout: eight system rows, an INSTALL button and the live hangar bay.
        assertEquals(8, ShipyardScreen.SYSTEMS.length);
        assertEquals(8, ShipyardScreen.COLS);
        for (float scale : new float[] {1f, 1080f / 720f}) {
            float hh = 720f * scale;
            float ww = 1280f * scale * (scale > 1f ? 0.9f : 1f); // 1280x720 and a narrow-ish 1152x1080 phone aspect
            for (int i = 0; i < ShipyardScreen.SYSTEMS.length; i++) {
                float ry = ShipyardScreen.rowTop(i, scale);
                assertTrue(ry > ShipyardScreen.panelY() * scale, "row inside panel");
                assertTrue(ry + ShipyardScreen.rowH(scale) <= ShipyardScreen.panelY() * scale + ShipyardScreen.panelH(hh, scale) - 36f * scale,
                        "rows leave room for the tip line");
                float cx = ShipyardScreen.rowX(scale) + ShipyardScreen.rowW(scale) * 0.5f;
                float cy = ry + ShipyardScreen.rowH(scale) * 0.5f;
                assertEquals(i, ShipyardScreen.systemAt(cx, cy, ww, hh, scale));
                assertEquals(i, ShipyardScreen.systemOrInstallAt(cx, cy, ww, hh, scale));
                if (i > 0) {
                    float prevBottom = ShipyardScreen.rowTop(i - 1, scale) + ShipyardScreen.rowH(scale);
                    assertTrue(ry >= prevBottom, "rows must not overlap");
                }
            }
            assertTrue(ShipyardScreen.systemAt(ShipyardScreen.rowX(scale) - 5f * scale, 200f * scale, ww, hh, scale) == -1);
            float[] br = ShipyardScreen.installButtonRect(ww, hh, scale);
            assertTrue(br[0] > ShipyardScreen.detailX(scale) && br[0] + br[2] <= ShipyardScreen.detailX(scale) + ShipyardScreen.detailW(scale) + 0.01f);
            assertTrue(br[1] > ShipyardScreen.panelY() * scale && br[1] + br[3] <= ShipyardScreen.panelY() * scale + ShipyardScreen.panelH(hh, scale));
            float bcx = br[0] + br[2] * 0.5f, bcy = br[1] + br[3] * 0.5f;
            assertTrue(ShipyardScreen.installButtonAt(bcx, bcy, ww, hh, scale));
            assertEquals(100, ShipyardScreen.systemOrInstallAt(bcx, bcy, ww, hh, scale));
            assertEquals(-1, ShipyardScreen.systemOrInstallAt(5f, 5f, ww, hh, scale));
            // The hangar bay window sits right of the detail panel without overlapping it.
            float bx = ShipyardScreen.bayX(scale), by = ShipyardScreen.bayY(hh, scale);
            float bw = ShipyardScreen.bayW(ww, scale), bh = ShipyardScreen.bayH(hh, scale);
            assertTrue(bx > ShipyardScreen.detailX(scale) + ShipyardScreen.detailW(scale));
            assertTrue(bx + bw <= ww);
            assertTrue(by > 0f && by + bh <= hh);
            assertTrue(bw > 100f * scale && bh > 200f * scale);
        }
        // Every system has flavour copy, effects and a distinct palette colour.
        java.util.Set<Integer> colors = new java.util.HashSet<>();
        for (com.codyedwin.aurora.sandbox.ShipModule m : ShipyardScreen.SYSTEMS) {
            assertFalse(ShipyardScreen.title(m).isBlank());
            assertFalse(ShipyardScreen.flavour(m).isBlank());
            assertTrue(ShipyardScreen.effects(m).length >= 1);
            assertTrue(ShipyardScreen.shortEffects(m).length >= 1);
            float[] col = ShipyardScreen.moduleColor(m);
            colors.add(java.util.Arrays.hashCode(col));
            assertTrue(col.length == 3);
        }
        assertEquals(ShipyardScreen.SYSTEMS.length, colors.size());
        assertEquals(1, ShipyardScreen.SYSTEMS[0].ordinal() == com.codyedwin.aurora.sandbox.ShipModule.COCKPIT.ordinal() ? 1 : 0);
    }

    @Test
    void craftingScreenGeometryInventorySummaryAndRowStatusAreConsistent() {
        float w = 1280f, h = 720f, s = 1f;
        // Tabs hit-test one-to-one and stay inside the panel width.
        for (int i = 0; i < CraftingScreen.TABS.length; i++) {
            float tx = CraftingScreen.tabX(i, s), ty = CraftingScreen.tabY(s);
            assertTrue(tx >= CraftingScreen.panelX() * s);
            assertTrue(tx + CraftingScreen.tabW(s) <= w - CraftingScreen.panelX() * s);
            assertEquals(i, CraftingScreen.tabAt(tx + CraftingScreen.tabW(s) * 0.5f, ty + CraftingScreen.tabH(s) * 0.5f, w, h, s));
            assertEquals(CraftingScreen.HIT_TAB_BASE + i,
                    CraftingScreen.hitTest(tx + 10f, ty + 10f, w, h, s, 8));
        }
        assertEquals(-1, CraftingScreen.tabAt(5f, 5f, w, h, s));
        // Recipe rows for the largest tab (8 ship kits) fit above the list footer and map back exactly.
        int maxRows = 0;
        for (com.codyedwin.aurora.sandbox.Recipe.Tab tab : CraftingScreen.TABS) {
            maxRows = Math.max(maxRows, com.codyedwin.aurora.sandbox.Recipe.inTab(tab).size());
        }
        assertTrue(maxRows <= 8, "largest tab has " + maxRows + " recipes");
        float panelBottom = h - 72f * s;
        for (int i = 0; i < maxRows; i++) {
            float ry = CraftingScreen.rowTop(i, s);
            assertTrue(ry + CraftingScreen.rowH(s) <= panelBottom - 36f * s, "row " + i + " overlaps the list footer");
            float cx = CraftingScreen.rowX(s) + 30f * s, cy = ry + CraftingScreen.rowH(s) * 0.5f;
            assertEquals(i, CraftingScreen.recipeAt(cx, cy, w, h, s, maxRows));
            assertEquals(i, CraftingScreen.hitTest(cx, cy, w, h, s, maxRows));
            if (i > 0) {
                assertTrue(ry >= CraftingScreen.rowTop(i - 1, s) + CraftingScreen.rowH(s));
            }
        }
        assertEquals(-1, CraftingScreen.recipeAt(CraftingScreen.rowX(s) - 2f, 200f, w, h, s, 3));
        assertEquals(-1, CraftingScreen.recipeAt(CraftingScreen.rowX(s) + 10f, CraftingScreen.rowTop(7, s) + 40f, w, h, s, 2));
        // CRAFT and PLACE buttons live at the bottom-right of the detail panel without overlapping.
        float[] cr = CraftingScreen.craftButtonRect(w, h, s);
        float[] pr = CraftingScreen.placeButtonRect(w, h, s);
        assertTrue(cr[0] + cr[2] <= CraftingScreen.detailX(s) + CraftingScreen.detailW(w, s));
        assertTrue(cr[1] + cr[3] <= CraftingScreen.detailY(s) + CraftingScreen.detailH(h, s));
        assertTrue(pr[0] >= CraftingScreen.detailX(s));
        assertTrue(pr[0] + pr[2] < cr[0], "PLACE sits left of CRAFT");
        assertEquals(CraftingScreen.HIT_CRAFT, CraftingScreen.hitTest(cr[0] + cr[2] * 0.5f, cr[1] + cr[3] * 0.5f, w, h, s, 5));
        assertEquals(CraftingScreen.HIT_PLACE, CraftingScreen.hitTest(pr[0] + pr[2] * 0.5f, pr[1] + pr[3] * 0.5f, w, h, s, 5));
        assertEquals(CraftingScreen.HIT_NONE, CraftingScreen.hitTest(5f, 5f, w, h, s, 5));
        // Phone scale (1080p / 720 = 1.5) keeps the same structure.
        float s2 = 1.5f, w2 = 1920f, h2 = 1080f;
        float[] cr2 = CraftingScreen.craftButtonRect(w2, h2, s2);
        assertTrue(CraftingScreen.inRect(cr2[0] + 4f, cr2[1] + 4f, cr2));
        assertTrue(cr2[0] + cr2[2] <= w2);
        // Inventory summary wording and empty-state onboarding.
        com.codyedwin.aurora.sandbox.SandboxWorld world = new com.codyedwin.aurora.sandbox.SandboxWorld("UI", 1L, false);
        world.join(1, "Alex");
        com.codyedwin.aurora.sandbox.SandboxWorld.Player pl = world.players().get(1);
        assertEquals("NO SUPPLIES - GATHER RAW NODES [E]", CraftingScreen.inventorySummary(pl, 5));
        pl.addItem(com.codyedwin.aurora.sandbox.Item.COBALT_ORE, 5);
        pl.addItem(com.codyedwin.aurora.sandbox.Item.HULL_PLATE, 2);
        assertEquals("COBALT 5  PLATE 2", CraftingScreen.inventorySummary(pl, 5));
        pl.addItem(com.codyedwin.aurora.sandbox.Item.CRYSTAL_CORE, 1);
        pl.addItem(com.codyedwin.aurora.sandbox.Item.COBALT_INGOT, 3);
        pl.addItem(com.codyedwin.aurora.sandbox.Item.PULSE_CELL, 1);
        pl.addItem(com.codyedwin.aurora.sandbox.Item.CARBON_WEAVE, 1);
        assertTrue(CraftingScreen.inventorySummary(pl, 5).endsWith("+more"));
        // Row status wording matches host-authoritative recipe reasons.
        com.codyedwin.aurora.sandbox.Recipe ingot = com.codyedwin.aurora.sandbox.Recipe.byId("cobalt_ingot");
        com.codyedwin.aurora.sandbox.Recipe plate = com.codyedwin.aurora.sandbox.Recipe.byId("hull_plate");
        com.codyedwin.aurora.sandbox.Recipe circuit = com.codyedwin.aurora.sandbox.Recipe.byId("control_circuit");
        assertEquals("READY", CraftingScreen.rowStatus(world, 1, ingot), "7 ore already in the inventory");
        assertEquals("LOCKED", CraftingScreen.rowStatus(world, 1, plate));
        com.codyedwin.aurora.sandbox.SandboxWorld empty = new com.codyedwin.aurora.sandbox.SandboxWorld("Empty", 2L, false);
        empty.join(1, "Alex");
        assertEquals("MISSING", CraftingScreen.rowStatus(empty, 1, ingot), "no ore yet");
        pl.addItem(com.codyedwin.aurora.sandbox.Item.COBALT_ORE, 10);
        pl.addItem(com.codyedwin.aurora.sandbox.Item.CRYSTAL_SHARD, 10);
        pl.addItem(com.codyedwin.aurora.sandbox.Item.ICE, 10);
        pl.addItem(com.codyedwin.aurora.sandbox.Item.SALVAGE, 10);
        pl.addItem(com.codyedwin.aurora.sandbox.Item.ALIEN_FIBER, 10);
        pl.addItem(com.codyedwin.aurora.sandbox.Item.REGOLITH, 10);
        assertTrue(world.craft(1, ingot) && world.craft(1, plate) && world.craft(1, ingot));
        assertTrue(world.craft(1, com.codyedwin.aurora.sandbox.Recipe.byId("crystal_core")));
        assertTrue(world.craft(1, com.codyedwin.aurora.sandbox.Recipe.byId("carbon_weave")));
        assertTrue(world.craft(1, com.codyedwin.aurora.sandbox.Recipe.byId("pulse_cell")));
        assertTrue(world.craft(1, com.codyedwin.aurora.sandbox.Recipe.byId("fabricator")));
        assertEquals("NEEDS FABRICATOR", CraftingScreen.rowStatus(world, 1, circuit));
        assertTrue(CraftingScreen.canPlace(world, 1, com.codyedwin.aurora.sandbox.Recipe.byId("fabricator")), "crafted kit can be placed");
        assertFalse(CraftingScreen.canPlace(world, 1, ingot), "refined materials are not placeable");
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
