package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.Planet;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.StructureType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * v1.1 Outpost Control overlay (O / on-foot OUTPOST button): shows the current world's outpost
 * power, buffer, storage and tier, lists every extractor rig with its selected raw resource and
 * power state, and lets the player cycle a rig through the planet's resource profile (host-validated
 * {@code rig:<id>} command). Geometry is static and shared by keyboard, mouse and touch input.
 */
public final class OutpostScreen {
    public static final int HIT_NONE = -1;
    public static final int HIT_CLOSE = 90;
    public static final int HIT_CYCLE = 91;
    public static final int HIT_RIG_BASE = 0; // 0..rigs.size()-1

    public static final float ROW_H = 46f;

    /** One extractor rig row in the left column. */
    public static final class RigRow {
        public int structureId;
        public Item resource;
        public boolean powered;
        public float multiplier = 1f;
    }

    /** Mutable view state owned by StarfallGame and rendered by {@link #draw}. */
    public static final class State {
        public Planet planet;
        public String planetLine = "";
        public String summary = "";
        public String status = "";
        public int solarPower, extractors, powered, links, storageCap, storageUsed, buffer, tier;
        public final List<RigRow> rigs = new ArrayList<>();
        public final List<String> bufferLines = new ArrayList<>();
        public final List<String> storageLines = new ArrayList<>();
        public int selected;
        public String selectedResource = "";
        public String selectedRate = "";
    }

    private OutpostScreen() {
    }

    /** Refreshes view state from the host-authoritative world (keeps any status line set by caller). */
    public static void sync(State st, SandboxWorld world, int playerId) {
        if (st == null) {
            return;
        }
        st.rigs.clear();
        st.bufferLines.clear();
        st.storageLines.clear();
        Planet planet = world == null ? null : world.planetOf(playerId);
        st.planet = planet;
        if (world == null || planet == null) {
            st.planetLine = "";
            st.summary = "";
            st.selectedResource = "";
            st.selectedRate = "";
            return;
        }
        int sys = planet.systemId, body = planet.id;
        st.planetLine = (planet.kind.name() + " " + planet.name + "  |  " + planet.biome.label + "  |  "
                + planet.hazard.label).toUpperCase(Locale.ROOT);
        st.summary = world.outpostSummary(sys, body);
        st.solarPower = world.outpostSolarPower(sys, body);
        st.extractors = world.structureCountOnPlanet(StructureType.EXTRACTOR, sys, body);
        st.powered = world.outpostPoweredExtractors(sys, body);
        st.links = world.structureCountOnPlanet(StructureType.CARGO_LINK, sys, body);
        st.storageCap = world.outpostStorageCapacity(sys, body);
        st.tier = world.outpostTier(sys, body);
        SandboxWorld.PlanetBase base = world.planetBase(sys, body);
        st.storageUsed = base.storageTotal();
        st.buffer = base.buffer;
        List<SandboxWorld.Structure> rigs = world.extractorRigs(sys, body);
        for (int i = 0; i < rigs.size(); i++) {
            SandboxWorld.Structure rig = rigs.get(i);
            RigRow row = new RigRow();
            row.structureId = rig.id;
            row.resource = world.rigResource(rig);
            row.powered = i < st.powered;
            row.multiplier = world.rigRateMultiplier(rig);
            st.rigs.add(row);
        }
        if (st.selected < 0) {
            st.selected = 0;
        }
        if (st.selected >= st.rigs.size()) {
            st.selected = st.rigs.size() - 1;
        }
        if (st.selected >= 0 && !st.rigs.isEmpty()) {
            RigRow sel = st.rigs.get(st.selected);
            st.selectedResource = sel.resource == null ? "-" : sel.resource.displayName.toUpperCase(Locale.ROOT);
            st.selectedRate = String.format(Locale.ROOT, "%.0f%% YIELD  |  %s", sel.multiplier * 100f,
                    sel.powered ? "POWERED" : "UNPOWERED - ADD A SOLAR ARRAY");
        } else {
            st.selectedResource = "";
            st.selectedRate = "";
        }
        for (Map.Entry<Item, Integer> en : base.buffers.entrySet()) {
            if (en.getValue() != null && en.getValue() > 0) {
                st.bufferLines.add(en.getKey().displayName.toUpperCase(Locale.ROOT) + " x " + en.getValue());
            }
        }
        for (Map.Entry<Item, Integer> en : base.storage.entrySet()) {
            if (en.getValue() != null && en.getValue() > 0) {
                st.storageLines.add(en.getKey().displayName.toUpperCase(Locale.ROOT) + " x " + en.getValue());
            }
        }
    }

