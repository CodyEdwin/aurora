package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.Recipe;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.ShipModule;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * FIELD FABRICATOR / crafting & building screen for the v0.5-v0.9 progression. Five tabs
 * (SURVIVAL → COMPONENTS → SHIP KITS → GOODS → STRUCTURES) list the recipe chain; selecting a recipe shows
 * flavour, inputs with have/need counts and exactly what blocks it, with one big CRAFT button and a
 * PLACE button for crafted structures. All geometry lives in static helpers so keyboard, mouse and
 * touch input share one source of truth.
 */
public final class CraftingScreen {
    public static final Recipe.Tab[] TABS = Recipe.Tab.values();

    /** Hit ids returned by {@link #hitTest}: rows are 0..n-1, buttons/tabs are the constants below. */
    public static final int HIT_NONE = -1;
    public static final int HIT_CRAFT = 100;
    public static final int HIT_PLACE = 101;
    public static final int HIT_CLOSE = 102;
    public static final int HIT_TAB_BASE = 200;

    private CraftingScreen() {
    }

    // ------------------------------------------------------------------ geometry

    public static float panelX() {
        return 24f;
    }

    public static float panelY() {
        return 72f;
    }

    /** Header CLOSE button (top-right): a visible touch way out of the Field Fabricator. */
    public static float[] closeButtonRect(float w, float h, float s) {
        return new float[] {w - 116f * s, 10f * s, 82f * s, 30f * s};
    }

    public static float tabX(int index, float s) {
        return 36f * s + index * 180f * s;
    }

    public static float tabY(float s) {
        return 82f * s;
    }

    public static float tabW(float s) {
        return 172f * s;
    }

    public static float tabH(float s) {
        return 34f * s;
    }

    public static float rowX(float s) {
        return 40f * s;
    }

    public static float rowW(float s) {
        return 552f * s;
    }

    public static float rowH(float s) {
        return 45f * s;
    }

    public static float rowGap(float s) {
        return 4f * s;
    }

    public static float rowTop(int index, float s) {
        return 126f * s + index * (rowH(s) + rowGap(s));
    }

    public static float detailX(float s) {
        return 616f * s;
    }

    public static float detailW(float w, float s) {
        return Math.max(260f * s, w - detailX(s) - 36f * s);
    }

    public static float detailY(float s) {
        return 126f * s;
    }

    public static float detailH(float h, float s) {
        return Math.max(200f * s, h - detailY(s) - 88f * s);
    }

    public static float[] craftButtonRect(float w, float h, float s) {
        float dw = detailW(w, s);
        return new float[] {detailX(s) + dw - 16f * s - 256f * s, detailY(s) + detailH(h, s) - 16f * s - 48f * s,
                256f * s, 48f * s};
    }

    public static float[] placeButtonRect(float w, float h, float s) {
        float[] c = craftButtonRect(w, h, s);
        return new float[] {c[0] - 12f * s - 176f * s, c[1], 176f * s, 48f * s};
    }

    public static int tabAt(float mx, float my, float w, float h, float s) {
        for (int i = 0; i < TABS.length; i++) {
            float x = tabX(i, s), y = tabY(s);
            if (mx >= x && mx <= x + tabW(s) && my >= y && my <= y + tabH(s)) {
                return i;
            }
        }
        return -1;
    }

    /** Recipe row index for a pointer position within a tab of {@code count} recipes, or -1. */
    public static int recipeAt(float mx, float my, float w, float h, float s, int count) {
        if (mx < rowX(s) || mx > rowX(s) + rowW(s)) {
            return -1;
        }
        for (int i = 0; i < count; i++) {
            float y = rowTop(i, s);
            if (my >= y && my <= y + rowH(s)) {
                return i;
            }
        }
        return -1;
    }

