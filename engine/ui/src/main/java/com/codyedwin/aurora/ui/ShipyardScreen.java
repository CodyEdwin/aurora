package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.sandbox.Resource;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipModule;
import java.util.List;
import java.util.Locale;

/**
 * Shipyard build-mode overlay: top-down blueprint grid (X across, Z along, one height layer at a
 * time), module palette with resource costs, live derived stats/validation and resource wallet.
 * Geometry helpers are shared with the game input handler so clicking maps 1:1 to what is drawn.
 */
public final class ShipyardScreen {
    public static final int COLS = 11;
    public static final int ROWS = 13;
    public static final int GRID_X0 = -5;
    public static final int GRID_Z0 = -6;
    private static final float CELL_BASE = 34f;

    private ShipyardScreen() {
    }

    /** Grid cell size in backbuffer pixels at scale {@code s}. */
    public static float cellPx(float s) {
        return CELL_BASE * s;
    }

    // ---- left-anchored three-column layout + live 3D hangar bay on the right ----

    /** Grid origin: left column palette (38..276), grid (294..668), stats (690..918), bay (940..w-24). */
    public static float gridX(float w, float s) {
        return 294f * s;
    }

    /** Horizontal centre of the blueprint grid (labels + footer are centred on the working panel). */
    public static float panelCenterX(float s) {
        return 476f * s;
    }

    public static float bayX(float s) {
        return 940f * s;
    }

    public static float bayY(float h, float s) {
        return 84f * s;
    }

    public static float bayW(float w, float s) {
        return Math.max(120f * s, w - bayX(s) - 24f * s);
    }

    public static float bayH(float h, float s) {
        return Math.max(140f * s, h - bayY(h, s) - 88f * s);
    }

    public static float gridY(float h, float s) {
        return h * 0.5f - ROWS * cellPx(s) * 0.5f + 14f * s;
    }

