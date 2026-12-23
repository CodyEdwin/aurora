package com.codyedwin.aurora.ui;

import com.codyedwin.aurora.gameplay.input.OrbitTouchInput;
import com.codyedwin.aurora.gameplay.orbit.OrbitSimulation;
import com.codyedwin.aurora.gameplay.orbit.OrbitTarget;
import com.codyedwin.aurora.sandbox.ShipInteriorLayout;
import com.codyedwin.aurora.sandbox.ShipPower;
import com.codyedwin.aurora.sandbox.TradeOffer;
import java.util.ArrayList;
import java.util.List;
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

    /** One radar contact in world XZ (kind only affects nothing; colour comes from r/g/b). */
    public static final class Blip {
        public float x, z;
        public float r, g, b;

        public Blip(float x, float z, float r, float g, float b) {
            this.x = x;
            this.z = z;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    /** Selected reactor channel while drawing the power widget (0..3). */
    public int selectedPowerChannel = 0;
    /** v0.8 HUD strings refreshed by OrbitSession each frame (destination, cargo/jump, mine/map status). */
    public String destinationLine = "VESPER ORBIT  |  HELIOS REACH";
    public String flightInfoLine = "";
    public String spotStatus = "";
    /** v0.9 career line: credits, background, contraband risk and active contracts. */
    public String careerLine = "";
    /** v1.0 Field Guide next objective (refreshed from the host snapshot by OrbitSession). */
    public String guideTitle = "";
    public String guideKey = "";
    public String guideProgress = "";

    /** Pointer hit on the power widget: channel 0..3 plus delta (-1/0/+1). */
    public record PowerHit(int channel, int delta) {
    }

    /** Data snapshot for the docked panel (kept GL-free so geometry is unit-testable). */
    public static final class DockPanelState {
        public String title = "";
        public String subtitle = "";
        public String info = "";
        public String status = "";
        public String nearbyGuestName = "";
        public boolean playerShip;
        public boolean npc;
        public boolean trader;
        public boolean capturedRaider;
        public boolean passenger;
        public int selectedOffer;
        public boolean[] offerAffordable = new boolean[TradeOffer.values().length];
    }

    /** Data snapshot for the walk-around interior HUD. */
    public static final class InteriorHudState {
        public String shipName = "";
        public String roomCode = "COCKPIT";
        public String roomTitle = "Pilot Deck";
        public String flavour = "";
        public String prompt = "";
        public String hint = "WASD walk  |  SHIFT sprint  |  MOUSE look  |  F return to seat  |  E interact";
        public final List<String> crew = new ArrayList<>();
        public float accentR = Palette.ACCENT[0], accentG = Palette.ACCENT[1], accentB = Palette.ACCENT[2];
    }

    public static final int HIT_NONE = 0;
    public static final int HIT_BOARD = 1;
    public static final int HIT_TRADE = 2;
    public static final int HIT_COMMANDEER = 3;
    public static final int HIT_INVITE = 4;
    public static final int HIT_LEAVE = 5;
    public static final int HIT_CLOSE = 6;
    public static final int HIT_OFFER_BASE = 100;

    public static final float POWER_W = 310f, POWER_H = 166f;

    // ---- first-person cockpit layout constants (must match tools/assetgen UiGen wells) ----
    public static final float COCKPIT_DESIGN_W = 1600f, COCKPIT_DESIGN_H = 720f;
    public static final float GAUGE_SPEED_X = 610f, GAUGE_SPEED_Y = 596f;
    public static final float GAUGE_THROTTLE_X = 990f, GAUGE_THROTTLE_Y = 596f;
    public static final float GAUGE_RADIUS = 64f;
    public static final float RADAR_X = 1320f, RADAR_Y = 614f, RADAR_RADIUS = 66f;
    public static final float RADAR_RANGE_M = 700f;
    public static final float CONSOLE_LEFT_X = 204f, CONSOLE_LEFT_Y = 558f;
    public static final float VIEW_BTN_W = 138f, VIEW_BTN_H = 34f;

    /**
     * UV crop for the 1600x720 cockpit frame so it covers the viewport without distorting: on
     * 16:9 screens the sides are cropped equally (keeping the instrument-safe centre), while wide
     * phone aspects (>= 20:9) use the full texture width.
     */
    public static float[] cockpitFrameUv(float w, float h) {
        float designAspect = COCKPIT_DESIGN_W / COCKPIT_DESIGN_H;
        float aspect = w / Math.max(1f, h);
        if (aspect >= designAspect) {
            return new float[] {0f, 1f};
        }
        float visible = aspect / designAspect;
        float u0 = (1f - visible) * 0.5f;
        return new float[] {u0, 1f - u0};
    }

    /** Maps a design-space X coordinate (0..1600) into screen pixels for the cropped frame. */
    public static float cockpitDesignX(float designX, float w, float h) {
        float[] uv = cockpitFrameUv(w, h);
        float span = COCKPIT_DESIGN_W * (uv[1] - uv[0]);
        return ((designX - COCKPIT_DESIGN_W * uv[0]) / span) * w;
    }

    /** Maps a design-space Y coordinate (0..720) into screen pixels. */
    public static float cockpitDesignY(float designY, float h) {
        return designY / COCKPIT_DESIGN_H * h;
    }

    /** Horizontal pixels per design unit (same as vertical scale except for tiny wide-phone stretch). */
    public static float cockpitScaleX(float w, float h) {
        float[] uv = cockpitFrameUv(w, h);
        return w / (COCKPIT_DESIGN_W * (uv[1] - uv[0]));
    }

    /** Screen rectangle of the COCKPIT/CHASE view toggle button (top-right, below the lobby line). */
    public static float[] viewButtonRect(float w, float h, float s) {
        return new float[] {w - 26f * s - VIEW_BTN_W * s, 158f * s, VIEW_BTN_W * s, VIEW_BTN_H * s};
    }

    public static boolean viewButtonAt(float mx, float my, float w, float h, float s) {
        float[] r = viewButtonRect(w, h, s);
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    /** INTERIOR (or RETURN / LEAVE) button: top-right, directly below the view toggle. */
    public static float[] interiorButtonRect(float w, float h, float s) {
        return new float[] {w - 26f * s - VIEW_BTN_W * s, 198f * s, VIEW_BTN_W * s, VIEW_BTN_H * s};
    }

    public static boolean interiorButtonAt(float mx, float my, float w, float h, float s) {
        float[] r = interiorButtonRect(w, h, s);
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    /** v0.8 STAR MAP button: top-right, directly below the view/interior buttons. */
    public static float[] starMapButtonRect(float w, float h, float s) {
        return new float[] {w - 26f * s - VIEW_BTN_W * s, 238f * s, VIEW_BTN_W * s, VIEW_BTN_H * s};
    }

    public static boolean starMapButtonAt(float mx, float my, float w, float h, float s) {
        float[] r = starMapButtonRect(w, h, s);
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    /** v0.9 CAREER button: top-right, directly below the STAR MAP button. */
    public static float[] careerButtonRect(float w, float h, float s) {
        return new float[] {w - 26f * s - VIEW_BTN_W * s, 278f * s, VIEW_BTN_W * s, VIEW_BTN_H * s};
    }

    public static boolean careerButtonAt(float mx, float my, float w, float h, float s) {
        float[] r = careerButtonRect(w, h, s);
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    /** v1.0 FIELD GUIDE button: top-right, directly below the CAREER button. */
    public static float[] guideButtonRect(float w, float h, float s) {
        return new float[] {w - 26f * s - VIEW_BTN_W * s, 318f * s, VIEW_BTN_W * s, VIEW_BTN_H * s};
    }

    public static boolean guideButtonAt(float mx, float my, float w, float h, float s) {
        float[] r = guideButtonRect(w, h, s);
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    public static void drawGuideButton(UiBatch b, FontAtlas bold, float w, float h, float s) {
        float[] r = guideButtonRect(w, h, s);
        b.rect(r[0], r[1], r[2], r[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.66f);
        b.frame(r[0], r[1], r[2], r[3], 1.3f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.7f);
        bold.drawCentered(b, "GUIDE  [F1]", r[0] + r[2] * 0.5f, r[1] + (r[3] - bold.cellH * 0.23f * s) * 0.5f,
                0.23f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.96f);
    }

    /** v1.1 COMMS button: top-right, directly below the FIELD GUIDE button. */
    public static float[] commsButtonRect(float w, float h, float s) {
        return new float[] {w - 26f * s - VIEW_BTN_W * s, 358f * s, VIEW_BTN_W * s, VIEW_BTN_H * s};
    }

    public static boolean commsButtonAt(float mx, float my, float w, float h, float s) {
        float[] r = commsButtonRect(w, h, s);
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    public static void drawCommsButton(UiBatch b, FontAtlas bold, float w, float h, float s, boolean open) {
        float[] r = commsButtonRect(w, h, s);
        b.rect(r[0], r[1], r[2], r[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.66f);
        b.frame(r[0], r[1], r[2], r[3], 1.3f, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.7f);
        bold.drawCentered(b, open ? "CLOSE  [H]" : "COMMS  [H]", r[0] + r[2] * 0.5f,
                r[1] + (r[3] - bold.cellH * 0.23f * s) * 0.5f, 0.23f * s, Palette.GREEN[0], Palette.GREEN[1],
                Palette.GREEN[2], 0.96f);
    }

    /** v1.0 next-objective card rect: top-centre in chase view, below the ship tag in cockpit view. */
    public static float[] guideCardRect(float w, float h, float s, boolean cockpit) {
        return new float[] {w * 0.5f - 215f * s, (cockpit ? 200f : 118f) * s, 430f * s, 58f * s};
    }

    private void drawGuideCard(UiBatch b, FontAtlas font, FontAtlas bold, float w, float h, float s, boolean cockpit) {
        String title = guideTitle == null ? "" : guideTitle;
        if (title.isEmpty()) {
            return;
        }
        boolean complete = title.startsWith("ALL STEPS COMPLETE");
        float[] r = guideCardRect(w, h, s, cockpit);
        float[] col = complete ? Palette.GREEN : Palette.GOLD;
        b.rect(r[0], r[1], r[2], r[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.74f);
        b.frame(r[0], r[1], r[2], r[3], 1.3f, col[0], col[1], col[2], 0.7f);
        b.rect(r[0], r[1], 3f * s, r[3], col[0], col[1], col[2], 0.95f);
        String progress = guideProgress == null ? "" : guideProgress;
        String head = "NEXT OBJECTIVE  " + (progress.isEmpty() ? "" : progress + "  |  ") + "F1 FIELD GUIDE";
        font.draw(b, head, r[0] + 12f * s, r[1] + 7f * s, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.92f);
        String key = complete || guideKey == null || guideKey.isEmpty() ? "" : "[ " + guideKey + " ]";
        float keyW = key.isEmpty() ? 0f : bold.width(key, 0.2f * s) + 14f * s;
        float maxW = r[2] - 24f * s - keyW;
        float titleScale = 0.25f * s;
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

    public static void drawCareerButton(UiBatch b, FontAtlas bold, float w, float h, float s) {
        float[] r = careerButtonRect(w, h, s);
        b.rect(r[0], r[1], r[2], r[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.66f);
        b.frame(r[0], r[1], r[2], r[3], 1.3f, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.7f);
        bold.drawCentered(b, "CAREER  [K]", r[0] + r[2] * 0.5f, r[1] + (r[3] - bold.cellH * 0.23f * s) * 0.5f,
                0.23f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.96f);
    }

    public static void drawStarMapButton(UiBatch b, FontAtlas bold, float w, float h, float s, boolean open) {
        float[] r = starMapButtonRect(w, h, s);
        b.rect(r[0], r[1], r[2], r[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.66f);
        b.frame(r[0], r[1], r[2], r[3], 1.3f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.7f);
        bold.drawCentered(b, open ? "CLOSE MAP  [M]" : "STAR MAP  [M]", r[0] + r[2] * 0.5f,
                r[1] + (r[3] - bold.cellH * 0.23f * s) * 0.5f, 0.23f * s, Palette.ACCENT[0], Palette.ACCENT[1],
                Palette.ACCENT[2], 0.96f);
    }

    /** Draws the tappable interior/return/leave button with the provided label. */
    public static void drawInteriorButton(UiBatch b, FontAtlas bold, float w, float h, float s, String label) {
        float[] r = interiorButtonRect(w, h, s);
        b.rect(r[0], r[1], r[2], r[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.66f);
        b.frame(r[0], r[1], r[2], r[3], 1.3f, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.7f);
        bold.drawCentered(b, label, r[0] + r[2] * 0.5f, r[1] + (r[3] - bold.cellH * 0.23f * s) * 0.5f,
                0.23f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.96f);
    }

    /**
     * Draws the Android flight overlay: the floating left stick (steer) with its deflection knob and
     * the right-side buttons (throttle, roll, fire, boost, dock). Geometry comes straight from the
     * pure {@link OrbitTouchInput} so hit areas and visuals never drift.
     */
    public static void drawTouch(UiBatch b, FontAtlas font, FontAtlas bold, OrbitTouchInput touch, float w, float h, float s) {
        OrbitTouchInput.Stick stick = touch.stick();
        float ringA = stick.active ? 0.55f : 0.30f;
        b.circle(stick.homeX, stick.homeY, stick.radius, stick.radius - 3f * s, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.22f);
        b.ring(stick.homeX, stick.homeY, Math.max(1f, stick.radius - 2.2f * s), stick.radius, 0f, 6.2831853f,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], ringA, 40);
        // Crosshair tick marks give a sense of stick deflection without cluttering the view.
        for (int i = 0; i < 4; i++) {
            float ang = (float) (i * Math.PI * 0.5);
            float dx = (float) Math.cos(ang), dy = (float) Math.sin(ang);
            b.line(stick.homeX + dx * stick.radius * 0.62f, stick.homeY + dy * stick.radius * 0.62f,
                    stick.homeX + dx * stick.radius * 0.82f, stick.homeY + dy * stick.radius * 0.82f,
                    Math.max(1f, 1.6f * s), Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.45f);
        }
        float knob = stick.radius * 0.42f;
        b.circle(stick.x, stick.y, knob, 0f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], stick.active ? 0.62f : 0.34f);
        b.ring(stick.x, stick.y, Math.max(1f, knob - 2f * s), knob, 0f, 6.2831853f,
                Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], stick.active ? 0.85f : 0.5f, 28);
        if (!stick.active) {
            font.drawCentered(b, "STEER", stick.homeX, stick.homeY - font.cellH * 0.24f * s, 0.24f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.75f);
        }
        for (OrbitTouchInput.Button btn : touch.buttons()) {
            boolean accent = btn.control == OrbitTouchInput.Control.FIRE;
            float a = btn.down ? 0.62f : 0.24f;
            b.circle(btn.cx, btn.cy, btn.radius, 0f, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], accent ? 0.38f : 0.46f);
            float[] ring = btn.down ? Palette.GOLD : (accent ? Palette.ACCENT : Palette.ACCENT_DIM);
            b.ring(btn.cx, btn.cy, Math.max(1f, btn.radius - 2.4f * s), btn.radius, 0f, 6.2831853f,
                    ring[0], ring[1], ring[2], 0.55f + a * 0.55f, 30);
            float[] col = btn.down ? Palette.TEXT : (accent ? Palette.ACCENT : Palette.DIM);
            float ts = Math.max(0.20f * s, Math.min(0.32f * s, 0.30f * s * (btn.radius / (44f * s))));
            boolean twoLine = btn.label.contains(" ");
            if (twoLine) {
                String[] parts = btn.label.split(" ", 2);
                bold.drawCentered(b, parts[0], btn.cx, btn.cy - font.cellH * ts * 1.05f, ts, col[0], col[1], col[2], 0.95f);
                bold.drawCentered(b, parts[1], btn.cx, btn.cy + font.cellH * ts * 0.12f, ts, col[0], col[1], col[2], 0.95f);
            } else {
                bold.drawCentered(b, btn.label, btn.cx, btn.cy - bold.cellH * ts * 0.5f, ts, col[0], col[1], col[2], 0.95f);
            }
        }
    }

    public void render(UiBatch b, FontAtlas font, FontAtlas bold, OrbitSimulation sim, List<OrbitTarget> targets,
                       float w, float h, float s, float time, Projector projector, String lobbyCode, String dockHint) {
        render(b, font, bold, sim, targets, w, h, s, time, projector, lobbyCode, dockHint, "");
    }

    public void render(UiBatch b, FontAtlas font, FontAtlas bold, OrbitSimulation sim, List<OrbitTarget> targets,
                       float w, float h, float s, float time, Projector projector, String lobbyCode, String dockHint,
                       String crewLine) {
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
        font.draw(b, destinationLine, x, y + 44f * s, 0.27f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        if (careerLine != null && !careerLine.isEmpty()) {
            font.draw(b, careerLine, x, y + 68f * s, 0.22f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.92f);
        }
        float by = y + 100f * s;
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
        drawGuideCard(b, font, bold, w, h, s, false);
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
            for (OrbitTarget rd : targets) {
                if (rd == null || !rd.alive) {
                    continue;
                }
                if (!projector.project(rd.x, rd.y, rd.z, p)) {
                    continue;
                }
                float dist = (float) Math.sqrt((rd.x - sim.position.x) * (rd.x - sim.position.x)
                        + (rd.y - sim.position.y) * (rd.y - sim.position.y)
                        + (rd.z - sim.position.z) * (rd.z - sim.position.z));
                float dot = ((rd.x - sim.position.x) * fwd.x + (rd.y - sim.position.y) * fwd.y + (rd.z - sim.position.z) * fwd.z) / Math.max(1f, dist);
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
                font.drawCentered(b, String.format(Locale.ROOT, "RAIDER %d  %dm%s", rd.id, Math.round(dist), locked ? "  LOCK" : ""),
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
        drawViewButton(b, bold, w, h, s, false);
        drawInteriorButton(b, bold, w, h, s, "INTERIOR  [F]");
        if (crewLine != null && !crewLine.isEmpty()) {
            font.draw(b, crewLine, x, y + 184f * s, 0.21f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.95f);
        }
        if (flightInfoLine != null && !flightInfoLine.isEmpty()) {
            font.draw(b, flightInfoLine, x + 328f * s, 118f * s, 0.21f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.92f);
        }
        if (spotStatus != null && !spotStatus.isEmpty()) {
            font.drawCentered(b, spotStatus, cx, h - 168f * s, 0.27f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        }
        drawPowerWidget(b, font, bold, sim.power, sim.gravCharge, w, h, s, false, selectedPowerChannel, time);
        // ---- control hints ----
        font.drawCentered(b, "MOUSE steer | W/S throttle | A/D roll | SHIFT boost | LMB fire | X mine | M map | H comms | V view | F interior | E dock | 1-4/[ ] power",
                cx, h - 34f * s, 0.21f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        font.drawCentered(b, "ESC leave orbit", cx, h - 58f * s, 0.21f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.7f);
    }

    private static void drawViewButton(UiBatch b, FontAtlas bold, float w, float h, float s, boolean cockpit) {
        float[] r = viewButtonRect(w, h, s);
        b.rect(r[0], r[1], r[2], r[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.66f);
        b.frame(r[0], r[1], r[2], r[3], 1.3f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.7f);
        bold.drawCentered(b, cockpit ? "CHASE  [V]" : "COCKPIT  [V]", r[0] + r[2] * 0.5f, r[1] + (r[3] - bold.cellH * 0.23f * s) * 0.5f,
                0.23f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
    }

    /**
     * First-person Starfield-style cockpit HUD: draws the generated canopy frame (aspect-correct)
     * with live instruments seated in its wells — speed dial, throttle/boost dial, hull/shield
     * console, heading display, radar with contacts, reticle, target brackets/lock, dock beacon,
     * warnings, kills, controls hint and the COCKPIT/CHASE toggle.
     */
    public void renderCockpit(UiBatch b, FontAtlas font, FontAtlas bold, OrbitSimulation sim, List<OrbitTarget> targets,
                              int frameTexture, float w, float h, float s, float time, Projector projector,
                              String lobbyCode, String dockHint, List<Blip> blips) {
        renderCockpit(b, font, bold, sim, targets, frameTexture, w, h, s, time, projector, lobbyCode, dockHint, blips, "");
    }

    public void renderCockpit(UiBatch b, FontAtlas font, FontAtlas bold, OrbitSimulation sim, List<OrbitTarget> targets,
                              int frameTexture, float w, float h, float s, float time, Projector projector,
                              String lobbyCode, String dockHint, List<Blip> blips, String crewLine) {
        float cx = w * 0.5f, cy = h * 0.5f;
        float[] uv = cockpitFrameUv(w, h);
        float sx = cockpitScaleX(w, h);
        float sy = h / COCKPIT_DESIGN_H;
        // Damage / low-hull warning flashes tint the glass before the frame goes on top.
        if (sim.hitCooldown > 0.75f || sim.hull < sim.maxHull * 0.3f) {
            float a = Math.max(Math.min(1f, sim.hitCooldown / 1.2f),
                    sim.hull < sim.maxHull * 0.3f ? 0.35f + 0.25f * (float) Math.sin(time * 7f) : 0f);
            b.rect(0f, 0f, w, h, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.10f * a);
        }
        // Canopy frame art.
        b.texturedQuad(frameTexture, 0f, 0f, w, h, uv[0], 0f, uv[1], 1f, 1f, 1f, 1f, 1f);

        // ---- speed dial (design 610,596) ----
        float speedCx = cockpitDesignX(GAUGE_SPEED_X, w, h), speedCy = cockpitDesignY(GAUGE_SPEED_Y, h);
        float gr = GAUGE_RADIUS * sx;
        drawDial(b, font, bold, speedCx, speedCy, gr, s, sim.speed / Math.max(1f, sim.maxSpeed),
                sim.boosting ? Palette.ENERGY : Palette.ACCENT, "SPEED", String.valueOf(Math.round(sim.speed)), "m/s");
        // ---- throttle + boost dial (design 990,596) ----
        float thrCx = cockpitDesignX(GAUGE_THROTTLE_X, w, h), thrCy = cockpitDesignY(GAUGE_THROTTLE_Y, h);
        drawDial(b, font, bold, thrCx, thrCy, gr, s, sim.throttle, sim.boosting ? Palette.ENERGY : Palette.GREEN,
                "THROTTLE", Math.round(sim.throttle * 100f) + "%", sim.boosting ? "BOOST" : "BOOST " + Math.round(sim.boostEnergy) + "%");
        // Boost energy arc just inside the throttle dial bezel.
        float bStart = (float) Math.toRadians(135);
        float bSweep = (float) Math.toRadians(270);
        float boostFrac = Math.max(0f, Math.min(1f, sim.boostEnergy / 100f));
        b.ring(thrCx, thrCy, gr - 18f * sx, gr - 13f * sx, bStart, bStart + bSweep * boostFrac, Palette.AMBER[0], Palette.AMBER[1],
                Palette.AMBER[2], 0.75f, 32);

        // ---- centre heading display (design recess 754..846 x 512..556) ----
        float hx = cockpitDesignX(800f, w, h), hy = cockpitDesignY(514f, h);
        font.drawCentered(b, "HEADING", hx, hy, 0.17f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
        bold.drawCentered(b, String.format(Locale.ROOT, "%03.0f", wrap360(sim.yawDeg)), hx, hy + 15f * s, 0.32f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.98f);

        // ---- left console: hull / shield / weapons (design plate 188,542) ----
        float lx = cockpitDesignX(CONSOLE_LEFT_X, w, h), ly = cockpitDesignY(CONSOLE_LEFT_Y, h);
        float lw = 262f * sx;
        font.draw(b, "HULL", lx, ly, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        bar(b, lx + 58f * s, ly + 7f * s, lw - 104f * s, 8f * s, sim.hull / Math.max(1f, sim.maxHull),
                sim.hull < sim.maxHull * 0.3f ? Palette.RED : Palette.GREEN, 0.95f);
        font.drawRight(b, String.format(Locale.ROOT, "%.0f", sim.hull), lx + lw, ly, 0.22f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
        font.draw(b, "SHIELD", lx, ly + 28f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.9f);
        bar(b, lx + 58f * s, ly + 35f * s, lw - 104f * s, 8f * s, sim.shield / Math.max(1f, sim.maxShield), Palette.SHIELD, 0.95f);
        font.drawRight(b, String.format(Locale.ROOT, "%.0f", sim.shield), lx + lw, ly + 28f * s, 0.22f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
        String weapon = sim.cannons > 0 ? "CANNONS x" + sim.cannons + "  ONLINE" : "NO CANNONS FITTED";
        font.draw(b, weapon, lx, ly + 60f * s, 0.21f * s, sim.cannons > 0 ? Palette.GREEN[0] : Palette.AMBER[0],
                sim.cannons > 0 ? Palette.GREEN[1] : Palette.AMBER[1], sim.cannons > 0 ? Palette.GREEN[2] : Palette.AMBER[2], 0.9f);
        if (sim.cannons > 0) {
            float cool = sim.fireCooldownTime > 0f ? 1f - Math.min(1f, sim.fireCooldown / sim.fireCooldownTime) : 1f;
            bar(b, lx, ly + 82f * s, lw, 4f * s, cool, Palette.ACCENT, 0.85f);
        }
        if (sim.hull < sim.maxHull * 0.3f && ((int) (time * 3f)) % 2 == 0) {
            bold.draw(b, "HULL CRITICAL", lx + lw - 110f * s, ly + 56f * s, 0.2f * s, Palette.RED[0], Palette.RED[1], Palette.RED[2], 0.95f);
        }

        // ---- right console: radar (design 1320,614) ----
        float rx = cockpitDesignX(RADAR_X, w, h), ry = cockpitDesignY(RADAR_Y, h);
        float rr = (RADAR_RADIUS - 8f) * sx;
        b.circle(rx, ry, rr, 0f, 0.02f, 0.07f, 0.09f, 0.55f);
        b.ring(rx, ry, rr - 2f * s, rr, 0f, 6.2831853f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.55f, 36);
        b.ring(rx, ry, rr * 0.5f, rr * 0.5f + 1.2f * s, 0f, 6.2831853f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.28f, 28);
        b.line(rx - rr, ry, rx + rr, ry, 1f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.22f);
        b.line(rx, ry - rr, rx, ry + rr, 1f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.22f);
        // Heading-up sweep line.
        float sweepAng = time * 1.6f;
        b.line(rx, ry, rx + (float) Math.cos(sweepAng) * rr, ry + (float) Math.sin(sweepAng) * rr, 1.4f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.5f);
        if (blips != null) {
            float yaw = (float) Math.toRadians(sim.yawDeg);
            float fY = (float) Math.sin(yaw), fZ = -(float) Math.cos(yaw);
            float rX = (float) Math.cos(yaw), rZ = (float) Math.sin(yaw);
            for (Blip bl : blips) {
                float dx = bl.x - sim.position.x, dz = bl.z - sim.position.z;
                float fwd = dx * fY + dz * fZ;
                float right = dx * rX + dz * rZ;
                float dist = (float) Math.sqrt(dx * dx + dz * dz);
                if (dist > RADAR_RANGE_M) {
                    continue;
                }
                float px = rx + (right / RADAR_RANGE_M) * rr;
                float py = ry - (fwd / RADAR_RANGE_M) * rr;
                boolean edge = px < rx - rr + 2f || px > rx + rr - 2f || py < ry - rr + 2f || py > ry + rr - 2f;
                if (edge) {
                    continue;
                }
                b.circle(px, py, dist < 60f ? 2.8f * s : 2.1f * s, 0f, bl.r, bl.g, bl.b, 0.95f);
            }
        }
        // Own ship marker at radar centre (small triangle/chevron).
        b.line(rx, ry - 5f * s, rx - 4f * s, ry + 4f * s, 1.8f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
        b.line(rx, ry - 5f * s, rx + 4f * s, ry + 4f * s, 1.8f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
        font.drawCentered(b, "RADAR 700m", rx, cockpitDesignY(688f, h), 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);

        // ---- window overlays: ship tag, score, lobby, reticle, brackets, dock ----
        float wx = cockpitDesignX(330f, w, h), wy = cockpitDesignY(104f, h);
        bold.draw(b, sim.shipName.toUpperCase(Locale.ROOT), wx, wy, 0.34f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
        font.draw(b, destinationLine, wx, wy + 30f * s, 0.21f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.85f);
        if (flightInfoLine != null && !flightInfoLine.isEmpty()) {
            font.draw(b, flightInfoLine, wx, wy + 52f * s, 0.2f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.9f);
        }
        if (careerLine != null && !careerLine.isEmpty()) {
            font.draw(b, careerLine, wx, wy + 72f * s, 0.19f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.88f);
        }
        float rxText = cockpitDesignX(1270f, w, h);
        bold.drawRight(b, "RAIDERS " + sim.kills, rxText, wy, 0.34f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.96f);
        if (lobbyCode != null && !lobbyCode.isEmpty()) {
            font.drawRight(b, "LOBBY " + lobbyCode, rxText, wy + 30f * s, 0.22f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.9f);
        }
        // Reticle.
        float pulse = 0.75f + 0.25f * (float) Math.sin(time * 4f);
        b.circle(cx, cy, 2.8f * s, 0f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.85f);
        for (int i = 0; i < 4; i++) {
            float ang = (float) (i * Math.PI * 0.5);
            float dx = (float) Math.cos(ang), dy = (float) Math.sin(ang);
            b.line(cx + dx * 14f * s, cy + dy * 14f * s, cx + dx * 30f * s, cy + dy * 30f * s, 1.8f * s,
                    Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.7f * pulse);
        }
        if (projector != null) {
            float[] p = new float[2];
            com.badlogic.gdx.math.Vector3 fwd = sim.forward(new com.badlogic.gdx.math.Vector3());
            for (OrbitTarget rd : targets) {
                if (rd == null || !rd.alive || !projector.project(rd.x, rd.y, rd.z, p)) {
                    continue;
                }
                float dist = (float) Math.sqrt((rd.x - sim.position.x) * (rd.x - sim.position.x)
                        + (rd.y - sim.position.y) * (rd.y - sim.position.y) + (rd.z - sim.position.z) * (rd.z - sim.position.z));
                float dot = ((rd.x - sim.position.x) * fwd.x + (rd.y - sim.position.y) * fwd.y + (rd.z - sim.position.z) * fwd.z) / Math.max(1f, dist);
                boolean locked = dot > OrbitSimulation.AIM_COS && dist < OrbitSimulation.FIRE_RANGE;
                float sz = Math.max(14f * s, (320f * s) / Math.max(40f, dist));
                float alpha = dist > 560f ? 0.45f : 0.9f;
                float c0 = locked ? Palette.RED[0] : Palette.AMBER[0];
                float c1 = locked ? Palette.RED[1] : Palette.AMBER[1];
                float c2 = locked ? Palette.RED[2] : Palette.AMBER[2];
                float k = Math.min(sz * 0.42f, 12f * s);
                b.frame(p[0] - sz, p[1] - sz, sz * 2f, sz * 2f, 1.3f * s, c0, c1, c2, 0.32f * alpha);
                b.rect(p[0] - sz, p[1] - sz, k, 2f * s, c0, c1, c2, alpha);
                b.rect(p[0] + sz - k, p[1] - sz, k, 2f * s, c0, c1, c2, alpha);
                b.rect(p[0] - sz, p[1] + sz - 2f * s, k, 2f * s, c0, c1, c2, alpha);
                b.rect(p[0] + sz - k, p[1] + sz - 2f * s, k, 2f * s, c0, c1, c2, alpha);
                bar(b, p[0] - sz, p[1] + sz + 4f * s, sz * 2f, 4f * s, rd.hp / rd.maxHp, Palette.RED, alpha);
                font.drawCentered(b, String.format(Locale.ROOT, "RAIDER %d  %dm%s", rd.id, Math.round(dist), locked ? "  LOCK" : ""),
                        p[0], p[1] - sz - 16f * s, 0.23f * s, c0, c1, c2, alpha);
            }
            if (sim.position.dst(OrbitSimulation.DOCK_POS) <= 260f
                    && projector.project(OrbitSimulation.DOCK_POS.x, OrbitSimulation.DOCK_POS.y, OrbitSimulation.DOCK_POS.z, p)) {
                b.frame(p[0] - 18f * s, p[1] - 18f * s, 36f * s, 36f * s, 1.4f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.8f);
                b.line(p[0] - 18f * s, p[1], p[0] + 18f * s, p[1], 1.2f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.8f);
                b.line(p[0], p[1] - 18f * s, p[0], p[1] + 18f * s, 1.2f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.8f);
                font.drawCentered(b, "DOCK BEACON  " + Math.round(sim.position.dst(OrbitSimulation.DOCK_POS)) + "m", p[0], p[1] + 26f * s, 0.23f * s,
                        Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.9f);
            }
        }
        if (dockHint != null && !dockHint.isEmpty()) {
            float pw = bold.width(dockHint, 0.36f * s) + 40f * s;
            float px = cx - pw * 0.5f, py = cockpitDesignY(426f, h);
            panel(b, px, py, pw, 44f * s, 0.72f);
            b.frame(px, py, pw, 44f * s, 1.5f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.7f);
            bold.drawCentered(b, dockHint, cx, py + 9f * s, 0.36f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 1f);
        }
        drawViewButton(b, bold, w, h, s, true);
        drawInteriorButton(b, bold, w, h, s, "INTERIOR  [F]");
        if (crewLine != null && !crewLine.isEmpty()) {
            font.draw(b, crewLine, wx, wy + 74f * s, 0.2f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.95f);
        }
        if (spotStatus != null && !spotStatus.isEmpty()) {
            font.drawCentered(b, spotStatus, cx, cockpitDesignY(396f, h), 0.27f * s, Palette.ACCENT[0], Palette.ACCENT[1],
                    Palette.ACCENT[2], 0.95f);
        }
        drawGuideCard(b, font, bold, w, h, s, true);
        drawPowerWidget(b, font, bold, sim.power, sim.gravCharge, w, h, s, true, selectedPowerChannel, time);
        font.drawCentered(b, "MOUSE steer | W/S throttle | A/D roll | SHIFT boost | LMB fire | X mine | M map | H comms | V chase | F interior | E dock | 1-4/[ ] power",
                cx, h - 24f * s, 0.19f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
        font.drawCentered(b, "ESC leave orbit", cx, h - 46f * s, 0.19f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.65f);
    }

    /** One circular instrument: bezel ticks, sweep arc, needle, label and digital value. */
    private static void drawDial(UiBatch b, FontAtlas font, FontAtlas bold, float cx, float cy, float r, float s, float frac,
                                 float[] col, String label, String value, String sub) {
        frac = Math.max(0f, Math.min(1f, frac));
        float start = (float) Math.toRadians(135);
        float sweep = (float) Math.toRadians(270);
        // Tick marks + dim back arc.
        b.ring(cx, cy, r - 2.5f * s, r, start, start + sweep, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.26f, 36);
        for (int i = 0; i <= 6; i++) {
            float a = start + sweep * (i / 6f);
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            b.line(cx + dx * (r - 9f * s), cy + dy * (r - 9f * s), cx + dx * (r - 4f * s), cy + dy * (r - 4f * s),
                    1.4f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.55f);
        }
        // Active arc + glow needle.
        if (frac > 0.005f) {
            b.ring(cx, cy, r - 7f * s, r - 1.5f * s, start, start + sweep * frac, col[0], col[1], col[2], 0.95f, 36);
        }
        float na = start + sweep * frac;
        float nx = (float) Math.cos(na), ny = (float) Math.sin(na);
        b.line(cx, cy, cx + nx * (r - 13f * s), cy + ny * (r - 13f * s), 2.6f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.92f);
        b.line(cx, cy, cx - nx * 6f * s, cy - ny * 6f * s, 2.6f * s, col[0], col[1], col[2], 0.85f);
        b.circle(cx, cy, 5f * s, 0f, col[0], col[1], col[2], 0.95f);
        b.circle(cx, cy, 2f * s, 0f, 0.03f, 0.05f, 0.07f, 0.95f);
        // Labels and readout.
        font.drawCentered(b, label, cx, cy - 34f * s, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
        bold.drawCentered(b, value, cx, cy + 12f * s, 0.36f * s, col[0], col[1], col[2], 1f);
        font.drawCentered(b, sub, cx, cy + 40f * s, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.82f);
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

    // ================================================================== reactor power widget (v0.7)

    /** Panel rect {x, y, w, h} for the reactor power widget in chase or cockpit layout. */
    public static float[] powerPanelRect(float w, float h, float s, boolean cockpit) {
        if (cockpit) {
            float sx = cockpitScaleX(w, h), sy = h / COCKPIT_DESIGN_H;
            return new float[] {cockpitDesignX(188f, w, h), cockpitDesignY(270f, h), POWER_W * sx, POWER_H * sy};
        }
        return new float[] {26f * s, 228f * s, POWER_W * s, POWER_H * s};
    }

    /** Row rect for channel 0..3 (ENG/WPN/SHD/GRAV) inside the power panel. */
    public static float[] powerRowRect(int channel, float w, float h, float s, boolean cockpit) {
        float[] p = powerPanelRect(w, h, s, cockpit);
        float ux = p[2] / POWER_W, uy = p[3] / POWER_H;
        return new float[] {p[0] + 10f * ux, p[1] + (38f + channel * 28f) * uy, (POWER_W - 20f) * ux, 25f * uy};
    }

    /** Minus/plus button rect for a channel row. */
    public static float[] powerButtonRect(int channel, boolean plus, float w, float h, float s, boolean cockpit) {
        float[] r = powerRowRect(channel, w, h, s, cockpit);
        float bw = r[2] * 0.085f;
        float bh = r[3] * 0.78f;
        float y = r[1] + (r[3] - bh) * 0.5f;
        float gap = r[2] * 0.012f;
        float incX = r[0] + r[2] - bw;
        float x = plus ? incX : incX - gap - bw;
        return new float[] {x, y, bw, bh};
    }

    /** Channel row under the pointer, or -1. */
    public static int powerRowAt(float mx, float my, float w, float h, float s, boolean cockpit) {
        for (int ch = 0; ch < 4; ch++) {
            float[] r = powerRowRect(ch, w, h, s, cockpit);
            if (mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3]) {
                return ch;
            }
        }
        return -1;
    }

    /** Pointer hit on the power widget: channel + delta (-1 minus, +1 plus, 0 select row), or null. */
    public static PowerHit powerHit(float mx, float my, float w, float h, float s, boolean cockpit) {
        int ch = powerRowAt(mx, my, w, h, s, cockpit);
        if (ch < 0) {
            return null;
        }
        if (inRect(mx, my, powerButtonRect(ch, true, w, h, s, cockpit))) {
            return new PowerHit(ch, 1);
        }
        if (inRect(mx, my, powerButtonRect(ch, false, w, h, s, cockpit))) {
            return new PowerHit(ch, -1);
        }
        return new PowerHit(ch, 0);
    }

    private static boolean inRect(float mx, float my, float[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    private static float[] powerColor(int channel) {
        return switch (channel) {
            case 0 -> Palette.ACCENT;
            case 1 -> Palette.GOLD;
            case 2 -> Palette.SHIELD;
            default -> Palette.ENERGY;
        };
    }

    private static String powerEffect(ShipPower p, int channel, float gravCharge) {
        return switch (channel) {
            case 0 -> String.format(Locale.ROOT, "SPD %d%%", Math.round(p.speedMult() * 100f));
            case 1 -> p.weaponsOnline() ? String.format(Locale.ROOT, "RATE %d%%", Math.round(p.fireRateMult() * 100f)) : "OFFLINE";
            case 2 -> p.shieldCapacityMult() > 0f
                    ? String.format(Locale.ROOT, "CAP %d%%", Math.round(p.shieldCapacityMult() * 100f)) : "OFFLINE";
            default -> gravCharge >= 1f ? "READY"
                    : (p.gravRatePerSec() <= 0f ? "OFFLINE"
                    : String.format(Locale.ROOT, "%ds", Math.max(1, Math.round(p.gravChargeSeconds() * (1f - gravCharge)))));
        };
    }

    /**
     * Draws the Starfield-style reactor allocation panel: four channel rows with pips, effect
     * readouts, touch +/- buttons and the selected-row highlight. Works over chase space and the
     * cockpit canopy frame (top-left of the window, clear of the instruments and reticle).
     */
    public static void drawPowerWidget(UiBatch b, FontAtlas font, FontAtlas bold, ShipPower power, float gravCharge,
                                       float w, float h, float s, boolean cockpit, int selected, float time) {
        if (power == null) {
            return;
        }
        float[] p = powerPanelRect(w, h, s, cockpit);
        panel(b, p[0], p[1], p[2], p[3], 0.74f);
        float ux = p[2] / POWER_W, uy = p[3] / POWER_H;
        bold.draw(b, "REACTOR", p[0] + 12f * ux, p[1] + 8f * uy, 0.23f * s * (cockpit ? 0.9f : 1f),
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        String cap = power.totalUsed() + "/" + power.capacity() + " PIPS";
        font.draw(b, cap, p[0] + 102f * ux, p[1] + 10f * uy, 0.2f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
        if (gravCharge >= 1f) {
            bold.drawRight(b, "GRAV READY", p[0] + (POWER_W - 12f) * ux, p[1] + 9f * uy, 0.2f * s,
                    Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.9f + 0.1f * (float) Math.sin(time * 4f));
        } else {
            font.drawRight(b, "GRAV " + Math.round(Math.max(0f, Math.min(1f, gravCharge)) * 100f) + "%",
                    p[0] + (POWER_W - 12f) * ux, p[1] + 10f * uy, 0.2f * s, Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.9f);
        }
        for (int ch = 0; ch < 4; ch++) {
            float[] r = powerRowRect(ch, w, h, s, cockpit);
            float[] col = powerColor(ch);
            boolean sel = ch == selected;
            if (sel) {
                b.rect(r[0], r[1], r[2], r[3], col[0], col[1], col[2], 0.13f);
                b.frame(r[0], r[1], r[2], r[3], 1.2f, col[0], col[1], col[2], 0.55f);
            }
            ShipPower.Channel channel = ShipPower.Channel.values()[ch];
            bold.draw(b, channel.code, r[0] + 6f * ux, r[1] + 6f * uy, 0.22f * s, col[0], col[1], col[2], 0.95f);
            // Four pip sockets; filled pips show the allocation.
            int pips = power.pips(channel);
            float pipW = r[2] * 0.058f, pipH = r[3] * 0.5f, gap = r[2] * 0.014f;
            float px = r[0] + r[2] * 0.2f, py = r[1] + (r[3] - pipH) * 0.5f;
            for (int k = 0; k < ShipPower.MAX_PER_CHANNEL; k++) {
                float x = px + k * (pipW + gap);
                b.rect(x, py, pipW, pipH, 0.08f, 0.11f, 0.15f, 0.9f);
                if (k < pips) {
                    b.rect(x, py, pipW, pipH, col[0], col[1], col[2], 0.95f);
                }
                b.frame(x, py, pipW, pipH, 1f, col[0], col[1], col[2], k < pips ? 0.8f : 0.28f);
            }
            font.draw(b, powerEffect(power, ch, gravCharge), r[0] + r[2] * 0.48f, r[1] + 6f * uy, 0.19f * s,
                    Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], powerEffect(power, ch, gravCharge).equals("OFFLINE")
                            ? 0.55f : 0.85f);
            // Touch minus/plus buttons.
            float[] dec = powerButtonRect(ch, false, w, h, s, cockpit);
            float[] inc = powerButtonRect(ch, true, w, h, s, cockpit);
            boolean decOn = power.canDecrease(channel);
            boolean incOn = power.canIncrease(channel);
            b.rect(dec[0], dec[1], dec[2], dec[3], col[0], col[1], col[2], decOn ? 0.22f : 0.06f);
            b.frame(dec[0], dec[1], dec[2], dec[3], 1f, col[0], col[1], col[2], decOn ? 0.65f : 0.2f);
            bold.drawCentered(b, "-", dec[0] + dec[2] * 0.5f, dec[1] + dec[3] * 0.2f, 0.22f * s,
                    col[0], col[1], col[2], decOn ? 0.95f : 0.3f);
            b.rect(inc[0], inc[1], inc[2], inc[3], col[0], col[1], col[2], incOn ? 0.22f : 0.06f);
            b.frame(inc[0], inc[1], inc[2], inc[3], 1f, col[0], col[1], col[2], incOn ? 0.65f : 0.2f);
            bold.drawCentered(b, "+", inc[0] + inc[2] * 0.5f, inc[1] + inc[3] * 0.2f, 0.22f * s,
                    col[0], col[1], col[2], incOn ? 0.95f : 0.3f);
        }
        font.draw(b, "1-4 select  |  [ ] or LEFT/RIGHT adjust  |  tap +/-", p[0] + 12f * ux, p[1] + (POWER_H - 17f) * uy,
                0.16f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
    }

    // ================================================================== docked panel (v0.7)

    public static float[] dockPanelRect(float w, float h, float s) {
        float pw = 680f * s, ph = 380f * s;
        float x = Math.max(12f * s, (w - pw) * 0.5f);
        float y = Math.max(24f * s, (h - ph) * 0.5f);
        return new float[] {x, y, pw, ph};
    }

    public static float[] dockCloseRect(float w, float h, float s) {
        float[] p = dockPanelRect(w, h, s);
        return new float[] {p[0] + p[2] - 44f * s, p[1] + 10f * s, 32f * s, 26f * s};
    }

    public static float[] dockActionRect(int slot, float w, float h, float s) {
        float[] p = dockPanelRect(w, h, s);
        return new float[] {p[0] + 18f * s, p[1] + (82f + slot * 46f) * s, 300f * s, 40f * s};
    }

    public static float[] dockOfferRect(int index, float w, float h, float s) {
        float[] p = dockPanelRect(w, h, s);
        return new float[] {p[0] + 338f * s, p[1] + (110f + index * 46f) * s, 322f * s, 42f * s};
    }

    /** Action code shown in a slot for the current panel state, or -1 when the slot is empty. */
    public static int dockActionCode(DockPanelState st, int slot) {
        if (st == null) {
            return -1;
        }
        int next = 0;
        if (st.passenger) {
            return slot == 0 ? HIT_LEAVE : -1;
        }
        if (st.playerShip) {
            if (slot == next++) {
                return HIT_BOARD;
            }
        } else if (st.npc) {
            if (slot == next++) {
                return HIT_BOARD;
            }
            if (st.trader && slot == next++) {
                return HIT_TRADE;
            }
            if (!st.trader && st.capturedRaider && slot == next++) {
                return HIT_COMMANDEER;
            }
        }
        if (st.nearbyGuestName != null && !st.nearbyGuestName.isBlank() && slot == next) {
            return HIT_INVITE;
        }
        return -1;
    }

    public static String dockActionLabel(DockPanelState st, int code) {
        return switch (code) {
            case HIT_BOARD -> st.playerShip ? "COME ABOARD  [B]" : "BOARD  [B]";
            case HIT_TRADE -> "TRADE  [T]";
            case HIT_COMMANDEER -> "COMMANDEER  [C]";
            case HIT_INVITE -> "INVITE " + st.nearbyGuestName.toUpperCase(Locale.ROOT) + "  [I]";
            case HIT_LEAVE -> "LEAVE SHIP  [L]";
            default -> "";
        };
    }

    /** Pointer hit-test for the dock panel: action code, HIT_OFFER_BASE+offer index, or HIT_NONE. */
    public static int dockHit(float mx, float my, float w, float h, float s, DockPanelState st) {
        if (st == null) {
            return HIT_NONE;
        }
        if (inRect(mx, my, dockCloseRect(w, h, s))) {
            return HIT_CLOSE;
        }
        for (int slot = 0; slot < 5; slot++) {
            int code = dockActionCode(st, slot);
            if (code >= 0 && inRect(mx, my, dockActionRect(slot, w, h, s))) {
                return code;
            }
        }
        if (st.trader) {
            for (int i = 0; i < TradeOffer.values().length; i++) {
                if (inRect(mx, my, dockOfferRect(i, w, h, s))) {
                    return HIT_OFFER_BASE + i;
                }
            }
        }
        return HIT_NONE;
    }

    public static String tradeCostLabel(TradeOffer offer) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < offer.costItems.length; i++) {
            if (i > 0) {
                sb.append(" + ");
            }
            sb.append(offer.costCounts[i]).append(' ').append(offer.costItems[i].shortName.toUpperCase(Locale.ROOT));
        }
        return sb.toString();
    }

    /** Draws the docked panel: target header, action buttons, trade offer list and status line. */
    public static void renderDockPanel(UiBatch b, FontAtlas font, FontAtlas bold, DockPanelState st,
                                       float w, float h, float s) {
        if (st == null) {
            return;
        }
        float[] p = dockPanelRect(w, h, s);
        panel(b, p[0], p[1], p[2], p[3], 0.9f);
        b.frame(p[0], p[1], p[2], p[3], 1.8f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.75f);
        bold.draw(b, st.title.toUpperCase(Locale.ROOT), p[0] + 18f * s, p[1] + 14f * s, 0.4f * s,
                Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 1f);
        font.draw(b, st.subtitle, p[0] + 18f * s, p[1] + 50f * s, 0.26f * s,
                Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
        float[] close = dockCloseRect(w, h, s);
        b.rect(close[0], close[1], close[2], close[3], Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.8f);
        b.frame(close[0], close[1], close[2], close[3], 1.2f, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.6f);
        bold.drawCentered(b, "X", close[0] + close[2] * 0.5f, close[1] + 5f * s, 0.24f * s,
                Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.95f);
        // Action buttons.
        for (int slot = 0; slot < 5; slot++) {
            int code = dockActionCode(st, slot);
            if (code < 0) {
                continue;
            }
            float[] r = dockActionRect(slot, w, h, s);
            boolean enabled = true;
            if (code == HIT_TRADE) {
                enabled = false;
                for (boolean ok : st.offerAffordable) {
                    enabled |= ok;
                }
            }
            float[] col = code == HIT_COMMANDEER ? Palette.GOLD : (code == HIT_LEAVE ? Palette.AMBER : Palette.ACCENT);
            b.rect(r[0], r[1], r[2], r[3], col[0], col[1], col[2], enabled ? 0.16f : 0.05f);
            b.frame(r[0], r[1], r[2], r[3], 1.3f, col[0], col[1], col[2], enabled ? 0.7f : 0.25f);
            bold.draw(b, dockActionLabel(st, code), r[0] + 14f * s, r[1] + 9f * s, 0.28f * s,
                    col[0], col[1], col[2], enabled ? 0.98f : 0.4f);
        }
        // Right column: trade offers or target info.
        float rx = p[0] + 338f * s;
        if (st.trader) {
            bold.draw(b, "TRADE OFFERS", rx, p[1] + 86f * s, 0.26f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.95f);
            for (int i = 0; i < TradeOffer.values().length; i++) {
                TradeOffer offer = TradeOffer.values()[i];
                float[] r = dockOfferRect(i, w, h, s);
                boolean ok = i < st.offerAffordable.length && st.offerAffordable[i];
                boolean sel = i == st.selectedOffer;
                float[] col = ok ? Palette.GREEN : Palette.DIM;
                b.rect(r[0], r[1], r[2], r[3], col[0], col[1], col[2], ok ? 0.10f : 0.04f);
                b.frame(r[0], r[1], r[2], r[3], sel ? 1.6f : 1f, col[0], col[1], col[2], ok ? 0.6f : 0.22f);
                bold.draw(b, offer.label.toUpperCase(Locale.ROOT), r[0] + 10f * s, r[1] + 4f * s, 0.22f * s,
                        col[0], col[1], col[2], ok ? 0.96f : 0.5f);
                font.draw(b, tradeCostLabel(offer), r[0] + 10f * s, r[1] + 22f * s, 0.19f * s,
                        Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], ok ? 0.88f : 0.45f);
            }
        } else {
            bold.draw(b, "VESSEL INFO", rx, p[1] + 86f * s, 0.26f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
            List<String> lines = TextUtil.wrap((text, sc) -> font.width(text, sc), st.info, 0.23f * s, 306f * s);
            float ty = p[1] + 120f * s;
            for (int i = 0; i < Math.min(lines.size(), 8); i++) {
                font.draw(b, lines.get(i), rx, ty + i * 25f * s, 0.23f * s,
                        Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
            }
        }
        if (st.status != null && !st.status.isEmpty()) {
            font.draw(b, st.status, p[0] + 18f * s, p[1] + 348f * s, 0.23f * s,
                    Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2], 0.95f);
        }
        font.drawCentered(b, "B board/trade  |  C commandeer  |  I invite crew  |  L leave  |  E close", p[0] + p[2] * 0.5f,
                p[1] + p[3] - 24f * s, 0.18f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.78f);
    }

    // ================================================================== walk-around interior HUD (v0.7)

    public static float[] interiorRoomPanelRect(float w, float h, float s) {
        return new float[] {26f * s, 18f * s, 440f * s, 122f * s};
    }

    public static float[] interiorCrewPanelRect(float w, float h, float s, int rows) {
        float ph = (46f + Math.max(1, rows) * 26f) * s;
        return new float[] {w - 306f * s, 18f * s, 280f * s, ph};
    }

    public static float[] interiorPromptRect(float w, float h, float s) {
        float pw = 460f * s;
        return new float[] {(w - pw) * 0.5f, h - 132f * s, pw, 46f * s};
    }

    /**
     * Draws the first-person interior overlay: ship/room header with flavour copy, crew manifest,
     * crosshair, interaction prompt and control hints. The room itself is rendered in 3D behind.
     */
    public static void renderInterior(UiBatch b, FontAtlas font, FontAtlas bold, InteriorHudState st,
                                      float w, float h, float s, float time) {
        if (st == null) {
            return;
        }
        float[] rp = interiorRoomPanelRect(w, h, s);
        panel(b, rp[0], rp[1], rp[2], rp[3], 0.72f);
        b.frame(rp[0], rp[1], rp[2], rp[3], 1.4f, st.accentR, st.accentG, st.accentB, 0.7f);
        bold.draw(b, st.roomTitle.toUpperCase(Locale.ROOT), rp[0] + 16f * s, rp[1] + 12f * s, 0.38f * s,
                st.accentR, st.accentG, st.accentB, 1f);
        font.draw(b, st.shipName.toUpperCase(Locale.ROOT) + "  |  " + st.roomCode, rp[0] + 16f * s, rp[1] + 48f * s,
                0.23f * s, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.9f);
        List<String> lines = TextUtil.wrap((text, sc) -> font.width(text, sc), st.flavour, 0.21f * s, 404f * s);
        for (int i = 0; i < Math.min(lines.size(), 2); i++) {
            font.draw(b, lines.get(i), rp[0] + 16f * s, rp[1] + 76f * s + i * 22f * s, 0.21f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.98f);
        }
        // Crew manifest.
        List<String> crew = st.crew;
        float[] cp = interiorCrewPanelRect(w, h, s, Math.max(1, crew.size()));
        panel(b, cp[0], cp[1], cp[2], cp[3], 0.72f);
        bold.draw(b, "ABOARD", cp[0] + 12f * s, cp[1] + 10f * s, 0.23f * s, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2], 0.95f);
        if (crew.isEmpty()) {
            font.draw(b, "NO CREW ABOARD", cp[0] + 12f * s, cp[1] + 42f * s, 0.2f * s,
                    Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.8f);
        } else {
            for (int i = 0; i < Math.min(crew.size(), 6); i++) {
                font.draw(b, crew.get(i), cp[0] + 12f * s, cp[1] + 42f * s + i * 26f * s, 0.25f * s,
                        Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2], 0.95f);
            }
        }
        // Soft crosshair (small dot so it never fights the 3D room).
        float cx = w * 0.5f, cy = h * 0.5f;
        float pulse = 0.65f + 0.2f * (float) Math.sin(time * 3f);
        b.circle(cx, cy, 2.4f * s, 0f, st.accentR, st.accentG, st.accentB, 0.7f * pulse);
        b.ring(cx, cy, 6f * s, 7.5f * s, 0f, 6.2831853f, st.accentR, st.accentG, st.accentB, 0.35f, 20);
        if (st.prompt != null && !st.prompt.isEmpty()) {
            float[] pr = interiorPromptRect(w, h, s);
            panel(b, pr[0], pr[1], pr[2], pr[3], 0.72f);
            b.frame(pr[0], pr[1], pr[2], pr[3], 1.4f, st.accentR, st.accentG, st.accentB, 0.75f);
            // Brightened accent text keeps the prompt readable (and bright enough for image QC) on every room tint.
            bold.drawCentered(b, st.prompt, cx, pr[1] + 11f * s, 0.27f * s,
                    Math.min(1f, st.accentR * 0.55f + 0.45f), Math.min(1f, st.accentG * 0.55f + 0.45f),
                    Math.min(1f, st.accentB * 0.55f + 0.45f), 1f);
        }
        font.drawCentered(b, st.hint, cx, h - 36f * s, 0.22f * s, Palette.DIM[0], Palette.DIM[1], Palette.DIM[2], 0.85f);
    }
}