    public static boolean inRect(float mx, float my, float[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    public static int hitTest(float mx, float my, float w, float h, float s, int count) {
        if (inRect(mx, my, closeButtonRect(w, h, s))) {
            return HIT_CLOSE;
        }
        int tab = tabAt(mx, my, w, h, s);
        if (tab >= 0) {
            return HIT_TAB_BASE + tab;
        }
        int row = recipeAt(mx, my, w, h, s, count);
        if (row >= 0) {
            return row;
        }
        if (inRect(mx, my, craftButtonRect(w, h, s))) {
            return HIT_CRAFT;
        }
        if (inRect(mx, my, placeButtonRect(w, h, s))) {
            return HIT_PLACE;
        }
        return HIT_NONE;
    }

    // ------------------------------------------------------------------ helpers

    public static float[] categoryColor(Item item) {
        return switch (item.category) {
            case RAW -> new float[] {0.95f, 0.72f, 0.35f};
            case REFINED -> new float[] {0.55f, 0.82f, 1.0f};
            case COMPONENT -> new float[] {0.65f, 0.9f, 0.6f};
            case SHIP_KIT -> new float[] {0.42f, 0.86f, 0.95f};
            case GOODS -> new float[] {0.95f, 0.86f, 0.45f};
            case CONTRABAND -> new float[] {0.95f, 0.42f, 0.62f};
            case STRUCTURE -> new float[] {1.0f, 0.55f, 0.42f};
        };
    }

    /** One-word status shown on each recipe row. */
    public static String rowStatus(SandboxWorld world, int playerId, Recipe r) {
        if (world == null) {
            return "";
        }
        String block = world.recipeBlockReason(playerId, r);
        if (block == null) {
            return "READY";
        }
        if (block.startsWith("LOCKED")) {
            return "LOCKED";
        }
        if (block.startsWith("NEEDS")) {
            return "NEEDS FABRICATOR";
        }
        return "MISSING";
    }

    /** Whether the PLACE button should be enabled for the selected recipe. */
    public static boolean canPlace(SandboxWorld world, int playerId, Recipe r) {
        if (world == null || r == null || !r.isPlaceable()) {
            return false;
        }
        SandboxWorld.Player p = world.players().get(playerId);
        return p != null && p.countItem(r.output) > 0;
    }

    // ------------------------------------------------------------------ drawing

    /**
     * Draws the full crafting/building overlay. Pointer coordinates are in backbuffer pixels
     * (top-left origin); {@code selected} indexes into the active tab's recipe list.
     */
    public static void draw(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s, SandboxWorld world,
                            int playerId, int tabIndex, int selected, String status, float mx, float my, boolean hasPointer) {
        SandboxWorld.Player me = world != null ? world.players().get(playerId) : null;
        if (world == null || me == null) {
            return;
        }
        tabIndex = Math.max(0, Math.min(TABS.length - 1, tabIndex));
        List<Recipe> list = Recipe.inTab(TABS[tabIndex]);
        selected = Math.max(0, Math.min(list.size() - 1, selected));
        Recipe sel = list.get(selected);
        boolean creative = world.creative;
        float px = panelX() * s, py = panelY() * s, pw = w - 48f * s, ph = h - 72f * s - 72f * s;
        float dx = detailX(s), dy = detailY(s), dw = detailW(w, s), dh = detailH(h, s);

        // Backdrop + panels.
        b.rect(0f, 0f, w, h, 0.01f, 0.02f, 0.035f, 0.38f);
        b.rect(px, py, pw, ph, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.88f);
        b.frame(px, py, pw, ph, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.42f);
        b.rect(dx, dy, dw, dh, 0.02f, 0.035f, 0.05f, 0.9f);
        b.frame(dx, dy, dw, dh, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.45f);

        // Header.
        bold.draw(b, "FIELD FABRICATOR", 34f * s, 12f * s, 0.5f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        font.draw(b, "Gather raw nodes around the outpost [E], craft one recipe after another, then build.", 36f * s, 48f * s, 0.25f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.92f);
        bold.drawRight(b, creative ? "CREATIVE - FREE CRAFTING" : "SURVIVAL - CRAFTED FROM SCRATCH", w - 132f * s, 16f * s, 0.28f * s,
                creative ? Palette.GREEN[0] : Palette.GOLD[0], creative ? Palette.GREEN[1] : Palette.GOLD[1],
                creative ? Palette.GREEN[2] : Palette.GOLD[2], 0.95f);
        boolean fab = creative || world.hasStructure(com.codyedwin.aurora.sandbox.StructureType.FABRICATOR);
        font.drawRight(b, fab ? "FIELD FABRICATOR ONLINE" : "FIELD FABRICATOR NOT PLACED", w - 132f * s, 48f * s, 0.24f * s,
                fab ? Palette.GREEN[0] : Palette.AMBER[0], fab ? Palette.GREEN[1] : Palette.AMBER[1], fab ? Palette.GREEN[2] : Palette.AMBER[2], 0.9f);
        float[] cb = closeButtonRect(w, h, s);
        boolean closeHover = hasPointer && inRect(mx, my, cb);
        b.rect(cb[0], cb[1], cb[2], cb[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.9f);
        b.frame(cb[0], cb[1], cb[2], cb[3], closeHover ? 1.8f : 1.2f, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2],
                closeHover ? 0.95f : 0.7f);
        bold.drawCentered(b, "CLOSE [C]", cb[0] + cb[2] * 0.5f, cb[1] + (cb[3] - bold.cellH * 0.2f * s) * 0.5f, 0.2f * s,
                Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);

        // Tabs.
        for (int i = 0; i < TABS.length; i++) {
            float tx = tabX(i, s), ty = tabY(s);
            boolean active = i == tabIndex;
            b.rect(tx, ty, tabW(s), tabH(s), active ? Palette.ACCENT[0] : Palette.PANEL[0], active ? Palette.ACCENT[1] : Palette.PANEL[1],
                    active ? Palette.ACCENT[2] : Palette.PANEL[2], active ? 0.26f : 0.62f);
            b.frame(tx, ty, tabW(s), tabH(s), active ? 2f : 1.2f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], active ? 0.95f : 0.3f);
            bold.drawCentered(b, TABS[i].label + "  " + Recipe.inTab(TABS[i]).size(), tx + tabW(s) * 0.5f, ty + 7f * s, 0.27f * s,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], active ? 1f : 0.78f);
        }

        // Hover highlight.
        if (hasPointer) {
            int hoverRow = recipeAt(mx, my, w, h, s, list.size());
            if (hoverRow >= 0 && hoverRow != selected) {
                b.frame(rowX(s), rowTop(hoverRow, s), rowW(s), rowH(s), 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.5f);
            }
        }
        // Recipe rows.
        for (int i = 0; i < list.size(); i++) {
            Recipe r = list.get(i);
            float ry = rowTop(i, s);
            boolean isSel = i == selected;
            float[] col = categoryColor(r.output);
            boolean locked = !world.recipeUnlocked(playerId, r);
            b.rect(rowX(s), ry, rowW(s), rowH(s), isSel ? col[0] * 0.2f : 0.04f, isSel ? col[1] * 0.2f : 0.06f,
                    isSel ? col[2] * 0.2f : 0.085f, isSel ? 0.95f : 0.72f);
            b.frame(rowX(s), ry, rowW(s), rowH(s), isSel ? 2f : 1f, col[0], col[1], col[2], isSel ? 0.95f : 0.22f);
            b.rect(rowX(s) + 5f * s, ry + 7f * s, 5f * s, rowH(s) - 14f * s, col[0], col[1], col[2], locked ? 0.35f : 1f);
            bold.draw(b, (isSel ? "> " : "  ") + r.name, rowX(s) + 18f * s, ry + (rowH(s) - bold.cellH * 0.3f * s) * 0.5f, 0.3f * s,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], locked ? 0.5f : (isSel ? 1f : 0.88f));
            String st = rowStatus(world, playerId, r);
            float[] stCol = switch (st) {
                case "READY" -> Palette.GREEN;
                case "LOCKED" -> Palette.DIM;
                default -> Palette.AMBER;
            };
            String owned = r.outputCount > 1 ? "  (x" + r.outputCount + ")" : "";
            bold.drawRight(b, st + owned, rowX(s) + rowW(s) - 12f * s, ry + 12f * s, 0.22f * s, stCol[0], stCol[1], stCol[2],
                    st.equals("READY") ? 0.95f : 0.72f);
            font.drawRight(b, "have " + me.countItem(r.output), rowX(s) + rowW(s) - 12f * s, ry + 29f * s, 0.18f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
        }
        // List footer tip.
        font.draw(b, "Q / E or TAB switches tab   |   W / S selects recipe", rowX(s) + 4f * s, py + ph - 34f * s, 0.22f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.78f);

        // ---- detail pane ----
        float cx0 = dx + 18f * s;
        float cw = dw - 36f * s;
        float cy = dy + 14f * s;
        float[] sc = categoryColor(sel.output);
        bold.draw(b, sel.name.toUpperCase(Locale.ROOT), cx0, cy, 0.46f * s, sc[0], sc[1], sc[2], 1f);
        cy += 40f * s;
        String where = sel.station == Recipe.Station.HAND ? "HAND-CRAFTED" : "FIELD FABRICATOR RECIPE";
        font.draw(b, where + "  |  " + sel.output.category.name().replace('_', ' ') + "  |  owned " + me.countItem(sel.output), cx0, cy, 0.23f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        cy += 28f * s;
        b.rect(cx0, cy, cw, 1f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.3f);
        cy += 12f * s;
        List<String> flavour = TextUtil.wrap(font::width, sel.flavour, 0.27f * s, cw);
        for (String line : flavour) {
            font.draw(b, line, cx0, cy, 0.27f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
            cy += 25f * s;
        }
        cy += 12f * s;
        // Inputs column.
        bold.draw(b, "NEEDS", cx0, cy, 0.25f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        cy += 26f * s;
        for (Map.Entry<Item, Integer> en : sel.inputs.entrySet()) {
            int have = me.countItem(en.getKey());
            boolean ok = creative || have >= en.getValue();
            float[] ic = categoryColor(en.getKey());
            b.rect(cx0, cy + 3f * s, 4f * s, 16f * s, ic[0], ic[1], ic[2], 0.9f);
            font.draw(b, en.getKey().displayName, cx0 + 12f * s, cy, 0.24f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
            font.drawRight(b, String.format(Locale.ROOT, "%d / %d", have, en.getValue()), cx0 + cw, cy, 0.24f * s,
                    ok ? Palette.GREEN[0] : Palette.AMBER[0], ok ? Palette.GREEN[1] : Palette.AMBER[1], ok ? Palette.GREEN[2] : Palette.AMBER[2], 0.95f);
            cy += 23f * s;
        }
        cy += 8f * s;
        bold.draw(b, "GIVES", cx0, cy, 0.25f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        cy += 26f * s;
        font.draw(b, sel.outputCount + " x " + sel.output.displayName, cx0, cy, 0.27f * s, sc[0], sc[1], sc[2], 1f);
        // Unlock info for locked recipes.
        if (!world.recipeUnlocked(playerId, sel)) {
            cy += 26f * s;
            font.draw(b, "Unlocks after: " + prereqNames(sel), cx0, cy, 0.22f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.9f);
        }
        if (sel.isPlaceable()) {
            cy += 26f * s;
            font.draw(b, "Place with P (or the PLACE button) - set up ~3 m ahead of you.", cx0, cy, 0.22f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        }

        // Blocker / hint box above the buttons.
        String block = world.recipeBlockReason(playerId, sel);
        float infoY = dy + dh - 112f * s;
        b.rect(cx0 - 6f * s, infoY, cw + 12f * s, 38f * s, block == null ? 0.04f : 0.1f, block == null ? 0.07f : 0.075f, 0.04f, 0.8f);
        b.frame(cx0 - 6f * s, infoY, cw + 12f * s, 38f * s, 1f, block == null ? Palette.GREEN[0] : Palette.AMBER[0],
                block == null ? Palette.GREEN[1] : Palette.AMBER[1], block == null ? Palette.GREEN[2] : Palette.AMBER[2], 0.5f);
        String hint = block == null
                ? (creative ? "READY - crafting is free in creative mode" : "READY TO CRAFT - press ENTER or click CRAFT")
                : block;
        bold.drawCentered(b, hint, cx0 + cw * 0.5f, infoY + 11f * s, 0.24f * s,
                block == null ? Palette.GREEN[0] : Palette.AMBER[0], block == null ? Palette.GREEN[1] : Palette.AMBER[1],
                block == null ? Palette.GREEN[2] : Palette.AMBER[2], 0.95f);

        // Buttons.
        float[] pr = placeButtonRect(w, h, s);
        boolean placeOk = canPlace(world, playerId, sel);
        drawButton(b, bold, pr, "PLACE  [P]", placeOk, true, s);
        float[] cr = craftButtonRect(w, h, s);
        boolean craftOk = world.canCraft(playerId, sel);
        drawButton(b, bold, cr, creative ? "CRAFT FREE  [ENTER]" : "CRAFT  [ENTER]", craftOk, craftOk, s);

        // Footer status / hint.
        if (status != null && !status.isEmpty()) {
            bold.drawCentered(b, status, w * 0.5f, h - 52f * s, 0.27f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.98f);
        }
        font.drawCentered(b, "W/S select  |  A/D or TAB tab  |  ENTER / click CRAFT  |  P / click PLACE  |  C or ESC close",
                w * 0.5f, h - 28f * s, 0.24f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.88f);
    }

    private static void drawButton(UiBatch b, FontAtlas bold, float[] r, String label, boolean enabled, boolean accent, float s) {
        float[] col = accent ? (enabled ? Palette.GREEN : Palette.DIM) : (enabled ? Palette.GOLD : Palette.DIM);
        float fill = enabled ? (accent ? 0.22f : 0.16f) : 0.05f;
        b.rect(r[0], r[1], r[2], r[3], col[0] * fill, col[1] * fill, col[2] * fill, enabled ? 0.9f : 0.5f);
        b.frame(r[0], r[1], r[2], r[3], enabled ? 2f : 1.2f, col[0], col[1], col[2], enabled ? 0.95f : 0.4f);
        float ts = label.length() > 18 ? 0.25f * s : 0.29f * s;
        bold.drawCentered(b, label, r[0] + r[2] * 0.5f, r[1] + (r[3] - bold.cellH * ts) * 0.5f, ts,
                enabled ? col[0] : Palette.DIM[0], enabled ? col[1] : Palette.DIM[1], enabled ? col[2] : Palette.DIM[2], enabled ? 1f : 0.7f);
    }

    private static String prereqNames(Recipe r) {
        StringBuilder sb = new StringBuilder();
        for (String pre : r.prerequisites) {
            Recipe p = Recipe.byId(pre);
            if (p == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(p.name);
        }
        return sb.length() == 0 ? "nothing" : sb.toString();
    }

    /** Small inventory text for the HUD: the first few owned items in declaration order. */
    public static String inventorySummary(SandboxWorld.Player p, int maxEntries) {
        if (p == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Item it : Item.values()) {
            int n = p.countItem(it);
            if (n <= 0) {
                continue;
            }
            if (shown >= maxEntries) {
                sb.append("  +").append("more");
                break;
            }
            if (sb.length() > 0) {
                sb.append("  ");
            }
            sb.append(it.shortName.toUpperCase(Locale.ROOT)).append(' ').append(n);
            shown++;
        }
        return sb.length() == 0 ? "NO SUPPLIES - GATHER RAW NODES [E]" : sb.toString();
    }

    /** First unowned kit recipe hint for the HUD / onboarding. */
    public static String nextGoal(SandboxWorld world, int playerId) {
        if (world == null) {
            return "";
        }
        SandboxWorld.Player p = world.players().get(playerId);
        if (p == null) {
            return "";
        }
        if (!world.creative && !world.hasStructure(com.codyedwin.aurora.sandbox.StructureType.STARBASE_CORE)) {
            // Point at the first recipe in the chain that has not been crafted yet.
            for (Recipe r : Recipe.ALL) {
                if (!p.crafted.contains(r.id)) {
                    return "NEXT: " + r.name.toUpperCase(Locale.ROOT);
                }
            }
        }
        for (ShipModule m : ShipyardScreen.SYSTEMS) {
            if (world.installedCount(playerId, m) < SandboxWorld.maxInstallable(m)) {
                return "SHIP: install " + ShipyardScreen.title(m);
            }
        }
        return "";
    }
}