    /**
     * Returns {x, z} blueprint grid coordinates for a pointer position, or null when outside the grid.
     */
    public static int[] cellAt(float mx, float my, float w, float h, float s) {
        float cell = cellPx(s);
        float gx = gridX(w, s);
        float gy = gridY(h, s);
        int col = (int) Math.floor((mx - gx) / cell);
        int row = (int) Math.floor((my - gy) / cell);
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) {
            return null;
        }
        return new int[] {col + GRID_X0, row + GRID_Z0};
    }

    public static float[] moduleColor(ShipModule m) {
        return switch (m) {
            case COCKPIT -> new float[] {0.36f, 0.86f, 0.95f};
            case HULL -> new float[] {0.62f, 0.66f, 0.72f};
            case ENGINE -> new float[] {1.0f, 0.62f, 0.25f};
            case THRUSTER -> new float[] {1.0f, 0.78f, 0.35f};
            case CANNON -> new float[] {1.0f, 0.35f, 0.3f};
            case SHIELD -> new float[] {0.42f, 0.6f, 1.0f};
            case CARGO -> new float[] {0.9f, 0.78f, 0.42f};
            case MINER -> new float[] {0.3f, 0.85f, 0.75f};
            case POWER -> new float[] {0.55f, 0.95f, 0.45f};
        };
    }

    private static String shortName(ShipModule m) {
        return switch (m) {
            case COCKPIT -> "CPT";
            case HULL -> "HUL";
            case ENGINE -> "ENG";
            case THRUSTER -> "THR";
            case CANNON -> "CAN";
            case SHIELD -> "SHD";
            case CARGO -> "CGO";
            case MINER -> "MIN";
            case POWER -> "PWR";
        };
    }

    private static String resourceLabel(Resource r) {
        return switch (r) {
            case COBALT -> "COB";
            case CRYSTAL_CORE -> "CRY";
            case CELL -> "CELL";
            case PLATING -> "PLT";
        };
    }

    /** Draws the full shipyard overlay. Pointer coordinates are in backbuffer pixels (top-left origin). */
    public static void draw(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s, ShipBlueprint bp,
                            Resource.Pool pool, boolean creative, int layer, ShipModule selected, List<String> issues,
                            String status, float mx, float my, boolean hasPointer) {
        // Light dim on the whole frame; the left working panel is opaque enough for readability while
        // the right bay window stays clear so the live 3D parked ship is framed there.
        b.rect(0f, 0f, w, h, 0.01f, 0.02f, 0.035f, 0.24f);
        float ph = h - 40f * s;
        float px = 24f * s, py = 20f * s;
        float bayPx = bayX(s), bayPy = bayY(h, s), bayPw = bayW(w, s), bayPh = bayH(h, s);
        float pw = Math.max(320f * s, bayPx - 12f * s - px);
        b.rect(px, py, pw, ph, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.80f);
        b.frame(px, py, pw, ph, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.4f);
        // Hangar bay window: framed opening over the 3D scene, caption strip at the bottom.
        b.frame(bayPx, bayPy, bayPw, bayPh, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.6f);
        b.rect(bayPx, bayPy + bayPh - 30f * s, bayPw, 30f * s, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.62f);
        float tl = 12f * s;
        b.line(bayPx, bayPy, bayPx + tl, bayPy, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        b.line(bayPx, bayPy + bayPh, bayPx + tl, bayPy + bayPh, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        b.line(bayPx + bayPw, bayPy, bayPx + bayPw - tl, bayPy, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        b.line(bayPx + bayPw, bayPy + bayPh, bayPx + bayPw - tl, bayPy + bayPh, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        bold.draw(b, "HANGAR VIEW", bayPx + 2f * s, bayPy - 26f * s, 0.3f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        font.drawRight(b, bp.moduleCount() > 0 ? "LIVE - EDITS SHOWN AT ONCE" : "PLACE MODULES TO ASSEMBLE", bayPx + bayPw - 2f * s, bayPy - 24f * s, 0.24f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
        font.drawCentered(b, "PARKED ABOVE HELIOS OUTPOST PAD", bayPx + bayPw * 0.5f, bayPy + bayPh - 22f * s, 0.23f * s,
                Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.9f);
        bold.draw(b, "SHIPYARD  |  " + bp.name.toUpperCase(Locale.ROOT), px + 22f * s, py + 14f * s, 0.48f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        String mode = creative ? "CREATIVE - free build" : "SURVIVAL - costs resources";
        font.drawRight(b, mode, px + pw - 14f * s, py + 20f * s, 0.25f * s,
                creative ? Palette.GREEN[0] : Palette.GOLD[0], creative ? Palette.GREEN[1] : Palette.GOLD[1], creative ? Palette.GREEN[2] : Palette.GOLD[2], 0.95f);

        // ---- module palette (left column) ----
        float lx = px + 14f * s;
        float ly = py + 76f * s;
        font.draw(b, "MODULES  (1-9 select)", lx, ly, 0.26f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
        ly += 26f * s;
        ShipModule[] modules = ShipModule.values();
        for (int i = 0; i < modules.length; i++) {
            ShipModule m = modules[i];
            boolean sel = m == selected;
            float itemH = 36f * s;
            b.rect(lx, ly, 238f * s, itemH, sel ? Palette.ACCENT[0] : Palette.PANEL[0], sel ? Palette.ACCENT[1] : Palette.PANEL[1],
                    sel ? Palette.ACCENT[2] : Palette.PANEL[2], sel ? 0.24f : 0.5f);
            b.frame(lx, ly, 238f * s, itemH, 1f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], sel ? 0.9f : 0.2f);
            float[] col = moduleColor(m);
            b.rect(lx + 6f * s, ly + 7f * s, 5f * s, itemH - 14f * s, col[0], col[1], col[2], 1f);
            bold.draw(b, (i + 1) + " " + shortName(m), lx + 18f * s, ly + 5f * s, 0.28f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], sel ? 1f : 0.86f);
            String cost = creative ? "" : costString(m);
            font.drawRight(b, cost, lx + 232f * s, ly + 9f * s, 0.2f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            ly += itemH + 4f * s;
        }
        // Selected module description card.
        float dy = py + ph - 116f * s;
        float[] sc = moduleColor(selected);
        bold.draw(b, selected.displayName, lx, dy, 0.32f * s, sc[0], sc[1], sc[2], 1f);
        font.draw(b, "Mass " + fmt(selected.mass) + "  Thrust " + fmt(selected.thrust), lx, dy + 28f * s, 0.23f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        font.draw(b, "Power " + (selected.power < 0 ? "+" : "") + fmt(selected.power) + "  Hull +" + fmt(selected.hullBonus), lx, dy + 52f * s, 0.23f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        font.draw(b, "Weapon " + fmt(selected.weaponDamage) + " x " + fmt(selected.weaponRate) + "  Cargo " + selected.cargo, lx, dy + 76f * s, 0.23f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);

        // ---- blueprint grid (center) ----
        float cell = cellPx(s);
        float gx = gridX(w, s), gy = gridY(h, s);
        b.rect(gx - 8f * s, gy - 8f * s, COLS * cell + 16f * s, ROWS * cell + 16f * s, 0.02f, 0.035f, 0.05f, 0.92f);
        b.frame(gx - 8f * s, gy - 8f * s, COLS * cell + 16f * s, ROWS * cell + 16f * s, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.5f);
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                float cx = gx + c * cell, cy = gy + r * cell;
                b.rect(cx + 1f, cy + 1f, cell - 2f, cell - 2f, 0.05f, 0.07f, 0.1f, 0.65f);
                b.frame(cx + 1f, cy + 1f, cell - 2f, cell - 2f, 1f, 0.2f, 0.26f, 0.32f, 0.35f);
            }
        }
        // Cell contents at the active layer.
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int bx = c + GRID_X0, bz = r + GRID_Z0;
                ShipModule m = bp.at(bx, layer, bz);
                if (m == null) {
                    continue;
                }
                float cx = gx + c * cell, cy = gy + r * cell;
                float[] col = moduleColor(m);
                b.rect(cx + 3f * s, cy + 3f * s, cell - 6f * s, cell - 6f * s, col[0], col[1], col[2], 0.32f);
                b.frame(cx + 3f * s, cy + 3f * s, cell - 6f * s, cell - 6f * s, 1.5f, col[0], col[1], col[2], 0.95f);
                font.drawCentered(b, shortName(m), cx + cell * 0.5f, cy + cell * 0.5f - font.cellH * 0.24f * s, 0.24f * s, col[0], col[1], col[2], 1f);
            }
        }
        // Ghost preview + hovered cell highlight.
        int[] hover = hasPointer ? cellAt(mx, my, w, h, s) : null;
        if (hover != null) {
            int c = hover[0] - GRID_X0, r = hover[1] - GRID_Z0;
            float cx = gx + c * cell, cy = gy + r * cell;
            boolean occupied = bp.at(hover[0], layer, hover[1]) != null;
            float[] col = occupied ? Palette.RED : moduleColor(selected);
            b.frame(cx + 2f * s, cy + 2f * s, cell - 4f * s, cell - 4f * s, 2f * s, col[0], col[1], col[2], 0.9f);
            if (!occupied) {
                font.drawCentered(b, shortName(selected), cx + cell * 0.5f, cy + cell * 0.5f - font.cellH * 0.24f * s, 0.24f * s, col[0], col[1], col[2], 0.6f);
            }
        }
        // Layer + axis labels.
        float gridCx = gx + COLS * cell * 0.5f;
        bold.drawCentered(b, String.format(Locale.ROOT, "LAYER Y = %d   (Q lower / E raise)", layer), gridCx, gy + ROWS * cell + 16f * s, 0.3f * s,
                Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        font.drawCentered(b, "FORWARD", gridCx, gy - 26f * s, 0.24f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        font.draw(b, "X " + GRID_X0, gx + 2f * s, gy - 24f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
        font.drawRight(b, "X +" + (GRID_X0 + COLS - 1), gx + COLS * cell - 2f * s, gy - 24f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);

        // ---- stats panel (third column, left of the hangar bay) ----
        float rx = 690f * s;
        float ry = py + 76f * s;
        font.draw(b, "PERFORMANCE", rx, ry, 0.26f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
        ry += 28f * s;
        ShipBlueprint.Stats st = bp.stats();
        String[][] rows = {
                {"Modules", String.valueOf(st.modules)},
                {"Mass", fmt(st.mass)},
                {"Top speed", Math.round(st.maxSpeed) + " m/s"},
                {"Boost x", String.format(Locale.ROOT, "%.2f", st.boostMult)},
                {"Turn rate", String.format(Locale.ROOT, "%.0f", st.turnRate)},
                {"Hull", String.format(Locale.ROOT, "%.0f", st.hull)},
                {"Shield", String.format(Locale.ROOT, "%.0f (+%.1f/s)", st.shield, st.shieldRegen)},
                {"Cannons", st.cannons + "  (" + String.format(Locale.ROOT, "%.0f dps", st.dps) + ")"},
                {"Cargo", st.cargo + " units"},
                {"Power", String.format(Locale.ROOT, "%.0f / %.0f", st.powerUsed, st.powerProduced)},
        };
        for (String[] row : rows) {
            font.draw(b, row[0], rx, ry, 0.25f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
            font.drawRight(b, row[1], rx + 228f * s, ry, 0.25f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
            ry += 24f * s;
        }
        float margin = st.powerMargin;
        font.draw(b, "Margin", rx, ry, 0.25f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
        font.drawRight(b, String.format(Locale.ROOT, "%+.0f", margin), rx + 228f * s, ry, 0.25f * s,
                margin < 0f ? Palette.RED[0] : Palette.GREEN[0], margin < 0f ? Palette.RED[1] : Palette.GREEN[1], margin < 0f ? Palette.RED[2] : Palette.GREEN[2], 1f);
        ry += 34f * s;
        // Wallet.
        font.draw(b, "RESOURCES", rx, ry, 0.26f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
        ry += 26f * s;
        if (creative) {
            font.draw(b, "Unlimited (creative mode)", rx, ry, 0.25f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.9f);
        } else if (pool != null) {
            for (int i = 0; i < Resource.values().length; i++) {
                Resource r = Resource.values()[i];
                font.draw(b, resourceLabel(r), rx + (i % 2) * 118f * s, ry + (i / 2) * 24f * s, 0.25f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
                font.drawRight(b, String.valueOf(pool.count(r)), rx + 100f * s + (i % 2) * 118f * s, ry + (i / 2) * 24f * s, 0.25f * s,
                        Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
            }
        }
        // Validation issues / flight readiness.
        float vy = py + ph - 128f * s;
        if (issues == null || issues.isEmpty()) {
            bold.draw(b, "FLIGHT READY", rx, vy, 0.3f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 1f);
        } else {
            bold.draw(b, "INCOMPLETE", rx, vy, 0.3f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 1f);
            for (int i = 0; i < Math.min(issues.size(), 3); i++) {
                font.draw(b, "- " + issues.get(i), rx, vy + 24f * s + i * 20f * s, 0.21f * s, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.95f);
            }
        }
        if (status != null && !status.isEmpty()) {
            font.drawCentered(b, status, w * 0.5f, py + ph - 28f * s, 0.27f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
        } else {
            font.drawCentered(b, "LMB place module  |  RMB click remove (refund)  |  1-9 select  |  Q/E layer  |  B or ESC close",
                    w * 0.5f, py + ph - 28f * s, 0.25f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.88f);
        }
    }

    private static String costString(ShipModule m) {
        StringBuilder sb = new StringBuilder();
        for (Resource r : Resource.values()) {
            int c = m.cost(r);
            if (c <= 0) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(resourceLabel(r)).append(' ').append(c);
        }
        return sb.toString();
    }

    private static String fmt(float v) {
        if (Math.abs(v - Math.round(v)) < 0.05f) {
            return String.valueOf(Math.round(v));
        }
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
