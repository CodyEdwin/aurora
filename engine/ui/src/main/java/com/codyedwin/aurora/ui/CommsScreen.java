package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.sandbox.Traffic;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v1.1 Living Frontier comms overlay (H / COMMS button): lists the deterministic ambient traffic
 * contacts in the current orbit, shows the selected contact's role, hail copy and offer, and
 * exposes the host-validated hail action (plus DEFY for corsairs). All geometry is static and
 * shared by keyboard, mouse and touch input so tests and live play agree.
 */
public final class CommsScreen {
    public static final int HIT_NONE = -1;
    public static final int HIT_CLOSE = 90;
    public static final int HIT_ACTION = 91;
    public static final int HIT_ALT = 92;
    public static final int HIT_ROW_BASE = 0; // 0..Traffic.CONTACT_COUNT-1

    public static final float ROW_H = 52f;

    /** One contact row in the left column. */
    public static final class Row {
        public int contactId;
        public String name = "";
        public String role = "";
        public String callSign = "";
        public float dist;
        public Traffic.Kind kind;
        public float cooldown;
    }

    /** Mutable view state owned by OrbitSession and rendered by {@link #draw}. */
    public static final class State {
        public boolean online;
        public final List<Row> rows = new ArrayList<>();
        public int selected;
        public String title = "";
        public String role = "";
        public String faction = "";
        public String detail = "";
        public String offer = "";
        public String actionLabel = "";
        public String altLabel = "";
        public boolean actionEnabled = true;
        public boolean altEnabled = true;
        public String status = "";
        public boolean statusError;
        public String ambushLine = "";
        public String cooldownLine = "";
        public String locationLine = "";
    }

    private CommsScreen() {
    }

    // ------------------------------------------------------------------ geometry

    public static float[] panelRect(float w, float h, float s) {
        float pw = Math.max(560f * s, Math.min(w - 32f * s, 1040f * s));
        float ph = Math.max(380f * s, Math.min(h - 28f * s, 560f * s));
        return new float[] {(w - pw) * 0.5f, (h - ph) * 0.5f, pw, ph};
    }

    public static float leftColX(float w, float h, float s) {
        return panelRect(w, h, s)[0] + 14f * s;
    }

    public static float leftColW(float w, float h, float s) {
        return panelRect(w, h, s)[2] * 0.34f;
    }

    public static float rightColX(float w, float h, float s) {
        return leftColX(w, h, s) + leftColW(w, h, s) + 14f * s;
    }

    public static float rightColW(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return p[0] + p[2] - rightColX(w, h, s) - 14f * s;
    }

    public static float[] contactRowRect(int index, float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {leftColX(w, h, s), p[1] + 94f * s + index * ROW_H * s, leftColW(w, h, s), ROW_H * s - 6f * s};
    }

    public static float[] detailRect(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {rightColX(w, h, s), p[1] + 94f * s, rightColW(w, h, s), p[3] - 174f * s};
    }

    public static float[] closeButtonRect(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {p[0] + p[2] - 112f * s, p[1] + 12f * s, 98f * s, 30f * s};
    }

    public static float[] actionButtonRect(State st, float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        float rx = rightColX(w, h, s);
        float fullW = rightColW(w, h, s);
        boolean two = st != null && st.altLabel != null && !st.altLabel.isEmpty();
        float bw = two ? fullW * 0.56f - 5f * s : fullW;
        return new float[] {rx, p[1] + p[3] - 66f * s, bw, 44f * s};
    }

    public static float[] altButtonRect(State st, float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        float rx = rightColX(w, h, s);
        float fullW = rightColW(w, h, s);
        float primary = actionButtonRect(st, w, h, s)[2];
        return new float[] {rx + primary + 10f * s, p[1] + p[3] - 66f * s, Math.max(0f, fullW - primary - 10f * s), 44f * s};
    }

