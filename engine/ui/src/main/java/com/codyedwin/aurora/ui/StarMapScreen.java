package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.sandbox.Planet;
import com.codyedwin.aurora.sandbox.StarSystem;
import com.codyedwin.aurora.sandbox.Universe;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v0.8 Star Map overlay (M / HUD button): pure-logic catalog browser + route planner. Lists every
 * seeded star system, the selected system's planets/moons/asteroid belt, scan &amp; survey dossiers,
 * effective grav-drive range, charge/cooldown and the host-block reason; PLOT &amp; JUMP sends the
 * host-validated {@code jump:<systemId>,<planetId>} command. Geometry is static and shared with
 * keyboard/mouse/touch input so tests and live play agree.
 */
public final class StarMapScreen {
    public static final int HIT_NONE = -1;
    public static final int HIT_CLOSE = 90;
    public static final int HIT_JUMP = 91;
    public static final int HIT_SYSTEM_BASE = 0;   // 0..4
    public static final int HIT_BODY_BASE = 20;    // 20.. planet rows incl. belt

    public static final float ROW_H = 50f;
    public static final float BODY_ROW_H = 44f;

    /** Mutable view state owned by OrbitSession / rendered by {@link #draw}. */
    public static final class State {
        public Universe universe;
        public int currentSystem = 0, currentPlanet = 0;
        public int selectedSystem = 0, selectedPlanet = 0;
        /** Effective jump range in light-years (already includes GRAV allocation); 0 = no drive/offline. */
        public float jumpRangeLy;
        public float gravCharge;
        public float jumpCooldown;
        public boolean hasGrav;
        public int gravPips;
        public String status = "";
        /** Optional transient status age for colour hints. */
        public boolean statusError;
    }

    private StarMapScreen() {
    }

    // ------------------------------------------------------------------ geometry

    public static float[] scrimRect(float w, float h) {
        return new float[] {0f, 0f, w, h};
    }

    public static float[] panelRect(float w, float h, float s) {
        float pw = Math.max(560f * s, Math.min(w - 32f * s, 1180f * s));
        float ph = Math.max(380f * s, Math.min(h - 24f * s, 676f * s));
        return new float[] {(w - pw) * 0.5f, (h - ph) * 0.5f, pw, ph};
    }

    public static float leftColX(float w, float h, float s) {
        return panelRect(w, h, s)[0] + 14f * s;
    }

    public static float leftColW(float w, float h, float s) {
        return panelRect(w, h, s)[2] * 0.33f;
    }

    public static float rightColX(float w, float h, float s) {
        return leftColX(w, h, s) + leftColW(w, h, s) + 14f * s;
    }

    public static float rightColW(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return p[0] + p[2] - rightColX(w, h, s) - 14f * s;
    }

    public static float[] systemRowRect(int index, float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {leftColX(w, h, s), p[1] + 96f * s + index * ROW_H * s, leftColW(w, h, s), ROW_H * s - 6f * s};
    }

    /** Primary-planet + asteroid-belt rows of the selected system (planets first, belt last). */
    public static float[] bodyRowRect(int index, float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {rightColX(w, h, s), p[1] + 96f * s + index * BODY_ROW_H * s, rightColW(w, h, s),
                BODY_ROW_H * s - 5f * s};
    }

    public static float[] closeButtonRect(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {p[0] + p[2] - 112f * s, p[1] + 12f * s, 98f * s, 30f * s};
    }

    public static float[] jumpButtonRect(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {p[0] + p[2] - 238f * s, p[1] + p[3] - 54f * s, 224f * s, 40f * s};
    }

    /** Number of selectable body rows in a system (primary planets + 1 asteroid belt row). */
    public static int bodyRowCount(State st) {
        if (st == null || st.universe == null) {
            return 0;
        }
        StarSystem sys = st.universe.system(st.selectedSystem);
        return sys == null ? 0 : sys.planets().size() + 1;
    }

    /** Selected body: primary planet for indices below the planet count, null for the belt row. */
    public static Planet selectedPlanet(State st) {
        if (st == null || st.universe == null) {
            return null;
        }
        StarSystem sys = st.universe.system(st.selectedSystem);
        if (sys == null || st.selectedPlanet < 0 || st.selectedPlanet >= sys.planets().size()) {
            return null;
        }
        return sys.planet(st.selectedPlanet);
    }

