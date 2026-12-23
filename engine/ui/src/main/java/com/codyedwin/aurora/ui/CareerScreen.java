package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.sandbox.Background;
import com.codyedwin.aurora.sandbox.CareerState;
import com.codyedwin.aurora.sandbox.Contract;
import com.codyedwin.aurora.sandbox.ContractBoard;
import com.codyedwin.aurora.sandbox.ContractType;
import com.codyedwin.aurora.sandbox.CrewMember;
import com.codyedwin.aurora.sandbox.CrewStation;
import com.codyedwin.aurora.sandbox.Faction;
import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.Market;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipModule;
import com.codyedwin.aurora.sandbox.Skill;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v0.9 Paths &amp; Paychecks overlay: six tabs (BACKGROUND, CONTRACTS, CREW, MARKET, CAREER, FLEET)
 * with one shared geometry/input model for keyboard, mouse and touch. Every value shown comes from
 * the host-authoritative {@link SandboxWorld}; actions are submitted as host-validated commands by
 * the game layer. Geometry helpers are static and resolution-aware (tested at 1280x720, 1604x720
 * and 1920x1080).
 */
public final class CareerScreen {
    public static final int TAB_BACKGROUND = 0;
    public static final int TAB_CONTRACTS = 1;
    public static final int TAB_CREW = 2;
    public static final int TAB_MARKET = 3;
    public static final int TAB_CAREER = 4;
    /** v1.0 fleet roster: owned hulls with an active marker and a host-validated SWITCH action. */
    public static final int TAB_FLEET = 5;
    public static final int TAB_COUNT = 6;
    public static final String[] TAB_LABELS = {"BACKGROUND", "CONTRACTS", "CREW", "MARKET", "CAREER", "FLEET"};

    public static final int HIT_NONE = -1;
    public static final int HIT_CLOSE = 90;        // header CLOSE button (touch friendly)
    public static final int HIT_ROW_BASE = 0;      // 0..39 list row index
    public static final int HIT_ACTION_BASE = 100; // 100 + row*10 + index (row 0 bottom, 1 above)
    public static final int MAX_ROWS = 40;

    private CareerScreen() {
    }

    // ------------------------------------------------------------------ geometry

    public static float[] panelRect(float w, float h, float s) {
        float pw = Math.max(640f * s, Math.min(w - 24f * s, 1260f * s));
        float ph = Math.max(420f * s, Math.min(h - 16f * s, 700f * s));
        return new float[] {(w - pw) * 0.5f, (h - ph) * 0.5f, pw, ph};
    }

    /** Header CLOSE button (top-right): gives touch players a visible way out of the overlay. */
    public static float[] closeButtonRect(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {p[0] + p[2] - 106f * s, p[1] + 10f * s, 92f * s, 28f * s};
    }

    public static float[] tabRect(int index, float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        float gap = 6f * s;
        float tw = (p[2] - 32f * s - gap * (TAB_COUNT - 1)) / TAB_COUNT;
        return new float[] {p[0] + 16f * s + index * (tw + gap), p[1] + 58f * s, tw, 30f * s};
    }

    public static int tabAt(float mx, float my, float w, float h, float s) {
        for (int i = 0; i < TAB_COUNT; i++) {
            float[] r = tabRect(i, w, h, s);
            if (inRect(mx, my, r)) {
                return i;
            }
        }
        return -1;
    }

    public static float[] bodyRect(float w, float h, float s) {
        float[] p = panelRect(w, h, s);
        return new float[] {p[0] + 16f * s, p[1] + 98f * s, p[2] - 32f * s, p[3] - 98f * s - 16f * s};
    }

    public static float leftColW(float w, float h, float s) {
        return bodyRect(w, h, s)[2] * 0.44f;
    }

    public static float rightColX(float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        return b[0] + leftColW(w, h, s) + 12f * s;
    }

    public static float rightColW(float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        return b[2] - leftColW(w, h, s) - 12f * s;
    }

    // ---- background tab ----

    public static float[] backgroundGrid(float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        float gw = b[2] * 0.60f;
        return new float[] {b[0], b[1], gw, b[3]};
    }

    public static float[] backgroundCardRect(int index, float w, float h, float s) {
        float[] g = backgroundGrid(w, h, s);
        float gap = 8f * s;
        float cw = (g[2] - gap) * 0.5f;
        float ch = (g[3] - gap * 2f) / 3f;
        int col = index % 2, row = index / 2;
        return new float[] {g[0] + col * (cw + gap), g[1] + row * (ch + gap), cw, ch};
    }

    public static float[] backgroundDetailRect(float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        float[] g = backgroundGrid(w, h, s);
        return new float[] {g[0] + g[2] + 12f * s, b[1], b[2] - g[2] - 12f * s, b[3]};
    }

    // ---- list tabs (contracts / crew / market) ----

    public static float listRowH(int tab, float s) {
        return (tab == TAB_MARKET ? 54f : 36f) * s;
    }

    public static float listRowGap(float s) {
        return 4f * s;
    }

    public static float[] rowRect(int tab, int index, float w, float h, float s) {
        if (tab == TAB_BACKGROUND) {
            return backgroundCardRect(index, w, h, s);
        }
        float[] b = bodyRect(w, h, s);
        float rh = listRowH(tab, s);
        return new float[] {b[0], b[1] + index * (rh + listRowGap(s)), leftColW(w, h, s), rh};
    }

    public static float[] detailRect(float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        return new float[] {rightColX(w, h, s), b[1], rightColW(w, h, s), b[3]};
    }

    /**
     * Action button rectangle. Row 0 sits on the bottom of the right column, row 1 directly above it.
     * {@code count} buttons fill the right column width evenly.
     */
    public static float[] actionRect(int row, int index, int count, float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        float gap = 6f * s;
        float bw = (rightColW(w, h, s) - gap * (count - 1)) / count;
        float bh = 34f * s;
        float y = b[1] + b[3] - (row + 1) * (bh + 8f * s) + 2f * s;
        return new float[] {rightColX(w, h, s) + index * (bw + gap), y, bw, bh};
    }

    // ---- career tab (factions + skills) ----

    public static float[] factionCardRect(int index, float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        float half = (b[2] - 12f * s) * 0.5f;
        float gap = 8f * s;
        float ch = (b[3] - gap * 2f) / 3f;
        return new float[] {b[0], b[1] + index * (ch + gap), half, ch};
    }

    public static float[] skillRowRect(int index, float w, float h, float s) {
        float[] b = bodyRect(w, h, s);
        float half = (b[2] - 12f * s) * 0.5f;
        float rh = (b[3] - 28f * s) / Skill.values().length;
        return new float[] {b[0] + half + 12f * s, b[1] + 28f * s + index * rh, half, rh - 4f * s};
    }

    // ------------------------------------------------------------------ dynamic row lists

    /** Current contract rows: active contracts first, then the board's open offers. */
    public static List<Contract> contractRows(SandboxWorld world, int playerId) {
        List<Contract> out = new ArrayList<>();
        SandboxWorld.Player p = world != null ? world.players().get(playerId) : null;
        if (p == null) {
            return out;
        }
        out.addAll(p.career.contracts().values());
        for (Contract offer : world.contractOffers(playerId)) {
            if (!p.career.contracts().containsKey(offer.id)) {
                out.add(offer);
            }
        }
        return out;
    }

