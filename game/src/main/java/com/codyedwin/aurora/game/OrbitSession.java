package com.codyedwin.aurora.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import com.codyedwin.aurora.audio.AudioSystem;
import com.codyedwin.aurora.audio.SoundId;
import com.codyedwin.aurora.core.math.Easing;
import com.codyedwin.aurora.gameplay.input.GameAction;
import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.gameplay.input.OrbitTouchInput;
import com.codyedwin.aurora.gameplay.orbit.OrbitEvent;
import com.codyedwin.aurora.gameplay.orbit.OrbitSimulation;
import com.codyedwin.aurora.gameplay.orbit.OrbitTarget;
import com.codyedwin.aurora.render.Camera;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.render.Renderer;
import com.codyedwin.aurora.sandbox.InteriorWalker;
import com.codyedwin.aurora.sandbox.Planet;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipInteriorLayout;
import com.codyedwin.aurora.sandbox.ShipLoot;
import com.codyedwin.aurora.sandbox.ShipModule;
import com.codyedwin.aurora.sandbox.ShipPower;
import com.codyedwin.aurora.sandbox.TradeOffer;
import com.codyedwin.aurora.sandbox.Traffic;
import com.codyedwin.aurora.ui.CommsScreen;
import com.codyedwin.aurora.ui.FontAtlas;
import com.codyedwin.aurora.ui.OrbitHud;
import com.codyedwin.aurora.ui.Palette;
import com.codyedwin.aurora.ui.StarMapScreen;
import com.codyedwin.aurora.ui.UiBatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Presentation + controller for Vesper Orbit: owns an {@link OrbitSimulation} flown with the player's
 * built ship, a smoothed third-person chase camera / first-person cockpit, FX, audio routing and
 * the {@link OrbitHud}. v0.7 adds the walk-around interior (first-person deck + crew), docking with
 * player/NPC ships (board/trade/commandeer), multi-crew gunner fire and reactor power allocation.
 */
public final class OrbitSession implements Disposable {
    private static final int MAX_FX = 420;
    private static final float INTERIOR_PUBLISH_INTERVAL = 0.08f;
    private static final float POWER_PENDING_TIMEOUT = 0.9f;

    private static final class Fx {
        float x, y, z, vx, vy, vz, life, maxLife, size, r, g, b, a;
        boolean additive = true;
    }

    /** One dockable contact in orbit (another player's ship or an NPC vessel). */
    private static final class DockCand {
        int kind; // 1 = player ship, 2 = NPC
        int ownerId = -1;
        int npcId = -1;
        String key = "";
        String title = "";
        String pilotName = "";
        String blueprintName = "";
        int crewCount = 1;
        float x, y, z;
        float dist;
        boolean trader;
        boolean captured;
        float hp, maxHp;
    }

    public final OrbitSimulation sim;
    private final OrbitScene sceneBuilder;
    private final InteriorScene interiorScene;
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
    private final List<SharedOrbitLink.NpcView> npcViews = new ArrayList<>();
    /** Optional touch overlay source (Android); drawn over the HUD while visible. */
    private OrbitTouchInput touchInput;
    /** Smoothed copies of the replicated remote ships (host snapshots arrive at ~10 Hz). */
    private final java.util.Map<Integer, SharedOrbitLink.RemoteShip> smoothedRemote = new java.util.LinkedHashMap<>();
    private final List<SharedOrbitLink.RemoteShip> visibleRemote = new ArrayList<>();
    private float poseUploadTimer;
    private final List<Fx> fx = new ArrayList<>();
    private final Random fxRnd = new Random(0xB0A7L);

    // ---- v0.7 Living Ship state ----
    private final ShipInteriorLayout ownLayout;
    private final InteriorWalker walker;
    private boolean interiorMode;
    /** v1.0: nearest unopened loot container inside the walked ship, or null. */
    private ShipLoot.ContainerKind nearLoot;
    /** User look-sensitivity multiplier for interior touch-drag look (1.0 = default). */
    private float touchLookSensitivity = 1f;
    private boolean wasAboardOther;
    private float interiorPublishTimer;
    private SharedOrbitLink.LocalState localState;
    private ShipInteriorLayout aboardLayout;
    private int aboardLayoutShipId = Integer.MIN_VALUE;
    private final OrbitHud.InteriorHudState interiorHud = new OrbitHud.InteriorHudState();
    private final List<InteriorScene.CrewAvatar> avatarScratch = new ArrayList<>();
    private DockCand nearestCand;
    private DockCand openCand;
    private boolean dockPanelOpen;
    private boolean dockPassengerPanel;
    private final OrbitHud.DockPanelState dockState = new OrbitHud.DockPanelState();
    private int selectedOffer;
    private String dockStatus = "";
    private float statusTimer;
    private float interiorCrewRefreshTimer;
    private int selectedPowerChannel;
    private ShipPower pendingPower;
    private String lastWorldPower = "";
    private float powerPendingTimer;
    private float gunnerLocalCooldown;
    private final Matrix4 walkPose = new Matrix4();
    private final Matrix4 walkShipRot = new Matrix4();
    private final Matrix4 walkLocalRot = new Matrix4();
    private final Vector3 walkDir = new Vector3();

    // ---- v1.1 Living Frontier: ambient lane traffic & comms ----
    private static final class TrafficView {
        Traffic.Contact contact;
        float x, y, z, yawDeg;
    }

    private final CommsScreen.State commsState = new CommsScreen.State();
    private boolean commsOpen;
    private final List<Traffic.Contact> trafficContacts = new ArrayList<>();
    private final List<TrafficView> trafficViews = new ArrayList<>();
    private int trafficLocationKey = Integer.MIN_VALUE;

    // ---- v0.8 Procedural Frontier: star map, grav travel, asteroid mining ----
    private final StarMapScreen.State starMapState = new StarMapScreen.State();
    private boolean starMapOpen;
    private final List<SharedOrbitLink.AsteroidView> beltView = new ArrayList<>();
    private int mineTargetId = -1;
    private String spotStatus = "";
    private float spotStatusTimer;
    /** v0.9: set by the CAREER HUD button; StarfallGame opens the career overlay and clears it. */
    public boolean careerOpenRequested;
    /** v1.0: set when the tappable GUIDE button is pressed; StarfallGame opens the overlay. */
    public boolean guideOpenRequested;
    private float miningBeamTimer;
    private int miningBeamId = -1;
    private float beamFxTimer;
    private float beltRefreshTimer;
    private boolean destinationSynced;
    private boolean spotError;
    private final InputState neutralInput = new InputState();
    private final Vector3 beamTmp = new Vector3();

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
     *             ships, shared raider/NPC targets, crew/interior replication, docking and power sync.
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
        this.interiorScene = new InteriorScene(content);
        this.ownLayout = ShipInteriorLayout.fromBlueprint(sim.blueprint);
        this.walker = new InteriorWalker(ownLayout);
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

    /** True while first-person walking inside a ship interior. */
    public boolean isInteriorMode() {
        return interiorMode;
    }

    public boolean isDockPanelOpen() {
        return dockPanelOpen;
    }

    public OrbitHud.DockPanelState dockState() {
        return dockState;
    }

    public int selectedPowerChannel() {
        return selectedPowerChannel;
    }

    public int sharedActiveShipId() {
        return localState == null ? 0 : localState.activeShipId;
    }

    /** True when the host world says the local player is a passenger/gunner aboard another vessel. */
    public boolean isAboardOther() {
        return link != null && localState != null && localState.aboardShipId != 0 && !localState.aboardOwn
                && localState.aboardBlueprint != null;
    }

    // ------------------------------------------------------------------ interior / power / dock controls

    /**
     * F key / tappable button: leaves the pilot seat to walk the interior (from chase or cockpit),
     * returns to the seat when walking your own ship, or toggles the gunner seat at its console
     * when aboard someone else's ship.
     */
    public void toggleInterior() {
        if (link != null && localState == null) {
            localState = link.localState();
        }
        if (isAboardOther()) {
            if (interiorMode) {
                ShipInteriorLayout.Station st = walker.nearestStation(2.0f);
                if (st != null && st.kind == ShipInteriorLayout.StationKind.GUNNER_SEAT) {
                    link.requestSitGunner();
                    audio.play(SoundId.UI_CLICK, 0.6f, localState != null && localState.seat == SandboxWorld.Seat.GUNNER ? 0.92f : 1.1f);
                }
            }
            return;
        }
        if (dockPanelOpen) {
            return;
        }
        interiorMode = !interiorMode;
        sim.interior = interiorMode;
        if (interiorMode) {
            walker.reset(ownLayout);
            interiorPublishTimer = INTERIOR_PUBLISH_INTERVAL;
            if (link != null) {
                link.publishInterior(walker.x, walker.z, walker.yawDeg, walker.pitchDeg);
            }
            audio.play(SoundId.UI_CLICK, 0.55f, 1.06f);
        } else {
            walker.placeAtPilotSeat();
            if (link != null) {
                link.requestPilotSeat();
            }
            snapCamera();
            audio.play(SoundId.UI_CLICK, 0.55f, 0.92f);
        }
    }

    public void selectPowerChannel(int channel) {
        selectedPowerChannel = Math.max(0, Math.min(3, channel));
        hud.selectedPowerChannel = selectedPowerChannel;
    }

    public void cyclePowerChannel() {
        selectPowerChannel((selectedPowerChannel + 1) % 4);
    }

    /**
     * Adjusts one reactor channel and publishes the allocation to the host (or applies locally in
     * standalone orbit). Returns true when the allocation changed locally.
     */
    public boolean adjustPower(int channel, int delta) {
        if (isAboardOther() || interiorMode) {
            return false;
        }
        ShipPower.Channel ch = ShipPower.Channel.values()[Math.max(0, Math.min(3, channel))];
        ShipPower desired = sim.power.copy();
        if (!desired.adjust(ch, delta)) {
            return false;
        }
        sim.setPower(desired);
        if (link != null) {
            link.publishPower(desired);
            pendingPower = desired;
            powerPendingTimer = 0f;
        }
        audio.play(SoundId.UI_CLICK, 0.4f, delta > 0 ? 1.12f : 0.9f);
        return true;
    }

