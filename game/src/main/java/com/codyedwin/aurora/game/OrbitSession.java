package com.codyedwin.aurora.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import com.codyedwin.aurora.audio.AudioSystem;
import com.codyedwin.aurora.audio.SoundId;
import com.codyedwin.aurora.core.math.Easing;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.gameplay.input.OrbitTouchInput;
import com.codyedwin.aurora.gameplay.orbit.OrbitEvent;
import com.codyedwin.aurora.gameplay.orbit.OrbitSimulation;
import com.codyedwin.aurora.gameplay.orbit.OrbitTarget;
import com.codyedwin.aurora.render.Camera;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.render.Renderer;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.ui.FontAtlas;
import com.codyedwin.aurora.ui.OrbitHud;
import com.codyedwin.aurora.ui.Palette;
import com.codyedwin.aurora.ui.UiBatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Presentation + controller for Vesper Orbit: owns an {@link OrbitSimulation} flown with the player's
 * built ship, a smoothed third-person chase camera, FX (pulse bolts, impact sparks, explosions,
 * engine trail), event-to-audio routing and the {@link OrbitHud}. Rendering of space itself is
 * delegated to {@link OrbitScene}.
 */
public final class OrbitSession implements Disposable {
    private static final int MAX_FX = 420;

    private static final class Fx {
        float x, y, z, vx, vy, vz, life, maxLife, size, r, g, b, a;
        boolean additive = true;
    }

    public final OrbitSimulation sim;
    private final OrbitScene sceneBuilder;
    private final Renderer renderer;
    private final AudioSystem audio;
    private final OrbitHud hud = new OrbitHud();
    private final UiBatch ui;
    private final FontAtlas font;
    private final FontAtlas boldFont;
    private final String lobbyCode;
    private final SharedOrbitLink link;
    private final int cockpitFrameTexture;
    private boolean cockpitView;
    private final Vector3 camLocal = new Vector3();
    private final List<OrbitHud.Blip> radarBlips = new ArrayList<>();
    private final List<OrbitTarget> targetViews = new ArrayList<>();
    private final List<OrbitTarget> internalTargets = new ArrayList<>();
    /** Optional touch overlay source (Android); drawn over the HUD while visible. */
    private OrbitTouchInput touchInput;
    /** Smoothed copies of the replicated remote ships (host snapshots arrive at ~10 Hz). */
    private final java.util.Map<Integer, SharedOrbitLink.RemoteShip> smoothedRemote = new java.util.LinkedHashMap<>();
    private final List<SharedOrbitLink.RemoteShip> visibleRemote = new ArrayList<>();
    private float poseUploadTimer;
    private final List<Fx> fx = new ArrayList<>();
    private final Random fxRnd = new Random(0xB0A7L);
    // Smoothed chase-camera state.
    private float camYaw, camPitch, camRoll, camFov = 68f;
    private final Matrix4 camRot = new Matrix4();
    private final Quaternion camQuat = new Quaternion();
    private final Vector3 fwd = new Vector3();
    private final Vector3 up = new Vector3();
    private final Vector3 tmp = new Vector3();
    private final float[] proj = new float[2];

    public OrbitSession(Renderer renderer, Content content, AudioSystem audio, ShipBlueprint blueprint, String lobbyCode) {
        this(renderer, content, audio, blueprint, lobbyCode, null);
    }

    /**
     * @param link shared sandbox world bridge (null for standalone/scripted orbit): enables remote
     *             ships, shared raider targets, replicated fire hits and orbit pose uploads.
     */
    public OrbitSession(Renderer renderer, Content content, AudioSystem audio, ShipBlueprint blueprint, String lobbyCode,
                        SharedOrbitLink link) {
        this.renderer = renderer;
        this.audio = audio;
        this.lobbyCode = lobbyCode == null ? "" : lobbyCode;
        this.link = link;
        this.sim = new OrbitSimulation(20261L, blueprint);
        if (link != null) {
            sim.setExternalTargets(targetViews);
        }
        this.sceneBuilder = new OrbitScene(content);
        this.ui = new UiBatch(renderer.shaders());
        this.font = FontAtlas.load("ui_font");
        this.boldFont = FontAtlas.load("ui_font_bold");
        this.cockpitFrameTexture = content.uiTexture("cockpit_frame").handle();
        camYaw = sim.yawDeg;
        camPitch = sim.pitchDeg;
        camRoll = sim.rollDeg;
    }