    public static boolean isBeltSelected(State st) {
        if (st == null || st.universe == null) {
            return false;
        }
        StarSystem sys = st.universe.system(st.selectedSystem);
        return sys != null && st.selectedPlanet == sys.planets().size();
    }

    /** Host-matching local jump pre-check; null when the route is ready to submit. */
    public static String jumpBlockReason(State st) {
        if (st == null || st.universe == null) {
            return "STAR CHART OFFLINE";
        }
        StarSystem sys = st.universe.system(st.selectedSystem);
        if (sys == null) {
            return "UNKNOWN SYSTEM";
        }
        if (isBeltSelected(st)) {
            return "ASTEROID BELT - MINE IT FROM ORBIT";
        }
        Planet dest = selectedPlanet(st);
        if (dest == null) {
            return "SELECT A DESTINATION";
        }
        if (st.selectedSystem == st.currentSystem && dest.id == st.currentPlanet) {
            return "ALREADY HERE";
        }
        if (!st.hasGrav) {
            return "GRAV DRIVE required - install a Grav Drive Kit";
        }
        if (st.gravPips <= 0) {
            return "ROUTE GRAV POWER (0 pips)";
        }
        if (st.selectedSystem != st.currentSystem) {
            float dist = st.universe.distanceLy(st.currentSystem, st.selectedSystem);
            if (dist > st.jumpRangeLy + 1e-3f) {
                return String.format(Locale.ROOT, "OUT OF RANGE - %.1f ly > %.1f ly", dist, st.jumpRangeLy);
            }
        }
        if (st.jumpCooldown > 0f) {
            return String.format(Locale.ROOT, "JUMP DRIVE COOLDOWN %.1fs", st.jumpCooldown);
        }
        if (st.gravCharge < 1f - 1e-3f) {
            return "GRAV CHARGE " + Math.round(Math.max(0f, Math.min(1f, st.gravCharge)) * 100f) + "%";
        }
        return null;
    }

    public static boolean canJump(State st) {
        return jumpBlockReason(st) == null;
    }

    /** Projected travel time in seconds for the selected route, or 0 when unavailable. */
    public static float travelSeconds(State st) {
        if (st == null || st.universe == null) {
            return 0f;
        }
        if (st.selectedSystem == st.currentSystem) {
            return com.codyedwin.aurora.sandbox.SandboxWorld.JUMP_INTRA_SECONDS;
        }
        float d = st.universe.distanceLy(st.currentSystem, st.selectedSystem);
        if (!Float.isFinite(d)) {
            return com.codyedwin.aurora.sandbox.SandboxWorld.JUMP_INTER_SECONDS;
        }
        return com.codyedwin.aurora.sandbox.SandboxWorld.JUMP_INTER_SECONDS + d * 0.5f;
    }

    /** Maps a pointer to HIT_SYSTEM_BASE+index, HIT_BODY_BASE+index, HIT_JUMP, HIT_CLOSE or HIT_NONE. */
    public static int hitTest(float mx, float my, float w, float h, float s, State st) {
        float[] close = closeButtonRect(w, h, s);
        if (inRect(mx, my, close)) {
            return HIT_CLOSE;
        }
        float[] jump = jumpButtonRect(w, h, s);
        if (inRect(mx, my, jump)) {
            return HIT_JUMP;
        }
        if (st != null && st.universe != null) {
            for (int i = 0; i < st.universe.systems().size(); i++) {
                if (inRect(mx, my, systemRowRect(i, w, h, s))) {
                    return HIT_SYSTEM_BASE + i;
                }
            }
            int bodies = bodyRowCount(st);
            for (int i = 0; i < bodies; i++) {
                if (inRect(mx, my, bodyRowRect(i, w, h, s))) {
                    return HIT_BODY_BASE + i;
                }
            }
        }
        return HIT_NONE;
    }

