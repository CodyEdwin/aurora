package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.sandbox.FieldGuide;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import java.util.List;

/**
 * v1.0 Field Guide overlay (F1 / GUIDE button): the whole First Flight journey in one readable
 * screen. The left column lists the four chapters with every step and its completion box, the
 * right column shows the selected objective (hint + key hint) and a controls cheat-sheet, and the
 * header shows overall progress. Geometry is static and resolution-aware so keyboard, mouse and
 * touch share one hit-test model (tested at 1280x720, 1604x720 and 1920x1080).
 */
public final class FieldGuideScreen {
    public static final int HIT_NONE = -1;
    public static final int HIT_CLOSE = 100;

    public static final float CHAPTER_H = 26f;
    public static final float STEP_H = 30f;
    public static final float CHAPTER_GAP = 4f;

    /** Controls cheat-sheet rows: {key, action}. */
    public static final String[][] CONTROLS = {
            {"WASD + MOUSE", "Move and look (drag to look on touch)"},
            {"E", "Gather, interact, launch, dock, open containers"},
            {"C", "Field Fabricator - craft and refine"},
            {"B", "STARBASE SHIPWORKS - install ship systems"},
            {"P", "Place the selected structure kit"},
            {"K", "Career: contracts, crew, market, faction, fleet"},
            {"M", "Star Map - plot a grav jump (in orbit)"},
            {"V", "Toggle cockpit / chase view"},
            {"F", "Leave the pilot seat to walk the ship"},
            {"X", "Fire the mining laser / on-foot dash"},
            {"1-4  TAB  [ ]", "Select and adjust reactor power"},
            {"F1", "Open or close this Field Guide"}
    };

    private FieldGuideScreen() {
    }

    // ------------------------------------------------------------------ geometry

    public static float[] panelRect(float w, float h, float s) {
        float pw = Math.max(620f * s, Math.min(w - 20f * s, 1220f * s));
        float ph = Math.max(420f * s, Math.min(h - 16f * s, 684f * s));
        return new float[] {(w - pw) * 0.5f, (h - ph) * 0.5f, pw, ph};
    }

    public static float[] closeButtonRect(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {p[0] + p[2] - 122f * s, p[1] + 12f * s, 108f * s, 30f * s};
    }

    public static float[] bodyRect(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {p[0] + 18f * s, p[1] + 88f * s, p[2] - 36f * s, p[3] - 88f * s - 22f * s};
    }

    public static float leftColW(float w, float h, float s) {
        return bodyRect(w, h, s)[2] * 0.52f;
    }

    public static float rightColX(float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        return b[0] + leftColW(w, h, s) + 14f * s;
    }

    public static float rightColW(float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        return b[2] - leftColW(w, h, s) - 14f * s;
    }

    public static float[] objectiveRect(float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        return new float[] {rightColX(w, h, s), b[1], rightColW(w, h, s), 196f * s};
    }

    public static float[] controlsRect(float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        float[] o = objectiveRect(w, h, s);
        float y = o[1] + o[3] + 12f * s;
        float hh = Math.max(80f * s, b[1] + b[3] - y - 26f * s);
        return new float[] {rightColX(w, h, s), y, rightColW(w, h, s), hh};
    }

    private static float chapterHeaderY(int chapterOrdinal, float w, float h, float s) {
        float y = bodyRect(w, h, s)[1];
        FieldGuide.Chapter[] chapters = FieldGuide.Chapter.values();
        for (int ci = 0; ci < chapterOrdinal; ci++) {
            y += CHAPTER_H * s + CHAPTER_GAP * s;
            y += FieldGuide.stepsIn(chapters[ci]).size() * STEP_H * s;
        }
        return y;
    }

    /** Row rectangle of a chapter header (ordinal 0..3). */
    public static float[] chapterHeaderRect(int chapterOrdinal, float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        return new float[] {b[0], chapterHeaderY(chapterOrdinal, w, h, s), leftColW(w, h, s), CHAPTER_H * s};
    }