    public static List<CrewMember> crewRows(SandboxWorld world, int playerId) {
        List<CrewMember> out = new ArrayList<>();
        SandboxWorld.Player p = world != null ? world.players().get(playerId) : null;
        if (p == null) {
            return out;
        }
        out.addAll(p.career.crew().values());
        out.addAll(world.crewOffers(playerId));
        return out;
    }

    /** v1.0 fleet rows: every hull the player owns, ordered by ship id. */
    public static List<SandboxWorld.Ship> fleetRows(SandboxWorld world, int playerId) {
        return world == null ? new ArrayList<>() : world.ownedShips(playerId);
    }

    /** True when this hull is the player's currently selected vessel. */
    public static boolean isActiveShip(SandboxWorld world, int playerId, SandboxWorld.Ship ship) {
        if (world == null || ship == null) {
            return false;
        }
        SandboxWorld.Ship active = world.playerShip(playerId);
        return active != null && active.id == ship.id;
    }

    /** Compact module tally for fleet rows and the ship detail card (e.g. "COCKPIT ENGINE POWERx2"). */
    public static String moduleSummary(SandboxWorld.Ship ship) {
        if (ship == null) {
            return "";
        }
        java.util.EnumMap<ShipModule, Integer> counts = new java.util.EnumMap<>(ShipModule.class);
        for (ShipModule m : ship.blueprint.cells().values()) {
            counts.merge(m, 1, Integer::sum);
        }
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<ShipModule, Integer> en : counts.entrySet()) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(shipModuleLabel(en.getKey()));
            if (en.getValue() > 1) {
                sb.append('x').append(en.getValue());
            }
        }
        return sb.length() == 0 ? "EMPTY HULL" : sb.toString();
    }

    private static String shipModuleLabel(ShipModule m) {
        return switch (m) {
            case COCKPIT -> "COCKPIT";
            case HULL -> "HULL";
            case ENGINE -> "ENGINE";
            case POWER -> "POWER";
            case THRUSTER -> "THRUSTER";
            case SHIELD -> "SHIELD";
            case CANNON -> "CANNON";
            case CARGO -> "CARGO";
            case MINER -> "MINER";
            case GRAV -> "GRAV";
            case SHIELD_CARGO -> "SHIELD-HOLD";
        };
    }

    public static int rowCount(SandboxWorld world, int playerId, int tab) {
        return switch (tab) {
            case TAB_BACKGROUND -> Background.values().length;
            case TAB_CONTRACTS -> contractRows(world, playerId).size();
            case TAB_CREW -> crewRows(world, playerId).size();
            case TAB_MARKET -> Market.tradeable().length;
            case TAB_FLEET -> fleetRows(world, playerId).size();
            default -> 0;
        };
    }

    /** Hit test for list rows and action buttons (tabs are resolved separately via {@link #tabAt}). */
    public static int hitTest(float mx, float my, float w, float h, float s, SandboxWorld world, int playerId, int tab) {
        if (inRect(mx, my, closeButtonRect(w, h, s))) {
            return HIT_CLOSE;
        }
        int rows = rowCount(world, playerId, tab);
        for (int i = 0; i < rows && i < MAX_ROWS; i++) {
            if (inRect(mx, my, rowRect(tab, i, w, h, s))) {
                return HIT_ROW_BASE + i;
            }
        }
        int[][] actions = actionCounts(world, playerId, tab);
        for (int row = 0; row < actions.length; row++) {
            for (int i = 0; i < actions[row].length; i++) {
                if (actions[row][i] > 0 && inRect(mx, my, actionRect(row, i, actions[row][i], w, h, s))) {
                    return HIT_ACTION_BASE + row * 10 + i;
                }
            }
        }
        return HIT_NONE;
    }

    /** Number of buttons per action row for a tab (0 = no row). [row0 bottom, row1 above]. */
    public static int[][] actionCounts(SandboxWorld world, int playerId, int tab) {
        return switch (tab) {
            case TAB_BACKGROUND -> new int[][] {{1}, {0}};
            case TAB_CONTRACTS -> new int[][] {{4}, {2}};
            case TAB_CREW -> new int[][] {{5}, {2}};
            case TAB_MARKET -> new int[][] {{4}, {0}};
            case TAB_FLEET -> new int[][] {{1}, {0}};
            default -> new int[][] {{0}, {0}};
        };
    }

    public static boolean inRect(float mx, float my, float[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    /** Clamps the selection for the tab against the current row count. */
    public static int clampSelection(SandboxWorld world, int playerId, int tab, int selected) {
        int n = rowCount(world, playerId, tab);
        return n <= 0 ? 0 : Math.max(0, Math.min(n - 1, selected));
    }

    // ------------------------------------------------------------------ copy helpers

    public static String title(SandboxWorld world, int playerId, int tab) {
        String bg = "";
        SandboxWorld.Player p = world != null ? world.players().get(playerId) : null;
        if (p != null) {
            bg = p.career.backgroundChosen ? p.career.background.displayName.toUpperCase(Locale.ROOT) : "CHOOSE YOUR PATH";
        }
        return switch (tab) {
            case TAB_BACKGROUND -> p != null && p.career.backgroundChosen ? "BACKGROUND  -  " + bg : "CHOOSE YOUR BACKGROUND";
            case TAB_CONTRACTS -> "CONTRACT BOARD  -  ROTATES IN " + ContractBoard.rotationCountdown(world != null ? world.worldTime : 0f);
            case TAB_CREW -> "CREW ROSTER  -  HIRE & ASSIGN STATIONS";
            case TAB_MARKET -> "OUTPOST MARKET  -  BUY LOW, SELL HIGH, FENCE QUIETLY";
            case TAB_FLEET -> "FLEET  -  YOUR HULLS (SWITCH ACTIVE VESSEL)";
            default -> "CAREER  -  FACTIONS & SKILLS";
        };
    }

    /** Compact one-line HUD summary (credits, background, active contract, smuggling risk). */
    public static String hudLine(SandboxWorld world, int playerId, int maxChars) {
        SandboxWorld.Player p = world != null ? world.players().get(playerId) : null;
        if (p == null) {
            return "";
        }
        CareerState c = p.career;
        StringBuilder sb = new StringBuilder();
        if (!c.backgroundChosen) {
            sb.append("CHOOSE BACKGROUND [U]");
        } else {
            sb.append("CR ").append(c.credits).append("  |  ").append(c.background.displayName.toUpperCase(Locale.ROOT));
        }
        int used = world.tradeCargoUsed(p);
        sb.append("  |  CARGO ").append(used).append('/').append(world.cargoCapacity(playerId));
        int units = world.contrabandUnits(p);
        if (units > 0) {
            sb.append(String.format(Locale.ROOT, "  |  CONTRABAND %d  RISK %d%%", units,
                    Math.round(world.inspectionChance(playerId) * 100f)));
        } else if (c.surveyData > 0) {
            sb.append("  |  SURVEY DATA ").append(c.surveyData);
        }
        for (Contract ct : c.contracts().values()) {
            sb.append("  |  ").append(ct.title).append(' ').append(ct.progressLabel());
            break;
        }
        String line = sb.toString();
        if (maxChars > 0 && line.length() > maxChars) {
            line = line.substring(0, Math.max(0, maxChars - 3)) + "...";
        }
        return line;
    }

    // ------------------------------------------------------------------ drawing

    /**
     * Draws the full overlay. {@code selected} is the row index for the active tab.
     */
    public static void draw(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                            SandboxWorld world, int playerId, int tab, int selected, String status,
                            float mx, float my, boolean hasPointer) {
        SandboxWorld.Player me = world != null ? world.players().get(playerId) : null;
        if (me == null) {
            return;
        }
        tab = Math.max(0, Math.min(TAB_COUNT - 1, tab));
        selected = clampSelection(world, playerId, tab, selected);
        float[] p = panelRect(w, h, s);
        CareerState c = me.career;

        // Backdrop + panel.
        b.rect(0f, 0f, w, h, 0.01f, 0.02f, 0.035f, 0.62f);
        b.rect(p[0], p[1], p[2], p[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.94f);
        b.frame(p[0], p[1], p[2], p[3], 1.6f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.45f);

        // Header.
        String header = title(world, playerId, tab);
        bold.draw(b, header, p[0] + 18f * s, p[1] + 10f * s, 0.42f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        String wallet = String.format(Locale.ROOT, "CR %d  |  %s  |  SURVEY DATA %d  |  WAGES %d cr/min",
                c.credits, c.backgroundChosen ? c.background.displayName : "UNCHOSEN", c.surveyData, c.wagesDue());
        float headerRight = p[0] + p[2] - 124f * s;
        font.drawRight(b, wallet, headerRight, p[1] + 18f * s, 0.24f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        font.drawRight(b, "TAB / A-D switch  |  W-S select  |  ESC close", headerRight, p[1] + 38f * s, 0.19f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
        // Tappable CLOSE button (top-right) so touch players never need the system Back key.
        float[] cb = closeButtonRect(w, h, s);
        boolean closeHover = hasPointer && inRect(mx, my, cb);
        b.rect(cb[0], cb[1], cb[2], cb[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.9f);
        b.frame(cb[0], cb[1], cb[2], cb[3], closeHover ? 1.8f : 1.2f, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2],
                closeHover ? 0.95f : 0.7f);
        bold.drawCentered(b, "CLOSE [ESC]", cb[0] + cb[2] * 0.5f, cb[1] + (cb[3] - bold.cellH * 0.2f * s) * 0.5f, 0.2f * s,
                Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);

        // Tabs.
        for (int i = 0; i < TAB_COUNT; i++) {
            float[] r = tabRect(i, w, h, s);
            boolean active = i == tab;
            boolean hover = hasPointer && inRect(mx, my, r);
            float[] col = active ? Palette.ACCENT : (hover ? Palette.TEXT : Palette.DIM);
            b.rect(r[0], r[1], r[2], r[3], active ? 0.07f : 0.035f, active ? 0.14f : 0.05f, active ? 0.17f : 0.07f, 0.92f);
            b.frame(r[0], r[1], r[2], r[3], active ? 1.8f : 1f, col[0], col[1], col[2], active ? 0.95f : 0.4f);
            bold.drawCentered(b, TAB_LABELS[i], r[0] + r[2] * 0.5f, r[1] + (r[3] - bold.cellH * 0.22f * s) * 0.5f,
                    0.22f * s, col[0], col[1], col[2], active ? 1f : 0.85f);
        }

        switch (tab) {
            case TAB_BACKGROUND -> drawBackground(b, bold, font, w, h, s, world, playerId, selected, hasPointer, mx, my, p);
            case TAB_CONTRACTS -> drawContracts(b, bold, font, w, h, s, world, playerId, selected, mx, my, hasPointer, p);
            case TAB_CREW -> drawCrew(b, bold, font, w, h, s, world, playerId, selected, mx, my, hasPointer, p);
            case TAB_MARKET -> drawMarket(b, bold, font, w, h, s, world, playerId, selected, mx, my, hasPointer, p);
            case TAB_FLEET -> drawFleet(b, bold, font, w, h, s, world, playerId, selected, mx, my, hasPointer, p);
            default -> drawCareer(b, bold, font, w, h, s, world, playerId, p);
        }

        if (status != null && !status.isEmpty()) {
            font.draw(b, status, p[0] + 18f * s, p[1] + p[3] - 26f * s, 0.22f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        }
    }

    private static void drawBackground(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                                       SandboxWorld world, int playerId, int selected, boolean hasPointer, float mx, float my,
                                       float[] p) {
        SandboxWorld.Player me = world.players().get(playerId);
        CareerState c = me.career;
        Background[] all = Background.values();
        for (int i = 0; i < all.length; i++) {
            Background bg = all[i];
            float[] r = backgroundCardRect(i, w, h, s);
            boolean sel = i == selected;
            boolean current = c.backgroundChosen && c.background == bg;
            boolean hover = hasPointer && inRect(mx, my, r);
            float[] col = current ? Palette.GREEN : (sel ? Palette.ACCENT : Palette.DIM);
            b.rect(r[0], r[1], r[2], r[3], sel ? 0.06f : 0.03f, sel ? 0.11f : 0.045f, sel ? 0.14f : 0.065f, 0.94f);
            b.frame(r[0], r[1], r[2], r[3], sel || hover ? 1.8f : 1f, col[0], col[1], col[2], sel ? 0.95f : 0.4f);
            float tx = r[0] + 12f * s, ty = r[1] + 10f * s;
            bold.draw(b, bg.displayName.toUpperCase(Locale.ROOT), tx, ty, 0.31f * s, col[0], col[1], col[2], 1f);
            if (current) {
                bold.drawRight(b, "ACTIVE", r[0] + r[2] - 10f * s, ty + 4f * s, 0.2f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.95f);
            }
            font.draw(b, "TRAIT: " + bg.traitName, tx, ty + 28f * s, 0.2f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
            font.draw(b, "CR " + bg.startingCredits + "  |  +" + bg.startingSkillXp(Skill.COMBAT) + " combat  +"
                    + bg.startingSkillXp(Skill.TRADE) + " trade  +" + bg.startingSkillXp(Skill.SURVEY) + " survey", tx, ty + 50f * s,
                    0.18f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.88f);
            List<String> lines = TextUtil.wrap((t, sc) -> font.width(t, sc), bg.tagline, 0.19f * s, r[2] - 24f * s);
            for (int li = 0; li < Math.min(2, lines.size()); li++) {
                font.draw(b, lines.get(li), tx, ty + 74f * s + li * 18f * s, 0.19f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            }
        }
        // Detail panel for the selected background.
        float[] d = backgroundDetailRect(w, h, s);
        b.rect(d[0], d[1], d[2], d[3], 0.025f, 0.04f, 0.06f, 0.9f);
        b.frame(d[0], d[1], d[2], d[3], 1f, Palette.ACCENT_DIM[0], Palette.ACCENT_DIM[1], Palette.ACCENT_DIM[2], 0.5f);
        Background sel = all[Math.max(0, Math.min(all.length - 1, selected))];
        float tx = d[0] + 14f * s, ty = d[1] + 12f * s;
        bold.draw(b, sel.displayName.toUpperCase(Locale.ROOT), tx, ty, 0.34f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        ty += 34f * s;
        font.draw(b, "TRAIT: " + sel.traitName, tx, ty, 0.23f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        ty += 26f * s;
        for (String line : TextUtil.wrap((t, sc) -> font.width(t, sc), sel.summary, 0.21f * s, d[2] - 28f * s)) {
            font.draw(b, line, tx, ty, 0.21f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
            ty += 21f * s;
        }
        ty += 8f * s;
        font.draw(b, "STARTING PACKAGE", tx, ty, 0.21f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        ty += 22f * s;
        StringBuilder kit = new StringBuilder();
        kit.append("CR ").append(sel.startingCredits);
        for (java.util.Map.Entry<Item, Integer> en : sel.startingItems().entrySet()) {
            kit.append("  |  ").append(en.getValue()).append(' ').append(en.getKey().shortName);
        }
        for (String line : TextUtil.wrap((t, sc) -> font.width(t, sc), kit.toString(), 0.2f * s, d[2] - 28f * s)) {
            font.draw(b, line, tx, ty, 0.2f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.92f);
            ty += 20f * s;
        }
        ty += 6f * s;
        String rep = String.format(Locale.ROOT, "REP  AUTHORITY %+d  |  TRADERS %+d  |  SYNDICATE %+d",
                sel.startingRep(Faction.HELIOS_AUTHORITY), sel.startingRep(Faction.FREE_TRADERS), sel.startingRep(Faction.BLACKWAKE));
        font.draw(b, rep, tx, ty, 0.19f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.88f);
        ty += 22f * s;
        font.draw(b, "Survey data: " + sel.startingSurveyData + "  |  Active skill: " + skillHeadline(sel), tx, ty, 0.19f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);

        float[] btn = actionRect(0, 0, 1, w, h, s);
        boolean chosen = c.backgroundChosen;
        drawButton(b, bold, btn, chosen ? (c.background == sel ? "PATH ALREADY CHOSEN" : "PATH LOCKED - ALREADY CHOSEN") : "CHOOSE THIS PATH  [ENTER]",
                !chosen, hasPointer && inRect(mx, my, btn));
    }

    private static String skillHeadline(Background bg) {
        Skill best = Skill.COMBAT;
        int bestXp = -1;
        for (Skill sk : Skill.values()) {
            if (bg.startingSkillXp(sk) > bestXp) {
                bestXp = bg.startingSkillXp(sk);
                best = sk;
            }
        }
        return best.displayName + " (+" + Math.max(0, bestXp) + " XP)";
    }

    private static void drawContracts(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                                      SandboxWorld world, int playerId, int selected, float mx, float my,
                                      boolean hasPointer, float[] p) {
        SandboxWorld.Player me = world.players().get(playerId);
        List<Contract> rows = contractRows(world, playerId);
        for (int i = 0; i < rows.size(); i++) {
            Contract ct = rows.get(i);
            float[] r = rowRect(TAB_CONTRACTS, i, w, h, s);
            boolean sel = i == selected;
            boolean hover = hasPointer && inRect(mx, my, r);
            boolean active = ct.status == Contract.Status.ACTIVE;
            boolean complete = active && ct.isComplete();
            float[] col = complete ? Palette.GREEN : (active ? Palette.GOLD : Palette.ACCENT);
            b.rect(r[0], r[1], r[2], r[3], sel ? 0.06f : 0.03f, sel ? 0.10f : 0.045f, sel ? 0.13f : 0.06f, 0.92f);
            b.frame(r[0], r[1], r[2], r[3], sel || hover ? 1.8f : 1f, col[0], col[1], col[2], sel ? 0.95f : 0.32f);
            String tag = complete ? "[DONE]" : (active ? "[ACTIVE]" : "[OPEN]");
            bold.draw(b, tag, r[0] + 8f * s, r[1] + 7f * s, 0.2f * s, col[0], col[1], col[2], 0.95f);
            bold.draw(b, ct.type.displayName.toUpperCase(Locale.ROOT), r[0] + 78f * s, r[1] + 7f * s, 0.2f * s,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
            if (active) {
                font.drawRight(b, ct.progressLabel(), r[0] + r[2] - 8f * s, r[1] + 8f * s, 0.2f * s, col[0], col[1], col[2], 0.95f);
            } else {
                font.drawRight(b, ct.rewardCredits + " cr", r[0] + r[2] - 8f * s, r[1] + 8f * s, 0.2f * s,
                        Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.92f);
            }
            font.draw(b, trim(ct.title, 34), r[0] + 146f * s, r[1] + 9f * s, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        }
        if (rows.isEmpty()) {
            font.draw(b, "No contracts posted.", p[0] + 18f * s, p[1] + 112f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        }
        // Detail panel.
        float[] d = detailRect(w, h, s);
        b.rect(d[0], d[1], d[2], d[3], 0.025f, 0.04f, 0.06f, 0.9f);
        b.frame(d[0], d[1], d[2], d[3], 1f, Palette.ACCENT_DIM[0], Palette.ACCENT_DIM[1], Palette.ACCENT_DIM[2], 0.5f);
        float tx = d[0] + 14f * s, ty = d[1] + 12f * s;
        if (rows.isEmpty()) {
            return;
        }
        Contract ct = rows.get(Math.max(0, Math.min(rows.size() - 1, selected)));
        boolean active = ct.status == Contract.Status.ACTIVE;
        boolean complete = active && ct.isComplete();
        String block = active ? null : world.contractBlockReason(playerId, ct.id);
        bold.draw(b, ct.title.toUpperCase(Locale.ROOT), tx, ty, 0.29f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        ty += 28f * s;
        String meta = ct.type.displayName.toUpperCase(Locale.ROOT) + "  |  " + ct.faction.displayName.toUpperCase(Locale.ROOT)
                + "  |  " + ct.faction.tier(me.career.rep(ct.faction)).label;
        font.draw(b, meta, tx, ty, 0.2f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        ty += 24f * s;
        for (String line : TextUtil.wrap((t, sc) -> font.width(t, sc), ct.description, 0.21f * s, d[2] - 28f * s)) {
            font.draw(b, line, tx, ty, 0.21f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.94f);
            ty += 21f * s;
        }
        ty += 6f * s;
        String reward = "REWARD  " + ct.rewardCredits + " cr  |  +" + ct.rewardRep + " " + ct.faction.shortName + " rep"
                + (ct.rewardItem != null ? "  |  " + ct.rewardItemCount + "x " + ct.rewardItem.shortName : "");
        font.draw(b, reward, tx, ty, 0.2f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        ty += 26f * s;
        // Progress bar.
        float frac = ct.targetCount <= 0 ? 0f : Math.min(1f, ct.progress / (float) ct.targetCount);
        b.rect(tx, ty, d[2] - 28f * s, 10f * s, 0.08f, 0.11f, 0.15f, 0.9f);
        b.rect(tx, ty, (d[2] - 28f * s) * frac, 10f * s, complete ? Palette.GREEN[0] : Palette.ACCENT[0],
                complete ? Palette.GREEN[1] : Palette.ACCENT[1], complete ? Palette.GREEN[2] : Palette.ACCENT[2], 0.95f);
        font.draw(b, "PROGRESS " + ct.progressLabel() + (complete ? "  -  READY TO CLAIM" : ""), tx, ty + 14f * s, 0.2f * s,
                complete ? Palette.GREEN[0] : Palette.TEXT[0], complete ? Palette.GREEN[1] : Palette.TEXT[1],
                complete ? Palette.GREEN[2] : Palette.TEXT[2], 0.92f);
        ty += 40f * s;
        String stateLine = active ? (complete ? "Contract complete - claim your reward." : "In progress - complete the objective, then claim.")
                : (block != null ? block : "Available - accept to add it to your contract log (max 3).");
        float[] scol = block != null && !active ? Palette.AMBER : (complete ? Palette.GREEN : Palette.DIM);
        font.draw(b, stateLine, tx, ty, 0.2f * s, scol[0], scol[1], scol[2], 0.92f);

        // Action row 1: primary + abandon.
        float[] primary = actionRect(1, 0, 2, w, h, s);
        float[] abandon = actionRect(1, 1, 2, w, h, s);
        drawButton(b, bold, primary, complete ? "CLAIM REWARD [ENTER]" : (active ? "IN PROGRESS" : "ACCEPT [ENTER]"),
                complete || (!active && block == null), hasPointer && inRect(mx, my, primary));
        drawButton(b, bold, abandon, "ABANDON [R]", active, hasPointer && inRect(mx, my, abandon));
        // Action row 0: world actions.
        String[] quick = {"SURVEY [Z]", "BOUNTY [B]", "UPGRADE [O]", "CHECKPOINT [P]"};
        for (int i = 0; i < quick.length; i++) {
            float[] r = actionRect(0, i, 4, w, h, s);
            drawButton(b, bold, r, quick[i], true, hasPointer && inRect(mx, my, r));
        }
    }

    private static void drawCrew(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                                 SandboxWorld world, int playerId, int selected, float mx, float my,
                                 boolean hasPointer, float[] p) {
        SandboxWorld.Player me = world.players().get(playerId);
        int rosterCount = me.career.crew().size();
        List<CrewMember> rows = crewRows(world, playerId);
        for (int i = 0; i < rows.size(); i++) {
            CrewMember cm = rows.get(i);
            boolean offer = cm.id < 0;
            float[] r = rowRect(TAB_CREW, i, w, h, s);
            boolean sel = i == selected;
            boolean hover = hasPointer && inRect(mx, my, r);
            float[] col = offer ? Palette.ACCENT : Palette.GOLD;
            b.rect(r[0], r[1], r[2], r[3], sel ? 0.06f : 0.03f, sel ? 0.10f : 0.045f, sel ? 0.13f : 0.06f, 0.92f);
            b.frame(r[0], r[1], r[2], r[3], sel || hover ? 1.8f : 1f, col[0], col[1], col[2], sel ? 0.95f : 0.32f);
            bold.draw(b, offer ? "[OFFER]" : "[CREW]", r[0] + 8f * s, r[1] + 7f * s, 0.2f * s, col[0], col[1], col[2], 0.95f);
            bold.draw(b, trim(cm.name, 18), r[0] + 84f * s, r[1] + 7f * s, 0.21f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
            font.draw(b, "Lv" + cm.rankLabel() + "  " + (offer ? "hire " + cm.hireCost + " cr" : cm.station.displayName),
                    r[0] + 222f * s, r[1] + 9f * s, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.88f);
            font.drawRight(b, offer ? cm.wage + " cr/min" : "wage " + cm.wage, r[0] + r[2] - 8f * s, r[1] + 9f * s, 0.18f * s,
                    Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.88f);
        }
        float[] d = detailRect(w, h, s);
        b.rect(d[0], d[1], d[2], d[3], 0.025f, 0.04f, 0.06f, 0.9f);
        b.frame(d[0], d[1], d[2], d[3], 1f, Palette.ACCENT_DIM[0], Palette.ACCENT_DIM[1], Palette.ACCENT_DIM[2], 0.5f);
        float tx = d[0] + 14f * s, ty = d[1] + 12f * s;
        if (rows.isEmpty()) {
            return;
        }
        CrewMember cm = rows.get(Math.max(0, Math.min(rows.size() - 1, selected)));
        boolean offer = cm.id < 0;
        bold.draw(b, cm.name.toUpperCase(Locale.ROOT) + "  -  " + (offer ? "RECRUIT" : cm.station.displayName.toUpperCase(Locale.ROOT)),
                tx, ty, 0.29f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        ty += 30f * s;
        font.draw(b, "LEVEL " + cm.rankLabel() + "  |  WAGE " + Math.round(cm.wage * me.career.background.wageMult)
                + " cr/min  |  ROSTER " + rosterCount + "/" + world.maxCrew(playerId), tx, ty, 0.21f * s,
                Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        ty += 28f * s;
        String station = offer ? "Assign after hiring: hire cost " + cm.hireCost + " cr (background/colonist traits give no hire discount)."
                : cm.station.bonusLine + " - " + cm.station.flavour;
        for (String line : TextUtil.wrap((t, sc) -> font.width(t, sc), station, 0.21f * s, d[2] - 28f * s)) {
            font.draw(b, line, tx, ty, 0.21f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.94f);
            ty += 20f * s;
        }
        ty += 6f * s;
        font.draw(b, "TEAM BONUSES", tx, ty, 0.21f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.92f);
        ty += 22f * s;
        CareerState c = me.career;
        String[] team = {
                "Gun damage x" + String.format(Locale.ROOT, "%.2f", c.gunnerDamageMult()),
                "Outpost output x" + String.format(Locale.ROOT, "%.2f", c.engineerProductionMult()),
                "Cargo +" + c.quartermasterCargoBonus() + "  |  Sell x" + String.format(Locale.ROOT, "%.2f", c.quartermasterSellMult()),
                "Survey data sale x" + String.format(Locale.ROOT, "%.2f", c.surveyorSellMult())
        };
        for (String line : team) {
            font.draw(b, line, tx, ty, 0.2f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
            ty += 20f * s;
        }
        if (ty + 20f * s < d[1] + d[3] - 100f * s) {
            font.draw(b, "Wages are paid every 60 s; unpaid crew walk out.", tx, ty, 0.19f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        }
        // Station buttons (row 0) and hire/fire (row 1).
        CrewStation[] stations = CrewStation.values();
        for (int i = 0; i < stations.length; i++) {
            float[] r = actionRect(0, i, stations.length, w, h, s);
            boolean activeStation = !offer && cm.station == stations[i];
            drawButton(b, bold, r, stations[i].displayName.toUpperCase(Locale.ROOT) + " [" + i + "]", !offer || i == 0,
                    hasPointer && inRect(mx, my, r), activeStation);
        }
        if (offer) {
            float[] hire = actionRect(1, 0, 2, w, h, s);
            boolean canHire = world.players().containsKey(playerId) && me.career.credits >= cm.hireCost
                    && me.career.crew().size() < world.maxCrew(playerId);
            drawButton(b, bold, hire, "HIRE  " + cm.hireCost + " CR [ENTER]", canHire, hasPointer && inRect(mx, my, hire));
            float[] fire = actionRect(1, 1, 2, w, h, s);
            drawButton(b, bold, fire, "FIRE [F]", false, false);
        } else {
            float[] hire = actionRect(1, 0, 2, w, h, s);
            drawButton(b, bold, hire, "ON PAYROLL", false, false);
            float[] fire = actionRect(1, 1, 2, w, h, s);
            drawButton(b, bold, fire, "FIRE [F]", true, hasPointer && inRect(mx, my, fire));
        }
    }

    private static void drawMarket(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                                   SandboxWorld world, int playerId, int selected, float mx, float my,
                                   boolean hasPointer, float[] p) {
        SandboxWorld.Player me = world.players().get(playerId);
        Item[] goods = Market.tradeable();
        for (int i = 0; i < goods.length; i++) {
            Item it = goods[i];
            boolean contraband = Market.isContraband(it);
            float[] r = rowRect(TAB_MARKET, i, w, h, s);
            boolean sel = i == selected;
            boolean hover = hasPointer && inRect(mx, my, r);
            float[] col = contraband ? Palette.RED : Palette.ACCENT;
            b.rect(r[0], r[1], r[2], r[3], sel ? 0.06f : 0.03f, sel ? 0.10f : 0.045f, sel ? 0.13f : 0.06f, 0.92f);
            b.frame(r[0], r[1], r[2], r[3], sel || hover ? 1.8f : 1f, col[0], col[1], col[2], sel ? 0.95f : 0.32f);
            bold.draw(b, it.displayName.toUpperCase(Locale.ROOT), r[0] + 10f * s, r[1] + 7f * s, 0.24f * s, col[0], col[1], col[2], 0.96f);
            bold.drawRight(b, "x" + me.countItem(it), r[0] + r[2] - 10f * s, r[1] + 7f * s, 0.22f * s,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
            int buy = Market.buyPrice(world, playerId, me.systemId, me.planetId, it);
            int sell = Market.sellPrice(world, playerId, me.systemId, me.planetId, it);
            int fence = Market.fencePrice(world, playerId, me.systemId, me.planetId, it);
            String line = contraband
                    ? "ILLEGAL  |  FENCE " + fence + " cr  |  base " + Market.basePrice(it)
                    : "BUY " + buy + " cr  |  SELL " + sell + " cr  |  FENCE " + fence + " cr";
            font.draw(b, line, r[0] + 10f * s, r[1] + 31f * s, 0.2f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        }
        float[] d = detailRect(w, h, s);
        b.rect(d[0], d[1], d[2], d[3], 0.025f, 0.04f, 0.06f, 0.9f);
        b.frame(d[0], d[1], d[2], d[3], 1f, Palette.ACCENT_DIM[0], Palette.ACCENT_DIM[1], Palette.ACCENT_DIM[2], 0.5f);
        float tx = d[0] + 14f * s, ty = d[1] + 12f * s;
        Item it = goods[Math.max(0, Math.min(goods.length - 1, selected))];
        boolean contraband = Market.isContraband(it);
        bold.draw(b, it.displayName.toUpperCase(Locale.ROOT), tx, ty, 0.3f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        ty += 30f * s;
        for (String line : TextUtil.wrap((t, sc) -> font.width(t, sc), it.flavour, 0.21f * s, d[2] - 28f * s)) {
            font.draw(b, line, tx, ty, 0.21f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.94f);
            ty += 21f * s;
        }
        ty += 8f * s;
        String where = String.format(Locale.ROOT, "AT %s / %s  |  LOCATION FACTOR %.2fx",
                world.universe().system(me.systemId) != null ? world.universe().system(me.systemId).name : "?",
                world.planetOf(me) != null ? world.planetOf(me).name : "?",
                Market.locationFactor(world.seed, me.systemId, me.planetId, it));
        font.draw(b, where, tx, ty, 0.2f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.92f);
        ty += 24f * s;
        String prices = String.format(Locale.ROOT, "BUY %d  |  SELL %d  |  FENCE %d  |  BASE %d",
                Market.buyPrice(world, playerId, me.systemId, me.planetId, it),
                Market.sellPrice(world, playerId, me.systemId, me.planetId, it),
                Market.fencePrice(world, playerId, me.systemId, me.planetId, it), Market.basePrice(it));
        font.draw(b, prices, tx, ty, 0.2f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
        ty += 26f * s;
        String cargo = "CARGO " + world.tradeCargoUsed(me) + "/" + world.cargoCapacity(playerId)
                + "  |  CREDITS " + me.career.credits + "  |  SURVEY DATA " + me.career.surveyData
                + " (" + Market.surveyDataPrice(world, playerId) + " cr each)";
        font.draw(b, cargo, tx, ty, 0.2f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
        ty += 26f * s;
        CareerState.ScanResult scan = me.career.lastScanResult;
        float[] scanCol = scan == CareerState.ScanResult.CAUGHT ? Palette.RED
                : (scan == CareerState.ScanResult.PASSED ? Palette.GREEN : Palette.DIM);
        String scanLine = "CHECKPOINT: " + scan.name()
                + (me.career.lastScanMessage.isEmpty() ? "" : "  -  " + me.career.lastScanMessage);
        List<String> scanLines = TextUtil.wrap((t, sc) -> font.width(t, sc), scanLine, 0.19f * s, d[2] - 28f * s);
        for (int i = 0; i < Math.min(2, scanLines.size()); i++) {
            font.draw(b, scanLines.get(i), tx, ty, 0.19f * s, scanCol[0], scanCol[1], scanCol[2], 0.95f);
            ty += 18f * s;
        }
        ty += 4f * s;
        float risk = world.inspectionChance(playerId);
        font.draw(b, contraband
                        ? String.format(Locale.ROOT, "CONTRABAND: risky past checkpoints (current risk %d%%). Fence it on the black market.", Math.round(risk * 100f))
                        : "Legal freight. Buy low at one settlement and sell high at another.",
                tx, ty, 0.19f * s, contraband ? Palette.AMBER[0] : Palette.DIM[0], contraband ? Palette.AMBER[1] : Palette.DIM[1],
                contraband ? Palette.AMBER[2] : Palette.DIM[2], 0.9f);

        String[] labels = {"BUY 1 [B]", "SELL 1 [ENTER]", "FENCE 1 [F]", "SELL SURVEY [Y]"};
        for (int i = 0; i < labels.length; i++) {
            float[] r = actionRect(0, i, 4, w, h, s);
            boolean enabled = switch (i) {
                case 0 -> !contraband && world.tradeCargoUsed(me) < world.cargoCapacity(playerId)
                        && me.career.credits >= Market.buyPrice(world, playerId, me.systemId, me.planetId, it);
                case 1 -> !contraband && me.countItem(it) > 0;
                case 2 -> me.countItem(it) > 0;
                default -> me.career.surveyData > 0;
            };
            drawButton(b, bold, r, labels[i], enabled, hasPointer && inRect(mx, my, r));
        }
    }

    /** v1.0 fleet tab: owned hulls, active marker, stats and the host-validated SWITCH action. */
    private static void drawFleet(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                                  SandboxWorld world, int playerId, int selected, float mx, float my,
                                  boolean hasPointer, float[] p) {
        List<SandboxWorld.Ship> ships = fleetRows(world, playerId);
        for (int i = 0; i < ships.size(); i++) {
            SandboxWorld.Ship sh = ships.get(i);
            boolean active = isActiveShip(world, playerId, sh);
            float[] r = rowRect(TAB_FLEET, i, w, h, s);
            boolean sel = i == selected;
            boolean hover = hasPointer && inRect(mx, my, r);
            float[] col = active ? Palette.GREEN : Palette.ACCENT;
            b.rect(r[0], r[1], r[2], r[3], sel ? 0.06f : 0.03f, sel ? 0.10f : 0.045f, sel ? 0.13f : 0.06f, 0.92f);
            b.frame(r[0], r[1], r[2], r[3], sel || hover ? 1.8f : 1f, col[0], col[1], col[2], sel ? 0.95f : 0.32f);
            bold.draw(b, active ? "[ACTIVE]" : "[HULL]", r[0] + 8f * s, r[1] + 6f * s, 0.21f * s, col[0], col[1], col[2], 0.95f);
            bold.draw(b, trim(sh.blueprint.name.toUpperCase(Locale.ROOT), 16), r[0] + 88f * s, r[1] + 6f * s, 0.22f * s,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
            font.draw(b, (sh.inOrbit ? "IN ORBIT" : "PARKED") + "  #" + sh.id, r[0] + 236f * s, r[1] + 8f * s, 0.19f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            font.drawRight(b, sh.blueprint.moduleCount() + " mods", r[0] + r[2] - 8f * s, r[1] + 8f * s, 0.19f * s,
                    Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.9f);
        }
        float[] d = detailRect(w, h, s);
        b.rect(d[0], d[1], d[2], d[3], 0.025f, 0.04f, 0.06f, 0.9f);
        b.frame(d[0], d[1], d[2], d[3], 1f, Palette.ACCENT_DIM[0], Palette.ACCENT_DIM[1], Palette.ACCENT_DIM[2], 0.5f);
        float tx = d[0] + 14f * s, ty = d[1] + 12f * s;
        if (ships.isEmpty()) {
            bold.draw(b, "NO HULLS YET", tx, ty, 0.3f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
            ty += 32f * s;
            for (String line : TextUtil.wrap((t, sc) -> font.width(t, sc),
                    "Craft ship kits at the Field Fabricator [C], then assemble a hull at STARBASE SHIPWORKS [B]. "
                            + "Disable a raider in orbit and commandeer it to grow your fleet.", 0.21f * s, d[2] - 28f * s)) {
                font.draw(b, line, tx, ty, 0.21f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.94f);
                ty += 20f * s;
            }
            return;
        }
        SandboxWorld.Ship sh = ships.get(Math.max(0, Math.min(ships.size() - 1, selected)));
        boolean active = isActiveShip(world, playerId, sh);
        float[] col = active ? Palette.GREEN : Palette.ACCENT;
        bold.draw(b, trim(sh.blueprint.name.toUpperCase(Locale.ROOT), 26) + (active ? "  -  ACTIVE VESSEL" : "  -  OWNED HULL"),
                tx, ty, 0.3f * s, col[0], col[1], col[2], 1f);
        ty += 34f * s;
        ShipBlueprint.Stats st = sh.blueprint.stats();
        String stats = String.format(Locale.ROOT, "HULL %.0f  |  SHIELD %.0f  |  SPEED %.0f m/s  |  DPS %.0f  |  CARGO %d  |  JUMP %.0f ly",
                st.hull, st.shield, st.maxSpeed, st.dps, st.cargo, st.jumpRangeLy);
        font.draw(b, stats, tx, ty, 0.21f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        ty += 28f * s;
        font.draw(b, "MODULES " + sh.blueprint.moduleCount() + "/" + ShipBlueprint.MAX_MODULES + "  |  "
                + (sh.blueprint.isValid() ? "FLIGHT READY" : "NOT FLIGHT READY") + "  |  FLEET " + ships.size(),
                tx, ty, 0.21f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
        ty += 26f * s;
        for (String line : TextUtil.wrap((t, sc) -> font.width(t, sc), moduleSummary(sh), 0.22f * s, d[2] - 28f * s)) {
            font.draw(b, line, tx, ty, 0.22f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.94f);
            ty += 22f * s;
        }
        ty += 10f * s;
        String where = active
                ? "Active vessel: STARBASE SHIPWORKS outfits this hull, the pad launches it and orbit flies it."
                : (sh.inOrbit
                ? "In orbit right now. Switching in flight relaunches it beside your current ship; the old hull stays parked."
                : "Parked. Switching changes which hull you launch, upgrade and fly.");
        for (String line : TextUtil.wrap((t, sc) -> font.width(t, sc), where, 0.23f * s, d[2] - 28f * s)) {
            font.draw(b, line, tx, ty, 0.23f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
            ty += 22f * s;
        }
        String block = active ? null : world.switchShipBlockReason(playerId, sh.id);
        if (block != null) {
            ty += 8f * s;
            for (String line : TextUtil.wrap((t, sc) -> font.width(t, sc), "CANNOT SWITCH: " + block.toUpperCase(Locale.ROOT),
                    0.22f * s, d[2] - 28f * s)) {
                font.draw(b, line, tx, ty, 0.22f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
                ty += 21f * s;
            }
        }
        float[] btn = actionRect(0, 0, 1, w, h, s);
        drawButton(b, bold, btn, active ? "ACTIVE VESSEL" : "SWITCH VESSEL [ENTER]", !active && block == null,
                hasPointer && inRect(mx, my, btn), active);
    }

    private static void drawCareer(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                                   SandboxWorld world, int playerId, float[] p) {
        SandboxWorld.Player me = world.players().get(playerId);
        CareerState c = me.career;
        Faction[] factions = Faction.values();
        for (int i = 0; i < factions.length; i++) {
            Faction f = factions[i];
            float[] r = factionCardRect(i, w, h, s);
            int rep = c.rep(f);
            Faction.Tier tier = Faction.tier(rep);
            float[] col = tier == Faction.Tier.HOSTILE ? Palette.RED
                    : (tier == Faction.Tier.WARY ? Palette.AMBER
                    : (tier.ordinal() >= Faction.Tier.RESPECTED.ordinal() ? Palette.GREEN : Palette.ACCENT));
            b.rect(r[0], r[1], r[2], r[3], 0.03f, 0.05f, 0.07f, 0.9f);
            b.frame(r[0], r[1], r[2], r[3], 1.2f, col[0], col[1], col[2], 0.55f);
            float tx = r[0] + 12f * s, ty = r[1] + 10f * s;
            bold.draw(b, f.displayName.toUpperCase(Locale.ROOT), tx, ty, 0.27f * s, col[0], col[1], col[2], 1f);
            bold.drawRight(b, tier.label + "  " + String.format(Locale.ROOT, "%+d", rep), r[0] + r[2] - 12f * s, ty + 2f * s, 0.22f * s,
                    col[0], col[1], col[2], 0.95f);
            ty += 28f * s;
            // Reputation bar -100..100 with zero tick.
            float barW = r[2] - 24f * s;
            b.rect(tx, ty, barW, 8f * s, 0.08f, 0.11f, 0.15f, 0.9f);
            float frac = (rep + 100f) / 200f;
            b.rect(tx, ty, barW * frac, 8f * s, col[0], col[1], col[2], 0.9f);
            b.rect(tx + barW * 0.5f, ty - 2f * s, 1.5f * s, 12f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.8f);
            ty += 18f * s;
            font.draw(b, f.flavour, tx, ty, 0.19f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            ty += 22f * s;
            for (int m = 0; m < Faction.MILESTONES.length; m++) {
                boolean done = c.hasOutcome(f, m);
                String line = (done ? "[DONE] " : "[    ] ") + Faction.MILESTONES[m] + " rep: " + f.milestoneTitles[m]
                        + " (+" + f.milestoneRewards[m] + " cr)";
                font.draw(b, line, tx, ty, 0.19f * s, done ? Palette.GREEN[0] : Palette.TEXT[0],
                        done ? Palette.GREEN[1] : Palette.TEXT[1], done ? Palette.GREEN[2] : Palette.TEXT[2], done ? 0.95f : 0.82f);
                ty += 19f * s;
            }
            if (ty + 18f * s < r[1] + r[3]) {
                font.draw(b, "Price favour x" + String.format(Locale.ROOT, "%.2f", Faction.standingMult(rep))
                                + (Faction.blocksContracts(rep) ? "  |  BOARDS LOCKED (HOSTILE)" : ""),
                        tx, ty, 0.18f * s, col[0], col[1], col[2], 0.88f);
            }
        }
        float[] b0 = bodyRect(w, h, s);
        float half = (b0[2] - 12f * s) * 0.5f;
        bold.draw(b, "USE-BASED SKILLS", b0[0] + half + 12f * s, b0[1] + 4f * s, 0.26f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        Skill[] skills = Skill.values();
        for (int i = 0; i < skills.length; i++) {
            Skill sk = skills[i];
            float[] r = skillRowRect(i, w, h, s);
            b.rect(r[0], r[1], r[2], r[3], 0.03f, 0.05f, 0.07f, 0.88f);
            b.frame(r[0], r[1], r[2], r[3], 1f, Palette.ACCENT_DIM[0], Palette.ACCENT_DIM[1], Palette.ACCENT_DIM[2], 0.4f);
            float tx = r[0] + 10f * s, ty = r[1] + 7f * s;
            int rank = c.skillRank(sk);
            int xp = c.skillXp(sk);
            bold.draw(b, sk.displayName.toUpperCase(Locale.ROOT), tx, ty, 0.24f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
            for (int k = 0; k < Skill.MAX_RANK; k++) {
                float px = r[0] + 150f * s + k * 18f * s;
                b.rect(px, ty + 3f * s, 14f * s, 12f * s, k < rank ? 0.12f : 0.06f, k < rank ? 0.24f : 0.08f, k < rank ? 0.28f : 0.1f, 0.95f);
                b.frame(px, ty + 3f * s, 14f * s, 12f * s, 1f, k < rank ? Palette.ACCENT[0] : Palette.DIM[0],
                        k < rank ? Palette.ACCENT[1] : Palette.DIM[1], k < rank ? Palette.ACCENT[2] : Palette.DIM[2], 0.8f);
            }
            String xpLine = rank >= Skill.MAX_RANK ? "MAX RANK" : "RANK " + rank + "  XP " + xp + "/" + Skill.RANK_XP[rank + 1];
            font.drawRight(b, xpLine, r[0] + r[2] - 10f * s, ty + 2f * s, 0.2f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.92f);
            font.draw(b, sk.rankBonus, tx, ty + 28f * s, 0.19f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            String useLine = "Use: " + sk.useHint;
            font.drawRight(b, useLine, r[0] + r[2] - 10f * s, ty + 28f * s, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
        }
        // Career footer summary inside left column bottom is already full; show outcomes log line.
        StringBuilder outcomes = new StringBuilder("QUESTLINE OUTCOMES  ");
        if (c.questOutcomes().isEmpty()) {
            outcomes.append("none yet - raise faction standing to 30 and 70");
        } else {
            int shown = 0;
            for (String key : c.questOutcomes()) {
                if (shown++ > 0) {
                    outcomes.append("  |  ");
                }
                outcomes.append(key);
            }
        }
        font.draw(b, trim(outcomes.toString(), 60), p[0] + 18f * s, p[1] + p[3] - 34f * s, 0.19f * s,
                Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.9f);
    }

    private static void drawButton(UiBatch b, FontAtlas bold, float[] r, String label, boolean enabled, boolean hover) {
        drawButton(b, bold, r, label, enabled, hover, false);
    }

    private static void drawButton(UiBatch b, FontAtlas bold, float[] r, String label, boolean enabled, boolean hover, boolean active) {
        float[] col = !enabled ? Palette.DIM : (active ? Palette.GREEN : (hover ? Palette.TEXT : Palette.ACCENT));
        b.rect(r[0], r[1], r[2], r[3], enabled ? (active ? 0.10f : 0.07f) : 0.035f, enabled ? (active ? 0.22f : 0.15f) : 0.045f,
                enabled ? (active ? 0.25f : 0.18f) : 0.06f, 0.94f);
        b.frame(r[0], r[1], r[2], r[3], active || hover ? 1.8f : 1.2f, col[0], col[1], col[2], enabled ? 0.9f : 0.4f);
        bold.drawCentered(b, label, r[0] + r[2] * 0.5f, r[1] + (r[3] - bold.cellH * 0.2f) * 0.5f, 0.2f,
                col[0], col[1], col[2], enabled ? 0.95f : 0.55f);
    }

    /** Banner shown after an outpost checkpoint scan (green = fooled the scanners, red = caught). */
    public static void drawScanBanner(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s,
                                      String message, boolean caught) {
        if (message == null || message.isEmpty()) {
            return;
        }
        float[] col = caught ? Palette.RED : Palette.GREEN;
        float bw = Math.min(w - 60f * s, Math.max(420f * s, bold.width(message, 0.28f * s) + 60f * s));
        float bh = 66f * s;
        float bx = (w - bw) * 0.5f, by = h - 152f * s;
        b.rect(bx, by, bw, bh, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.9f);
        b.frame(bx, by, bw, bh, 2f, col[0], col[1], col[2], 0.9f);
        bold.drawCentered(b, "OUTPOST CHECKPOINT", bx + bw * 0.5f, by + 8f * s, 0.26f * s, col[0], col[1], col[2], 0.95f);
        bold.drawCentered(b, message, bx + bw * 0.5f, by + 34f * s, 0.24f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.96f);
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, Math.max(0, max - 3)) + "...";
    }
}
