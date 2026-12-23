package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.gameplay.enemy.Enemy;
import com.codyedwin.aurora.gameplay.input.TouchInputSource;
import com.codyedwin.aurora.gameplay.rpg.QuestLog;
import com.codyedwin.aurora.gameplay.sim.SurfaceSimulation;
import com.codyedwin.aurora.world.WorldLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * In-game HUD drawn in pixel space through {@link UiBatch}. Everything is derived from the
 * simulation state plus a small {@link Projector} used to place world markers (scanner brackets,
 * compass pings). Layout uses 1280x720 design pixels scaled by {@code s} (viewportHeight / 720).
 */
public final class Hud {
    /** Projects a world point to UI pixel coordinates. */
    public interface Projector {
        /** Writes screen x/y (pixels, origin top-left) into {@code outXY} and returns true when in front of the camera. */
        boolean project(float x, float y, float z, float[] outXY);
    }

    /** A line in the event feed (top-right), fading out over time. */
    public static final class FeedLine {
        public String text;
        public float age;
        public float r, g, b;
    }

    public static final float FEED_LIFETIME = 5.5f;
    public final List<FeedLine> feed = new ArrayList<>();
    private final float[] proj = new float[2];

    /** Adds a line to the event feed (newest at the bottom, list capped). */
    public void addFeed(String text, float r, float g, float b) {
        if (text == null || text.isEmpty()) {
            return;
        }
        FeedLine line = new FeedLine();
        line.text = text;
        line.r = r;
        line.g = g;
        line.b = b;
        feed.add(line);
        if (feed.size() > 7) {
            feed.remove(0);
        }
    }

    public void clearFeed() {
        feed.clear();
    }

