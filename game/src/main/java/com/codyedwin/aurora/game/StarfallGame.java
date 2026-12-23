package com.codyedwin.aurora.game;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.audio.AudioSystem;
import com.codyedwin.aurora.audio.SoundId;
import com.codyedwin.aurora.gameplay.enemy.Enemy;
import com.codyedwin.aurora.gameplay.input.CompositeInputSource;
import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.GdxInputSource;
import com.codyedwin.aurora.gameplay.input.InputBindings;
import com.codyedwin.aurora.gameplay.input.InputSource;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.gameplay.input.MouseDeltaProviders;
import com.codyedwin.aurora.gameplay.input.OrbitTouchInput;
import com.codyedwin.aurora.gameplay.rpg.ItemType;
import com.codyedwin.aurora.gameplay.orbit.OrbitSimulation;
import com.codyedwin.aurora.gameplay.rpg.SaveCodec;
import com.codyedwin.aurora.gameplay.sim.SurfaceSimulation;
import com.codyedwin.aurora.net.LanDiscovery;
import com.codyedwin.aurora.net.LobbyCode;
import com.codyedwin.aurora.render.FrameStats;
import com.codyedwin.aurora.render.PerformanceGovernor;
import com.codyedwin.aurora.render.QualitySettings;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.render.Renderer;
import com.codyedwin.aurora.render.Screenshot;
import com.codyedwin.aurora.sandbox.Background;
import com.codyedwin.aurora.sandbox.CareerState;
import com.codyedwin.aurora.sandbox.Contract;
import com.codyedwin.aurora.sandbox.ContractType;
import com.codyedwin.aurora.sandbox.CrewMember;
import com.codyedwin.aurora.sandbox.CrewStation;
import com.codyedwin.aurora.sandbox.Faction;
import com.codyedwin.aurora.sandbox.FieldGuide;
import com.codyedwin.aurora.sandbox.GatherNode;
import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.Market;
import com.codyedwin.aurora.sandbox.Planet;
import com.codyedwin.aurora.sandbox.Recipe;
import com.codyedwin.aurora.sandbox.Resource;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipInteriorLayout;
import com.codyedwin.aurora.sandbox.ShipLoot;
import com.codyedwin.aurora.sandbox.ShipModule;
import com.codyedwin.aurora.sandbox.ShipPower;
import com.codyedwin.aurora.sandbox.Skill;
import com.codyedwin.aurora.sandbox.StructureType;
import com.codyedwin.aurora.sandbox.Traffic;
import com.codyedwin.aurora.sandbox.Universe;
import com.codyedwin.aurora.ui.CareerScreen;
import com.codyedwin.aurora.ui.CraftingScreen;
import com.codyedwin.aurora.ui.FieldGuideScreen;
import com.codyedwin.aurora.ui.FontAtlas;
import com.codyedwin.aurora.ui.OrbitHud;
import com.codyedwin.aurora.ui.OutpostScreen;
import com.codyedwin.aurora.ui.UiBatch;
import com.codyedwin.aurora.ui.Palette;
import com.codyedwin.aurora.ui.SandboxHud;
import com.codyedwin.aurora.ui.SandboxScreens;
import com.codyedwin.aurora.ui.Screens;
import com.codyedwin.aurora.ui.ShipyardScreen;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Starfall: Helios Reach - application entry point and state machine.
 *
 * <p>Modes:
 * <ul>
 *   <li><b>Interactive</b> (default): TITLE (live title vista) -> PLAYING (first-person on-foot loop
 *       with HUD) ? PAUSED / INVENTORY, plus DEAD and VICTORY screens. Keyboard + mouse are primary;
 *       the touch overlay appears on Android when a finger is used.</li>
 *   <li><b>Vista harness</b> ({@code --view <name> --shot <png>}): renders a named camera preset of
 *       Vesper Frontier with no HUD (used for the world gallery).</li>
 *   <li><b>Scripted gameplay harness</b> ({@code --script <name> --shot <png>}): drives the real
 *       simulation headlessly with fixed 60 Hz steps (title, hud, combat, scanner, inventory, pause,
 *       victory, death), then captures the frame including HUD/menus - fully deterministic.</li>
 * </ul>
 */
public class StarfallGame extends ApplicationAdapter {
    public enum State {
        TITLE, HOST_LOBBY, JOIN_LOBBY, DIRECT_CONNECT, JOINING, PLAYING, SHIPYARD, CRAFTING, CAREER, GUIDE, OUTPOST, ORBIT, PAUSED, INVENTORY, DEAD, VICTORY
    }

    /** Vistas are camera + lighting presets; anything else is a gameplay script. */
    private static final String[] VISTAS = {"outpost", "title", "dawn_expanse", "cobalt_flats", "lake", "wreck", "monolith", "overview", "ship_check"};
    private static final String[] SCRIPTS = {"title", "menu", "hud", "combat", "scanner", "inventory", "pause", "victory", "death",
            "sandbox", "shipyard", "crafting", "host", "join", "direct", "orbit", "orbit_combat", "orbit_cockpit",
            "orbit_interior", "orbit_dock", "orbit_power", "star_map", "jump", "orbit_mining", "planet_surface",
            "outpost_v2", "background_select", "career", "career_skills", "crew", "market", "contraband_scan",
            "colonist_outpost", "field_guide", "fleet", "interior_loot", "star_map_moon", "traffic_comms",
            "traffic_lanes", "outpost_rigs"};
    /** Prop models available to the toolgun spawn mode. */
    private static final String[] TOOL_PROPS = {"cargo_container", "habitat_dome", "solar_array", "alien_tree", "crystal_cluster", "rock_formation", "monolith_arch"};
    private static final String[] TOOL_MODES = {"OFF", "SPAWN", "REMOVE", "EXPLODE"};

    private Renderer renderer;
    private Content content;
    private AudioSystem audio;
    private SurfaceSession session;
    private SurfaceScene vistaWorld;
    private final RenderScene scene = new RenderScene();

    // Harness configuration.
    private String shotPath = "";
    private int shotFrames = 6;
    private String vistaName = "";
    private String scriptName = "";
    private boolean vistaMode;
    private boolean scriptMode;
    private int frames;
    private long startNanos;

    // Interactive state.
    private State state = State.TITLE;
    private InputBindings bindings;
    private GdxInputSource hardwareInput;
    private InputSource input;
    private final InputState inputState = new InputState();
    private final InputState idleInput = new InputState();
    private int pauseSelection;
    private float stateTime;
    private String statusMessage = "";
    private float statusMessageAge = 99f;
    private boolean touchChosen;
    private boolean desktopCursorCaptured;
    // Dynamic resolution: feeds raw frame time to the governor during interactive play only.
    private PerformanceGovernor governor;
    // On-device telemetry: frame-time window logged to logcat as "AuroraPerf" every 2 s.
    private static final float PERF_LOG_INTERVAL = 2.0f;
    private final FrameStats frameStats = new FrameStats();
    private float perfLogTimer;
    private long perfUpdateNs;
    private long perfPopulateNs;
    private long perfRenderNs;

