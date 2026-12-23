package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.Recipe;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.ShipModule;
import com.codyedwin.aurora.sandbox.StructureType;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * STARBASE SHIPWORKS — the v0.5 simple ship assembly screen. Instead of a multi-layer grid, the
 * player picks a ship system from eight plain-language cards, sees its flavour text, effects and
 * the crafted kit it needs, and presses one big INSTALL button. The right-hand HANGAR VIEW window
 * shows the parked ship live (camera driven by {@code SurfaceSession.setShipyardBay}); installed
 * systems are auto-laid-out into the underlying {@code ShipBlueprint} by {@code SandboxWorld}.
 */
public final class ShipyardScreen {
    /** Order of system cards in the list. */
    public static final ShipModule[] SYSTEMS = {
            ShipModule.COCKPIT, ShipModule.ENGINE, ShipModule.THRUSTER, ShipModule.POWER,
            ShipModule.SHIELD, ShipModule.CANNON, ShipModule.CARGO, ShipModule.MINER, ShipModule.GRAV,
            ShipModule.SHIELD_CARGO
    };

    public static final int COLS = 10;

    private ShipyardScreen() {
    }

    // ------------------------------------------------------------------ geometry (shared with input)

    public static float panelX() {
        return 24f;
    }

    public static float panelY() {
        return 72f;
    }

    public static float rowX(float s) {
        return 36f * s;
    }

    public static float rowW(float s) {
        return 536f * s;
    }

    public static float rowH(float s) {
        return 41f * s;
    }

    public static float rowGap(float s) {
        return 3f * s;
    }

    public static float rowTop(int index, float s) {
        return panelY() * s + 44f * s + index * (rowH(s) + rowGap(s));
    }

    public static float detailX(float s) {
        return 596f * s;
    }

    public static float detailW(float s) {
        return 332f * s;
    }

    public static float panelH(float h, float s) {
        return h - panelY() * s - 88f * s;
    }

    /** Right-side live 3D hangar bay window (kept identical to the v0.4 layout helpers). */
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

    /** Header CLOSE button (top-right): a visible touch way out of STARBASE SHIPWORKS. */
    public static float[] closeButtonRect(float w, float h, float s) {
        return new float[] {w - 122f * s, 10f * s, 92f * s, 30f * s};
    }

    /** {x, y, w, h} of the INSTALL button at the bottom of the details panel. */
    public static float[] installButtonRect(float w, float h, float s) {
        return new float[] {detailX(s) + 16f * s, panelY() * s + panelH(h, s) - 16f * s - 46f * s,
                detailW(s) - 32f * s, 46f * s};
    }