    // ------------------------------------------------------------------ geometry

    public static float[] panelRect(float w, float h, float s) {
        float pw = Math.max(560f * s, Math.min(w - 32f * s, 960f * s));
        float ph = Math.max(380f * s, Math.min(h - 28f * s, 580f * s));
        return new float[] {(w - pw) * 0.5f, (h - ph) * 0.5f, pw, ph};
    }

    public static float leftColX(float w, float h, float s) {
        return panelRect(w, h, s)[0] + 14f * s;
    }

    public static float leftColW(float w, float h, float s) {
        return panelRect(w, h, s)[2] * 0.38f;
    }

    public static float rightColX(float w, float h, float s) {
        return leftColX(w, h, s) + leftColW(w, h, s) + 14f * s;
    }

    public static float rightColW(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return p[0] + p[2] - rightColX(w, h, s) - 14f * s;
    }

    public static float rigRowHeight(State st, float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        int count = Math.max(1, st == null ? 1 : st.rigs.size());
        float available = Math.max(100f * s, p[3] - 164f * s);
        return Math.max(22f * s, Math.min(ROW_H * s, available / count));
    }

    public static float[] rigRowRect(State st, int index, float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        float rh = rigRowHeight(st, w, h, s);
        return new float[] {leftColX(w, h, s), p[1] + 94f * s + index * rh, leftColW(w, h, s), Math.max(4f, rh - 5f * s)};
    }

    public static float[] closeButtonRect(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {p[0] + p[2] - 112f * s, p[1] + 12f * s, 98f * s, 30f * s};
    }

    public static float[] cycleButtonRect(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {rightColX(w, h, s), p[1] + p[3] - 64f * s, rightColW(w, h, s), 42f * s};
    }

    /** Maps a pointer to HIT_RIG_BASE+index, HIT_CYCLE, HIT_CLOSE or HIT_NONE. */
    public static int hitTest(float mx, float my, float w, float h, float s, State st) {
        if (inRect(mx, my, closeButtonRect(w, h, s))) {
            return HIT_CLOSE;
        }
        if (st == null) {
            return HIT_NONE;
        }
        if (!st.rigs.isEmpty() && inRect(mx, my, cycleButtonRect(w, h, s))) {
            return HIT_CYCLE;
        }
        for (int i = 0; i < st.rigs.size(); i++) {
            if (inRect(mx, my, rigRowRect(st, i, w, h, s))) {
                return HIT_RIG_BASE + i;
            }
        }
        return HIT_NONE;
    }

