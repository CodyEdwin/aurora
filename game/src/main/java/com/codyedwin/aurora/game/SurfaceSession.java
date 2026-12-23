package com.codyedwin.aurora.game;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import com.codyedwin.aurora.audio.AudioSystem;
import com.codyedwin.aurora.audio.SoundId;
import com.codyedwin.aurora.core.math.Easing;
import com.codyedwin.aurora.core.math.Rng;
import com.codyedwin.aurora.gameplay.enemy.Enemy;
import com.codyedwin.aurora.gameplay.enemy.EnemyType;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.gameplay.input.TouchInputSource;
import com.codyedwin.aurora.gameplay.player.PlayerController;
import com.codyedwin.aurora.gameplay.sim.SimEvent;
import com.codyedwin.aurora.gameplay.sim.SurfaceSimulation;
import com.codyedwin.aurora.render.Camera;
import com.codyedwin.aurora.render.GpuModel;
import com.codyedwin.aurora.render.QualitySettings;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.render.Renderer;
import com.codyedwin.aurora.sandbox.GatherNode;
import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.Planet;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipModule;
import com.codyedwin.aurora.sandbox.StructureType;
import com.codyedwin.aurora.ui.FontAtlas;
import com.codyedwin.aurora.ui.Hud;
import com.codyedwin.aurora.ui.UiBatch;
import com.codyedwin.aurora.world.TerrainProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Presentation + session controller for the on-foot game: owns the {@link SurfaceSimulation},
 * drives the player camera, draws enemies (skinned Sentinels with real animation poses, hovering
 * Wisps), the first-person VK-7 viewmodel and event-driven FX (muzzle flash, tracers, sparks,
 * dust, debris), routes simulation events to audio and the HUD feed, and renders the HUD overlay.
 *
 * <p>Rendering of the world itself (terrain, props, grass, water, ambient lights/particles) is
 * delegated to {@link SurfaceScene}. Keeping simulation, world rendering, FX/session and UI in
 * separate classes keeps each piece replaceable (e.g. the future orbit scene reuses the renderer
 * and UI without touching the surface simulation).
 */
public final class SurfaceSession implements Disposable {
    private static final float BASE_FOV = 72f;
    private static final float ADS_FOV = 46f;

    // ---- FX particle (lightweight, deterministic-ish via a local Random) ----
    private static final class Fx {
        float x, y, z, vx, vy, vz, life, maxLife, size, r, g, b, a, gravity, shape, noise, stretch;
        boolean additive;
    }

    private static final class EnemyVisual {
        float[] pose;
        float[] bones;
    }

    public SurfaceScene world;
    public SurfaceSimulation sim;
    /** v0.8: planet currently built for the on-foot surface (Vesper by default). */
    public Planet currentPlanet;
    public TerrainProfile terrainProfile = TerrainProfile.VESPER;
    public String locationName = "HELIOS OUTPOST";
    private QualitySettings currentQuality;
    private boolean sandboxPresentation;
    public final Hud hud = new Hud();
    public final TouchInputSource touch = new TouchInputSource();
    private final Content content;
    private final Renderer renderer;
    private final AudioSystem audio;
    private final UiBatch ui;
    private final FontAtlas font;
    private final FontAtlas fontBold;
    private final GpuModel rifle;
    private final GpuModel sentinelModel;
    private final GpuModel wispModel;
    private final List<Fx> fx = new ArrayList<>();
    private final Random fxRnd = new Random(0xC0FFEE);
    private final Map<Integer, EnemyVisual> enemyVisuals = new HashMap<>();

    // ---- view feel state ----
    private float muzzleFlash;
    private float kick;
    private float swayYaw, swayPitch;
    private float camRoll;
    private float lastMuzzleX, lastMuzzleY, lastMuzzleZ;
    private final Vector3 eye = new Vector3();
    private final Vector3 fwd = new Vector3();
    private final Vector3 right = new Vector3();
    private final Vector3 up = new Vector3();
    private final Vector3 tmpV = new Vector3();
    private final Matrix4 tmpM = new Matrix4();
    private final Matrix4 shipMat = new Matrix4();
    private final Matrix4 shipPartMat = new Matrix4();
    // ---- shipyard hangar bay camera (frames the parked ship in the right-side UI window) ----
    private boolean shipyardBay;
    private float bayVpW = 1280f, bayVpH = 720f, bayX = 940f, bayY = 84f, bayW = 316f, bayH = 548f;
    private final Vector3 bayCenter = new Vector3();
    private final Vector3 bayCamPos = new Vector3();
    private final Vector3 bayLook = new Vector3();
    private final Vector3 bayFwd = new Vector3();
    private final Vector3 bayRight = new Vector3();
    private final Vector3 bayUp = new Vector3();
    private final Vector3 bayScratch = new Vector3();
    private SandboxWorld sandboxWorld;
    private int localSandboxPlayer = -1;
    private final GpuModel[] shipModuleModels = new GpuModel[ShipModule.values().length];
    private final float[] projScratch = new float[2];
    private RenderScene lastScene;
    private int uiW = 1280, uiH = 720;

    /** When false the HUD/viewmodel are skipped (used by pure vista shots). */
    public boolean drawViewmodel = true;
    /** Multiplier for event-driven FX particle counts, driven by the graphics preset. */
    private float fxScale = 1f;

    public SurfaceSession(Renderer renderer, Content content, AudioSystem audio) {
        this.renderer = renderer;
        this.content = content;
        this.audio = audio;
        this.world = new SurfaceScene(1867, (com.codyedwin.aurora.physics.CollisionWorld) null);
        this.sim = new SurfaceSimulation(world.collision, world.layout, new Rng(42));
        this.currentPlanet = com.codyedwin.aurora.sandbox.Universe.fromSeed(1867L).startPlanet();
        this.terrainProfile = TerrainProfile.VESPER;
        this.ui = new UiBatch(renderer.shaders());
        this.font = FontAtlas.load("ui_font");
        this.fontBold = FontAtlas.load("ui_font_bold");
        this.rifle = content.model("vk7_rifle");
        this.sentinelModel = content.model("sentinel_frame");
        this.wispModel = content.model("wisp_drone");
        for (com.codyedwin.aurora.sandbox.ShipModule m : ShipModule.values()) {
            shipModuleModels[m.ordinal()] = content.model("ship_" + m.name().toLowerCase(java.util.Locale.ROOT));
        }
        // The viewmodel should never be culled for being close to the camera; the renderer has no culling.
        applyQuality(renderer.quality());
    }

    /**
     * Applies a graphics preset to session-owned budgets: world density (grass radius, ambient
     * particles) and event-driven FX particle counts. Safe to call at runtime on preset changes.
     */
    public void applyQuality(QualitySettings quality) {
        currentQuality = quality;
        world.applyQuality(quality);
        fxScale = Math.max(0.1f, quality.fxScale);
    }