    public static boolean installButtonAt(float mx, float my, float w, float h, float s) {
        float[] r = installButtonRect(w, h, s);
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    /** Index into {@link #SYSTEMS} for a pointer position, or -1. */
    public static int systemAt(float mx, float my, float w, float h, float s) {
        if (mx < rowX(s) || mx > rowX(s) + rowW(s)) {
            return -1;
        }
        for (int i = 0; i < SYSTEMS.length; i++) {
            float y = rowTop(i, s);
            if (my >= y && my <= y + rowH(s)) {
                return i;
            }
        }
        return -1;
    }

    /** Pointer hit ids for {@link #systemOrInstallAt}. */
    public static final int HIT_NONE = -1;
    public static final int HIT_INSTALL = 100;
    public static final int HIT_CLOSE = 101;

    /** Tab stops: pointer click resolves the CLOSE button, a system row or the INSTALL button. */
    public static int systemOrInstallAt(float mx, float my, float w, float h, float s) {
        float[] close = closeButtonRect(w, h, s);
        if (mx >= close[0] && mx <= close[0] + close[2] && my >= close[1] && my <= close[1] + close[3]) {
            return HIT_CLOSE;
        }
        int row = systemAt(mx, my, w, h, s);
        if (row >= 0) {
            return row;
        }
        return installButtonAt(mx, my, w, h, s) ? HIT_INSTALL : HIT_NONE;
    }

    // ------------------------------------------------------------------ flavour copy

    public static String title(ShipModule m) {
        return switch (m) {
            case COCKPIT -> "Cockpit Frame";
            case ENGINE -> "Ion Engine";
            case THRUSTER -> "Maneuver Thruster";
            case POWER -> "Fusion Reactor";
            case SHIELD -> "Deflector Shield";
            case CANNON -> "Pulse Cannon";
            case CARGO -> "Cargo Bay";
            case MINER -> "Mining Laser";
            case GRAV -> "Grav Drive";
            case SHIELD_CARGO -> "Shielded Cargo Hold";
            case HULL -> "Hull Plate";
        };
    }

    public static String flavour(ShipModule m) {
        return switch (m) {
            case COCKPIT -> "The flight deck: controls, life support, nav core and the seat you'll live in.";
            case ENGINE -> "Main ion drive. This is what turns a parked hull into a starship.";
            case THRUSTER -> "Vectoring thrusters that sharpen your turns and give the boost extra punch.";
            case POWER -> "A compact fusion core. Most complete ships carry two of these behind the cockpit.";
            case SHIELD -> "A deflector dish that soaks up hits and slowly recharges while you fly.";
            case CANNON -> "Forward pulse cannon. The relay raiders will notice you now.";
            case CARGO -> "A pressurised hold for long-haul salvage runs and whatever you find out there.";
            case MINER -> "A ship-scale laser for cutting asteroid ore while in orbit.";
            case GRAV -> "Fold-space coils for grav jumps between planets and star systems. Needs GRAV power.";
            case SHIELD_CARGO -> "Signal-baffled hold with an emitter cage. Hides contraband from outpost scanners.";
            case HULL -> "Sintered regolith-cobalt plating.";
        };
    }

    public static String[] effects(ShipModule m) {
        return switch (m) {
            case COCKPIT -> new String[] {"REQUIRED to fly", "+40 hull", "Uses 4 power"};
            case ENGINE -> new String[] {"REQUIRED to fly", "+26 thrust (top speed)", "Uses 8 power"};
            case THRUSTER -> new String[] {"+14 thrust", "Sharper turning", "Uses 5 power"};
            case POWER -> new String[] {"Produces 26 power each", "Max 2 per ship", "No power = no launch"};
            case SHIELD -> new String[] {"+35 shield", "Regenerates after 4 s", "Uses 8 power"};
            case CANNON -> new String[] {"14 damage x 7 shots/s", "600 m aim-assist cone", "Uses 6 power"};
            case CARGO -> new String[] {"+20 cargo capacity", "No power draw"};
            case MINER -> new String[] {"Ship mining laser", "Mines asteroids in orbit", "Uses 5 power"};
            case GRAV -> new String[] {"Grav drive jump range 12 ly", "Max 2 (second +4 ly)", "Uses 12 power"};
            case SHIELD_CARGO -> new String[] {"+8 cargo capacity", "-55% contraband scan risk", "Uses 3 power"};
            case HULL -> new String[] {"+30 hull"};
        };
    }

    public static String[] shortEffects(ShipModule m) {
        return switch (m) {
            case COCKPIT -> new String[] {"Required to fly", "+40 hull"};
            case ENGINE -> new String[] {"Required to fly", "+26 thrust"};
            case THRUSTER -> new String[] {"+14 thrust", "Sharper turning"};
            case POWER -> new String[] {"+26 power each", "Max 2"};
            case SHIELD -> new String[] {"+35 shield", "Regenerates"};
            case CANNON -> new String[] {"14 dmg x 7/s", "600 m cone"};
            case CARGO -> new String[] {"+20 cargo", "No power draw"};
            case MINER -> new String[] {"Mining laser", "Mines asteroids"};
            case GRAV -> new String[] {"12 ly jump range", "GRAV powered"};
            case SHIELD_CARGO -> new String[] {"+8 cargo", "Hides contraband"};
            case HULL -> new String[] {"+30 hull"};
        };
    }

    /** {@code installed/max} label for a system. */
    public static String installedLabel(SandboxWorld world, int playerId, ShipModule m) {
        int have = world.installedCount(playerId, m);
        return have + "/" + SandboxWorld.maxInstallable(m);
    }

    /** Extra line under the detail title: what installing this system will do. */
    public static String nextCopy(ShipModule m, int installed) {
        if (installed <= 0) {
            return "NOT INSTALLED";
        }
        return installed == 1 && SandboxWorld.maxInstallable(m) > 1 ? "1 INSTALLED - YOU CAN ADD ONE MORE" : "INSTALLED";
    }

    // ------------------------------------------------------------------ drawing

    /**
     * Draws the full STARBASE SHIPWORKS overlay. Pointer parameters are in backbuffer pixels
     * (top-left origin); {@code selected} is an index into {@link #SYSTEMS}.
     */
    public static void draw(UiBatch b, FontAtlas bold, FontAtlas font, float w, float h, float s, SandboxWorld world,
                            int localPlayerId, int selected, String status, float mx, float my, boolean hasPointer) {
        SandboxWorld.Player me = world != null ? world.players().get(localPlayerId) : null;
        boolean creative = world != null && world.creative;
        boolean coreOnline = world != null && (creative || world.hasStructure(StructureType.STARBASE_CORE));
        if (world == null || me == null) {
            return;
        }
        selected = Math.max(0, Math.min(SYSTEMS.length - 1, selected));
        float px = panelX() * s, py = panelY() * s;
        float pw = rowW(s) + 24f * s + 12f * s;
        float ph = panelH(h, s);
        float dx = detailX(s), dw = detailW(s);
        float bx = bayX(s), by = bayY(h, s), bw = bayW(w, s), bh = bayH(h, s);
        float workCx = (px + (bx - 12f * s)) * 0.5f;

        // Backdrop dim + the two working panels + the clear hangar bay frame.
        b.rect(0f, 0f, w, h, 0.01f, 0.02f, 0.035f, 0.28f);
        b.rect(px, py, pw, ph, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.86f);
        b.frame(px, py, pw, ph, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.4f);
        b.rect(dx, py, dw, ph, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.86f);
        b.frame(dx, py, dw, ph, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.4f);

        // ---- header ----
        bold.draw(b, "STARBASE SHIPWORKS", px, 12f * s, 0.5f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        float[] cb = closeButtonRect(w, h, s);
        boolean closeHover = hasPointer && mx >= cb[0] && mx <= cb[0] + cb[2] && my >= cb[1] && my <= cb[1] + cb[3];
        b.rect(cb[0], cb[1], cb[2], cb[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.9f);
        b.frame(cb[0], cb[1], cb[2], cb[3], closeHover ? 1.8f : 1.2f, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2],
                closeHover ? 0.95f : 0.7f);
        bold.drawCentered(b, "CLOSE [B]", cb[0] + cb[2] * 0.5f, cb[1] + (cb[3] - bold.cellH * 0.2f * s) * 0.5f, 0.2f * s,
                Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
        String flightLine;
        float[] flightCol;
        if (!coreOnline) {
            flightLine = "STARBASE CORE REQUIRED - craft it in STRUCTURES (C) and place it with P";
            flightCol = Palette.AMBER;
        } else if (world.isFlightReady(localPlayerId)) {
            flightLine = "FLIGHT READY - launch from the outpost pad [E]";
            flightCol = Palette.GREEN;
        } else {
            List<String> issues = world.flightReadinessIssues(localPlayerId);
            String reason = issues.isEmpty() ? "install a cockpit and an engine" : String.join("; ", issues.subList(0, Math.min(2, issues.size())));
            if (reason.length() > 74) {
                reason = reason.substring(0, 71) + "...";
            }
            flightLine = "NOT FLIGHT READY - " + reason;
            flightCol = Palette.AMBER;
        }
        font.draw(b, flightLine, px, 48f * s, 0.25f * s, flightCol[0], flightCol[1], flightCol[2], 0.95f);
        font.drawRight(b, coreOnline ? "STARBASE CORE ONLINE" : "STARBASE CORE OFFLINE", bx - 4f * s, 50f * s, 0.24f * s,
                coreOnline ? Palette.GREEN[0] : Palette.AMBER[0], coreOnline ? Palette.GREEN[1] : Palette.AMBER[1],
                coreOnline ? Palette.GREEN[2] : Palette.AMBER[2], 0.95f);
        bold.draw(b, "LIVE HULL VIEW", bx + 2f * s, by - 26f * s, 0.3f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        font.drawRight(b, "INSTALLED PARTS APPEAR AT ONCE", bx + bw - 2f * s, by - 24f * s, 0.24f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);

        // ---- system list ----
        if (hasPointer) {
            int hoverRow = systemAt(mx, my, w, h, s);
            if (hoverRow >= 0 && hoverRow != selected) {
                float hy = rowTop(hoverRow, s);
                b.frame(rowX(s), hy, rowW(s), rowH(s), 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.55f);
            }
        }
        for (int i = 0; i < SYSTEMS.length; i++) {
            ShipModule m = SYSTEMS[i];
            float ry = rowTop(i, s);
            boolean sel = i == selected;
            int installed = world.installedCount(localPlayerId, m);
            Item kit = Item.kitForModule(m);
            int kits = kit != null ? me.countItem(kit) : 0;
            float[] col = moduleColor(m);
            b.rect(rowX(s), ry, rowW(s), rowH(s), sel ? col[0] * 0.22f : 0.04f, sel ? col[1] * 0.22f : 0.06f,
                    sel ? col[2] * 0.22f : 0.085f, sel ? 0.92f : 0.72f);
            b.frame(rowX(s), ry, rowW(s), rowH(s), sel ? 2f : 1f, col[0], col[1], col[2], sel ? 0.95f : 0.25f);
            b.rect(rowX(s) + 5f * s, ry + 7f * s, 5f * s, rowH(s) - 14f * s, col[0], col[1], col[2], 1f);
            bold.draw(b, (i + 1) + "  " + title(m).toUpperCase(Locale.ROOT), rowX(s) + 18f * s, ry + 6f * s, 0.32f * s,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], sel ? 1f : 0.9f);
            String[] eff = shortEffects(m);
            String sub = eff[0] + (eff.length > 1 ? "  |  " + eff[1] : "");
            font.draw(b, sub, rowX(s) + 18f * s, ry + 29f * s, 0.2f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.88f);
            boolean full = installed >= SandboxWorld.maxInstallable(m);
            String badge = full ? "INSTALLED " + installed + "/" + SandboxWorld.maxInstallable(m)
                    : (installed > 0 ? "INSTALLED " + installed + "/" + SandboxWorld.maxInstallable(m) : "EMPTY 0/" + SandboxWorld.maxInstallable(m));
            float[] badgeCol = installed > 0 ? Palette.GREEN : Palette.DIM;
            bold.drawRight(b, badge, rowX(s) + rowW(s) - 12f * s, ry + 7f * s, 0.23f * s, badgeCol[0], badgeCol[1], badgeCol[2], 0.95f);
            String kitStr = "kit x" + kits;
            font.drawRight(b, kitStr, rowX(s) + rowW(s) - 12f * s, ry + 30f * s, 0.2f * s,
                    kits > 0 && !full ? Palette.GOLD[0] : Palette.DIM[0], kits > 0 && !full ? Palette.GOLD[1] : Palette.DIM[1],
                    kits > 0 && !full ? Palette.GOLD[2] : Palette.DIM[2], 0.85f);
        }
        String tip = "Kits are crafted in the Field Fabricator [C].  Install a Cockpit + Ion Engine + Reactor to fly.";
        List<String> tipLines = TextUtil.wrap(font::width, tip, 0.22f * s, rowW(s) - 8f * s);
        float tipY = py + ph - 40f * s;
        for (int i = 0; i < Math.min(2, tipLines.size()); i++) {
            font.draw(b, tipLines.get(i), rowX(s) + 4f * s, tipY + i * 18f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
        }

        // ---- detail card ----
        ShipModule sel = SYSTEMS[selected];
        Item selKit = Item.kitForModule(sel);
        Recipe kitRecipe = Recipe.forOutput(selKit);
        float[] sc = moduleColor(sel);
        float cx0 = dx + 16f * s;
        float cw = dw - 32f * s;
        float cy = py + 12f * s;
        bold.draw(b, title(sel).toUpperCase(Locale.ROOT), cx0, cy, 0.4f * s, sc[0], sc[1], sc[2], 1f);
        cy += 34f * s;
        int installed = world.installedCount(localPlayerId, sel);
        String next = nextCopy(sel, installed);
        boolean full = installed >= SandboxWorld.maxInstallable(sel);
        bold.draw(b, full ? "ALL SLOTS INSTALLED" : next, cx0, cy, 0.23f * s,
                full ? Palette.GREEN[0] : Palette.ACCENT[0], full ? Palette.GREEN[1] : Palette.ACCENT[1],
                full ? Palette.GREEN[2] : Palette.ACCENT[2], 0.95f);
        cy += 26f * s;
        b.rect(cx0, cy, cw, 1f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.3f);
        cy += 10f * s;
        List<String> flavourLines = TextUtil.wrap(font::width, flavour(sel), 0.235f * s, cw);
        for (String line : flavourLines) {
            font.draw(b, line, cx0, cy, 0.235f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
            cy += 21f * s;
        }
        cy += 10f * s;
        bold.draw(b, "EFFECTS", cx0, cy, 0.24f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        cy += 24f * s;
        for (String effect : effects(sel)) {
            font.draw(b, "- " + effect, cx0, cy, 0.23f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
            cy += 21f * s;
        }
        cy += 8f * s;
        bold.draw(b, "KIT REQUIRED", cx0, cy, 0.24f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
        cy += 24f * s;
        bold.draw(b, selKit.displayName, cx0, cy, 0.28f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        font.drawRight(b, "owned " + me.countItem(selKit), cx0 + cw, cy + 3f * s, 0.22f * s,
                me.countItem(selKit) > 0 ? Palette.GREEN[0] : Palette.DIM[0], me.countItem(selKit) > 0 ? Palette.GREEN[1] : Palette.DIM[1],
                me.countItem(selKit) > 0 ? Palette.GREEN[2] : Palette.DIM[2], 0.9f);
        cy += 26f * s;
        if (kitRecipe != null) {
            for (Map.Entry<Item, Integer> en : kitRecipe.inputs.entrySet()) {
                int have = me.countItem(en.getKey());
                boolean ok = creative || have >= en.getValue();
                font.draw(b, en.getKey().displayName, cx0, cy, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.92f);
                font.drawRight(b, String.format(Locale.ROOT, "%d / %d", have, en.getValue()), cx0 + cw, cy, 0.22f * s,
                        ok ? Palette.GREEN[0] : Palette.AMBER[0], ok ? Palette.GREEN[1] : Palette.AMBER[1], ok ? Palette.GREEN[2] : Palette.AMBER[2], 0.95f);
                cy += 20f * s;
            }
        }
        cy += 6f * s;
        font.draw(b, kitRecipe != null ? "Craft at: " + (kitRecipe.station == Recipe.Station.HAND ? "Hand" : "Field Fabricator [C]") : "", cx0, cy, 0.2f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);

        // Lock notice above the INSTALL button.
        if (!coreOnline) {
            float ly = py + ph - 148f * s;
            b.rect(cx0 - 4f * s, ly, cw + 8f * s, 64f * s, 0.09f, 0.06f, 0.02f, 0.82f);
            b.frame(cx0 - 4f * s, ly, cw + 8f * s, 64f * s, 1.2f, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.6f);
            bold.draw(b, "LOCKED - NO STARBASE CORE", cx0 + 4f * s, ly + 6f * s, 0.24f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 1f);
            List<String> lockLines = TextUtil.wrap(font::width, "Craft STARBASE CORE in the STRUCTURES tab [C] and place it with P.", 0.2f * s, cw - 6f * s);
            for (int i = 0; i < Math.min(2, lockLines.size()); i++) {
                font.draw(b, lockLines.get(i), cx0 + 4f * s, ly + 30f * s + i * 17f * s, 0.2f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            }
        }

        // ---- big INSTALL button ----
        float[] br = installButtonRect(w, h, s);
        boolean hasKit = me.countItem(selKit) >= 1;
        boolean canInstall = world.canInstall(localPlayerId, sel) && hasKit;
        String btnLabel;
        if (full) {
            btnLabel = "INSTALLED - MAX SLOTS";
        } else if (!coreOnline) {
            btnLabel = "LOCKED - PLACE STARBASE CORE";
        } else if (!hasKit) {
            btnLabel = "NEED " + selKit.displayName.toUpperCase(Locale.ROOT);
        } else {
            btnLabel = "INSTALL  [ENTER]";
        }
        float[] btnCol = canInstall ? Palette.GREEN : Palette.DIM;
        float btnA = canInstall ? 0.85f : 0.32f;
        b.rect(br[0], br[1], br[2], br[3], btnCol[0] * (canInstall ? 0.22f : 1f), btnCol[1] * (canInstall ? 0.22f : 1f), btnCol[2] * (canInstall ? 0.22f : 1f), btnA);
        b.frame(br[0], br[1], br[2], br[3], canInstall ? 2f : 1.2f, btnCol[0], btnCol[1], btnCol[2], canInstall ? 0.95f : 0.45f);
        float btnScale = btnLabel.length() > 26 ? 0.24f * s : 0.3f * s;
        bold.drawCentered(b, btnLabel, br[0] + br[2] * 0.5f, br[1] + (br[3] - bold.cellH * btnScale) * 0.5f, btnScale,
                canInstall ? Palette.TEXT[0] : Palette.DIM[0], canInstall ? Palette.TEXT[1] : Palette.DIM[1], canInstall ? Palette.TEXT[2] : Palette.DIM[2], canInstall ? 1f : 0.75f);

        // ---- bay window frame (3D ship is drawn underneath by the renderer) ----
        b.frame(bx, by, bw, bh, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.6f);
        b.rect(bx, by + bh - 30f * s, bw, 30f * s, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.62f);
        float tl = 12f * s;
        b.line(bx, by, bx + tl, by, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        b.line(bx, by + bh, bx + tl, by + bh, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        b.line(bx + bw, by, bx + bw - tl, by, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        b.line(bx + bw, by + bh, bx + bw - tl, by + bh, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        font.drawCentered(b, "PARKED ABOVE HELIOS OUTPOST PAD", bx + bw * 0.5f, by + bh - 22f * s, 0.23f * s,
                Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.9f);

        // ---- footer: status toast or controls hint ----
        if (status != null && !status.isEmpty()) {
            float sy = py + ph + 8f * s;
            bold.drawCentered(b, status, workCx, sy, 0.26f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.98f);
        }
        font.drawCentered(b, "W/S select  |  ENTER / click INSTALL  |  C craft kits  |  B or ESC close", workCx, h - 30f * s, 0.24f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.88f);
    }

    /** Distinct UI accent colour for each ship module (also used by the orbit scene HUD palette). */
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
            case GRAV -> new float[] {0.66f, 0.52f, 1.0f};
            case SHIELD_CARGO -> new float[] {0.42f, 0.9f, 0.72f};
            case POWER -> new float[] {0.55f, 0.95f, 0.45f};
        };
    }
}