    /** True while flying from the first-person cockpit instead of the third-person chase camera. */
    public boolean isCockpitView() {
        return cockpitView;
    }

    public void setCockpitView(boolean cockpit) {
        this.cockpitView = cockpit;
    }

    /** Switches between chase camera and first-person cockpit; returns the new state. */
    public boolean toggleCockpitView() {
        cockpitView = !cockpitView;
        return cockpitView;
    }

    /**
     * Smooths replicated remote ship poses between host snapshots: positions blend exponentially
     * (frame-rate independent) and rotations interpolate along the shortest arc. New ships snap to
     * their first received pose; docked ships are dropped immediately.
     */
    private void smoothRemoteShips(float dt) {
        List<SharedOrbitLink.RemoteShip> latest = link.remoteShips();
        visibleRemote.clear();
        float alpha = 1f - (float) Math.exp(-Math.max(dt, 0f) * 14f);
        java.util.Iterator<java.util.Map.Entry<Integer, SharedOrbitLink.RemoteShip>> it = smoothedRemote.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<Integer, SharedOrbitLink.RemoteShip> en = it.next();
            boolean present = false;
            for (SharedOrbitLink.RemoteShip rs : latest) {
                if (rs.ownerId == en.getKey()) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                it.remove();
            }
        }
        for (SharedOrbitLink.RemoteShip rs : latest) {
            SharedOrbitLink.RemoteShip sm = smoothedRemote.get(rs.ownerId);
            if (sm == null) {
                sm = new SharedOrbitLink.RemoteShip();
                sm.ownerId = rs.ownerId;
                sm.x = rs.x;
                sm.y = rs.y;
                sm.z = rs.z;
                sm.yawDeg = rs.yawDeg;
                sm.pitchDeg = rs.pitchDeg;
                sm.rollDeg = rs.rollDeg;
                sm.throttle = rs.throttle;
                smoothedRemote.put(rs.ownerId, sm);
            } else {
                // Blend toward the authoritative replicated pose; snap on large teleports (> 400 m, e.g. launch).
                float dx = rs.x - sm.x, dy = rs.y - sm.y, dz = rs.z - sm.z;
                float jump = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (jump > 400f) {
                    sm.x = rs.x;
                    sm.y = rs.y;
                    sm.z = rs.z;
                    sm.yawDeg = rs.yawDeg;
                    sm.pitchDeg = rs.pitchDeg;
                    sm.rollDeg = rs.rollDeg;
                } else {
                    sm.x += dx * alpha;
                    sm.y += dy * alpha;
                    sm.z += dz * alpha;
                    sm.yawDeg += shortestAngle(rs.yawDeg - sm.yawDeg) * alpha;
                    sm.pitchDeg += shortestAngle(rs.pitchDeg - sm.pitchDeg) * alpha;
                    sm.rollDeg += shortestAngle(rs.rollDeg - sm.rollDeg) * alpha;
                }
                sm.throttle = rs.throttle;
            }
            sm.name = rs.name;
            sm.blueprint = rs.blueprint;
            visibleRemote.add(sm);
        }
    }

    private static float shortestAngle(float deg) {
        float a = deg % 360f;
        if (a > 180f) {
            a -= 360f;
        } else if (a < -180f) {
            a += 360f;
        }
        return a;
    }

    /** Advances flight/combat, FX, audio and the chase camera. */
    public void update(float dt, InputState in) {
        if (link != null) {
            // Refresh replicated targets/HP before firing so aim-cone hits use current positions.
            link.refreshTargets(targetViews);
            sim.setExternalTargets(targetViews);
            sim.kills = link.sharedKills();
            smoothRemoteShips(dt);
        }
        sim.update(dt, in);
        processEvents();
        updateFx(dt);
        updateCamera(dt);
        if (link != null) {
            poseUploadTimer += dt;
            if (poseUploadTimer >= 0.08f) {
                poseUploadTimer = 0f;
                link.publishOrbitPose(sim.position.x, sim.position.y, sim.position.z,
                        sim.yawDeg, sim.pitchDeg, sim.rollDeg, sim.throttle);
            }
        }
    }

    private void processEvents() {
        for (OrbitEvent e : sim.events()) {
            switch (e.type) {
                case SHOT -> {
                    audio.play(SoundId.RIFLE_SHOT, 0.5f, 0.82f + fxRnd.nextFloat() * 0.12f);
                    spawnBolt(e.x, e.y, e.z, e.nx, e.ny, e.nz, 0.55f, 0.9f, 1.0f, 420f, 0.42f, 0.55f);
                }
                case HIT_RAIDER -> {
                    audio.play(SoundId.HIT_ENEMY, 0.55f, 0.9f + fxRnd.nextFloat() * 0.15f);
                    spawnSparks(e.x, e.y, e.z, 1.0f, 0.72f, 0.35f, 14, 6f, 0.45f);
                    fxBurst(e.x, e.y, e.z, 0.9f, 0.8f, 0.6f, 1.6f, 0.16f);
                }
                case KILL -> {
                    audio.play(SoundId.ENEMY_DIED, 0.8f, 0.95f);
                    spawnSparks(e.x, e.y, e.z, 1.0f, 0.55f, 0.25f, 34, 10f, 0.85f);
                    fxBurst(e.x, e.y, e.z, 1.0f, 0.62f, 0.3f, 4.2f, 0.36f);
                }
                case SHARED_HIT -> {
                    audio.play(SoundId.HIT_ENEMY, 0.55f, 0.9f + fxRnd.nextFloat() * 0.15f);
                    spawnSparks(e.x, e.y, e.z, 1.0f, 0.72f, 0.35f, 14, 6f, 0.45f);
                    fxBurst(e.x, e.y, e.z, 0.9f, 0.8f, 0.6f, 1.6f, 0.16f);
                    if (link != null) {
                        link.onSharedHit(e.a, e.value);
                    }
                }
                case ENEMY_SHOT -> {
                    audio.play(SoundId.ENEMY_ATTACK, 0.35f, 1.05f);
                    float len = (float) Math.sqrt(e.nx * e.nx + e.ny * e.ny + e.nz * e.nz);
                    if (len > 1e-3f) {
                        spawnBolt(e.x, e.y, e.z, -e.nx / len, -e.ny / len, -e.nz / len, 1.0f, 0.32f, 0.16f, 300f, 0.55f, 0.5f);
                    }
                }
                case PLAYER_HIT -> audio.play(SoundId.PLAYER_HIT, 0.7f, 1f);
                case HIT_ASTEROID -> {
                    audio.play(SoundId.HIT_WORLD, 0.4f, 1.1f);
                    spawnSparks(e.x, e.y, e.z, 0.75f, 0.68f, 0.58f, 9, 4f, 0.4f);
                }
                case DOCK -> audio.play(SoundId.INTERACT, 0.8f, 1f);
                case PLAYER_DIED -> audio.play(SoundId.PLAYER_DIED, 0.9f, 0.85f);
            }
        }
    }

    private void spawnBolt(float x, float y, float z, float dx, float dy, float dz, float r, float g, float b,
                           float speed, float life, float size) {
        Fx p = newFx();
        p.x = x;
        p.y = y;
        p.z = z;
        p.vx = dx * speed;
        p.vy = dy * speed;
        p.vz = dz * speed;
        p.life = p.maxLife = life;
        p.size = size;
        p.r = r;
        p.g = g;
        p.b = b;
        p.a = 1f;
    }

    private void fxBurst(float x, float y, float z, float r, float g, float b, float size, float life) {
        Fx p = newFx();
        p.x = x;
        p.y = y;
        p.z = z;
        p.life = p.maxLife = life;
        p.size = size;
        p.r = r;
        p.g = g;
        p.b = b;
        p.a = 0.85f;
    }

    private void spawnSparks(float x, float y, float z, float r, float g, float b, int count, float speed, float life) {
        for (int i = 0; i < count; i++) {
            Fx p = newFx();
            float sx = fxRnd.nextFloat() * 2f - 1f, sy = fxRnd.nextFloat() * 2f - 1f, sz = fxRnd.nextFloat() * 2f - 1f;
            float sp = speed * (0.35f + fxRnd.nextFloat() * 0.8f);
            p.x = x;
            p.y = y;
            p.z = z;
            p.vx = sx * sp;
            p.vy = sy * sp;
            p.vz = sz * sp;
            p.life = p.maxLife = life * (0.55f + fxRnd.nextFloat() * 0.7f);
            p.size = 0.28f + fxRnd.nextFloat() * 0.35f;
            p.r = r;
            p.g = g;
            p.b = b;
            p.a = 0.95f;
        }
    }

    private Fx newFx() {
        if (fx.size() >= MAX_FX) {
            fx.remove(0);
        }
        Fx p = new Fx();
        fx.add(p);
        return p;
    }

    private void updateFx(float dt) {
        for (int i = fx.size() - 1; i >= 0; i--) {
            Fx p = fx.get(i);
            p.life -= dt;
            if (p.life <= 0f) {
                fx.remove(i);
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
        }
        // Engine trail: steady additive cyan/orange glow streaming behind the ship.
        if (sim.alive) {
            Matrix4 m = new Matrix4();
            OrbitScene.shipTransform(sim, m);
            Vector3 behind = new Vector3(0f, 0f, 3.4f).mul(m);
            int trail = sim.boosting ? 5 : 2;
            for (int i = 0; i < trail; i++) {
                Fx p = newFx();
                p.x = behind.x + (fxRnd.nextFloat() - 0.5f) * 1.1f;
                p.y = behind.y + (fxRnd.nextFloat() - 0.5f) * 0.8f;
                p.z = behind.z + (fxRnd.nextFloat() - 0.5f) * 1.1f;
                p.vx = -sim.velocity.x * 0.12f + (fxRnd.nextFloat() - 0.5f) * 2f;
                p.vy = -sim.velocity.y * 0.12f + (fxRnd.nextFloat() - 0.5f) * 2f;
                p.vz = -sim.velocity.z * 0.12f + (fxRnd.nextFloat() - 0.5f) * 2f;
                p.life = p.maxLife = 0.45f + fxRnd.nextFloat() * 0.25f;
                p.size = (sim.boosting ? 0.9f : 0.55f) + fxRnd.nextFloat() * 0.3f;
                p.r = sim.boosting ? 1.0f : 0.45f;
                p.g = sim.boosting ? 0.62f : 0.85f;
                p.b = sim.boosting ? 0.25f : 1.0f;
                p.a = 0.7f;
            }
        }
    }

    /** Fills the render scene with space, planet, station, asteroids, ship, raiders and FX. */
    public void populateScene(RenderScene scene, float dt) {
        if (link != null) {
            sceneBuilder.populate(sim, scene, visibleRemote, targetViews, cockpitView);
        } else {
            sceneBuilder.populate(sim, scene, null, null, cockpitView);
        }
        for (Fx p : fx) {
            float f = Math.max(0f, p.life / p.maxLife);
            RenderScene.ParticleBatch batch = scene.particles(p.additive);
            batch.add(p.x, p.y, p.z, p.size, p.r, p.g, p.b, p.a * f, 1f, 0f, 0f, 0f);
        }
    }

    private void updateCamera(float dt) {
        Camera cam = lastCamera;
        if (cockpitView) {
            // First-person pilot seat: tighter look tracking so steering feels direct, ship roll
            // carried into the horizon, throttle/boost FOV kick and subtle engine/turbulence shake.
            camYaw = Easing.damp(camYaw, sim.yawDeg, 12f, dt);
            camPitch = Easing.damp(camPitch, sim.pitchDeg, 12f, dt);
            camRoll = Easing.damp(camRoll, sim.rollDeg, 9f, dt);
            float targetFov = 72f + sim.throttle * 6f + (sim.boosting ? 9f : 0f);
            camFov = Easing.damp(camFov, targetFov, 5f, dt);
            float t = sim.time;
            float spd = Math.min(1f, sim.speed / Math.max(1f, sim.maxSpeed));
            float hit = sim.hitCooldown > 0.75f ? Math.min(1f, (sim.hitCooldown - 0.75f) / 0.6f) : 0f;
            float amp = 1f + (sim.boosting ? 1.8f : 0f) + hit * 5.5f;
            float shakeRoll = ((float) Math.sin(t * 37f) * 0.22f * spd + (float) Math.sin(t * 15.7f) * 0.08f) * amp
                    + (float) Math.sin(t * 61f) * hit * 0.9f;
            float shakeYaw = ((float) Math.sin(t * 29f + 0.7f) * 0.13f * spd + (float) Math.sin(t * 12.3f) * 0.06f) * amp;
            float shakePitch = ((float) Math.sin(t * 33f + 1.9f) * 0.11f * spd) * amp;
            camRot.idt().rotate(Vector3.Y, -camYaw + shakeYaw).rotate(Vector3.X, camPitch + shakePitch).rotate(Vector3.Z, camRoll + shakeRoll);
            camRot.getRotation(camQuat, true);
            if (cam == null) {
                return;
            }
            cam.rotation.set(camQuat);
            cam.forward(fwd);
            cam.up(up);
            // Seat position in ship-local space: slightly above and behind the cockpit centre.
            float bob = (float) Math.sin(t * 23f) * 0.014f * spd + (float) Math.sin(t * 47f + 0.4f) * 0.008f * (sim.boosting ? 2f : 1f);
            camLocal.set(0f, 0.62f + bob + hit * 0.03f * (float) Math.sin(t * 54f), 0.18f);
            cam.position.set(sim.position).add(camLocal.mul(camRot));
            cam.fovDeg = camFov;
            cam.near = 0.08f;
            cam.far = 14000f;
            return;
        }
        camYaw = Easing.damp(camYaw, sim.yawDeg, 6f, dt);
        camPitch = Easing.damp(camPitch, sim.pitchDeg, 6f, dt);
        camRoll = Easing.damp(camRoll, sim.rollDeg, 5f, dt);
        float targetFov = 66f + sim.throttle * 8f + (sim.boosting ? 9f : 0f);
        camFov = Easing.damp(camFov, targetFov, 4f, dt);
        camRot.idt().rotate(Vector3.Y, -camYaw).rotate(Vector3.X, camPitch).rotate(Vector3.Z, camRoll);
        camRot.getRotation(camQuat, true);
        if (cam == null) {
            return;
        }
        cam.rotation.set(camQuat);
        cam.forward(fwd);
        cam.up(up);
        float back = 25f + sim.throttle * 3f + (sim.boosting ? 4f : 0f);
        cam.position.set(sim.position).mulAdd(fwd, -back).mulAdd(up, 7.5f);
        cam.fovDeg = camFov;
        cam.near = 0.35f;
        cam.far = 14000f;
    }

    private Camera lastCamera;

    /** Binds the orbit touch overlay so the HUD can draw its stick and buttons. */
    public void setTouchInput(OrbitTouchInput touchInput) {
        this.touchInput = touchInput;
    }

    /** Refreshes the smoothed camera against the frame's camera object (call once per frame). */
    public void bindCamera(Camera cam) {
        lastCamera = cam;
        updateCamera(0f);
        cam.near = 0.35f;
        cam.far = 14000f;
    }

    /** Draws the orbit HUD into the shared screen; caller handles begin/end via this session. */
    public void beginUi(int w, int h) {
        ui.begin(w, h);
    }

    public void drawHud(int w, int h, float time) {
        float s = h / 720f;
        float[] m = lastCamera != null ? lastCamera.viewProj.val : null;
        OrbitHud.Projector projector = (x, y, z, out) -> {
            if (m == null) {
                return false;
            }
            float cx = m[0] * x + m[4] * y + m[8] * z + m[12];
            float cy = m[1] * x + m[5] * y + m[9] * z + m[13];
            float cw = m[3] * x + m[7] * y + m[11] * z + m[15];
            if (cw <= 0.001f) {
                return false;
            }
            float nx = cx / cw, ny = cy / cw;
            if (nx < -1.15f || nx > 1.15f || ny < -1.15f || ny > 1.15f) {
                return false;
            }
            out[0] = (nx * 0.5f + 0.5f) * w;
            out[1] = (1f - (ny * 0.5f + 0.5f)) * h;
            return true;
        };
        String dockHint = "";
        float dockDist = sim.position.dst(OrbitSimulation.DOCK_POS);
        if (dockDist <= OrbitSimulation.DOCK_RADIUS) {
            dockHint = "E - DOCK AT HELIOS OUTPOST";
        } else if (dockDist <= OrbitSimulation.DOCK_RADIUS * 3f) {
            dockHint = "APPROACH DOCK BEACON - " + Math.round(dockDist) + " m";
        }
        List<OrbitTarget> hudTargets;
        if (link != null) {
            hudTargets = targetViews;
        } else {
            internalTargets.clear();
            for (OrbitSimulation.Raider rd : sim.raiders) {
                OrbitTarget t = new OrbitTarget(rd.id + 1);
                t.x = rd.position.x;
                t.y = rd.position.y;
                t.z = rd.position.z;
                t.yawDeg = rd.yawDeg;
                t.hp = rd.hp;
                t.maxHp = rd.maxHp;
                t.alive = rd.state != 2;
                internalTargets.add(t);
            }
            hudTargets = internalTargets;
        }
        if (cockpitView) {
            // Radar contacts: raiders/targets in red, remote crew ships in cyan, dock beacon green.
            radarBlips.clear();
            for (OrbitTarget rd : hudTargets) {
                if (rd != null && rd.alive) {
                    radarBlips.add(new OrbitHud.Blip(rd.x, rd.z, Palette.RED[0], Palette.RED[1], Palette.RED[2]));
                }
            }
            if (link != null) {
                for (SharedOrbitLink.RemoteShip rs : visibleRemote) {
                    radarBlips.add(new OrbitHud.Blip(rs.x, rs.z, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2]));
                }
            }
            radarBlips.add(new OrbitHud.Blip(OrbitSimulation.DOCK_POS.x, OrbitSimulation.DOCK_POS.z, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2]));
            hud.renderCockpit(ui, font, boldFont, sim, hudTargets, cockpitFrameTexture, w, h, s, time, projector, lobbyCode, dockHint, radarBlips);
        } else {
            hud.render(ui, font, boldFont, sim, hudTargets, w, h, s, time, projector, lobbyCode, dockHint);
        }
        // Remote player ship name tags (shared orbit).
        if (link != null) {
            float[] pt = new float[2];
            for (SharedOrbitLink.RemoteShip rs : visibleRemote) {
                if (!projector.project(rs.x, rs.y + 6f, rs.z, pt)) {
                    continue;
                }
                float tw = boldFont.width(rs.name, 0.28f * s) + 26f * s;
                ui.rect(pt[0] - tw * 0.5f, pt[1] - 22f * s, tw, 24f * s, Palette.PANEL[0], Palette.PANEL[1], Palette.PANEL[2], 0.72f);
                ui.frame(pt[0] - tw * 0.5f, pt[1] - 22f * s, tw, 24f * s, 1f, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.6f);
                boldFont.drawCentered(ui, rs.name, pt[0], pt[1] - 19f * s, 0.28f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.95f);
                ui.line(pt[0], pt[1] + 3f * s, pt[0], pt[1] + 12f * s, 1.5f * s, Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2], 0.7f);
            }
        }
        if (touchInput != null && touchInput.isVisible()) {
            OrbitHud.drawTouch(ui, font, boldFont, touchInput, w, h, s);
        }
    }

    public void endUi() {
        ui.end();
    }

    /** Resets camera smoothing after a scripted teleport. */
    public void snapCamera() {
        camYaw = sim.yawDeg;
        camPitch = sim.pitchDeg;
        camRoll = sim.rollDeg;
        camFov = (cockpitView ? 72f : 66f) + sim.throttle * 8f;
    }

    @Override
    public void dispose() {
        ui.dispose();
        font.dispose();
        boldFont.dispose();
    }
}