    /** Accepts a mouse/touch click anywhere on the orbit UI; returns true when consumed. */
    public boolean handleUiClick(float mx, float my, float w, float h, float s) {
        if (commsOpen) {
            updateCommsState();
            int hit = CommsScreen.hitTest(mx, my, w, h, s, commsState);
            if (hit >= CommsScreen.HIT_ROW_BASE && hit < CommsScreen.HIT_ROW_BASE + commsState.rows.size()) {
                commsSelect(hit - CommsScreen.HIT_ROW_BASE);
            } else if (hit == CommsScreen.HIT_ACTION) {
                commsAction(false);
            } else if (hit == CommsScreen.HIT_ALT) {
                commsAction(true);
            } else if (hit == CommsScreen.HIT_CLOSE) {
                commsOpen = false;
                audio.play(SoundId.UI_CLICK, 0.5f, 0.9f);
            }
            return true;
        }
        if (OrbitHud.commsButtonAt(mx, my, w, h, s)) {
            toggleComms();
            return true;
        }
        if (OrbitHud.guideButtonAt(mx, my, w, h, s)) {
            guideOpenRequested = true;
            return true;
        }
        if (OrbitHud.careerButtonAt(mx, my, w, h, s)) {
            careerOpenRequested = true;
            return true;
        }
        if (OrbitHud.starMapButtonAt(mx, my, w, h, s)) {
            toggleStarMap();
            return true;
        }
        if (starMapOpen) {
            updateStarMapState();
            int hit = StarMapScreen.hitTest(mx, my, w, h, s, starMapState);
            if (hit >= StarMapScreen.HIT_SYSTEM_BASE && hit < StarMapScreen.HIT_BODY_BASE) {
                selectStarMapSystem(hit - StarMapScreen.HIT_SYSTEM_BASE);
            } else if (hit >= StarMapScreen.HIT_BODY_BASE && hit < StarMapScreen.HIT_BODY_BASE + 16) {
                selectStarMapPlanet(hit - StarMapScreen.HIT_BODY_BASE);
            } else if (hit == StarMapScreen.HIT_JUMP) {
                starMapJump();
            } else if (hit == StarMapScreen.HIT_CLOSE) {
                starMapOpen = false;
                audio.play(SoundId.UI_CLICK, 0.5f, 0.9f);
            }
            return true;
        }
        if (dockPanelOpen) {
            int code = OrbitHud.dockHit(mx, my, w, h, s, dockState);
            if (code != OrbitHud.HIT_NONE) {
                dockAction(code);
                return true;
            }
            float[] p = OrbitHud.dockPanelRect(w, h, s);
            return mx >= p[0] && mx <= p[0] + p[2] && my >= p[1] && my <= p[1] + p[3];
        }
        if (OrbitHud.interiorButtonAt(mx, my, w, h, s)) {
            if (interiorMode) {
                if (isAboardOther()) {
                    ShipInteriorLayout.Station st = walker.nearestStation(2.0f);
                    if (st != null && st.kind == ShipInteriorLayout.StationKind.GUNNER_SEAT) {
                        toggleInterior();
                    } else if (link != null) {
                        leaveAboardShip();
                    }
                } else {
                    toggleInterior();
                }
            } else {
                toggleInterior();
            }
            return true;
        }
        if (interiorMode && nearLoot != null) {
            float[] pr = OrbitHud.interiorPromptRect(w, h, s);
            if (mx >= pr[0] && mx <= pr[0] + pr[2] && my >= pr[1] && my <= pr[1] + pr[3]) {
                requestLootNow();
                return true;
            }
        }
        if (!interiorMode) {
            OrbitHud.PowerHit hit = OrbitHud.powerHit(mx, my, w, h, s, cockpitView);
            if (hit != null) {
                if (hit.delta() == 0) {
                    selectPowerChannel(hit.channel());
                } else {
                    selectPowerChannel(hit.channel());
                    adjustPower(hit.channel(), hit.delta());
                }
                return true;
            }
        }
        return false;
    }