    /** Maps a pointer to HIT_ROW_BASE+index, HIT_ACTION, HIT_ALT, HIT_CLOSE or HIT_NONE. */
    public static int hitTest(float mx, float my, float w, float h, float s, State st) {
        if (inRect(mx, my, closeButtonRect(w, h, s))) {
            return HIT_CLOSE;
        }
        if (st == null) {
            return HIT_NONE;
        }
        if (st.altLabel != null && !st.altLabel.isEmpty() && inRect(mx, my, altButtonRect(st, w, h, s))) {
            return HIT_ALT;
        }
        if (st.actionLabel != null && !st.actionLabel.isEmpty() && inRect(mx, my, actionButtonRect(st, w, h, s))) {
            return HIT_ACTION;
        }
        for (int i = 0; i < st.rows.size(); i++) {
            if (inRect(mx, my, contactRowRect(i, w, h, s))) {
                return HIT_ROW_BASE + i;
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
        b.frame(p[0], p[1], p[2], p[3], 1.6f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.85f);
        bold.draw(b, "COMMS ARRAY  -  LANE TRAFFIC", p[0] + 18f * s, p[1] + 16f * s, 0.42f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        font.draw(b, "H / ESC close  |  UP/DOWN contact  |  ENTER hail  |  2 defy corsairs", p[0] + 18f * s,
                p[1] + 50f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        float[] close = closeButtonRect(w, h, s);
        b.rect(close[0], close[1], close[2], close[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.85f);
        b.frame(close[0], close[1], close[2], close[3], 1.2f, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.7f);
        bold.drawCentered(b, "CLOSE [ESC]", close[0] + close[2] * 0.5f, close[1] + (close[3] - bold.cellH * 0.2f * s) * 0.5f,
                0.2f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
        if (st == null || !st.online || st.rows.isEmpty()) {
            bold.drawCentered(b, "COMMS ARRAY OFFLINE - join a host world and launch to orbit", p[0] + p[2] * 0.5f,
                    p[1] + p[3] * 0.5f, 0.3f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
            return;
        }
        // ---- left column: open channels ----
        bold.draw(b, "OPEN CHANNELS", leftColX(w, h, s), p[1] + 78f * s, 0.22f * s,
                Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        font.drawRight(b, st.rows.size() + " CONTACTS", leftColX(w, h, s) + leftColW(w, h, s), p[1] + 78f * s, 0.19f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        for (int i = 0; i < st.rows.size(); i++) {
            Row r = st.rows.get(i);
            float[] rr = contactRowRect(i, w, h, s);
            boolean sel = i == st.selected;
            boolean hostile = r.kind == Traffic.Kind.RAIDER;
            float[] col = hostile ? Palette.RED : (r.kind == Traffic.Kind.PATROL ? Palette.ACCENT : Palette.GREEN);
            b.rect(rr[0], rr[1], rr[2], rr[3], sel ? 0.08f : Palette.PANEL[0], sel ? 0.13f : Palette.PANEL[1],
                    sel ? 0.19f : Palette.PANEL[2], 0.9f);
            b.frame(rr[0], rr[1], rr[2], rr[3], sel ? 1.8f : 1f, sel ? col[0] : Palette.ACCENT_DIM[0],
                    sel ? col[1] : Palette.ACCENT_DIM[1], sel ? col[2] : Palette.ACCENT_DIM[2], sel ? 0.95f : 0.5f);
            b.rect(rr[0], rr[1], 3f * s, rr[3], col[0], col[1], col[2], sel ? 0.95f : 0.55f);
            bold.draw(b, r.name.toUpperCase(Locale.ROOT), rr[0] + 10f * s, rr[1] + 5f * s, 0.25f * s,
                    col[0], col[1], col[2], 0.97f);
            String right = r.cooldown > 0f
                    ? String.format(Locale.ROOT, "%.0fs", Math.ceil(r.cooldown))
                    : Math.round(r.dist) + "m";
            font.drawRight(b, right, rr[0] + rr[2] - 8f * s, rr[1] + 8f * s, 0.2f * s,
                    r.cooldown > 0f ? Palette.AMBER[0] : Palette.DIM[0], r.cooldown > 0f ? Palette.AMBER[1] : Palette.DIM[1],
                    r.cooldown > 0f ? Palette.AMBER[2] : Palette.DIM[2], 0.92f);
            font.draw(b, r.callSign + "  |  " + r.role, rr[0] + 10f * s, rr[1] + 28f * s, 0.19f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        }
        // ---- right column: selected contact detail + offer + status ----
        float[] d = detailRect(w, h, s);
        b.rect(d[0], d[1], d[2], d[3], 0.04f, 0.06f, 0.09f, 0.78f);
        b.frame(d[0], d[1], d[2], d[3], 1.1f, Palette.ACCENT_DIM[0], Palette.ACCENT_DIM[1], Palette.ACCENT_DIM[2], 0.55f);
        float tx = d[0] + 14f * s, ty = d[1] + 12f * s;
        bold.draw(b, st.title.toUpperCase(Locale.ROOT), tx, ty, 0.34f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        font.draw(b, (st.faction + "  |  " + st.role + (st.locationLine.isEmpty() ? "" : "  |  " + st.locationLine))
                .toUpperCase(Locale.ROOT), tx, ty + 32f * s, 0.2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        List<String> lines = wrap(font, st.detail, 0.22f * s, d[2] - 28f * s);
        float ly = ty + 62f * s;
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            font.draw(b, lines.get(i), tx, ly, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.92f);
            ly += 22f * s;
        }
        ly += 8f * s;
        b.rect(tx, ly, d[2] - 28f * s, 1f * s, Palette.ACCENT_DIM[0], Palette.ACCENT_DIM[1], Palette.ACCENT_DIM[2], 0.5f);
        bold.draw(b, "HAIL OFFER", tx, ly + 10f * s, 0.21f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        font.draw(b, fit(font, st.offer, 0.22f * s, d[2] - 28f * s), tx, ly + 34f * s, 0.22f * s,
                Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.94f);
        float sy = ly + 66f * s;
        if (!st.cooldownLine.isEmpty()) {
            font.draw(b, st.cooldownLine, tx, sy, 0.2f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
            sy += 24f * s;
        }
        if (!st.ambushLine.isEmpty()) {
            font.draw(b, st.ambushLine, tx, sy, 0.2f * s, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.96f);
            sy += 24f * s;
        }
        if (st.status != null && !st.status.isEmpty()) {
            float col0 = st.statusError ? Palette.RED[0] : Palette.GREEN[0];
            float col1 = st.statusError ? Palette.RED[1] : Palette.GREEN[1];
            float col2 = st.statusError ? Palette.RED[2] : Palette.GREEN[2];
            for (String line : wrap(font, st.status, 0.22f * s, d[2] - 28f * s)) {
                if (sy + 20f * s > d[1] + d[3] - 6f * s) {
                    break;
                }
                font.draw(b, line, tx, sy, 0.22f * s, col0, col1, col2, 0.96f);
                sy += 22f * s;
            }
        }
        // ---- bottom action buttons ----
        float[] ar = actionButtonRect(st, w, h, s);
        float[] ac = st.actionEnabled ? Palette.ACCENT : Palette.DIM;
        b.rect(ar[0], ar[1], ar[2], ar[3], ac[0], ac[1], ac[2], st.actionEnabled ? 0.2f : 0.07f);
        b.frame(ar[0], ar[1], ar[2], ar[3], 1.4f, ac[0], ac[1], ac[2], st.actionEnabled ? 0.8f : 0.35f);
        bold.drawCentered(b, st.actionLabel, ar[0] + ar[2] * 0.5f, ar[1] + (ar[3] - bold.cellH * 0.24f * s) * 0.5f,
                0.24f * s, ac[0], ac[1], ac[2], st.actionEnabled ? 0.98f : 0.5f);
        if (st.altLabel != null && !st.altLabel.isEmpty()) {
            float[] br = altButtonRect(st, w, h, s);
            float[] bc = st.altEnabled ? Palette.RED : Palette.DIM;
            b.rect(br[0], br[1], br[2], br[3], bc[0], bc[1], bc[2], st.altEnabled ? 0.18f : 0.07f);
            b.frame(br[0], br[1], br[2], br[3], 1.4f, bc[0], bc[1], bc[2], st.altEnabled ? 0.8f : 0.35f);
            bold.drawCentered(b, st.altLabel, br[0] + br[2] * 0.5f, br[1] + (br[3] - bold.cellH * 0.24f * s) * 0.5f,
                    0.24f * s, bc[0], bc[1], bc[2], st.altEnabled ? 0.98f : 0.5f);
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

    private static List<String> wrap(FontAtlas font, String text, float scale, float maxW) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return out;
        }
        for (String para : text.split("\n")) {
            String line = "";
            for (String word : para.split(" ")) {
                String cand = line.isEmpty() ? word : line + " " + word;
                if (font.width(cand, scale) <= maxW || line.isEmpty()) {
                    line = cand;
                } else {
                    out.add(line);
                    line = word;
                }
            }
            if (!line.isEmpty()) {
                out.add(line);
            }
        }
        return out;
    }
}