    /**
     * v0.8: rebuilds the on-foot world + simulation for a seeded frontier planet (or Vesper for
     * 0:0). Deterministic per planet: terrain profile, palette/atmosphere, gather-node ring,
     * outcrops, beacon and fauna come from the catalog profile. No-op when already loaded.
     */
    public void loadPlanet(Planet planet) {
        if (planet == null) {
            return;
        }
        if (currentPlanet != null && currentPlanet.key().equals(planet.key())) {
            return;
        }
        TerrainProfile tp;
        if (planet.systemId == 0 && planet.id == 0) {
            tp = TerrainProfile.VESPER;
        } else {
            float[] rw = new float[Planet.RAW_ITEMS.length];
            for (int i = 0; i < rw.length; i++) {
                rw[i] = planet.rawWeight(Planet.RAW_ITEMS[i]);
            }
            int terrainSeed = (int) (planet.seed ^ (planet.seed >>> 19));
            int enemies = 1 + Math.min(4, planet.raiderCount) + (planet.hazard.severity > 0f ? 1 : 0);
            tp = TerrainProfile.frontier(terrainSeed, planet.seed, planet.gravity, planet.hazard.severity, planet.hasOcean,
                    new float[] {planet.terrainR, planet.terrainG, planet.terrainB},
                    new float[] {planet.accentR, planet.accentG, planet.accentB},
                    new float[] {planet.skyR, planet.skyG, planet.skyB},
                    new float[] {planet.oceanR, planet.oceanG, planet.oceanB}, rw, enemies);
        }
        currentPlanet = planet;
        terrainProfile = tp;
        if (world != null) {
            world.streamer.dispose();
        }
        world = new SurfaceScene(tp, null);
        world.hideLandingShip = sandboxPresentation;
        sim = new SurfaceSimulation(world.collision, world.layout, new Rng(42));
        if (currentQuality != null) {
            world.applyQuality(currentQuality);
        }
        locationName = (planet.systemId == 0 && planet.id == 0) ? "HELIOS OUTPOST"
                : planet.name.toUpperCase(java.util.Locale.ROOT) + "  |  " + planet.biome.label.toUpperCase(java.util.Locale.ROOT)
                + " " + planet.kind.name() + " OUTPOST";
        fx.clear();
        enemyVisuals.clear();
        touch.cancelAll();
    }

    /**
     * Toggles the sandbox world presentation: hides the layout's static Aurora-7 and lets
     * {@link #populateSandbox} draw the shared world's player-built ships above the landing pad.
     */
    public void setSandboxPresentation(boolean active) {
        sandboxPresentation = active;
        world.hideLandingShip = active;
    }

    /**
     * Enables the shipyard hangar-bay camera: the world is rendered from a framed 3/4 view of the
     * local player's parked ship, positioned so the hull projects into the rectangle
     * ({@code x, y, w, h}) that {@link ShipyardScreen} leaves open on the right side of the screen.
     */
    public void setShipyardBay(boolean active, float viewportW, float viewportH, float x, float y, float w, float h) {
        this.shipyardBay = active;
        if (active) {
            this.bayVpW = Math.max(1f, viewportW);
            this.bayVpH = Math.max(1f, viewportH);
            this.bayX = x;
            this.bayY = y;
            this.bayW = Math.max(1f, w);
            this.bayH = Math.max(1f, h);
        }
    }

    /** Scales a particle count by the active FX budget (never drops a visible effect to zero). */
    private int scaledCount(int base) {
        if (fxScale >= 0.999f) {
            return base;
        }
        return Math.max(base > 0 ? 1 : 0, Math.round(base * fxScale));
    }

    // Accessors used by menus (kept explicit to avoid exposing the batch internals).
    public UiBatch ui() {
        return ui;
    }

    public FontAtlas font() {
        return font;
    }

    public FontAtlas boldFont() {
        return fontBold;
    }

    /** Restarts the session from scratch (new game or respawn after death). */
    public void restart() {
        sim.reset();
        fx.clear();
        hud.clearFeed();
        enemyVisuals.clear();
        muzzleFlash = 0f;
        kick = 0f;
        swayYaw = 0f;
        swayPitch = 0f;
        camRoll = 0f;
        touch.cancelAll();
        audio.stopLoop(SoundId.MINE_BEAM);
        audio.startAmbience();
    }

    // ------------------------------------------------------------------ per-frame simulation + feedback

    // Instrumentation: CPU split of the last update() call in nanoseconds (on-device telemetry).
    public long perfSimNs, perfEventsNs, perfHudNs, perfFxNs;

    /** Advances simulation, consumes events for FX/audio/feed and updates view feel. */
    public void update(float dt, InputState in) {
        long t0 = System.nanoTime();
        sim.update(dt, in);
        long t1 = System.nanoTime();
        processEvents();
        long t2 = System.nanoTime();
        hud.update(dt);
        long t3 = System.nanoTime();
        updateFx(dt);
        updateViewFeel(dt, in);
        if (sim.mining) {
            audio.startLoop(SoundId.MINE_BEAM, 0.5f, 1f);
        } else {
            audio.stopLoop(SoundId.MINE_BEAM);
        }
        long t4 = System.nanoTime();
        perfSimNs = t1 - t0;
        perfEventsNs = t2 - t1;
        perfHudNs = t3 - t2;
        perfFxNs = t4 - t3;
    }