    // ---- Sandbox / multiplayer / orbit state ----
    private SandboxSession sandboxSession;
    private boolean sandboxActive;
    private OrbitSession orbitSession;
    /** Active ship id the current OrbitSession was launched with (detects commandeering). */
    private int orbitShipId;
    private final OrbitTouchInput orbitTouch = new OrbitTouchInput();
    /** Remembered chase/cockpit preference for new orbit sessions. */
    private boolean cockpitPreferred;
    /** Pause-menu look sensitivity multiplier (persisted as "look_sensitivity" in starfall prefs). */
    private float lookSensitivity = 1f;
    private static final float[] LOOK_SENS_STEPS = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};
    private final SandboxHud sandboxHud = new SandboxHud();
    private int mainSelection;
    private boolean hostCreative;
    private String lobbyStatus = "";
    private String codeEntry = "";
    private String directAddress = "127.0.0.1:7778";
    private String directCode = "";
    private int directFocus;
    private int lanSelection;
    private State joinReturnState = State.JOIN_LOBBY;
    private boolean chatTyping;
    private String chatBuffer = "";
    private int toolMode;
    private int toolPropIndex;
    private String sandboxStatus = "";
    /** v0.8: key of the surface planet currently built into SurfaceSession ("sys:body"). */
    private String loadedPlanetKey = "";
    private static final String SANDBOX_SAVE_PATH = "saves/sandbox_slot1.txt";
    private boolean continueSaveAvailable;
    private float continueSaveTimer;
    private float sandboxStatusAge = 99f;
    /** Index into {@link ShipyardScreen#SYSTEMS} selected in STARBASE SHIPWORKS. */
    private int shipyardSelected;
    private String shipyardStatus = "";
    /** Field Fabricator UI state: active recipe tab, selected row, transient status toast. */
    private int craftTab;
    private int craftSelected;
    private String craftStatus = "";
    // ---- v0.9 Paths & Paychecks overlay / scan toast ----
    private int careerTab = CareerScreen.TAB_CONTRACTS;
    private int careerSelected;
    private String careerStatus = "";
    private State careerReturnState = State.PLAYING;
    private int lastSeenScanCount = -1;
    private String scanToast = "";
    private float scanToastTimer;
    private boolean scanToastCaught;
    private float pointerX, pointerY;
    private boolean chatDirtyPointer;
    // ---- v1.0 Field Guide overlay / completion toast ----
    private State guideReturnState = State.PLAYING;
    private int guideSelected;
    private String guideToast = "";
    private float guideToastTimer;

    // ---- v1.1 Living Frontier: Outpost Control overlay ----
    private State outpostReturnState = State.PLAYING;
    private String outpostStatus = "";
    private final OutpostScreen.State outpostState = new OutpostScreen.State();
    private boolean[] lastGuideDone;
    private int lastGuidePlayer = -1;
    private SandboxSession lastGuideSession;
    private SandboxWorld lastGuideWorld;

    /** Optional developer override file in the local files dir (see docs/GAMEPLAY.md). */
    private static QualitySettings.Preset qualityOverride(QualitySettings.Preset fallback) {
        try {
            com.badlogic.gdx.files.FileHandle handle = Gdx.files.local("quality_override.txt");
            if (handle.exists()) {
                return QualitySettings.Preset.parseOverride(handle.readString(), fallback);
            }
        } catch (RuntimeException ignored) {
            // Override is a developer convenience: never fail startup if it is unreadable.
        }
        return fallback;
    }

    /**
     * Reads the initial quality preset: explicit {@code -Dstarfall.quality=<preset>} (or
     * {@code --quality <preset>} on desktop) wins; otherwise Android defaults to {@link
     * QualitySettings.Preset#MOBILE} and desktop to {@link QualitySettings.Preset#HIGH} so the
     * deterministic render harness stays comparable across releases.
     */
    public static QualitySettings qualityFromProperty() {
        String q = System.getProperty("starfall.quality");
        QualitySettings.Preset fallback = isAndroid() ? QualitySettings.Preset.MOBILE : QualitySettings.Preset.HIGH;
        QualitySettings.Preset chosen = QualitySettings.Preset.parse(q, null);
        if (chosen == null) {
            chosen = qualityOverride(fallback);
        }
        QualitySettings settings = QualitySettings.preset(chosen);
        if ("1".equals(System.getProperty("starfall.noshadows"))) {
            settings.shadows = false;
        }
        if ("1".equals(System.getProperty("starfall.nossao"))) {
            settings.ssao = false;
        }
        return settings;
    }

    private static boolean contains(String[] arr, String value) {
        for (String s : arr) {
            if (s.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAndroid() {
        return Gdx.app != null && Gdx.app.getType() == com.badlogic.gdx.Application.ApplicationType.Android;
    }

    /**
     * Dev/harness helper: -Dstarfall.touchPreview=true forces the Android touch overlays and touch
     * HUD layout on desktop so the on-foot/orbit touch UI can be rendered and QC'd headlessly.
     */
    private static boolean touchPreview() {
        return "1".equals(System.getProperty("starfall.touchPreview")) || "true".equals(System.getProperty("starfall.touchPreview"));
    }

    /** Shows the on-foot touch overlay from the start on Android (and in touchPreview harnesses). */
    private void showPlatformTouchOverlay() {
        session.touch.setVisible(isAndroid() || touchPreview());
    }

    @Override
    public void create() {
        shotPath = System.getProperty("starfall.shot", "");
        shotFrames = Integer.getInteger("starfall.frames", 6);
        vistaName = System.getProperty("starfall.view", "");
        scriptName = System.getProperty("starfall.script", "");
        try {
            cockpitPreferred = Gdx.app.getPreferences("starfall").getBoolean("orbit_cockpit", false);
            lookSensitivity = clampLookSensitivity(Gdx.app.getPreferences("starfall").getFloat("look_sensitivity", 1f));
        } catch (RuntimeException ignored) {
            cockpitPreferred = false;
            lookSensitivity = 1f;
        }
        if (isAndroid()) {
            // Mobile GPUs: cap presentation at 60 Hz so uncapped frames do not burn battery/heat.
            Gdx.graphics.setForegroundFPS(60);
        }
        int w = Gdx.graphics.getBackBufferWidth();
        int h = Gdx.graphics.getBackBufferHeight();
        QualitySettings initialQuality = qualityFromProperty();
        renderer = new Renderer(w, h, initialQuality);
        governor = new PerformanceGovernor(isAndroid() ? 0.45f : 0.50f, isAndroid() ? 42f : 55f);
        governor.reset(renderer.quality().renderScale);
        Gdx.app.log("Aurora", renderer.caps().summary());
        Gdx.app.log("Aurora", "quality=" + initialQuality.preset + " renderScale=" + initialQuality.renderScale
                + " shadows=" + initialQuality.shadows + " cascades=" + initialQuality.shadowCascades
                + " envSky=" + initialQuality.envSkySize + " lowCostSky=" + initialQuality.lowCostSky);
        Gdx.app.log("Aurora", "display gfx=" + Gdx.graphics.getWidth() + "x" + Gdx.graphics.getHeight()
                + " backbuffer=" + w + "x" + h + " density=" + Gdx.graphics.getDensity());
        content = new Content(renderer.materialLibrary());
        audio = new AudioSystem();
        if (!"1".equals(System.getProperty("starfall.mute"))) {
            audio.initialize();
        }
        Gdx.app.log("Aurora", "audio=" + (audio.isEnabled() ? "on" : "off") + " mode=" + (vistaName.isEmpty() ? (scriptName.isEmpty() ? "interactive" : "script:" + scriptName) : "vista:" + vistaName));
        startNanos = System.nanoTime();

        if (!vistaName.isEmpty() && contains(VISTAS, vistaName)) {
            vistaMode = true;
            vistaWorld = new SurfaceScene(1867, (com.codyedwin.aurora.physics.CollisionWorld) null);
            vistaWorld.applyQuality(initialQuality);
            if (!Vistas.apply(vistaName, scene, vistaWorld)) {
                Vistas.apply("outpost", scene, vistaWorld);
            }
            vistaWorld.streamer.setBuildBudget(96);
            return;
        }
        // Gameplay session for both interactive play and scripted harness.
        session = new SurfaceSession(renderer, content, audio);
        bindings = new InputBindings();
        hardwareInput = new GdxInputSource(bindings, 0.115f);
        // LibGDX's Android backend reports touch pointers as mouse button LEFT; only trust the
        // injected hardware-mouse provider there so touching the screen never fires the gun.
        hardwareInput.setTouchPointersReportMouseButtons(isAndroid());
        if (MouseDeltaProviders.androidProvider() != null) {
            hardwareInput.setMouseDeltaProvider(MouseDeltaProviders.androidProvider());
        }
        input = new CompositeInputSource(hardwareInput, session.touch);
        showPlatformTouchOverlay();
        applyLookSensitivity();
        Gdx.input.setInputProcessor(new GameInputProcessor());
        try {
            // Keep the Android system Back gesture inside the game: it drives the same
            // pause/close/back behaviour as Esc instead of exiting the activity mid-session.
            Gdx.input.setCatchKey(Input.Keys.BACK, true);
        } catch (RuntimeException ignored) {
        }

        if (!scriptName.isEmpty() && contains(SCRIPTS, scriptName)) {
            scriptMode = true;
            runScriptSetup(scriptName);
            return;
        }
        // Interactive: start at the title screen with the live vista backdrop.
        state = State.TITLE;
        audio.startAmbience();
        desktopCursorCaptured = false;
    }

    // ------------------------------------------------------------------ harness scripts

    /** Runs fixed 60 Hz simulation steps without rendering to reach a deterministic screenshot state. */
    private void runScriptSetup(String script) {
        SurfaceSimulation sim = session.sim;
        InputState in = new InputState();
        session.restart();
        session.hud.clearFeed();
        switch (script) {
            case "title", "menu" -> {
                state = State.TITLE;
                mainSelection = 1;
                audio.startAmbience();
            }
            case "sandbox" -> setupSandboxScript(false);
            case "shipyard" -> setupSandboxScript(true);
            case "crafting" -> setupCraftingScript();
            case "host" -> setupHostLobbyScript();
            case "join" -> setupJoinLobbyScript();
            case "direct" -> {
                sandboxSession = new SandboxSession(null);
                directAddress = "192.168.2.50:7778";
                directCode = "SF-K7X2-9Q4M";
                directFocus = 0;
                state = State.DIRECT_CONNECT;
            }
            case "orbit" -> setupOrbitScript(false);
            case "orbit_combat" -> setupOrbitScript(true);
            case "orbit_cockpit" -> setupOrbitCockpitScript();
            case "orbit_interior" -> setupOrbitInteriorScript();
            case "orbit_dock" -> setupOrbitDockScript();
            case "orbit_power" -> setupOrbitPowerScript();
            case "star_map" -> setupStarMapScript();
            case "jump" -> setupJumpScript();
            case "orbit_mining" -> setupOrbitMiningScript();
            case "planet_surface" -> setupPlanetSurfaceScript();
            case "outpost_v2" -> setupOutpostV2Script();
            case "background_select" -> setupBackgroundSelectScript();
            case "career" -> setupCareerScript();
            case "career_skills" -> setupCareerSkillsScript();
            case "crew" -> setupCrewScript();
            case "market" -> setupMarketScript();
            case "contraband_scan" -> setupContrabandScanScript();
            case "colonist_outpost" -> setupColonistOutpostScript();
            case "field_guide" -> setupFieldGuideScript();
            case "fleet" -> setupFleetScript();
            case "interior_loot" -> setupInteriorLootScript();
            case "star_map_moon" -> setupStarMapMoonScript();
            case "traffic_comms" -> setupTrafficCommsScript();
            case "traffic_lanes" -> setupTrafficLanesScript();
            case "outpost_rigs" -> setupOutpostRigsScript();
            case "hud" -> {
                state = State.PLAYING;
                sim.player.teleport(sim.player.position.x, sim.player.position.y, sim.player.position.z, sim.layout.spawnYawDeg, 2.5f);
                session.hud.addFeed("Helios Outpost - relay offline", Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2]);
                session.hud.addFeed("Signal Lost: restore the comms relay", Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2]);
                stepIdle(30, in);
            }
            case "combat" -> {
                state = State.PLAYING;
                Enemy target = sim.findEnemyById(0);
                float ex = target.position.x, ez = target.position.z;
                float pz = ez + 10f;
                float px = ex;
                sim.player.teleport(px, sim.terrain.height(px, pz), pz, 0f, 0f);
                int guard = 0;
                while (guard++ < 420 && !target.isDead() && target.hp > target.maxHp * 0.36f) {
                    in.endFrame();
                    sim.driveBot(in, px, pz, 2.2f, target.id, true);
                    session.update(1f / 60f, in);
                    if (sim.stats.health < 35f) {
                        sim.stats.health = sim.stats.maxHealth; // keep the showcase hero alive
                    }
                }
                in.endFrame();
            }
            case "scanner" -> {
                state = State.PLAYING;
                float px = -120f, pz = 150f;
                sim.player.teleport(px, sim.terrain.height(px, pz), pz, 180f, -2f);
                in.press(GameAction.SCANNER);
                stepIdle(40, in);
                in.release(GameAction.SCANNER);
                in.endFrame();
            }
            case "inventory" -> {
                state = State.INVENTORY;
                sim.inventory.add(ItemType.COBALT, 7);
                sim.inventory.add(ItemType.CRYSTAL_CORE, 2);
                sim.inventory.add(ItemType.CELL, 3);
                sim.inventory.add(ItemType.PLATING, 1);
                sim.quests.notify("relay", 1);
                sim.quests.notify("beacon_dawn", 1);
                sim.quests.notify("beacon_cobalt", 1);
                sim.quests.notify("beacon_wreck", 1);
                sim.quests.notify("beacon_monolith", 1);
                sim.quests.notify("ore", 1);
                sim.stats.addXp(360);
                sim.weapon.ammoInMagazine = 17;
                stepIdle(20, in);
            }
            case "pause" -> {
                state = State.PAUSED;
                pauseSelection = 0;
                sim.player.teleport(sim.player.position.x, sim.player.position.y, sim.player.position.z, sim.layout.spawnYawDeg, 2.5f);
                stepIdle(30, in);
            }
            case "victory" -> {
                sim.quests.notify("relay", 1);
                sim.quests.notify("beacon_dawn", 1);
                sim.quests.notify("beacon_cobalt", 1);
                sim.quests.notify("beacon_wreck", 1);
                sim.quests.notify("beacon_monolith", 1);
                sim.quests.notify("ore", 3);
                sim.quests.notify("shrine", 1);
                for (int i = 0; i < 6; i++) sim.quests.notify("sentinel", 1);
                sim.stats.addXp(480);
                sim.inventory.add(ItemType.COBALT, 9);
                sim.inventory.add(ItemType.CRYSTAL_CORE, 2);
                sim.playTime = 1735f;
                stepIdle(10, in);
                state = State.VICTORY;
            }
            case "death" -> {
                sim.stats.damage(9999f);
                stepIdle(12, in);
                state = State.DEAD;
            }
            default -> state = State.TITLE;
        }
    }

    private void stepIdle(int steps, InputState in) {
        for (int i = 0; i < steps; i++) {
            session.update(1f / 60f, in);
            in.endFrame();
        }
    }

    // ------------------------------------------------------------------ sandbox / multiplayer / orbit flow

    /** Hides the Android soft keyboard before entering gameplay/menu states that use hardware keys. */
    private void hideSoftKeyboard() {
        try {
            Gdx.input.setOnscreenKeyboardVisible(false);
        } catch (RuntimeException ignored) {
        }
    }

    private void resetGovernorToPreset() {
        governor.reset(renderer.quality().renderScale);
        renderer.setRenderScale(governor.currentScale());
    }

    private void setSandboxStatus(String msg) {
        sandboxStatus = msg == null ? "" : msg;
        sandboxStatusAge = 0f;
    }

    /** Enters live sandbox gameplay using the session's authoritative world (host or joined client). */
    private void enterSandboxGameplay() {
        hideSoftKeyboard();
        sandboxActive = true;
        session.setSandboxPresentation(true);
        loadedPlanetKey = "";
        syncSurfacePlanet(false);
        session.restart();
        session.hud.clearFeed();
        resetGovernorToPreset();
        state = State.PLAYING;
        stateTime = 0f;
        touchChosen = false;
        session.touch.cancelAll();
        showPlatformTouchOverlay();
        chatTyping = false;
        chatBuffer = "";
        toolMode = 0;
        session.drawViewmodel = true;
        audio.startAmbience();
        applyCursorCapture(true);
        CareerState career = localCareer();
        lastSeenScanCount = career != null ? career.scanCount : -1;
        scanToast = "";
        scanToastTimer = 0f;
        if (!scriptMode && career != null && !career.backgroundChosen) {
            openCareer(CareerScreen.TAB_BACKGROUND);
        }
    }

    /**
     * v0.8: rebuilds the on-foot world when the local player's host-authoritative planet changes
     * (landing on a frontier world, continuing a save, or co-op travel between planets).
     */
    private void syncSurfacePlanet(boolean announce) {
        if (!sandboxActive || sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        Planet p = sandboxSession.world.planetOf(sandboxSession.localPlayerId);
        if (p == null) {
            return;
        }
        boolean changed = !p.key().equals(loadedPlanetKey) || session.currentPlanet == null
                || !p.key().equals(session.currentPlanet.key());
        if (changed) {
            session.loadPlanet(p);
            loadedPlanetKey = p.key();
            if (announce && !scriptMode) {
                setSandboxStatus("Landed at " + p.name + " - " + p.biome.label + " " + p.kind.name().toLowerCase(Locale.ROOT)
                        + "  |  hazard: " + p.hazard.label);
            }
        }
        sandboxHud.locationName = session.locationName;
    }

    private void closeNetworking() {
        if (orbitSession != null) {
            orbitSession.dispose();
            orbitSession = null;
        }
        if (sandboxSession != null) {
            sandboxSession.close();
            sandboxSession = null;
        }
        sandboxActive = false;
        loadedPlanetKey = "";
        chatTyping = false;
        chatBuffer = "";
        toolMode = 0;
        if (session != null) {
            session.drawViewmodel = true;
            session.setSandboxPresentation(false);
            session.setShipyardBay(false, 1280f, 720f, 0f, 0f, 1f, 1f);
        }
    }

    private void startSinglePlayerSandbox() {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        sandboxSession.startLocal("Pathfinder", false);
        enterSandboxGameplay();
        setSandboxStatus("Local sandbox - press B to open the shipyard, G for the toolgun");
    }

    private void openHostLobby() {
        closeNetworking();
        hostCreative = false;
        lobbyStatus = "";
        sandboxSession = new SandboxSession(null);
        sandboxSession.startHosting("Pathfinder", hostCreative, SandboxSession.resolveRelayAddress());
        Gdx.app.log("Aurora", "host lobby code=" + sandboxSession.lobbyCode + " relay=" + sandboxSession.relayAddress);
        state = State.HOST_LOBBY;
        stateTime = 0f;
        applyCursorCapture(false);
    }

    private void startHostWorld() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        sandboxSession.setCreative(hostCreative);
        sandboxSession.world.creative = hostCreative;
        sandboxSession.connectAsHost();
        enterSandboxGameplay();
        setSandboxStatus("Hosting " + sandboxSession.lobbyCode + " - press Enter for chat");
    }

    private void openJoinLobby() {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        lobbyStatus = "";
        codeEntry = "";
        lanSelection = 0;
        state = State.JOIN_LOBBY;
        stateTime = 0f;
        sandboxSession.refreshLan(true);
        applyCursorCapture(false);
    }

    private void openDirectConnect() {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        lobbyStatus = "";
        directCode = "";
        directFocus = 0;
        state = State.DIRECT_CONNECT;
        stateTime = 0f;
        applyCursorCapture(false);
    }

    private void beginJoinDirect(String address, String code) {
        if (sandboxSession == null) {
            sandboxSession = new SandboxSession(null);
        }
        String norm = LobbyCode.normalize(code);
        if (address == null || address.isBlank() || norm.isEmpty()) {
            lobbyStatus = "Enter host address and passphrase";
            return;
        }
        joinReturnState = state;
        state = State.JOINING;
        lobbyStatus = "";
        applyCursorCapture(false);
        sandboxSession.startJoin(address.trim(), false, "", norm, "Pathfinder");
    }

    private void beginJoinRelay(String code) {
        String norm = LobbyCode.normalize(code);
        if (!norm.matches("SF-[A-Z2-9]{4}-[A-Z2-9]{4}")) {
            lobbyStatus = "Enter a valid SF-XXXX-XXXX code";
            return;
        }
        joinReturnState = state;
        state = State.JOINING;
        lobbyStatus = "";
        applyCursorCapture(false);
        sandboxSession.startJoin("", true, SandboxSession.resolveRelayAddress(), norm, "Pathfinder");
    }

    /** Called each interactive frame during JOINING to finish or fail the async handshake. */
    private void pollJoinState() {
        if (state != State.JOINING || sandboxSession == null) {
            return;
        }
        sandboxSession.drainEvents();
        if (sandboxSession.isConnected()) {
            lobbyStatus = "";
            enterSandboxGameplay();
            setSandboxStatus("Joined " + sandboxSession.lobbyCode + " - press Enter for chat");
        } else if (!sandboxSession.isConnecting()) {
            String err = sandboxSession.error();
            lobbyStatus = err == null || err.isBlank() ? "Connection failed" : err;
            state = joinReturnState;
            stateTime = 0f;
        }
    }

    private void leaveSandboxToMenu() {
        closeNetworking();
        state = State.TITLE;
        stateTime = 0f;
        mainSelection = 0;
        audio.startAmbience();
        applyCursorCapture(false);
    }

    /** Flips between the chase camera and the first-person cockpit (V key / HUD button / touch). */
    private void toggleOrbitView() {
        if (orbitSession == null) {
            return;
        }
        cockpitPreferred = orbitSession.toggleCockpitView();
        orbitSession.snapCamera();
        try {
            Gdx.app.getPreferences("starfall").putBoolean("orbit_cockpit", cockpitPreferred).flush();
        } catch (RuntimeException ignored) {
        }
        audio.play(SoundId.UI_CLICK, 0.5f, cockpitPreferred ? 1.12f : 0.92f);
    }

    private static float clampLookSensitivity(float value) {
        if (!Float.isFinite(value)) {
            return 1f;
        }
        return Math.max(LOOK_SENS_STEPS[0], Math.min(LOOK_SENS_STEPS[LOOK_SENS_STEPS.length - 1], value));
    }

    /** Pushes the current look-sensitivity multiplier into every look source (mouse, touch, orbit). */
    private void applyLookSensitivity() {
        if (hardwareInput != null) {
            hardwareInput.setLookSensitivity(lookSensitivity);
        }
        if (session != null) {
            session.touch.setLookSensitivity(lookSensitivity);
        }
        orbitTouch.setSteerSensitivity(lookSensitivity);
        if (orbitSession != null) {
            orbitSession.setTouchLookSensitivity(lookSensitivity);
        }
    }

    /** Cycles the look-sensitivity presets (pause menu row; +1/-1 direction), persists and applies. */
    private void cycleLookSensitivity(int dir) {
        int best = 0;
        float bestDiff = Float.MAX_VALUE;
        for (int i = 0; i < LOOK_SENS_STEPS.length; i++) {
            float diff = Math.abs(LOOK_SENS_STEPS[i] - lookSensitivity);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        int next = ((best + (dir < 0 ? -1 : 1)) % LOOK_SENS_STEPS.length + LOOK_SENS_STEPS.length) % LOOK_SENS_STEPS.length;
        lookSensitivity = LOOK_SENS_STEPS[next];
        applyLookSensitivity();
        try {
            Gdx.app.getPreferences("starfall").putFloat("look_sensitivity", lookSensitivity).flush();
        } catch (RuntimeException ignored) {
        }
        audio.play(SoundId.UI_CLICK, 0.5f, 0.94f + 0.03f * next);
    }

    /** Launches into orbit with the local player's built ship (or the starter Aurora-7). */
    private void launchOrbit() {
        if (orbitSession != null) {
            orbitSession.dispose();
        }
        SharedOrbitLink link = null;
        ShipBlueprint bp;
        String code = "";
        if (sandboxSession != null) {
            if (!sandboxSession.hasFlightReadyShip()) {
                setSandboxStatus("No flight-ready ship - craft kits [C] and install them at STARBASE SHIPWORKS [B]");
                audio.play(SoundId.UI_CLICK, 0.45f, 0.72f);
                return;
            }
            bp = sandboxSession.localShipBlueprint();
            code = sandboxSession.lobbyCode;
            link = sandboxSession;
            sandboxSession.setInOrbit(true);
        } else {
            bp = ShipBlueprint.starterShip();
        }
        orbitSession = new OrbitSession(renderer, content, audio, bp, code, link);
        orbitSession.setCockpitView(cockpitPreferred);
        orbitSession.setTouchLookSensitivity(lookSensitivity);
        orbitShipId = sandboxSession != null ? sandboxSession.localActiveShipId() : 0;
        orbitTouch.cancelAll();
        orbitTouch.setWalkMode(false);
        int bw = Gdx.graphics.getBackBufferWidth();
        int bh = Gdx.graphics.getBackBufferHeight();
        orbitTouch.layout(bw, bh, bh / 720f);
        orbitTouch.setVisible(isAndroid());
        orbitSession.setTouchInput(orbitTouch);
        state = State.ORBIT;
        orbitSession.bindCamera(scene.camera);
        applyCursorCapture(true);
        session.touch.cancelAll();
        audio.play(SoundId.UI_CLICK, 0.7f, 1f);
    }

    /**
     * Rebuilds the orbit session after the host switched the local player's active ship (for
     * example commandeering a captured raider): loads the new blueprint and pose from the world.
     */
    private void relaunchOrbitForActiveShip() {
        if (sandboxSession == null || orbitSession == null) {
            return;
        }
        boolean keepCockpit = orbitSession.isCockpitView();
        ShipBlueprint bp = sandboxSession.localShipBlueprint();
        String code = sandboxSession.lobbyCode;
        orbitSession.dispose();
        orbitSession = new OrbitSession(renderer, content, audio, bp, code, sandboxSession);
        orbitSession.setCockpitView(keepCockpit);
        orbitSession.setTouchLookSensitivity(lookSensitivity);
        float[] pose = new float[7];
        if (sandboxSession.localShipPose(pose)) {
            orbitSession.placeShip(pose[0], pose[1], pose[2], pose[3], pose[4], pose[5], pose[6]);
        }
        orbitShipId = sandboxSession.localActiveShipId();
        orbitTouch.cancelAll();
        orbitTouch.setWalkMode(false);
        int bw = Gdx.graphics.getBackBufferWidth();
        int bh = Gdx.graphics.getBackBufferHeight();
        orbitTouch.layout(bw, bh, bh / 720f);
        orbitTouch.setVisible(isAndroid());
        orbitSession.setTouchInput(orbitTouch);
        orbitSession.bindCamera(scene.camera);
        applyCursorCapture(true);
        setSandboxStatus(bp != null && bp.name != null && !bp.name.isBlank()
                ? "Helm active: " + bp.name : "New helm active");
        audio.play(SoundId.INTERACT, 0.85f, 1.12f);
    }

    private void leaveOrbit(String message) {
        hideSoftKeyboard();
        orbitTouch.cancelAll();
        orbitTouch.setVisible(false);
        if (sandboxSession != null) {
            sandboxSession.setInOrbit(false);
        }
        if (orbitSession != null) {
            orbitSession.dispose();
            orbitSession = null;
        }
        orbitShipId = 0;
        orbitTouch.setWalkMode(false);
        if (sandboxActive) {
            state = State.PLAYING;
            syncSurfacePlanet(false);
            if ("Docked".equals(message)) {
                Planet lp = sandboxSession != null && sandboxSession.world != null
                        ? sandboxSession.world.planetOf(sandboxSession.localPlayerId) : null;
                message = "Docked at " + (lp != null ? lp.name + " outpost" : "Helios Outpost");
            }
            setSandboxStatus(message);
            applyCursorCapture(true);
        } else {
            state = State.TITLE;
        }
        audio.play(SoundId.INTERACT, 0.8f, 1f);
    }

    private String playerName(SandboxWorld w, int id) {
        SandboxWorld.Player p = w != null ? w.players().get(id) : null;
        return p != null ? p.name : "Pathfinder";
    }

    // ---- toolgun ----

    private void cycleTool() {
        if (!sandboxActive) {
            return;
        }
        toolMode = (toolMode + 1) % TOOL_MODES.length;
        session.drawViewmodel = toolMode == 0;
        setSandboxStatus("Toolgun: " + TOOL_MODES[toolMode] + (toolMode == 1 ? " (" + TOOL_PROPS[toolPropIndex] + ")" : ""));
        audio.play(SoundId.UI_CLICK, 0.5f, 1f);
    }

    private void cycleToolProp() {
        toolPropIndex = (toolPropIndex + 1) % TOOL_PROPS.length;
        setSandboxStatus("Spawn prop: " + TOOL_PROPS[toolPropIndex]);
    }

    /** Ray-marches from the camera eye to the terrain along the look direction (fallback 10 m). */
    private float[] aimPoint() {
        Vector3 eye = new Vector3();
        Vector3 dir = new Vector3();
        session.sim.player.eye(eye);
        session.sim.player.lookDirection(dir);
        for (float t = 1f; t <= 26f; t += 0.4f) {
            float x = eye.x + dir.x * t, y = eye.y + dir.y * t, z = eye.z + dir.z * t;
            float g = session.world.terrain.height(x, z);
            if (y <= g + 0.3f) {
                return new float[] {x, g, z};
            }
        }
        float x = eye.x + dir.x * 10f, z = eye.z + dir.z * 10f;
        return new float[] {x, session.world.terrain.height(x, z), z};
    }

    private void applyTool() {
        if (sandboxSession == null || sandboxSession.world == null || toolMode == 0) {
            return;
        }
        float[] p = aimPoint();
        switch (toolMode) {
            case 1 -> {
                String cmd = String.format(Locale.ROOT, "spawn:%s,%.2f,%.2f,%.2f,%.1f", TOOL_PROPS[toolPropIndex],
                        p[0], p[1] + 0.05f, p[2], session.sim.player.yawDeg);
                boolean ok = sandboxSession.submitCommand(cmd);
                setSandboxStatus(ok ? "Spawned " + TOOL_PROPS[toolPropIndex] : "Spawn rejected by host");
            }
            case 2 -> {
                SandboxWorld.Prop best = null;
                float bestD = 36f;
                for (SandboxWorld.Prop pr : sandboxSession.world.props().values()) {
                    float dx = pr.x - p[0], dy = pr.y - p[1], dz = pr.z - p[2];
                    float d = dx * dx + dy * dy + dz * dz;
                    if (d < bestD) {
                        bestD = d;
                        best = pr;
                    }
                }
                if (best == null) {
                    setSandboxStatus("No prop within 6 m");
                } else {
                    boolean ok = sandboxSession.submitCommand("remove:" + best.id);
                    setSandboxStatus(ok ? "Removed prop #" + best.id : "Remove rejected by host");
                }
            }
            case 3 -> {
                boolean ok = sandboxSession.submitCommand(String.format(Locale.ROOT, "explode:%.2f,%.2f,%.2f,7.5", p[0], p[1], p[2]));
                setSandboxStatus(ok ? "Explosion triggered" : "Explosion rejected by host");
            }
            default -> {
            }
        }
        audio.play(SoundId.UI_CLICK, 0.45f, 1f);
    }

    // ---- chat ----

    private void setChatTyping(boolean on) {
        chatTyping = on;
        if (!on) {
            hideSoftKeyboard();
        }
        if (hardwareInput != null) {
            hardwareInput.setEnabled(!on);
            hardwareInput.setLookActive(!on);
        }
        if (on) {
            chatBuffer = "";
        }
    }

    private void sendChatBuffer() {
        if (sandboxSession != null && !chatBuffer.isBlank()) {
            sandboxSession.sendChat(chatBuffer.trim());
        }
        chatBuffer = "";
        setChatTyping(false);
        hideSoftKeyboard();
    }

    // ---- field fabricator (crafting & building, v0.5) ----

    private List<Recipe> craftList() {
        return Recipe.inTab(CraftingScreen.TABS[Math.max(0, Math.min(CraftingScreen.TABS.length - 1, craftTab))]);
    }

    private void openCrafting() {
        if (!sandboxActive || sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        craftSelected = Math.max(0, Math.min(craftList().size() - 1, craftSelected));
        craftStatus = "";
        hideSoftKeyboard();
        state = State.CRAFTING;
        stateTime = 0f;
        chatTyping = false;
        applyCursorCapture(false);
        session.touch.cancelAll();
    }

    private void closeCrafting() {
        hideSoftKeyboard();
        state = State.PLAYING;
        stateTime = 0f;
        craftStatus = "";
        applyCursorCapture(true);
    }

    private void craftingSelectTab(int tab) {
        int n = CraftingScreen.TABS.length;
        int next = ((tab % n) + n) % n;
        if (next != craftTab) {
            craftTab = next;
            craftSelected = 0;
            craftStatus = "";
            audio.play(SoundId.UI_HOVER, 0.5f, 1f);
        }
    }

    private void craftingMove(int dir) {
        int n = craftList().size();
        if (n <= 0) {
            return;
        }
        craftSelected = ((craftSelected + dir) % n + n) % n;
        craftStatus = "";
        audio.play(SoundId.UI_HOVER, 0.5f, 1f);
    }

    /** Crafts the selected recipe through the host-authoritative command channel. */
    private void craftingCraft() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        List<Recipe> list = craftList();
        if (list.isEmpty()) {
            return;
        }
        Recipe r = list.get(Math.max(0, Math.min(list.size() - 1, craftSelected)));
        if (sandboxSession.world.canCraft(sandboxSession.localPlayerId, r)) {
            boolean ok = sandboxSession.submitCommand("craft:" + r.id);
            craftStatus = ok ? "Crafted " + r.outputCount + " x " + r.output.displayName
                    + (sandboxSession.world.creative ? " (creative - free)" : " - press P to place structures")
                    : "Host rejected the craft";
            audio.play(SoundId.UI_CLICK, 0.55f, ok ? 1f : 0.72f);
        } else {
            String block = sandboxSession.world.recipeBlockReason(sandboxSession.localPlayerId, r);
            craftStatus = block != null ? block : "Cannot craft that yet";
            audio.play(SoundId.UI_CLICK, 0.45f, 0.72f);
        }
    }

    /** Places one crafted structure kit (or the selected structure recipe) in front of the player. */
    private void craftingPlace() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        List<Recipe> list = craftList();
        if (list.isEmpty()) {
            return;
        }
        Recipe r = list.get(Math.max(0, Math.min(list.size() - 1, craftSelected)));
        if (!r.isPlaceable()) {
            craftStatus = "Only structure kits can be placed - select the STRUCTURES tab (or Field Fabricator)";
            audio.play(SoundId.UI_CLICK, 0.45f, 0.72f);
            return;
        }
        SandboxWorld.Player me = sandboxSession.world.players().get(sandboxSession.localPlayerId);
        if (me == null || me.countItem(r.output) < 1) {
            craftStatus = "Craft " + r.output.displayName + " first, then press P to place it";
            audio.play(SoundId.UI_CLICK, 0.45f, 0.72f);
            return;
        }
        boolean ok = sandboxSession.submitCommand("place:" + r.output.name());
        craftStatus = ok ? "Placed " + r.output.displayName + " ahead - check the world behind this panel"
                : "Too close to another structure - close and move, then place again";
        audio.play(SoundId.UI_CLICK, 0.55f, ok ? 1f : 0.72f);
    }

    /** Pointer/touch click on the crafting screen: tabs, recipe rows, CRAFT and PLACE buttons. */
    private void craftingClick() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        float w = Gdx.graphics.getBackBufferWidth();
        float h = Gdx.graphics.getBackBufferHeight();
        float s = h / 720f;
        int hit = CraftingScreen.hitTest(pointerX, pointerY, w, h, s, craftList().size());
        if (hit == CraftingScreen.HIT_CLOSE) {
            click();
            closeCrafting();
        } else if (hit == CraftingScreen.HIT_CRAFT) {
            craftingCraft();
        } else if (hit == CraftingScreen.HIT_PLACE) {
            craftingPlace();
        } else if (hit >= CraftingScreen.HIT_TAB_BASE) {
            craftingSelectTab(hit - CraftingScreen.HIT_TAB_BASE);
        } else if (hit >= 0) {
            if (hit != craftSelected) {
                audio.play(SoundId.UI_HOVER, 0.5f, 1f);
            }
            craftSelected = hit;
            craftStatus = "";
        }
    }

    // ---- shipyard ----

    private void openShipyard() {
        if (!sandboxActive || sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        shipyardSelected = Math.max(0, Math.min(ShipyardScreen.SYSTEMS.length - 1, shipyardSelected));
        shipyardStatus = "";
        hideSoftKeyboard();
        state = State.SHIPYARD;
        stateTime = 0f;
        chatTyping = false;
        applyCursorCapture(false);
        session.touch.cancelAll();
    }

    private void closeShipyard() {
        hideSoftKeyboard();
        state = State.PLAYING;
        stateTime = 0f;
        shipyardStatus = "";
        applyCursorCapture(true);
    }

    /**
     * Plain-language reason the selected ship system cannot be installed right now (also used by
     * the keyboard/pointer install action so the toast explains exactly what to craft or place).
     */
    private String installBlockReason(SandboxWorld world, int playerId, ShipModule module) {
        SandboxWorld.Player me = world.players().get(playerId);
        if (me == null) {
            return "Not in world";
        }
        Item kit = Item.kitForModule(module);
        if (kit == null) {
            return "This system has no kit";
        }
        int installed = world.installedCount(playerId, module);
        if (installed >= SandboxWorld.maxInstallable(module)) {
            return "All slots for " + ShipyardScreen.title(module) + " are already installed";
        }
        if (!world.creative && !world.hasStructure(StructureType.STARBASE_CORE)) {
            return "Place a Starbase Core first (craft it in STRUCTURES, then press P)";
        }
        if (me.countItem(kit) < 1) {
            return "Craft " + kit.displayName + " first (Field Fabricator, press C)";
        }
        return null;
    }

    /** Installs the selected system kit via the host-authoritative command channel. */
    private void shipyardInstall() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        if (shipyardSelected < 0 || shipyardSelected >= ShipyardScreen.SYSTEMS.length) {
            return;
        }
        ShipModule module = ShipyardScreen.SYSTEMS[shipyardSelected];
        String reason = installBlockReason(sandboxSession.world, sandboxSession.localPlayerId, module);
        if (reason != null) {
            shipyardStatus = reason;
            audio.play(SoundId.UI_CLICK, 0.45f, 0.72f);
            return;
        }
        boolean ok = sandboxSession.submitCommand("install:" + module.name());
        shipyardStatus = ok ? "Installed " + ShipyardScreen.title(module) + " - kit consumed" : "Host rejected the install";
        audio.play(SoundId.UI_CLICK, 0.55f, ok ? 1f : 0.72f);
    }

    /** Pointer/touch click in STARBASE SHIPWORKS: select a system card or press INSTALL. */
    private void shipyardClick() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        float w = Gdx.graphics.getBackBufferWidth();
        float h = Gdx.graphics.getBackBufferHeight();
        float s = h / 720f;
        int hit = ShipyardScreen.systemOrInstallAt(pointerX, pointerY, w, h, s);
        if (hit == ShipyardScreen.HIT_CLOSE) {
            click();
            closeShipyard();
        } else if (hit == ShipyardScreen.HIT_INSTALL) {
            shipyardInstall();
        } else if (hit >= 0) {
            if (hit != shipyardSelected) {
                audio.play(SoundId.UI_HOVER, 0.5f, 1f);
            }
            shipyardSelected = hit;
            shipyardStatus = "";
        }
    }

    // ---- scripted sandbox/lobby/orbit setups (deterministic, no sockets) ----

    private void setupSandboxScript(boolean shipyard) {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        sandboxSession.startLocal("Alex", true);
        SandboxWorld w = sandboxSession.world;
        w.join(2, "Blake");
        w.movePlayer(2, -6.5f, 6f, 36.5f, 205f, 2f);
        // v0.5 progression demo: Blake's starbase rises beside the pad while Alex has started crafting.
        placeScriptStructure(w, 2, StructureType.FABRICATOR, 12.5f, 15.0f);
        placeScriptStructure(w, 2, StructureType.SOLAR_ARRAY, 16.0f, 10.5f);
        placeScriptStructure(w, 2, StructureType.HABITAT_POD, -13.5f, 14.0f);
        placeScriptStructure(w, 2, StructureType.STARBASE_CORE, -16.0f, 7.5f);
        placeScriptStructure(w, 2, StructureType.STORAGE_LOCKER, 9.0f, 10.0f);
        for (String r : new String[] {"cobalt_ingot", "cobalt_ingot", "hull_plate", "hull_plate", "crystal_core",
                "pulse_cell", "carbon_weave", "control_circuit"}) {
            w.applyCommand(0, "craft:" + r);
        }
        if (shipyard) {
            // Craft and install a full set of ship systems at STARBASE SHIPWORKS (creative, so kits are free).
            String[] kits = {"cockpit_kit", "engine_kit", "thruster_kit", "reactor_kit", "reactor_kit",
                    "shield_kit", "cannon_kit", "cargo_kit"};
            for (String r : kits) {
                w.applyCommand(0, "craft:" + r);
            }
            String[] installs = {"COCKPIT", "ENGINE", "THRUSTER", "POWER", "POWER", "SHIELD", "CANNON", "CARGO"};
            for (String m : installs) {
                w.applyCommand(0, "install:" + m);
            }
            w.playerShip(0).blueprint.name = "Alex's Dart";
        }
        sandboxSession.addChatLine("Blake: base is coming together by the pad", Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2]);
        sandboxSession.addChatLine("Alex: gather ore, craft parts, then install my ship", Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2]);
        enterSandboxGameplay();
        sandboxSession.world = w;
        setSandboxStatus(shipyard ? "" : "E gather resources  |  C craft & place  |  B ship assembly  |  G toolgun");
        if (shipyard) {
            openShipyard();
            shipyardSelected = 4; // Deflector Shield
        }
    }

    /** Script helper: places a pre-crafted structure at world (tx,tz) using builder player's pose + yaw 0. */
    private static void placeScriptStructure(SandboxWorld w, int playerId, StructureType type, float tx, float tz) {
        // placeStructure puts the structure 2.8 m in front of the player along -Z at yaw 0.
        w.applyCommand(playerId, String.format(Locale.ROOT, "move:%.2f,6.00,%.2f,0,0", tx, tz + 2.8f));
        w.applyCommand(playerId, "craft:" + type.item.id());
        w.applyCommand(playerId, "place:" + type.item.name());
    }

    /** Scripted Field Fabricator screen: survival world mid-progression with a crafted base and ready components. */
    private void setupCraftingScript() {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        sandboxSession.startLocal("Alex", false);
        SandboxWorld w = sandboxSession.world;
        w.join(2, "Blake");
        // Blake's starbase around the pad (direct inventory grant for a deterministic screenshot world).
        placeScriptStructureDirect(w, 2, StructureType.FABRICATOR, 12.5f, 15.0f);
        placeScriptStructureDirect(w, 2, StructureType.SOLAR_ARRAY, 16.0f, 10.5f);
        placeScriptStructureDirect(w, 2, StructureType.HABITAT_POD, -13.5f, 14.0f);
        placeScriptStructureDirect(w, 2, StructureType.STARBASE_CORE, -16.0f, 7.5f);
        placeScriptStructureDirect(w, 2, StructureType.STORAGE_LOCKER, 9.0f, 10.0f);
        // Alex has worked through the hand recipes and the first Fabricator components.
        SandboxWorld.Player alex = w.players().get(0);
        for (String id : new String[] {"cobalt_ingot", "crystal_core", "hull_plate", "carbon_weave", "pulse_cell",
                "fabricator", "control_circuit"}) {
            alex.crafted.add(id);
        }
        alex.addItem(Item.COBALT_ORE, 5);
        alex.addItem(Item.REGOLITH, 4);
        alex.addItem(Item.COBALT_INGOT, 6);
        alex.addItem(Item.CRYSTAL_CORE, 3);
        alex.addItem(Item.HULL_PLATE, 6);
        alex.addItem(Item.CARBON_WEAVE, 3);
        alex.addItem(Item.PULSE_CELL, 4);
        alex.addItem(Item.CONTROL_CIRCUIT, 2);
        alex.addItem(Item.SALVAGE, 5);
        sandboxSession.addChatLine("Blake: base done - fabricator is humming", Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2]);
        sandboxSession.addChatLine("Alex: next up, power couplers then ship kits", Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2]);
        enterSandboxGameplay();
        sandboxSession.world = w;
        setSandboxStatus("");
        openCrafting();
        craftTab = Recipe.Tab.COMPONENTS.ordinal();
        craftSelected = 1; // Power Coupler: all inputs in stock for a READY screenshot
        craftStatus = "";
        pointerX = -100f;
        pointerY = -100f;
    }

    private static void placeScriptStructureDirect(SandboxWorld w, int playerId, StructureType type, float tx, float tz) {
        w.applyCommand(playerId, String.format(Locale.ROOT, "move:%.2f,6.00,%.2f,0,0", tx, tz + 2.8f));
        if (w.players().get(playerId) != null) {
            w.players().get(playerId).addItem(type.item, 1);
        }
        w.applyCommand(playerId, "place:" + type.item.name());
    }

    /** Deterministic first-person cockpit showcase: planet, relay station and a raider pair ahead. */
    private void setupOrbitCockpitScript() {
        closeNetworking();
        ShipBlueprint bp = ShipBlueprint.starterShip();
        bp.name = "Alex's Dart";
        bp.place(0, 0, -2, ShipModule.THRUSTER, null, true);
        bp.remove(1, 0, -1, null, true);
        bp.place(-1, 0, -1, ShipModule.CANNON, null, true);
        bp.place(1, 0, 2, ShipModule.ENGINE, null, true);
        OrbitSession os = new OrbitSession(renderer, content, audio, bp, "");
        os.setCockpitView(true);
        OrbitSimulation sim = os.sim;
        sim.position.set(-20f, 62f, 230f);
        sim.throttle = 0.82f;
        sim.speed = 168f;
        sim.yawDeg = 3f;
        sim.pitchDeg = -9f;
        sim.rollDeg = -5f;
        sim.boostEnergy = 78f;
        sim.shield = 22f;
        sim.kills = 2;
        sim.raiders.get(0).position.set(96f, 60f, -128f);
        sim.raiders.get(1).position.set(-92f, 40f, -108f);
        sim.raiders.get(2).position.set(18f, 6f, -52f);
        sim.raiders.get(3).position.set(158f, 22f, -36f);
        for (OrbitSimulation.Raider rd : sim.raiders) {
            rd.state = 0;
            rd.fireCooldown = 6f;
            rd.yawDeg = 174f;
        }
        sim.raiders.get(0).hp = 21f;
        InputState in = new InputState();
        os.snapCamera();
        for (int i = 0; i < 24; i++) {
            os.update(1f / 60f, in);
            in.endFrame();
        }
        os.snapCamera();
        orbitSession = os;
        state = State.ORBIT;
        sandboxActive = false;
        orbitSession.bindCamera(scene.camera);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /**
     * Deterministic walk-around interior showcase: Alex's expanded Dart parked in orbit with
     * Blake aboard as gunner; Alex stands on the pilot deck looking through the canopy at Vesper
     * and the relay station. Exercises the real local sandbox link (crew + interior replication).
     */
    private void setupOrbitInteriorScript() {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        sandboxSession.startLocal("Alex", true);
        sandboxSession.connectAsHost();
        sandboxActive = true;
        SandboxWorld w = sandboxSession.world;
        w.orbitTime = 0f;
        w.join(1, "Blake");
        w.applyCommand(0, "shipstarter");
        w.applyCommand(0, "build:0,-1,0,CARGO");
        w.applyCommand(0, "build:0,1,1,THRUSTER");
        w.applyCommand(0, "build:2,0,0,POWER");
        w.playerShip(0).blueprint.name = "Alex's Dart";
        w.applyCommand(1, "shipstarter");
        w.applyCommand(0, "orbit:-20,62,230,4,-7,-4,0.62");
        w.applyCommand(1, "orbit:6,62,230,0,0,0,0.4");
        w.applyCommand(1, "board:ship,0");
        w.applyCommand(0, "gunner:1");
        w.applyCommand(0, "interior:0,-2.55,0,-2");
        ShipBlueprint bp = sandboxSession.localShipBlueprint();
        OrbitSession os = new OrbitSession(renderer, content, audio, bp, sandboxSession.lobbyCode, sandboxSession);
        orbitShipId = sandboxSession.localActiveShipId();
        os.placeShip(-20f, 62f, 230f, 4f, -7f, -4f, 0.62f);
        os.setCockpitView(false);
        orbitTouch.cancelAll();
        orbitTouch.layout(1280f, 720f, 1f);
        orbitTouch.setVisible(isAndroid());
        orbitSession = os;
        state = State.ORBIT;
        sandboxSession.tick(1f / 60f, null, null);
        InputState in = new InputState();
        os.update(1f / 60f, in);
        os.toggleInterior();
        os.setInteriorPoseForScript(1.35f, -2.95f, -22f, -4f);
        for (int i = 0; i < 24; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
        }
        os.snapCamera();
        orbitSession.bindCamera(scene.camera);
        orbitTouch.setWalkMode(true);
        os.setTouchInput(orbitTouch);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /**
     * Deterministic docked-panel showcase: Alex's Dart hails the Vesper Trader 'Mule' with a hold
     * of barter goods so the trade offers are affordable and the panel lists BOARD / TRADE.
     */
    private void setupOrbitDockScript() {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        sandboxSession.startLocal("Alex", true);
        sandboxSession.connectAsHost();
        sandboxActive = true;
        SandboxWorld w = sandboxSession.world;
        w.orbitTime = 0f;
        w.applyCommand(0, "shipstarter");
        w.playerShip(0).blueprint.name = "Alex's Dart";
        SandboxWorld.Player me = w.players().get(0);
        me.addItem(Item.COBALT_ORE, 5);
        me.addItem(Item.ICE, 2);
        me.addItem(Item.SALVAGE, 2);
        me.addItem(Item.CRYSTAL_SHARD, 2);
        me.addItem(Item.ALIEN_FIBER, 2);
        me.addItem(Item.REGOLITH, 2);
        float[] npc = w.npcPose(1);
        float sx = npc[0] + 8f, sy = npc[1] + 3f, sz = npc[2] + 42f;
        float yaw = (float) Math.toDegrees(Math.atan2(npc[0] - sx, -(npc[2] - sz)));
        w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,%.2f,0,0,0.35", sx, sy, sz, yaw));
        ShipBlueprint bp = sandboxSession.localShipBlueprint();
        OrbitSession os = new OrbitSession(renderer, content, audio, bp, "", sandboxSession);
        orbitShipId = sandboxSession.localActiveShipId();
        os.placeShip(sx, sy, sz, yaw, 0f, 0f, 0.35f);
        orbitTouch.cancelAll();
        orbitTouch.layout(1280f, 720f, 1f);
        orbitTouch.setVisible(isAndroid());
        orbitSession = os;
        state = State.ORBIT;
        sandboxSession.tick(1f / 60f, null, null);
        InputState in = new InputState();
        os.update(1f / 60f, in);
        os.openDockPanelForKey("npc,1");
        for (int i = 0; i < 18; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
        }
        os.snapCamera();
        orbitSession.bindCamera(scene.camera);
        os.setTouchInput(orbitTouch);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /** Deterministic reactor-power showcase: tuned cockpit pose with asymmetric ENG/WPN/SHD/GRAV pips. */
    private void setupOrbitPowerScript() {
        closeNetworking();
        ShipBlueprint bp = ShipBlueprint.starterShip();
        bp.name = "Alex's Dart";
        bp.place(0, 1, 1, ShipModule.THRUSTER, null, true);
        bp.place(2, 0, 0, ShipModule.POWER, null, true);
        bp.place(-2, 0, 0, ShipModule.POWER, null, true);
        OrbitSession os = new OrbitSession(renderer, content, audio, bp, "");
        os.setCockpitView(true);
        OrbitSimulation sim = os.sim;
        sim.position.set(-20f, 62f, 230f);
        sim.throttle = 0.82f;
        sim.speed = 168f;
        sim.yawDeg = 3f;
        sim.pitchDeg = -9f;
        sim.rollDeg = -5f;
        sim.boostEnergy = 78f;
        sim.setPower(new ShipPower(sim.power.capacity(), 4, 2, 1, 4));
        sim.shield = 22f;
        sim.gravCharge = 0.62f;
        sim.kills = 2;
        sim.raiders.get(0).position.set(96f, 60f, -128f);
        sim.raiders.get(1).position.set(-92f, 40f, -108f);
        sim.raiders.get(2).position.set(18f, 6f, -52f);
        sim.raiders.get(3).position.set(158f, 22f, -36f);
        for (OrbitSimulation.Raider rd : sim.raiders) {
            rd.state = 0;
            rd.fireCooldown = 6f;
            rd.yawDeg = 174f;
        }
        os.selectPowerChannel(1);
        InputState in = new InputState();
        for (int i = 0; i < 20; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
        }
        os.snapCamera();
        orbitSession = os;
        state = State.ORBIT;
        sandboxActive = false;
        orbitShipId = 0;
        orbitTouch.cancelAll();
        orbitTouch.setVisible(false);
        orbitSession.setTouchInput(null);
        orbitSession.bindCamera(scene.camera);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /** Script helper: auto-layout assembled frontier ship (creative). */
    private static void buildScriptShip(SandboxWorld w, int playerId, int reactors, boolean grav, boolean miner, boolean cargo) {
        for (String k : new String[] {"cockpit_kit", "engine_kit"}) {
            w.applyCommand(playerId, "craft:" + k);
        }
        for (int i = 0; i < reactors; i++) {
            w.applyCommand(playerId, "craft:reactor_kit");
        }
        if (grav) {
            w.applyCommand(playerId, "craft:grav_drive_kit");
        }
        if (miner) {
            w.applyCommand(playerId, "craft:miner_kit");
        }
        if (cargo) {
            w.applyCommand(playerId, "craft:cargo_kit");
        }
        w.applyCommand(playerId, "install:COCKPIT");
        w.applyCommand(playerId, "install:ENGINE");
        for (int i = 0; i < reactors; i++) {
            w.applyCommand(playerId, "install:POWER");
        }
        if (grav) {
            w.applyCommand(playerId, "install:GRAV");
        }
        if (miner) {
            w.applyCommand(playerId, "install:MINER");
        }
        if (cargo) {
            w.applyCommand(playerId, "install:CARGO");
        }
    }

    /** Deterministic local-host orbit staging shared by the v0.8 Star Map / jump / mining scripts. */
    private OrbitSession stageFrontierOrbitScript(boolean minerAndCargo, float x, float y, float z, float yaw, float pitch,
                                                  float roll, float throttle) {
        sandboxSession = new SandboxSession(null);
        sandboxSession.startLocal("Alex", true);
        sandboxSession.connectAsHost();
        sandboxActive = true;
        SandboxWorld w = sandboxSession.world;
        w.orbitTime = 0f;
        buildScriptShip(w, 0, 2, true, minerAndCargo, minerAndCargo);
        w.playerShip(0).blueprint.name = "Alex's Dart";
        w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f",
                x, y, z, yaw, pitch, roll, throttle));
        w.playerShip(0).gravCharge = 1f;
        ShipBlueprint bp = sandboxSession.localShipBlueprint();
        OrbitSession os = new OrbitSession(renderer, content, audio, bp, sandboxSession.lobbyCode, sandboxSession);
        orbitShipId = sandboxSession.localActiveShipId();
        os.placeShip(x, y, z, yaw, pitch, roll, throttle);
        orbitTouch.cancelAll();
        orbitTouch.layout(1280f, 720f, 1f);
        orbitTouch.setVisible(false);
        os.setTouchInput(null);
        orbitSession = os;
        state = State.ORBIT;
        sandboxSession.tick(1f / 60f, null, null);
        InputState in = new InputState();
        for (int i = 0; i < 4; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
        }
        return os;
    }

    /** v0.8 gallery script: Star Map overlay open with another star system selected and route ready. */
    private void setupStarMapScript() {
        closeNetworking();
        OrbitSession os = stageFrontierOrbitScript(false, -20f, 62f, 230f, 4f, -7f, -4f, 0.62f);
        os.toggleStarMap();
        com.codyedwin.aurora.ui.StarMapScreen.State st = os.starMapState();
        int destSys = Math.min(1, sandboxSession.world.universe().systems().size() - 1);
        st.selectedSystem = destSys;
        st.selectedPlanet = 0;
        st.status = "";
        os.snapCamera();
        orbitSession.bindCamera(scene.camera);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /** v0.8 gallery script: host-validated grav jump to another star system with arrival HUD. */
    private void setupJumpScript() {
        closeNetworking();
        OrbitSession os = stageFrontierOrbitScript(false, -20f, 62f, 230f, 4f, -7f, -4f, 0.62f);
        Universe u = sandboxSession.world.universe();
        int destSys = Math.min(1, u.systems().size() - 1);
        com.codyedwin.aurora.ui.StarMapScreen.State st = os.starMapState();
        st.selectedSystem = destSys;
        st.selectedPlanet = 0;
        os.starMapJump();
        InputState in = new InputState();
        for (int i = 0; i < 8; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
        }
        // Frame the newly arrived planet/station with the same tuned orbit composition.
        os.placeShip(-20f, 62f, 230f, 4f, -7f, -4f, 0.62f);
        for (int i = 0; i < 3; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
        }
        os.snapCamera();
        orbitSession.bindCamera(scene.camera);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /** v0.8 gallery script: ship mining laser firing at a nearby belt asteroid with cargo HUD. */
    private void setupOrbitMiningScript() {
        closeNetworking();
        OrbitSession os = stageFrontierOrbitScript(true, 0f, 10f, 120f, 0f, 0f, 0f, 0.25f);
        SandboxWorld w = sandboxSession.world;
        SandboxWorld.AsteroidNode rock = null;
        for (SandboxWorld.AsteroidNode a : w.systemAsteroids(0).values()) {
            if (a.alive() && Math.abs(a.x) < 280f && a.z < -40f) {
                rock = a;
                break;
            }
        }
        if (rock == null) {
            rock = w.systemAsteroids(0).get(0);
        }
        float sx = rock.x + 8f, sy = rock.y + 6f, sz = rock.z + 78f;
        float yaw = (float) Math.toDegrees(Math.atan2(rock.x - sx, -(rock.z - sz)));
        float distXZ = (float) Math.hypot(rock.x - sx, rock.z - sz);
        float pitch = (float) Math.toDegrees(Math.atan2(rock.y - sy, Math.max(1f, distXZ)));
        String pose = String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,%.2f,%.2f,0,0.22", sx, sy, sz, yaw, pitch);
        w.applyCommand(0, pose);
        os.placeShip(sx, sy, sz, yaw, pitch, 0f, 0.22f);
        InputState in = new InputState();
        for (int i = 0; i < 3; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
        }
        os.requestMineNow();
        for (int i = 0; i < 6; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
        }
        os.snapCamera();
        orbitSession.bindCamera(scene.camera);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /** Helper: sets the local player on a frontier planet and stages deterministic outpost structures. */
    private void stageFrontierSurface(Planet planet, float[][] structures, float outpostSeconds) {
        sandboxSession = new SandboxSession(null);
        sandboxSession.startLocal("Alex", true);
        sandboxSession.connectAsHost();
        sandboxActive = true;
        SandboxWorld w = sandboxSession.world;
        SandboxWorld.Player me = w.players().get(0);
        me.systemId = planet.systemId;
        me.planetId = planet.id;
        for (float[] st : structures) {
            StructureType type = StructureType.values()[(int) st[2]];
            placeScriptStructureDirect(w, 0, type, st[0], st[1]);
        }
        // Player stands near the outpost looking across the base toward the horizon.
        w.movePlayer(0, structures.length > 0 ? 0f : 0f, 6f, 33f, 180f, -2f);
        if (outpostSeconds > 0) {
            w.stepOutposts(outpostSeconds);
        }
        loadedPlanetKey = "";
        syncSurfacePlanet(false);
        session.setSandboxPresentation(true);
        session.restart();
        // Face the placed structures (placed ahead of stand positions at z = tz).
        float lookZ = structures.length > 0 ? 12f : 10f;
        session.sim.player.teleport(0f, session.world.terrain.height(0f, lookZ + 20f), lookZ + 20f, 0f, -4f);
        state = State.PLAYING;
        stateTime = 0f;
        touchChosen = false;
        toolMode = 0;
        session.drawViewmodel = false;
        audio.startAmbience();
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /** v0.8 gallery script: procedurally generated frontier planet surface + landed outpost. */
    private void setupPlanetSurfaceScript() {
        closeNetworking();
        Universe u = Universe.fromSeed(1867L);
        Planet planet = u.startSystem().planet(2); // Lumen — crystalline world in the Helios system
        stageFrontierSurface(planet, new float[][] {
                {6f, 12f, StructureType.EXTRACTOR.ordinal()},
                {13f, 13f, StructureType.SOLAR_ARRAY.ordinal()},
                {18f, 15f, StructureType.CARGO_LINK.ordinal()},
                {-7f, 14f, StructureType.STORAGE_LOCKER.ordinal()}
        }, 90f);
    }

    /** v0.8 gallery script: outposts v2 extractor farm with storage/cargo links and solar gating HUD. */
    private void setupOutpostV2Script() {
        closeNetworking();
        Universe u = Universe.fromSeed(1867L);
        Planet planet = u.system(3).planet(0); // Mica — volcanic world in the Tarn system
        stageFrontierSurface(planet, new float[][] {
                {-9f, 12f, StructureType.EXTRACTOR.ordinal()},
                {8f, 12f, StructureType.EXTRACTOR.ordinal()},
                {-15f, 15f, StructureType.SOLAR_ARRAY.ordinal()},
                {14f, 15f, StructureType.SOLAR_ARRAY.ordinal()},
                {-3f, 16f, StructureType.CARGO_LINK.ordinal()},
                {3f, 16f, StructureType.CARGO_LINK.ordinal()},
                {-10f, 20f, StructureType.STORAGE_LOCKER.ordinal()},
                {10f, 20f, StructureType.STORAGE_LOCKER.ordinal()}
        }, 180f);
    }

    private void setupHostLobbyScript() {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        sandboxSession.isHost = true;
        sandboxSession.lobbyCode = "SF-K7X2-9Q4M";
        sandboxSession.relayOnline = true;
        sandboxSession.relayAddress = "relay.starfall.example:7777";
        sandboxSession.directPort = 7778;
        sandboxSession.creative = false;
        sandboxSession.world = new SandboxWorld("Vesper Yard", 1867L, false);
        sandboxSession.world.hostId = 0;
        sandboxSession.world.join(0, "Alex");
        sandboxSession.world.join(1, "Blake");
        sandboxSession.world.join(2, "Casey");
        sandboxSession.status = "Relay online (" + sandboxSession.relayAddress + ") | direct port 7778";
        state = State.HOST_LOBBY;
        applyCursorCapture(false);
    }

    private void setupJoinLobbyScript() {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        LanDiscovery.LobbyInfo a = new LanDiscovery.LobbyInfo();
        a.host = "192.168.2.50";
        a.port = 7778;
        a.code = "SF-K7X2-9Q4M";
        a.worldName = "Vesper Yard";
        a.players = 2;
        a.capacity = 8;
        LanDiscovery.LobbyInfo b = new LanDiscovery.LobbyInfo();
        b.host = "192.168.2.71";
        b.port = 7778;
        b.code = "SF-AB12-CD34";
        b.worldName = "Blake's Hangar";
        b.players = 1;
        b.capacity = 8;
        sandboxSession.lanLobbies = List.of(a, b);
        codeEntry = "SF-K7X2-9Q4M";
        lanSelection = 0;
        lobbyStatus = "";
        state = State.JOIN_LOBBY;
        applyCursorCapture(false);
    }

    // ---- v0.9 gallery scripts ----

    private void prepareCareerBackdrop(Background bg, boolean choose) {
        closeNetworking();
        Universe u = Universe.fromSeed(1867L);
        stageFrontierSurface(u.startPlanet(), new float[][] {
                {12.5f, 15.0f, StructureType.FABRICATOR.ordinal()},
                {16.0f, 10.5f, StructureType.SOLAR_ARRAY.ordinal()},
                {-16.0f, 7.5f, StructureType.STARBASE_CORE.ordinal()},
                {-12.0f, 13.0f, StructureType.HABITAT_POD.ordinal()}
        }, 0f);
        SandboxWorld w = sandboxSession.world;
        if (choose && bg != null) {
            w.chooseBackground(0, bg);
        }
        pointerX = -100f;
        pointerY = -100f;
        careerReturnState = State.PLAYING;
        careerStatus = "";
        lastSeenScanCount = w.players().get(0).career.scanCount;
        scanToast = "";
        scanToastTimer = 0f;
        state = State.CAREER;
    }

    private void setupBackgroundSelectScript() {
        prepareCareerBackdrop(null, false);
        careerTab = CareerScreen.TAB_BACKGROUND;
        careerSelected = Background.SMUGGLER.ordinal();
    }

    private void setupCareerScript() {
        prepareCareerBackdrop(Background.BOUNTY_HUNTER, true);
        SandboxWorld w = sandboxSession.world;
        w.addReputation(0, Faction.HELIOS_AUTHORITY, 20);
        w.addSkillXp(0, Skill.COMBAT, 70);
        List<Contract> offers = w.contractOffers(0);
        String bountyId = null, smuggleId = null;
        for (Contract c : offers) {
            if (c.type == ContractType.BOUNTY) {
                bountyId = c.id;
            } else if (c.type == ContractType.SMUGGLE) {
                smuggleId = c.id;
            }
        }
        if (bountyId != null) {
            w.acceptContract(0, bountyId);
            w.progressContracts(0, "bounty_kills", 1);
        }
        if (smuggleId != null) {
            w.acceptContract(0, smuggleId);
            w.progressContracts(0, "smuggling_units", 1);
        }
        careerTab = CareerScreen.TAB_CONTRACTS;
        careerSelected = 0;
    }

    private void setupCareerSkillsScript() {
        prepareCareerBackdrop(Background.EXPLORER, true);
        SandboxWorld w = sandboxSession.world;
        w.addReputation(0, Faction.FREE_TRADERS, 32);
        w.addReputation(0, Faction.BLACKWAKE, -18);
        w.addReputation(0, Faction.HELIOS_AUTHORITY, 12);
        w.addSkillXp(0, Skill.SURVEY, 120);
        w.addSkillXp(0, Skill.TRADE, 60);
        w.addSkillXp(0, Skill.PILOTING, 45);
        w.addSkillXp(0, Skill.SMUGGLING, 18);
        careerTab = CareerScreen.TAB_CAREER;
        careerSelected = 0;
    }

    private void setupCrewScript() {
        prepareCareerBackdrop(Background.COLONIST, true);
        SandboxWorld w = sandboxSession.world;
        SandboxWorld.Player me = w.players().get(0);
        // Give a deterministic roster of two hired hands and one open offer.
        me.career.earn(400);
        w.hireCrew(0, 0);
        w.hireCrew(0, 1);
        int i = 0;
        for (CrewMember cm : me.career.crew().values()) {
            w.assignCrew(0, cm.id, i == 0 ? CrewStation.GUNNER : CrewStation.ENGINEER);
            i++;
        }
        careerTab = CareerScreen.TAB_CREW;
        careerSelected = 0;
    }

    private void setupMarketScript() {
        prepareCareerBackdrop(Background.TRADER, true);
        SandboxWorld w = sandboxSession.world;
        SandboxWorld.Player me = w.players().get(0);
        // A couple of completed trades for a lively ledger.
        w.buyGoods(0, Item.COOLANT, 2);
        w.sellGoods(0, Item.MED_VIALS, 1);
        me.career.surveyData = 3;
        careerTab = CareerScreen.TAB_MARKET;
        careerSelected = 0;
        careerStatus = "";
    }

    private void setupContrabandScanScript() {
        prepareCareerBackdrop(Background.SMUGGLER, true);
        SandboxWorld w = sandboxSession.world;
        SandboxWorld.Player me = w.players().get(0);
        me.addItem(Item.SPICE, 1);
        boolean caught = false;
        for (int i = 0; i < 40 && !caught; i++) {
            me.career.credits = 640;
            caught = w.scanAtOutpost(0);
        }
        if (!caught) {
            // Force the deterministic sequence further if needed.
            for (int i = 0; i < 200 && !caught; i++) {
                me.addItem(Item.STIMS, 1);
                me.career.credits = 640;
                caught = w.scanAtOutpost(0);
            }
        }
        // Show the market after the inspection: a fresh shipment waiting and the banner result.
        me.addItem(Item.SPICE, 1);
        me.addItem(Item.STIMS, 1);
        me.career.surveyData = 1;
        scanToast = me.career.lastScanMessage;
        scanToastCaught = me.career.lastScanResult == CareerState.ScanResult.CAUGHT;
        scanToastTimer = 99f;
        lastSeenScanCount = me.career.scanCount;
        careerTab = CareerScreen.TAB_MARKET;
        careerSelected = 2; // Glow Spice
        careerStatus = "";
    }

    private void setupColonistOutpostScript() {
        closeNetworking();
        Universe u = Universe.fromSeed(1867L);
        Planet planet = u.startSystem().planet(1);
        stageFrontierSurface(planet, new float[][] {
                {-8f, 12f, StructureType.EXTRACTOR.ordinal()},
                {8f, 12f, StructureType.EXTRACTOR.ordinal()},
                {-15f, 15f, StructureType.SOLAR_ARRAY.ordinal()},
                {15f, 15f, StructureType.SOLAR_ARRAY.ordinal()},
                {-3f, 16f, StructureType.CARGO_LINK.ordinal()},
                {3f, 16f, StructureType.CARGO_LINK.ordinal()},
                {-10f, 20f, StructureType.STORAGE_LOCKER.ordinal()},
                {10f, 20f, StructureType.STORAGE_LOCKER.ordinal()},
                {0f, 23f, StructureType.STARBASE_CORE.ordinal()},
                {-18f, 21f, StructureType.HABITAT_POD.ordinal()}
        }, 0f);
        SandboxWorld w = sandboxSession.world;
        w.chooseBackground(0, Background.COLONIST);
        SandboxWorld.Player me = w.players().get(0);
        me.career.earn(1500);
        w.upgradeOutpost(0);
        w.upgradeOutpost(0);
        w.hireCrew(0, 0);
        int crewId = me.career.crew().keySet().iterator().next();
        w.assignCrew(0, crewId, CrewStation.ENGINEER);
        w.stepOutposts(240f);
        w.stepCareer(90f);
        state = State.PLAYING;
        careerReturnState = State.PLAYING;
        setSandboxStatus("Colonist outpost tier " + w.outpostTier(planet.systemId, planet.id));
    }

    private void setupOrbitScript(boolean combat) {
        closeNetworking();
        ShipBlueprint bp = ShipBlueprint.starterShip();
        bp.name = "Alex's Dart";
        bp.place(0, 0, -2, ShipModule.THRUSTER, null, true);
        bp.remove(1, 0, -1, null, true);
        bp.place(-1, 0, -1, ShipModule.CANNON, null, true);
        bp.place(1, 0, 2, ShipModule.ENGINE, null, true);
        OrbitSession os = new OrbitSession(renderer, content, audio, bp, "");
        InputState in = new InputState();
        if (combat) {
            OrbitSimulation sim = os.sim;
            sim.position.set(0f, 12f, 96f);
            sim.throttle = 0.85f;
            sim.yawDeg = 4f;
            sim.pitchDeg = 2f;
            sim.raiders.get(0).position.set(-58f, 30f, -120f);
            sim.raiders.get(1).position.set(64f, 22f, -88f);
            sim.raiders.get(2).position.set(14f, -8f, -190f);
            sim.raiders.get(3).position.set(-34f, 52f, -230f);
            for (OrbitSimulation.Raider rd : sim.raiders) {
                rd.state = 0;
                rd.fireCooldown = 3f;
                rd.yawDeg = 180f;
            }
            sim.raiders.get(0).hp = 21f;
            sim.kills = 2;
            in.press(GameAction.FIRE);
            in.hold(GameAction.FIRE);
            for (int i = 0; i < 26; i++) {
                os.update(1f / 60f, in);
                in.endFrame();
            }
            os.update(1f / 60f, in);
            in.endFrame();
        } else {
            os.sim.throttle = 0.7f;
            os.sim.position.set(-24f, 16f, 92f);
            os.sim.yawDeg = 8f;
            os.sim.pitchDeg = 3f;
            for (int i = 0; i < 70; i++) {
                os.update(1f / 60f, in);
                in.endFrame();
            }
        }
        os.snapCamera();
        orbitSession = os;
        state = State.ORBIT;
        sandboxActive = false;
        orbitSession.bindCamera(scene.camera);
    }

    // ------------------------------------------------------------------ interactive controls

    private void startNewGame() {
        if (session.currentPlanet == null || session.currentPlanet.systemId != 0 || session.currentPlanet.id != 0) {
            session.loadPlanet(com.codyedwin.aurora.sandbox.Universe.fromSeed(1867L).startPlanet());
        }
        session.restart();
        // Fresh run: restore the full preset render scale and clear governor history.
        governor.reset(renderer.quality().renderScale);
        renderer.setRenderScale(governor.currentScale());
        state = State.PLAYING;
        stateTime = 0f;
        touchChosen = false;
        session.touch.cancelAll();
        showPlatformTouchOverlay();
        statusMessage = "Deployed at Helios Outpost";
        statusMessageAge = 0f;
        session.hud.addFeed("Helios Outpost - relay offline", Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2]);
        session.hud.addFeed("Signal Lost: restore the comms relay", Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2]);
        audio.startAmbience();
        applyCursorCapture(true);
    }

    private void applyCursorCapture(boolean capture) {
        if (scriptMode) {
            return;
        }
        if (isAndroid()) {
            // Android has no cursor to catch: ask the launcher to hold pointer capture instead so
            // hardware mouse motion arrives as relative deltas during gameplay.
            MouseDeltaProviders.requestCapture(capture);
            return;
        }
        try {
            if (capture) {
                Gdx.input.setCursorCatched(true);
                desktopCursorCaptured = true;
            } else if (desktopCursorCaptured) {
                Gdx.input.setCursorCatched(false);
                desktopCursorCaptured = false;
            }
        } catch (RuntimeException ignored) {
            desktopCursorCaptured = false;
        }
    }

    private void setState(State next) {
        state = next;
        stateTime = 0f;
        boolean gameplayInput = next == State.PLAYING || next == State.ORBIT;
        applyCursorCapture(gameplayInput);
        if (hardwareInput != null) {
            hardwareInput.setEnabled(gameplayInput && !chatTyping);
            hardwareInput.setLookActive(gameplayInput && !chatTyping);
        }
        if (!gameplayInput && session != null) {
            session.touch.cancelAll();
            inputState.reset();
        }
        if (next != State.PLAYING && session != null) {
            audio.stopLoop(SoundId.MINE_BEAM);
        }
    }

    /** Live graphics preset switch from the pause menu (or harness); rebuilds targets safely. */
    private void applyQualityPreset(QualitySettings.Preset preset) {
        QualitySettings q = QualitySettings.preset(preset);
        renderer.setQuality(q);
        if (session != null) {
            session.applyQuality(q);
        }
        if (vistaWorld != null) {
            vistaWorld.applyQuality(q);
        }
        if (governor != null) {
            governor.reset(q.renderScale);
            renderer.setRenderScale(governor.currentScale());
        }
        Gdx.app.log("Aurora", "quality switched to " + q.preset + " renderScale=" + q.renderScale
                + " internalRes=" + renderer.width() + "x" + renderer.height());
    }

    /** Steps the graphics preset forward ({@code dir > 0}) or backward, wrapping around. */
    private void cycleGraphics(int dir) {
        QualitySettings.Preset[] all = QualitySettings.Preset.values();
        int current = renderer.quality().preset.ordinal();
        int next = ((current + (dir >= 0 ? 1 : -1)) % all.length + all.length) % all.length;
        applyQualityPreset(all[next]);
        audio.play(com.codyedwin.aurora.audio.SoundId.UI_CLICK, 0.7f, 1f);
    }

    private String graphicsLabel() {
        return renderer.quality().preset.label();
    }

    private void activatePauseItem(int index) {
        switch (index) {
            case Screens.PAUSE_RESUME -> setState(State.PLAYING);
            case Screens.PAUSE_GRAPHICS -> cycleGraphics(1);
            case Screens.PAUSE_LOOK -> cycleLookSensitivity(1);
            case Screens.PAUSE_SAVE -> {
                if (sandboxActive && sandboxSession != null && sandboxSession.world != null) {
                    try {
                        Gdx.files.local(SANDBOX_SAVE_PATH).writeString(sandboxSession.world.save(), false);
                        continueSaveAvailable = true;
                        setSandboxStatus("World snapshot saved to " + SANDBOX_SAVE_PATH);
                    } catch (RuntimeException ex) {
                        setSandboxStatus("Save failed: " + ex.getMessage());
                    }
                    setState(State.PLAYING);
                } else {
                    try {
                        String json = SaveCodec.toJson(session.sim.captureSave());
                        Gdx.files.local("saves/slot1.json").writeString(json, false);
                        statusMessage = "Progress saved to slot 1";
                    } catch (RuntimeException ex) {
                        statusMessage = "Save failed: " + ex.getMessage();
                    }
                    statusMessageAge = 0f;
                    setState(State.PLAYING);
                    session.hud.addFeed(statusMessage, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2]);
                }
            }
            case Screens.PAUSE_QUIT -> {
                if (sandboxActive) {
                    leaveSandboxToMenu();
                } else {
                    setState(State.TITLE);
                    audio.startAmbience();
                }
            }
            default -> {
            }
        }
    }

    private void onBackOrEscape() {
        switch (state) {
            case PLAYING -> {
                if (chatTyping) {
                    setChatTyping(false);
                } else {
                    setState(State.PAUSED);
                }
            }
            case ORBIT -> leaveOrbit("Returned to Helios Outpost");
            case SHIPYARD -> closeShipyard();
            case CRAFTING -> closeCrafting();
            case CAREER -> closeCareer();
            case GUIDE -> closeGuide();
            case OUTPOST -> closeOutpost();
            case PAUSED -> setState(State.PLAYING);
            case INVENTORY -> setState(State.PLAYING);
            case HOST_LOBBY, JOIN_LOBBY, DIRECT_CONNECT -> leaveSandboxToMenu();
            case JOINING -> {
                if (sandboxSession != null) {
                    sandboxSession.close();
                }
                sandboxSession = new SandboxSession(null);
                state = joinReturnState;
                lobbyStatus = "Connection cancelled";
            }
            case TITLE -> {
                // Desktop: quit on Esc from title.
                if (!isAndroid()) {
                    Gdx.app.exit();
                }
            }
            default -> {
            }
        }
    }

    private void onConfirm() {
        switch (state) {
            case TITLE -> activateMainItem(mainSelection);
            case PAUSED -> activatePauseItem(pauseSelection);
            case HOST_LOBBY -> startHostWorld();
            case JOIN_LOBBY -> joinSelectedLobby();
            case DIRECT_CONNECT -> beginJoinDirect(directAddress, directCode);
            case DEAD -> startNewGame();
            case VICTORY -> {
                session.sim.acknowledgeVictory();
                setState(State.PLAYING);
            }
            default -> {
            }
        }
    }

    /** Main menu actions: continue, single-player sandbox, host, join lobby, direct connect, quit. */
    private void activateMainItem(int index) {
        if (!SandboxScreens.mainItemEnabled(index, continueSaveAvailable)) {
            return;
        }
        switch (index) {
            case SandboxScreens.MAIN_CONTINUE -> continueSandboxFromSave();
            case SandboxScreens.MAIN_SINGLE -> startSinglePlayerSandbox();
            case SandboxScreens.MAIN_HOST -> openHostLobby();
            case SandboxScreens.MAIN_JOIN -> openJoinLobby();
            case SandboxScreens.MAIN_DIRECT -> openDirectConnect();
            case SandboxScreens.MAIN_QUIT -> Gdx.app.exit();
            default -> {
            }
        }
    }

    // ---- sandbox save slot (saves/sandbox_slot1.txt) ----

    /** Re-reads whether the sandbox save slot exists so CONTINUE SANDBOX can enable/disable itself. */
    private void refreshContinueSave() {
        try {
            continueSaveAvailable = Gdx.files != null && Gdx.files.local(SANDBOX_SAVE_PATH).exists();
        } catch (RuntimeException ex) {
            continueSaveAvailable = false;
        }
    }

    /** Reads the sandbox save snapshot text, or returns null when missing/unreadable/blank. */
    private static String readSandboxSave() {
        try {
            if (Gdx.files == null) {
                return null;
            }
            com.badlogic.gdx.files.FileHandle f = Gdx.files.local(SANDBOX_SAVE_PATH);
            if (!f.exists()) {
                return null;
            }
            String text = f.readString("UTF-8");
            return text == null || text.isBlank() ? null : text;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static float readSandboxSaveAgeSeconds() {
        try {
            if (Gdx.files == null) {
                return 0f;
            }
            com.badlogic.gdx.files.FileHandle f = Gdx.files.local(SANDBOX_SAVE_PATH);
            if (!f.exists()) {
                return 0f;
            }
            return Math.max(0f, (System.currentTimeMillis() - f.lastModified()) / 1000f);
        } catch (RuntimeException ex) {
            return 0f;
        }
    }

    /** CONTINUE SANDBOX: resumes the saved world locally as host with the player back at the pad. */
    private void continueSandboxFromSave() {
        String text = readSandboxSave();
        if (text == null) {
            continueSaveAvailable = false;
            return;
        }
        try {
            float away = readSandboxSaveAgeSeconds();
            SandboxWorld loaded = SandboxWorld.load(text);
            // Host catch-up: outposts kept producing while the save sat on disk (capped at 8 h).
            boolean caughtUp = loaded.catchUpOutposts(away);
            loaded = loaded.prepareForHost("Pathfinder");
            closeNetworking();
            sandboxSession = new SandboxSession(null);
            sandboxSession.startLocal("Pathfinder", loaded.creative);
            sandboxSession.world = loaded;
            sandboxSession.localPlayerId = 0;
            loadedPlanetKey = "";
            enterSandboxGameplay();
            setSandboxStatus("Continued from " + SANDBOX_SAVE_PATH
                    + (caughtUp ? " - outposts caught up while away" : "")
                    + " - press B for the shipyard, G for the toolgun");
        } catch (RuntimeException ex) {
            setSandboxStatus("Load failed: " + ex.getMessage());
        }
    }

    /** Host lobby key L: loads saves/sandbox_slot1.txt as the lobby's starting world. */
    private void loadSnapshotIntoHostLobby() {
        if (sandboxSession == null) {
            sandboxSession = new SandboxSession(null);
        }
        String text = readSandboxSave();
        if (text == null) {
            lobbyStatus = "No save snapshot at " + SANDBOX_SAVE_PATH;
            return;
        }
        try {
            float away = readSandboxSaveAgeSeconds();
            SandboxWorld loaded = SandboxWorld.load(text);
            boolean caughtUp = loaded.catchUpOutposts(away);
            loaded = loaded.prepareForHost("Pathfinder");
            sandboxSession.world = loaded;
            sandboxSession.localPlayerId = 0;
            hostCreative = loaded.creative;
            sandboxSession.creative = hostCreative;
            lobbyStatus = "Loaded " + SANDBOX_SAVE_PATH + " - " + loaded.players().size() + " crew, "
                    + loaded.ships().size() + " ships" + (caughtUp ? " (outposts caught up)" : "");
        } catch (RuntimeException ex) {
            lobbyStatus = "Load failed: " + ex.getMessage();
        }
    }

    /** Joins the typed passphrase via relay, or a LAN-selected lobby directly when the code matches. */
    private void joinSelectedLobby() {
        if (sandboxSession == null) {
            sandboxSession = new SandboxSession(null);
        }
        String typed = LobbyCode.normalize(codeEntry);
        List<LanDiscovery.LobbyInfo> lan = sandboxSession.lanLobbies;
        if (!typed.isEmpty()) {
            for (LanDiscovery.LobbyInfo info : lan) {
                if (LobbyCode.matches(info.code, typed)) {
                    beginJoinDirect(info.host + ":" + info.port, info.code);
                    return;
                }
            }
            beginJoinRelay(typed);
            return;
        }
        if (!lan.isEmpty() && lanSelection >= 0 && lanSelection < lan.size()) {
            LanDiscovery.LobbyInfo info = lan.get(lanSelection);
            beginJoinDirect(info.host + ":" + info.port, info.code);
            return;
        }
        lobbyStatus = "Type a SF-XXXX-XXXX code or select a LAN lobby";
    }

    /** Input processor for touch forwarding (Android) and pointer-driven menus. */
    private final class GameInputProcessor extends InputAdapter {
        private float pointerDownY;
        private int interiorLookPointer = -1;
        private float interiorLookX, interiorLookY;

        private void click() {
            audio.play(SoundId.UI_CLICK, 0.7f, 1f);
        }

        private void hover() {
            audio.play(SoundId.UI_HOVER, 0.55f, 1f);
        }

        @Override
        public boolean keyDown(int keycode) {
            if (keycode == Input.Keys.F1) {
                if (state == State.GUIDE) {
                    click();
                    closeGuide();
                    return true;
                }
                if ((state == State.PLAYING && sandboxActive) || state == State.ORBIT) {
                    click();
                    openGuide();
                    return true;
                }
                return false;
            }
            if (state == State.GUIDE) {
                return guideKey(keycode);
            }
            if (state == State.OUTPOST) {
                return outpostKey(keycode);
            }
            if (state == State.ORBIT && orbitSession != null && orbitSession.isCommsOpen()) {
                orbitSession.handleKey(keycode);
                return true;
            }
            if (state == State.ORBIT && (keycode == Input.Keys.K || keycode == Input.Keys.N || keycode == Input.Keys.T
                    || keycode == Input.Keys.J || keycode == Input.Keys.U)) {
                openCareer(careerHotkeyTab(keycode));
                return true;
            }
            if (state == State.ORBIT && orbitSession != null) {
                if (orbitSession.isStarMapOpen() || orbitSession.isCommsOpen()) {
                    orbitSession.handleKey(keycode);
                    return true;
                }
                if (keycode == Input.Keys.M || keycode == Input.Keys.X || keycode == Input.Keys.H) {
                    if (orbitSession.handleKey(keycode)) {
                        return true;
                    }
                }
            }
            if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                onBackOrEscape();
                return true;
            }
            if (state == State.CAREER) {
                hideSoftKeyboard();
                return careerKey(keycode);
            }
            if (state == State.ORBIT && orbitSession != null) {
                if (keycode == Input.Keys.V) {
                    toggleOrbitView();
                    return true;
                }
                if (orbitSession.handleKey(keycode)) {
                    return true;
                }
            }
            if (state == State.TITLE) {
                int count = SandboxScreens.MAIN_ITEMS.length;
                if (keycode == Input.Keys.W || keycode == Input.Keys.UP) {
                    mainSelection = (mainSelection + count - 1) % count;
                    hover();
                    return true;
                }
                if (keycode == Input.Keys.S || keycode == Input.Keys.DOWN) {
                    mainSelection = (mainSelection + 1) % count;
                    hover();
                    return true;
                }
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) {
                    click();
                    onConfirm();
                    return true;
                }
                return false;
            }
            if (state == State.HOST_LOBBY) {
                if (keycode == Input.Keys.C) {
                    hostCreative = !hostCreative;
                    if (sandboxSession != null) {
                        sandboxSession.setCreative(hostCreative);
                        if (sandboxSession.world != null) {
                            sandboxSession.world.creative = hostCreative;
                        }
                    }
                    lobbyStatus = "Mode: " + (hostCreative ? "CREATIVE (free build/spawn)" : "SURVIVAL (mine resources)");
                    hover();
                    return true;
                }
                if (keycode == Input.Keys.R) {
                    if (sandboxSession != null) {
                        sandboxSession.regenerateCode();
                    }
                    lobbyStatus = "New join code generated";
                    hover();
                    return true;
                }
                if (keycode == Input.Keys.L) {
                    loadSnapshotIntoHostLobby();
                    hover();
                    return true;
                }
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) {
                    click();
                    onConfirm();
                    return true;
                }
                return false;
            }
            if (state == State.JOIN_LOBBY) {
                List<LanDiscovery.LobbyInfo> lan = sandboxSession != null ? sandboxSession.lanLobbies : List.of();
                if (keycode == Input.Keys.W || keycode == Input.Keys.UP) {
                    if (!lan.isEmpty()) {
                        lanSelection = (lanSelection + lan.size() - 1) % lan.size();
                        hover();
                    }
                    return true;
                }
                if (keycode == Input.Keys.S || keycode == Input.Keys.DOWN) {
                    if (!lan.isEmpty()) {
                        lanSelection = (lanSelection + 1) % lan.size();
                        hover();
                    }
                    return true;
                }
                if (keycode == Input.Keys.BACKSPACE) {
                    if (!codeEntry.isEmpty()) {
                        codeEntry = codeEntry.substring(0, codeEntry.length() - 1);
                    }
                    return true;
                }
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) {
                    click();
                    onConfirm();
                    return true;
                }
                return false;
            }
            if (state == State.DIRECT_CONNECT) {
                if (keycode == Input.Keys.TAB) {
                    directFocus ^= 1;
                    return true;
                }
                if (keycode == Input.Keys.BACKSPACE) {
                    if (directFocus == 0 && !directAddress.isEmpty()) {
                        directAddress = directAddress.substring(0, directAddress.length() - 1);
                    } else if (directFocus == 1 && !directCode.isEmpty()) {
                        directCode = directCode.substring(0, directCode.length() - 1);
                    }
                    return true;
                }
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) {
                    click();
                    onConfirm();
                    return true;
                }
                return false;
            }
            if (state == State.CRAFTING) {
                hideSoftKeyboard();
                if (keycode == Input.Keys.W || keycode == Input.Keys.UP) {
                    craftingMove(-1);
                    return true;
                }
                if (keycode == Input.Keys.S || keycode == Input.Keys.DOWN) {
                    craftingMove(1);
                    return true;
                }
                if (keycode == Input.Keys.A || keycode == Input.Keys.LEFT) {
                    craftingSelectTab(craftTab - 1);
                    return true;
                }
                if (keycode == Input.Keys.D || keycode == Input.Keys.RIGHT || keycode == Input.Keys.TAB) {
                    craftingSelectTab(craftTab + 1);
                    return true;
                }
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE || keycode == Input.Keys.NUMPAD_ENTER) {
                    craftingCraft();
                    return true;
                }
                if (keycode == Input.Keys.P) {
                    craftingPlace();
                    return true;
                }
                if (keycode == Input.Keys.C) {
                    closeCrafting();
                    return true;
                }
                return false;
            }
            if (state == State.SHIPYARD) {
                hideSoftKeyboard();
                int n = ShipyardScreen.SYSTEMS.length;
                int digit = -1;
                if (keycode >= Input.Keys.NUM_1 && keycode <= Input.Keys.NUM_8) {
                    digit = keycode - Input.Keys.NUM_1;
                } else if (keycode >= Input.Keys.NUMPAD_1 && keycode <= Input.Keys.NUMPAD_8) {
                    digit = keycode - Input.Keys.NUMPAD_1;
                }
                if (digit >= 0 && digit < n) {
                    shipyardSelected = digit;
                    shipyardStatus = "";
                    hover();
                    return true;
                }
                if (keycode == Input.Keys.W || keycode == Input.Keys.UP) {
                    shipyardSelected = (shipyardSelected + n - 1) % n;
                    shipyardStatus = "";
                    hover();
                    return true;
                }
                if (keycode == Input.Keys.S || keycode == Input.Keys.DOWN) {
                    shipyardSelected = (shipyardSelected + 1) % n;
                    shipyardStatus = "";
                    hover();
                    return true;
                }
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE || keycode == Input.Keys.NUMPAD_ENTER) {
                    shipyardInstall();
                    return true;
                }
                if (keycode == Input.Keys.B) {
                    closeShipyard();
                    return true;
                }
                return false;
            }
            if (state == State.PLAYING) {
                if (sandboxActive) {
                    if (chatTyping) {
                        if (keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER) {
                            sendChatBuffer();
                        } else if (keycode == Input.Keys.BACKSPACE) {
                            if (!chatBuffer.isEmpty()) {
                                chatBuffer = chatBuffer.substring(0, chatBuffer.length() - 1);
                            }
                        }
                        return true;
                    }
                    if (keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER) {
                        setChatTyping(true);
                        return true;
                    }
                    if (keycode == Input.Keys.B) {
                        click();
                        hideSoftKeyboard();
                        openShipyard();
                        return true;
                    }
                    if (keycode == Input.Keys.C) {
                        click();
                        hideSoftKeyboard();
                        openCrafting();
                        return true;
                    }
                    if (keycode == Input.Keys.G) {
                        cycleTool();
                        return true;
                    }
                    if (keycode == Input.Keys.R && toolMode == 1) {
                        cycleToolProp();
                        return true;
                    }
                    if (keycode == Input.Keys.V) {
                        collectBaseAction();
                        return true;
                    }
                    if (keycode == Input.Keys.O) {
                        click();
                        hideSoftKeyboard();
                        openOutpost();
                        return true;
                    }
                    if (keycode == Input.Keys.K || keycode == Input.Keys.N || keycode == Input.Keys.T
                            || keycode == Input.Keys.J || keycode == Input.Keys.U) {
                        click();
                        openCareer(careerHotkeyTab(keycode));
                        return true;
                    }
                    return false;
                }
                if (keycode == Input.Keys.TAB) {
                    setState(State.INVENTORY);
                    return true;
                }
                return false;
            }
            if (state == State.PAUSED) {
                if (keycode == Input.Keys.W || keycode == Input.Keys.UP) {
                    pauseSelection = (pauseSelection + Screens.PAUSE_ITEMS.length - 1) % Screens.PAUSE_ITEMS.length;
                    hover();
                    return true;
                }
                if (keycode == Input.Keys.S || keycode == Input.Keys.DOWN) {
                    pauseSelection = (pauseSelection + 1) % Screens.PAUSE_ITEMS.length;
                    hover();
                    return true;
                }
                if ((pauseSelection == Screens.PAUSE_GRAPHICS || pauseSelection == Screens.PAUSE_LOOK)
                        && (keycode == Input.Keys.LEFT || keycode == Input.Keys.A || keycode == Input.Keys.RIGHT || keycode == Input.Keys.D)) {
                    boolean back = keycode == Input.Keys.LEFT || keycode == Input.Keys.A;
                    if (pauseSelection == Screens.PAUSE_GRAPHICS) {
                        cycleGraphics(back ? -1 : 1);
                    } else {
                        cycleLookSensitivity(back ? -1 : 1);
                    }
                    return true;
                }
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) {
                    click();
                    onConfirm();
                    return true;
                }
            }
            if (state == State.INVENTORY && (keycode == Input.Keys.TAB || keycode == Input.Keys.ESCAPE)) {
                setState(State.PLAYING);
                return true;
            }
            if ((state == State.DEAD || state == State.VICTORY) && (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE)) {
                onConfirm();
                return true;
            }
            return false;
        }

        @Override
        public boolean keyTyped(char c) {
            if (state == State.PLAYING && sandboxActive && chatTyping) {
                if (c >= 32 && c < 127 && chatBuffer.length() < 140) {
                    chatBuffer += c;
                }
                return true;
            }
            if (state == State.JOIN_LOBBY) {
                if ((Character.isLetterOrDigit(c) || c == '-') && codeEntry.length() < 12) {
                    codeEntry += Character.toUpperCase(c);
                    return true;
                }
                return false;
            }
            if (state == State.DIRECT_CONNECT) {
                if (directFocus == 0) {
                    if ((Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == ':') && directAddress.length() < 40) {
                        directAddress += c;
                        return true;
                    }
                } else if ((Character.isLetterOrDigit(c) || c == '-') && directCode.length() < 12) {
                    directCode += Character.toUpperCase(c);
                    return true;
                }
                return false;
            }
            return false;
        }

        @Override
        public boolean touchDown(int screenX, int screenY, int pointer, int button) {
            // Never mark a touch as mouse activity here: doing so made mouseActiveWithin(0.6) true
            // on every touch and silently disabled the on-foot Android touch overlay.
            pointerX = screenX;
            pointerY = screenY;
            float w = Gdx.graphics.getBackBufferWidth();
            float h = Gdx.graphics.getBackBufferHeight();
            float s = h / 720f;
            if (state == State.ORBIT) {
                if (orbitSession != null && orbitSession.handleUiClick(screenX, screenY, w, h, s)) {
                    touchChosen = true;
                    return true;
                }
                if (orbitSession != null && orbitSession.isDockPanelOpen()) {
                    return true;
                }
                if (isAndroid() || pointer > 0) {
                    if (OrbitHud.viewButtonAt(screenX, screenY, w, h, s)) {
                        toggleOrbitView();
                        touchChosen = true;
                        return true;
                    }
                    orbitTouch.layout(w, h, s);
                    if (orbitTouch.touchDown(pointer, screenX, screenY)) {
                        touchChosen = true;
                        return true;
                    }
                    // Interior walking on touch: dragging anywhere else turns the camera.
                    if (orbitSession != null && orbitSession.isInteriorMode()) {
                        interiorLookPointer = pointer;
                        interiorLookX = screenX;
                        interiorLookY = screenY;
                        return true;
                    }
                    return true;
                }
                return true;
            }
            // On-foot touch: the very first finger may be ignored briefly while a hardware mouse is
            // active, but once touch is chosen every pointer (stick + look + action buttons) must be
            // forwarded so multi-touch works.
            boolean onFootTouch = isAndroid() && !(Gdx.input.isButtonPressed(Input.Buttons.LEFT) && desktopCursorCaptured)
                    && (touchChosen || pointer > 0 || (!MouseDeltaProviders.mouseActiveWithin(0.6) && !hardwareMouseRecentlyUsed()));
            if (onFootTouch) {
                touchChosen = true;
                if (state == State.PLAYING) {
                    if (sandboxActive && sandboxSession != null) {
                        if (com.codyedwin.aurora.ui.SandboxHud.inRect(screenX, screenY, com.codyedwin.aurora.ui.SandboxHud.craftTouchRect(w, h, s))) {
                            click();
                            hideSoftKeyboard();
                            openCrafting();
                            return true;
                        }
                        if (com.codyedwin.aurora.ui.SandboxHud.inRect(screenX, screenY, com.codyedwin.aurora.ui.SandboxHud.shipTouchRect(w, h, s))) {
                            click();
                            hideSoftKeyboard();
                            openShipyard();
                            return true;
                        }
                        if (com.codyedwin.aurora.ui.SandboxHud.inRect(screenX, screenY, com.codyedwin.aurora.ui.SandboxHud.collectTouchRect(w, h, s))) {
                            click();
                            collectBaseAction();
                            return true;
                        }
                        if (com.codyedwin.aurora.ui.SandboxHud.inRect(screenX, screenY, com.codyedwin.aurora.ui.SandboxHud.careerTouchRect(w, h, s))) {
                            click();
                            hideSoftKeyboard();
                            openCareer(CareerScreen.TAB_CONTRACTS);
                            return true;
                        }
                        if (com.codyedwin.aurora.ui.SandboxHud.inRect(screenX, screenY, com.codyedwin.aurora.ui.SandboxHud.guideTouchRect(w, h, s))) {
                            click();
                            hideSoftKeyboard();
                            openGuide();
                            return true;
                        }
                        if (com.codyedwin.aurora.ui.SandboxHud.inRect(screenX, screenY, com.codyedwin.aurora.ui.SandboxHud.outpostTouchRect(w, h, s))) {
                            click();
                            hideSoftKeyboard();
                            openOutpost();
                            return true;
                        }
                    }
                    session.touch.touchDown(pointer, screenX, screenY);
                    return true;
                }
            }
            switch (state) {
                case TITLE -> {
                    int hit = SandboxScreens.mainItemAt(screenX, screenY, w, h, s);
                    if (hit >= 0) {
                        mainSelection = hit;
                        click();
                        onConfirm();
                        return true;
                    }
                    return false;
                }
                case HOST_LOBBY -> {
                    click();
                    onConfirm();
                    return true;
                }
                case JOIN_LOBBY -> {
                    click();
                    onConfirm();
                    return true;
                }
                case DIRECT_CONNECT -> {
                    click();
                    onConfirm();
                    return true;
                }
                case CRAFTING -> {
                    craftingClick();
                    return true;
                }
                case SHIPYARD -> {
                    shipyardClick();
                    return true;
                }
                case CAREER -> {
                    careerClick(screenX, screenY, w, h, s);
                    return true;
                }
                case GUIDE -> {
                    guideClick(screenX, screenY, w, h, s);
                    return true;
                }
                case OUTPOST -> {
                    outpostClick(screenX, screenY, w, h, s);
                    return true;
                }
                case PAUSED -> {
                    int hit = Screens.menuItemAt(screenX, screenY, w, h, s, Screens.PAUSE_ITEMS.length);
                    if (hit >= 0) {
                        pauseSelection = hit;
                        click();
                        onConfirm();
                        return true;
                    }
                    return false;
                }
                case PLAYING -> {
                    pointerDownY = screenY;
                    if (!isAndroid() && !desktopCursorCaptured) {
                        applyCursorCapture(true);
                    }
                    return false;
                }
                case ORBIT -> {
                    return true;
                }
                case DEAD, VICTORY -> {
                    click();
                    onConfirm();
                    return true;
                }
                default -> {
                    return false;
                }
            }
        }

        private boolean hardwareMouseRecentlyUsed() {
            return MouseDeltaProviders.mouseActiveWithin(0.25) || (hardwareInput != null && inputState.usingMouse && !inputState.usingTouch);
        }

        @Override
        public boolean touchDragged(int screenX, int screenY, int pointer) {
            pointerX = screenX;
            pointerY = screenY;
            if (state == State.SHIPYARD || state == State.CRAFTING || state == State.CAREER || state == State.GUIDE
                    || state == State.OUTPOST) {
                return true;
            }
            if (state == State.ORBIT) {
                if (orbitTouch.isTouched(pointer)) {
                    orbitTouch.touchDragged(pointer, screenX, screenY);
                } else if (pointer == interiorLookPointer && orbitSession != null) {
                    orbitSession.addTouchLook(screenX - interiorLookX, screenY - interiorLookY);
                    interiorLookX = screenX;
                    interiorLookY = screenY;
                }
                return true;
            }
            if (isAndroid() && touchChosen && state == State.PLAYING) {
                session.touch.touchDragged(pointer, screenX, screenY);
                return true;
            }
            if (state == State.PAUSED) {
                float s = Gdx.graphics.getBackBufferHeight() / 720f;
                int hit = Screens.menuItemAt(screenX, screenY, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight(), s, Screens.PAUSE_ITEMS.length);
                if (hit >= 0 && hit != pauseSelection) {
                    pauseSelection = hit;
                }
            }
            return false;
        }

        @Override
        public boolean touchUp(int screenX, int screenY, int pointer, int button) {
            if (state == State.ORBIT) {
                if (orbitTouch.isTouched(pointer) || isAndroid()) {
                    orbitTouch.touchUp(pointer);
                }
                if (pointer == interiorLookPointer) {
                    interiorLookPointer = -1;
                }
                return true;
            }
            if (isAndroid() && (touchChosen || state == State.PLAYING)) {
                session.touch.touchUp(pointer);
                return state == State.PLAYING;
            }
            return false;
        }

        @Override
        public boolean mouseMoved(int screenX, int screenY) {
            pointerX = screenX;
            pointerY = screenY;
            MouseDeltaProviders.markMouseActivity();
            float w = Gdx.graphics.getBackBufferWidth();
            float h = Gdx.graphics.getBackBufferHeight();
            float s = h / 720f;
            if (state == State.TITLE) {
                int hit = SandboxScreens.mainItemAt(screenX, screenY, w, h, s);
                if (hit >= 0 && hit != mainSelection) {
                    mainSelection = hit;
                    hover();
                }
            } else if (state == State.PAUSED) {
                int hit = Screens.menuItemAt(screenX, screenY, w, h, s, Screens.PAUSE_ITEMS.length);
                if (hit >= 0 && hit != pauseSelection) {
                    pauseSelection = hit;
                    audio.play(SoundId.UI_HOVER, 0.5f, 1f);
                }
            }
            return false;
        }

        @Override
        public boolean scrolled(float amountX, float amountY) {
            if (state == State.PAUSED) {
                pauseSelection = (pauseSelection + (amountY > 0 ? 1 : Screens.PAUSE_ITEMS.length - 1)) % Screens.PAUSE_ITEMS.length;
                return true;
            }
            if (state == State.CRAFTING) {
                craftingMove(amountY > 0 ? 1 : -1);
                return true;
            }
            if (state == State.SHIPYARD) {
                int n = ShipyardScreen.SYSTEMS.length;
                shipyardSelected = (shipyardSelected + (amountY > 0 ? 1 : n - 1)) % n;
                shipyardStatus = "";
                return true;
            }
            if (state == State.JOIN_LOBBY && sandboxSession != null && !sandboxSession.lanLobbies.isEmpty()) {
                int n = sandboxSession.lanLobbies.size();
                lanSelection = (lanSelection + (amountY > 0 ? 1 : n - 1)) % n;
                return true;
            }
            return false;
        }
    }

    private void hover() {
        audio.play(SoundId.UI_HOVER, 0.55f, 1f);
    }

    private void click() {
        audio.play(SoundId.UI_CLICK, 0.7f, 1f);
    }

    // ------------------------------------------------------------------ frame loop

    @Override
    public void render() {
        int w = Gdx.graphics.getBackBufferWidth();
        int h = Gdx.graphics.getBackBufferHeight();
        // Raw frame time feeds the dynamic-resolution governor; simulation uses the clamped dt.
        float rawDt = Gdx.graphics.getDeltaTime();
        float dt = Math.min(rawDt, 0.05f);
        if (dt <= 0f) {
            dt = 1f / 60f;
        }
        stateTime += dt;
        statusMessageAge += dt;
        sandboxStatusAge += dt;
        if (!vistaMode && !scriptMode) {
            if (sandboxSession != null) {
                sandboxSession.drainEvents();
            }
            pollJoinState();
            if (sandboxSession != null) {
                sandboxSession.updateChat(dt);
            }
        }
        Gdx.gl.glViewport(0, 0, w, h);
        Gdx.gl.glClearColor(0.01f, 0.015f, 0.03f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        scene.beginFrame();

        if (vistaMode) {
            renderVistaFrame(dt);
        } else if (scriptMode) {
            renderScriptFrame(dt, w, h);
        } else {
            renderInteractiveFrame(dt, rawDt, w, h);
            recordPerfTelemetry(rawDt);
        }
        frames++;
        if (!shotPath.isEmpty() && frames >= shotFrames) {
            Screenshot.writePng(Path.of(shotPath), w, h, 1);
            double seconds = (System.nanoTime() - startNanos) / 1e9;
            Gdx.app.log("Aurora", String.format(Locale.ROOT, "SHOT %s frames=%d build+render=%.2fs avg=%.3fs",
                    shotPath, frames, seconds, seconds / frames));
            Gdx.app.log("Aurora", "STATS " + renderer.stats().summary() + " internalRes=" + renderer.width() + "x" + renderer.height());
            Gdx.app.exit();
        }
    }

    private void renderVistaFrame(float dt) {
        scene.beginFrame();
        vistaWorld.populate(content, scene, dt);
        renderer.render(scene, dt);
    }

    /** Draws the live title vista backdrop used behind the main menu and lobby screens. */
    private void renderTitleBackdrop(float dt) {
        Vistas.apply("title", scene, session.world);
        session.world.populate(content, scene, dt);
        renderer.render(scene, dt);
    }

    /** Scripted harness frame: sim is frozen (tiny dt keeps FX/hit markers alive), frames stay deterministic. */
    private void renderScriptFrame(float dt, int w, int h) {
        float tiny = 1f / 600f;
        float s = h / 720f;
        if (state == State.TITLE) {
            renderTitleBackdrop(tiny);
            session.beginUi(w, h);
            refreshContinueSave();
            SandboxScreens.drawMainMenu(session.ui(), session.boldFont(), session.font(), w, h, s, mainSelection, stateTime + tiny, "", continueSaveAvailable);
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.HOST_LOBBY) {
            renderTitleBackdrop(tiny);
            session.beginUi(w, h);
            renderHostLobbyScreen(w, h, s);
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.JOIN_LOBBY) {
            renderTitleBackdrop(tiny);
            session.beginUi(w, h);
            renderJoinLobbyScreen(w, h, s, false);
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.DIRECT_CONNECT) {
            renderTitleBackdrop(tiny);
            session.beginUi(w, h);
            SandboxScreens.drawDirectConnect(session.ui(), session.boldFont(), session.font(), w, h, s, directAddress, directCode, directFocus, lobbyStatus, false, stateTime + tiny);
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.ORBIT) {
            if (orbitSession == null) {
                return;
            }
            orbitSession.bindCamera(scene.camera);
            scene.beginFrame();
            orbitSession.populateScene(scene, tiny);
            renderer.render(scene, tiny);
            orbitSession.beginUi(w, h);
            orbitSession.drawHud(w, h, stateTime);
            orbitSession.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.CRAFTING) {
            session.update(tiny, idleInput);
            lastScriptedInputReset();
            session.bindProjection(scene);
            configureShipyardBay(w, h, s);
            session.populateScene(scene, tiny);
            if (sandboxSession != null && sandboxSession.world != null) {
                session.populateSandbox(scene, sandboxSession.world, sandboxSession.localPlayerId);
            }
            renderer.render(scene, tiny);
            session.beginUi(w, h);
            if (sandboxSession != null && sandboxSession.world != null) {
                CraftingScreen.draw(session.ui(), session.boldFont(), session.font(), w, h, s, sandboxSession.world,
                        sandboxSession.localPlayerId, craftTab, craftSelected, craftStatus, pointerX, pointerY, true);
            }
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.SHIPYARD) {
            session.update(tiny, idleInput);
            lastScriptedInputReset();
            session.bindProjection(scene);
            configureShipyardBay(w, h, s);
            session.populateScene(scene, tiny);
            if (sandboxSession != null && sandboxSession.world != null) {
                session.populateSandbox(scene, sandboxSession.world, sandboxSession.localPlayerId);
            }
            renderer.render(scene, tiny);
            session.beginUi(w, h);
            if (sandboxSession != null && sandboxSession.world != null) {
                ShipyardScreen.draw(session.ui(), session.boldFont(), session.font(), w, h, s, sandboxSession.world,
                        sandboxSession.localPlayerId, shipyardSelected, shipyardStatus, pointerX, pointerY, true);
            }
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.CAREER) {
            if (sandboxActive) {
                syncSurfacePlanet(false);
            }
            session.update(tiny, idleInput);
            lastScriptedInputReset();
            session.bindProjection(scene);
            configureShipyardBay(w, h, s);
            session.populateScene(scene, tiny);
            if (sandboxSession != null && sandboxSession.world != null) {
                session.populateSandbox(scene, sandboxSession.world, sandboxSession.localPlayerId);
            }
            renderer.render(scene, tiny);
            session.beginUi(w, h);
            if (sandboxSession != null && sandboxSession.world != null) {
                CareerScreen.draw(session.ui(), session.boldFont(), session.font(), w, h, s, sandboxSession.world,
                        sandboxSession.localPlayerId, careerTab, careerSelected, careerStatus, pointerX, pointerY, false);
                if (scanToastTimer > 0f && !scanToast.isEmpty()) {
                    CareerScreen.drawScanBanner(session.ui(), session.boldFont(), session.font(), w, h, s, scanToast, scanToastCaught);
                }
            }
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.GUIDE) {
            if (sandboxActive) {
                syncSurfacePlanet(false);
            }
            session.update(tiny, idleInput);
            lastScriptedInputReset();
            session.bindProjection(scene);
            configureShipyardBay(w, h, s);
            session.populateScene(scene, tiny);
            if (sandboxSession != null && sandboxSession.world != null) {
                session.populateSandbox(scene, sandboxSession.world, sandboxSession.localPlayerId);
            }
            renderer.render(scene, tiny);
            session.beginUi(w, h);
            if (sandboxSession != null && sandboxSession.world != null) {
                FieldGuideScreen.draw(session.ui(), session.boldFont(), session.font(), sandboxSession.world,
                        sandboxSession.localPlayerId, guideSelected, w, h, s, pointerX, pointerY, false);
            }
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.OUTPOST) {
            if (sandboxActive) {
                syncSurfacePlanet(false);
            }
            session.update(tiny, idleInput);
            lastScriptedInputReset();
            session.bindProjection(scene);
            configureShipyardBay(w, h, s);
            session.populateScene(scene, tiny);
            if (sandboxSession != null && sandboxSession.world != null) {
                session.populateSandbox(scene, sandboxSession.world, sandboxSession.localPlayerId);
            }
            renderer.render(scene, tiny);
            session.beginUi(w, h);
            if (sandboxSession != null && sandboxSession.world != null) {
                syncOutpost();
                OutpostScreen.draw(session.ui(), session.boldFont(), session.font(), outpostState, w, h, s);
            }
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.PLAYING && sandboxActive) {
            if (sandboxActive) {
                syncSurfacePlanet(false);
            }
            session.update(tiny, idleInput);
            lastScriptedInputReset();
            session.bindProjection(scene);
            session.populateScene(scene, tiny);
            if (sandboxSession != null && sandboxSession.world != null) {
                session.populateSandbox(scene, sandboxSession.world, sandboxSession.localPlayerId);
            }
            renderer.render(scene, tiny);
            session.beginUi(w, h);
            drawSandboxHud(w, h, s);
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.PLAYING || state == State.PAUSED || state == State.INVENTORY) {
            session.update(tiny, idleInput);
            lastScriptedInputReset();
        }
        session.bindProjection(scene);
        session.populateScene(scene, tiny);
        renderer.render(scene, tiny);
        session.beginUi(w, h);
        if (state == State.PLAYING) {
            session.drawHud(false);
        } else if (state == State.PAUSED) {
            session.drawHud(false);
            Screens.drawPause(session.ui(), session.boldFont(), session.font(), w, h, s, pauseSelection, graphicsLabel(), lookSensitivity);
        } else if (state == State.INVENTORY) {
            Screens.drawInventory(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
        } else if (state == State.DEAD) {
            Screens.drawDeath(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
        } else if (state == State.VICTORY) {
            Screens.drawVictory(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
        }
        session.endUi();
        stateTime += tiny;
    }

    private void lastScriptedInputReset() {
        // Keeps idleInput edges clear between frames.
        idleInput.endFrame();
    }

    private void renderInteractiveFrame(float dt, float rawDt, int w, int h) {
        float s = h / 720f;
        updateScanToast(dt);
        updateGuideToast(dt);
        if (orbitSession != null && orbitSession.careerOpenRequested) {
            orbitSession.careerOpenRequested = false;
            openCareer(CareerScreen.TAB_CONTRACTS);
        }
        if (orbitSession != null && orbitSession.guideOpenRequested) {
            orbitSession.guideOpenRequested = false;
            if (state == State.ORBIT) {
                openGuide();
            }
        }
        switch (state) {
            case TITLE -> {
                renderTitleBackdrop(dt);
                session.beginUi(w, h);
                continueSaveTimer -= dt;
                if (continueSaveTimer <= 0f) {
                    continueSaveTimer = 0.5f;
                    refreshContinueSave();
                }
                SandboxScreens.drawMainMenu(session.ui(), session.boldFont(), session.font(), w, h, s, mainSelection, stateTime, "", continueSaveAvailable);
                session.endUi();
            }
            case HOST_LOBBY -> {
                renderTitleBackdrop(dt);
                session.beginUi(w, h);
                renderHostLobbyScreen(w, h, s);
                session.endUi();
            }
            case JOIN_LOBBY -> {
                if (sandboxSession != null) {
                    sandboxSession.drainEvents();
                    sandboxSession.refreshLan(false);
                }
                renderTitleBackdrop(dt);
                session.beginUi(w, h);
                renderJoinLobbyScreen(w, h, s, false);
                session.endUi();
            }
            case DIRECT_CONNECT -> {
                renderTitleBackdrop(dt);
                session.beginUi(w, h);
                SandboxScreens.drawDirectConnect(session.ui(), session.boldFont(), session.font(), w, h, s, directAddress, directCode,
                        directFocus, lobbyStatus, false, stateTime);
                session.endUi();
            }
            case JOINING -> {
                renderTitleBackdrop(dt);
                session.beginUi(w, h);
                if (joinReturnState == State.DIRECT_CONNECT) {
                    SandboxScreens.drawDirectConnect(session.ui(), session.boldFont(), session.font(), w, h, s, directAddress, directCode,
                            directFocus, lobbyStatus, true, stateTime);
                } else {
                    renderJoinLobbyScreen(w, h, s, true);
                }
                session.endUi();
            }
            case PLAYING -> {
                pollInputAndStep(dt);
                updatePerformanceGovernor(rawDt);
                if (state == State.ORBIT) {
                    renderInteractiveFrame(dt, rawDt, w, h);
                    return;
                }
                if (!sandboxActive) {
                    if (session.sim.mode == SurfaceSimulation.Mode.DEAD) {
                        setState(State.DEAD);
                        renderGameplay(dt, w, h, true);
                        drawUiOverlay(w, h, s);
                        return;
                    }
                    if (session.sim.mode == SurfaceSimulation.Mode.VICTORY) {
                        setState(State.VICTORY);
                        renderGameplay(dt, w, h, true);
                        drawUiOverlay(w, h, s);
                        return;
                    }
                }
                renderGameplay(dt, w, h, true);
                drawUiOverlay(w, h, s);
            }
            case CRAFTING -> {
                if (sandboxActive && sandboxSession != null) {
                    sandboxSession.tick(dt, null, session.world);
                }
                renderGameplay(0f, w, h, true);
                session.beginUi(w, h);
                if (sandboxSession != null && sandboxSession.world != null) {
                    CraftingScreen.draw(session.ui(), session.boldFont(), session.font(), w, h, s, sandboxSession.world,
                            sandboxSession.localPlayerId, craftTab, craftSelected, craftStatus, pointerX, pointerY, true);
                }
                session.endUi();
            }
            case SHIPYARD -> {
                if (sandboxActive && sandboxSession != null) {
                    sandboxSession.tick(dt, null, session.world);
                }
                renderGameplay(0f, w, h, true);
                session.beginUi(w, h);
                if (sandboxSession != null && sandboxSession.world != null) {
                    ShipyardScreen.draw(session.ui(), session.boldFont(), session.font(), w, h, s, sandboxSession.world,
                            sandboxSession.localPlayerId, shipyardSelected, shipyardStatus, pointerX, pointerY, true);
                }
                session.endUi();
            }
            case ORBIT -> {
                if (orbitSession == null) {
                    state = State.TITLE;
                    return;
                }
                compositeState.endFrame();
                orbitTouch.layout(w, h, s);
                orbitTouch.setWalkMode(orbitSession.isInteriorMode());
                if (orbitSession.isDockPanelOpen()) {
                    orbitTouch.cancelAll();
                }
                // Hardware keyboard/mouse stay primary; the orbit touch overlay adds its steering
                // look deltas and button holds on top so both schemes can be used interchangeably.
                hardwareInput.poll(compositeState, dt);
                orbitTouch.poll(compositeState, dt);
                inputState.usingMouse = compositeState.usingMouse;
                inputState.usingTouch = compositeState.usingTouch;
                orbitSession.update(dt, compositeState);
                if (sandboxActive && sandboxSession != null) {
                    sandboxSession.tick(dt, null, session.world);
                    int activeShip = sandboxSession.localActiveShipId();
                    if (activeShip != 0 && activeShip != orbitShipId) {
                        relaunchOrbitForActiveShip();
                        orbitSession.update(0f, idleInput);
                    }
                }
                updatePerformanceGovernor(rawDt);
                if (orbitSession.sim.dockRequested) {
                    leaveOrbit("Docked");
                } else if (!orbitSession.sim.alive) {
                    leaveOrbit("Aurora-7 disabled - emergency return to Helios Outpost");
                }
                if (state != State.ORBIT) {
                    renderGameplay(0f, w, h, true);
                    drawUiOverlay(w, h, s);
                    return;
                }
                orbitSession.bindCamera(scene.camera);
                scene.beginFrame();
                orbitSession.populateScene(scene, dt);
                renderer.render(scene, dt);
                orbitSession.beginUi(w, h);
                orbitSession.drawHud(w, h, stateTime);
                if (scanToastTimer > 0f && !scanToast.isEmpty()) {
                    CareerScreen.drawScanBanner(session.ui(), session.boldFont(), session.font(), w, h, s, scanToast, scanToastCaught);
                }
                drawGuideToast(session.ui(), session.boldFont(), w, h, s);
                orbitSession.endUi();
            }
            case GUIDE -> {
                if (sandboxSession == null || sandboxSession.world == null) {
                    state = State.PLAYING;
                    return;
                }
                if (sandboxActive) {
                    sandboxSession.tick(dt, null, session.world);
                }
                if (guideReturnState == State.ORBIT && orbitSession != null) {
                    orbitSession.bindCamera(scene.camera);
                    scene.beginFrame();
                    orbitSession.populateScene(scene, 0f);
                    renderer.render(scene, 0f);
                    orbitSession.beginUi(w, h);
                    orbitSession.drawHud(w, h, stateTime);
                    orbitSession.endUi();
                } else {
                    renderGameplay(0f, w, h, true);
                }
                session.beginUi(w, h);
                FieldGuideScreen.draw(session.ui(), session.boldFont(), session.font(), sandboxSession.world,
                        sandboxSession.localPlayerId, guideSelected, w, h, s, pointerX, pointerY, true);
                session.endUi();
            }
            case OUTPOST -> {
                if (sandboxSession == null || sandboxSession.world == null) {
                    state = State.PLAYING;
                    return;
                }
                if (sandboxActive) {
                    sandboxSession.tick(dt, null, session.world);
                }
                renderGameplay(0f, w, h, true);
                syncOutpost();
                session.beginUi(w, h);
                OutpostScreen.draw(session.ui(), session.boldFont(), session.font(), outpostState, w, h, s);
                session.endUi();
            }
            case CAREER -> {
                if (sandboxSession == null || sandboxSession.world == null) {
                    state = State.PLAYING;
                    return;
                }
                if (sandboxActive) {
                    sandboxSession.tick(dt, null, session.world);
                }
                if (careerReturnState == State.ORBIT && orbitSession != null) {
                    orbitSession.bindCamera(scene.camera);
                    scene.beginFrame();
                    orbitSession.populateScene(scene, 0f);
                    renderer.render(scene, 0f);
                    orbitSession.beginUi(w, h);
                    orbitSession.drawHud(w, h, stateTime);
                    orbitSession.endUi();
                } else {
                    renderGameplay(0f, w, h, true);
                }
                session.beginUi(w, h);
                CareerScreen.draw(session.ui(), session.boldFont(), session.font(), w, h, s, sandboxSession.world,
                        sandboxSession.localPlayerId, careerTab, careerSelected, careerStatus, pointerX, pointerY, true);
                if (scanToastTimer > 0f && !scanToast.isEmpty()) {
                    CareerScreen.drawScanBanner(session.ui(), session.boldFont(), session.font(), w, h, s, scanToast, scanToastCaught);
                }
                session.endUi();
            }
            case PAUSED, INVENTORY -> {
                // Frozen world frame under the menu overlay.
                renderGameplay(0f, w, h, true);
                drawUiOverlay(w, h, s);
            }
            case DEAD, VICTORY -> {
                renderGameplay(dt, w, h, true);
                drawUiOverlay(w, h, s);
            }
            default -> {
            }
        }
    }

    private void renderHostLobbyScreen(float w, float h, float s) {
        if (sandboxSession == null) {
            return;
        }
        SandboxWorld world = sandboxSession.world;
        String status = !lobbyStatus.isEmpty() ? lobbyStatus : sandboxSession.status;
        SandboxScreens.drawHostLobby(session.ui(), session.boldFont(), session.font(), w, h, s, sandboxSession.lobbyCode,
                sandboxSession.relayAddress == null ? "" : sandboxSession.relayAddress, sandboxSession.relayOnline,
                sandboxSession.directPort, world != null ? world.worldName : "Vesper Yard", hostCreative,
                sandboxSession.rosterLabels(), status);
    }

    private void renderJoinLobbyScreen(float w, float h, float s, boolean connecting) {
        List<String> labels = sandboxSession != null ? sandboxSession.lanLabels() : List.of();
        SandboxScreens.drawJoinLobby(session.ui(), session.boldFont(), session.font(), w, h, s, codeEntry, "",
                labels, lanSelection, connecting, lobbyStatus, stateTime);
    }

    /**
     * Feeds raw frame time to the governor and applies the effective render scale. Only runs during
     * interactive gameplay (never in script/vista harnesses), so headless renders stay deterministic.
     */
    private void updatePerformanceGovernor(float rawDt) {
        if (governor == null || rawDt <= 0f) {
            return;
        }
        float base = renderer.quality().renderScale;
        float effective = governor.update(rawDt, base);
        if (Math.abs(renderer.renderScale() - effective) > 0.002f) {
            renderer.setRenderScale(effective);
        }
    }

    /**
     * Accumulates raw frame times during interactive play and logs a compact performance summary
     * (fps, avg/p95/max frame ms, effective render scale, internal resolution, preset, state) every
     * {@link #PERF_LOG_INTERVAL} seconds under the {@code AuroraPerf} logcat tag. Harness modes never
     * call this, so scripted renders stay deterministic and quiet.
     */
    private void recordPerfTelemetry(float rawDt) {
        if (!(rawDt > 0f) || Float.isInfinite(rawDt)) {
            return;
        }
        frameStats.record(rawDt);
        perfLogTimer += rawDt;
        if (perfLogTimer < PERF_LOG_INTERVAL || frameStats.count() == 0) {
            return;
        }
        perfLogTimer = 0f;
        int n = frameStats.count();
        float updMs = perfUpdateNs * 1e-6f / n;
        float popMs = perfPopulateNs * 1e-6f / n;
        float renMs = perfRenderNs * 1e-6f / n;
        SurfaceScene w = session != null ? session.world : null;
        Gdx.app.log("AuroraPerf", String.format(Locale.ROOT,
                "fps=%.1f avgMs=%.2f p95Ms=%.2f maxMs=%.2f frames=%d scale=%.3f res=%dx%d preset=%s state=%s"
                        + " updMs=%.1f popMs=%.1f renMs=%.1f streamMs=%.1f grassMs=%.1f tris=%d shadowDraws=%d lights=%d env=%.1f sh=%.1f gb=%.1f light=%.1f tr=%.1f post=%.1f pos=%.1f,%.1f,%.1f yaw=%.1f",
                frameStats.fps(), frameStats.averageSeconds() * 1000f, frameStats.p95Seconds() * 1000f,
                frameStats.maxSeconds() * 1000f, n, renderer.renderScale(),
                renderer.width(), renderer.height(), renderer.quality().preset.label(), state,
                updMs, popMs, renMs,
                w != null ? w.lastStreamerNanos * 1e-6f : 0f, w != null ? w.lastGrassNanos * 1e-6f : 0f,
                renderer.stats().triangles(), renderer.stats().shadowDrawCalls(), renderer.stats().lightCount(),
                renderer.stats().passMillis().getOrDefault("env", 0f), renderer.stats().passMillis().getOrDefault("shadow", 0f),
                renderer.stats().passMillis().getOrDefault("gbuffer", 0f), renderer.stats().passMillis().getOrDefault("lighting", 0f),
                renderer.stats().passMillis().getOrDefault("transparent", 0f), renderer.stats().passMillis().getOrDefault("post", 0f),
                session != null ? session.sim.player.position.x : 0f, session != null ? session.sim.player.position.y : 0f,
                session != null ? session.sim.player.position.z : 0f, session != null ? session.sim.player.yawDeg : 0f));
        if (session != null) {
            Gdx.app.log("AuroraPerf", String.format(Locale.ROOT,
                    "sim=%.1f events=%.1f hud=%.1f fx=%.1f | simPlayer=%.1f simPrompt=%.1f simEnemy=%.1f simOther=%.1f | draws=%d inst=%d shadowDrawCalls=%d",
                    session.perfSimNs * 1e-6f, session.perfEventsNs * 1e-6f, session.perfHudNs * 1e-6f, session.perfFxNs * 1e-6f,
                    session.sim.perfPlayerNs * 1e-6f, session.sim.perfPromptNs * 1e-6f, session.sim.perfEnemyNs * 1e-6f,
                    session.sim.perfOtherNs * 1e-6f, renderer.stats().drawCalls(), renderer.stats().instances(),
                    renderer.stats().shadowDrawCalls()));
        }
        perfUpdateNs = 0L;
        perfPopulateNs = 0L;
        perfRenderNs = 0L;
        frameStats.reset();
    }

    private final InputState compositeState = new InputState();

    /** Polls hardware KBM + touch through the composite source and advances the simulation one step. */
    // ------------------------------------------------------------------ v0.9 Paths & Paychecks overlay

    private CareerState localCareer() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return null;
        }
        SandboxWorld.Player p = sandboxSession.world.players().get(sandboxSession.localPlayerId);
        return p != null ? p.career : null;
    }

    private static int careerHotkeyTab(int keycode) {
        if (keycode == Input.Keys.N) {
            return CareerScreen.TAB_CREW;
        }
        if (keycode == Input.Keys.T) {
            return CareerScreen.TAB_MARKET;
        }
        if (keycode == Input.Keys.J) {
            return CareerScreen.TAB_CAREER;
        }
        if (keycode == Input.Keys.U) {
            return CareerScreen.TAB_BACKGROUND;
        }
        return CareerScreen.TAB_CONTRACTS;
    }

    private void openCareer(int tab) {
        if (!sandboxActive || sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        if (state != State.CAREER) {
            careerReturnState = state;
        }
        state = State.CAREER;
        careerTab = Math.max(0, Math.min(CareerScreen.TAB_COUNT - 1, tab));
        careerSelected = 0;
        careerStatus = "";
        chatTyping = false;
        hideSoftKeyboard();
        applyCursorCapture(false);
        session.touch.cancelAll();
    }

    private void closeCareer() {
        if (state != State.CAREER) {
            return;
        }
        state = careerReturnState == State.CAREER ? State.PLAYING : careerReturnState;
        stateTime = 0f;
        careerStatus = "";
        applyCursorCapture(state == State.PLAYING || state == State.ORBIT);
    }

    // ------------------------------------------------------------------ v1.1 Outpost Control overlay

    private void openOutpost() {
        if (!sandboxActive || sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        if (state == State.OUTPOST) {
            return;
        }
        outpostReturnState = state;
        state = State.OUTPOST;
        outpostStatus = "";
        outpostState.selected = 0;
        syncOutpost();
        chatTyping = false;
        hideSoftKeyboard();
        applyCursorCapture(false);
        session.touch.cancelAll();
    }

    private void closeOutpost() {
        if (state != State.OUTPOST) {
            return;
        }
        state = outpostReturnState == State.OUTPOST ? State.PLAYING : outpostReturnState;
        stateTime = 0f;
        outpostStatus = "";
        applyCursorCapture(state == State.PLAYING || state == State.ORBIT);
    }

    private void syncOutpost() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        OutpostScreen.sync(outpostState, sandboxSession.world, sandboxSession.localPlayerId);
        outpostState.status = outpostStatus == null ? "" : outpostStatus;
    }

    private void outpostSelect(int index) {
        syncOutpost();
        int n = outpostState.rigs.size();
        if (n <= 0) {
            return;
        }
        int next = ((index % n) + n) % n;
        if (next != outpostState.selected) {
            outpostState.selected = next;
            outpostStatus = "";
            syncOutpost();
            hover();
        }
    }

    private void outpostCycle() {
        syncOutpost();
        if (outpostState.rigs.isEmpty()) {
            outpostStatus = "NO EXTRACTOR RIGS ON THIS WORLD";
            return;
        }
        OutpostScreen.RigRow row = outpostState.rigs.get(outpostState.selected);
        boolean ok = sandboxSession.submitCommand("rig:" + row.structureId);
        syncOutpost();
        if (ok && outpostState.selected < outpostState.rigs.size()) {
            OutpostScreen.RigRow after = outpostState.rigs.get(outpostState.selected);
            outpostStatus = "RIG " + after.structureId + " NOW EXTRACTS "
                    + (after.resource == null ? "-" : after.resource.displayName.toUpperCase(Locale.ROOT));
            click();
        } else {
            outpostStatus = "HOST REJECTED RIG CHANGE";
        }
        syncOutpost();
    }

    private boolean outpostKey(int keycode) {
        syncOutpost();
        if (keycode == Input.Keys.O || keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
            closeOutpost();
            return true;
        }
        if (keycode == Input.Keys.W || keycode == Input.Keys.UP) {
            outpostSelect(outpostState.selected - 1);
            return true;
        }
        if (keycode == Input.Keys.S || keycode == Input.Keys.DOWN) {
            outpostSelect(outpostState.selected + 1);
            return true;
        }
        if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE || keycode == Input.Keys.NUMPAD_ENTER) {
            outpostCycle();
            return true;
        }
        return true;
    }

    private void outpostClick(float mx, float my, float w, float h, float s) {
        syncOutpost();
        int hit = OutpostScreen.hitTest(mx, my, w, h, s, outpostState);
        if (hit == OutpostScreen.HIT_CLOSE) {
            click();
            closeOutpost();
        } else if (hit == OutpostScreen.HIT_CYCLE) {
            outpostCycle();
        } else if (hit >= OutpostScreen.HIT_RIG_BASE && hit < OutpostScreen.HIT_RIG_BASE + outpostState.rigs.size()) {
            outpostState.selected = hit - OutpostScreen.HIT_RIG_BASE;
            outpostStatus = "";
            syncOutpost();
            click();
        }
    }

    // ------------------------------------------------------------------ v1.0 Field Guide overlay

    private void openGuide() {
        if (!sandboxActive || sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        if (state == State.GUIDE) {
            return;
        }
        if (state != State.GUIDE) {
            guideReturnState = state;
        }
        state = State.GUIDE;
        int next = FieldGuide.nextIndex(sandboxSession.world, sandboxSession.localPlayerId);
        guideSelected = next >= 0 ? next : Math.max(0, FieldGuide.steps().size() - 1);
        chatTyping = false;
        hideSoftKeyboard();
        applyCursorCapture(false);
        session.touch.cancelAll();
    }

    private void closeGuide() {
        if (state != State.GUIDE) {
            return;
        }
        state = guideReturnState == State.GUIDE ? State.PLAYING : guideReturnState;
        stateTime = 0f;
        applyCursorCapture(state == State.PLAYING || state == State.ORBIT);
    }

    private boolean guideKey(int keycode) {
        if (sandboxSession == null || sandboxSession.world == null) {
            return false;
        }
        int total = FieldGuide.steps().size();
        int next = FieldGuide.nextIndex(sandboxSession.world, sandboxSession.localPlayerId);
        if (keycode == Input.Keys.W || keycode == Input.Keys.UP) {
            guideSelected = (Math.max(0, guideSelected) + total - 1) % total;
            hover();
            return true;
        }
        if (keycode == Input.Keys.S || keycode == Input.Keys.DOWN) {
            guideSelected = (Math.max(0, guideSelected) + 1) % total;
            hover();
            return true;
        }
        if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE || keycode == Input.Keys.N) {
            guideSelected = next >= 0 ? next : Math.max(0, total - 1);
            click();
            return true;
        }
        if (keycode == Input.Keys.HOME) {
            guideSelected = 0;
            hover();
            return true;
        }
        if (keycode == Input.Keys.END) {
            guideSelected = total - 1;
            hover();
            return true;
        }
        return true;
    }

    private void guideClick(float mx, float my, float w, float h, float s) {
        int hit = FieldGuideScreen.hitTest(mx, my, w, h, s);
        if (hit == FieldGuideScreen.HIT_CLOSE) {
            click();
            closeGuide();
        } else if (hit >= 0 && hit < FieldGuide.steps().size()) {
            guideSelected = hit;
            click();
        }
    }

    /** Watches host-authoritative state and raises a short banner whenever a Field Guide step completes. */
    private void updateGuideToast(float dt) {
        if (guideToastTimer > 0f) {
            guideToastTimer -= dt;
            if (guideToastTimer <= 0f) {
                guideToast = "";
            }
        }
        if (!sandboxActive || sandboxSession == null || sandboxSession.world == null) {
            lastGuideSession = null;
            lastGuideWorld = null;
            lastGuideDone = null;
            lastGuidePlayer = -1;
            return;
        }
        SandboxWorld world = sandboxSession.world;
        int pid = sandboxSession.localPlayerId;
        // Reset the baseline on a new session/player (or a host world reload), never on client snapshots.
        if (sandboxSession != lastGuideSession || pid != lastGuidePlayer
                || (sandboxSession.isHost && world != lastGuideWorld)) {
            lastGuideSession = sandboxSession;
            lastGuidePlayer = pid;
            lastGuideWorld = world;
            lastGuideDone = FieldGuide.doneFlags(world, pid);
            return;
        }
        boolean[] now = FieldGuide.doneFlags(world, pid);
        if (lastGuideDone == null || lastGuideDone.length != now.length) {
            lastGuideDone = now;
            return;
        }
        int best = -1;
        for (int i = 0; i < now.length; i++) {
            if (now[i] && !lastGuideDone[i]) {
                best = i;
            }
        }
        if (best >= 0) {
            guideToast = FieldGuide.isComplete(world, pid)
                    ? "FIRST FLIGHT COMPLETE - THE FRONTIER IS YOURS"
                    : "FIELD GUIDE: " + FieldGuide.steps().get(best).title.toUpperCase(Locale.ROOT);
            guideToastTimer = 4.5f;
        }
        lastGuideDone = now;
    }

    /** Draws the transient guide completion banner (below the HUD objective card). */
    private void drawGuideToast(UiBatch b, FontAtlas bold, float w, float h, float s) {
        if (guideToastTimer <= 0f || guideToast == null || guideToast.isEmpty()) {
            return;
        }
        float a = Math.min(1f, guideToastTimer / 0.6f);
        float tw = bold.width(guideToast, 0.27f * s) + 40f * s;
        float cx = w * 0.5f, y = 82f * s;
        b.rect(cx - tw * 0.5f, y, tw, 32f * s, 0.06f, 0.05f, 0.02f, 0.86f * a);
        b.frame(cx - tw * 0.5f, y, tw, 32f * s, 1.4f, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], 0.85f * a);
        bold.drawCentered(b, guideToast, cx, y + 7f * s, 0.27f * s, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2], a);
    }

    /** v1.0 gallery script: Field Guide overlay after the opening chapters of the journey. */
    private void setupFieldGuideScript() {
        closeNetworking();
        Universe u = Universe.fromSeed(1867L);
        stageFrontierSurface(u.startPlanet(), new float[][] {
                {12.5f, 15.0f, StructureType.FABRICATOR.ordinal()},
                {16.0f, 10.5f, StructureType.SOLAR_ARRAY.ordinal()},
                {-16.0f, 7.5f, StructureType.STARBASE_CORE.ordinal()},
                {-12.0f, 13.0f, StructureType.HABITAT_POD.ordinal()}
        }, 0f);
        SandboxWorld w = sandboxSession.world;
        w.chooseBackground(0, Background.EXPLORER);
        SandboxWorld.Player p = w.players().get(0);
        p.gathered = 4;
        p.launched = 1;
        p.crafted.add(Item.FABRICATOR.id());
        for (String kit : new String[] {"cockpit_kit", "engine_kit", "reactor_kit", "reactor_kit"}) {
            w.applyCommand(0, "craft:" + kit);
        }
        for (String mod : new String[] {"COCKPIT", "ENGINE", "POWER", "POWER"}) {
            w.applyCommand(0, "install:" + mod);
        }
        pointerX = -100f;
        pointerY = -100f;
        guideReturnState = State.PLAYING;
        int next = FieldGuide.nextIndex(w, 0);
        guideSelected = next >= 0 ? next : Math.max(0, FieldGuide.steps().size() - 1);
        state = State.GUIDE;
    }

    /** v1.0 gallery script: FLEET tab with the Aurora-7 and a freshly commandeered Corsair Skiff. */
    private void setupFleetScript() {
        closeNetworking();
        Universe u = Universe.fromSeed(1867L);
        stageFrontierSurface(u.startPlanet(), new float[][] {
                {12.5f, 15.0f, StructureType.FABRICATOR.ordinal()},
                {16.0f, 10.5f, StructureType.SOLAR_ARRAY.ordinal()},
                {-16.0f, 7.5f, StructureType.STARBASE_CORE.ordinal()},
                {-12.0f, 13.0f, StructureType.HABITAT_POD.ordinal()}
        }, 0f);
        SandboxWorld w = sandboxSession.world;
        w.chooseBackground(0, Background.BOUNTY_HUNTER);
        w.applyCommand(0, "shipstarter");
        w.applyCommand(0, "orbit:0,10,120,0,0,0,0.3");
        float[] rp = w.npcPose(3);
        w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.3", rp[0] + 20f, rp[1], rp[2]));
        w.applyOrbitHit(0, SandboxWorld.NPC_TARGET_BASE + 3, 500f);
        w.applyCommand(0, "commandeer:3");
        w.players().get(0).career.earn(125);
        pointerX = -100f;
        pointerY = -100f;
        careerReturnState = State.PLAYING;
        careerTab = CareerScreen.TAB_FLEET;
        careerSelected = 0; // the original Aurora-7, so SWITCH is enabled
        careerStatus = "";
        state = State.CAREER;
        stateTime = 0f;
    }

    /**
     * v1.0 gallery script: stand in the cargo hold of Alex's Dart beside the unopened searchable
     * cargo crate with the crew locker already emptied (opened vs unopened container states).
     */
    private void setupInteriorLootScript() {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        sandboxSession.startLocal("Alex", true);
        sandboxSession.connectAsHost();
        sandboxActive = true;
        SandboxWorld w = sandboxSession.world;
        w.orbitTime = 0f;
        w.chooseBackground(0, Background.EXPLORER);
        w.applyCommand(0, "shipstarter");
        w.applyCommand(0, "build:0,-1,0,CARGO");
        w.applyCommand(0, "build:0,1,1,THRUSTER");
        w.applyCommand(0, "build:2,0,0,POWER");
        w.playerShip(0).blueprint.name = "Alex's Dart";
        w.applyCommand(0, "orbit:-20,62,230,4,-7,-4,0.62");
        // Open the crew locker first (host-validated) so the snapshot carries one emptied container.
        ShipLoot.ContainerKind locker = ShipLoot.ContainerKind.CREW_LOCKER;
        w.applyCommand(0, String.format(Locale.ROOT, "interior:%.2f,%.2f,0,0", locker.x, locker.z));
        w.applyCommand(0, "loot:crew_locker");
        ShipInteriorLayout layout = ShipInteriorLayout.fromBlueprint(w.playerShip(0).blueprint);
        ShipLoot.ContainerKind crate = ShipLoot.ContainerKind.CARGO_CRATE;
        float[] stand = layout.clamp(crate.x, crate.z - 2.2f);
        float lookYaw = (float) Math.toDegrees(Math.atan2(crate.x - stand[0], -(crate.z - stand[1])));
        ShipBlueprint bp = sandboxSession.localShipBlueprint();
        OrbitSession os = new OrbitSession(renderer, content, audio, bp, sandboxSession.lobbyCode, sandboxSession);
        orbitShipId = sandboxSession.localActiveShipId();
        os.placeShip(-20f, 62f, 230f, 4f, -7f, -4f, 0.62f);
        os.setCockpitView(false);
        orbitTouch.cancelAll();
        orbitTouch.layout(1280f, 720f, 1f);
        orbitTouch.setVisible(isAndroid());
        orbitSession = os;
        state = State.ORBIT;
        sandboxSession.tick(1f / 60f, null, null);
        InputState in = new InputState();
        os.update(1f / 60f, in);
        os.toggleInterior();
        os.setInteriorPoseForScript(stand[0], stand[1], lookYaw, -5f);
        for (int i = 0; i < 24; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
        }
        os.snapCamera();
        orbitSession.bindCamera(scene.camera);
        orbitTouch.setWalkMode(true);
        os.setTouchInput(orbitTouch);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /** v1.0 gallery script: Star Map with a moon destination selected in the Helios system. */
    private void setupStarMapMoonScript() {
        closeNetworking();
        OrbitSession os = stageFrontierOrbitScript(false, -20f, 62f, 230f, 4f, -7f, -4f, 0.62f);
        os.toggleStarMap();
        com.codyedwin.aurora.ui.StarMapScreen.State st = os.starMapState();
        st.selectedSystem = 0;
        st.selectedPlanet = 0;
        Universe u = sandboxSession.world.universe();
        Planet moon = u.startSystem().moons().get(0);
        int row = com.codyedwin.aurora.ui.StarMapScreen.rowIndexFor(u, 0, moon.id);
        st.selectedPlanet = Math.max(0, row);
        st.status = "";
        st.statusError = false;
        os.snapCamera();
        orbitSession.bindCamera(scene.camera);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /** v1.1 gallery script: COMMS ARRAY open on the trader after a host-validated trade hail. */
    private void setupTrafficCommsScript() {
        closeNetworking();
        OrbitSession os = stageFrontierOrbitScript(false, -20f, 62f, 230f, 4f, -7f, -4f, 0.62f);
        SandboxWorld w = sandboxSession.world;
        w.chooseBackground(0, Background.TRADER);
        w.players().get(0).career.earn(420);
        os.toggleComms();
        os.commsSelectContact(1);
        os.commsAction(false);
        InputState in = new InputState();
        for (int i = 0; i < 6; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
        }
        os.commsSelectContact(1);
        os.snapCamera();
        orbitSession.bindCamera(scene.camera);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /** v1.1 gallery script: flying beside a seeded trader lane contact with HUD call-sign markers. */
    private void setupTrafficLanesScript() {
        closeNetworking();
        OrbitSession os = stageFrontierOrbitScript(false, -20f, 62f, 230f, 4f, -7f, -4f, 0.62f);
        SandboxWorld w = sandboxSession.world;
        w.chooseBackground(0, Background.EXPLORER);
        InputState in = new InputState();
        for (int i = 0; i < 4; i++) {
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
        }
        Traffic.Contact target = null;
        for (Traffic.Contact c : Traffic.contactsFor(w.universe(), 0, 0, w.seed)) {
            if (c.kind == Traffic.Kind.TRADER) {
                target = c;
                break;
            }
        }
        if (target != null) {
            float[] pose = new float[4];
            Traffic.orbitPose(target, w.orbitTime, pose);
            float sx = pose[0] + 58f, sy = pose[1] + 5f, sz = pose[2] + 92f;
            float horiz = (float) Math.hypot(pose[0] - sx, pose[2] - sz);
            float yaw = (float) Math.toDegrees(Math.atan2(pose[0] - sx, -(pose[2] - sz)));
            float pitch = (float) Math.toDegrees(Math.atan2(pose[1] - sy, Math.max(1f, horiz)));
            w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,%.2f,%.2f,0,0.22",
                    sx, sy, sz, yaw, pitch));
            os.placeShip(sx, sy, sz, yaw, pitch, 0f, 0.22f);
            in.endFrame();
            os.update(1f / 60f, in);
            sandboxSession.tick(1f / 60f, null, null);
            os.snapCamera();
        }
        orbitSession.bindCamera(scene.camera);
        applyCursorCapture(true);
        session.touch.cancelAll();
    }

    /** v1.1 gallery script: OUTPOST CONTROL with mixed extractor rigs and buffer/storage output. */
    private void setupOutpostRigsScript() {
        closeNetworking();
        Universe u = Universe.fromSeed(1867L);
        Planet planet = u.startSystem().planet(1);
        stageFrontierSurface(planet, new float[][] {
                {-10f, 12f, StructureType.EXTRACTOR.ordinal()},
                {9f, 12f, StructureType.EXTRACTOR.ordinal()},
                {-16f, 15f, StructureType.SOLAR_ARRAY.ordinal()},
                {-6f, 17f, StructureType.SOLAR_ARRAY.ordinal()},
                {6f, 17f, StructureType.SOLAR_ARRAY.ordinal()},
                {15f, 15f, StructureType.SOLAR_ARRAY.ordinal()},
                {-2f, 19f, StructureType.CARGO_LINK.ordinal()},
                {13f, 20f, StructureType.STORAGE_LOCKER.ordinal()}
        }, 0f);
        SandboxWorld w = sandboxSession.world;
        w.chooseBackground(0, Background.COLONIST);
        List<SandboxWorld.Structure> rigs = w.extractorRigs(planet.systemId, planet.id);
        List<Item> profile = planet.resourceProfile();
        if (rigs.size() >= 2) {
            w.applyCommand(0, "rig:" + rigs.get(0).id + "," + profile.get(1).id());
            w.applyCommand(0, "rig:" + rigs.get(1).id + "," + profile.get(2).id());
        }
        w.stepOutposts(240f);
        pointerX = -100f;
        pointerY = -100f;
        outpostReturnState = State.PLAYING;
        outpostStatus = "RIG SELECTION APPLIED - MIXED BUFFER ROUTED TO STORAGE";
        outpostState.selected = 0;
        state = State.OUTPOST;
        stateTime = 0f;
        syncOutpost();
    }

    private void careerSelectTab(int tab) {
        int next = ((tab % CareerScreen.TAB_COUNT) + CareerScreen.TAB_COUNT) % CareerScreen.TAB_COUNT;
        if (next != careerTab) {
            careerTab = next;
            careerSelected = 0;
            careerStatus = "";
            hover();
        }
    }

    private boolean careerKey(int keycode) {
        if (sandboxSession == null || sandboxSession.world == null) {
            return false;
        }
        int rows = CareerScreen.rowCount(sandboxSession.world, sandboxSession.localPlayerId, careerTab);
        if (keycode == Input.Keys.TAB || keycode == Input.Keys.RIGHT || keycode == Input.Keys.D || keycode == Input.Keys.E) {
            careerSelectTab(careerTab + 1);
            return true;
        }
        if (keycode == Input.Keys.LEFT || keycode == Input.Keys.A || keycode == Input.Keys.Q) {
            careerSelectTab(careerTab - 1);
            return true;
        }
        if (keycode == Input.Keys.W || keycode == Input.Keys.UP) {
            if (rows > 0) {
                careerSelected = (careerSelected + rows - 1) % rows;
                careerStatus = "";
                hover();
            }
            return true;
        }
        if (keycode == Input.Keys.S || keycode == Input.Keys.DOWN) {
            if (rows > 0) {
                careerSelected = (careerSelected + 1) % rows;
                careerStatus = "";
                hover();
            }
            return true;
        }
        if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE || keycode == Input.Keys.NUMPAD_ENTER) {
            click();
            careerPrimary();
            return true;
        }
        if (keycode == Input.Keys.R && careerTab == CareerScreen.TAB_CONTRACTS) {
            careerAbandon();
            return true;
        }
        if (keycode == Input.Keys.F) {
            if (careerTab == CareerScreen.TAB_CREW) {
                careerFire();
                return true;
            }
            if (careerTab == CareerScreen.TAB_MARKET) {
                careerFence();
                return true;
            }
        }
        if (keycode == Input.Keys.B) {
            if (careerTab == CareerScreen.TAB_CONTRACTS) {
                careerBounty();
                return true;
            }
            if (careerTab == CareerScreen.TAB_MARKET) {
                careerBuy();
                return true;
            }
        }
        if (keycode == Input.Keys.Z && careerTab == CareerScreen.TAB_CONTRACTS) {
            careerSurvey();
            return true;
        }
        if (keycode == Input.Keys.O && careerTab == CareerScreen.TAB_CONTRACTS) {
            careerUpgrade();
            return true;
        }
        if (keycode == Input.Keys.P && careerTab == CareerScreen.TAB_CONTRACTS) {
            careerCheckpoint();
            return true;
        }
        if (keycode == Input.Keys.Y && careerTab == CareerScreen.TAB_MARKET) {
            careerSellSurvey();
            return true;
        }
        if (careerTab == CareerScreen.TAB_CREW) {
            int digit = -1;
            if (keycode >= Input.Keys.NUM_0 && keycode <= Input.Keys.NUM_4) {
                digit = keycode - Input.Keys.NUM_0;
            } else if (keycode >= Input.Keys.NUMPAD_0 && keycode <= Input.Keys.NUMPAD_4) {
                digit = keycode - Input.Keys.NUMPAD_0;
            }
            if (digit >= 0) {
                careerAssign(digit);
                return true;
            }
        }
        return false;
    }

    private boolean careerSubmit(String cmd) {
        if (sandboxSession == null) {
            return false;
        }
        boolean ok = sandboxSession.submitCommand(cmd);
        if (ok) {
            audio.play(SoundId.UI_CLICK, 0.5f, 1.0f);
            if (sandboxSession.isHost && sandboxSession.world != null) {
                careerSelected = CareerScreen.clampSelection(sandboxSession.world, sandboxSession.localPlayerId, careerTab, careerSelected);
            }
        } else {
            careerStatus = "HOST REJECTED";
            audio.play(SoundId.UI_CLICK, 0.45f, 0.72f);
        }
        return ok;
    }

    private Contract selectedContract() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return null;
        }
        List<Contract> rows = CareerScreen.contractRows(sandboxSession.world, sandboxSession.localPlayerId);
        if (rows.isEmpty()) {
            return null;
        }
        int i = Math.max(0, Math.min(rows.size() - 1, careerSelected));
        return rows.get(i);
    }

    private CrewMember selectedCrew() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return null;
        }
        List<CrewMember> rows = CareerScreen.crewRows(sandboxSession.world, sandboxSession.localPlayerId);
        if (rows.isEmpty()) {
            return null;
        }
        int i = Math.max(0, Math.min(rows.size() - 1, careerSelected));
        return rows.get(i);
    }

    private int selectedCrewOfferIndex() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return -1;
        }
        SandboxWorld.Player me = sandboxSession.world.players().get(sandboxSession.localPlayerId);
        if (me == null) {
            return -1;
        }
        int roster = me.career.crew().size();
        int idx = careerSelected - roster;
        return idx >= 0 && idx < CareerScreen.crewRows(sandboxSession.world, sandboxSession.localPlayerId).size() - roster ? idx : -1;
    }

    private Item selectedGood() {
        Item[] goods = Market.tradeable();
        return goods[Math.max(0, Math.min(goods.length - 1, careerSelected))];
    }

    private void careerPrimary() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        switch (careerTab) {
            case CareerScreen.TAB_BACKGROUND -> {
                Background[] all = Background.values();
                Background bg = all[Math.max(0, Math.min(all.length - 1, careerSelected))];
                CareerState c = localCareer();
                if (c != null && c.backgroundChosen) {
                    careerStatus = "PATH LOCKED - already chosen";
                    return;
                }
                if (careerSubmit("background:" + bg.name())) {
                    careerStatus = "PATH CHOSEN: " + bg.displayName.toUpperCase(Locale.ROOT) + " - " + bg.traitName;
                    CareerState now = localCareer();
                    if (now != null && now.backgroundChosen) {
                        careerTab = CareerScreen.TAB_CONTRACTS;
                        careerSelected = 0;
                    }
                }
            }
            case CareerScreen.TAB_CONTRACTS -> {
                Contract ct = selectedContract();
                if (ct == null) {
                    return;
                }
                if (ct.status == Contract.Status.ACTIVE) {
                    if (ct.isComplete()) {
                        if (careerSubmit("contract:claim," + ct.id)) {
                            careerStatus = "CONTRACT CLAIMED: +" + ct.rewardCredits + " cr";
                        }
                    } else {
                        careerStatus = "IN PROGRESS " + ct.progressLabel();
                    }
                } else {
                    String block = sandboxSession.world.contractBlockReason(sandboxSession.localPlayerId, ct.id);
                    if (block != null) {
                        careerStatus = block.toUpperCase(Locale.ROOT);
                        return;
                    }
                    if (careerSubmit("contract:accept," + ct.id)) {
                        careerStatus = "ACCEPTED: " + ct.title;
                    }
                }
            }
            case CareerScreen.TAB_CREW -> {
                int offer = selectedCrewOfferIndex();
                if (offer >= 0) {
                    careerHire(offer);
                } else {
                    CrewMember cm = selectedCrew();
                    if (cm != null && cm.id > 0) {
                        careerStatus = "ASSIGN STATION WITH 0-4  |  F TO FIRE";
                    }
                }
            }
            case CareerScreen.TAB_MARKET -> {
                Item it = selectedGood();
                if (Market.isContraband(it)) {
                    careerFence();
                } else {
                    careerSell();
                }
            }
            case CareerScreen.TAB_FLEET -> careerSwitchShip();
            default -> {
            }
        }
    }

    /** v1.0: selects the highlighted fleet hull and submits the host-validated ship switch. */
    private void careerSwitchShip() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        List<SandboxWorld.Ship> rows = CareerScreen.fleetRows(sandboxSession.world, sandboxSession.localPlayerId);
        if (rows.isEmpty()) {
            careerStatus = "NO HULLS YET - ASSEMBLE ONE AT STARBASE SHIPWORKS";
            return;
        }
        SandboxWorld.Ship sh = rows.get(Math.max(0, Math.min(rows.size() - 1, careerSelected)));
        String block = sandboxSession.world.switchShipBlockReason(sandboxSession.localPlayerId, sh.id);
        if (block != null) {
            careerStatus = block.toUpperCase(Locale.ROOT);
            return;
        }
        if (careerSubmit("ship:" + sh.id)) {
            careerStatus = "SWITCHED TO " + sh.blueprint.name.toUpperCase(Locale.ROOT);
            if (sandboxSession.isHost && sandboxSession.world != null) {
                List<SandboxWorld.Ship> now = CareerScreen.fleetRows(sandboxSession.world, sandboxSession.localPlayerId);
                for (int i = 0; i < now.size(); i++) {
                    if (CareerScreen.isActiveShip(sandboxSession.world, sandboxSession.localPlayerId, now.get(i))) {
                        careerSelected = i;
                        break;
                    }
                }
            }
        }
    }

    private void careerAbandon() {
        Contract ct = selectedContract();
        if (ct == null || ct.status != Contract.Status.ACTIVE) {
            careerStatus = "SELECT AN ACTIVE CONTRACT";
            return;
        }
        if (careerSubmit("contract:abandon," + ct.id)) {
            careerStatus = "ABANDONED: " + ct.title;
        }
    }

    private void careerHire(int offerIndex) {
        CrewMember cm = selectedCrew();
        if (cm == null || cm.id >= 0) {
            return;
        }
        CareerState c = localCareer();
        if (c != null) {
            if (c.credits < cm.hireCost) {
                careerStatus = "NOT ENOUGH CREDITS (" + cm.hireCost + ")";
                return;
            }
            if (c.crew().size() >= sandboxSession.world.maxCrew(sandboxSession.localPlayerId)) {
                careerStatus = "ROSTER FULL";
                return;
            }
        }
        if (careerSubmit("hire:" + offerIndex)) {
            careerStatus = "HIRED: " + cm.name;
        }
    }

    private void careerFire() {
        CrewMember cm = selectedCrew();
        if (cm == null || cm.id <= 0) {
            careerStatus = "SELECT A CREW MEMBER";
            return;
        }
        if (careerSubmit("fire:" + cm.id)) {
            careerStatus = "DISMISSED: " + cm.name;
        }
    }

    private void careerAssign(int stationOrdinal) {
        CrewMember cm = selectedCrew();
        if (cm == null || cm.id <= 0) {
            careerStatus = "HIRE CREW FIRST";
            return;
        }
        CrewStation st = CrewStation.values()[Math.max(0, Math.min(CrewStation.values().length - 1, stationOrdinal))];
        if (careerSubmit("assign:" + cm.id + "," + st.name())) {
            careerStatus = cm.name + " -> " + st.displayName;
        }
    }

    private void careerBuy() {
        Item it = selectedGood();
        if (Market.isContraband(it)) {
            careerStatus = "CONTRABAND IS NOT SOLD OPENLY - CRAFT IT AT THE FABRICATOR";
            return;
        }
        if (careerSubmit("buy:" + it.id() + ",1")) {
            careerStatus = "BOUGHT 1 " + it.displayName.toUpperCase(Locale.ROOT);
        }
    }

    private void careerSell() {
        Item it = selectedGood();
        if (Market.isContraband(it)) {
            careerFence();
            return;
        }
        if (careerSubmit("sell:" + it.id() + ",1")) {
            careerStatus = "SOLD 1 " + it.displayName.toUpperCase(Locale.ROOT);
        }
    }

    private void careerFence() {
        Item it = selectedGood();
        if (careerSubmit("fence:" + it.id() + ",1")) {
            careerStatus = "FENCED 1 " + it.displayName.toUpperCase(Locale.ROOT) + " ON THE BLACK MARKET";
        }
    }

    private void careerSellSurvey() {
        if (careerSubmit("sellsurvey:1")) {
            careerStatus = "SOLD 1 SURVEY DATA";
        }
    }

    private void careerSurvey() {
        if (careerSubmit("survey")) {
            careerStatus = "SURVEY LOGGED FOR THE CURRENT WORLD";
        }
    }

    private void careerBounty() {
        if (careerSubmit("huntbounty")) {
            careerStatus = "SURFACE BOUNTY COLLECTED";
        }
    }

    private void careerUpgrade() {
        if (careerSubmit("upgradebase")) {
            careerStatus = "OUTPOST UPGRADED";
        }
    }

    private void careerCheckpoint() {
        if (careerSubmit("checkpoint")) {
            CareerState c = localCareer();
            careerStatus = c != null && !c.lastScanMessage.isEmpty() ? c.lastScanMessage : "CHECKPOINT SCANNED";
        }
    }

    private void careerAction(int row, int index) {
        switch (careerTab) {
            case CareerScreen.TAB_BACKGROUND -> careerPrimary();
            case CareerScreen.TAB_CONTRACTS -> {
                if (row == 0) {
                    switch (index) {
                        case 0 -> careerSurvey();
                        case 1 -> careerBounty();
                        case 2 -> careerUpgrade();
                        case 3 -> careerCheckpoint();
                        default -> {
                        }
                    }
                } else if (row == 1) {
                    if (index == 0) {
                        careerPrimary();
                    } else {
                        careerAbandon();
                    }
                }
            }
            case CareerScreen.TAB_CREW -> {
                if (row == 0) {
                    careerAssign(index);
                } else if (row == 1) {
                    if (index == 0) {
                        int offer = selectedCrewOfferIndex();
                        if (offer >= 0) {
                            careerHire(offer);
                        }
                    } else {
                        careerFire();
                    }
                }
            }
            case CareerScreen.TAB_MARKET -> {
                switch (index) {
                    case 0 -> careerBuy();
                    case 1 -> careerSell();
                    case 2 -> careerFence();
                    case 3 -> careerSellSurvey();
                    default -> {
                    }
                }
            }
            case CareerScreen.TAB_FLEET -> {
                if (row == 0 && index == 0) {
                    careerSwitchShip();
                }
            }
            default -> {
            }
        }
    }

    private void careerClick(float mx, float my, float w, float h, float s) {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        int tab = CareerScreen.tabAt(mx, my, w, h, s);
        if (tab >= 0) {
            careerSelectTab(tab);
            return;
        }
        int hit = CareerScreen.hitTest(mx, my, w, h, s, sandboxSession.world, sandboxSession.localPlayerId, careerTab);
        if (hit == CareerScreen.HIT_CLOSE) {
            click();
            closeCareer();
            return;
        }
        if (hit >= CareerScreen.HIT_ROW_BASE && hit < CareerScreen.HIT_ACTION_BASE) {
            int row = hit - CareerScreen.HIT_ROW_BASE;
            if (row != careerSelected) {
                careerSelected = row;
                careerStatus = "";
                hover();
            } else if (careerTab == CareerScreen.TAB_BACKGROUND || careerTab == CareerScreen.TAB_CONTRACTS
                    || careerTab == CareerScreen.TAB_FLEET) {
                click();
                careerPrimary();
            }
            return;
        }
        if (hit >= CareerScreen.HIT_ACTION_BASE) {
            int code = hit - CareerScreen.HIT_ACTION_BASE;
            click();
            careerAction(code / 10, code % 10);
        }
    }

    private void updateScanToast(float dt) {
        if (scanToastTimer > 0f) {
            scanToastTimer -= dt;
            if (scanToastTimer <= 0f) {
                scanToast = "";
            }
        }
        if (!sandboxActive || sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        SandboxWorld.Player p = sandboxSession.world.players().get(sandboxSession.localPlayerId);
        if (p == null) {
            return;
        }
        int scans = p.career.scanCount;
        if (lastSeenScanCount < 0) {
            lastSeenScanCount = scans;
            return;
        }
        if (scans != lastSeenScanCount) {
            lastSeenScanCount = scans;
            CareerState.ScanResult res = p.career.lastScanResult;
            if (res == CareerState.ScanResult.CAUGHT || res == CareerState.ScanResult.PASSED) {
                scanToast = p.career.lastScanMessage;
                scanToastCaught = res == CareerState.ScanResult.CAUGHT;
                scanToastTimer = 5f;
            }
        }
    }

    private void pollInputAndStep(float dt) {
        long t0 = System.nanoTime();
        // compositeState keeps held state across frames; only one-shot edges/look deltas are cleared.
        compositeState.endFrame();
        input.poll(compositeState, dt);
        inputState.usingMouse = compositeState.usingMouse;
        inputState.usingTouch = compositeState.usingTouch;
        // Touch "II" button (and any other PAUSE edge) opens the pause menu; keyboard Esc/BACK
        // keeps its own path through GameInputProcessor.onBackOrEscape.
        if (state == State.PLAYING && !chatTyping && compositeState.wasPressed(GameAction.PAUSE)) {
            setState(State.PAUSED);
            return;
        }
        // Toolgun mode replaces firing: consume the fire press so the VK-7 stays holstered.
        if (sandboxActive && toolMode != 0 && !chatTyping) {
            boolean pressed = compositeState.wasPressed(GameAction.FIRE);
            boolean held = compositeState.isHeld(GameAction.FIRE);
            if (pressed || held) {
                compositeState.release(GameAction.FIRE);
                if (pressed) {
                    applyTool();
                }
            }
        }
        session.update(dt, compositeState);
        if (statusMessageAge > 4f) {
            statusMessage = "";
        }
        if (sandboxActive && sandboxSession != null) {
            sandboxSession.tick(dt, session.sim, session.world);
            if (sandboxSession.isDisconnected()) {
                leaveSandboxToMenu();
                lobbyStatus = "Disconnected from host";
            } else if (session.sim.launchRequested) {
                launchOrbit();
            } else if (session.sim.mode == SurfaceSimulation.Mode.DEAD) {
                session.restart();
                setSandboxStatus("Respawned at Helios Outpost");
            } else if (!chatTyping && compositeState.wasPressed(GameAction.INTERACT)
                    && !(session.sim.promptVisible && "ship".equals(session.sim.promptKind))) {
                // v0.5/v0.8 hand-gathering: E near the current planet's seeded node ring requests a host-validated gather.
                var ppos = session.sim.player.position;
                Planet curPlanet = sandboxSession.world.planetOf(sandboxSession.localPlayerId);
                java.util.List<GatherNode> ring = curPlanet != null ? curPlanet.gatherNodes() : GatherNode.NODES;
                int rsys = curPlanet != null ? curPlanet.systemId : 0;
                int rbody = curPlanet != null ? curPlanet.id : 0;
                GatherNode node = GatherNode.nearest(ring, ppos.x, ppos.z, GatherNode.GATHER_RADIUS);
                if (node != null) {
                    if (sandboxSession.world.gatherCooldown(rsys, rbody, node.id) > 0f) {
                        setSandboxStatus(node.name + " is respawning - look for another node");
                    } else if (sandboxSession.world.players().containsKey(sandboxSession.localPlayerId)
                            && Math.abs(sandboxSession.world.players().get(sandboxSession.localPlayerId).y - node.y) < 4f) {
                        sandboxSession.gatherNode(node.id);
                        setSandboxStatus("+" + GatherNode.YIELD + " " + node.item.displayName);
                    } else {
                        setSandboxStatus("Move closer to the node to gather");
                    }
                }
            }
        }
        perfUpdateNs += System.nanoTime() - t0;
    }

    /** v0.8: collects a planet outpost's stored extractor output into the crafting inventory (V / touch). */
    private void collectBaseAction() {
        if (!sandboxActive || sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        SandboxWorld world = sandboxSession.world;
        Planet loc = world.planetOf(sandboxSession.localPlayerId);
        if (loc == null) {
            return;
        }
        SandboxWorld.PlanetBase base = world.planetBaseOrNull(loc.systemId, loc.id);
        if (base == null || base.storageTotal() <= 0) {
            setSandboxStatus("No stored resources at " + loc.name + " outpost - build Extractors + Cargo Link");
            audio.play(SoundId.UI_CLICK, 0.45f, 0.72f);
            return;
        }
        int amount = base.storageTotal();
        boolean ok = sandboxSession.submitCommand("collect");
        setSandboxStatus(ok ? "Collected " + amount + " stored resources from " + loc.name + " outpost"
                : "Host rejected collect");
        audio.play(SoundId.UI_CLICK, 0.55f, ok ? 1f : 0.72f);
    }

    private void renderGameplay(float simDt, int w, int h, boolean populate) {
        if (sandboxActive) {
            syncSurfacePlanet(false);
        }
        long t0 = System.nanoTime();
        scene.beginFrame();
        if (populate) {
            configureShipyardBay(w, h, h / 720f);
            session.populateScene(scene, simDt);
            if (sandboxActive && sandboxSession != null) {
                session.populateSandbox(scene, sandboxSession.world, sandboxSession.localPlayerId);
            }
        }
        long t1 = System.nanoTime();
        renderer.render(scene, simDt);
        long t2 = System.nanoTime();
        perfPopulateNs += t1 - t0;
        perfRenderNs += t2 - t1;
        if (inputState.usingTouch) {
            touchChosen = true;
        }
    }

    /**
     * Tells SurfaceSession whether the shipyard's live hangar-bay camera should be active and where
     * the UI's bay window sits for the current viewport.
     */
    private void configureShipyardBay(float w, float h, float s) {
        boolean bay = state == State.SHIPYARD && sandboxActive && sandboxSession != null && sandboxSession.world != null;
        session.setShipyardBay(bay, w, h, ShipyardScreen.bayX(s), ShipyardScreen.bayY(h, s),
                ShipyardScreen.bayW(w, s), ShipyardScreen.bayH(h, s));
    }

    private void drawUiOverlay(int w, int h, float s) {
        session.beginUi(w, h);
        boolean touchVisible = touchChosen || session.touch.isVisible();
        if (state == State.PLAYING && sandboxActive) {
            drawSandboxHud(w, h, s);
        } else if (state == State.PAUSED) {
            if (sandboxActive) {
                drawSandboxHud(w, h, s);
            } else {
                session.drawHud(false);
            }
            Screens.drawPause(session.ui(), session.boldFont(), session.font(), w, h, s, pauseSelection, graphicsLabel(), lookSensitivity);
        } else if (state == State.PLAYING) {
            session.drawHud(touchVisible || touchPreview());
        } else if (state == State.INVENTORY) {
            Screens.drawInventory(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
        } else if (state == State.DEAD) {
            Screens.drawDeath(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
        } else if (state == State.VICTORY) {
            Screens.drawVictory(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
        } else if (state == State.SHIPYARD || state == State.CRAFTING) {
            // Rendered by the SHIPYARD / CRAFTING branches (own overlay pass); nothing extra here.
        }
        if (!sandboxActive && !statusMessage.isEmpty() && state == State.PLAYING) {
            session.boldFont().drawCentered(session.ui(), statusMessage, w * 0.5f, 120f * s, 0.42f * s,
                    1f - Math.min(1f, Math.max(0f, (statusMessageAge - 3f) / 1f)), 0.86f, 0.5f, 0.9f);
        }
        session.endUi();
    }

    /** Renders the sandbox HUD (multiplayer roster, code, chat, toolgun, wallet, remote name tags). */
    private void drawSandboxHud(float w, float h, float s) {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        float[] m = scene.camera.viewProj.val;
        SandboxHud.Projector proj = (x, y, z, out) -> {
            float cx = m[0] * x + m[4] * y + m[8] * z + m[12];
            float cy = m[1] * x + m[5] * y + m[9] * z + m[13];
            float cw = m[3] * x + m[7] * y + m[11] * z + m[15];
            if (cw <= 0.001f) {
                return false;
            }
            float nx = cx / cw, ny = cy / cw;
            if (nx < -1.25f || nx > 1.25f || ny < -1.25f || ny > 1.25f) {
                return false;
            }
            out[0] = (nx * 0.5f + 0.5f) * w;
            out[1] = (1f - (ny * 0.5f + 0.5f)) * h;
            return true;
        };
        boolean single = sandboxSession.isHost && (sandboxSession.lobbyCode == null || sandboxSession.lobbyCode.isEmpty());
        String code = single ? "" : sandboxSession.lobbyCode;
        String tool = TOOL_MODES[toolMode] + (toolMode == 1 ? " - " + TOOL_PROPS[toolPropIndex] : "");
        String toast = sandboxStatusAge < 4.5f ? sandboxStatus : "";
        sandboxHud.locationName = session.locationName;
        sandboxHud.render(session.ui(), session.font(), session.boldFont(), w, h, s, stateTime, sandboxSession.world,
                sandboxSession.localPlayerId, session.sim, code, sandboxSession.isHost, sandboxSession.relayOnline,
                tool, toast, sandboxSession.chat(), proj, chatTyping, chatBuffer, session.sim.damageFlash,
                session.sim.player.position.x, session.sim.player.position.z,
                isAndroid() || inputState.usingTouch || touchChosen || touchPreview());
        // The sandbox HUD has its own text layer, so draw the shared on-foot touch stick/buttons explicitly.
        if (state == State.PLAYING) {
            session.drawTouchOverlay(isAndroid() || inputState.usingTouch || touchChosen || touchPreview());
        }
        if (scanToastTimer > 0f && !scanToast.isEmpty()) {
            CareerScreen.drawScanBanner(session.ui(), session.boldFont(), session.font(), w, h, s, scanToast, scanToastCaught);
        }
        drawGuideToast(session.ui(), session.boldFont(), w, h, s);
    }

    @Override
    public void resize(int width, int height) {
        if (renderer != null) {
            renderer.resize(width, height);
        }
    }

    @Override
    public void dispose() {
        if (orbitSession != null) {
            orbitSession.dispose();
            orbitSession = null;
        }
        if (sandboxSession != null) {
            sandboxSession.close();
            sandboxSession = null;
        }
        if (vistaWorld != null) {
            vistaWorld.streamer.dispose();
        }
        if (session != null) {
            session.world.streamer.dispose();
            session.dispose();
        }
        if (content != null) {
            content.dispose();
        }
        if (renderer != null) {
            renderer.dispose();
        }
        if (audio != null) {
            audio.dispose();
        }
    }
}