    private static boolean inRect(float mx, float my, float[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    // ------------------------------------------------------------------ drawing

    public static void draw(UiBatch b, FontAtlas bold, FontAtlas font, State st, float w, float h, float s) {
        b.rect(0f, 0f, w, h, 0.01f, 0.012f, 0.02f, 0.66f);
        float[] p = panelRect(w, h, s);
        b.rect(p[0], p[1], p[2], p[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.95f);
        b.frame(p[0], p[1], p[2], p[3], 1.6f, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.85f);
        bold.draw(b, "OUTPOST CONTROL  -  EXTRACTOR RIGS", p[0] + 18f * s, p[1] + 16f * s, 0.42f * s,
                Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
        font.draw(b, "O / ESC close  |  UP/DOWN rig  |  ENTER cycle resource", p[0] + 18f * s,
                p[1] + 50f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        float[] close = closeButtonRect(w, h, s);
        b.rect(close[0], close[1], close[2], close[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.85f);
        b.frame(close[0], close[1], close[2], close[3], 1.2f, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.7f);
        bold.drawCentered(b, "CLOSE [ESC]", close[0] + close[2] * 0.5f, close[1] + (close[3] - bold.cellH * 0.2f * s) * 0.5f,
                0.2f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
        if (st == null || st.planet == null) {
            bold.drawCentered(b, "OUTPOST CONTROL OFFLINE - deploy on a world first", p[0] + p[2] * 0.5f,
                    p[1] + p[3] * 0.5f, 0.3f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
            return;
        }
        // ---- left column: extractor rigs ----
        bold.draw(b, "EXTRACTOR RIGS  " + st.rigs.size(), leftColX(w, h, s), p[1] + 78f * s, 0.22f * s,
                Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        font.drawRight(b, st.powered + "/" + st.extractors + " POWERED", leftColX(w, h, s) + leftColW(w, h, s),
                p[1] + 78f * s, 0.19f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        if (st.rigs.isEmpty()) {
            font.draw(b, "NO EXTRACTOR RIGS ON THIS WORLD", leftColX(w, h, s) + 6f * s, p[1] + 112f * s, 0.22f * s,
                    Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
            font.draw(b, "Craft & place an Ore Extractor, then", leftColX(w, h, s) + 6f * s, p[1] + 142f * s, 0.2f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            font.draw(b, "power it with a Solar Array here.", leftColX(w, h, s) + 6f * s, p[1] + 166f * s, 0.2f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        }
        for (int i = 0; i < st.rigs.size(); i++) {
            RigRow r = st.rigs.get(i);
            float[] rr = rigRowRect(st, i, w, h, s);
            boolean sel = i == st.selected;
            float[] col = r.powered ? Palette.GREEN : Palette.AMBER;
            b.rect(rr[0], rr[1], rr[2], rr[3], sel ? 0.08f : Palette.PANEL[0], sel ? 0.13f : Palette.PANEL[1],
                    sel ? 0.19f : Palette.PANEL[2], 0.9f);
            b.frame(rr[0], rr[1], rr[2], rr[3], sel ? 1.8f : 1f, sel ? Palette.GOLD[0] : Palette.ACCENT_DIM[0],
                    sel ? Palette.GOLD[1] : Palette.ACCENT_DIM[1], sel ? Palette.GOLD[2] : Palette.ACCENT_DIM[2],
                    sel ? 0.95f : 0.5f);
            b.rect(rr[0], rr[1], 3f * s, rr[3], col[0], col[1], col[2], sel ? 0.95f : 0.55f);
            bold.draw(b, "RIG " + r.structureId, rr[0] + 10f * s, rr[1] + 5f * s, 0.25f * s,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.97f);
            String tag = (r.powered ? "POWERED" : "UNPOWERED") + String.format(Locale.ROOT, "  %.0f%%", r.multiplier * 100f);
            font.drawRight(b, tag, rr[0] + rr[2] - 8f * s, rr[1] + 8f * s, 0.18f * s, col[0], col[1], col[2], 0.92f);
            font.draw(b, r.resource == null ? "-" : r.resource.displayName.toUpperCase(Locale.ROOT), rr[0] + 10f * s,
                    rr[1] + 27f * s, 0.19f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.92f);
        }
        // ---- right column: outpost summary, rig selection, buffer/storage ----
        float rx = rightColX(w, h, s), rw = rightColW(w, h, s);
        float ry = p[1] + 80f * s;
        bold.draw(b, st.planetLine, rx, ry, 0.22f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        font.draw(b, fit(font, st.summary, 0.2f * s, rw), rx, ry + 26f * s, 0.2f * s,
                Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
        font.draw(b, "SOLAR " + st.solarPower + "  |  EXTRACTORS " + st.powered + "/" + st.extractors
                + " POWERED  |  LINKS " + st.links + "  |  TIER " + st.tier, rx, ry + 50f * s, 0.2f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        // Rig selection card.
        float sy = ry + 72f * s;
        b.rect(rx, sy, rw, 78f * s, 0.05f, 0.07f, 0.1f, 0.78f);
        b.frame(rx, sy, rw, 78f * s, 1.1f, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.55f);
        if (st.selectedResource.isEmpty()) {
            font.draw(b, "NO RIG SELECTED - place an Ore Extractor to choose a resource", rx + 12f * s,
                    sy + 16f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        } else {
            RigRow sel = st.rigs.get(st.selected);
            bold.draw(b, "RIG " + sel.structureId + " EXTRACTS: " + st.selectedResource, rx + 12f * s,
                    sy + 10f * s, 0.26f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
            font.draw(b, st.selectedRate, rx + 12f * s, sy + 38f * s, 0.2f * s,
                    Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.92f);
            font.draw(b, "ENTER / TAP CYCLE to pick the next raw resource on this world's profile.", rx + 12f * s,
                    sy + 58f * s, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        }
        // Buffer and storage lists.
        float by = sy + 90f * s;
        float colW = (rw - 12f * s) * 0.5f;
        drawList(b, font, bold, "EXTRACTOR BUFFER  " + st.buffer + "/" + (int) SandboxWorld.EXTRACTOR_BUFFER_CAP,
                st.bufferLines, "EMPTY", rx, by, colW, 120f * s, s, Palette.AMBER);
        drawList(b, font, bold, "OUTPOST STORAGE  " + st.storageUsed + "/" + st.storageCap,
                st.storageLines, "EMPTY - COLLECT [V] WHEN FULL", rx + colW + 12f * s, by, colW, 120f * s, s,
                Palette.GREEN);
        if (st.status != null && !st.status.isEmpty()) {
            font.draw(b, fit(font, st.status, 0.21f * s, rw), rx, p[1] + p[3] - 92f * s, 0.21f * s,
                    Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        }
        // Cycle button.
        float[] cr = cycleButtonRect(w, h, s);
        boolean on = !st.rigs.isEmpty();
        float[] c = on ? Palette.GOLD : Palette.DIM;
        b.rect(cr[0], cr[1], cr[2], cr[3], c[0], c[1], c[2], on ? 0.18f : 0.06f);
        b.frame(cr[0], cr[1], cr[2], cr[3], 1.4f, c[0], c[1], c[2], on ? 0.8f : 0.3f);
        bold.drawCentered(b, on ? "CYCLE RIG RESOURCE  [ENTER]" : "NO RIG TO CYCLE", cr[0] + cr[2] * 0.5f,
                cr[1] + (cr[3] - bold.cellH * 0.24f * s) * 0.5f, 0.24f * s, c[0], c[1], c[2], on ? 0.98f : 0.45f);
    }

    private static void drawList(UiBatch b, FontAtlas font, FontAtlas bold, String title, List<String> lines,
                                 String empty, float x, float y, float w, float h, float s, float[] accent) {
        b.rect(x, y, w, h, 0.04f, 0.06f, 0.09f, 0.78f);
        b.frame(x, y, w, h, 1.1f, accent[0], accent[1], accent[2], 0.5f);
        bold.draw(b, title, x + 10f * s, y + 8f * s, 0.2f * s, accent[0], accent[1], accent[2], 0.95f);
        if (lines.isEmpty()) {
            font.draw(b, empty, x + 10f * s, y + 36f * s, 0.2f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
            return;
        }
        for (int i = 0; i < Math.min(4, lines.size()); i++) {
            font.draw(b, lines.get(i), x + 10f * s, y + 34f * s + i * 21f * s, 0.2f * s,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
        }
        if (lines.size() > 4) {
            font.draw(b, "+" + (lines.size() - 4) + " MORE", x + 10f * s, y + 34f * s + 4 * 21f * s, 0.18f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        }
    }

    private static String fit(FontAtlas font, String text, float scale, float maxW) {
        if (text == null) {
            return "";
        }
        if (font.width(text, scale) <= maxW) {
            return text;
        }
        String out = text;
        while (out.length() > 3 && font.width(out + "...", scale) > maxW) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "...";
    }
}