    private void processEvents() {
        for (SimEvent e : sim.events()) {
            switch (e.type) {
                case SHOT -> {
                    audio.playAt(SoundId.RIFLE_SHOT, eye.x, eye.y, eye.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 0.9f, 0.97f + fxRnd.nextFloat() * 0.08f);
                    muzzleFlash = Math.max(muzzleFlash, 1f);
                    kick = Math.min(1.4f, kick + 0.75f);
                    spawnMuzzleSparks(1.0f);
                }
                case ALT_SHOT -> {
                    audio.playAt(SoundId.ALT_SHOT, eye.x, eye.y, eye.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 1f, 1f);
                    muzzleFlash = Math.max(muzzleFlash, 1.7f);
                    kick = Math.min(1.8f, kick + 1.3f);
                    spawnMuzzleSparks(1.8f);
                }
                case DRY_FIRE -> audio.play(SoundId.DRY_FIRE, 0.7f, 1f);
                case RELOAD_START -> {
                    audio.play(SoundId.RELOAD_START, 0.8f, 1f);
                    hud.addFeed("Reloading VK-7...", 0.85f, 0.88f, 0.92f);
                }
                case RELOAD_END -> audio.play(SoundId.RELOAD_END, 0.8f, 1f);
                case HIT_WORLD -> {
                    float[] c = emitTracerToLastMuzzle(e.x, e.y, e.z);
                    spawnImpact(e.x, e.y, e.z, e.nx, e.ny, e.nz, c[0], c[1], c[2], 8, e.a == 1);
                    audio.playAt(SoundId.HIT_WORLD, e.x, e.y, e.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 0.6f, e.a == 1 ? 1.5f : 1f);
                    if (e.a == 1) {
                        spawnImpact(e.x, e.y, e.z, e.nx, e.ny, e.nz, 0.3f, 0.85f, 1.0f, 6, true);
                    }
                }
                case HIT_ENEMY -> {
                    float[] c = emitTracerToLastMuzzle(e.x, e.y, e.z);
                    spawnImpact(e.x, e.y, e.z, e.nx, e.ny, e.nz, e.b == 1 ? 1.0f : c[0], e.b == 1 ? 0.82f : c[1], e.b == 1 ? 0.35f : c[2], e.b == 1 ? 12 : 8, false);
                    audio.playAt(SoundId.HIT_ENEMY, e.x, e.y, e.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 0.75f, e.b == 1 ? 1.25f : 1f);
                }
                case ENEMY_DIED -> {
                    float[] col = e.a == EnemyType.SENTINEL.ordinal() ? new float[] {1.0f, 0.62f, 0.28f} : new float[] {0.35f, 0.85f, 1.0f};
                    spawnExplosion(e.x, e.y + 1.2f, e.z, col, e.a == EnemyType.SENTINEL.ordinal() ? 26 : 16);
                    audio.playAt(SoundId.ENEMY_DIED, e.x, e.y, e.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 0.9f, 1f);
                    hud.addFeed("+" + (int) e.value + " XP - " + (e.a == EnemyType.SENTINEL.ordinal() ? "Sentinel Frame destroyed" : "Wisp Drone destroyed"), 1.0f, 0.82f, 0.45f);
                }
                case ENEMY_ATTACK -> {
                    if (e.a == 1) {
                        // Ranged bolt in flight (visual line from the attacker to the player).
                        spawnBolt(e.x, e.y, e.z, sim.player.position.x, sim.player.position.y + 1.2f, sim.player.position.z, 1.0f, 0.36f, 0.18f);
                        audio.playAt(SoundId.ENEMY_ATTACK, e.x, e.y, e.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 0.55f, 1f);
                    } else if (!sim.events().isEmpty()) {
                        // Could be a blocked bolt (point at impact) or a melee slam.
                        float dx = e.x - eye.x, dz = e.z - eye.z;
                        boolean nearPlayer = dx * dx + dz * dz < 16f && Math.abs(e.y - eye.y) < 3f;
                        if (!nearPlayer) {
                            spawnBolt(e.x, e.y, e.z, e.x + 0.01f, e.y, e.z, 1.0f, 0.36f, 0.18f);
                            spawnImpact(e.x, e.y, e.z, -0.5f, 0.5f, -0.5f, 1.0f, 0.45f, 0.2f, 5, true);
                            audio.playAt(SoundId.HIT_WORLD, e.x, e.y, e.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 0.45f, 1.3f);
                        } else {
                            audio.playAt(SoundId.ENEMY_ATTACK, e.x, e.y, e.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 0.8f, 0.75f);
                            camRoll += (fxRnd.nextFloat() - 0.5f) * 4f;
                        }
                    }
                }
                case ENEMY_SPOT -> audio.playAt(SoundId.ENEMY_SPOT, e.x, e.y + 2f, e.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 0.4f, 1f);
                case PLAYER_HIT -> {
                    audio.play(SoundId.PLAYER_HIT, 0.85f, 0.95f + fxRnd.nextFloat() * 0.1f);
                    camRoll += (fxRnd.nextFloat() - 0.5f) * 5f;
                }
                case PLAYER_DIED -> {
                    audio.play(SoundId.PLAYER_DIED, 0.9f, 1f);
                    audio.stopLoop(SoundId.MINE_BEAM);
                }
                case PICKUP -> {
                    audio.play(SoundId.PICKUP, 0.8f, 1f);
                    hud.addFeed(e.text == null ? "Pickup" : e.text, 0.6f, 0.95f, 1.0f);
                }
                case MINE_TICK -> {
                    if (fxRnd.nextFloat() < 0.55f) {
                        spawnImpact(e.x, e.y + 0.4f, e.z, 0f, 1f, 0f, 0.3f, 0.85f, 1.0f, 3, true);
                    }
                    audio.playAt(SoundId.MINE_TICK, e.x, e.y, e.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 0.22f, 0.9f + fxRnd.nextFloat() * 0.3f);
                }
                case ORE_DEPLETED -> {
                    audio.playAt(SoundId.ORE_DEPLETED, e.x, e.y, e.z, eye.x, eye.y, eye.z, sim.player.yawDeg, 0.85f, 1f);
                    spawnExplosion(e.x, e.y + 0.8f, e.z, new float[] {0.3f, 0.85f, 1.0f}, 14);
                    hud.addFeed(e.text == null ? "Cobalt deposit depleted" : e.text, 0.5f, 0.9f, 1.0f);
                }
                case INTERACT -> {
                    audio.play(SoundId.INTERACT, 0.8f, 1f);
                    if (e.text != null) {
                        hud.addFeed(e.text, 0.6f, 0.95f, 1.0f);
                    }
                }
                case QUEST_UPDATE -> {
                    boolean completion = e.text != null && e.text.startsWith("Quest complete");
                    audio.play(completion ? SoundId.QUEST_COMPLETE : SoundId.UI_CLICK, completion ? 0.85f : 0.45f, 1f);
                    if (e.text != null) {
                        hud.addFeed(e.text, completion ? 1.0f : 0.85f, completion ? 0.85f : 0.9f, completion ? 0.5f : 0.95f);
                    }
                }
                case LEVEL_UP -> {
                    audio.play(SoundId.LEVEL_UP, 0.9f, 1f);
                    if (e.text != null) {
                        hud.addFeed(e.text, 1.0f, 0.84f, 0.48f);
                    }
                }
                case VICTORY -> {
                    audio.play(SoundId.VICTORY, 0.95f, 1f);
                    hud.addFeed("Vesper Frontier secured", 1.0f, 0.84f, 0.48f);
                }
                case JUMP -> audio.play(SoundId.JUMP, 0.5f, 0.95f + fxRnd.nextFloat() * 0.1f);
                case LAND -> audio.play(SoundId.LAND, Math.min(1f, 0.4f + e.value * 0.035f), 0.9f + fxRnd.nextFloat() * 0.15f);
                case DASH -> {
                    audio.play(SoundId.DASH, 0.7f, 1f);
                    spawnDashTrail();
                }
                case FOOTSTEP -> audio.play(SoundId.FOOTSTEP, 0.34f, 0.85f + fxRnd.nextFloat() * 0.3f);
                default -> {
                }
            }
        }
    }

    // ------------------------------------------------------------------ FX helpers

    private float[] lastShotColor = {0.55f, 0.9f, 1.0f};

