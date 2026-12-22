package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.gameplay.orbit.OrbitSimulation;
import java.util.Locale;

/**
 * Vesper Orbit HUD: ship name, hull/shield/boost/throttle/speed, heading, kill count, docking prompt,
 * projected raider brackets with health bars, aim reticle and critical warnings. World-space markers
 * use a {@link Projector} supplied by the session (camera view-projection), keeping this class GL-free.
 */
public final class OrbitHud {
    /** Projects a world position into HUD pixel coordinates (top-left origin). */
    @FunctionalInterface
    public interface Projector {
        boolean project(float x, float y, float z, float[] out);
    }

    public void render(UiBatch b, FontAtlas font, FontAtlas bold, OrbitSimulation sim, float w, float h, float s,
                       float time, Projector projector, String lobbyCode, String dockHint) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        // Damage flash + edge frame when recently hit / low hull.
        if (sim.hitCooldown > 0.75f || sim.hull < sim.maxHull * 0.3f) {
            float a = Math.max(Math.min(1f, sim.hitCooldown / 1.2f), sim.hull < sim.maxHull * 0.3f ? 0.35f + 0.25f * (float) Math.sin(time * 7f) : 0f);
            b.rect(0f, 0f, w, h, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.10f * a);
            b.rect(0f, 0f, w, 20f * s, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.32f * a);
            b.rect(0f, h - 20f * s, w, 20f * s, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.32f * a);
        }
        // ---- top-left ship panel ----
        float x = 26f * s, y = 18f * s;
        bold.draw(b, sim.shipName.toUpperCase(Locale.ROOT), x, y, 0.5f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        font.draw(b, "VESPER ORBIT  |  HELIOS REACH", x, y + 44f * s, 0.27f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        float by = y + 86f * s;
        font.draw(b, "HULL", x, by, 0.24f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        bar(b, x + 56f * s, by + 8f * s, 190f * s, 7f * s, sim.hull / sim.maxHull, sim.hull < sim.maxHull * 0.3f ? Palette.RED : Palette.GREEN, 0.95f);
        font.drawRight(b, String.format(Locale.ROOT, "%.0f", sim.hull), x + 326f * s, by, 0.24f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
        font.draw(b, "SHIELD", x, by + 30f * s, 0.24f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        bar(b, x + 56f * s, by + 38f * s, 190f * s, 7f * s, sim.shield / Math.max(1f, sim.maxShield), Palette.SHIELD, 0.95f);
        font.drawRight(b, String.format(Locale.ROOT, "%.0f", sim.shield), x + 326f * s, by + 30f * s, 0.24f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
        font.draw(b, "BOOST", x, by + 60f * s, 0.24f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        bar(b, x + 56f * s, by + 68f * s, 190f * s, 6f * s, sim.boostEnergy / 100f, sim.boosting ? Palette.ENERGY : Palette.AMBER, 0.95f);
        // ---- top-center speed/throttle ----
        float sx = cx - 120f * s;
        panel(b, sx, 14f * s, 240f * s, 76f * s, 0.42f);
        bold.drawCentered(b, String.format(Locale.ROOT, "%d m/s", Math.round(sim.speed)), cx, 20f * s, 0.46f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        font.draw(b, String.format(Locale.ROOT, "THROTTLE %d%%%s", Math.round(sim.throttle * 100f), sim.boosting ? "  BOOST" : ""), sx + 16f * s, 58f * s, 0.23f * s,
                sim.boosting ? Palette.ENERGY[0] : Palette.DIM[0], sim.boosting ? Palette.ENERGY[1] : Palette.DIM[1], sim.boosting ? Palette.ENERGY[2] : Palette.DIM[2], 0.95f);
        bar(b, sx + 16f * s, 78f * s, 208f * s, 4f * s, sim.throttle, Palette.ACCENT, 0.9f);
        // Heading ticker under the speed panel.
        String heading = String.format(Locale.ROOT, "YAW %03.0f  PITCH %+.0f  ROLL %+.0f", wrap360(sim.yawDeg), sim.pitchDeg, sim.rollDeg);
        font.drawCentered(b, heading, cx, 96f * s, 0.23f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        // ---- top-right score + lobby code ----
        float rx = w - 26f * s;
        bold.drawRight(b, "RAIDERS " + sim.kills, rx, 20f * s, 0.44f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
        font.drawRight(b, "PULSE CANNONS x" + sim.cannons, rx, 62f * s, 0.25f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        if (lobbyCode != null && !lobbyCode.isEmpty()) {
            font.drawRight(b, "LOBBY " + lobbyCode, rx, 90f * s, 0.27f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        }
        // ---- reticle ----
        float pulse = 0.75f + 0.25f * (float) Math.sin(time * 4f);
        b.circle(cx, cy, 3f * s, 0f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        for (int i = 0; i < 4; i++) {
            float ang = (float) (i * Math.PI * 0.5);
            float dx = (float) Math.cos(ang), dy = (float) Math.sin(ang);
            b.line(cx + dx * 14f * s, cy + dy * 14f * s, cx + dx * 28f * s, cy + dy * 28f * s, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.75f * pulse);
        }
        // ---- projected raider brackets + dock marker ----
        if (projector != null) {
            float[] p = new float[2];
            com.badlogic.gdx.math.Vector3 fwd = sim.forward(new com.badlogic.gdx.math.Vector3());
            for (OrbitSimulation.Raider rd : sim.raiders) {
                if (rd.state == 2) {
                    continue;
                }
                if (!projector.project(rd.position.x, rd.position.y, rd.position.z, p)) {
                    continue;
                }
                float dist = (float) Math.sqrt((rd.position.x - sim.position.x) * (rd.position.x - sim.position.x)
                        + (rd.position.y - sim.position.y) * (rd.position.y - sim.position.y)
                        + (rd.position.z - sim.position.z) * (rd.position.z - sim.position.z));
                float dot = ((rd.position.x - sim.position.x) * fwd.x + (rd.position.y - sim.position.y) * fwd.y + (rd.position.z - sim.position.z) * fwd.z) / Math.max(1f, dist);
                boolean locked = dot > OrbitSimulation.AIM_COS && dist < OrbitSimulation.FIRE_RANGE;
                float sz = Math.max(16f * s, (420f * s) / Math.max(40f, dist));
                float alpha = dist > 560f ? 0.45f : 0.9f;
                float cr = locked ? Palette.RED[0] : Palette.AMBER[0];
                float cg = locked ? Palette.RED[1] : Palette.AMBER[1];
                float cb = locked ? Palette.RED[2] : Palette.AMBER[2];
                float k = Math.min(sz * 0.42f, 14f * s);
                // Corner brackets.
                b.frame(p[0] - sz, p[1] - sz, sz * 2f, sz * 2f, 1.5f * s, cr, cg, cb, 0.35f * alpha);
                b.rect(p[0] - sz, p[1] - sz, k, 2f * s, cr, cg, cb, alpha);
                b.rect(p[0] + sz - k, p[1] - sz, k, 2f * s, cr, cg, cb, alpha);
                b.rect(p[0] - sz, p[1] + sz - 2f * s, k, 2f * s, cr, cg, cb, alpha);
                b.rect(p[0] + sz - k, p[1] + sz - 2f * s, k, 2f * s, cr, cg, cb, alpha);
                bar(b, p[0] - sz, p[1] + sz + 4f * s, sz * 2f, 4f * s, rd.hp / rd.maxHp, Palette.RED, alpha);
                font.drawCentered(b, String.format(Locale.ROOT, "RAIDER %d  %dm%s", rd.id + 1, Math.round(dist), locked ? "  LOCK" : ""),
                        p[0], p[1] - sz - 16f * s, 0.24f * s, cr, cg, cb, alpha);
            }
            // Dock beacon marker.
            if (sim.position.dst(OrbitSimulation.DOCK_POS) <= 260f && projector.project(OrbitSimulation.DOCK_POS.x, OrbitSimulation.DOCK_POS.y, OrbitSimulation.DOCK_POS.z, p)) {
                b.frame(p[0] - 20f * s, p[1] - 20f * s, 40f * s, 40f * s, 1.5f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.8f);
                b.line(p[0] - 20f * s, p[1], p[0] + 20f * s, p[1], 1.2f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.8f);
                b.line(p[0], p[1] - 20f * s, p[0], p[1] + 20f * s, 1.2f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.8f);
                font.drawCentered(b, "DOCK BEACON  " + Math.round(sim.position.dst(OrbitSimulation.DOCK_POS)) + "m", p[0], p[1] + 28f * s, 0.24f * s,
                        Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.9f);
            }
        }
        // ---- dock prompt ----
        if (dockHint != null && !dockHint.isEmpty()) {
            float pw = bold.width(dockHint, 0.4f * s) + 44f * s;
            float px = cx - pw * 0.5f, py = h - 132f * s;
            panel(b, px, py, pw, 52f * s, 0.66f);
            b.frame(px, py, pw, 52f * s, 1.5f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.7f);
            bold.drawCentered(b, dockHint, cx, py + 12f * s, 0.4f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        }
        // ---- control hints ----
        font.drawCentered(b, "MOUSE steer  |  W/S throttle  |  A/D roll  |  SHIFT boost  |  LMB pulse cannons  |  E dock  |  ESC leave orbit",
                cx, h - 34f * s, 0.26f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
    }

    private static float wrap360(float deg) {
        float d = deg % 360f;
        return d < 0f ? d + 360f : d;
    }

    private static void panel(UiBatch b, float x, float y, float w, float h, float alpha) {
        b.rect(x, y, w, h, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], alpha);
        b.frame(x, y, w, h, Math.max(1f, 1.2f), Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.3f);
    }

    private static void bar(UiBatch b, float x, float y, float w, float h, float frac, float[] col, float alpha) {
        float f = Math.max(0f, Math.min(1f, frac));
        b.rect(x, y, w, h, 0.08f, 0.11f, 0.15f, 0.85f * alpha);
        b.rect(x, y, w * f, h, col[0], col[1], col[2], alpha);
        b.frame(x, y, w, h, 1f, col[0], col[1], col[2], 0.5f * alpha);
    }
}
