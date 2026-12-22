package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.gameplay.sim.SurfaceSimulation;
import com.codyedwin.aurora.sandbox.Resource;
import com.codyedwin.aurora.sandbox.SandboxWorld;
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

    public void render(UiBatch b, FontAtlas font, FontAtlas bold, float w, float h, float s, float time,
                       SandboxWorld world, int localPlayerId, SurfaceSimulation sim, String hostCode, boolean isHost,
                       boolean relayOnline, String toolMode, String statusMessage, List<ChatLine> chat,
                       Projector projector, boolean chatTyping, String chatBuffer, float vitalsFlash) {
        float cx = w * 0.5f, cy = h * 0.5f;
        // ---- top-left: world / session header ----
        float x = 26f * s, y = 18f * s;
        bold.draw(b, "HELIOS OUTPOST", x, y, 0.52f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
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
        // ---- top-right: crew roster ----
        Map<Integer, SandboxWorld.Player> roster = world.players();
        float rx = w - 26f * s;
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
        // ---- crosshair ----
        b.circle(cx, cy, 2.5f * s, 0f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        if (vitalsFlash > 0.01f) {
            float a = Math.min(1f, vitalsFlash);
            b.rect(0f, 0f, w, h, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.12f * a);
        }
        // ---- bottom-left: vitals ----
        if (sim != null) {
            float vx = 26f * s, vy = h - 106f * s;
            font.draw(b, "HP", vx, vy, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            bar(b, vx + 34f * s, vy + 5f * s, 170f * s, 6f * s, sim.stats.health / sim.stats.maxHealth, Palette.GREEN, 0.95f);
            font.draw(b, "SHD", vx, vy + 26f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            bar(b, vx + 34f * s, vy + 31f * s, 170f * s, 6f * s, sim.stats.shield / Math.max(1f, sim.stats.maxShield), Palette.SHIELD, 0.95f);
            font.draw(b, "EN", vx, vy + 52f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
            bar(b, vx + 34f * s, vy + 57f * s, 170f * s, 6f * s, sim.stats.energy / sim.stats.maxEnergy, Palette.ENERGY, 0.95f);
        }
        // ---- bottom-right: tool + resource wallet ----
        SandboxWorld.Player me = world.players().get(localPlayerId);
        float kx = w - 26f * s;
        float ky = h - 118f * s;
        bold.drawRight(b, "TOOLGUN  " + (toolMode == null ? "OFF" : toolMode), kx, ky, 0.32f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        font.drawRight(b, "G cycle tool  |  R cycle prop  |  LMB use", kx, ky + 28f * s, 0.23f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        if (me != null) {
            String wallet = world.creative ? "CREATIVE WALLET" : String.format(Locale.ROOT, "COB %d  CRY %d  CELL %d  PLT %d",
                    me.resources.count(Resource.COBALT), me.resources.count(Resource.CRYSTAL_CORE),
                    me.resources.count(Resource.CELL), me.resources.count(Resource.PLATING));
            font.drawRight(b, wallet, kx, ky + 56f * s, 0.25f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.9f);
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
            b.rect(cx - tw * 0.5f, h - 250f * s, tw, 40f * s, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.7f);
            b.frame(cx - tw * 0.5f, h - 250f * s, tw, 40f * s, 1f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.4f);
            bold.drawCentered(b, statusMessage, cx, h - 240f * s, 0.4f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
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
            font.drawCentered(b, "B SHIPYARD  |  G TOOLGUN  |  ENTER CHAT  |  E USE / BOARD / LAUNCH  |  ESC MENU",
                    cx, h - 34f * s, 0.25f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.82f);
        }
    }

    private static void bar(UiBatch b, float x, float y, float w, float h, float frac, float[] col, float alpha) {
        float f = Math.max(0f, Math.min(1f, frac));
        b.rect(x, y, w, h, 0.08f, 0.11f, 0.15f, 0.85f * alpha);
        b.rect(x, y, w * f, h, col[0], col[1], col[2], alpha);
        b.frame(x, y, w, h, 1f, col[0], col[1], col[2], 0.45f * alpha);
    }
}