    private void spawnMuzzleSparks(float power) {
        lastMuzzle();
        int sparkCount = scaledCount((int) (4 * power) + 2);
        for (int i = 0; i < sparkCount; i++) {
            Fx p = newFx();
            p.x = lastMuzzleX;
            p.y = lastMuzzleY;
            p.z = lastMuzzleZ;
            p.vx = fwd.x * (4f + fxRnd.nextFloat() * 6f) + (fxRnd.nextFloat() - 0.5f) * 1.8f;
            p.vy = fwd.y * 5f + (fxRnd.nextFloat() - 0.3f) * 1.6f;
            p.vz = fwd.z * (4f + fxRnd.nextFloat() * 6f) + (fxRnd.nextFloat() - 0.5f) * 1.8f;
            p.life = p.maxLife = 0.08f + fxRnd.nextFloat() * 0.07f;
            p.size = (0.05f + fxRnd.nextFloat() * 0.06f) * power;
            p.r = 1.0f;
            p.g = 0.72f;
            p.b = 0.36f;
            p.a = 0.9f;
            p.gravity = 0f;
            p.additive = true;
            p.shape = 1f;
        }
    }

    /** Spawns a plasma tracer made of glowing additive particles from the muzzle to the impact. */
    private float[] emitTracerToLastMuzzle(float hx, float hy, float hz) {
        float r = 0.5f, g = 0.88f, b = 1.0f;
        int segments = Math.max(2, scaledCount(6));
        for (int i = 1; i <= segments; i++) {
            float t = i / (float) segments;
            Fx p = newFx();
            p.x = lastMuzzleX + (hx - lastMuzzleX) * t;
            p.y = lastMuzzleY + (hy - lastMuzzleY) * t;
            p.z = lastMuzzleZ + (hz - lastMuzzleZ) * t;
            p.life = p.maxLife = 0.07f + 0.03f * (1f - t);
            p.size = 0.055f + 0.03f * (1f - t);
            p.r = r;
            p.g = g;
            p.b = b;
            p.a = 0.95f;
            p.shape = 1f;
            p.additive = true;
        }
        // Small warm flash at the impact.
        Fx f = newFx();
        f.x = hx;
        f.y = hy;
        f.z = hz;
        f.life = f.maxLife = 0.1f;
        f.size = 0.5f;
        f.r = 1.0f;
        f.g = 0.78f;
        f.b = 0.5f;
        f.a = 0.8f;
        f.additive = true;
        f.shape = 0f;
        return lastShotColor;
    }

    private void spawnImpact(float x, float y, float z, float nx, float ny, float nz, float r, float g, float b, int count, boolean dust) {
        int sparks = scaledCount(count);
        for (int i = 0; i < sparks; i++) {
            Fx p = newFx();
            float sx = fxRnd.nextFloat() * 2f - 1f, sy = fxRnd.nextFloat() * 2f - 1f, sz = fxRnd.nextFloat() * 2f - 1f;
            float sp = 1.6f + fxRnd.nextFloat() * 3.4f;
            p.x = x;
            p.y = y;
            p.z = z;
            p.vx = (nx * 0.7f + sx * 0.6f) * sp;
            p.vy = (ny * 0.7f + sy * 0.6f + 0.4f) * sp;
            p.vz = (nz * 0.7f + sz * 0.6f) * sp;
            p.life = p.maxLife = 0.25f + fxRnd.nextFloat() * 0.35f;
            p.size = 0.045f + fxRnd.nextFloat() * 0.055f;
            p.r = r;
            p.g = g;
            p.b = b;
            p.a = 0.95f;
            p.gravity = 9f;
            p.additive = true;
            p.shape = 1f;
        }
        if (dust) {
            int puffs = scaledCount(3);
            for (int i = 0; i < puffs; i++) {
                Fx p = newFx();
                p.x = x;
                p.y = y + 0.05f;
                p.z = z;
                p.vx = nx * 0.6f + (fxRnd.nextFloat() - 0.5f) * 0.8f;
                p.vy = 0.5f + fxRnd.nextFloat() * 0.5f;
                p.vz = nz * 0.6f + (fxRnd.nextFloat() - 0.5f) * 0.8f;
                p.life = p.maxLife = 0.5f + fxRnd.nextFloat() * 0.4f;
                p.size = 0.35f + fxRnd.nextFloat() * 0.35f;
                p.r = 0.55f;
                p.g = 0.5f;
                p.b = 0.44f;
                p.a = 0.26f;
                p.additive = false;
                p.shape = 0f;
                p.noise = 0.5f;
            }
        }
    }

    private void spawnExplosion(float x, float y, float z, float[] col, int count) {
        int bursts = scaledCount(count);
        for (int i = 0; i < bursts; i++) {
            Fx p = newFx();
            float a = fxRnd.nextFloat() * 6.2831853f;
            float upBias = fxRnd.nextFloat();
            float sp = 1.5f + fxRnd.nextFloat() * 5.5f;
            p.x = x + (fxRnd.nextFloat() - 0.5f) * 0.6f;
            p.y = y + (fxRnd.nextFloat() - 0.5f) * 0.9f;
            p.z = z + (fxRnd.nextFloat() - 0.5f) * 0.6f;
            p.vx = (float) Math.cos(a) * sp;
            p.vy = upBias * sp * 0.9f + 1f;
            p.vz = (float) Math.sin(a) * sp;
            p.life = p.maxLife = 0.35f + fxRnd.nextFloat() * 0.7f;
            p.size = 0.07f + fxRnd.nextFloat() * 0.12f;
            p.r = col[0];
            p.g = col[1];
            p.b = col[2];
            p.a = 0.95f;
            p.gravity = 6f;
            p.additive = true;
            p.shape = 1f;
        }
        // A soft glowing burst in the middle.
        Fx core = newFx();
        core.x = x;
        core.y = y;
        core.z = z;
        core.life = core.maxLife = 0.3f;
        core.size = 1.8f;
        core.r = col[0];
        core.g = col[1];
        core.b = col[2];
        core.a = 0.55f;
        core.additive = true;
        core.shape = 0f;
    }

    private void spawnDashTrail() {
        int streaks = scaledCount(8);
        for (int i = 0; i < streaks; i++) {
            Fx p = newFx();
            p.x = sim.player.position.x + (fxRnd.nextFloat() - 0.5f) * 0.5f;
            p.y = sim.player.position.y + 0.3f + fxRnd.nextFloat() * 1.2f;
            p.z = sim.player.position.z + (fxRnd.nextFloat() - 0.5f) * 0.5f;
            p.vx = -fwd.x * 2f + (fxRnd.nextFloat() - 0.5f);
            p.vy = 0.3f;
            p.vz = -fwd.z * 2f + (fxRnd.nextFloat() - 0.5f);
            p.life = p.maxLife = 0.3f + fxRnd.nextFloat() * 0.25f;
            p.size = 0.12f + fxRnd.nextFloat() * 0.12f;
            p.r = 0.5f;
            p.g = 0.85f;
            p.b = 1.0f;
            p.a = 0.5f;
            p.additive = true;
            p.shape = 0f;
        }
    }

