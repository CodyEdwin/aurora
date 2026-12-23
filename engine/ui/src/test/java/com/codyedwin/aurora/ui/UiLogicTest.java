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
        assertEquals(5, count, "pause menu includes the look-sensitivity row");
    }

    @Test
    void sandboxMainMenuAndShipyardGridGeometryAreConsistent() {
        float w = 1280f, h = 720f, s = 1f;
        // Main menu items hit-test on the visible left-column buttons (mainItemAt matches drawMainMenu).
        for (int i = 0; i < SandboxScreens.MAIN_ITEMS.length; i++) {
            float cx = SandboxScreens.MAIN_MENU_X * s + 60f * s;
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
        // STARBASE SHIPWORKS layout: nine system rows (v0.8 adds Grav Drive), an INSTALL button and the live hangar bay.
        assertEquals(10, ShipyardScreen.SYSTEMS.length);
        assertEquals(10, ShipyardScreen.COLS);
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
        // Recipe rows for the largest tab (10 ship kits in v0.9) fit above the list footer and map back exactly.
        int maxRows = 0;
        for (com.codyedwin.aurora.sandbox.Recipe.Tab tab : CraftingScreen.TABS) {
            maxRows = Math.max(maxRows, com.codyedwin.aurora.sandbox.Recipe.inTab(tab).size());
        }
        assertTrue(maxRows <= 10, "largest tab has " + maxRows + " recipes");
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
    void cockpitFrameUvDesignMappingAndViewButtonGeometry() {
        // 16:9: the 1600x720 frame is cover-cropped horizontally to the central 80% (u 0.1..0.9).
        float[] uv169 = OrbitHud.cockpitFrameUv(1280f, 720f);
        assertEquals(0.1f, uv169[0], 1e-4f);
        assertEquals(0.9f, uv169[1], 1e-4f);
        // Wide phone (20:9-ish 1604x720): full width is used, no crop.
        float[] uvPhone = OrbitHud.cockpitFrameUv(1604f, 720f);
        assertEquals(0f, uvPhone[0], 1e-4f);
        assertEquals(1f, uvPhone[1], 1e-4f);
        // Exactly 16:9 design aspect also uses the full texture.
        float[] uvDesign = OrbitHud.cockpitFrameUv(1600f, 720f);
        assertEquals(0f, uvDesign[0], 1e-4f);
        assertEquals(1f, uvDesign[1], 1e-4f);
        // Instrument wells (design coords inside the 16:9-safe centre 160..1440) map into the screen.
        float speedX = OrbitHud.cockpitDesignX(OrbitHud.GAUGE_SPEED_X, 1280f, 720f);
        float throttleX = OrbitHud.cockpitDesignX(OrbitHud.GAUGE_THROTTLE_X, 1280f, 720f);
        float radarX = OrbitHud.cockpitDesignX(OrbitHud.RADAR_X, 1280f, 720f);
        assertTrue(speedX > 100f && speedX < 550f, "speed gauge centre-left: " + speedX);
        assertTrue(throttleX > 730f && throttleX < 1180f, "throttle gauge centre-right: " + throttleX);
        assertTrue(radarX > 1000f && radarX < 1260f, "radar on the right console: " + radarX);
        assertEquals(1280f * 0.5f, OrbitHud.cockpitDesignX(800f, 1280f, 720f), 1e-3f);
        assertEquals(1604f * 0.5f, OrbitHud.cockpitDesignX(800f, 1604f, 720f), 1e-3f);
        assertEquals(OrbitHud.GAUGE_SPEED_Y, OrbitHud.cockpitDesignY(OrbitHud.GAUGE_SPEED_Y, 720f), 1e-3f);
        assertEquals(596f * 1080f / 720f, OrbitHud.cockpitDesignY(OrbitHud.GAUGE_SPEED_Y, 1080f), 1e-2f);
        float scale169 = OrbitHud.cockpitScaleX(1280f, 720f);
        assertEquals(1f, scale169, 1e-4f);
        // All three wells stay clear of each other (radii include bezel slack in the frame art).
        assertTrue(Math.abs(throttleX - speedX) > 2f * OrbitHud.GAUGE_RADIUS);
        assertTrue(radarX - throttleX > OrbitHud.GAUGE_RADIUS + OrbitHud.RADAR_RADIUS);
        // View toggle button: top-right, below the lobby text, inside the screen at both scales.
        for (float[] whs : new float[][] {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}}) {
            float w = whs[0], h = whs[1], sc = whs[2];
            float[] r = OrbitHud.viewButtonRect(w, h, sc);
            assertTrue(r[0] > w * 0.75f && r[0] + r[2] <= w - 20f * sc);
            assertTrue(r[1] > 90f * sc && r[1] + r[3] < h * 0.5f, "button sits below the top HUD lines");
            assertTrue(OrbitHud.viewButtonAt(r[0] + r[2] * 0.5f, r[1] + r[3] * 0.5f, w, h, sc));
            assertFalse(OrbitHud.viewButtonAt(r[0] - 4f, r[1] + 4f, w, h, sc));
            // INTERIOR button sits directly below the view toggle without overlapping it.
            float[] ir = OrbitHud.interiorButtonRect(w, h, sc);
            assertTrue(ir[0] == r[0] && ir[2] == r[2]);
            assertTrue(ir[1] >= r[1] + r[3], "interior button below the view button");
            assertTrue(ir[1] + ir[3] < h * 0.45f);
            assertTrue(OrbitHud.interiorButtonAt(ir[0] + ir[2] * 0.5f, ir[1] + ir[3] * 0.5f, w, h, sc));
            assertFalse(OrbitHud.interiorButtonAt(ir[0] - 4f, ir[1] + 4f, w, h, sc));
        }
    }

    @Test
    void powerWidgetGeometryHitTestingAndReadabilityAcrossLayouts() {
        for (float[] cfg : new float[][] {{1280f, 720f, 1f, 0f}, {1604f, 720f, 1f, 0f}, {1920f, 1080f, 1.5f, 0f},
                {1280f, 720f, 1f, 1f}, {1604f, 720f, 1f, 1f}, {1920f, 1080f, 1.5f, 1f}}) {
            float w = cfg[0], h = cfg[1], sc = cfg[2];
            boolean cockpit = cfg[3] > 0.5f;
            float[] panel = OrbitHud.powerPanelRect(w, h, sc, cockpit);
            assertTrue(panel[0] >= 0f && panel[1] >= 0f && panel[0] + panel[2] <= w && panel[1] + panel[3] <= h,
                    "power panel inside viewport " + w + "x" + h);
            assertTrue(panel[2] > 200f && panel[3] > 100f, "panel stays legible");
            if (cockpit) {
                // Sits in the left window, clear of the centre reticle and the instrument wells.
                assertTrue(panel[0] + panel[2] < OrbitHud.cockpitDesignX(OrbitHud.GAUGE_SPEED_X, w, h));
                assertTrue(panel[1] + panel[3] < OrbitHud.cockpitDesignY(OrbitHud.CONSOLE_LEFT_Y, h));
                assertTrue(panel[0] < w * 0.5f);
            }
            float prevBottom = panel[1];
            for (int ch = 0; ch < 4; ch++) {
                float[] row = OrbitHud.powerRowRect(ch, w, h, sc, cockpit);
                assertTrue(row[0] >= panel[0] && row[0] + row[2] <= panel[0] + panel[2] + 0.5f);
                assertTrue(row[1] >= prevBottom - 0.01f, "rows stack without overlap");
                assertTrue(row[1] + row[3] <= panel[1] + panel[3]);
                prevBottom = row[1] + row[3];
                float[] dec = OrbitHud.powerButtonRect(ch, false, w, h, sc, cockpit);
                float[] inc = OrbitHud.powerButtonRect(ch, true, w, h, sc, cockpit);
                assertTrue(dec[0] + dec[2] <= inc[0] + 0.01f, "minus sits left of plus");
                assertTrue(inc[0] + inc[2] <= row[0] + row[2] + 0.5f);
                assertTrue(dec[1] >= row[1] && dec[1] + dec[3] <= row[1] + row[3] + 0.5f);
                // Hit-testing maps the plus, minus and row body to the right channel/delta.
                OrbitHud.PowerHit plus = OrbitHud.powerHit(inc[0] + inc[2] * 0.5f, inc[1] + inc[3] * 0.5f, w, h, sc, cockpit);
                assertTrue(plus != null && plus.channel() == ch && plus.delta() == 1);
                OrbitHud.PowerHit minus = OrbitHud.powerHit(dec[0] + dec[2] * 0.5f, dec[1] + dec[3] * 0.5f, w, h, sc, cockpit);
                assertTrue(minus != null && minus.channel() == ch && minus.delta() == -1);
                float bodyX = (row[0] + row[2] * 0.4f);
                OrbitHud.PowerHit sel = OrbitHud.powerHit(bodyX, row[1] + row[3] * 0.5f, w, h, sc, cockpit);
                assertTrue(sel != null && sel.channel() == ch && sel.delta() == 0);
                assertEquals(ch, OrbitHud.powerRowAt(bodyX, row[1] + row[3] * 0.5f, w, h, sc, cockpit));
            }
            assertTrue(OrbitHud.powerHit(panel[0] - 12f, panel[1] - 12f, w, h, sc, cockpit) == null);
            assertEquals(-1, OrbitHud.powerRowAt(panel[0] + 2f, panel[1] + panel[3] - 2f, w, h, sc, cockpit));
        }
    }

    @Test
    void dockPanelGeometryActionsTradeOffersAndHitTesting() {
        for (float[] cfg : new float[][] {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}}) {
            float w = cfg[0], h = cfg[1], sc = cfg[2];
            float[] panel = OrbitHud.dockPanelRect(w, h, sc);
            assertTrue(panel[0] >= 0f && panel[1] >= 0f && panel[0] + panel[2] <= w && panel[1] + panel[3] <= h);
            assertTrue(panel[2] > 500f * sc && panel[3] > 250f * sc);
            float prevBottom = 0f;
            for (int slot = 0; slot < 5; slot++) {
                float[] r = OrbitHud.dockActionRect(slot, w, h, sc);
                assertTrue(r[0] >= panel[0] && r[0] + r[2] < panel[0] + panel[2] * 0.5f, "actions on the left column");
                assertTrue(r[1] + r[3] <= panel[1] + panel[3] - 20f * sc);
                if (slot > 0) {
                    assertTrue(r[1] >= prevBottom, "action slots never overlap");
                }
                prevBottom = r[1] + r[3];
            }
            for (int i = 0; i < com.codyedwin.aurora.sandbox.TradeOffer.values().length; i++) {
                float[] r = OrbitHud.dockOfferRect(i, w, h, sc);
                assertTrue(r[0] > panel[0] + panel[2] * 0.45f && r[0] + r[2] <= panel[0] + panel[2] + 0.5f);
                assertTrue(r[1] + r[3] <= panel[1] + panel[3] - 20f * sc);
                if (i > 0) {
                    assertTrue(r[1] >= OrbitHud.dockOfferRect(i - 1, w, h, sc)[1] + OrbitHud.dockOfferRect(i - 1, w, h, sc)[3] - 0.5f);
                }
            }
            // Player-ship target: COME ABOARD plus an invite when a guest is nearby.
            OrbitHud.DockPanelState ship = new OrbitHud.DockPanelState();
            ship.playerShip = true;
            ship.title = "Blake's Ship";
            ship.nearbyGuestName = "Casey";
            assertEquals(OrbitHud.HIT_BOARD, OrbitHud.dockActionCode(ship, 0));
            assertEquals(OrbitHud.HIT_INVITE, OrbitHud.dockActionCode(ship, 1));
            assertEquals("COME ABOARD  [B]", OrbitHud.dockActionLabel(ship, OrbitHud.HIT_BOARD));
            assertTrue(OrbitHud.dockActionLabel(ship, OrbitHud.HIT_INVITE).contains("CASEY"));
            float[] boardRect = OrbitHud.dockActionRect(0, w, h, sc);
            assertEquals(OrbitHud.HIT_BOARD, OrbitHud.dockHit(boardRect[0] + boardRect[2] * 0.5f,
                    boardRect[1] + boardRect[3] * 0.5f, w, h, sc, ship));
            float[] inviteRect = OrbitHud.dockActionRect(1, w, h, sc);
            assertEquals(OrbitHud.HIT_INVITE, OrbitHud.dockHit(inviteRect[0] + 10f * sc, inviteRect[1] + 10f * sc, w, h, sc, ship));
            // Trader: BOARD + TRADE, clickable offer rows, close button, empty areas ignored.
            OrbitHud.DockPanelState trader = new OrbitHud.DockPanelState();
            trader.npc = true;
            trader.trader = true;
            trader.offerAffordable[0] = true;
            assertEquals(OrbitHud.HIT_BOARD, OrbitHud.dockActionCode(trader, 0));
            assertEquals(OrbitHud.HIT_TRADE, OrbitHud.dockActionCode(trader, 1));
            assertEquals(-1, OrbitHud.dockActionCode(trader, 2));
            float[] tradeRect = OrbitHud.dockActionRect(1, w, h, sc);
            assertEquals(OrbitHud.HIT_TRADE, OrbitHud.dockHit(tradeRect[0] + 5f, tradeRect[1] + 5f, w, h, sc, trader));
            for (int i = 0; i < com.codyedwin.aurora.sandbox.TradeOffer.values().length; i++) {
                float[] or = OrbitHud.dockOfferRect(i, w, h, sc);
                assertEquals(OrbitHud.HIT_OFFER_BASE + i, OrbitHud.dockHit(or[0] + or[2] * 0.5f, or[1] + or[3] * 0.5f, w, h, sc, trader));
            }
            float[] close = OrbitHud.dockCloseRect(w, h, sc);
            assertEquals(OrbitHud.HIT_CLOSE, OrbitHud.dockHit(close[0] + 4f, close[1] + 4f, w, h, sc, trader));
            assertEquals(OrbitHud.HIT_NONE, OrbitHud.dockHit(4f, 4f, w, h, sc, trader));
            // Empty action slot does not hit-test even if clicked.
            float[] emptySlot = OrbitHud.dockActionRect(3, w, h, sc);
            assertEquals(OrbitHud.HIT_NONE, OrbitHud.dockHit(emptySlot[0] + 5f, emptySlot[1] + 5f, w, h, sc, trader));
            // Captured raider: BOARD + COMMANDEER.
            OrbitHud.DockPanelState raider = new OrbitHud.DockPanelState();
            raider.npc = true;
            raider.capturedRaider = true;
            assertEquals(OrbitHud.HIT_BOARD, OrbitHud.dockActionCode(raider, 0));
            assertEquals(OrbitHud.HIT_COMMANDEER, OrbitHud.dockActionCode(raider, 1));
            assertTrue(OrbitHud.dockActionLabel(raider, OrbitHud.HIT_COMMANDEER).contains("COMMANDEER"));
            // Passenger: only LEAVE.
            OrbitHud.DockPanelState passenger = new OrbitHud.DockPanelState();
            passenger.passenger = true;
            assertEquals(OrbitHud.HIT_LEAVE, OrbitHud.dockActionCode(passenger, 0));
            assertEquals(-1, OrbitHud.dockActionCode(passenger, 1));
            assertEquals(OrbitHud.HIT_NONE, OrbitHud.dockHit(4f, 4f, w, h, sc, passenger));
        }
        assertEquals("3 COBALT", OrbitHud.tradeCostLabel(com.codyedwin.aurora.sandbox.TradeOffer.HULL_PLATE));
        assertEquals("2 ICE + 2 SALVAGE", OrbitHud.tradeCostLabel(com.codyedwin.aurora.sandbox.TradeOffer.PULSE_CELL));
    }

    @Test
    void interiorHudPanelsFitAndStayClearOfEachOther() {
        for (float[] cfg : new float[][] {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}}) {
            float w = cfg[0], h = cfg[1], sc = cfg[2];
            float[] room = OrbitHud.interiorRoomPanelRect(w, h, sc);
            float[] crew = OrbitHud.interiorCrewPanelRect(w, h, sc, 4);
            float[] prompt = OrbitHud.interiorPromptRect(w, h, sc);
            assertTrue(room[0] >= 0f && room[1] >= 0f && room[0] + room[2] <= w && room[1] + room[3] <= h);
            assertTrue(crew[0] > room[0] + room[2], "crew manifest sits opposite the room panel");
            assertTrue(crew[0] + crew[2] <= w && crew[1] + crew[3] <= h);
            assertTrue(prompt[0] >= 0f && prompt[0] + prompt[2] <= w && prompt[1] > room[1] + room[3]);
            assertTrue(prompt[1] + prompt[3] < h - 24f * sc, "prompt leaves space for the control hint");
            // More crew rows grow downward but stay on screen.
            float[] crew6 = OrbitHud.interiorCrewPanelRect(w, h, sc, 6);
            assertTrue(crew6[3] > crew[3] && crew6[1] + crew6[3] < h * 0.6f);
        }
        // All four interior room ids provide readable titles and flavour copy.
        for (com.codyedwin.aurora.sandbox.ShipInteriorLayout.RoomId id
                : com.codyedwin.aurora.sandbox.ShipInteriorLayout.RoomId.values()) {
            assertFalse(id.code.isBlank());
            assertFalse(id.title.isBlank());
            assertFalse(id.flavour.isBlank());
            float[] accent = com.codyedwin.aurora.sandbox.ShipInteriorLayout.accent(id);
            assertEquals(3, accent.length);
        }
    }

    @Test
    void pauseGraphicsItemShowsLivePresetAndKeepsStableIndices() {
        assertEquals("RESUME", Screens.pauseItemLabel(Screens.PAUSE_RESUME, "MOBILE", 1f));
        assertEquals("GRAPHICS: MOBILE", Screens.pauseItemLabel(Screens.PAUSE_GRAPHICS, "MOBILE", 1f));
        assertEquals("LOOK SENSITIVITY: 1.0x", Screens.pauseItemLabel(Screens.PAUSE_LOOK, "MOBILE", 1f));
        assertEquals("LOOK SENSITIVITY: 0.75x", Screens.pauseItemLabel(Screens.PAUSE_LOOK, "MOBILE", 0.75f));
        assertEquals("LOOK SENSITIVITY: 2.0x", Screens.pauseItemLabel(Screens.PAUSE_LOOK, "MOBILE", 2f));
        assertEquals("SAVE GAME", Screens.pauseItemLabel(Screens.PAUSE_SAVE, "MOBILE", 1f));
        assertEquals("QUIT TO TITLE", Screens.pauseItemLabel(Screens.PAUSE_QUIT, "MOBILE", 1f));
        String[] labels = Screens.pauseItemLabels("ULTRA", 1.25f);
        assertEquals(5, labels.length);
        assertEquals("GRAPHICS: ULTRA", labels[Screens.PAUSE_GRAPHICS]);
        assertEquals("LOOK SENSITIVITY: 1.25x", labels[Screens.PAUSE_LOOK]);
        // The static constant is not mutated by label building.
        assertEquals("GRAPHICS", Screens.PAUSE_ITEMS[Screens.PAUSE_GRAPHICS]);
        assertEquals("LOOK SENSITIVITY", Screens.PAUSE_ITEMS[Screens.PAUSE_LOOK]);
        // Every pause item remains clickable with the 5-item layout, and its row stays inside the panel.
        float panelTop = 360f - 250f, panelBottom = 360f + 250f;
        for (int i = 0; i < labels.length; i++) {
            float cx = Screens.menuItemX(1280f, 1f) + Screens.menuItemW(1f) * 0.5f;
            float y = Screens.menuItemY(i, labels.length, 720f, 1f);
            float cy = y + Screens.menuItemH(1f) * 0.5f;
            assertEquals(i, Screens.menuItemAt(cx, cy, 1280f, 720f, 1f, labels.length));
            assertTrue(y >= panelTop, "pause row " + i + " inside panel top");
            assertTrue(y + Screens.menuItemH(1f) <= panelBottom - 74f, "pause row " + i + " clears the footer hints");
            assertTrue(labels[i] != null && !labels[i].isBlank());
        }
        // All sensitivity labels are formatted cleanly across the preset steps.
        for (float step : new float[] {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f}) {
            assertTrue(Screens.formatLookSensitivity(step).endsWith("x"));
            assertFalse(Screens.formatLookSensitivity(step).contains("0x1"));
        }
    }

    @Test
    void mainMenuHitTestingMatchesTheVisibleLeftColumnButtons() {
        float[][] resolutions = {{1280f, 720f, 1f}, {1604f, 720f, 1f}, {1920f, 1080f, 1.5f}};
        for (float[] res : resolutions) {
            float w = res[0], h = res[1], s = res[2];
            String tag = (int) w + "x" + (int) h;
            float cx = (SandboxScreens.MAIN_MENU_X + SandboxScreens.MAIN_MENU_W * 0.5f) * s;
            for (int i = 0; i < SandboxScreens.MAIN_ITEMS.length; i++) {
                float y = SandboxScreens.menuItemY(i, SandboxScreens.MAIN_ITEMS.length, h, s, SandboxScreens.MAIN_MENU_CENTER_Y);
                assertEquals(i, SandboxScreens.mainItemAt(cx, y + 20f * s, w, h, s), tag + " center of visible item " + i);
                assertEquals(i, SandboxScreens.mainItemAt(SandboxScreens.MAIN_MENU_X * s + 6f * s, y + 6f * s, w, h, s),
                        tag + " left edge of visible item " + i);
                // The old centred hit-test column (used to mismatch the drawn buttons) must not steal taps.
                assertEquals(-1, SandboxScreens.mainItemAt(w * 0.5f, y + 20f * s, w, h, s), tag + " no ghost hit box at screen centre");
            }
            assertEquals(-1, SandboxScreens.mainItemAt(4f, 4f, w, h, s), tag + " outside menu");
            assertEquals(-1, SandboxScreens.mainItemAt((SandboxScreens.MAIN_MENU_X + SandboxScreens.MAIN_MENU_W + 20f) * s,
                    360f * s, w, h, s), tag + " right of the menu column");
            // The feature card on the right is not clickable as a menu row.
            assertEquals(-1, SandboxScreens.mainItemAt(w - 120f * s, 300f * s, w, h, s), tag + " feature card is not a menu hit");
        }
    }
}
