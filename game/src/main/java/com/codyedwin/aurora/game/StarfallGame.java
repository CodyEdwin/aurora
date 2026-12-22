package com.codyedwin.aurora.game;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.GL20;
import com.codyedwin.aurora.audio.AudioSystem;
import com.codyedwin.aurora.gameplay.enemy.Enemy;
import com.codyedwin.aurora.gameplay.input.CompositeInputSource;
import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.GdxInputSource;
import com.codyedwin.aurora.gameplay.input.InputBindings;
import com.codyedwin.aurora.gameplay.input.InputSource;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.gameplay.input.MouseDeltaProviders;
import com.codyedwin.aurora.gameplay.rpg.ItemType;
import com.codyedwin.aurora.gameplay.rpg.SaveCodec;
import com.codyedwin.aurora.gameplay.sim.SurfaceSimulation;
import com.codyedwin.aurora.render.FrameStats;
import com.codyedwin.aurora.render.PerformanceGovernor;
import com.codyedwin.aurora.render.QualitySettings;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.render.Renderer;
import com.codyedwin.aurora.render.Screenshot;
import com.codyedwin.aurora.ui.Palette;
import com.codyedwin.aurora.ui.Screens;
import java.nio.file.Path;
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
        TITLE, PLAYING, PAUSED, INVENTORY, DEAD, VICTORY
    }

    /** Vistas are camera + lighting presets; anything else is a gameplay script. */
    private static final String[] VISTAS = {"outpost", "title", "dawn_expanse", "cobalt_flats", "lake", "wreck", "monolith", "overview", "ship_check"};
    private static final String[] SCRIPTS = {"title", "hud", "combat", "scanner", "inventory", "pause", "victory", "death"};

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
            case "title" -> {
                state = State.TITLE;
                audio.startAmbience();
            }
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
        boolean playing = next == State.PLAYING;
        applyCursorCapture(playing);
        if (hardwareInput != null) {
            hardwareInput.setEnabled(playing);
            hardwareInput.setLookActive(playing);
        }
        if (!playing && session != null) {
            session.touch.cancelAll();
            inputState.reset();
        }
        if (next != State.PLAYING && session != null) {
            audio.stopLoop(com.codyedwin.aurora.audio.SoundId.MINE_BEAM);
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
            case Screens.PAUSE_QUIT -> {
                setState(State.TITLE);
                audio.startAmbience();
            }
            default -> {
            }
        }
    }

    private void onBackOrEscape() {
        switch (state) {
            case PLAYING -> setState(State.PAUSED);
            case PAUSED -> setState(State.PLAYING);
            case INVENTORY -> setState(State.PLAYING);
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
            case TITLE -> startNewGame();
            case PAUSED -> activatePauseItem(pauseSelection);
            case DEAD -> startNewGame();
            case VICTORY -> {
                session.sim.acknowledgeVictory();
                setState(State.PLAYING);
            }
            default -> {
            }
        }
    }

    /** Input processor for touch forwarding (Android) and pointer-driven menus. */
    private final class GameInputProcessor extends InputAdapter {
        private float lastTouchX, lastTouchY;
        private float pointerDownY;

        @Override
        public boolean keyDown(int keycode) {
            if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                onBackOrEscape();
                return true;
            }
            if (state == State.PLAYING) {
                if (keycode == Input.Keys.TAB) {
                    setState(State.INVENTORY);
                    return true;
                }
                return false;
            }
            if (state == State.TITLE && (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE)) {
                onConfirm();
                return true;
            }
            if (state == State.PAUSED) {
                if (keycode == Input.Keys.W || keycode == Input.Keys.UP) {
                    pauseSelection = (pauseSelection + Screens.PAUSE_ITEMS.length - 1) % Screens.PAUSE_ITEMS.length;
                    audio.play(com.codyedwin.aurora.audio.SoundId.UI_HOVER, 0.6f, 1f);
                    return true;
                }
                if (keycode == Input.Keys.S || keycode == Input.Keys.DOWN) {
                    pauseSelection = (pauseSelection + 1) % Screens.PAUSE_ITEMS.length;
                    audio.play(com.codyedwin.aurora.audio.SoundId.UI_HOVER, 0.6f, 1f);
                    return true;
                }
                if (pauseSelection == Screens.PAUSE_GRAPHICS
                        && (keycode == Input.Keys.LEFT || keycode == Input.Keys.A || keycode == Input.Keys.RIGHT || keycode == Input.Keys.D)) {
                    boolean back = keycode == Input.Keys.LEFT || keycode == Input.Keys.A;
                    cycleGraphics(back ? -1 : 1);
                    return true;
                }
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) {
                    audio.play(com.codyedwin.aurora.audio.SoundId.UI_CLICK, 0.7f, 1f);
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
        public boolean touchDown(int screenX, int screenY, int pointer, int button) {
            MouseDeltaProviders.markMouseActivity();
            if (isAndroid() && pointer == 0 && !MouseDeltaProviders.mouseActiveWithin(0.6) && !(Gdx.input.isButtonPressed(Input.Buttons.LEFT) && desktopCursorCaptured)) {
                // Fresh finger touch: hand it to the touch overlay unless a hardware mouse is actively driving.
                if (!hardwareMouseRecentlyUsed()) {
                    touchChosen = true;
                    if (state == State.PLAYING) {
                        session.touch.touchDown(pointer, screenX, screenY);
                        return true;
                    }
                }
            }
            if (state == State.PAUSED) {
                float s = Gdx.graphics.getBackBufferHeight() / 720f;
                int hit = Screens.menuItemAt(screenX, screenY, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight(), s, Screens.PAUSE_ITEMS.length);
                if (hit >= 0) {
                    pauseSelection = hit;
                    audio.play(com.codyedwin.aurora.audio.SoundId.UI_CLICK, 0.7f, 1f);
                    onConfirm();
                    return true;
                }
            } else if (state == State.TITLE || state == State.DEAD || state == State.VICTORY) {
                audio.play(com.codyedwin.aurora.audio.SoundId.UI_CLICK, 0.7f, 1f);
                onConfirm();
                return true;
            } else if (state == State.PLAYING) {
                pointerDownY = screenY;
                // Clicking the game view on desktop re-captures the cursor; on Android it is a fire click.
                if (!isAndroid() && !desktopCursorCaptured) {
                    applyCursorCapture(true);
                }
            }
            return false;
        }

        private boolean hardwareMouseRecentlyUsed() {
            // If the captured hardware mouse produced look deltas in the last few frames, ignore
            // touch-down events that are actually mouse clicks.
            return MouseDeltaProviders.mouseActiveWithin(0.25) || (hardwareInput != null && inputState.usingMouse && !inputState.usingTouch);
        }

        @Override
        public boolean touchDragged(int screenX, int screenY, int pointer) {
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
            if (isAndroid() && touchChosen) {
                session.touch.touchUp(pointer);
                return true;
            }
            return false;
        }

        @Override
        public boolean mouseMoved(int screenX, int screenY) {
            MouseDeltaProviders.markMouseActivity();
            if (state == State.PAUSED) {
                float s = Gdx.graphics.getBackBufferHeight() / 720f;
                int hit = Screens.menuItemAt(screenX, screenY, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight(), s, Screens.PAUSE_ITEMS.length);
                if (hit >= 0 && hit != pauseSelection) {
                    pauseSelection = hit;
                    audio.play(com.codyedwin.aurora.audio.SoundId.UI_HOVER, 0.5f, 1f);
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
            return false;
        }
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

    /** Scripted harness frame: sim is frozen (tiny dt keeps FX/hit markers alive), frames stay deterministic. */
    private void renderScriptFrame(float dt, int w, int h) {
        float tiny = 1f / 600f;
        if (state == State.TITLE) {
            Vistas.apply("title", scene, session.world);
            session.world.populate(content, scene, tiny);
            renderer.render(scene, tiny);
            session.beginUi(w, h);
            Screens.drawTitle(session.ui(), session.boldFont(), session.font(), w, h, h / 720f, stateTime + tiny, true);
            session.endUi();
            stateTime += tiny;
            return;
        }
        if (state == State.PLAYING || state == State.PAUSED || state == State.INVENTORY) {
            session.update(tiny, idleInput);
            lastScriptedInputReset();
        }
        session.bindProjection(scene);
        if (state != State.DEAD) {
            session.populateScene(scene, tiny);
        } else {
            session.populateScene(scene, tiny);
        }
        renderer.render(scene, tiny);
        float s = h / 720f;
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
                Vistas.apply("title", scene, session.world);
                session.world.populate(content, scene, dt);
                renderer.render(scene, dt);
                session.beginUi(w, h);
                Screens.drawTitle(session.ui(), session.boldFont(), session.font(), w, h, s, stateTime, true);
                session.endUi();
            }
            case PLAYING -> {
                // Poll devices, run simulation + feedback, draw world + HUD.
                pollInputAndStep(dt);
                updatePerformanceGovernor(rawDt);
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
                renderGameplay(dt, w, h, true);
                drawUiOverlay(w, h, s);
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
        session.update(dt, compositeState);
        if (statusMessageAge > 4f) {
            statusMessage = "";
        }
        perfUpdateNs += System.nanoTime() - t0;
    }

    private void renderGameplay(float simDt, int w, int h, boolean populate) {
        long t0 = System.nanoTime();
        scene.beginFrame();
        if (populate) {
            session.populateScene(scene, simDt);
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

    private void drawUiOverlay(int w, int h, float s) {
        session.beginUi(w, h);
        boolean touchVisible = touchChosen || (session.touch.isVisible());
        switch (state) {
            case PLAYING -> session.drawHud(touchVisible);
            case PAUSED -> {
                session.drawHud(false);
                Screens.drawPause(session.ui(), session.boldFont(), session.font(), w, h, s, pauseSelection, graphicsLabel());
            }
            case INVENTORY -> Screens.drawInventory(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
            case DEAD -> Screens.drawDeath(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
            case VICTORY -> Screens.drawVictory(session.ui(), session.boldFont(), session.font(), w, h, s, session.sim);
            default -> {
            }
        }
        if (!statusMessage.isEmpty() && state == State.PLAYING) {
            session.boldFont().drawCentered(session.ui(), statusMessage, w * 0.5f, 120f * s, 0.42f * s,
                    1f - Math.min(1f, Math.max(0f, (statusMessageAge - 3f) / 1f)), 0.86f, 0.5f, 0.9f);
        }
        session.endUi();
    }

    @Override
    public void resize(int width, int height) {
        if (renderer != null) {
            renderer.resize(width, height);
        }
    }

    @Override
    public void dispose() {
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