    public void update(float dt) {
        for (int i = feed.size() - 1; i >= 0; i--) {
            feed.get(i).age += dt;
            if (feed.get(i).age > FEED_LIFETIME) {
                feed.remove(i);
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void bar(UiBatch b, float x, float y, float w, float h, float frac, float[] col, float alpha) {
        b.rect(x, y, w, h, 0.06f, 0.08f, 0.11f, 0.72f * alpha);
        float fw = Math.max(0f, Math.min(1f, frac)) * w;
        if (fw > 0.5f) {
            b.rect(x, y, fw, h, col[0], col[1], col[2], alpha);
            // Bright leading edge for readability on small phone screens.
            b.rect(x + Math.max(0f, fw - 2f), y, 2f, h, 1f, 1f, 1f, 0.55f * alpha);
        }
    }

    private static void panel(UiBatch b, float x, float y, float w, float h, float alpha) {
        b.rect(x, y, w, h, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], alpha);
    }

    // ------------------------------------------------------------------ main HUD render

    public void render(UiBatch b, FontAtlas font, FontAtlas bold, SurfaceSimulation sim, float w, float h, float s, float time,
                       float cameraYawDeg, Projector projector, TouchInputSource touch, boolean showTouch) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        drawDamageAndScannerTint(b, sim, w, h, s);
        drawTopLeft(b, font, bold, sim, s);
        drawCompass(b, font, bold, sim, w, s, cameraYawDeg);
        drawFeed(b, font, w, s);
        drawVitals(b, font, bold, sim, w, h, s, time);
        drawWeapon(b, font, bold, sim, w, h, s);
        drawCrosshair(b, sim, cx, cy, s);
        drawPrompt(b, font, bold, sim, w, h, s, time);
        if (sim.scannerBlend > 0.02f) {
            drawScannerOverlay(b, font, bold, sim, w, h, s, projector);
        }
        drawTouchOnly(b, font, s, touch, showTouch);
        drawKeyHints(b, font, w, h, s);
    }

    /**
     * Draws only the touch stick + action buttons (used by both the legacy HUD and the sandbox
     * HUD, which has its own text layer but shares the same on-foot touch controls).
     */
    public void drawTouchOnly(UiBatch b, FontAtlas font, float s, TouchInputSource touch, boolean showTouch) {
        if (showTouch && touch != null && touch.isVisible()) {
            drawTouchOverlay(b, font, touch, s);
        }
    }

    private void drawDamageAndScannerTint(UiBatch b, SurfaceSimulation sim, float w, float h, float s) {
        if (sim.damageFlash > 0.01f) {
            float a = Math.min(1f, sim.damageFlash);
            b.rect(0f, 0f, w, h, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.14f * a);
            b.rect(0f, 0f, w, 26f * s, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.35f * a);
            b.rect(0f, h - 26f * s, w, 26f * s, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.35f * a);
        }
        if (sim.scannerBlend > 0.02f) {
            float a = sim.scannerBlend;
            b.rect(0f, 0f, w, 3f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.45f * a);
            b.rect(0f, h - 3f * s, w, 3f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.45f * a);
            b.rect(0f, 0f, 3f * s, h, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.35f * a);
            b.rect(w - 3f * s, 0f, 3f * s, h, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.35f * a);
        }
    }

    private void drawTopLeft(UiBatch b, FontAtlas font, FontAtlas bold, SurfaceSimulation sim, float s) {
        float x = 26f * s;
        float y = 20f * s;
        String region = sim.terrain.regionAt(sim.player.position.x, sim.player.position.z).displayName.toUpperCase(java.util.Locale.ROOT);
        bold.draw(b, region, x, y, 0.56f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.96f);
        b.rect(x, y + bold.cellH * 0.56f * s - 4f * s, 34f * s, 2f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        font.draw(b, "VESPER FRONTIER  |  HELIOS REACH", x, y + bold.cellH * 0.56f * s + 8f * s, 0.29f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        // Level + XP bar.
        float ly = y + 78f * s;
        bold.draw(b, "LV " + sim.stats.level, x, ly, 0.4f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
        float xpFrac = sim.stats.xp / (float) Math.max(1, sim.stats.xpToNext());
        bar(b, x + 72f * s, ly + 13f * s, 170f * s, 5f * s, xpFrac, Palette.GOLD, 0.95f);
        font.draw(b, sim.stats.xp + " / " + sim.stats.xpToNext() + " XP", x + 72f * s, ly + 34f * s, 0.25f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);

        // Quest tracker panel.
        QuestLog.Quest q = sim.quests.activeQuest();
        float qx = x;
        float qy = y + 146f * s;
        float qw = 372f * s;
        float qh = q == null ? 84f * s : (128f + q.objectives.size() * 30f) * s;
        panel(b, qx, qy, qw, qh, 0.42f);
        b.rect(qx, qy, 3f * s, qh, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        if (q == null) {
            bold.draw(b, "ALL QUESTS COMPLETE", qx + 16f * s, qy + 12f * s, 0.38f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 1f);
            font.draw(b, "Vesper Frontier is secure. Keep exploring.", qx + 16f * s, qy + 50f * s, 0.3f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
            return;
        }
        font.draw(b, "ACTIVE QUEST", qx + 16f * s, qy + 10f * s, 0.25f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        bold.draw(b, q.title, qx + 16f * s, qy + 34f * s, 0.4f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        List<String> summary = TextUtil.wrap(font, q.summary, 0.27f * s, qw - 32f * s);
        float ty = qy + 84f * s;
        for (int i = 0; i < Math.min(2, summary.size()); i++) {
            font.draw(b, summary.get(i), qx + 16f * s, ty, 0.27f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
            ty += 26f * s;
        }
        ty += 4f * s;
        for (QuestLog.Objective o : q.objectives) {
            boolean done = o.done;
            float r = done ? Palette.GREEN[0] : Palette.TEXT[0];
            float g = done ? Palette.GREEN[1] : Palette.TEXT[1];
            float bl = done ? Palette.GREEN[2] : Palette.TEXT[2];
            String box = done ? "[x]" : "[ ]";
            String suffix = o.target > 1 ? "  " + o.progress + "/" + o.target : "";
            font.draw(b, box + " " + o.description + suffix, qx + 16f * s, ty, 0.29f * s, r, g, bl, done ? 0.8f : 0.96f);
            ty += 30f * s;
        }
    }

    private void drawCompass(UiBatch b, FontAtlas font, FontAtlas bold, SurfaceSimulation sim, float w, float s, float cameraYawDeg) {
        float cx = w * 0.5f;
        float y = 22f * s;
        float halfW = 230f * s;
        float fovHalf = 75f; // degrees visible across the strip
        panel(b, cx - halfW - 14f * s, y - 6f * s, halfW * 2f + 28f * s, 46f * s, 0.32f);
        b.rect(cx - halfW, y + 34f * s, halfW * 2f, 1.5f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.4f);
        // Heading ticks and cardinal letters. yaw 0 = north (-Z), positive yaw turns right/east.
        String[] cardinals = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        for (int deg = 0; deg < 360; deg += 15) {
            float delta = normalizeDeg(deg - cameraYawDeg);
            if (Math.abs(delta) > fovHalf) {
                continue;
            }
            float px = cx + delta / fovHalf * halfW;
            boolean major = deg % 45 == 0;
            float alpha = 0.85f * (1f - Math.abs(delta) / fovHalf * 0.7f);
            b.rect(px - 1f * s, y + (major ? 18f : 24f) * s, 2f * s, (major ? 16f : 10f) * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], alpha);
            if (major) {
                String label = cardinals[deg / 45];
                boolean north = deg == 0;
                font.drawCentered(b, label, px, y - 2f * s, (north ? 0.4f : 0.32f) * s,
                        north ? Palette.ACCENT[0] : Palette.TEXT[0], north ? Palette.ACCENT[1] : Palette.TEXT[1], north ? Palette.ACCENT[2] : Palette.TEXT[2], alpha);
            }
        }
        // Interactable pings (survey beacons, relay, shrine, ship, ore).
        for (WorldLayout.Interactable it : sim.interactions.all()) {
            if (sim.interactions.isUsed(it.id)) {
                continue;
            }
            float dx = it.x - sim.player.position.x, dz = it.z - sim.player.position.z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            if (dist > 190f) {
                continue;
            }
            float bearing = (float) Math.toDegrees(Math.atan2(dx, -dz));
            float delta = normalizeDeg(bearing - cameraYawDeg);
            if (Math.abs(delta) > fovHalf) {
                continue;
            }
            float px = cx + delta / fovHalf * halfW;
            float[] col = it.kind.equals("ore") ? Palette.ACCENT : it.kind.equals("beacon") ? Palette.GREEN : it.kind.equals("terminal") ? Palette.AMBER : Palette.GOLD;
            b.circle(px, y + 42f * s, 4f * s, 0f, col[0], col[1], col[2], 0.95f);
        }
        // Player caret.
        b.rect(cx - 1.5f * s, y + 30f * s, 3f * s, 12f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
    }

    private static float normalizeDeg(float d) {
        d = d % 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    private void drawFeed(UiBatch b, FontAtlas font, float w, float s) {
        float right = w - 26f * s;
        float y = 22f * s;
        for (FeedLine line : feed) {
            float alpha = Math.max(0f, Math.min(1f, (FEED_LIFETIME - line.age) / 1.2f));
            float tw = font.width(line.text, 0.32f * s);
            panel(b, right - tw - 14f * s, y - 3f * s, tw + 20f * s, font.cellH * 0.32f * s + 2f * s, 0.32f * alpha);
            font.drawRight(b, line.text, right, y, 0.32f * s, line.r, line.g, line.b, alpha);
            y += 32f * s;
        }
    }

    private void drawVitals(UiBatch b, FontAtlas font, FontAtlas bold, SurfaceSimulation sim, float w, float h, float s, float time) {
        float x = 30f * s;
        float wBar = 300f * s;
        float y = h - 112f * s;
        panel(b, x - 12f * s, y - 12f * s, wBar + 24f * s, 92f * s, 0.36f);
        float shieldFrac = sim.stats.shield / sim.stats.maxShield;
        float healthFrac = sim.stats.health / sim.stats.maxHealth;
        float energyFrac = sim.stats.energy / sim.stats.maxEnergy;
        bar(b, x, y, wBar, 7f * s, shieldFrac, Palette.SHIELD, 0.95f);
        float[] hpCol = healthFrac < 0.3f ? Palette.RED : Palette.GREEN;
        float pulse = healthFrac < 0.3f ? 0.7f + 0.3f * (float) Math.sin(time * 9f) : 1f;
        bar(b, x, y + 13f * s, wBar, 14f * s, healthFrac, hpCol, pulse);
        bar(b, x, y + 33f * s, wBar, 6f * s, energyFrac, Palette.ENERGY, 0.95f);
        font.draw(b, "HP " + Math.round(sim.stats.health), x, y + 46f * s, 0.3f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
        font.draw(b, "SHD " + Math.round(sim.stats.shield), x + 118f * s, y + 46f * s, 0.3f * s, Palette.SHIELD[0], Palette.SHIELD[1], Palette.SHIELD[2], 0.95f);
        font.drawRight(b, "EN " + Math.round(sim.stats.energy), x + wBar, y + 46f * s, 0.3f * s, Palette.ENERGY[0], Palette.ENERGY[1], Palette.ENERGY[2], 0.95f);
    }

    private void drawWeapon(UiBatch b, FontAtlas font, FontAtlas bold, SurfaceSimulation sim, float w, float h, float s) {
        float right = w - 30f * s;
        float y = h - 128f * s;
        panel(b, right - 268f * s, y - 10f * s, 280f * s, 100f * s, 0.36f);
        boolean low = sim.weapon.ammoInMagazine <= 6;
        float[] col = low ? Palette.RED : Palette.TEXT;
        String ammo = String.valueOf(sim.weapon.ammoInMagazine);
        bold.drawRight(b, ammo, right - 78f * s, y - 6f * s, 0.95f * s, col[0], col[1], col[2], 1f);
        font.drawRight(b, "/ " + sim.weapon.reserveAmmo, right, y + 34f * s, 0.42f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
        font.drawRight(b, "VK-7 PULSE RIFLE", right, y + 58f * s, 0.26f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        if (sim.weapon.reloading) {
            bar(b, right - 150f * s, y + 86f * s, 150f * s, 5f * s, sim.weapon.reloadProgress(), Palette.AMBER, 1f);
            font.drawRight(b, "RELOADING", right - 158f * s, y + 76f * s, 0.25f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
        } else if (sim.weapon.ammoInMagazine < com.codyedwin.aurora.gameplay.combat.Weapon.ALT_AMMO_COST) {
            font.drawRight(b, "TAB - inventory", right, y + 86f * s, 0.25f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.7f);
        } else {
            font.drawRight(b, "F - CHARGE SHOT", right, y + 86f * s, 0.25f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.85f);
        }
    }

    private void drawCrosshair(UiBatch b, SurfaceSimulation sim, float cx, float cy, float s) {
        float spread = sim.weapon.crosshairSpreadDegrees();
        float gap = (5f + spread * 8.5f) * s;
        float len = 9f * s;
        float th = Math.max(1.5f, 2.2f * s);
        float alpha = 0.92f - 0.35f * sim.weapon.adsBlend;
        if (sim.weapon.adsBlend > 0.85f) {
            // Aim-down-sights reticle: small ring + dot.
            b.circle(cx, cy, 2f * s, 0f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
            b.ring(cx, cy, 13f * s, 15f * s, 0f, 6.2831853f, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.5f, 28);
        } else {
            b.rect(cx - gap - len, cy - th * 0.5f, len, th, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], alpha);
            b.rect(cx + gap, cy - th * 0.5f, len, th, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], alpha);
            b.rect(cx - th * 0.5f, cy - gap - len, th, len, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], alpha);
            b.rect(cx - th * 0.5f, cy + gap, th, len, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], alpha);
            b.rect(cx - th * 0.5f, cy - th * 0.5f, th, th, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        }
        // Reload ring.
        if (sim.weapon.reloading) {
            float frac = sim.weapon.reloadProgress();
            b.ring(cx, cy, 22f * s, 25f * s, 0f, Math.max(0.03f, frac * 6.2831853f), Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.9f, 32);
            b.ring(cx, cy, 22f * s, 25f * s, 0f, 6.2831853f, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.22f, 32);
        }
        // Mining progress ring.
        if (sim.mining || (sim.promptVisible && sim.promptKind.equals("ore") && sim.promptProgress > 0.001f)) {
            float frac = Math.max(0f, Math.min(1f, sim.promptProgress));
            b.ring(cx, cy, 26f * s, 30f * s, 0f, 6.2831853f, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.25f, 36);
            b.ring(cx, cy, 26f * s, 30f * s, 0f, Math.max(0.02f, frac * 6.2831853f), Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f, 36);
        }
        // Hit marker.
        if (sim.lastHitMarkerAge < 0.3f) {
            float t = sim.lastHitMarkerAge / 0.3f;
            float a = 1f - t * t;
            float r0 = (9f + t * 9f) * s;
            float r1 = r0 + 9f * s;
            float[] col = sim.hitFlashOnKill > 0.25f ? Palette.RED : sim.lastHitCrit ? Palette.GOLD : Palette.TEXT;
            for (int i = 0; i < 4; i++) {
                float sx = (i == 0 || i == 3) ? 1f : -1f;
                float sy = (i < 2) ? 1f : -1f;
                b.line(cx + sx * r0 * 0.7071f, cy + sy * r0 * 0.7071f, cx + sx * r1 * 0.7071f, cy + sy * r1 * 0.7071f, 2.6f * s, col[0], col[1], col[2], a);
            }
        }
        // Kill confirm flash ring.
        if (sim.hitFlashOnKill > 0.02f) {
            float a = sim.hitFlashOnKill;
            b.ring(cx, cy, (30f + (1f - a) * 26f) * s, (33f + (1f - a) * 26f) * s, 0f, 6.2831853f, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.55f * a, 36);
        }
    }

    private void drawPrompt(UiBatch b, FontAtlas font, FontAtlas bold, SurfaceSimulation sim, float w, float h, float s, float time) {
        if (!sim.promptVisible) {
            return;
        }
        float cx = w * 0.5f;
        float y = h * 0.64f;
        String key;
        String text;
        if (sim.promptKind.equals("ore")) {
            key = "HOLD LMB";
            text = sim.promptLabel + "  " + Math.round(sim.promptProgress * 100f) + "%";
        } else {
            key = "E";
            text = sim.promptLabel;
        }
        float ks = 0.36f * s;
        float ts = 0.38f * s;
        float kw = bold.width(key, ks) + 22f * s;
        float tw = bold.width(text, ts);
        float total = kw + 14f * s + tw;
        float x0 = cx - total * 0.5f;
        panel(b, x0 - 18f * s, y - 10f * s, total + 36f * s, 58f * s, 0.62f);
        b.frame(x0 - 18f * s, y - 10f * s, total + 36f * s, 58f * s, 1.5f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.45f + 0.2f * (float) Math.sin(time * 4f));
        b.rect(x0, y + 4f * s, kw, 36f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.92f);
        bold.draw(b, key, x0 + 11f * s, y + 6f * s, ks, 0.03f, 0.06f, 0.09f, 1f);
        bold.draw(b, text, x0 + kw + 14f * s, y + 3f * s, ts, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        if (sim.promptKind.equals("ore")) {
            bar(b, x0, y + 48f * s, total, 4f * s, sim.promptProgress, Palette.ACCENT, 0.95f);
        }
    }

    private void drawScannerOverlay(UiBatch b, FontAtlas font, FontAtlas bold, SurfaceSimulation sim, float w, float h, float s, Projector projector) {
        float a = Math.max(0f, Math.min(1f, sim.scannerBlend));
        bold.drawCentered(b, "SCANNER ACTIVE", w * 0.5f, 78f * s, 0.36f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f * a);
        if (projector == null) {
            return;
        }
        float px = sim.player.position.x, pz = sim.player.position.z;
        // Enemy brackets.
        for (Enemy e : sim.enemies.enemies()) {
            if (e.isDead()) {
                continue;
            }
            float dx = e.position.x - px, dz = e.position.z - pz;
            if (dx * dx + dz * dz > 60f * 60f) {
                continue;
            }
            float wy = e.type.hoverHeight > 0f ? e.position.y : e.position.y + 1.5f;
            if (!projector.project(e.position.x, wy, e.position.z, proj)) {
                continue;
            }
            float sx = proj[0], sy = proj[1];
            float bw = 22f * s, bh = 34f * s;
            b.frame(sx - bw, sy - bh * 1.4f, bw * 2f, bh * 2.8f, 2f, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.85f * a);
            String label = e.type.displayName;
            font.drawCentered(b, label, sx, sy - bh * 1.4f - 28f * s, 0.28f * s, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.95f * a);
            bar(b, sx - 34f * s, sy + bh * 1.4f + 4f * s, 68f * s, 4f * s, e.hp / e.maxHp, Palette.RED, a);
        }
        // Interactable markers.
        for (WorldLayout.Interactable it : sim.interactions.all()) {
            if (sim.interactions.isUsed(it.id)) {
                continue;
            }
            float dx = it.x - px, dz = it.z - pz;
            float d2 = dx * dx + dz * dz;
            if (d2 > 70f * 70f) {
                continue;
            }
            if (!projector.project(it.x, it.y, it.z, proj)) {
                continue;
            }
            float sx = proj[0], sy = proj[1];
            float[] col = it.kind.equals("ore") ? Palette.ACCENT : it.kind.equals("beacon") ? Palette.GREEN : Palette.AMBER;
            b.circle(sx, sy - 18f * s, 5f * s, 0f, col[0], col[1], col[2], 0.9f * a);
            b.frame(sx - 12f * s, sy - 30f * s, 24f * s, 24f * s, 1.5f, col[0], col[1], col[2], 0.7f * a);
            font.drawCentered(b, it.label, sx, sy - 60f * s, 0.27f * s, col[0], col[1], col[2], 0.95f * a);
        }
    }

    private void drawTouchOverlay(UiBatch b, FontAtlas font, TouchInputSource touch, float s) {
        TouchInputSource.Stick stick = touch.stick();
        float alpha = 0.3f + (stick.active ? 0.2f : 0f);
        b.circle(stick.homeX, stick.homeY, stick.radius, stick.radius - 3f, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.22f);
        b.ring(stick.homeX, stick.homeY, stick.radius - 3f, stick.radius, 0f, 6.2831853f, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], alpha, 36);
        b.circle(stick.x, stick.y, stick.radius * 0.42f, 0f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.42f + (stick.active ? 0.25f : 0f));
        for (TouchInputSource.Button btn : touch.buttons()) {
            float a = btn.down ? 0.55f : 0.28f;
            b.circle(btn.cx, btn.cy, btn.radius, 0f, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.45f);
            b.ring(btn.cx, btn.cy, btn.radius - 3f, btn.radius, 0f, 6.2831853f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.6f + a * 0.5f, 28);
            float[] col = btn.down ? Palette.ACCENT : Palette.TEXT;
            float ts = Math.max(0.24f, 0.3f) * s * (btn.radius / (40f * s));
            font.drawCentered(b, btn.label, btn.cx, btn.cy - font.cellH * ts * 0.5f, Math.max(0.22f * s, Math.min(0.36f * s, ts)), col[0], col[1], col[2], 0.9f);
        }
    }

    private void drawKeyHints(UiBatch b, FontAtlas font, float w, float h, float s) {
        String hint = "[E] USE | [Q] SCANNER | [TAB] INVENTORY | [ESC] PAUSE";
        font.drawCentered(b, hint, w * 0.5f, h - 30f * s, 0.26f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.65f);
    }
}