    /** Keyboard shortcuts routed from the game's input processor while in ORBIT. */
    public boolean handleKey(int keycode) {
        if (commsOpen) {
            switch (keycode) {
                case com.badlogic.gdx.Input.Keys.UP, com.badlogic.gdx.Input.Keys.W -> commsSelect(commsState.selected - 1);
                case com.badlogic.gdx.Input.Keys.DOWN, com.badlogic.gdx.Input.Keys.S -> commsSelect(commsState.selected + 1);
                case com.badlogic.gdx.Input.Keys.ENTER, com.badlogic.gdx.Input.Keys.SPACE, com.badlogic.gdx.Input.Keys.E,
                     com.badlogic.gdx.Input.Keys.NUMPAD_ENTER -> commsAction(false);
                case com.badlogic.gdx.Input.Keys.NUM_2, com.badlogic.gdx.Input.Keys.D -> commsAction(true);
                case com.badlogic.gdx.Input.Keys.ESCAPE, com.badlogic.gdx.Input.Keys.BACK, com.badlogic.gdx.Input.Keys.H -> {
                    commsOpen = false;
                    audio.play(SoundId.UI_CLICK, 0.5f, 0.9f);
                }
                default -> {
                }
            }
            return true;
        }
        if (keycode == com.badlogic.gdx.Input.Keys.M) {
            toggleStarMap();
            return true;
        }
        if (starMapOpen) {
            switch (keycode) {
                case com.badlogic.gdx.Input.Keys.UP, com.badlogic.gdx.Input.Keys.W ->
                        selectStarMapSystem(starMapState.selectedSystem - 1);
                case com.badlogic.gdx.Input.Keys.DOWN, com.badlogic.gdx.Input.Keys.S ->
                        selectStarMapSystem(starMapState.selectedSystem + 1);
                case com.badlogic.gdx.Input.Keys.LEFT, com.badlogic.gdx.Input.Keys.A ->
                        selectStarMapPlanet(starMapState.selectedPlanet - 1);
                case com.badlogic.gdx.Input.Keys.RIGHT, com.badlogic.gdx.Input.Keys.D ->
                        selectStarMapPlanet(starMapState.selectedPlanet + 1);
                case com.badlogic.gdx.Input.Keys.ENTER, com.badlogic.gdx.Input.Keys.NUMPAD_ENTER, com.badlogic.gdx.Input.Keys.J ->
                        starMapJump();
                case com.badlogic.gdx.Input.Keys.ESCAPE, com.badlogic.gdx.Input.Keys.BACK -> {
                    starMapOpen = false;
                    audio.play(SoundId.UI_CLICK, 0.5f, 0.9f);
                }
                default -> {
                }
            }
            return true;
        }
        if (keycode == com.badlogic.gdx.Input.Keys.H) {
            toggleComms();
            return true;
        }
        if (keycode == com.badlogic.gdx.Input.Keys.X) {
            if (!interiorMode && !isAboardOther()) {
                requestMineNow();
                return true;
            }
            return false;
        }
        if (keycode == com.badlogic.gdx.Input.Keys.F) {
            toggleInterior();
            return true;
        }
        if (isAboardOther() && interiorMode && keycode == com.badlogic.gdx.Input.Keys.L) {
            leaveAboardShip();
            return true;
        }
        if (dockPanelOpen) {
            switch (keycode) {
                case com.badlogic.gdx.Input.Keys.B -> {
                    dockAction(OrbitHud.HIT_BOARD);
                    return true;
                }
                case com.badlogic.gdx.Input.Keys.T -> {
                    dockAction(OrbitHud.HIT_TRADE);
                    return true;
                }
                case com.badlogic.gdx.Input.Keys.C -> {
                    dockAction(OrbitHud.HIT_COMMANDEER);
                    return true;
                }
                case com.badlogic.gdx.Input.Keys.I -> {
                    dockAction(OrbitHud.HIT_INVITE);
                    return true;
                }
                case com.badlogic.gdx.Input.Keys.L -> {
                    dockAction(OrbitHud.HIT_LEAVE);
                    return true;
                }
                default -> {
                }
            }
        }
        if (interiorMode) {
            return false;
        }
        switch (keycode) {
            case com.badlogic.gdx.Input.Keys.NUM_1 -> {
                selectPowerChannel(0);
                return true;
            }
            case com.badlogic.gdx.Input.Keys.NUM_2 -> {
                selectPowerChannel(1);
                return true;
            }
            case com.badlogic.gdx.Input.Keys.NUM_3 -> {
                selectPowerChannel(2);
                return true;
            }
            case com.badlogic.gdx.Input.Keys.NUM_4 -> {
                selectPowerChannel(3);
                return true;
            }
            case com.badlogic.gdx.Input.Keys.TAB -> {
                cyclePowerChannel();
                return true;
            }
            case com.badlogic.gdx.Input.Keys.LEFT_BRACKET, com.badlogic.gdx.Input.Keys.MINUS,
                 com.badlogic.gdx.Input.Keys.LEFT -> {
                adjustPower(selectedPowerChannel, -1);
                return true;
            }
            case com.badlogic.gdx.Input.Keys.RIGHT_BRACKET,
                 com.badlogic.gdx.Input.Keys.RIGHT -> {
                adjustPower(selectedPowerChannel, 1);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** Touch look-drag while walking (pointer pixels converted to yaw/pitch radians). */
    public void addTouchLook(float dxPixels, float dyPixels) {
        if (!interiorMode) {
            return;
        }
        float gain = 0.0036f * touchLookSensitivity;
        walker.update(0f, 0f, 0f, dxPixels * gain, -dyPixels * gain, false);
    }

    /** Applies the pause-menu look sensitivity to interior touch-drag look. */
    public void setTouchLookSensitivity(float multiplier) {
        this.touchLookSensitivity = Math.max(0.25f, Math.min(4f, multiplier));
    }

    private void leaveAboardShip() {
        if (link != null) {
            link.requestLeaveAboard();
        }
        dockPanelOpen = false;
        dockPassengerPanel = false;
        dockStatus = "RETURNING TO YOUR SHIP";
        statusTimer = 3f;
    }

    // ------------------------------------------------------------------ remote smoothing / power sync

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
            sm.shipId = rs.shipId;
            sm.crewCount = rs.crewCount;
            sm.pilotName = rs.pilotName;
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

    /**
     * Reconciles the local reactor allocation with host snapshots: host changes apply immediately,
     * optimistic local changes persist until confirmed or reverted if the host rejects them.
     */
    private void syncPowerFromLink(float dt) {
        if (link == null) {
            return;
        }
        ShipPower world = link.sharedShipPower();
        if (world == null) {
            return;
        }
        String ws = world.serialize();
        if (lastWorldPower.isEmpty()) {
            lastWorldPower = ws;
            if (!sim.power.equals(world)) {
                sim.setPower(world);
            }
            return;
        }
        if (!lastWorldPower.equals(ws)) {
            lastWorldPower = ws;
            if (!sim.power.equals(world)) {
                sim.setPower(world);
            }
            if (pendingPower != null && pendingPower.serialize().equals(ws)) {
                pendingPower = null;
            }
        }
        if (pendingPower != null) {
            powerPendingTimer += dt;
            if (powerPendingTimer > POWER_PENDING_TIMEOUT && !pendingPower.serialize().equals(ws)) {
                pendingPower = null;
                if (!sim.power.equals(world)) {
                    sim.setPower(world);
                }
            }
        }
    }

    // ------------------------------------------------------------------ update loop

    /** Advances flight/combat, interior walking, docking, FX, audio and the camera. */
    public void update(float dt, InputState in) {
        if (link != null) {
            // Refresh replicated targets/HP before firing so aim-cone hits use current positions.
            link.refreshTargets(targetViews);
            sim.setExternalTargets(targetViews);
            sim.kills = link.sharedKills();
            smoothRemoteShips(dt);
            link.refreshNpcs(npcViews);
            localState = link.localState();
            syncPowerFromLink(dt);
            syncFrontierState(dt);
        } else {
            localState = null;
        }
        refreshTraffic();
        InputState modeIn = starMapOpen || commsOpen ? neutralInput : in;
        updateMode(dt, modeIn);
        updateMining(dt, modeIn);
        processEvents();
        updateFx(dt);
        updateCamera(dt);
        if (link != null && !isAboardOther() && !interiorMode) {
            poseUploadTimer += dt;
            if (poseUploadTimer >= 0.08f) {
                poseUploadTimer = 0f;
                link.publishOrbitPose(sim.position.x, sim.position.y, sim.position.z,
                        sim.yawDeg, sim.pitchDeg, sim.rollDeg, sim.throttle);
            }
        }
        if (statusTimer > 0f) {
            statusTimer -= dt;
            if (statusTimer <= 0f) {
                dockStatus = "";
            }
        }
        if (spotStatusTimer > 0f) {
            spotStatusTimer -= dt;
            if (spotStatusTimer <= 0f) {
                spotStatus = "";
                spotError = false;
            }
        }
        if (miningBeamTimer > 0f) {
            miningBeamTimer = Math.max(0f, miningBeamTimer - dt);
            updateMiningBeamFx(dt);
        }
        if (gunnerLocalCooldown > 0f) {
            gunnerLocalCooldown = Math.max(0f, gunnerLocalCooldown - dt);
        }
    }

    private void spot(String text, float seconds) {
        spotStatus = text == null ? "" : text;
        spotStatusTimer = seconds;
    }

    /** Syncs host-authoritative destination/charge/cooldown/cargo and refreshes the shared belt. */
    private void syncFrontierState(float dt) {
        if (link == null) {
            return;
        }
        if (localState == null) {
            return;
        }
        beltRefreshTimer -= dt;
        boolean refreshBelt = beltRefreshTimer <= 0f || beltView.isEmpty();
        if (localState.planet != null && localState.universe != null) {
            boolean destChanged = !destinationSynced || localState.systemId != sim.systemId
                    || localState.planetId != sim.planetId;
            if (destChanged) {
                sim.setDestination(localState.universe, localState.systemId, localState.planetId);
                refreshBelt = true;
                boolean arrival = destinationSynced;
                if (arrival) {
                    placeShip(localState.shipX, localState.shipY, localState.shipZ, localState.shipYawDeg,
                            localState.shipPitchDeg, localState.shipRollDeg, localState.shipThrottle);
                    interiorMode = false;
                    sim.interior = false;
                    dockPanelOpen = false;
                    dockPassengerPanel = false;
                    starMapOpen = false;
                    commsOpen = false;
                    snapCamera();
                    spot("ARRIVED: " + sim.planetName.toUpperCase(Locale.ROOT) + "  |  "
                            + sim.systemName.toUpperCase(Locale.ROOT) + " SYSTEM", 4f);
                }
                destinationSynced = true;
            }
            if (destinationSynced) {
                sim.gravCharge = localState.gravCharge;
                sim.jumpCooldown = localState.jumpCooldown;
            }
        }
        if (refreshBelt) {
            beltRefreshTimer = 0.15f;
            beltView.clear();
            beltView.addAll(link.asteroids());
        }
    }

    // ------------------------------------------------------------------ v0.8 frontier: mining & star map

    /** Selects the nearest live shared-belt asteroid in range and handles mining input. */
    private void updateMining(float dt, InputState in) {
        mineTargetId = -1;
        if (link == null || localState == null || interiorMode || isAboardOther() || starMapOpen || commsOpen
                || dockPanelOpen) {
            return;
        }
        float best = SandboxWorld.MINE_RANGE * SandboxWorld.MINE_RANGE;
        for (SharedOrbitLink.AsteroidView a : beltView) {
            if (a == null || !a.alive) {
                continue;
            }
            float d2 = sim.position.dst2(a.x, a.y, a.z);
            if (d2 <= best) {
                best = d2;
                mineTargetId = a.id;
            }
        }
        boolean wantMine = in.wasPressed(GameAction.ALT_FIRE) || in.wasPressed(GameAction.RELOAD);
        if (wantMine) {
            requestMineNow();
        }
    }

    /** Sends a mining laser request to the host after local feedback checks. */
    public boolean requestMineNow() {
        if (link == null || localState == null) {
            spot("MINING LINK OFFLINE", 1.6f);
            spotError = true;
            return false;
        }
        if (!localState.hasMiner) {
            spot("MINING LASER REQUIRED - install a Miner Kit at STARBASE SHIPWORKS", 2.4f);
            spotError = true;
            return false;
        }
        if (sim.power != null && !sim.power.weaponsOnline()) {
            spot("WPN POWER OFFLINE - route reactor power to weapons", 2.2f);
            spotError = true;
            return false;
        }
        if (localState.miningCooldown > 0f) {
            spot(String.format(Locale.ROOT, "MINING LASER COOLING %.1fs", localState.miningCooldown), 1.0f);
            spotError = true;
            return false;
        }
        if (localState.cargoUsed >= localState.cargoCapacity) {
            spot("CARGO HOLD FULL (" + localState.cargoUsed + "/" + localState.cargoCapacity + ") - land to unload", 2.2f);
            spotError = true;
            return false;
        }
        if (mineTargetId < 0) {
            spot("NO ASTEROID IN RANGE (" + Math.round(SandboxWorld.MINE_RANGE) + " m)", 1.4f);
            spotError = true;
            return false;
        }
        SharedOrbitLink.AsteroidView target = null;
        for (SharedOrbitLink.AsteroidView a : beltView) {
            if (a != null && a.id == mineTargetId) {
                target = a;
                break;
            }
        }
        link.requestMine(mineTargetId);
        miningBeamTimer = 0.5f;
        miningBeamId = mineTargetId;
        beamFxTimer = 0f;
        spot("MINING LASER  ->  " + (target != null ? target.resource.toUpperCase(Locale.ROOT) : "ASTEROID")
                + "  |  HOLD " + localState.cargoUsed + "/" + localState.cargoCapacity, 1.3f);
        spotError = false;
        audio.play(SoundId.MINE_BEAM, 0.5f, 1.05f);
        return true;
    }

    private void updateMiningBeamFx(float dt) {
        if (link == null) {
            return;
        }
        SharedOrbitLink.AsteroidView target = null;
        for (SharedOrbitLink.AsteroidView a : beltView) {
            if (a != null && a.id == miningBeamId) {
                target = a;
                break;
            }
        }
        if (target == null || fx.size() > MAX_FX - 12) {
            return;
        }
        beamFxTimer -= dt;
        if (beamFxTimer > 0f) {
            return;
        }
        beamFxTimer = 0.045f;
        OrbitScene.shipTransform(sim, walkPose);
        beamTmp.set(0f, 0.2f, -1.6f).mul(walkPose);
        float dx = target.x - beamTmp.x, dy = target.y - beamTmp.y, dz = target.z - beamTmp.z;
        for (int i = 0; i < 5; i++) {
            float t = (i + fxRnd.nextFloat()) / 5f;
            Fx p = newFx();
            p.x = beamTmp.x + dx * t + fxRnd.nextFloat() * 0.6f - 0.3f;
            p.y = beamTmp.y + dy * t + fxRnd.nextFloat() * 0.6f - 0.3f;
            p.z = beamTmp.z + dz * t + fxRnd.nextFloat() * 0.6f - 0.3f;
            p.vx = (fxRnd.nextFloat() - 0.5f) * 1.6f;
            p.vy = (fxRnd.nextFloat() - 0.5f) * 1.6f;
            p.vz = (fxRnd.nextFloat() - 0.5f) * 1.6f;
            p.life = p.maxLife = 0.16f;
            p.size = 0.34f + fxRnd.nextFloat() * 0.22f;
            p.r = 0.35f; p.g = 0.95f; p.b = 1.0f;
            p.additive = true;
        }
    }

    public boolean isCommsOpen() {
        return commsOpen;
    }

    /** v1.1: rebuilds deterministic traffic contacts/poses and the comms panel view state. */
    private void refreshTraffic() {
        if (link == null || localState == null || localState.universe == null) {
            trafficContacts.clear();
            trafficViews.clear();
            trafficLocationKey = Integer.MIN_VALUE;
            commsState.online = false;
            commsState.rows.clear();
            return;
        }
        int locKey = (localState.systemId * 31 + localState.planetId) * 31
                ^ (int) (localState.worldSeed ^ (localState.worldSeed >>> 32));
        if (locKey != trafficLocationKey) {
            trafficLocationKey = locKey;
            trafficContacts.clear();
            trafficContacts.addAll(Traffic.contactsFor(localState.universe, localState.systemId,
                    localState.planetId, localState.worldSeed));
            commsOpen = false;
        }
        float[] pose = new float[4];
        trafficViews.clear();
        for (Traffic.Contact c : trafficContacts) {
            Traffic.orbitPose(c, localState.orbitTime, pose);
            TrafficView v = new TrafficView();
            v.contact = c;
            v.x = pose[0];
            v.y = pose[1];
            v.z = pose[2];
            v.yawDeg = pose[3];
            trafficViews.add(v);
        }
        updateCommsState();
    }

    private static boolean commsFailure(String msg) {
        if (msg == null) {
            return false;
        }
        return msg.startsWith("REJECTED") || msg.startsWith("CHANNEL BUSY") || msg.startsWith("OUT OF COMMS")
                || msg.startsWith("UNKNOWN") || msg.startsWith("ACTION UNAVAILABLE")
                || msg.startsWith("TAKE THE PILOT SEAT") || msg.startsWith("LAUNCH TO ORBIT")
                || msg.startsWith("ONLY THE SHIP'S HELM") || msg.startsWith("TRADE REJECTED");
    }

    /** Refreshes the comms panel data from live traffic contacts, poses and host-replicated state. */
    private void updateCommsState() {
        boolean online = link != null && localState != null && !trafficContacts.isEmpty();
        commsState.online = online;
        commsState.rows.clear();
        if (!online) {
            return;
        }
        for (int i = 0; i < trafficContacts.size() && i < trafficViews.size(); i++) {
            Traffic.Contact c = trafficContacts.get(i);
            TrafficView v = trafficViews.get(i);
            CommsScreen.Row row = new CommsScreen.Row();
            row.contactId = c.id;
            row.name = c.name;
            row.role = c.roleLabel();
            row.callSign = c.callSign;
            row.kind = c.kind;
            row.dist = sim.position.dst(v.x, v.y, v.z);
            row.cooldown = c.id < localState.trafficCooldown.length ? localState.trafficCooldown[c.id] : 0f;
            commsState.rows.add(row);
        }
        if (commsState.selected < 0) {
            commsState.selected = 0;
        }
        if (commsState.selected >= commsState.rows.size()) {
            commsState.selected = commsState.rows.size() - 1;
        }
        CommsScreen.Row row = commsState.rows.get(commsState.selected);
        Traffic.Contact c = trafficContacts.get(commsState.selected);
        int price = c.id < localState.trafficPrice.length ? localState.trafficPrice[c.id] : 0;
        commsState.title = c.name;
        commsState.role = c.roleLabel();
        commsState.faction = c.faction.displayName;
        commsState.detail = c.hailLine;
        commsState.offer = Traffic.offerSummary(c, price);
        commsState.actionLabel = c.primaryAction().label + "  [ENTER]";
        Traffic.Action alt = c.altAction();
        commsState.altLabel = alt == null ? "" : alt.label + "  [2]";
        float cd = c.id < localState.trafficCooldown.length ? localState.trafficCooldown[c.id] : 0f;
        commsState.actionEnabled = cd <= 0f;
        commsState.altEnabled = cd <= 0f;
        commsState.cooldownLine = cd > 0f ? String.format(Locale.ROOT, "CHANNEL COOLDOWN %.0fs", Math.ceil(cd)) : "";
        commsState.ambushLine = localState.trafficAmbush > 0f
                ? String.format(Locale.ROOT, "CORSAIR AMBUSH ACTIVE %.0fs  |  +%d CR PER KILL",
                Math.ceil(localState.trafficAmbush), SandboxWorld.TRAFFIC_AMBUSH_KILL_CREDITS) : "";
        commsState.status = localState.trafficMessage == null ? "" : localState.trafficMessage;
        commsState.statusError = commsFailure(commsState.status);
        commsState.locationLine = "LANE " + Math.round(row.dist) + " m";
    }

    public void toggleComms() {
        if (commsOpen) {
            commsOpen = false;
            audio.play(SoundId.UI_CLICK, 0.5f, 0.9f);
            return;
        }
        if (interiorMode || isAboardOther()) {
            spot("COMMS OFFLINE - RETURN TO THE HELM", 2.2f);
            return;
        }
        if (link == null || localState == null) {
            spot("COMMS ARRAY OFFLINE - join a host world in orbit", 2.2f);
            return;
        }
        starMapOpen = false;
        dockPanelOpen = false;
        dockPassengerPanel = false;
        commsOpen = true;
        commsState.selected = 0;
        updateCommsState();
        audio.play(SoundId.UI_CLICK, 0.5f, 1.05f);
    }

    private void commsSelect(int index) {
        int n = commsState.rows.size();
        if (n <= 0) {
            return;
        }
        int next = ((index % n) + n) % n;
        if (next != commsState.selected) {
            commsState.selected = next;
            updateCommsState();
            audio.play(SoundId.UI_HOVER, 0.5f, 1f);
        }
    }

    /** Sends the selected contact's primary (or alt = DEFY for raiders) host-validated hail. */
    public boolean commsAction(boolean alt) {
        if (!commsOpen || link == null || localState == null) {
            return false;
        }
        updateCommsState();
        if (commsState.selected < 0 || commsState.selected >= trafficContacts.size()) {
            return false;
        }
        Traffic.Contact c = trafficContacts.get(commsState.selected);
        float cd = c.id < localState.trafficCooldown.length ? localState.trafficCooldown[c.id] : 0f;
        if (cd > 0f) {
            audio.play(SoundId.UI_CLICK, 0.4f, 0.72f);
            return false;
        }
        Traffic.Action action = alt ? c.altAction() : c.primaryAction();
        if (action == null) {
            return false;
        }
        link.requestHail(c.id, action);
        audio.play(SoundId.UI_CLICK, 0.55f, action == Traffic.Action.DEFY ? 0.82f : 1.05f);
        return true;
    }

    /** Harness/test helper: selects a contact row by id (1-based) and updates the panel state. */
    public boolean commsSelectContact(int contactId) {
        for (int i = 0; i < trafficContacts.size(); i++) {
            if (trafficContacts.get(i).id == contactId) {
                commsState.selected = i;
                updateCommsState();
                return true;
            }
        }
        return false;
    }

    public CommsScreen.State commsState() {
        updateCommsState();
        return commsState;
    }

    public boolean isStarMapOpen() {
        return starMapOpen;
    }

    public StarMapScreen.State starMapState() {
        updateStarMapState();
        return starMapState;
    }

    public void toggleStarMap() {
        if (starMapOpen) {
            starMapOpen = false;
            return;
        }
        updateStarMapState();
        if (starMapState.universe == null) {
            spot("STAR CHART OFFLINE - join a host world to plot jumps", 2.2f);
            return;
        }
        starMapOpen = true;
        starMapState.selectedSystem = sim.systemId;
        int row = StarMapScreen.rowIndexFor(localState != null ? localState.universe : null, sim.systemId, sim.planetId);
        starMapState.selectedPlanet = Math.max(0, row);
        starMapState.status = "";
        starMapState.statusError = false;
        audio.play(SoundId.UI_CLICK, 0.5f, 1.05f);
    }

    private void updateStarMapState() {
        starMapState.universe = localState != null ? localState.universe : null;
        starMapState.currentSystem = sim.systemId;
        starMapState.currentPlanet = sim.planetId;
        starMapState.jumpRangeLy = sim.jumpRangeLy();
        starMapState.gravCharge = sim.gravCharge;
        starMapState.jumpCooldown = sim.jumpCooldown;
        starMapState.hasGrav = sim.blueprint.count(ShipModule.GRAV) > 0;
        starMapState.gravPips = sim.power != null ? sim.power.pips(ShipPower.Channel.GRAV) : 0;
    }

    private void selectStarMapSystem(int index) {
        if (starMapState.universe == null) {
            return;
        }
        int n = starMapState.universe.systems().size();
        if (n <= 0) {
            return;
        }
        int next = ((index % n) + n) % n;
        if (next != starMapState.selectedSystem) {
            starMapState.selectedSystem = next;
            starMapState.selectedPlanet = 0;
            starMapState.status = "";
            starMapState.statusError = false;
            audio.play(SoundId.UI_HOVER, 0.5f, 1f);
        }
    }

    private void selectStarMapPlanet(int index) {
        updateStarMapState();
        int n = StarMapScreen.bodyRowCount(starMapState);
        if (n <= 0) {
            return;
        }
        int next = ((index % n) + n) % n;
        if (next != starMapState.selectedPlanet) {
            starMapState.selectedPlanet = next;
            starMapState.status = "";
            starMapState.statusError = false;
            audio.play(SoundId.UI_HOVER, 0.5f, 1f);
        }
    }

    /** Submits the selected route to the host after the local Star Map pre-check. */
    public boolean starMapJump() {
        updateStarMapState();
        if (starMapState.universe == null || link == null) {
            starMapState.status = "STAR CHART OFFLINE";
            starMapState.statusError = true;
            return false;
        }
        String block = StarMapScreen.jumpBlockReason(starMapState);
        if (block != null) {
            starMapState.status = block;
            starMapState.statusError = true;
            audio.play(SoundId.UI_CLICK, 0.45f, 0.72f);
            return false;
        }
        Planet dest = StarMapScreen.selectedPlanet(starMapState);
        if (dest == null) {
            return false;
        }
        float eta = StarMapScreen.travelSeconds(starMapState);
        link.requestJump(starMapState.selectedSystem, dest.id);
        starMapState.status = "JUMP PLOTTED: " + dest.name.toUpperCase(Locale.ROOT);
        starMapState.statusError = false;
        spot("GRAV JUMP -> " + dest.name.toUpperCase(Locale.ROOT) + "  |  " + String.format(Locale.ROOT, "%.1fs", eta), 3f);
        starMapOpen = false;
        audio.play(SoundId.UI_CLICK, 0.7f, 1.12f);
        return true;
    }

    private static float axisForward(InputState in) {
        if (in.moveY != 0f) {
            return in.moveY;
        }
        return (in.isHeld(GameAction.MOVE_FORWARD) ? 1f : 0f) - (in.isHeld(GameAction.MOVE_BACK) ? 1f : 0f);
    }

    private static float axisStrafe(InputState in) {
        if (in.moveX != 0f) {
            return in.moveX;
        }
        return (in.isHeld(GameAction.MOVE_RIGHT) ? 1f : 0f) - (in.isHeld(GameAction.MOVE_LEFT) ? 1f : 0f);
    }

    private void updateMode(float dt, InputState in) {
        boolean aboardOther = isAboardOther();
        if (aboardOther) {
            if (!wasAboardOther) {
                // Host confirmed we boarded another vessel: switch to walking its interior.
                wasAboardOther = true;
                interiorMode = true;
                sim.interior = true;
                shipPoseUploadTimerReset();
                aboardLayout = ShipInteriorLayout.fromBlueprint(localState.aboardBlueprint);
                aboardLayoutShipId = localState.aboardShipId;
                walker.reset(aboardLayout);
                walker.setPose(localState.interiorX, localState.interiorZ, localState.interiorYawDeg,
                        localState.interiorPitchDeg);
                dockPanelOpen = false;
                dockPassengerPanel = false;
                walker.room = aboardLayout.roomAt(walker.x, walker.z);
                interiorPublishTimer = INTERIOR_PUBLISH_INTERVAL;
                audio.play(SoundId.INTERACT, 0.7f, 0.95f);
            }
            if (aboardLayoutShipId != localState.aboardShipId || aboardLayout == null) {
                aboardLayout = ShipInteriorLayout.fromBlueprint(localState.aboardBlueprint);
                aboardLayoutShipId = localState.aboardShipId;
                walker.reset(aboardLayout);
            }
            walker.update(dt, axisForward(in), axisStrafe(in), in.lookDeltaX, in.lookDeltaY, in.isHeld(GameAction.SPRINT));
            interiorPublishTimer += dt;
            if (interiorPublishTimer >= INTERIOR_PUBLISH_INTERVAL) {
                interiorPublishTimer = 0f;
                link.publishInterior(walker.x, walker.z, walker.yawDeg, walker.pitchDeg);
            }
            if (in.wasPressed(GameAction.INTERACT)) {
                if (dockPanelOpen) {
                    dockPanelOpen = false;
                } else {
                    openPassengerPanel();
                }
            }
            if (localState.seat == SandboxWorld.Seat.GUNNER && in.isHeld(GameAction.FIRE) && !dockPanelOpen) {
                tryGunnerFire();
            }
            // Our own ship keeps coasting hands-off while we are away.
            sim.interior = true;
            sim.update(dt, in);
            return;
        }
        if (wasAboardOther) {
            // Back at our own helm (left the other ship or the pilot docked/landed).
            wasAboardOther = false;
            interiorMode = false;
            sim.interior = false;
            dockPanelOpen = false;
            dockPassengerPanel = false;
            walker.reset(ownLayout);
            snapCamera();
        }
        if (interiorMode) {
            sim.interior = true;
            walker.update(dt, axisForward(in), axisStrafe(in), in.lookDeltaX, in.lookDeltaY, in.isHeld(GameAction.SPRINT));
            refreshNearLoot();
            if (in.wasPressed(GameAction.INTERACT) && nearLoot != null) {
                requestLootNow();
            }
            interiorPublishTimer += dt;
            if (interiorPublishTimer >= INTERIOR_PUBLISH_INTERVAL) {
                interiorPublishTimer = 0f;
                if (link != null) {
                    link.publishInterior(walker.x, walker.z, walker.yawDeg, walker.pitchDeg);
                }
            }
            sim.update(dt, in);
            return;
        }
        // ---- normal helm flight ----
        sim.interior = false;
        refreshDockCandidate();
        sim.update(dt, in);
        if (in.wasPressed(GameAction.INTERACT)) {
            if (dockPanelOpen) {
                dockPanelOpen = false;
                dockPassengerPanel = false;
            } else if (sim.position.dst(OrbitSimulation.DOCK_POS) <= OrbitSimulation.DOCK_RADIUS) {
                // Outpost docking is handled by the simulation (sim.dockRequested).
            } else if (nearestCand != null && nearestCand.dist <= SandboxWorld.DOCK_RANGE) {
                openDockPanel(nearestCand);
            }
        }
        if (dockPanelOpen && !dockPassengerPanel) {
            DockCand live = findCandidate(openCand != null ? openCand.key : "");
            if (live == null || live.dist > SandboxWorld.DOCK_RANGE * 1.6f) {
                dockPanelOpen = false;
                dockStatus = "";
                statusTimer = 0f;
            } else {
                openCand = live;
            }
        }
    }

    private void shipPoseUploadTimerReset() {
        poseUploadTimer = 0f;
    }

    // ------------------------------------------------------------------ docking / crew helpers

    private void refreshDockCandidate() {
        nearestCand = null;
        if (link == null) {
            return;
        }
        float bestDist = SandboxWorld.DOCK_RANGE * 3f;
        for (SharedOrbitLink.RemoteShip rs : visibleRemote) {
            if (rs == null || rs.ownerId == (localState != null ? localState.playerId : -1)) {
                continue;
            }
            float d = tmp.set(rs.x, rs.y, rs.z).dst(sim.position);
            if (d < bestDist) {
                bestDist = d;
                DockCand c = new DockCand();
                c.kind = 1;
                c.ownerId = rs.ownerId;
                c.key = "ship," + rs.ownerId;
                c.title = rs.name + "'s Ship";
                c.pilotName = rs.pilotName == null || rs.pilotName.isBlank() ? rs.name : rs.pilotName;
                c.blueprintName = rs.blueprint != null ? rs.blueprint.name : "Ship";
                c.crewCount = rs.crewCount;
                c.x = rs.x;
                c.y = rs.y;
                c.z = rs.z;
                c.dist = d;
                nearestCand = c;
            }
        }
        for (SharedOrbitLink.NpcView n : npcViews) {
            if (n == null || n.commandeeredBy >= 0) {
                continue;
            }
            if (!n.trader && n.captured == false && n.hp <= 0f) {
                continue;
            }
            float d = tmp.set(n.x, n.y, n.z).dst(sim.position);
            if (d < bestDist) {
                bestDist = d;
                DockCand c = new DockCand();
                c.kind = 2;
                c.npcId = n.id;
                c.key = "npc," + n.id;
                c.title = n.name;
                c.trader = n.trader;
                c.captured = n.captured;
                c.hp = n.hp;
                c.maxHp = n.maxHp;
                c.pilotName = n.trader ? "TRADER CREW" : "RAIDER CREW";
                c.x = n.x;
                c.y = n.y;
                c.z = n.z;
                c.dist = d;
                c.crewCount = 1;
                nearestCand = c;
            }
        }
    }

    private DockCand findCandidate(String key) {
        if (key == null || key.isEmpty() || link == null) {
            return null;
        }
        float d;
        if (key.startsWith("ship,")) {
            int owner;
            try {
                owner = Integer.parseInt(key.substring(5));
            } catch (NumberFormatException e) {
                return null;
            }
            for (SharedOrbitLink.RemoteShip rs : visibleRemote) {
                if (rs.ownerId == owner) {
                    d = tmp.set(rs.x, rs.y, rs.z).dst(sim.position);
                    DockCand c = new DockCand();
                    c.kind = 1;
                    c.ownerId = owner;
                    c.key = key;
                    c.title = rs.name + "'s Ship";
                    c.pilotName = rs.pilotName == null || rs.pilotName.isBlank() ? rs.name : rs.pilotName;
                    c.blueprintName = rs.blueprint != null ? rs.blueprint.name : "Ship";
                    c.crewCount = rs.crewCount;
                    c.x = rs.x;
                    c.y = rs.y;
                    c.z = rs.z;
                    c.dist = d;
                    return c;
                }
            }
        } else if (key.startsWith("npc,")) {
            int id;
            try {
                id = Integer.parseInt(key.substring(4));
            } catch (NumberFormatException e) {
                return null;
            }
            for (SharedOrbitLink.NpcView n : npcViews) {
                if (n.id == id && n.commandeeredBy < 0) {
                    d = tmp.set(n.x, n.y, n.z).dst(sim.position);
                    DockCand c = new DockCand();
                    c.kind = 2;
                    c.npcId = id;
                    c.key = key;
                    c.title = n.name;
                    c.trader = n.trader;
                    c.captured = n.captured;
                    c.hp = n.hp;
                    c.maxHp = n.maxHp;
                    c.pilotName = n.trader ? "TRADER CREW" : "RAIDER CREW";
                    c.x = n.x;
                    c.y = n.y;
                    c.z = n.z;
                    c.dist = d;
                    c.crewCount = 1;
                    return c;
                }
            }
        }
        return null;
    }

    private void openDockPanel(DockCand c) {
        openCand = c;
        dockPanelOpen = true;
        dockPassengerPanel = false;
        dockStatus = "";
        statusTimer = 0f;
        selectedOffer = 0;
    }

    private void openPassengerPanel() {
        dockPanelOpen = true;
        dockPassengerPanel = true;
        openCand = null;
        dockStatus = "";
        statusTimer = 0f;
        audio.play(SoundId.UI_CLICK, 0.4f, 1f);
    }

    /** For scripted harness setup: opens the dock panel for the nearest dockable contact. */
    public boolean openNearestDockPanel() {
        refreshDockCandidate();
        if (nearestCand != null && nearestCand.dist <= SandboxWorld.DOCK_RANGE) {
            openDockPanel(nearestCand);
            return true;
        }
        return false;
    }

    /** For scripted harness setup: opens a specific contact panel when within docking range. */
    public boolean openDockPanelForKey(String key) {
        DockCand live = findCandidate(key);
        if (live != null && live.dist <= SandboxWorld.DOCK_RANGE) {
            openDockPanel(live);
            return true;
        }
        return false;
    }

    private void updateDockPanelState() {
        dockState.status = dockStatus;
        dockState.selectedOffer = selectedOffer;
        dockState.offerAffordable = localState != null ? localState.tradeAffordable
                : new boolean[TradeOffer.values().length];
        if (dockPassengerPanel) {
            dockState.title = localState != null ? localState.aboardName : "Aboard";
            dockState.subtitle = "CREW ABOARD  |  " + seatLabel(localState != null ? localState.seat : SandboxWorld.Seat.NONE);
            StringBuilder info = new StringBuilder();
            if (localState != null) {
                info.append("Pilot: ").append(localState.pilotName).append('\n');
                info.append("Crew aboard: ").append(localState.crew.size()).append('\n');
                info.append("Seat: ").append(seatLabel(localState.seat)).append('\n');
            }
            info.append("Walk the deck with WASD. Take the gunner seat with F at the turret console, or leave the ship to return to your own helm.");
            dockState.info = info.toString();
            dockState.playerShip = false;
            dockState.npc = false;
            dockState.trader = false;
            dockState.capturedRaider = false;
            dockState.passenger = true;
            dockState.nearbyGuestName = "";
            return;
        }
        dockState.passenger = false;
        dockState.nearbyGuestName = localState != null ? localState.nearbyGuestName : "";
        DockCand c = openCand;
        if (c == null) {
            dockState.title = "";
            dockState.subtitle = "";
            dockState.info = "";
            return;
        }
        dockState.title = c.title;
        dockState.playerShip = c.kind == 1;
        dockState.npc = c.kind == 2;
        dockState.trader = c.kind == 2 && c.trader;
        dockState.capturedRaider = c.kind == 2 && c.captured;
        String kind = c.kind == 1 ? "PLAYER SHIP" : (c.trader ? "NPC TRADER" : (c.captured ? "CAPTURED RAIDER" : "NPC RAIDER"));
        dockState.subtitle = kind + "  |  " + Math.round(c.dist) + " m";
        if (c.kind == 1) {
            dockState.info = "Class: " + c.blueprintName + "\nPilot: " + c.pilotName + "\nCrew aboard: " + c.crewCount
                    + "\nCome aboard as a passenger or invite " + (c.pilotName) + " to your ship [I].";
        } else if (c.trader) {
            dockState.info = "Trader vessel " + c.title + "\nBarter raw materials for refined components. Select an offer or press T for the first affordable trade.";
        } else if (c.captured) {
            dockState.info = "Raider disabled (hull 0/" + Math.round(c.maxHp) + ").\nBoard to walk its deck or COMMANDEER it as your own ship.";
        } else {
            dockState.info = "Raider hull " + Math.round(c.hp) + "/" + Math.round(c.maxHp) + ".\nDisable it with pulse cannons to capture and commandeer it.";
        }
    }

    private boolean hasDockAction(int code) {
        for (int slot = 0; slot < 5; slot++) {
            if (OrbitHud.dockActionCode(dockState, slot) == code) {
                return true;
            }
        }
        return false;
    }

    /** Executes a dock-panel action by its hit code. */
    public boolean dockAction(int code) {
        if (!dockPanelOpen) {
            return false;
        }
        if (code == OrbitHud.HIT_CLOSE) {
            dockPanelOpen = false;
            dockPassengerPanel = false;
            audio.play(SoundId.UI_CLICK, 0.4f, 0.9f);
            return true;
        }
        if (code >= OrbitHud.HIT_OFFER_BASE) {
            int idx = code - OrbitHud.HIT_OFFER_BASE;
            if (idx >= 0 && idx < TradeOffer.values().length) {
                selectedOffer = idx;
                return tradeOffer(idx);
            }
            return false;
        }
        if (!hasDockAction(code)) {
            return false;
        }
        if (code == OrbitHud.HIT_LEAVE) {
            leaveAboardShip();
            return true;
        }
        if (link == null || openCand == null) {
            return false;
        }
        switch (code) {
            case OrbitHud.HIT_BOARD -> {
                link.requestBoard(openCand.key);
                dockStatus = "BOARDING " + openCand.title.toUpperCase(Locale.ROOT) + "...";
                statusTimer = 4f;
            }
            case OrbitHud.HIT_TRADE -> {
                if (!tradeOffer(selectedOffer)) {
                    tradeFirstAffordable();
                }
            }
            case OrbitHud.HIT_COMMANDEER -> {
                link.requestCommandeer(openCand.npcId);
                dockStatus = "COMMANDEERING " + openCand.title.toUpperCase(Locale.ROOT) + "...";
                statusTimer = 4f;
            }
            case OrbitHud.HIT_INVITE -> {
                if (localState != null && localState.nearbyGuestPlayerId >= 0) {
                    link.requestComeAboard(localState.nearbyGuestPlayerId);
                    dockStatus = "INVITED " + localState.nearbyGuestName.toUpperCase(Locale.ROOT) + " ABOARD";
                    statusTimer = 3f;
                }
            }
            default -> {
                return false;
            }
        }
        audio.play(SoundId.UI_CLICK, 0.5f, code == OrbitHud.HIT_COMMANDEER ? 1.15f : 0.98f);
        return true;
    }

    private boolean tradeOffer(int index) {
        if (link == null || openCand == null || !openCand.trader || selectedOffer < 0
                || selectedOffer >= TradeOffer.values().length) {
            return false;
        }
        boolean ok = localState != null && Index.affordable(localState, index);
        if (!ok) {
            dockStatus = "NOT ENOUGH RESOURCES";
            statusTimer = 2.2f;
            return false;
        }
        TradeOffer offer = TradeOffer.values()[index];
        link.requestTrade(openCand.npcId, offer);
        dockStatus = "TRADE SENT: " + offer.label.toUpperCase(Locale.ROOT);
        statusTimer = 2.5f;
        audio.play(SoundId.UI_CLICK, 0.5f, 1.1f);
        return true;
    }

    private boolean tradeFirstAffordable() {
        if (localState == null) {
            return false;
        }
        for (int i = 0; i < TradeOffer.values().length; i++) {
            if (Index.affordable(localState, i)) {
                selectedOffer = i;
                return tradeOffer(i);
            }
        }
        dockStatus = "NOT ENOUGH RESOURCES";
        statusTimer = 2.2f;
        return false;
    }

    /** Tiny indirection so the nested helper stays readable. */
    private static final class Index {
        static boolean affordable(SharedOrbitLink.LocalState st, int i) {
            return st.tradeAffordable != null && i >= 0 && i < st.tradeAffordable.length && st.tradeAffordable[i];
        }
    }

    /** Local gunner volley: aim from the walking camera through the ship, host validates damage. */
    private void tryGunnerFire() {
        if (link == null || localState == null || localState.seat != SandboxWorld.Seat.GUNNER || gunnerLocalCooldown > 0f) {
            return;
        }
        // Direction = ship rotation * local camera rotation * local forward.
        walkLocalRot.idt().rotate(Vector3.Y, -walker.yawDeg).rotate(Vector3.X, walker.pitchDeg);
        walkShipRot.idt().rotate(Vector3.Y, -localState.aboardYawDeg).rotate(Vector3.X, localState.aboardPitchDeg)
                .rotate(Vector3.Z, localState.aboardRollDeg);
        walkDir.set(walker.forwardX(), walker.forwardY(), walker.forwardZ()).mul(walkLocalRot).mul(walkShipRot).nor();
        OrbitTarget best = null;
        float bestDist = OrbitSimulation.FIRE_RANGE;
        for (OrbitTarget t : targetViews) {
            if (t == null || !t.alive) {
                continue;
            }
            float vx = t.x - localState.aboardX, vy = t.y - localState.aboardY, vz = t.z - localState.aboardZ;
            float dist = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (dist < 1e-3f || dist > OrbitSimulation.FIRE_RANGE) {
                continue;
            }
            float dot = (vx * walkDir.x + vy * walkDir.y + vz * walkDir.z) / dist;
            if (dot >= OrbitSimulation.AIM_COS && dist < bestDist) {
                bestDist = dist;
                best = t;
            }
        }
        gunnerLocalCooldown = 0.16f;
        audio.play(SoundId.RIFLE_SHOT, 0.5f, 0.82f + fxRnd.nextFloat() * 0.12f);
        spawnBolt(localState.aboardX, localState.aboardY, localState.aboardZ, walkDir.x, walkDir.y, walkDir.z,
                0.55f, 0.9f, 1.0f, 420f, 0.42f, 0.55f);
        if (best != null) {
            link.requestGunnerFire(walkDir.x, walkDir.y, walkDir.z, best.id);
        }
    }

    private static String seatLabel(SandboxWorld.Seat seat) {
        if (seat == null) {
            return "NONE";
        }
        return switch (seat) {
            case PILOT -> "PILOT";
            case GUNNER -> "GUNNER";
            case PASSENGER -> "PASSENGER";
            default -> "NONE";
        };
    }

    private String crewLine() {
        if (localState == null || localState.crew == null || localState.crew.isEmpty()) {
            return "";
        }
        if (!isAboardOther() && localState.crew.size() <= 1) {
            return "";
        }
        StringBuilder sb = new StringBuilder("CREW ").append(localState.crew.size()).append(": ");
        int shown = 0;
        for (SharedOrbitLink.CrewMember c : localState.crew) {
            if (shown >= 3) {
                sb.append(" +").append(localState.crew.size() - shown);
                break;
            }
            if (shown > 0) {
                sb.append("  ");
            }
            sb.append(c.name.toUpperCase(Locale.ROOT));
            if (localState.seat != null && c.playerId == localState.playerId && isAboardOther()) {
                sb.append(" (YOU)");
            } else if (c.seat == SandboxWorld.Seat.GUNNER) {
                sb.append(" (GUNNER)");
            } else if (c.seat == SandboxWorld.Seat.PASSENGER) {
                sb.append(" (CREW)");
            }
            shown++;
        }
        return sb.toString();
    }

    private String interiorButtonLabel() {
        if (!interiorMode) {
            return "INTERIOR  [F]";
        }
        if (isAboardOther()) {
            ShipInteriorLayout.Station st = walker.nearestStation(2.0f);
            if (st != null && st.kind == ShipInteriorLayout.StationKind.GUNNER_SEAT) {
                return localState != null && localState.seat == SandboxWorld.Seat.GUNNER ? "LEAVE GUNNER [F]" : "GUNNER SEAT [F]";
            }
            return "LEAVE SHIP [L]";
        }
        return "RETURN  [F]";
    }

    // ------------------------------------------------------------------ events / FX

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
                case HIT_STATION -> {
                    audio.play(SoundId.HIT_WORLD, 0.5f, 0.8f);
                    spawnSparks(e.x, e.y, e.z, 0.85f, 0.8f, 0.7f, 12, 5f, 0.5f);
                    spot("STATION COLLISION - HULL DAMAGE", 1.8f);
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
        if (sim.alive && !interiorMode && !isAboardOther()) {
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

    /** Fills the render scene with space, planet, station, asteroids, ship/raiders/NPCs, interior and FX. */
    public void populateScene(RenderScene scene, float dt) {
        boolean hideLocal = cockpitView || interiorMode;
        if (link != null) {
            sceneBuilder.populate(sim, scene, visibleRemote, targetViews, hideLocal);
            for (SharedOrbitLink.NpcView n : npcViews) {
                if (n == null || n.commandeeredBy >= 0) {
                    continue;
                }
                // Draw NPC vessels as their blueprint hulls (traders / raiders) wherever they orbit.
                sceneBuilder.drawBlueprintShip(n.trader ? ShipBlueprint.traderHauler() : ShipBlueprint.raiderSkiff(),
                        n.x, n.y, n.z, n.yawDeg, 0f, 0f, scene);
            }
            // v1.1 ambient lane traffic hulls follow the deterministic seeded lanes.
            for (TrafficView v : trafficViews) {
                if (v == null || v.contact == null) {
                    continue;
                }
                sceneBuilder.drawBlueprintShip(v.contact.blueprint(), v.x, v.y, v.z, v.yawDeg, 0f, 0f, scene);
            }
        } else {
            sceneBuilder.populate(sim, scene, null, null, hideLocal);
        }
        if (interiorMode) {
            ShipInteriorLayout layout = isAboardOther() && aboardLayout != null ? aboardLayout : ownLayout;
            if (isAboardOther() && localState != null) {
                OrbitScene.poseTransform(walkPose, localState.aboardX, localState.aboardY, localState.aboardZ,
                        localState.aboardYawDeg, localState.aboardPitchDeg, localState.aboardRollDeg);
            } else {
                OrbitScene.shipTransform(sim, walkPose);
            }
            buildAvatars();
            java.util.Set<String> looted = localState != null ? localState.looted : java.util.Collections.emptySet();
            interiorScene.populate(layout, walkPose, avatarScratch, looted, scene);
            // Cabin lighting reads brighter than raw space: lift fixed exposure a touch while inside.
            scene.environment.exposureBiasEV += 0.55f;
        }
        for (Fx p : fx) {
            float f = Math.max(0f, p.life / p.maxLife);
            RenderScene.ParticleBatch batch = scene.particles(p.additive);
            batch.add(p.x, p.y, p.z, p.size, p.r, p.g, p.b, p.a * f, 1f, 0f, 0f, 0f);
        }
    }

    private void buildAvatars() {
        avatarScratch.clear();
        if (link == null || localState == null) {
            return;
        }
        int aboardId = localState.aboardShipId;
        for (SharedOrbitLink.CrewMember c : link.crewAboard(aboardId)) {
            if (c == null || c.playerId == localState.playerId) {
                continue;
            }
            InteriorScene.CrewAvatar a = new InteriorScene.CrewAvatar(c.x, c.z, c.yawDeg);
            if (c.seat == SandboxWorld.Seat.GUNNER) {
                a.r = 1.0f;
                a.g = 0.78f;
                a.b = 0.36f;
            } else if (c.seat == SandboxWorld.Seat.PASSENGER) {
                a.r = 0.42f;
                a.g = 0.92f;
                a.b = 0.55f;
            }
            avatarScratch.add(a);
        }
        if (aboardId < 0) {
            // NPC crew figures: helm + engineering watch.
            avatarScratch.add(new InteriorScene.CrewAvatar(0f, -4.15f, 180f));
            if (aboardLayout != null && aboardLayout.hasRoom(ShipInteriorLayout.RoomId.ENGINEERING)) {
                InteriorScene.CrewAvatar eng = new InteriorScene.CrewAvatar(1.6f, 9.2f, 180f);
                eng.r = 1.0f;
                eng.g = 0.66f;
                eng.b = 0.32f;
                avatarScratch.add(eng);
            }
        }
    }

    // ------------------------------------------------------------------ cameras

    private void updateCamera(float dt) {
        Camera cam = lastCamera;
        if (interiorMode) {
            if (cam == null) {
                return;
            }
            updateInteriorCamera(cam);
            return;
        }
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

    private void updateInteriorCamera(Camera cam) {
        boolean other = isAboardOther() && localState != null;
        float yaw = other ? localState.aboardYawDeg : sim.yawDeg;
        float pitch = other ? localState.aboardPitchDeg : sim.pitchDeg;
        float roll = other ? localState.aboardRollDeg : sim.rollDeg;
        if (other) {
            OrbitScene.poseTransform(walkPose, localState.aboardX, localState.aboardY, localState.aboardZ,
                    yaw, pitch, roll);
        } else {
            OrbitScene.shipTransform(sim, walkPose);
        }
        walkShipRot.idt().rotate(Vector3.Y, -yaw).rotate(Vector3.X, pitch).rotate(Vector3.Z, roll);
        walkLocalRot.idt().rotate(Vector3.Y, -walker.yawDeg).rotate(Vector3.X, walker.pitchDeg);
        walkShipRot.mul(walkLocalRot);
        walkShipRot.getRotation(camQuat, true);
        cam.rotation.set(camQuat);
        cam.forward(fwd);
        cam.up(up);
        // Subtle walking head bob while moving.
        float bob = (float) Math.sin(sim.time * 9f) * 0.014f;
        tmp.set(walker.x, ShipInteriorLayout.EYE_HEIGHT + bob, walker.z).mul(walkPose);
        cam.position.set(tmp);
        cam.fovDeg = 74f;
        cam.near = 0.06f;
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
        cam.near = interiorMode ? 0.06f : (cockpitView ? 0.08f : 0.35f);
        cam.far = 14000f;
    }

    /** Draws the orbit HUD into the shared screen; caller handles begin/end via this session. */
    public void beginUi(int w, int h) {
        ui.begin(w, h);
    }

    /** Recomputes the nearest unopened loot container inside the walked ship (host-validated reach). */
    private void refreshNearLoot() {
        nearLoot = null;
        if (!interiorMode || localState == null || !localState.lootableShip) {
            return;
        }
        ShipInteriorLayout layout = isAboardOther() && aboardLayout != null ? aboardLayout : ownLayout;
        ShipLoot.ContainerKind k = ShipLoot.nearest(layout, walker.x, walker.z, ShipLoot.REACH);
        if (k != null && !localState.looted.contains(k.id)) {
            nearLoot = k;
        }
    }

    /** E key / tappable prompt: asks the host to open the nearest unopened container. */
    public boolean requestLootNow() {
        refreshNearLoot();
        if (nearLoot == null || link == null) {
            return false;
        }
        ShipLoot.ContainerKind k = nearLoot;
        link.requestLoot(k.id);
        spot("SEARCHING " + k.label, 1.6f);
        spotError = false;
        audio.play(SoundId.UI_CLICK, 0.65f, 1.08f);
        return true;
    }

    private void updateInteriorHud() {
        boolean other = isAboardOther();
        ShipInteriorLayout layout = other && aboardLayout != null ? aboardLayout : ownLayout;
        refreshNearLoot();
        ShipInteriorLayout.RoomId roomId = walker.room;
        if (roomId == null) {
            roomId = layout.roomAt(walker.x, walker.z);
        }
        interiorHud.shipName = other && localState != null ? localState.aboardName : sim.shipName;
        interiorHud.roomCode = roomId.code;
        interiorHud.roomTitle = roomId.title;
        interiorHud.flavour = roomId.flavour;
        float[] acc = ShipInteriorLayout.accent(roomId);
        interiorHud.accentR = acc[0];
        interiorHud.accentG = acc[1];
        interiorHud.accentB = acc[2];
        ShipInteriorLayout.Station near = walker.nearestStation(2.0f);
        if (other) {
            SandboxWorld.Seat seat = localState != null ? localState.seat : SandboxWorld.Seat.PASSENGER;
            if (near != null && near.kind == ShipInteriorLayout.StationKind.GUNNER_SEAT) {
                interiorHud.prompt = seat == SandboxWorld.Seat.GUNNER ? "F - LEAVE GUNNER SEAT" : "F - TAKE GUNNER SEAT";
            } else if (seat == SandboxWorld.Seat.GUNNER) {
                interiorHud.prompt = "GUNNER SEAT - LMB FIRE AT TARGETS IN THE RETICLE";
            } else if (nearLoot != null) {
                interiorHud.prompt = "E / TAP - SEARCH " + nearLoot.label;
            } else {
                interiorHud.prompt = "";
            }
            interiorHud.hint = "WASD walk  |  MOUSE look  |  F gunner seat  |  L leave ship  |  E crew panel / search";
        } else {
            interiorHud.prompt = near != null && near.kind == ShipInteriorLayout.StationKind.PILOT_SEAT
                    ? "F - SIT IN PILOT SEAT"
                    : (nearLoot != null ? "E / TAP - SEARCH " + nearLoot.label : "");
            interiorHud.hint = "WASD walk  |  SHIFT sprint  |  MOUSE look  |  F return to pilot seat  |  E search containers";
        }
        interiorHud.crew.clear();
        if (localState != null && localState.crew != null && !localState.crew.isEmpty()) {
            for (SharedOrbitLink.CrewMember c : localState.crew) {
                String extra = c.playerId == localState.playerId ? "  (YOU)" : "";
                interiorHud.crew.add(c.name.toUpperCase(Locale.ROOT) + "  " + seatLabel(c.seat) + extra);
            }
        } else {
            interiorHud.crew.add("YOU  PILOT");
        }
    }

    /** Draws the orbit HUD (flight or interior) + dock panel + touch overlay. */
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
        updateHudFrontierLines();
        if (touchInput != null) {
            touchInput.setWalkMode(interiorMode);
        }
        if (interiorMode) {
            updateInteriorHud();
            hud.renderInterior(ui, font, boldFont, interiorHud, w, h, s, time);
            OrbitHud.drawInteriorButton(ui, boldFont, w, h, s, interiorButtonLabel());
            if (dockPanelOpen) {
                updateDockPanelState();
                hud.renderDockPanel(ui, font, boldFont, dockState, w, h, s);
            }
            if (touchInput != null && touchInput.isVisible()) {
                OrbitHud.drawTouch(ui, font, boldFont, touchInput, w, h, s);
            }
            return;
        }
        String dockHint = "";
        if (!dockPanelOpen) {
            float dockDist = sim.position.dst(OrbitSimulation.DOCK_POS);
            if (dockDist <= OrbitSimulation.DOCK_RADIUS) {
                dockHint = "E - DOCK AT HELIOS OUTPOST";
            } else if (nearestCand != null && nearestCand.dist <= SandboxWorld.DOCK_RANGE) {
                dockHint = "E - DOCK WITH " + nearestCand.title.toUpperCase(Locale.ROOT);
            } else if (nearestCand != null && nearestCand.dist <= SandboxWorld.DOCK_RANGE * 3f) {
                dockHint = "APPROACH " + nearestCand.title.toUpperCase(Locale.ROOT) + " - " + Math.round(nearestCand.dist) + " m";
            } else if (dockDist <= OrbitSimulation.DOCK_RADIUS * 3f) {
                dockHint = "APPROACH DOCK BEACON - " + Math.round(dockDist) + " m";
            }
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
        String crewLine = crewLine();
        if (cockpitView) {
            // Radar contacts: raiders/targets in red, remote crew ships in cyan, NPC contacts in gold, dock beacon green.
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
                for (SharedOrbitLink.NpcView n : npcViews) {
                    if (n.commandeeredBy < 0) {
                        radarBlips.add(new OrbitHud.Blip(n.x, n.z, Palette.GOLD[0], Palette.GOLD[1], Palette.GOLD[2]));
                    }
                }
            }
            for (TrafficView v : trafficViews) {
                if (v == null || v.contact == null) {
                    continue;
                }
                float[] tc = trafficColor(v.contact.kind);
                radarBlips.add(new OrbitHud.Blip(v.x, v.z, tc[0], tc[1], tc[2]));
            }
            radarBlips.add(new OrbitHud.Blip(OrbitSimulation.DOCK_POS.x, OrbitSimulation.DOCK_POS.z, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2]));
            hud.renderCockpit(ui, font, boldFont, sim, hudTargets, cockpitFrameTexture, w, h, s, time, projector, lobbyCode, dockHint, radarBlips, crewLine);
        } else {
            hud.render(ui, font, boldFont, sim, hudTargets, w, h, s, time, projector, lobbyCode, dockHint, crewLine);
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
        // v1.1 ambient traffic markers: call sign, role and distance on vessels within comms range.
        for (TrafficView v : trafficViews) {
            if (v == null || v.contact == null) {
                continue;
            }
            float dist = sim.position.dst(v.x, v.y, v.z);
            if (dist > Traffic.HAIL_RANGE) {
                continue;
            }
            float[] pt = new float[2];
            if (!projector.project(v.x, v.y + 4f, v.z, pt)) {
                continue;
            }
            float[] col = trafficColor(v.contact.kind);
            float a = Math.max(0.55f, Math.min(0.95f, 1f - dist / (Traffic.HAIL_RANGE * 1.4f)));
            String tag = v.contact.callSign + "  " + v.contact.roleLabel() + "  " + Math.round(dist) + "m";
            float tw = font.width(tag, 0.22f * s) + 16f * s;
            ui.rect(pt[0] - tw * 0.5f, pt[1] - 20f * s, tw, 20f * s, Palette.PANEL[0], Palette.PANEL[1],
                    Palette.PANEL[2], 0.7f * a);
            ui.frame(pt[0] - tw * 0.5f, pt[1] - 20f * s, tw, 20f * s, 1f * s, col[0], col[1], col[2], 0.6f * a);
            ui.line(pt[0], pt[1], pt[0], pt[1] + 10f * s, 1.2f * s, col[0], col[1], col[2], 0.7f * a);
            font.drawCentered(ui, tag, pt[0], pt[1] - 19f * s, 0.22f * s, col[0], col[1], col[2], a);
        }
        if (touchInput != null && touchInput.isVisible() && !starMapOpen && !commsOpen) {
            OrbitHud.drawTouch(ui, font, boldFont, touchInput, w, h, s);
        }
        drawBeltMarkers(w, h, s, projector);
        OrbitHud.drawStarMapButton(ui, boldFont, w, h, s, starMapOpen);
        OrbitHud.drawCareerButton(ui, boldFont, w, h, s);
        OrbitHud.drawGuideButton(ui, boldFont, w, h, s);
        OrbitHud.drawCommsButton(ui, boldFont, w, h, s, commsOpen);
        if (dockPanelOpen) {
            updateDockPanelState();
            hud.renderDockPanel(ui, font, boldFont, dockState, w, h, s);
        }
        if (starMapOpen) {
            updateStarMapState();
            StarMapScreen.draw(ui, boldFont, font, starMapState, w, h, s);
        }
        if (commsOpen) {
            updateCommsState();
            CommsScreen.draw(ui, boldFont, font, commsState, w, h, s);
        }
    }

    private static float[] trafficColor(Traffic.Kind kind) {
        return switch (kind) {
            case PATROL -> Palette.ACCENT;
            case RAIDER -> Palette.RED;
            default -> Palette.GREEN;
        };
    }

    /** Projects shared-belt asteroid markers with resource labels and the current [X] MINE target. */
    private void drawBeltMarkers(float w, float h, float s, OrbitHud.Projector projector) {
        if (link == null || beltView.isEmpty() || starMapOpen || projector == null) {
            return;
        }
        float[] pt = new float[2];
        int shown = 0;
        for (SharedOrbitLink.AsteroidView a : beltView) {
            if (a == null || !a.alive || shown >= 8) {
                continue;
            }
            float d = sim.position.dst(a.x, a.y, a.z);
            if (d > SandboxWorld.MINE_RANGE + 70f) {
                continue;
            }
            if (!projector.project(a.x, a.y, a.z, pt)) {
                continue;
            }
            boolean target = a.id == mineTargetId;
            float[] col = target ? Palette.GOLD : Palette.AMBER;
            float radius = Math.max(5f * s, Math.min(18f * s, 240f * s / Math.max(40f, d)));
            ui.frame(pt[0] - radius, pt[1] - radius, radius * 2f, radius * 2f, 1.4f,
                    col[0], col[1], col[2], target ? 0.95f : 0.5f);
            String label = (target ? "[X] MINE  " : "") + a.resource.toUpperCase(Locale.ROOT)
                    + "  " + Math.round(d) + "m";
            font.drawCentered(ui, label, pt[0], pt[1] + radius + 4f * s, 0.2f * s,
                    col[0], col[1], col[2], target ? 0.97f : 0.78f);
            shown++;
        }
    }

    /** Refreshes destination / cargo / grav-jump HUD lines from the synced simulation + link state. */
    private void updateHudFrontierLines() {
        Planet p = sim.destination;
        if (sim.isVesperDestination() || p == null) {
            hud.destinationLine = "VESPER ORBIT  |  HELIOS REACH";
        } else {
            hud.destinationLine = (sim.systemName + " / " + sim.planetName + " ORBIT  |  "
                    + p.biome.label + " " + p.kind.name()).toUpperCase(Locale.ROOT);
        }
        if (link != null && localState != null) {
            String gravPct = Math.round(Math.max(0f, Math.min(1f, sim.gravCharge)) * 100f) + "%";
            String jumpState;
            if (sim.jumpCooldown > 0f) {
                jumpState = String.format(Locale.ROOT, "IN TRANSIT %.1fs", sim.jumpCooldown);
            } else if (sim.blueprint.count(ShipModule.GRAV) <= 0) {
                jumpState = "NO GRAV DRIVE";
            } else if (sim.power != null && sim.power.pips(ShipPower.Channel.GRAV) <= 0) {
                jumpState = "ROUTE GRAV POWER";
            } else if (sim.gravCharge >= 0.999f) {
                jumpState = "JUMP READY [M]";
            } else {
                jumpState = "CHARGING";
            }
            hud.flightInfoLine = String.format(Locale.ROOT, "CARGO %d/%d  |  GRAV %s  |  %.1f ly  |  %s",
                    localState.cargoUsed, localState.cargoCapacity, gravPct, sim.jumpRangeLy(), jumpState);
        } else {
            hud.flightInfoLine = "";
        }
        if (localState != null && localState.career != null) {
            String line = "CR " + localState.career.credits + "  |  "
                    + (localState.career.backgroundChosen ? localState.career.background.displayName.toUpperCase(Locale.ROOT) : "CHOOSE BACKGROUND [U]")
                    + "  |  CARGO " + localState.tradeCargoUsed + "/" + localState.tradeCargoCapacity;
            if (localState.contrabandRisk > 0f) {
                line += "  |  SCAN RISK " + Math.round(localState.contrabandRisk * 100f) + "%";
            }
            if (localState.activeContractLine != null && !localState.activeContractLine.isEmpty()) {
                line += "  |  " + localState.activeContractLine;
            }
            if (line.length() > 88) {
                line = line.substring(0, 85) + "...";
            }
            hud.careerLine = line;
        } else {
            hud.careerLine = "";
        }
        if (localState != null && localState.guideTitle != null && !localState.guideTitle.isEmpty()) {
            hud.guideTitle = localState.guideTitle;
            hud.guideKey = localState.guideKey == null ? "" : localState.guideKey;
            hud.guideProgress = localState.guideProgress == null ? "" : localState.guideProgress;
        } else {
            hud.guideTitle = "";
            hud.guideKey = "";
            hud.guideProgress = "";
        }
        hud.spotStatus = spotStatusTimer > 0f ? spotStatus : "";
    }

    public void endUi() {
        ui.end();
    }

    /** Places the local ship at an orbital pose (after launch/relaunch or scripted staging). */
    public void placeShip(float x, float y, float z, float yawDeg, float pitchDeg, float rollDeg, float throttle) {
        sim.position.set(x, y, z);
        sim.yawDeg = yawDeg;
        sim.pitchDeg = pitchDeg;
        sim.rollDeg = rollDeg;
        sim.throttle = Math.max(0f, Math.min(1f, throttle));
        sim.speed = sim.minSpeed + sim.throttle * (sim.maxSpeed - sim.minSpeed);
        sim.forward(tmp);
        sim.velocity.set(tmp).scl(sim.speed);
        posCatchup = true;
        snapCamera();
    }

    private boolean posCatchup;

    /** Interior pose setter used by deterministic harness scripts (also publishes to the link). */
    public void setInteriorPoseForScript(float x, float z, float yawDeg, float pitchDeg) {
        walker.setPose(x, z, yawDeg, pitchDeg);
        if (link != null) {
            link.publishInterior(walker.x, walker.z, walker.yawDeg, walker.pitchDeg);
        }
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
