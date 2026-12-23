package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.gameplay.sim.SurfaceSimulation;
import com.codyedwin.aurora.sandbox.FieldGuide;
import com.codyedwin.aurora.sandbox.GatherNode;
import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.StructureType;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * In-game sandbox HUD: mode + host join code, crew roster, vitals, mined-resource wallet, active
 * toolgun mode, chat lines, status toast, projected remote-player tags and control hints. Designed
 * to sit over the surface world without the single-player quest tracker so multiplayer sessions stay
 * readable.
 */
public final class SandboxHud {
    @FunctionalInterface
    public interface Projector {
        boolean project(float x, float y, float z, float[] out);
    }

    /** One chat/feed line with age for fading. */
    public static final class ChatLine {
        public String text;
        public float age;
        public float r = Palette.TEXT[0], g = Palette.TEXT[1], b = Palette.TEXT[2];

        public ChatLine(String text, float r, float g, float b) {
            this.text = text;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    public static final float CHAT_LIFETIME = 9f;

    // ---- Android on-foot shortcut buttons (touch players have no C/B/V keys) ----
    /** v0.8: current planet / outpost header label (Vesper default unchanged). */
    public String locationName = "HELIOS OUTPOST";

    public static float[] craftTouchRect(float w, float h, float s) {
        return new float[] {26f * s, 132f * s, 132f * s, 36f * s};
    }

    public static float[] shipTouchRect(float w, float h, float s) {
        return new float[] {26f * s, 172f * s, 132f * s, 36f * s};
    }

    /** v0.8 BASE storage collect button (Android on-foot overlay, below SHIPWORKS). */
    public static float[] collectTouchRect(float w, float h, float s) {
        return new float[] {26f * s, 212f * s, 132f * s, 36f * s};
    }

    /** v0.9 CAREER shortcut button (Android on-foot overlay, below COLLECT). */
    public static float[] careerTouchRect(float w, float h, float s) {
        return new float[] {26f * s, 252f * s, 132f * s, 36f * s};
    }

    /** v1.0 FIELD GUIDE shortcut button (Android on-foot overlay, below CAREER). */
    public static float[] guideTouchRect(float w, float h, float s) {
        return new float[] {26f * s, 292f * s, 132f * s, 36f * s};
    }

    /** v1.1 OUTPOST shortcut button (Android on-foot overlay, below GUIDE). */
    public static float[] outpostTouchRect(float w, float h, float s) {
        return new float[] {26f * s, 332f * s, 132f * s, 36f * s};
    }

    /** v1.0 next-objective card (top-centre, between the session header and the crew roster). */
    public static float[] guideCardRect(float w, float h, float s) {
        return new float[] {w * 0.5f - 215f * s, 14f * s, 430f * s, 58f * s};
    }

    public static boolean inRect(float mx, float my, float[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    /** Compact next-objective card driven by the derived {@link FieldGuide} state. */
    public static void drawGuideCard(UiBatch b, FontAtlas bold, FontAtlas font, SandboxWorld world, int playerId,
                                     float w, float h, float s) {
        if (world == null || world.players().get(playerId) == null) {
            return;
        }
        FieldGuide.Step next = FieldGuide.nextStep(world, playerId);
        boolean complete = FieldGuide.isComplete(world, playerId);
        int done = FieldGuide.completedCount(world, playerId);
        int total = FieldGuide.steps().size();
        float[] r = guideCardRect(w, h, s);
        float[] col = complete ? Palette.GREEN : Palette.GOLD;
        b.rect(r[0], r[1], r[2], r[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.74f);
        b.frame(r[0], r[1], r[2], r[3], 1.3f, col[0], col[1], col[2], 0.7f);
        b.rect(r[0], r[1], 3f * s, r[3], col[0], col[1], col[2], 0.95f);
        String head = "NEXT OBJECTIVE  " + done + "/" + total + "  |  F1 FIELD GUIDE";
        font.draw(b, head, r[0] + 12f * s, r[1] + 7f * s, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.92f);
        String title = complete ? "ALL STEPS COMPLETE - ENJOY THE FRONTIER" : next.title;
        float titleScale = 0.25f * s;
        String key = complete || next == null ? "" : "[ " + next.key + " ]";
        float keyW = key.isEmpty() ? 0f : bold.width(key, 0.2f * s) + 14f * s;
        float maxW = r[2] - 24f * s - keyW;
        float tw = bold.width(title, titleScale);
        if (tw > maxW && maxW > 1f) {
            titleScale *= maxW / tw;
        }
        bold.draw(b, title, r[0] + 12f * s, r[1] + 29f * s, titleScale,
                complete ? Palette.GREEN[0] : Palette.TEXT[0], complete ? Palette.GREEN[1] : Palette.TEXT[1],
                complete ? Palette.GREEN[2] : Palette.TEXT[2], 1f);
        if (!key.isEmpty()) {
            bold.drawRight(b, key, r[0] + r[2] - 10f * s, r[1] + 31f * s, 0.2f * s, col[0], col[1], col[2], 0.95f);
        }
    }

    public void render(UiBatch b, FontAtlas font, FontAtlas bold, float w, float h, float s, float time,
                       SandboxWorld world, int localPlayerId, SurfaceSimulation sim, String hostCode, boolean isHost,
                       boolean relayOnline, String toolMode, String statusMessage, List<ChatLine> chat,
                       Projector projector, boolean chatTyping, String chatBuffer, float vitalsFlash,
                       float localX, float localZ, boolean showTouchButtons) {
        float cx = w * 0.5f, cy = h * 0.5f;
        com.codyedwin.aurora.sandbox.Planet planet = world.planetOf(localPlayerId);
        // ---- top-left: world / session header ----
        float x = 26f * s, y = 18f * s;
        bold.draw(b, locationName, x, y, 0.52f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        b.rect(x, y + bold.cellH * 0.52f * s - 4f * s, 34f * s, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        String role = isHost ? "HOST" : "CLIENT";
        String netLine = role + "  |  " + (relayOnline ? "RELAY ONLINE" : "LAN / DIRECT") + "  |  SEED " + world.seed;
        font.draw(b, netLine, x, y + bold.cellH * 0.52f * s + 8f * s, 0.27f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.92f);
        if (hostCode != null && !hostCode.isEmpty()) {
            float bx = x, by = y + 66f * s;
            float bw = 250f * s;
            b.rect(bx, by, bw, 42f * s, 0.05f, 0.08f, 0.12f, 0.75f);
            b.frame(bx, by, bw, 42f * s, 1.2f, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.55f);
            font.draw(b, "JOIN CODE", bx + 10f * s, by + 5f * s, 0.2f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            bold.draw(b, hostCode, bx + 96f * s, by + 9f * s, 0.36f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
        }
        // ---- top-right: crew roster (shifted left of the touch pause button on Android) ----
        Map<Integer, SandboxWorld.Player> roster = world.players();
        float rx = w - (showTouchButtons ? 84f * s : 26f * s);
        bold.drawRight(b, "CREW  " + roster.size(), rx, y, 0.36f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        int shown = 0;
        for (SandboxWorld.Player p : roster.values()) {
            if (shown >= 8) {
                break;
            }
            float ry = y + 38f * s + shown * 24f * s;
            String name = (p.id == world.hostId ? "* " : "  ") + p.name + (p.id == localPlayerId ? " (you)" : "");
            font.drawRight(b, name, rx, ry, 0.25f * s, p.id == world.hostId ? Palette.GOLD[0] : Palette.TEXT[0],
                    p.id == world.hostId ? Palette.GOLD[1] : Palette.TEXT[1], p.id == world.hostId ? Palette.GOLD[2] : Palette.TEXT[2], 0.9f);
            shown++;
        }
        // ---- Android on-foot shortcut buttons (CRAFT / SHIPWORKS) ----
        if (showTouchButtons) {
            float[][] rects = {craftTouchRect(w, h, s), shipTouchRect(w, h, s), collectTouchRect(w, h, s), careerTouchRect(w, h, s),
                    guideTouchRect(w, h, s), outpostTouchRect(w, h, s)};
            String[] labels = {"CRAFT [C]", "SHIPWORKS [B]", "COLLECT [V]", "CAREER [K]", "GUIDE [F1]", "OUTPOST [O]"};
            for (int i = 0; i < rects.length; i++) {
                float[] r = rects[i];
                b.rect(r[0], r[1], r[2], r[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.72f);
                b.frame(r[0], r[1], r[2], r[3], 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.8f);
                bold.drawCentered(b, labels[i], r[0] + r[2] * 0.5f, r[1] + (r[3] - bold.cellH * 0.24f * s) * 0.5f, 0.24f * s,
                        Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
            }
        }
        // ---- v1.0 next-objective card (top-centre) ----
        drawGuideCard(b, bold, font, world, localPlayerId, w, h, s);
        // ---- projected remote player name tags ----
        if (projector != null) {
            float[] pt = new float[2];
            for (SandboxWorld.Player p : roster.values()) {
                if (p.id == localPlayerId) {
                    continue;
                }
                if (!projector.project(p.x, p.y + 2.15f, p.z, pt)) {
                    continue;
                }
                float pw = Math.max(54f * s, bold.width(p.name, 0.26f * s) + 22f * s);
                b.rect(pt[0] - pw * 0.5f, pt[1] - 22f * s, pw, 24f * s, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.7f);
                b.frame(pt[0] - pw * 0.5f, pt[1] - 22f * s, pw, 24f * s, 1f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.5f);
                font.drawCentered(b, p.name, pt[0], pt[1] - 19f * s, 0.26f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
                font.drawCentered(b, "v", pt[0], pt[1] + 2f * s, 0.2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.8f);
            }
        }
        // ---- gather node markers (world-fixed, projected; planet-specific seeded node ring) ----
        if (projector != null) {
            float[] pt = new float[2];
            List<GatherNode> nodes = planet != null ? planet.gatherNodes() : GatherNode.NODES;
            int nsys = planet != null ? planet.systemId : 0;
            int nbody = planet != null ? planet.id : 0;
            for (GatherNode node : nodes) {
                float ndx = node.x - localX, ndz = node.z - localZ;
                float nd = (float) Math.sqrt(ndx * ndx + ndz * ndz);
                if (nd > 54f) {
                    continue;
                }
                if (!projector.project(node.x, node.y + 1.5f, node.z, pt)) {
                    continue;
                }
                float[] col = CraftingScreen.categoryColor(node.item);
                float cd = world.gatherCooldown(nsys, nbody, node.id);
                float a = nd < GatherNode.GATHER_RADIUS ? 1f : Math.max(0.45f, 0.85f - nd / 70f);
                b.circle(pt[0], pt[1], 4f * s, 0f, col[0], col[1], col[2], 0.9f * a);
                b.frame(pt[0] - 7f * s, pt[1] - 7f * s, 14f * s, 14f * s, 1.4f, col[0], col[1], col[2], 0.75f * a);
                String tag = cd > 0f ? node.item.shortName + " " + Math.max(1, (int) Math.ceil(cd)) + "s"
                        : node.item.shortName + " " + Math.round(nd) + "m";
                float tw = font.width(tag, 0.22f * s) + 12f * s;
                b.rect(pt[0] - tw * 0.5f, pt[1] - 28f * s, tw, 18f * s, 0.02f, 0.03f, 0.045f, 0.78f * a);
                font.drawCentered(b, tag, pt[0], pt[1] - 26f * s, 0.22f * s, col[0], col[1], col[2], a);
            }
        }
        // ---- crosshair ----
        b.circle(cx, cy, 2.5f * s, 0f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        if (vitalsFlash > 0.01f) {
            float a = Math.min(1f, vitalsFlash);
            b.rect(0f, 0f, w, h, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.12f * a);
        }
        // ---- bottom-left: vitals (lifted above the touch stick on Android) ----
        if (sim != null) {
            // On touch, vitals sit between the six-button shortcut column (ends 368*s) and the stick top.
            float vx = 26f * s, vy = showTouchButtons ? h - 342f * s : h - 106f * s;
            font.draw(b, "HP", vx, vy, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            bar(b, vx + 34f * s, vy + 5f * s, 170f * s, 6f * s, sim.stats.health / sim.stats.maxHealth, Palette.GREEN, 0.95f);
            font.draw(b, "SHD", vx, vy + 26f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            bar(b, vx + 34f * s, vy + 31f * s, 170f * s, 6f * s, sim.stats.shield / Math.max(1f, sim.stats.maxShield), Palette.SHIELD, 0.95f);
            font.draw(b, "EN", vx, vy + 52f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            bar(b, vx + 34f * s, vy + 57f * s, 170f * s, 6f * s, sim.stats.energy / sim.stats.maxEnergy, Palette.ENERGY, 0.95f);
        }
        // ---- tool + resource wallet (top-right compact on touch, bottom-right on desktop) ----
        SandboxWorld.Player me = world.players().get(localPlayerId);
        float kx = w - (showTouchButtons ? 84f * s : 26f * s);
        float ky = showTouchButtons ? 132f * s : h - 146f * s;
        bold.drawRight(b, "TOOLGUN  " + (toolMode == null ? "OFF" : toolMode), kx, ky, 0.3f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        if (!showTouchButtons) {
            font.drawRight(b, "G cycle tool  |  R cycle prop  |  LMB use", kx, ky + 26f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        }
        if (me != null) {
            float suppliesY = ky + (showTouchButtons ? 24f : 52f) * s;
            bold.drawRight(b, "SUPPLIES", kx, suppliesY, 0.24f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
            String inv = CraftingScreen.inventorySummary(me, 5);
            font.drawRight(b, inv, kx, suppliesY + 22f * s, 0.22f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
            if (world.creative) {
                font.drawRight(b, "CREATIVE MODE", kx, suppliesY + (showTouchButtons ? 42f : 44f) * s, 0.2f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.85f);
            }
            if (planet != null && world.structureCountOnPlanet(StructureType.EXTRACTOR, planet.systemId, planet.id) > 0) {
                font.drawRight(b, world.outpostSummary(planet.systemId, planet.id), kx, ky - 20f * s, 0.18f * s,
                        Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.92f);
            }
        }
        // ---- v0.9 career line: credits, path, cargo, contraband risk, active contract ----
        if (me != null) {
            String career = CareerScreen.hudLine(world, localPlayerId, 74);
            if (!career.isEmpty()) {
                if (showTouchButtons) {
                    // Centred under the next-objective card so the touch stick never covers it.
                    font.drawCentered(b, career, cx, 82f * s, 0.21f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.92f);
                } else {
                    font.draw(b, career, 26f * s, h - 178f * s, 0.21f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.92f);
                }
            }
        }
        // ---- chat lines above the bottom edge ----
        float chatX = cx;
        float chatY = h - 190f * s;
        if (chat != null) {
            int start = Math.max(0, chat.size() - 5);
            int row = 0;
            for (int i = start; i < chat.size(); i++) {
                ChatLine line = chat.get(i);
                float alpha = Math.max(0f, Math.min(1f, 1f - Math.max(0f, line.age - (CHAT_LIFETIME - 2f)) / 2f));
                font.drawCentered(b, line.text, chatX, chatY - (chat.size() - 1 - i) * 24f * s, 0.27f * s, line.r, line.g, line.b, alpha * 0.95f);
                row++;
            }
        }
        // ---- status toast / chat input / hints ----
        if (statusMessage != null && !statusMessage.isEmpty()) {
            float tw = bold.width(statusMessage, 0.4f * s) + 40f * s;
            b.rect(cx - tw * 0.5f, h - 322f * s, tw, 40f * s, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.72f);
            b.frame(cx - tw * 0.5f, h - 322f * s, tw, 40f * s, 1f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.4f);
            bold.drawCentered(b, statusMessage, cx, h - 312f * s, 0.38f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        }
        if (chatTyping) {
            float bw = Math.min(620f * s, w - 120f * s);
            float bx = cx - bw * 0.5f, by = h - 96f * s;
            b.rect(bx, by, bw, 42f * s, 0.02f, 0.035f, 0.05f, 0.88f);
            b.frame(bx, by, bw, 42f * s, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.8f);
            boolean blink = (int) (time * 2f) % 2 == 0;
            bold.draw(b, "CHAT: " + (chatBuffer == null ? "" : chatBuffer) + (blink ? "_" : ""), bx + 14f * s, by + 8f * s, 0.34f * s,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
            font.drawRight(b, "ENTER send | ESC cancel", bx + bw - 12f * s, by + 13f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        } else {
            GatherNode near = GatherNode.nearest(localX, localZ, GatherNode.GATHER_RADIUS);
            if (near != null) {
                float cd = world.gatherCooldown(near.id);
                String line;
                float[] gc;
                if (cd > 0f) {
                    line = near.name.toUpperCase(Locale.ROOT) + " RESPAWNING  " + Math.max(1, (int) Math.ceil(cd)) + "s";
                    gc = Palette.AMBER;
                } else {
                    line = "[E] GATHER " + near.name.toUpperCase(Locale.ROOT) + "  +" + GatherNode.YIELD + " " + near.item.displayName;
                    gc = Palette.GREEN;
                }
                float gw = bold.width(line, 0.32f * s) + 44f * s;
                b.rect(cx - gw * 0.5f, h - 118f * s, gw, 38f * s, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.78f);
                b.frame(cx - gw * 0.5f, h - 118f * s, gw, 38f * s, 1.4f, gc[0], gc[1], gc[2], 0.7f);
                bold.drawCentered(b, line, cx, h - 109f * s, 0.32f * s, gc[0], gc[1], gc[2], 1f);
            }
            String hint = showTouchButtons
                    ? "STICK MOVE  |  DRAG RIGHT TO LOOK  |  FIRE / ADS / JUMP / RELOAD / DASH / USE / SCAN  |  CRAFT & SHIPWORKS TOP-LEFT"
                    : "C CRAFT & BUILD  |  B SHIPWORKS  |  E GATHER / USE / LAUNCH  |  G TOOLGUN  |  ENTER CHAT  |  ESC MENU";
            font.drawCentered(b, hint, cx, h - 30f * s, 0.23f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.82f);
        }
    }

    private static void bar(UiBatch b, float x, float y, float w, float h, float frac, float[] col, float alpha) {
        float f = Math.max(0f, Math.min(1f, frac));
        b.rect(x, y, w, h, 0.08f, 0.11f, 0.15f, 0.85f * alpha);
        b.rect(x, y, w * f, h, col[0], col[1], col[2], alpha);
        b.frame(x, y, w, h, 1f, col[0], col[1], col[2], 0.45f * alpha);
    }
}