    /** Row rectangle of a step by its journey index (0..12). */
    public static float[] stepRowRect(int stepIndex, float w, float h, float s) {
        List<FieldGuide.Step> steps = FieldGuide.steps();
        int clamped = Math.max(0, Math.min(steps.size() - 1, stepIndex));
        FieldGuide.Step step = steps.get(clamped);
        int chapterOrdinal = step.chapter.ordinal();
        float y = chapterHeaderY(chapterOrdinal, w, h, s) + (CHAPTER_H + CHAPTER_GAP) * s;
        int offset = 0;
        for (FieldGuide.Step st : FieldGuide.stepsIn(step.chapter)) {
            if (st == step) {
                break;
            }
            offset++;
        }
        float[] b = bodyRect(w, h, s);
        return new float[] {b[0], y + offset * STEP_H * s, leftColW(w, h, s), STEP_H * s - 2f * s};
    }

    /** Maps a pointer to a step index (0..12), HIT_CLOSE or HIT_NONE. */
    public static int hitTest(float mx, float my, float w, float h, float s) {
        if (inRect(mx, my, closeButtonRect(w, h, s))) {
            return HIT_CLOSE;
        }
        for (int i = 0; i < FieldGuide.steps().size(); i++) {
            if (inRect(mx, my, stepRowRect(i, w, h, s))) {
                return i;
            }
        }
        return HIT_NONE;
    }

    private static boolean inRect(float x, float y, float[] r) {
        return x >= r[0] && x <= r[0] + r[2] && y >= r[1] && y <= r[1] + r[3];
    }

    /** Total height used by the chapter list at scale {@code s}. */
    public static float listHeight(float s) {
        int steps = FieldGuide.steps().size();
        int chapters = FieldGuide.Chapter.values().length;
        return (chapters * (CHAPTER_H + CHAPTER_GAP) + steps * STEP_H) * s;
    }

    // ------------------------------------------------------------------ drawing

