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
import com.codyedwin.aurora.sandbox.Resource;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipModule;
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
        TITLE, HOST_LOBBY, JOIN_LOBBY, DIRECT_CONNECT, JOINING, PLAYING, SHIPYARD, ORBIT, PAUSED, INVENTORY, DEAD, VICTORY
    }

    /** Vistas are camera + lighting presets; anything else is a gameplay script. */
    private static final String[] VISTAS = {"outpost", "title", "dawn_expanse", "cobalt_flats", "lake", "wreck", "monolith", "overview", "ship_check"};
    private static final String[] SCRIPTS = {"title", "menu", "hud", "combat", "scanner", "inventory", "pause", "victory", "death",
            "sandbox", "shipyard", "host", "join", "direct", "orbit", "orbit_combat"};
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
    private final OrbitTouchInput orbitTouch = new OrbitTouchInput();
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
    private static final String SANDBOX_SAVE_PATH = "saves/sandbox_slot1.txt";
    private boolean continueSaveAvailable;
    private float continueSaveTimer;
    private float sandboxStatusAge = 99f;
    private int shipyardLayer;
    private ShipModule shipyardSelected = ShipModule.COCKPIT;
    private ShipBlueprint shipyardBlueprint = new ShipBlueprint();
    private String shipyardStatus = "";
    private float pointerX, pointerY;
    private boolean chatDirtyPointer;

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

    @Override
    public void create() {
        shotPath = System.getProperty("starfall.shot", "");
        shotFrames = Integer.getInteger("starfall.frames", 6);
        vistaName = System.getProperty("starfall.view", "");
        scriptName = System.getProperty("starfall.script", "");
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
            vistaWorld = new SurfaceScene(1867, null);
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
        if (MouseDeltaProviders.androidProvider() != null) {
            hardwareInput.setMouseDeltaProvider(MouseDeltaProviders.androidProvider());
        }
        input = new CompositeInputSource(hardwareInput, session.touch);
        Gdx.input.setInputProcessor(new GameInputProcessor());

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
        session.restart();
        session.hud.clearFeed();
        resetGovernorToPreset();
        state = State.PLAYING;
        stateTime = 0f;
        touchChosen = false;
        chatTyping = false;
        chatBuffer = "";
        toolMode = 0;
        session.drawViewmodel = true;
        audio.startAmbience();
        applyCursorCapture(true);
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

    /** Launches into orbit with the local player's built ship (or the starter Aurora-7). */
    private void launchOrbit() {
        if (orbitSession != null) {
            orbitSession.dispose();
        }
        SharedOrbitLink link = null;
        ShipBlueprint bp;
        String code = "";
        if (sandboxSession != null) {
            sandboxSession.ensureOrbitShip();
            bp = sandboxSession.localShipBlueprint();
            code = sandboxSession.lobbyCode;
            link = sandboxSession;
            sandboxSession.setInOrbit(true);
        } else {
            bp = ShipBlueprint.starterShip();
        }
        orbitSession = new OrbitSession(renderer, content, audio, bp, code, link);
        orbitTouch.cancelAll();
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
        if (sandboxActive) {
            state = State.PLAYING;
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

    // ---- shipyard ----

    private void openShipyard() {
        if (!sandboxActive || sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        SandboxWorld.Ship s = sandboxSession.world.playerShip(sandboxSession.localPlayerId);
        if (s != null) {
            shipyardBlueprint = ShipBlueprint.deserialize(s.blueprint.serialize());
        } else {
            shipyardBlueprint = new ShipBlueprint();
            shipyardBlueprint.name = playerName(sandboxSession.world, sandboxSession.localPlayerId) + " Ship";
        }
        shipyardLayer = 0;
        shipyardSelected = shipyardBlueprint.at(0, 0, 0) == null ? ShipModule.COCKPIT : ShipModule.HULL;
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

    private void syncShipyardBlueprint() {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        SandboxWorld.Ship s = sandboxSession.world.playerShip(sandboxSession.localPlayerId);
        if (s != null) {
            String incoming = s.blueprint.serialize();
            if (!incoming.equals(shipyardBlueprint.serialize())) {
                shipyardBlueprint = ShipBlueprint.deserialize(incoming);
            }
        }
    }

    private void shipyardClick(boolean remove) {
        if (sandboxSession == null || sandboxSession.world == null) {
            return;
        }
        float w = Gdx.graphics.getBackBufferWidth();
        float h = Gdx.graphics.getBackBufferHeight();
        float s = h / 720f;
        int[] cell = ShipyardScreen.cellAt(pointerX, pointerY, w, h, s);
        if (cell == null) {
            return;
        }
        String cmd = remove ? "unbuild:" + cell[0] + "," + shipyardLayer + "," + cell[1]
                : "build:" + cell[0] + "," + shipyardLayer + "," + cell[1] + "," + shipyardSelected.name();
        boolean ok = sandboxSession.submitCommand(cmd);
        if (ok && sandboxSession.isHost) {
            syncShipyardBlueprint();
            shipyardStatus = "";
            boolean placed = !remove && shipyardBlueprint.at(cell[0], shipyardLayer, cell[1]) != null;
            if (!remove && !placed) {
                shipyardStatus = "Rejected: occupied cell, one cockpit limit or insufficient resources";
            }
        } else if (ok) {
            shipyardStatus = "Sent to host...";
        } else {
            shipyardStatus = remove ? "Nothing to remove in that cell" : "Rejected: need resources, host lock is on, or cell is blocked";
        }
        audio.play(SoundId.UI_CLICK, 0.4f, 1f);
    }

    // ---- scripted sandbox/lobby/orbit setups (deterministic, no sockets) ----

    private void setupSandboxScript(boolean shipyard) {
        closeNetworking();
        sandboxSession = new SandboxSession(null);
        sandboxSession.startLocal("Alex", true);
        SandboxWorld w = sandboxSession.world;
        w.join(2, "Blake");
        w.movePlayer(2, 7.2f, 6f, 19.6f, 205f, 4f);
        w.applyCommand(0, "spawn:cargo_container,5.2,6.0,16.4,24");
        w.applyCommand(0, "spawn:crystal_cluster,-2.6,6.0,17.2,0");
        w.applyCommand(0, "spawn:solar_array,8.6,6.0,13.0,-25");
        String[] cmds = {"build:0,0,0,COCKPIT", "build:0,0,1,HULL", "build:0,0,-1,ENGINE", "build:0,0,-2,ENGINE",
                "build:1,0,0,POWER", "build:-1,0,0,SHIELD", "build:1,0,-1,CANNON", "build:-1,0,-1,POWER",
                "build:0,1,0,HULL", "build:0,-1,0,CARGO", "build:0,0,2,THRUSTER"};
        for (String c : cmds) {
            w.applyCommand(0, c);
        }
        w.playerShip(0).blueprint.name = "Alex's Dart";
        sandboxSession.addChatLine("Blake: yo nice outpost", Palette.ACCENT[0], Palette.ACCENT[1], Palette.ACCENT[2]);
        sandboxSession.addChatLine("Alex: building a ship at the pad", Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2]);
        enterSandboxGameplay();
        sandboxSession.world = w;
        setSandboxStatus(shipyard ? "" : "Press B to open shipyard  |  G for toolgun  |  Enter chat");
        if (shipyard) {
            openShipyard();
            shipyardSelected = ShipModule.CANNON;
            float h = Gdx.graphics.getBackBufferHeight();
            float sc = h / 720f;
            pointerX = ShipyardScreen.gridX(Gdx.graphics.getBackBufferWidth(), sc) + (4 + 0.5f) * ShipyardScreen.cellPx(sc);
            pointerY = ShipyardScreen.gridY(h, sc) + (7 + 0.5f) * ShipyardScreen.cellPx(sc);
        }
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
        session.restart();
        // Fresh run: restore the full preset render scale and clear governor history.
        governor.reset(renderer.quality().renderScale);
        renderer.setRenderScale(governor.currentScale());
        state = State.PLAYING;
        stateTime = 0f;
        touchChosen = false;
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

    /** CONTINUE SANDBOX: resumes the saved world locally as host with the player back at the pad. */
    private void continueSandboxFromSave() {
        String text = readSandboxSave();
        if (text == null) {
            continueSaveAvailable = false;
            return;
        }
        try {
            SandboxWorld loaded = SandboxWorld.load(text).prepareForHost("Pathfinder");
            closeNetworking();
            sandboxSession = new SandboxSession(null);
            sandboxSession.startLocal("Pathfinder", loaded.creative);
            sandboxSession.world = loaded;
            sandboxSession.localPlayerId = 0;
            enterSandboxGameplay();
            setSandboxStatus("Continued from " + SANDBOX_SAVE_PATH + " - press B for the shipyard, G for the toolgun");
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
            SandboxWorld loaded = SandboxWorld.load(text).prepareForHost("Pathfinder");
            sandboxSession.world = loaded;
            sandboxSession.localPlayerId = 0;
            hostCreative = loaded.creative;
            sandboxSession.creative = hostCreative;
            lobbyStatus = "Loaded " + SANDBOX_SAVE_PATH + " - " + loaded.players().size() + " crew, "
                    + loaded.ships().size() + " ships";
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

        private void click() {
            audio.play(SoundId.UI_CLICK, 0.7f, 1f);
        }

        private void hover() {
            audio.play(SoundId.UI_HOVER, 0.55f, 1f);
        }

        @Override
        public boolean keyDown(int keycode) {
            if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                onBackOrEscape();
                return true;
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
            if (state == State.SHIPYARD) {
                hideSoftKeyboard();
                int digit = -1;
                if (keycode >= Input.Keys.NUM_1 && keycode <= Input.Keys.NUM_9) {
                    digit = keycode - Input.Keys.NUM_1;
                } else if (keycode >= Input.Keys.NUMPAD_1 && keycode <= Input.Keys.NUMPAD_9) {
                    digit = keycode - Input.Keys.NUMPAD_1;
                }
                if (digit >= 0 && digit < ShipModule.values().length) {
                    shipyardSelected = ShipModule.values()[digit];
                    shipyardStatus = "Selected " + shipyardSelected.displayName;
                    hover();
                    return true;
                }
                if (keycode == Input.Keys.Q) {
                    shipyardLayer = Math.max(-4, shipyardLayer - 1);
                    return true;
                }
                if (keycode == Input.Keys.E) {
                    shipyardLayer = Math.min(4, shipyardLayer + 1);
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
                    if (keycode == Input.Keys.G) {
                        cycleTool();
                        return true;
                    }
                    if (keycode == Input.Keys.R && toolMode == 1) {
                        cycleToolProp();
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
                if (pauseSelection == Screens.PAUSE_GRAPHICS
                        && (keycode == Input.Keys.LEFT || keycode == Input.Keys.A || keycode == Input.Keys.RIGHT || keycode == Input.Keys.D)) {
                    boolean back = keycode == Input.Keys.LEFT || keycode == Input.Keys.A;
                    cycleGraphics(back ? -1 : 1);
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
            MouseDeltaProviders.markMouseActivity();
            pointerX = screenX;
            pointerY = screenY;
            float w = Gdx.graphics.getBackBufferWidth();
            float h = Gdx.graphics.getBackBufferHeight();
            float s = h / 720f;
            if (state == State.ORBIT && (isAndroid() || pointer > 0)) {
                orbitTouch.layout(w, h, s);
                if (orbitTouch.touchDown(pointer, screenX, screenY)) {
                    touchChosen = true;
                    return true;
                }
                return true;
            }
            if (isAndroid() && pointer == 0 && !MouseDeltaProviders.mouseActiveWithin(0.6) && !(Gdx.input.isButtonPressed(Input.Buttons.LEFT) && desktopCursorCaptured)) {
                if (!hardwareMouseRecentlyUsed()) {
                    touchChosen = true;
                    if (state == State.PLAYING) {
                        session.touch.touchDown(pointer, screenX, screenY);
                        return true;
                    }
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
                case SHIPYARD -> {
                    shipyardClick(button == Input.Buttons.RIGHT);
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
            if (state == State.SHIPYARD) {
                return true;
            }
            if (state == State.ORBIT) {
                if (isAndroid() || orbitTouch.isTouched(pointer)) {
                    orbitTouch.touchDragged(pointer, screenX, screenY);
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
                if (isAndroid() || orbitTouch.isTouched(pointer)) {
                    orbitTouch.touchUp(pointer);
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
            if (state == State.SHIPYARD) {
                int n = ShipModule.values().length;
                int idx = (shipyardSelected.ordinal() + (amountY > 0 ? 1 : n - 1)) % n;
                shipyardSelected = ShipModule.values()[idx];
                shipyardStatus = "Selected " + shipyardSelected.displayName;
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
            Resource.Pool pool = sandboxSession != null && sandboxSession.world != null
                    ? sandboxSession.world.players().get(sandboxSession.localPlayerId) != null
                    ? sandboxSession.world.players().get(sandboxSession.localPlayerId).resources : null : null;
            boolean creative = sandboxSession != null && sandboxSession.world != null && sandboxSession.world.creative;
            ShipyardScreen.draw(session.ui(), session.boldFont(), session.font(), w, h, s, shipyardBlueprint, pool, creative,
                    shipyardLayer, shipyardSelected, shipyardBlueprint.validate(), shipyardStatus, pointerX, pointerY, true);
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.PLAYING && sandboxActive) {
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
            Screens.drawPause(session.ui(), session.boldFont(), session.font(), w, h, s, pauseSelection, graphicsLabel());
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
            case SHIPYARD -> {
                if (sandboxActive && sandboxSession != null) {
                    sandboxSession.tick(dt, null, session.world);
                }
                syncShipyardBlueprint();
                renderGameplay(0f, w, h, true);
                Resource.Pool pool = sandboxSession != null && sandboxSession.world != null
                        ? sandboxSession.world.players().get(sandboxSession.localPlayerId) != null
                        ? sandboxSession.world.players().get(sandboxSession.localPlayerId).resources : null : null;
                boolean creative = sandboxSession != null && sandboxSession.world != null && sandboxSession.world.creative;
                session.beginUi(w, h);
                ShipyardScreen.draw(session.ui(), session.boldFont(), session.font(), w, h, s, shipyardBlueprint, pool, creative,
                        shipyardLayer, shipyardSelected, shipyardBlueprint.validate(), shipyardStatus, pointerX, pointerY, true);
                session.endUi();
            }
            case ORBIT -> {
                if (orbitSession == null) {
                    state = State.TITLE;
                    return;
                }
                compositeState.endFrame();
                orbitTouch.layout(w, h, s);
                // Hardware keyboard/mouse stay primary; the orbit touch overlay adds its steering
                // look deltas and button holds on top so both schemes can be used interchangeably.
                hardwareInput.poll(compositeState, dt);
                orbitTouch.poll(compositeState, dt);
                inputState.usingMouse = compositeState.usingMouse;
                inputState.usingTouch = compositeState.usingTouch;
                orbitSession.update(dt, compositeState);
                if (sandboxActive && sandboxSession != null) {
                    sandboxSession.tick(dt, null, session.world);
                }
                updatePerformanceGovernor(rawDt);
                if (orbitSession.sim.dockRequested) {
                    leaveOrbit("Docked at Helios Outpost");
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
                orbitSession.endUi();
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
    private void pollInputAndStep(float dt) {
        long t0 = System.nanoTime();
        // compositeState keeps held state across frames; only one-shot edges/look deltas are cleared.
        compositeState.endFrame();
        input.poll(compositeState, dt);
        inputState.usingMouse = compositeState.usingMouse;
        inputState.usingTouch = compositeState.usingTouch;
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
            }
        }
        perfUpdateNs += System.nanoTime() - t0;
    }

    private void renderGameplay(float simDt, int w, int h, boolean populate) {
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
            Screens.drawPause(session.ui(), session.boldFont(), session.font(), w, h, s, pauseSelection, graphicsLabel());
        } else if (state == State.PLAYING) {
            session.drawHud(touchVisible);
        } else if (state == State.INVENTORY) {
            Screens.drawInventory(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
        } else if (state == State.DEAD) {
            Screens.drawDeath(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
        } else if (state == State.VICTORY) {
            Screens.drawVictory(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
        } else if (state == State.SHIPYARD) {
            // Rendered by the SHIPYARD branch (own overlay pass); nothing extra here.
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
        sandboxHud.render(session.ui(), session.font(), session.boldFont(), w, h, s, stateTime, sandboxSession.world,
                sandboxSession.localPlayerId, session.sim, code, sandboxSession.isHost, sandboxSession.relayOnline,
                tool, toast, sandboxSession.chat(), proj, chatTyping, chatBuffer, session.sim.damageFlash);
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