    private void spawnBolt(float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b) {
        int seg = Math.max(2, scaledCount(6));
        for (int i = 0; i <= seg; i++) {
            float t = i / (float) seg;
            Fx p = newFx();
            p.x = x0 + (x1 - x0) * t;
            p.y = y0 + (y1 - y0) * t;
            p.z = z0 + (z1 - z0) * t;
            p.life = p.maxLife = 0.12f + 0.05f * (1f - t);
            p.size = 0.16f + 0.08f * (1f - t);
            p.r = r;
            p.g = g;
            p.b = b;
            p.a = 0.85f;
            p.additive = true;
            p.shape = 1f;
        }
    }

    private Fx newFx() {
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
            p.vy -= p.gravity * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
        }
    }

    private void addFxParticles(RenderScene scene) {
        for (Fx p : fx) {
            float f = Math.max(0f, p.life / p.maxLife);
            RenderScene.ParticleBatch batch = scene.particles(p.additive);
            batch.add(p.x, p.y, p.z, p.size, p.r, p.g, p.b, p.a * f, 1f, p.shape, 0f, p.noise);
        }
    }

    private void updateViewFeel(float dt, InputState in) {
        muzzleFlash = Math.max(0f, muzzleFlash - dt * 14f);
        kick = Easing.damp(kick, 0f, 13f, dt);
        float lookYawDeg = (float) Math.toDegrees(in.lookDeltaX);
        float lookPitchDeg = (float) Math.toDegrees(in.lookDeltaY);
        float targetYaw = Easing.clamp(-lookYawDeg * 0.55f, -4.5f, 4.5f);
        float targetPitch = Easing.clamp(lookPitchDeg * 0.5f, -4f, 4f);
        swayYaw = Easing.damp(swayYaw, targetYaw, 12f, dt);
        swayPitch = Easing.damp(swayPitch, targetPitch, 12f, dt);
        float targetRoll = -in.moveX * 1.5f * (1f - 0.7f * sim.weapon.adsBlend);
        camRoll = Easing.damp(camRoll, targetRoll, 8f, dt);
    }

    /** Computes the world-space muzzle position from the current camera and viewmodel offsets. */
    private void lastMuzzle() {
        Camera cam = lastScene != null ? lastScene.camera : null;
        PlayerController p = sim.player;
        p.eye(eye);
        if (cam != null) {
            cam.right(right);
            cam.up(up);
            cam.forward(fwd);
        } else {
            double yaw = Math.toRadians(p.yawDeg);
            fwd.set((float) (Math.sin(yaw)), 0f, (float) (-Math.cos(yaw)));
            right.set((float) Math.cos(yaw), 0f, (float) Math.sin(yaw));
            up.set(0f, 1f, 0f);
        }
        float ads = sim.weapon.adsBlend;
        lastMuzzleX = eye.x + right.x * (0.205f - 0.205f * ads) + up.x * (-0.12f) + fwd.x * 0.95f;
        lastMuzzleY = eye.y + right.y * (0.205f - 0.205f * ads) + up.y * (-0.12f) + fwd.y * 0.95f;
        lastMuzzleZ = eye.z + right.z * (0.205f - 0.205f * ads) + up.z * (-0.12f) + fwd.z * 0.95f;
    }

    // ------------------------------------------------------------------ scene population

    /**
     * Fills the render scene for this frame: updates the gameplay camera, then lets the world add
     * terrain/props/grass/water/lights/ambient particles, followed by enemies, FX particles and the
     * first-person viewmodel.
     */
    public void populateScene(RenderScene scene, float dt) {
        lastScene = scene;
        if (shipyardBay) {
            updateShipyardBayCamera(scene, dt);
        } else {
            updateCamera(scene);
        }
        if (shipyardBay) {
            // Soft studio fill from the camera side so the hull reads clearly in the hangar window.
            float dist = bayCamPos.dst(bayCenter);
            bayScratch.set(bayCamPos).lerp(bayCenter, 0.42f);
            scene.pointLights.add(new RenderScene.PointLight().set(bayScratch.x, bayScratch.y + 2.5f, bayScratch.z,
                    0.78f, 0.86f, 1.0f, 2.4f, Math.max(35f, dist * 1.9f)));
        }
        world.populate(content, scene, dt);
        if (!shipyardBay) {
            // The bay is a clean product shot of the parked ship: no enemies, weapon FX or viewmodel.
            addEnemies(scene);
            addFxParticles(scene);
            addViewmodel(scene);
        }
    }

    /**
     * Frames the local player's parked ship inside the shipyard's right-hand bay window. The camera
     * slowly orbits a 3/4 front view, auto-fits the current blueprint bounds, and offsets the aim so
     * the ship lands in the bay rectangle even though the renderer draws full-screen. Because the
     * blueprint is read live, every placed or removed module is reflected the next frame.
     */
    private void updateShipyardBayCamera(RenderScene scene, float dt) {
        Camera cam = scene.camera;
        float t = world.elapsed();
        float padX = world.layout.padX;
        float padY = world.layout.padTopY;
        float padZ = world.layout.padZ;
        SandboxWorld.Ship ship = null;
        if (sandboxWorld != null) {
            ship = sandboxWorld.playerShip(localSandboxPlayer);
            if (ship == null || ship.inOrbit || ship.blueprint.moduleCount() == 0) {
                for (SandboxWorld.Ship other : sandboxWorld.ships().values()) {
                    if (!other.inOrbit && other.blueprint.moduleCount() > 0 && other.blueprint.isValid()
                            && sandboxWorld.players().containsKey(other.ownerId)) {
                        ship = other;
                        break;
                    }
                }
            }
        }
        float radius;
        int shipId = 1;
        float yaw, pitch, roll, hover;
        if (ship != null && ship.blueprint.moduleCount() > 0) {
            shipId = ship.id;
            ShipBlueprint bp = ship.blueprint;
            float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            float minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
            for (String key : bp.cells().keySet()) {
                String[] xyz = key.split(",");
                float mx = Integer.parseInt(xyz[0]) * OrbitScene.MODULE_SPACING;
                float my = Integer.parseInt(xyz[1]) * OrbitScene.MODULE_SPACING;
                float mz = Integer.parseInt(xyz[2]) * OrbitScene.MODULE_SPACING;
                minX = Math.min(minX, mx);
                maxX = Math.max(maxX, mx);
                minY = Math.min(minY, my);
                maxY = Math.max(maxY, my);
                minZ = Math.min(minZ, mz);
                maxZ = Math.max(maxZ, mz);
            }
            // Module bodies extend beyond their grid anchors; pad 1.4 m per side.
            float ex = (maxX - minX) * 0.92f + 2.8f;
            float ey = (maxY - minY) * 0.92f + 2.8f;
            float ez = (maxZ - minZ) * 0.92f + 2.8f;
            radius = 0.5f * (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
            radius = Math.max(5.2f, radius);
            yaw = parkedYaw(t, shipId);
            pitch = 2.0f + (float) Math.sin(t * 0.9f + shipId) * 1.4f;
            roll = (float) Math.sin(t * 0.7f + shipId * 0.6f) * 2.0f;
            hover = parkedHover(t, shipId);
            float cx = (minX + maxX) * 0.5f, cy = (minY + maxY) * 0.5f, cz = (minZ + maxZ) * 0.5f;
            // Rotate the blueprint centre by the parked pose (yaw, then pitch, then roll) and scale.
            float yawRad = (float) Math.toRadians(yaw);
            float pitchRad = (float) Math.toRadians(pitch);
            float rollRad = (float) Math.toRadians(roll);
            float cy1 = cy * (float) Math.cos(pitchRad) - cz * (float) Math.sin(pitchRad);
            float cz1 = cy * (float) Math.sin(pitchRad) + cz * (float) Math.cos(pitchRad);
            float cx2 = cx * (float) Math.cos(yawRad) + cz1 * (float) Math.sin(yawRad);
            float cz2 = -cx * (float) Math.sin(yawRad) + cz1 * (float) Math.cos(yawRad);
            // Roll around Z happens last in the ship transform: approximate with small-angle blend.
            float cx3 = cx2 * (float) Math.cos(rollRad) - cy1 * (float) Math.sin(rollRad);
            float cy3 = cx2 * (float) Math.sin(rollRad) + cy1 * (float) Math.cos(rollRad);
            bayCenter.set(padX + cx3 * 0.92f, padY + hover + cy3 * 0.92f, padZ + cz2 * 0.92f);
        } else {
            // No hull yet: frame the pad centre so the outpost fills the bay while the first module is placed.
            radius = 6.0f;
            hover = 2.9f;
            bayCenter.set(padX, padY + hover + 0.4f, padZ);
        }
        float aspect = bayVpW / bayVpH;
        float tanHalf = (float) Math.tan(Math.toRadians(48f * 0.5f));
        float fracW = bayW / bayVpW;
        float fracH = bayH / bayVpH;
        float cover = Math.max(0.08f, Math.min(fracH, fracW * aspect));
        float dist = radius * 1.16f / (tanHalf * cover);
        float az = (float) Math.toRadians(36f + 14f * (float) Math.sin(t * 0.13f));
        float el = (float) Math.toRadians(17f + 2.5f * (float) Math.sin(t * 0.09f + 1.2f));
        float ce = (float) Math.cos(el);
        // Camera sits in front-right of the ship (ship forward is -Z, so the camera is on the -Z side).
        bayCamPos.set(bayCenter.x + (float) (Math.sin(az) * ce * dist),
                bayCenter.y + (float) Math.sin(el) * dist,
                bayCenter.z - (float) (Math.cos(az) * ce * dist));
        bayFwd.set(bayCenter).sub(bayCamPos).nor();
        bayRight.set(-bayFwd.z, 0f, bayFwd.x).nor();
        bayUp.set(bayRight).crs(bayFwd).nor();
        // Offset the look-at point so the hull projects to the bay window's centre instead of screen centre.
        float nx = ((bayX + bayW * 0.5f) / bayVpW) * 2f - 1f;
        float ny = 1f - ((bayY + bayH * 0.5f) / bayVpH) * 2f;
        bayLook.set(bayCenter)
                .mulAdd(bayRight, -nx * tanHalf * aspect * dist)
                .mulAdd(bayUp, -ny * tanHalf * dist);
        cam.lookAt(bayCamPos, bayLook, bayUp);
        cam.fovDeg = 48f;
        cam.near = 0.25f;
        cam.far = 900f;
        cam.update();
    }

    private static float parkedHover(float t, int shipId) {
        return 2.9f + (float) Math.sin(t * 1.25f + shipId * 1.7f) * 0.28f;
    }

    private static float parkedYaw(float t, int shipId) {
        return 26f + (float) Math.sin(t * 0.22f + shipId) * 14f + (float) Math.sin(t * 0.07f + shipId * 2.1f) * 10f;
    }

    /**
     * Adds shared sandbox content to the frame after the local world: remote player avatars
     * (Pathfinder model, feet origin, facing -Z at yaw 0) and host-replicated physics props.
     */
    public void populateSandbox(RenderScene scene, SandboxWorld world, int localPlayerId) {
        if (world == null) {
            return;
        }
        this.sandboxWorld = world;
        this.localSandboxPlayer = localPlayerId;
        GpuModel avatar = content.model("pathfinder");
        for (SandboxWorld.Player p : world.players().values()) {
            if (p.id == localPlayerId) {
                continue;
            }
            if (currentPlanet != null && (p.systemId != currentPlanet.systemId || p.planetId != currentPlanet.id)) {
                continue;
            }
            tmpM.idt().translate(p.x, p.y, p.z).rotate(Vector3.Y, -p.yawDeg).scl(1f);
            scene.draw(avatar, tmpM);
        }
        for (SandboxWorld.Prop prop : world.props().values()) {
            tmpM.idt().translate(prop.x, prop.y, prop.z).rotate(Vector3.Y, prop.yawDeg).scl(prop.scale);
            scene.draw(content.model(prop.model), tmpM);
        }
        drawParkedShips(scene, world, localPlayerId);
        drawStructuresAndGatherNodes(scene, world);
    }

    /**
     * Draws crafted, placed structures (Field Fabricator, Solar Array, Habitat Pod, Starbase Core,
     * Storage Locker) and the deterministic hand-gathering nodes around the outpost. Depleted nodes
     * are dimmed until their host-authoritative respawn timer runs out.
     */
    private void drawStructuresAndGatherNodes(RenderScene scene, SandboxWorld world) {
        Camera cam = scene.camera;
        float camX = cam.position.x, camZ = cam.position.z;
        for (SandboxWorld.Structure st : world.structures().values()) {
            if (st.type == null) {
                continue;
            }
            if (currentPlanet != null && (st.systemId != currentPlanet.systemId || st.planetId != currentPlanet.id)) {
                continue;
            }
            float dx = st.x - camX, dz = st.z - camZ;
            if (dx * dx + dz * dz > 260f * 260f) {
                continue;
            }
            tmpM.idt().translate(st.x, st.y, st.z).rotate(Vector3.Y, -st.yawDeg).scl(st.type.modelScale);
            scene.draw(content.model(st.type.model), tmpM);
            if (dx * dx + dz * dz < 90f * 90f) {
                scene.pointLights.add(new RenderScene.PointLight().set(st.x, st.y + 1.6f, st.z,
                        st.type.glowR, st.type.glowG, st.type.glowB, st.type.glowIntensity, st.type.glowRange));
            }
        }
        float t = this.world.elapsed();
        java.util.List<GatherNode> nodes = currentPlanet != null ? currentPlanet.gatherNodes() : GatherNode.NODES;
        int psys = currentPlanet != null ? currentPlanet.systemId : 0;
        int pbody = currentPlanet != null ? currentPlanet.id : 0;
        for (GatherNode node : nodes) {
            float dx = node.x - camX, dz = node.z - camZ;
            if (dx * dx + dz * dz > 120f * 120f) {
                continue;
            }
            boolean depleted = world.gatherCooldown(psys, pbody, node.id) > 0f;
            String model;
            float scale;
            float tr, tg, tb;
            switch (node.item) {
                case COBALT_ORE -> {
                    model = "crystal_cluster"; scale = 0.62f; tr = 0.55f; tg = 0.72f; tb = 1.0f;
                }
                case CRYSTAL_SHARD -> {
                    model = "crystal_cluster"; scale = 0.48f; tr = 0.45f; tg = 1.0f; tb = 0.95f;
                }
                case REGOLITH -> {
                    model = "rock_formation"; scale = 0.26f; tr = 0.95f; tg = 0.8f; tb = 0.62f;
                }
                case SALVAGE -> {
                    model = "cargo_container"; scale = 0.22f; tr = 1.0f; tg = 0.82f; tb = 0.55f;
                }
                case ALIEN_FIBER -> {
                    model = "alien_tree"; scale = 0.3f; tr = 0.55f; tg = 1.0f; tb = 0.78f;
                }
                case ICE -> {
                    model = "crystal_cluster"; scale = 0.44f; tr = 0.78f; tg = 0.9f; tb = 1.0f;
                }
                default -> {
                    model = "rock_formation"; scale = 0.3f; tr = 1f; tg = 1f; tb = 1f;
                }
            }
            float dim = depleted ? 0.38f : 1.0f;
            float sway = (float) Math.sin(t * 0.6f + node.id) * 2.5f;
            tmpM.idt().translate(node.x, node.y, node.z).rotate(Vector3.Y, node.yawDeg + sway).scl(depleted ? scale * 0.72f : scale);
            scene.draw(content.model(model), tmpM, tr * dim, tg * dim, tb * dim, 1f);
            if (!depleted && dx * dx + dz * dz < 70f * 70f) {
                // Soft glow so nodes read as harvestable from a distance.
                scene.pointLights.add(new RenderScene.PointLight().set(node.x, node.y + 1.0f, node.z, tr, tg, tb, 0.55f, 8f));
            }
        }
    }

    /**
     * Built ships that are not in orbit hover above Helios Outpost's landing pad: the local
     * player's ship at the pad centre, other players' ships on flanking pads. The hull bobs and
     * turns slowly so the live blueprint reads as a three-dimensional ship from the ground and
     * behind the transparent shipyard grid; edits replicate through the world and appear at once.
     */
    private void drawParkedShips(RenderScene scene, SandboxWorld world, int localPlayerId) {
        if (world == null) {
            return;
        }
        float padX = this.world.layout.padX;
        float padY = this.world.layout.padTopY;
        float padZ = this.world.layout.padZ;
        float t = this.world.elapsed();
        boolean any = false;
        for (SandboxWorld.Ship ship : world.ships().values()) {
            if (ship.inOrbit || ship.blueprint.moduleCount() == 0 || !ship.blueprint.isValid()) {
                continue;
            }
            // Only ships owned by the local crew are shown (remote snapshots from offline players are kept).
            if (!world.players().containsKey(ship.ownerId)) {
                continue;
            }
            if (currentPlanet != null && (ship.systemId != currentPlanet.systemId || ship.planetId != currentPlanet.id)) {
                continue;
            }
            float bx = padX, bz = padZ;
            if (ship.ownerId != localPlayerId) {
                int slot = Math.floorMod(ship.ownerId, 4);
                if (slot == 1) {
                    bx += 9.5f;
                    bz -= 7.0f;
                } else if (slot == 2) {
                    bx -= 9.5f;
                    bz -= 7.0f;
                } else if (slot == 3) {
                    bx += 9.5f;
                    bz += 7.0f;
                } else {
                    bx -= 9.5f;
                    bz += 7.0f;
                }
            }
            float hover = parkedHover(t, ship.id);
            float yaw = parkedYaw(t, ship.id);
            float pitch = 2.0f + (float) Math.sin(t * 0.9f + ship.id) * 1.4f;
            float roll = (float) Math.sin(t * 0.7f + ship.id * 0.6f) * 2.0f;
            shipMat.idt().translate(bx, padY + hover, bz)
                    .rotate(Vector3.Y, yaw)
                    .rotate(Vector3.X, pitch)
                    .rotate(Vector3.Z, roll)
                    .scl(0.92f);
            for (Map.Entry<String, ShipModule> en : ship.blueprint.cells().entrySet()) {
                String[] xyz = en.getKey().split(",");
                int gx = Integer.parseInt(xyz[0]), gy = Integer.parseInt(xyz[1]), gz = Integer.parseInt(xyz[2]);
                shipPartMat.set(shipMat).translate(gx * OrbitScene.MODULE_SPACING, gy * OrbitScene.MODULE_SPACING, gz * OrbitScene.MODULE_SPACING);
                scene.draw(shipModuleModels[en.getValue().ordinal()], shipPartMat);
            }
            any = true;
        }
        if (any) {
            // Cool anti-grav underglow spilling from the pad on the hovering hulls.
            scene.pointLights.add(new RenderScene.PointLight().set(padX, padY + 2.4f, padZ, 0.3f, 0.72f, 1.0f, 1.35f, 22f));
        }
    }

    private void updateCamera(RenderScene scene) {
        Camera cam = scene.camera;
        PlayerController p = sim.player;
        p.eye(eye);
        float yaw = p.yawDeg + p.recoilYaw * 0.55f;
        float pitch = Easing.clamp(p.pitchDeg + p.recoilPitch * 0.75f, -88f, 88f);
        float roll = camRoll + (float) Math.sin(p.bobPhase) * p.bobAmount * 5f;
        cam.setLookOrientation(yaw, pitch, roll);
        double yawRad = Math.toRadians(p.yawDeg);
        float side = p.bobSide() * 0.6f;
        cam.position.set((float) (eye.x + Math.cos(yawRad) * side), eye.y, (float) (eye.z + Math.sin(yawRad) * side));
        cam.fovDeg = BASE_FOV + p.fovKick - (BASE_FOV - ADS_FOV) * sim.weapon.adsBlend;
        cam.near = 0.08f;
        cam.far = 900f;
        cam.update();
    }

    /** Enemies beyond this camera distance are skipped for drawing and pose evaluation. */
    private static final float ENEMY_DRAW_DISTANCE = 140f;

    private void addEnemies(RenderScene scene) {
        Camera cam = scene.camera;
        float camX = cam.position.x, camZ = cam.position.z;
        float maxD2 = ENEMY_DRAW_DISTANCE * ENEMY_DRAW_DISTANCE;
        for (Enemy e : sim.enemies.enemies()) {
            if (e.isDead() && e.deadAge > 14f) {
                continue;
            }
            float edx = e.position.x - camX, edz = e.position.z - camZ;
            if (edx * edx + edz * edz > maxD2) {
                // Out of draw range: skip CPU skinning/evaluation too (weapon range is 110 m, so
                // any enemy the player can hit is still rendered).
                continue;
            }
            if (e.type == EnemyType.SENTINEL) {
                EnemyVisual vis = enemyVisuals.get(e.id);
                if (vis == null) {
                    vis = new EnemyVisual();
                    vis.pose = sentinelModel.newPose();
                    vis.bones = new float[sentinelModel.boneCount * 16];
                    enemyVisuals.put(e.id, vis);
                }
                String clip = sentinelModel.hasAnimation(e.animation) ? e.animation : "idle";
                sentinelModel.evaluatePose(clip, e.animationTime, vis.pose);
                sentinelModel.computeBones(vis.pose, vis.bones);
                RenderScene.SkinnedInstance si = scene.skinned(sentinelModel);
                si.transform.idt().translate(e.position.x, e.position.y, e.position.z).rotate(Vector3.Y, -e.yawDeg);
                si.boneMatrices = vis.bones;
                si.boneCount = sentinelModel.boneCount;
                float f = e.hitFlash;
                si.tintR = 1f + f * 1.5f;
                si.tintG = 1f - f * 0.45f + (e.state == Enemy.State.ALERT ? 0.12f : 0f);
                si.tintB = 1f - f * 0.35f;
                si.tintA = 1f;
            } else {
                float f = e.hitFlash;
                float hover = 1.25f;
                tmpM.idt().translate(e.position.x, e.position.y - 0.0f, e.position.z)
                        .rotate(Vector3.Y, e.yawDeg + e.animationTime * 40f)
                        .scl(hover);
                scene.draw(wispModel, tmpM, 1f + f * 1.8f, 1f - f * 0.45f, 1f - f * 0.35f, 1f);
            }
        }
    }

    private void addViewmodel(RenderScene scene) {
        if (!drawViewmodel || sim.mode == SurfaceSimulation.Mode.DEAD) {
            return;
        }
        Camera cam = scene.camera;
        cam.right(right);
        cam.up(up);
        cam.forward(fwd);
        PlayerController p = sim.player;
        p.eye(eye);
        float ads = sim.weapon.adsBlend;
        float bob = p.bobAmount;
        float phase = p.bobPhase;
        float ox = Easing.lerp(0.205f, 0.0f, ads) + swayYaw * 0.012f + p.bobSide() * 0.25f;
        float oy = Easing.lerp(-0.195f, -0.134f, ads) + (float) Math.sin(phase * 2f) * bob * 0.4f + swayPitch * 0.008f - p.landDip * 0.02f - kick * 0.006f;
        float oz = Easing.lerp(0.43f, 0.33f, ads) + kick * 0.05f;
        tmpV.set(eye)
                .mulAdd(right, ox)
                .mulAdd(up, oy)
                .mulAdd(fwd, oz);
        tmpM.idt()
                .translate(tmpV)
                .rotate(cam.rotation)
                .rotate(Vector3.X, kick * 2.4f - swayPitch * 0.8f)
                .rotate(Vector3.Y, swayYaw * 0.8f)
                .rotate(Vector3.Z, -0.03f + ads * 0.04f)
                .scl(Easing.lerp(0.95f, 0.8f, ads));
        RenderScene.ForwardDraw fd = scene.forward(rifle, tmpM);
        float flash = muzzleFlash;
        if (flash > 0.01f) {
            // Muzzle world position (tip of the barrel in model space) feeds a brief point light.
            tmpV.set(0f, 0.03f, -0.86f).mul(tmpM);
            float fl = Math.min(1f, flash);
            fd.localLightPos.set(tmpV);
            fd.localLightR = 5.5f * fl;
            fd.localLightG = 3.1f * fl;
            fd.localLightB = 1.2f * fl;
            scene.pointLights.add(new RenderScene.PointLight().set(tmpV.x, tmpV.y, tmpV.z, 1.0f, 0.68f, 0.36f, 3.4f * fl, 15f));
        } else {
            fd.localLightPos.set(0f, -100f, 0f);
        }
    }

    // ------------------------------------------------------------------ UI overlay

    /** Starts the UI pass (pixel space = backbuffer pixels). */
    public void beginUi(int backWidth, int backHeight) {
        uiW = backWidth;
        uiH = backHeight;
        float s = backHeight / 720f;
        touch.layout(backWidth, backHeight, s);
        ui.begin(backWidth, backHeight);
    }

    public void endUi() {
        ui.end();
    }

    /** Draws the gameplay HUD for the current frame (call between {@link #beginUi}/{@link #endUi}). */
    public void drawHud(boolean showTouch) {
        float s = uiH / 720f;
        hud.render(ui, font, fontBold, sim, uiW, uiH, s, sim.time, sim.player.yawDeg + sim.player.recoilYaw * 0.55f, projector, touch, showTouch);
    }

    /**
     * Draws only the on-foot touch overlay (stick, look/action buttons) between {@link #beginUi}/
     * {@link #endUi}; the sandbox HUD shares these controls with its own text layer.
     */
    public void drawTouchOverlay(boolean showTouch) {
        hud.drawTouchOnly(ui, font, uiH / 720f, touch, showTouch);
    }

    /** Captures the current rendered scene for the HUD's world-marker projection. */
    public void bindProjection(RenderScene scene) {
        this.lastScene = scene;
    }

    private final Hud.Projector projector = (x, y, z, out) -> {
        if (lastScene == null) {
            return false;
        }
        float[] m = lastScene.camera.viewProj.val;
        float cx = m[0] * x + m[4] * y + m[8] * z + m[12];
        float cy = m[1] * x + m[5] * y + m[9] * z + m[13];
        float cw = m[3] * x + m[7] * y + m[11] * z + m[15];
        if (cw <= 0.001f) {
            return false;
        }
        float nx = cx / cw, ny = cy / cw;
        if (nx < -1.3f || nx > 1.3f || ny < -1.3f || ny > 1.3f) {
            return false;
        }
        out[0] = (nx * 0.5f + 0.5f) * uiW;
        out[1] = (1f - (ny * 0.5f + 0.5f)) * uiH;
        return true;
    };

    @Override
    public void dispose() {
        if (world != null) {
            world.streamer.dispose();
        }
        ui.dispose();
        font.dispose();
        fontBold.dispose();
    }
}