    public static void draw(UiBatch b, FontAtlas bold, FontAtlas font, SandboxWorld world, int playerId,
                            int selectedStep, float w, float h, float s, float mx, float my, boolean hasPointer) {
        float[] p = panelRect(w, h, s);
        int next = FieldGuide.nextIndex(world, playerId);
        boolean complete = FieldGuide.isComplete(world, playerId);
        int total = FieldGuide.steps().size();
        int done = FieldGuide.completedCount(world, playerId);
        boolean[] flags = FieldGuide.doneFlags(world, playerId);
        int sel = Math.max(0, Math.min(total - 1, selectedStep));

        b.rect(0f, 0f, w, h, 0.01f, 0.02f, 0.035f, 0.66f);
        b.rect(p[0], p[1], p[2], p[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.95f);
        b.frame(p[0], p[1], p[2], p[3], 1.6f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.5f);

        // Header: title + progress bar + close.
        bold.draw(b, "FIELD GUIDE  -  FIRST FLIGHT", p[0] + 18f * s, p[1] + 13f * s, 0.42f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        String progressLine = complete ? "ALL " + total + " STEPS COMPLETE" : done + " / " + total + " STEPS COMPLETE";
        font.draw(b, progressLine, p[0] + 18f * s, p[1] + 48f * s, 0.24f * s,
                complete ? Palette.GREEN[0] : Palette.GOLD[0], complete ? Palette.GREEN[1] : Palette.GOLD[1],
                complete ? Palette.GREEN[2] : Palette.GOLD[2], 0.95f);
        float barX = p[0] + 18f * s + 210f * s;
        float barW = Math.min(300f * s, p[2] * 0.34f);
        float barY = p[1] + 52f * s;
        b.rect(barX, barY, barW, 8f * s, 0.08f, 0.12f, 0.16f, 0.95f);
        b.rect(barX, barY, barW * FieldGuide.progress(world, playerId), 8f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        font.draw(b, "F1 / ESC close  |  click or UP/DOWN a step", p[0] + 18f * s, p[1] + 68f * s, 0.19f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        drawCloseButton(b, bold, w, h, s, hasPointer && inRect(mx, my, closeButtonRect(w, h, s)));

        // ---- left column: chapters + steps ----
        int globalIndex = 0;
        for (FieldGuide.Chapter ch : FieldGuide.Chapter.values()) {
            List<FieldGuide.Step> chapterSteps = FieldGuide.stepsIn(ch);
            int chapterDone = 0;
            for (FieldGuide.Step st : chapterSteps) {
                if (FieldGuide.isDone(world, playerId, st)) {
                    chapterDone++;
                }
            }
            float[] hr = chapterHeaderRect(ch.ordinal(), w, h, s);
            boolean chapterActive = next >= 0 && FieldGuide.steps().get(next).chapter == ch;
            bold.draw(b, ch.numeral + "  " + ch.title, hr[0] + 2f * s, hr[1] + 4f * s, 0.23f * s,
                    chapterActive ? Palette.ACCENT[0] : Palette.DIM[0], chapterActive ? Palette.ACCENT[1] : Palette.DIM[1],
                    chapterActive ? Palette.ACCENT[2] : Palette.DIM[2], chapterActive ? 1f : 0.8f);
            font.drawRight(b, chapterDone + "/" + chapterSteps.size(), hr[0] + hr[2] - 6f * s, hr[1] + 5f * s, 0.2f * s,
                    chapterDone == chapterSteps.size() ? Palette.GREEN[0] : Palette.DIM[0],
                    chapterDone == chapterSteps.size() ? Palette.GREEN[1] : Palette.DIM[1],
                    chapterDone == chapterSteps.size() ? Palette.GREEN[2] : Palette.DIM[2], 0.9f);
            for (FieldGuide.Step st : chapterSteps) {
                float[] r = stepRowRect(globalIndex, w, h, s);
                boolean isDone = flags[globalIndex];
                boolean isNext = globalIndex == next;
                boolean isSel = globalIndex == sel;
                boolean hover = hasPointer && inRect(mx, my, r);
                if (isSel || isNext || hover) {
                    b.rect(r[0], r[1], r[2], r[3], isSel ? 0.07f : 0.045f, isSel ? 0.13f : 0.08f, isSel ? 0.16f : 0.1f, 0.92f);
                }
                if (isSel) {
                    b.frame(r[0], r[1], r[2], r[3], 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.85f);
                } else if (isNext) {
                    b.frame(r[0], r[1], r[2], r[3], 1.2f, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.7f);
                }
                // Completion box.
                float bx = r[0] + 8f * s, by = r[1] + (r[3] - 12f * s) * 0.5f, bs = 12f * s;
                if (isDone) {
                    b.rect(bx, by, bs, bs, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.95f);
                    bold.drawCentered(b, "X", bx + bs * 0.5f, by + 1f * s, 0.17f * s, 0.02f, 0.06f, 0.03f, 1f);
                } else {
                    b.frame(bx, by, bs, bs, 1.3f, isNext ? Palette.GOLD[0] : Palette.DIM[0],
                            isNext ? Palette.GOLD[1] : Palette.DIM[1], isNext ? Palette.GOLD[2] : Palette.DIM[2], 0.85f);
                }
                float[] col = isDone ? Palette.DIM : (isNext ? Palette.TEXT : Palette.DIM);
                float alpha = isDone ? 0.82f : (isNext ? 1f : 0.86f);
                bold.draw(b, st.title, bx + bs + 8f * s, r[1] + (r[3] - bold.cellH * 0.215f * s) * 0.5f, 0.215f * s,
                        col[0], col[1], col[2], alpha);
                if (isNext) {
                    font.drawRight(b, "NEXT", r[0] + r[2] - 8f * s, r[1] + (r[3] - font.cellH * 0.18f * s) * 0.5f, 0.18f * s,
                            Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
                } else {
                    font.drawRight(b, st.key, r[0] + r[2] - 8f * s, r[1] + (r[3] - font.cellH * 0.18f * s) * 0.5f, 0.18f * s,
                            Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], isDone ? 0.55f : 0.8f);
                }
                globalIndex++;
            }
        }

        // ---- right column: selected objective ----
        FieldGuide.Step step = FieldGuide.steps().get(sel);
        boolean selDone = flags[sel];
        boolean selNext = sel == next;
        float[] o = objectiveRect(w, h, s);
        b.rect(o[0], o[1], o[2], o[3], 0.025f, 0.045f, 0.065f, 0.92f);
        b.frame(o[0], o[1], o[2], o[3], 1.2f, selNext ? Palette.GOLD[0] : Palette.ACCENT_DIM[0],
                selNext ? Palette.GOLD[1] : Palette.ACCENT_DIM[1], selNext ? Palette.GOLD[2] : Palette.ACCENT_DIM[2], 0.6f);
        float tx = o[0] + 14f * s, ty = o[1] + 12f * s;
        String kicker = selDone ? "COMPLETED" : (selNext ? "NEXT OBJECTIVE" : "UPCOMING OBJECTIVE");
        float[] kcol = selDone ? Palette.GREEN : (selNext ? Palette.GOLD : Palette.ACCENT);
        bold.draw(b, kicker + "  -  CHAPTER " + step.chapter.numeral, tx, ty, 0.2f * s, kcol[0], kcol[1], kcol[2], 0.95f);
        ty += 26f * s;
        for (String line : TextUtil.wrap((t, sc) -> bold.width(t, sc), step.title, 0.31f * s, o[2] - 28f * s)) {
            bold.draw(b, line, tx, ty, 0.31f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
            ty += 28f * s;
        }
        ty += 4f * s;
        for (String line : TextUtil.wrap((t, sc) -> font.width(t, sc), step.hint, 0.215f * s, o[2] - 28f * s)) {
            font.draw(b, line, tx, ty, 0.215f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
            ty += 20f * s;
        }
        // Key chip anchored to the bottom of the objective card.
        float chipY = o[1] + o[3] - 34f * s;
        String keyLabel = "KEY: " + step.key;
        float kw = bold.width(keyLabel, 0.2f * s) + 20f * s;
        b.rect(tx, chipY, kw, 24f * s, 0.08f, 0.06f, 0.02f, 0.95f);
        b.frame(tx, chipY, kw, 24f * s, 1.2f, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.8f);
        bold.draw(b, keyLabel, tx + 10f * s, chipY + 5f * s, 0.2f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
        String stepPos = "STEP " + (sel + 1) + " OF " + total;
        font.drawRight(b, stepPos, o[0] + o[2] - 14f * s, chipY + 6f * s, 0.2f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);

        // ---- right column: controls cheat-sheet ----
        float[] c = controlsRect(w, h, s);
        b.rect(c[0], c[1], c[2], c[3], 0.025f, 0.04f, 0.06f, 0.9f);
        b.frame(c[0], c[1], c[2], c[3], 1f, Palette.ACCENT_DIM[0], Palette.ACCENT_DIM[1], Palette.ACCENT_DIM[2], 0.45f);
        bold.draw(b, "CONTROLS", c[0] + 14f * s, c[1] + 10f * s, 0.24f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        float rowH = 19f * s;
        float ry = c[1] + 36f * s;
        float keyColW = 118f * s;
        float maxY = c[1] + c[3] - 10f * s;
        for (String[] row : CONTROLS) {
            if (ry + rowH > maxY) {
                break;
            }
            bold.draw(b, row[0], c[0] + 14f * s, ry, 0.19f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
            font.draw(b, row[1], c[0] + 14f * s + keyColW, ry, 0.19f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
            ry += rowH;
        }
        if (complete) {
            bold.drawCentered(b, "FIRST FLIGHT COMPLETE - THE FRONTIER IS YOURS", p[0] + p[2] * 0.5f, p[1] + p[3] - 18f * s,
                    0.22f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.95f);
        } else if (world != null && world.players().get(playerId) != null) {
            font.drawCentered(b, "CHAPTER " + FieldGuide.steps().get(Math.max(0, next)).chapter.blurb, p[0] + p[2] * 0.5f,
                    p[1] + p[3] - 18f * s, 0.2f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        }
    }

    private static void drawCloseButton(UiBatch b, FontAtlas bold, float w, float h, float s, boolean hover) {
        float[] r = closeButtonRect(w, h, s);
        b.rect(r[0], r[1], r[2], r[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.9f);
        b.frame(r[0], r[1], r[2], r[3], hover ? 1.8f : 1.2f, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], hover ? 0.95f : 0.7f);
        bold.drawCentered(b, "CLOSE [ESC]", r[0] + r[2] * 0.5f, r[1] + (r[3] - bold.cellH * 0.2f * s) * 0.5f, 0.2f * s,
                Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
    }
}