    private static boolean inRect(float mx, float my, float[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    // ------------------------------------------------------------------ drawing

    public static void draw(UiBatch b, FontAtlas bold, FontAtlas font, State st, float w, float h, float s) {
        // Dim scrim + modal panel.
        b.rect(0f, 0f, w, h, 0.01f, 0.012f, 0.02f, 0.68f);
        float[] p = panelRect(w, h, s);
        b.rect(p[0], p[1], p[2], p[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.94f);
        b.frame(p[0], p[1], p[2], p[3], 1.6f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.85f);
        bold.draw(b, "STAR MAP  -  PROCEDURAL FRONTIER", p[0] + 18f * s, p[1] + 16f * s, 0.42f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        font.draw(b, "M / ESC close  |  UP/DOWN system  |  LEFT/RIGHT destination  |  ENTER / J plot & jump", p[0] + 18f * s,
                p[1] + 50f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        // Close button.
        float[] close = closeButtonRect(w, h, s);
        b.rect(close[0], close[1], close[2], close[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.85f);
        b.frame(close[0], close[1], close[2], close[3], 1.2f, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.7f);
        bold.drawCentered(b, "CLOSE [ESC]", close[0] + close[2] * 0.5f, close[1] + (close[3] - bold.cellH * 0.2f * s) * 0.5f,
                0.2f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);

        if (st == null || st.universe == null) {
            bold.drawCentered(b, "STAR CHART OFFLINE - join a host world to plot grav jumps", p[0] + p[2] * 0.5f,
                    p[1] + p[3] * 0.5f, 0.32f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
            return;
        }
        Universe u = st.universe;
        // ---- left column: star systems ----
        bold.draw(b, "STAR SYSTEMS", leftColX(w, h, s), p[1] + 76f * s, 0.22f * s,
                Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        for (int i = 0; i < u.systems().size(); i++) {
            StarSystem sys = u.systems().get(i);
            float[] r = systemRowRect(i, w, h, s);
            boolean sel = i == st.selectedSystem;
            boolean here = i == st.currentSystem;
            b.rect(r[0], r[1], r[2], r[3], sel ? 0.08f : Palette.PANEL[0], sel ? 0.13f : Palette.PANEL[1],
                    sel ? 0.19f : Palette.PANEL[2], 0.88f);
            b.frame(r[0], r[1], r[2], r[3], sel ? 1.8f : 1f, sel ? Palette.GOLD[0] : Palette.ACCENT_DIM[0],
                    sel ? Palette.GOLD[1] : Palette.ACCENT_DIM[1], sel ? Palette.GOLD[2] : Palette.ACCENT_DIM[2], sel ? 0.95f : 0.5f);
            bold.draw(b, (here ? "* " : "  ") + sys.name.toUpperCase(Locale.ROOT), r[0] + 12f * s, r[1] + 7f * s, 0.3f * s,
                    here ? Palette.GREEN[0] : Palette.TEXT[0], here ? Palette.GREEN[1] : Palette.TEXT[1],
                    here ? Palette.GREEN[2] : Palette.TEXT[2], 0.98f);
            String dist = i == st.currentSystem ? "CURRENT"
                    : String.format(Locale.ROOT, "%.1f ly  |  %s", u.distanceLy(st.currentSystem, i), sys.starClass);
            font.draw(b, dist + "  |  " + sys.planets().size() + " worlds  " + sys.moons().size() + " moons",
                    r[0] + 12f * s, r[1] + 27f * s, 0.19f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.88f);
        }
        // ---- right column: selected system bodies + dossier ----
        StarSystem selSys = u.system(st.selectedSystem);
        if (selSys == null) {
            return;
        }
        bold.draw(b, selSys.name.toUpperCase(Locale.ROOT) + " SYSTEM", rightColX(w, h, s), p[1] + 76f * s,
                0.24f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        font.drawRight(b, selSys.starName + " " + selSys.starClass + "  |  belt " + selSys.belt.name,
                rightColX(w, h, s) + rightColW(w, h, s), p[1] + 78f * s, 0.2f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.85f);
        List<Planet> primaries = selSys.planets();
        for (int i = 0; i < primaries.size(); i++) {
            Planet pl = primaries.get(i);
            float[] r = bodyRowRect(i, w, h, s);
            boolean sel = st.selectedPlanet == i;
            boolean cur = st.selectedSystem == st.currentSystem && pl.id == st.currentPlanet;
            b.rect(r[0], r[1], r[2], r[3], sel ? 0.08f : Palette.PANEL[0], sel ? 0.13f : Palette.PANEL[1],
                    sel ? 0.19f : Palette.PANEL[2], 0.85f);
            b.frame(r[0], r[1], r[2], r[3], sel ? 1.8f : 0.9f, sel ? Palette.GOLD[0] : Palette.ACCENT_DIM[0],
                    sel ? Palette.GOLD[1] : Palette.ACCENT_DIM[1], sel ? Palette.GOLD[2] : Palette.ACCENT_DIM[2], sel ? 0.9f : 0.4f);
            bold.draw(b, (cur ? "> " : "  ") + pl.name.toUpperCase(Locale.ROOT), r[0] + 12f * s, r[1] + 5f * s, 0.27f * s,
                    cur ? Palette.GREEN[0] : Palette.TEXT[0], cur ? Palette.GREEN[1] : Palette.TEXT[1],
                    cur ? Palette.GREEN[2] : Palette.TEXT[2], 0.98f);
            String sub = pl.biome.label + "  |  " + pl.atmosphere.label + "  |  " + pl.hazard.label + "  |  "
                    + pl.primaryResource().displayName + "  |  " + selSys.moonsOf(pl.id).size() + " moon(s)";
            font.draw(b, sub, r[0] + 12f * s, r[1] + 25f * s, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.88f);
        }
        // Asteroid belt row.
        int beltRow = primaries.size();
        float[] br = bodyRowRect(beltRow, w, h, s);
        boolean beltSel = st.selectedPlanet == beltRow;
        b.rect(br[0], br[1], br[2], br[3], beltSel ? 0.08f : Palette.PANEL[0], beltSel ? 0.13f : Palette.PANEL[1],
                beltSel ? 0.19f : Palette.PANEL[2], 0.85f);
        b.frame(br[0], br[1], br[2], br[3], beltSel ? 1.8f : 0.9f, beltSel ? Palette.GOLD[0] : Palette.ACCENT_DIM[0],
                beltSel ? Palette.GOLD[1] : Palette.ACCENT_DIM[1], beltSel ? Palette.GOLD[2] : Palette.ACCENT_DIM[2],
                beltSel ? 0.9f : 0.4f);
        bold.draw(b, "  " + selSys.belt.name.toUpperCase(Locale.ROOT) + " (ASTEROID BELT)", br[0] + 12f * s, br[1] + 5f * s,
                0.25f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
        font.draw(b, selSys.belt.asteroidCount + " asteroids  |  " + selSys.belt.flavour, br[0] + 12f * s, br[1] + 24f * s,
                0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.88f);

        // ---- dossier box below body list ----
        float listBottom = p[1] + 96f * s + (beltRow + 1) * BODY_ROW_H * s + 6f * s;
        float footerH = 88f * s;
        float dossierH = Math.max(96f * s, p[1] + p[3] - footerH - listBottom - 6f * s);
        float dx = rightColX(w, h, s), dw = rightColW(w, h, s);
        b.rect(dx, listBottom, dw, dossierH, 0.03f, 0.045f, 0.07f, 0.72f);
        b.frame(dx, listBottom, dw, dossierH, 1f, Palette.ACCENT_DIM[0], Palette.ACCENT_DIM[1], Palette.ACCENT_DIM[2], 0.5f);
        float tx = dx + 12f * s, ty = listBottom + 8f * s;
        Planet focus = selectedPlanet(st);
        if (focus != null) {
            bold.draw(b, focus.name.toUpperCase(Locale.ROOT) + "  -  " + focus.biome.label.toUpperCase(Locale.ROOT)
                            + (focus.kind == Planet.Kind.MOON ? " MOON" : " PLANET"),
                    tx, ty, 0.27f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
            ty += 22f * s;
            List<String> scan = TextUtil.wrap((t, sc) -> font.width(t, sc), focus.scanLine, 0.2f * s, dw - 24f * s);
            for (int i = 0; i < Math.min(2, scan.size()); i++) {
                if (ty + 14f * s > listBottom + dossierH) {
                    break;
                }
                font.draw(b, scan.get(i), tx, ty, 0.2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.92f);
                ty += 17f * s;
            }
            List<String> survey = TextUtil.wrap((t, sc) -> font.width(t, sc), focus.surveyLine, 0.19f * s, dw - 24f * s);
            for (int i = 0; i < Math.min(3, survey.size()); i++) {
                if (ty + 13f * s > listBottom + dossierH) {
                    break;
                }
                font.draw(b, survey.get(i), tx, ty, 0.19f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
                ty += 16f * s;
            }
            if (ty + 13f * s <= listBottom + dossierH) {
                List<Planet> moons = selSys.moonsOf(focus.id);
                StringBuilder m = new StringBuilder("Moons: ");
                if (moons.isEmpty()) {
                    m.append("none");
                } else {
                    for (int i = 0; i < moons.size(); i++) {
                        if (i > 0) {
                            m.append(", ");
                        }
                        m.append(moons.get(i).name).append(" (").append(moons.get(i).biome.label).append(")");
                    }
                }
                font.draw(b, m.toString(), tx, ty, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
            }
        } else {
            bold.draw(b, selSys.belt.name.toUpperCase(Locale.ROOT) + "  -  ASTEROID BELT", tx, ty, 0.27f * s,
                    Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 1f);
            ty += 22f * s;
            font.draw(b, selSys.belt.flavour, tx, ty, 0.2f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
            ty += 18f * s;
            StringBuilder res = new StringBuilder("Belt resources: ");
            for (int i = 0; i < selSys.belt.resources.size(); i++) {
                if (i > 0) {
                    res.append(", ");
                }
                res.append(selSys.belt.resources.get(i).displayName);
            }
            font.draw(b, res.toString(), tx, ty, 0.19f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
            ty += 18f * s;
            font.draw(b, "Mine belt asteroids from orbit with a ship Mining Laser [X].", tx, ty, 0.19f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        }

        // ---- footer: route summary + PLOT & JUMP ----
        float footY = p[1] + p[3] - footerH;
        b.rect(p[0] + 14f * s, footY, p[2] - 28f * s, footerH - 14f * s, 0.02f, 0.03f, 0.05f, 0.78f);
        b.frame(p[0] + 14f * s, footY, p[2] - 28f * s, footerH - 14f * s, 1f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.5f);
        String block = jumpBlockReason(st);
        String route;
        if (isBeltSelected(st)) {
            route = String.format(Locale.ROOT, "ROUTE  %s -> %s BELT  |  JUMP RANGE %.1f ly  |  GRAV %d pips  CHARGE %d%%",
                    u.system(st.currentSystem).name, selSys.name, st.jumpRangeLy, st.gravPips,
                    Math.round(clamp01(st.gravCharge) * 100f));
        } else {
            float dist = st.selectedSystem == st.currentSystem ? 0f : u.distanceLy(st.currentSystem, st.selectedSystem);
            route = String.format(Locale.ROOT, "ROUTE  %s > %s : %s  |  %.1f ly  |  RANGE %.1f ly  |  GRAV %d pips  CHARGE %d%%  |  ETA %.1fs",
                    u.system(st.currentSystem).name, selSys.name, focus != null ? focus.name : "-", dist, st.jumpRangeLy,
                    st.gravPips, Math.round(clamp01(st.gravCharge) * 100f), travelSeconds(st));
        }
        font.draw(b, route, p[0] + 26f * s, footY + 10f * s, 0.215f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
        String statusLine = !st.status.isBlank() ? st.status : (block != null ? block : "ROUTE READY - PLOT & JUMP");
        float[] stCol = block == null && st.status.isBlank() ? Palette.GREEN
                : (st.statusError ? Palette.RED : Palette.AMBER);
        font.draw(b, statusLine, p[0] + 26f * s, footY + 33f * s, 0.22f * s, stCol[0], stCol[1], stCol[2], 0.95f);
        // Jump button (dim when blocked).
        float[] jb = jumpButtonRect(w, h, s);
        boolean ready = block == null;
        b.rect(jb[0], jb[1], jb[2], jb[3], ready ? 0.10f : 0.06f, ready ? 0.24f : 0.07f, ready ? 0.28f : 0.09f, 0.92f);
        b.frame(jb[0], jb[1], jb[2], jb[3], 1.8f, ready ? Palette.GREEN[0] : Palette.DIM[0], ready ? Palette.GREEN[1] : Palette.DIM[1],
                ready ? Palette.GREEN[2] : Palette.DIM[2], ready ? 0.95f : 0.55f);
        bold.drawCentered(b, "PLOT & JUMP  [ENTER]", jb[0] + jb[2] * 0.5f, jb[1] + (jb[3] - bold.cellH * 0.24f * s) * 0.5f,
                0.24f * s, ready ? Palette.GREEN[0] : Palette.DIM[0], ready ? Palette.GREEN[1] : Palette.DIM[1],
                ready ? Palette.GREEN[2] : Palette.DIM[2], 0.95f);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}
