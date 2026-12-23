# AGENTS — aurora

Binding instructions for humans and AI agents working on Aurora Engine / Starfall: Helios Reach.

## Overview
- **Aurora Engine** — Java 21 (source level 17), LibGDX 1.14.2, Gradle 8.13 Groovy DSL multi-project.
- **Android is the primary target**: GLES 3.0, hardware keyboard + mouse primary input, touch secondary.
  Desktop (LWJGL3, OpenGL 3.3 core) is the secondary target and the development/verification host.
- **Everything is generated**: textures, glTF/GLB models, animations, sounds and the world are produced by
  `tools:assetgen` and runtime generators; `assets/generated/` is git-ignored.

## Rules
- Keep `engine:*` modules game-agnostic; game content lives in `game` (`Starfall: Helios Reach`).
- Shaders live in `engine/render/src/main/resources/shaders` and must be valid under **GLES 3.0**
  (`#version 300 es` prelude) and desktop **GL 3.3 core** (`#version 330 core` prelude) from one body.
  Only GLES-3.0-safe GL30 calls are allowed in engine code.
- Update tests alongside code. `./gradlew test` must pass before every commit that touches code.
- Android builds use `local.properties` (`sdk.dir=/root/android-sdk`) and the arm64 `aapt2` override in
  `gradle.properties`. Keep memory settings low (build host has ~3 GB RAM).
- Do not commit `assets/generated/`, `local.properties`, build outputs or screenshots under `desktop/`.

## Current status (v1.1.0)
- v1.1.0 Living Frontier: `engine:sandbox/Traffic` (5 deterministic lane contacts per world — TRADER/PATROL/MINER/
  SMUGGLER/RAIDER, `Action` TRADE/SCAN/BUY_ORE/BUY_CONTRABAND/PAY_TOLL/DEFY, seeded names/callsigns/goods/prices/lanes,
  `contactsFor(universe, sys, body, seed)`, `orbitPose`, `offerSummary`, cached `blueprint()`); `ShipBlueprint.
  patrolCutter()/minerBarge()`; `SandboxWorld` `trafficForPlayer/trafficPrice/trafficCooldown/trafficMessage/
  trafficAmbushTimer/hailBlockReason/hailTraffic`, `hail:<contactId>,<action>` command, `runContrabandScan` shared by
  `scanAtOutpost` and patrol SCAN, ambush kill bounty in `applyOrbitHit`, TreeMap traffic state persisted in optional
  `J|player|ambush|base64msg` and `X|key|seconds` rows, ticked in `stepOrbit` (0.25 s clamp). Per-rig extractors:
  `Structure.rigResource`, `PlanetBase.buffers/rigCarry` (+ synced legacy `buffer/bufferItem/carry`), `extractorRigs`,
  `rigResource`, `rigRateMultiplier` (1.0 primary → 0.4 scarce by rawWeight ratio), `rigCycleBlockReason`,
  `setRigResource`/`cycleRigResource`, `rig:<structureId>[,<itemId>]`; `stepOutposts` per-powered-rig production,
  Cargo Links route all buffer maps, total buffer cap `EXTRACTOR_BUFFER_CAP`; `T|` optional 11th rig column, `B|`
  optional 11th buffer + 12th carry maps (legacy compatible). `engine:gameplay/OrbitSimulation.StationProp` /
  `stationProps()` / `stationYawDeg(t)` / `stationPropWorld(p,t,out)` (core r40, 8 ring segments r8 at radius 82,
  4 wing spheres r12 at ±58/±28, visible cargo pods r9, solar arrays r11, comms mast r10); two-pass push-out collision
  in `update`, 14 dmg, 1.2 s hit cooldown, `OrbitEvent.Type.HIT_STATION`; `OrbitScene` draws visible props in the
  station frame. `engine:ui/CommsScreen` + `OrbitHud.commsButtonRect/At/drawCommsButton` (y=358*s) and
  `OutpostScreen` + `SandboxHud.outpostTouchRect` (six-button column at 132/172/212/252/292/332*s, 36*s high;
  touch vitals at h-342*s) + `SandboxHud` six shortcuts. `game/OrbitSession` `commsOpen`/`commsState`/`refreshTraffic`
  (cached by seed+location), traffic rendering/markers/radar blips, `toggleComms/commsSelect/commsAction/
  commsSelectContact`, H/Up/Down/Enter/E/2/D/Esc keys + `HIT_STATION` FX; `SharedOrbitLink.LocalState` adds
  `worldSeed/orbitTime/trafficMessage/trafficAmbush/trafficCooldown[]/trafficPrice[]` + `requestHail(id, action)`;
  `SandboxSession` fills them and submits `hail:`; `StarfallGame` `State.OUTPOST` (O key, touch button, render in
  script + interactive frames) + scripts `traffic_comms`, `traffic_lanes`, `outpost_rigs`; `Screens.ENGINE_VERSION
  = "v1.1.0"`. 210 tests, 47-image gallery, APK 1.1.0 (versionCode 13).
- v1.0.1 touch fix patch: `TouchInputSource` look Y sign corrected (positive `lookDeltaY` = up, matching mouse);
  `session.touch` visible by default on Android (`showPlatformTouchOverlay` at create/enterSandboxGameplay/startNewGame);
  sandbox HUD draws the touch overlay via `SurfaceSession.drawTouchOverlay`/`Hud.drawTouchOnly`; `GameInputProcessor.
  touchDown` forwards every pointer in PLAYING (multi-touch stick + look + buttons); `GameAction.PAUSE` edge opens
  PAUSED; `Gdx.input.setCatchKey(Input.Keys.BACK, true)` keeps Android Back in-game; tappable CLOSE buttons on
  CareerScreen (`HIT_CLOSE = 90`), CraftingScreen (`HIT_CLOSE = 102`) and ShipyardScreen (`HIT_CLOSE = 101`);
  compact touch HUD layout in `SandboxHud.render` when `showTouchButtons`; `-Dstarfall.touchPreview=true` desktop
  touch QA flag. 187 tests (new `OverlayCloseTest`, updated `GameplayTest` look/mouse-button/look-sensitivity assertions, `UiLogicTest`
  main-menu hit tests). v1.0.1 also fixes `SandboxScreens.mainItemAt` to match the drawn left-column menu
  (`MAIN_MENU_X/W`), makes `GdxInputSource` ignore LibGDX Android touch-as-LEFT mouse buttons (`setTouchPointersReportMouseButtons`)
  with `Launcher` forwarding uncaptured hardware-mouse buttons, adds pause-menu LOOK SENSITIVITY (`LOOK_SENS_STEPS`,
  prefs `look_sensitivity`, scales `TouchInputSource`/`GdxInputSource`/`OrbitTouchInput`/`OrbitSession.addTouchLook`),
  sub-frame button tap latching in both touch sources, and `Screens.ENGINE_VERSION = "v1.0.1"` (keep in sync with
  Gradle version). Pause menu now has 5 rows (RESUME / GRAPHICS / LOOK SENSITIVITY / SAVE GAME / QUIT TO TITLE);
  `Screens.menuItemY` uses 62px pitch for count>4 so it fits the panel.
- v1.0.0 A Living Universe: `engine:sandbox` `FieldGuide` (4 chapters, 13 derived steps, lifetime counters
  `Player.gathered/launched/mined/jumped/traded/commandeered`, optional `V|player|g|l|m|j|t|c` snapshot row, legacy
  derivation in `applyLegacyGuideDefaults`); fleet `ownedShips`/`switchShipBlockReason`/`switchShip` (`ship:<id>`, in-orbit
  relaunch beside the current hull, old hull throttled to 0); `ShipLoot` (4 deterministic containers derived from rooms:
  pilot_case/crew_locker/cargo_crate/toolbox, contents seeded by blueprint name + ship id + kind, `REACH = 2.4`) and
  `SandboxWorld.lootBlockReason`/`lootContainer` (`loot:<containerId>`, aboard player hull + interior + reach + single
  use, optional `L|shipId|ids` snapshot row); `engine:ui` `FieldGuideScreen` (F1/GUIDE overlay: checklist, objective
  card, 12-row controls sheet, `hitTest`), `SandboxHud.guideCardRect/guideTouchRect/drawGuideCard`, `OrbitHud.
  guideButtonRect/At/drawGuideButton`/`guideCardRect(w,h,s,cockpit)`, 6-tab `CareerScreen` (+ `TAB_FLEET`, `fleetRows`,
  `isActiveShip`, `moduleSummary`, SWITCH action), `StarMapScreen` moon rows (`bodyRowCount = planets+moons+1`,
  `beltRowIndex`, `bodyAt`, `rowIndexFor`, `bodyRowHeight` compaction, moon dossier); `game` `StarfallGame` `State.GUIDE`
  (F1/touch from on-foot sandbox or orbit), next-objective cards, guide completion toast watcher (`lastGuideSession/
  lastGuidePlayer/lastGuideWorld`), scripts `field_guide`, `fleet`, `interior_loot`, `star_map_moon`; `OrbitSession`
  `guideOpenRequested`, `nearLoot`/`refreshNearLoot`/`requestLootNow`, interior prompt click/tap, `InteriorScene.
  populate(..., looted, scene)`; `SharedOrbitLink.LocalState` `guideTitle/guideKey/guideProgress`, `lootableShip`,
  `looted`, `requestLoot(id)`; `SandboxSession` fills them. 185 tests, 44-image gallery, APK 1.0.0 (versionCode 11).
- v0.9.0 Paths & Paychecks: `engine:sandbox` career layer (`Background` ×6 traits, `Skill` ×6 use-based ranks 0–4,
  `Faction` ×3 reputation tiers/price favour/questline outcomes, `CareerState` credits/contracts/crew/survey/scan,
  `Contract`/`ContractType`/`ContractBoard` deterministic 10-min boards for BOUNTY/SMUGGLE/SURVEY/TRADE/RAID/COLONY,
  `Market` per-location seeded prices + buy/sell/fence/survey, `CrewMember`/`CrewStation`/`CrewMarket` 4 stations +
  wages, `CareerMath`); 5 new items (38 total: `SHIELD_CARGO_KIT`, `COOLANT`, `MED_VIALS`, `SPICE`, `STIMS`),
  `ShipModule.SHIELD_CARGO` (11 modules) + `ship_shield_cargo.glb`, 32 recipes with new `Recipe.Tab.GOODS` tab;
  `SandboxWorld` v0.9 commands (`background:`, `buy:`, `sell:`, `fence:`, `sellsurvey:`, `survey`, `checkpoint`,
  `contract:accept|abandon|claim,<id>`, `hire:`, `fire:`, `assign:<id>,<station>`, `upgradebase`, `raid:<npcId>`,
  `huntbounty`), `stepCareer(dt)` clock/wages/epoch, hooks in `applyOrbitHit`/`commandeerNpc`/`gunnerFire`/`jumpRange`/
  `placeStructure`/`orbitdock`/`stepOutposts`, optional snapshot rows `time=` + `E|/F|/Y|/Q|/H|` + `B|` tier/owner
  (v0.3–v0.8 compatible); `CareerScreen` (engine:ui) 5-tab overlay (BACKGROUND/CONTRACTS/CREW/MARKET/CAREER) shared
  by keyboard/mouse/touch with geometry tests at 1280x720/1604x720/1920x1080, `SandboxHud` career line + Android
  CAREER button, `OrbitHud` career line + CAREER [K] button, `ShipyardScreen` 10 cards (rowH 41/COLS 10),
  `CraftingScreen` GOODS tab + rowH 45; `StarfallGame` `CAREER` state (`K/N/T/J/U`, auto-open background select for
  fresh characters, scan banner toast) + harness scripts `background_select`, `career`, `career_skills`, `crew`,
  `market`, `contraband_scan`, `colonist_outpost`; `SandboxSession.tick` steps `stepCareer`, `SharedOrbitLink.
  LocalState` carries `career` copy/risk/trade cargo/contract line. Next: v1.0.0+ community & polish — see
  docs/ROADMAP.md.
- v0.8.0 Procedural Frontier: `engine:sandbox/Universe`/`StarSystem`/`Planet` seeded catalogs (3–5 star systems,
  2–5 planets + moons + asteroid belt per system, biome/atmosphere/hazard/palette/raw-resource/scan/survey profiles,
  deterministic per-planet gather rings, light-year route graph); `SandboxWorld` v0.8 state/commands (`jump:`,
  `mine:`, `collect`, per-planet structures/outposts/bases/asteroid fields/cargo/catch-up, optional `U|/P|/T|/S|/K|/B|/D|/G|`
  snapshot extensions, legacy-compatible); `ShipModule.GRAV` + `GRAV_DRIVE_KIT` (27 recipes / 33 items / 10 modules)
  + `ship_grav.glb` + `ShipBlueprint.Stats.jumpRangeLy` + `ShipPower.gravRangeMult`; `StarMapScreen` (engine:ui)
  + `OrbitHud` STAR MAP button / destination / cargo / jump lines + `OrbitSession` map/keyboard/touch routing,
  destination sync, mining beam/markers/status; `OrbitSimulation`/`OrbitScene` destination parameterization
  (planet radius/center/tints, station presence, raider wing, space tint, shared 34-rock belt alignment);
  `TerrainProfile` (engine:world) + parameterized `TerrainField`/`WorldLayout` + `SurfaceScene` palette/water/ambient
  + `SurfaceSession.loadPlanet`/`syncSurfacePlanet` per-planet surfaces; `Environment` space/surface tints;
  `OrbitTouchInput.MINE` (ALT_FIRE), on-foot COLLECT (`V`) + Android BASE touch button; `SandboxHud` planet header,
  planet-specific gather markers and outpost summary; `SandboxSession` host tick steps outposts, location-scoped
  remote ships, `asteroids()`, `requestJump`/`requestMine`; `StarfallGame` scripts `star_map`, `jump`,
  `orbit_mining`, `planet_surface`, `outpost_v2`; snapshot-load outpost catch-up from save-file age (8 h cap).
  Next: v0.9.0 Paths & Paychecks — see docs/ROADMAP.md "North Star".
- Implemented: engine-core, engine-assets, engine-render, engine-physics, engine-world, engine-gameplay (input,
  player controller, VK-7 weapon, enemy AI, interactions/mining, RPG/quests/save, SurfaceSimulation), engine-ui
  (UiBatch, FontAtlas, Hud, Screens), engine-audio (Synth/SoundBank/AudioSystem), game (SurfaceSession + StarfallGame
  state machine + `--script` harness), android (GLES3 + audio + pointer capture/relative mouse + touch overlay),
  tools/assetgen, tools/glslcheck, tools/qc.
- v0.2.1 performance pass: `MOBILE` preset defaults on Android, `PerformanceGovernor` (engine:render, pure logic)
  drives `Renderer.setRenderScale` during interactive play, pause-menu `GRAPHICS: <preset>` switches presets live via
  `Renderer.setQuality` + `SurfaceSession/SurfaceScene.applyQuality`, `common/sky.glsl` `uLowCostSky` cheap path,
  quality-scaled IBL bake sizes and `env_prefilter` sample count. Quality tuning lives in `QualitySettings` presets.
- Keep simulation pure (no GL/Gdx.app) inside engine:gameplay so tests and the headless harness run identical code.
  New gameplay content goes through `WorldLayout`/data so physics, rendering, AI and (future) netcode agree.
- v0.3.0 Sandbox Protocol: `engine:net` (Netty 4.1.93: NetHost/NetClient/RelayServer/LanDiscovery/LobbyCode),
  `tools:relay` relay server, `engine:sandbox` (ShipModule/ShipBlueprint/SandboxWorld), blueprint-driven
  `engine:gameplay/orbit/OrbitSimulation`, `OrbitScene`/`OrbitSession`/`OrbitHud`, `SandboxScreens`/`ShipyardScreen`/
  `SandboxHud`, `SandboxSession` + `StarfallGame` sandbox/multiplayer/orbit states. See docs/MULTIPLAYER.md,
  docs/SANDBOX.md.
- v0.4.0 Shared Orbit & Shipyard Polish: `SandboxWorld` ship orbit pose/throttle + shared `OrbitRaider` wing (4 raiders,
  `stepOrbit`, `applyOrbitHit`, `orbit:`/`orbitdock`/`orbithit:`/`shipstarter`, snapshot `orbit=`/`O|` + throttle
  column, `prepareForHost`), `OrbitTarget` + `OrbitSimulation.setExternalTargets` (`SHARED_HIT` events, no local
  raider AI), `SharedOrbitLink` implemented by `SandboxSession` (host orbit tick + dirty timer, pose uploads at
  12.5 Hz, remote ships, shared hits/kills/dock), `OrbitScene` remote ships + shared raiders, `OrbitSession` remote
  pose smoothing/name tags, parked 3D ships hovering above the outpost pad (`SurfaceSession.populateSandbox`), shipyard
  left panel + right **HANGAR VIEW** bay (framed bay camera `setShipyardBay`, `ShipyardScreen.bayX/Y/W/H`), main-menu
  CONTINUE SANDBOX + host-lobby `L` snapshot load, `OrbitTouchInput` + `OrbitHud.drawTouch` + `GameInputProcessor`
  routing in `ORBIT`.
- v0.5.0 From Scratch (survival crafting & simple ship assembly): `Item`/`Recipe` (24 recipes, prerequisite + Field
  Fabricator station gates)/`GatherNode` (21-node ring, 20 s respawn)/`StructureType` catalogs; `SandboxWorld`
  inventories, crafted history, placed structures, gather cooldowns, `gather:/craft:/install:/place:` commands,
  auto-layout `installModule`, snapshot `I|/C|/T|/G|` + 4-column `next=` (backward compatible), creative-only legacy
  `build:/unbuild:/shipstarter`, launch requires a flight-ready ship; `CraftingScreen` FIELD FABRICATOR UI + `CRAFTING`
  state and E-gather loop; `ShipyardScreen` rewritten as STARBASE SHIPWORKS (8 system cards, INSTALL, live bay,
  FLIGHT READY); structures + gather nodes rendered in `SurfaceSession`; `SandboxHud` SUPPLIES/gather markers/prompt +
  Android CRAFT/SHIPWORKS buttons; `GameInputProcessor.touchDown` touch fix.
- v0.6.0 Cockpit View: `tools/assetgen/UiGen` procedural 1600x720 RGBA canopy frame (`generated/ui/cockpit_frame.png`,
  16:9-safe well positions), `Content.uiTexture`, `OrbitScene.populate(..., hideLocalShip)`, `OrbitHud.renderCockpit`
  (frame UV crop, speed/throttle dials, heading recess, hull/shield/weapon console, 700 m heading-up radar with blips,
  brackets/LOCK, dock prompt, warnings, view button), `OrbitSession` cockpit camera (seat offset, damping, FOV 72-87,
  speed/boost/hit shake/bob, toggle + remembered preference), `StarfallGame` V key + tappable view button + new
  `orbit_cockpit` harness script.
- v0.7.0 Living Ship: `ShipInteriorLayout`/`InteriorWalker` (pure rooms/doorways/windows/stations derived from the
  blueprint + first-person collision walker), `ShipPower` (ENG/WPN/SHD/GRAV pips; balanced 2/2/2/2 = identity balance),
  `TradeOffer` (5 deterministic barter offers), `SandboxWorld` v0.7 state/commands (player aboard/interior/seat +
  active ship, `NpcShip` traders/raiders, board/comeaboard/leaveaboard/pilot/sitgunner/gunner/gunnerfire/trade/
  commandeer/power, snapshot `A|/W|/N|` rows, legacy-load compatible), `OrbitSimulation` effective power stats +
  grav charge + interior coasting, `InteriorScene` procedural hull-panel deck with window cut-outs showing the orbit
  scene + stations + crew avatars + accent lights, `OrbitSession` interior/dock/crew/gunner/power modes,
  `OrbitHud` power allocator (chase + cockpit), dock panel, interior overlay, crew readout, INTERIOR button geometry,
  `OrbitTouchInput` walk mode, `GameInputProcessor` UI click routing + interior touch look, `StarfallGame` F/
  1-4/Tab/[/]/Left-Right/B/T/C/I/L keys, commandeer active-ship relaunch, harness scripts `orbit_interior`,
  `orbit_dock`, `orbit_power` (gallery 28 images). Next: v0.8 Procedural Frontier; v0.9 Paths & Paychecks — see
  docs/ROADMAP.md "North Star".
- Harness scripts: `--script title|menu|hud|combat|scanner|inventory|pause|victory|death|host|join|direct|sandbox|
  shipyard|crafting|orbit|orbit_combat|orbit_cockpit|orbit_interior|orbit_dock|orbit_power|star_map|jump|orbit_mining|
  planet_surface|outpost_v2|background_select|career|career_skills|crew|market|contraband_scan|colonist_outpost|
  field_guide|fleet|interior_loot|star_map_moon|traffic_comms|traffic_lanes|outpost_rigs --shot out.png`; vistas via `--view`. Relay: `./gradlew :tools:relay:run --args="7777"`.
  `--quality MOBILE|LOW|MEDIUM|HIGH|ULTRA` overrides the preset (desktop/harness default HIGH, Android default MOBILE).
- Unit tests: 210 (core 17, assets 5, assetgen 2, audio 2, gameplay 40, net 5, physics 5, render 16, sandbox 71
  incl. FieldGuide/Fleet/Loot/moon/Traffic/Rigs coverage, ui 25 incl. FieldGuideScreen/GuideHud/FleetScreen/CareerScreen/
  OverlayClose/CommsScreen/OutpostScreen geometry and main-menu hit geometry at 3 resolutions, world 8, game 16 incl.
  Career/Fleet/Loot/Traffic local-host + relay e2e). Run `./gradlew test` (includes real TCP loopback Netty tests in
  engine:net + game and `TextureGenSeamTest`).
- Real device available over ADB: `adb -s 127.0.0.1:5555` (moto g play 2026, MT6835, Mali-G57 MC2, Android 16,
  1604×720). Root on-device commands: `adb shell su -c ...` or `sudo chroot /proc/1/root /system/bin/...` from the
  Arch userspace (KernelSU). adbd TCP can be re-enabled with `setprop service.adb.tcp.port 5555` + restart adbd; the
  host key is already in `/data/misc/adb/adb_keys`. Performance telemetry: `adb logcat -s AuroraPerf Aurora
  AuroraAndroid`; force a startup preset by writing `quality_override.txt` into the app files dir
  (`/data/user/0/com.codyedwin.aurora/files/`).
- v0.3.0 gotchas: `Environment.autoExposure` is now honoured by `Renderer` (`quality.autoExposure && env.autoExposure`)
  — space scenes use fixed exposure; `SandboxWorld` prop origins are at the base (rest y = terrain height); host
  player id is 0 (NetHost client ids start at 1); Netty callbacks must be marshalled to the render thread via
  `SandboxSession`'s event queue; joining client snapshots can arrive before the join completion event (use
  `pendingWorld`); relay host rejection must not close the shared relay channel.
- v0.4.0 gotchas: snapshots load both formats — `S|` has 12 columns with throttle since v0.4.0, 11 columns in v0.3.0
  (detect by column count); missing `orbit=`/`O|` rows default to orbit time 0 and the standard raider wing.
  `OrbitSimulation.setExternalTargets(nonNull)` switches to shared mode: never call it with an empty-but-non-null
  list unless you mean "no targets" (standalone raiders stay frozen). `OrbitSession` refreshes targets before
  `sim.update` and uploads poses every 0.08 s; host `SandboxSession.tick` must run every frame while in `ORBIT` and
  `SHIPYARD` so shared orbit clock/raider respawns advance (host only). `SandboxWorld.prepareForHost` clears
  `inOrbit`/throttle. Shipyard layout is left-anchored: use `ShipyardScreen.gridX/gridY/bayX/bayY/bayW/bayH` in both
  drawing and hit-testing; `SurfaceSession.setShipyardBay(active, vpW, vpH, x, y, w, h)` must be set before
  `populateScene` every SHIPYARD frame (the bay camera skips enemies/FX/viewmodel). `sandbox` / `shipyard` harness
  scripts build Alex's Dart; desktop harness hides `OrbitTouchInput` (visible by default on Android). Terrain
  textures are `GL_REPEAT` tiled at 6 m (regolith/basalt), 3.5 m (grass) and 2 m (cobalt); every painter in
  `TextureGen` must use integer wave/noise periods so maps wrap seamlessly — the regolith ripple's `v*1.5` caused the
  v0.4.0 user-reported ground grid seams and is now `v*5`, guarded by `tools/assetgen/TextureGenSeamTest`. Procedural
  textures in `assets/generated/` are git-ignored: if you change a painter, delete the affected `*_albedo/_normal/
  _mask.png` (or run with `--force`) before regenerating so the APK picks up the new maps.
- v0.5.0 gotchas: recipe ids are the output item's lower-case name; `Recipe.ALL` order is topological (prerequisites
  earlier) and `CraftingTest` enforces it. Survival worlds must never use `build:`/`unbuild:`/`shipstarter` (creative
  only) and `orbit:` requires `ship.blueprint.isValid()`; new players start with no ship and empty `Player.items`.
  `installModule` always consumes a kit (even in creative); `canInstall` waives the Starbase Core gate only in
  creative. Structure kit items in inventory are consumed by `placeStructure`; spacing min 2.6 m (4 m for the core).
  Gather nodes live on the y=6 plateau apron; add new nodes to `GatherNode.NODES` (tests assert coverage of every raw
  item and plateau bounds). The on-foot Android touch overlay depends on `touchDown` NOT calling
  `MouseDeltaProviders.markMouseActivity()` (touches must not count as mouse activity) and on CRAFT/SHIPWORKS rects in
  `SandboxHud.craftTouchRect/shipTouchRect` being checked before `session.touch.touchDown`. The `crafting` harness
  script opens the COMPONENTS tab on Power Coupler; `sandbox` seeds Blake's starbase + Alex's inventory directly for
  deterministic screenshots. Docs/ROADMAP.md "North Star" is the binding product direction for v0.7+ (ship
  interiors/docking/power, procedural star systems, Starfield-style paths).
- v0.6.0 gotchas: cockpit frame art is generated into `assets/generated/ui/cockpit_frame.png` (assetgen ui scope runs
  when `ui_font.png` or `cockpit_frame.png` is missing; delete the file to regenerate). `UiGen` well coordinates
  (speed 610,596; throttle 990,596; radar 1320,614; radii 64/64/66) MUST match `OrbitHud.GAUGE_*`/`RADAR_*`; the
  central 16:9-safe design zone is x 160..1440. `OrbitHud.cockpitFrameUv(w,h)` returns {u0,u1} cover-crop for the
  frame; use `cockpitDesignX/Y` to place live UI over design-space art. Cockpit mode hides the local hull via
  `OrbitScene.populate(..., true)` and uses near plane 0.08; chase mode is unchanged. The view button rect
  (`OrbitHud.viewButtonRect`, y=158*s) is checked in `GameInputProcessor.touchDown` ORBIT branch before
  `OrbitTouchInput`; `V` toggles via `StarfallGame.toggleOrbitView` and persists to LibGDX Preferences key
  `starfall/orbit_cockpit`. Script `orbit_cockpit` uses a tuned pose (ship at -20,62,230, pitch -9°) to frame the
  station, asteroids and raiders without the planet-pole ocean specular dome.
- v0.7.0 gotchas: `ShipPower` balanced default 2/2/2/2 MUST stay identity (speed/boost/damage/fire/shield/regen
  multipliers 1.0, grav 0.08/s) or existing balance tests break; starter reactor margin is 0 → 8 pips, extra reactors
  add +1 pip per 12 margin (cap +4). `ShipInteriorLayout` walkability is the union of room/corridor walkRects inset by
  `WALK_RADIUS`; doorway rects intentionally overlap rooms and corridor so the inset union stays connected. Host
  validation lives in `SandboxWorld.applyCommand` (interior clamps to the aboard layout, board/trade/commandeer need
  PILOT + own ship inOrbit + 75 m range, gunnerfire needs GUNNER + owner piloting + WPN online + host cooldown +
  600 m/10° cone, power needs 0..4 per channel and total ≤ capacity); clients only send commands and read snapshots
  via `SharedOrbitLink.localState()/crewAboard()/refreshNpcs()`. `commandeeredBy` is -1 for "still NPC" (host id 0
  is a real player!). Snapshot rows `A|/W|/N|` are optional on load; `next=` stays 4 columns. `OrbitSession`
  distinguishes own-interior (local toggle + `interior:` publish, sim coasts with `sim.interior=true`) from
  aboard-other (host-confirmed via `localState.aboardOwn=false`; auto-walks target interior, F at gunner seat sends
  `sitgunner`, L/E-panel leaves). `GameInputProcessor` checks `OrbitSession.handleUiClick` BEFORE `OrbitTouchInput`
  and the view/interior buttons; INTERIOR button rect sits directly below the view button (y=198*s). In interior mode
  `OrbitTouchInput.setWalkMode(true)` turns the stick into a walk pad and dragging elsewhere calls
  `OrbitSession.addTouchLook`. After `commandeer` the active ship id changes; `StarfallGame` relaunches the
  `OrbitSession` via `sandboxSession.localShipPose/localActiveShipId`. `InteriorScene` needs the fixed-exposure lift
  (`+0.55 EV`) + point lights to pass the ImgCheck clipLow ≤ 0.28 gate; keep that when tuning interior visuals. If
  changing `NpcShip` count, remember `SandboxSessionTest` expects 4 wing raiders + 2 NPC raider targets.
- v1.1.0 gotchas: `Traffic.contactsFor` is a pure function of (universe, system, body, worldSeed) — never store
  contact lists across a location/seed change (`OrbitSession.refreshTraffic` caches on seed+system+body and closes the
  comms panel when it changes). `SandboxWorld.stepOrbit` clamps dt to 0.25 s, so cooldown/ambush tests must tick in
  <=0.25 steps; `hail:` command intentionally returns true whenever the contact/action parses so rejected outcomes
  (insufficient credits, cargo full, channel busy) still broadcast their `trafficMessage`; use `hailTraffic`'s boolean
  for success. Traffic cooldown keys are `player:system:planet:contact`; `J|`/`X|` rows are optional and transient
  state is TreeMap-ordered for deterministic saves; the last comms result line is persisted in `J|` (base64), so
  message rows appear whenever anyone has hailed. `SCAN` reuses `runContrabandScan` (same scanCount/worldTime RNG as
  the outpost checkpoint and increments `career.scanCount`). `Traffic.HAIL_RANGE` is 1400 m; `hailBlockReason` also
  rejects interior/aboard-other/non-pilot seats. Station prop spheres are deliberately spaced so exclusions don't
  overlap (core r40 +4.5, ring r8 at radius 82, wings r12 at ±58,±28, cargo/solar/mast out past ~108 m); if you move
  or resize them re-run `StationPropsTest` and check two-pass relaxation doesn't trap a ship. `OrbitScene` must use
  `OrbitSimulation.stationYawDeg(sim.time)` and `stationProps()` local offsets so visuals and collisions agree; visible
  props only draw when `model` is non-empty and `sim.stationPresent`. Per-rig selection: `extractorRigs` order is by
  structure id and solar power feeds the first `outpostPoweredExtractors`; `rigResource(st)` falls back to primary if
  the stored item isn't in the planet profile; `rigCycleBlockReason` requires surface, same system/body and not
  interior/aboard; `rig:<id>,<item>` uses item ids (`cobalt_ore`), unknown/non-raw items reject; `rig:` returns false
  for non-extractors or unknown rigs. `PlanetBase.buffer`/`bufferItem`/`carry` are legacy mirrors synced by
  `syncLegacyBuffer` after load/step/save — keep them aligned; `B|` field 10 is buffer map, field 11 carry map;
  legacy 7–10 column rows load into the primary buffer. `OutpostScreen.sync` preserves `status`; game sets
  `outpostStatus` separately. Android touch shortcuts: six buttons at 132/172/212/252/292/332*s (36*s high); touch
  vitals moved to `h-342*s`; keep the 40 px pitch, `GuideHudTest`/`OutpostScreenTest` assert non-overlap and
  clearance from the stick top (`h-246*s`).
- v1.0.0 gotchas: Field Guide completion is derived (no progress rows) — keep `V|` counters incremented in
  `gather`/`orbit:`/`mineAsteroid`/`jumpTo`/`tradeWithNpc`/`buyGoods`/`sellGoods`/`commandeerNpc` and keep
  `applyLegacyGuideDefaults` conservative (fresh backgrounds with starting items must not count as gathered).
  `FieldGuide.nextIndex` returns -1 for unknown players/complete guides; `nextLine` returns `GUIDE UNAVAILABLE` then.
  `OrbitHud.guideCardRect` uses y=118*s in chase (below the speed panel/heading) and y=200*s in cockpit
  (below the ship tag block); the GUIDE button sits at y=318*s below CAREER. `StarfallGame.State.GUIDE` renders its own
  overlay branch in both script and interactive frames and returns to `guideReturnState`; F1 is intercepted before the
  orbit Star Map handler so it works with the map open. The completion-toast baseline resets on a new SandboxSession,
  player id, or host world reload — never on client snapshots (clients replace `SandboxSession.world` per snapshot).
  `CareerScreen.TAB_COUNT` is 6 (FLEET = 5) with action counts `{{1},{0}}`; `drawButton` text scale is still 0.2.
  `StarMapScreen.State.selectedPlanet` is a *row index* into planets-with-moons-then-belt: always use `bodyAt`,
  `beltRowIndex`, `rowIndexFor`; `bodyRowRect(int, ...)` (no State) is the legacy fixed-height helper kept for old
  callers/tests; the state-aware `bodyRowRect(st, i, ...)` compacts rows below 30*s into single-line mode. Host
  `ship:<id>` switching requires pilot seat in orbit, no other vessel boarded, not interior, target not active and same
  system/planet; in orbit the target ship relaunches at current pose +(26, 4, 26) and the old hull's throttle is zeroed.
  `loot:<id>` needs `p.interior`, a player-owned ship (`world.ships`), a container present in that hull's layout, distance
  <= `ShipLoot.REACH` from `p.interiorX/Z` and not in `Ship.looted`; NPC ships (`aboardShipId < 0`) reject. Container
  geometry collision matters: spots are sized to fit their rooms (CARGO_CRATE at 4.1,5.6 yaw 0; CREW_LOCKER at -5.9,4.5
  yaw 90; TOOLBOX at 2.0,11.8; PILOT_CASE at -1.9,-5.45) — re-check `ShipLoot` tests and the `interior_loot` script
  framing after moving any of them. `L|shipId|ids` rows are optional; `LootTest` covers legacy loads.
- v0.9.0 gotchas: `join()` creates fresh characters with `career.backgroundChosen=false`; `chooseBackground` applies
  the package exactly once (legacy loads default chosen=true, Trader, 0 cr). Career mutations live only in
  `SandboxWorld` methods/commands; `stepCareer(dt)` is called by `SandboxSession.tick` on the host and returns true
  on epoch/wage changes so snapshots broadcast. `worldTime` is persisted in `time=`; never derive boards from wall
  clock. Snapshot `Y|` skill XP is comma-separated (`Y|pid|x0,x1,...`), `E|` is pipe-separated with limit 14; append
  `B|` tier/ownerId after column 8 (split limit 10). `chooseBackground`/`applyOrbitHit`/`commandeerNpc` progress
  contracts; `checkpoint` command always returns true on the surface (outcome in `career.lastScanResult/message`).
  `crewOffers()` filters out already-hired names — UI offers indices and `hire:<index>` must both go through it.
  `Market` buy prices use `(2 - standing)` so better standing lowers buys and raises sells; fence/survey use
  `standing` directly. `outpostProductionMultiplier` folds tier + founder Engineering skill + Engineer crew; existing
  outpost tests rely on tier 0/rank 0/level 0 being identity. `CareerScreen.drawButton` uses 0.2 text scale and
  `CraftingScreen.rowH` is 45 with max 10 rows; `ShipyardScreen` has 10 systems at rowH 41/gap 3 (720p fit).
  `StarfallGame` auto-opens the BACKGROUND tab for fresh non-script characters; scripts must choose a background or
  set the overlay explicitly. `CareerScreenTest` asserts action/row/tab rects at 1280x720/1604x720/1920x1080.
- v0.8.0 gotchas: `Universe.fromSeed(world.seed)` is a pure deterministic function (Vesper/Helios seed 1867 fixed
  starter terrain; everything else varies with world seed); snapshots carry optional `U|`, extra `S|` columns
  (location/grav/jump/mining), `K|` cargo, `B|` planet base, `D|` asteroid state and planet-scoped `T|`/`G|` extra
  columns — never change the base column order or `S|` blueprint base64 index (11; legacy v0.3 uses 10). `installCell`:
  GRAV uses `0,0,-2` / `0,0,-3`, MINER `2,0,0` (connected via power), CARGO `0,-1,0`; `maxInstallable(GRAV)=2`,
  `maxInstallable(CARGO)=1`, base cargo capacity is 10 so Mining works without a Cargo Bay; WPN pips must be >0 to mine.
  Shared belt node positions mirror `OrbitSimulation.buildField()` with `SandboxWorld.SHARED_BELT_SEED=20261`; keep
  both in sync if you touch either generator. `ShipPower` identity calibration is unchanged (2/2/2/2); `gravRangeMult`
  0 pips = 0, 2 = 1.0, 4 = 1.15, and `Stats.jumpRangeLy = gravDrives==0 ? 0 : 12 + (gravDrives-1)*4`. Host jump
  validation lives in `SandboxWorld.jumpBlockReason/jumpTo`; client pre-checks in `StarMapScreen.jumpBlockReason` must
  stay aligned. `OrbitSession.syncFrontierState` must only `placeShip` on a *changed* host destination (first sync
  keeps the locally launched pose); in linked mode `sim.gravCharge/jumpCooldown` are overwritten from host localState
  each frame, and host `stepOrbit` charges them. `StarMapScreen` layout is tested at 1280x720/1604x720/1920x1080;
  keep row geometry inside the panel. Frontier `TerrainProfile.frontier` places the lake centre 138–164 m from the
  outpost so the 96 m plateau lerp never lifts the lake bed above `WATER_LEVEL`; Vesper's `TerrainField(seed)` path
  must stay bit-identical. `SurfaceSession.loadPlanet` swaps `world`/`sim` and disposes the old streamer; call
  `syncSurfacePlanet` before rendering gameplay (StarfallGame does this in render paths). Per-planet structures/gather
  cooldowns are scoped by `structure.systemId/planetId` and `SandboxWorld.gatherCooldown(sys, body, nodeId)`.
  Outpost production: solar = 3 power, extractor uses 2; powered extractors produce primary raw at 1/12 s into
  buffer (cap 30) or directly into storage when a Cargo Link exists (cap 60 + 40/locker); `catchUpOutposts` caps at
  8 h and is invoked from `StarfallGame` using save-file age (snapshots stay timestamp-free for deterministic
  round-trips). New `ship_grav.glb` must be generated (`:tools:assetgen:run`); `SurfaceScene(seed, null)` is now
  ambiguous — cast `(CollisionWorld) null` or use the `TerrainProfile` constructor.
- v0.2.2 device fixes: `Launcher` applies edge-to-edge cutout mode on Android 15+, registers
  `setOnCapturedPointerListener` for captured mouse look/buttons (`AndroidMouseDelta` implements `MouseDeltaProvider`
  + `MouseButtons`), `GdxInputSource` inverts Y, always writes movement axes and drains look deltas. Engine perf:
  `EnemySystem` distance-gated LOS, `GpuModel` material-merged primitives, renderer terrain/skinned culling, shadow
  cascade caster culling + `uShadowCascadeCount`, fast `TerrainChunk` grid-normal builds + nearest-first streaming.

## Verification
- `./gradlew test` — unit + simulation tests.
- `./gradlew :tools:glslcheck:run` — real EGL/GLES 3.0 shader compilation of every shader pair.
- `scripts/render-gallery.sh` — regenerates `docs/screenshots` (47 images) via the deterministic harness.
- `scripts/verify-headless.sh` — deterministic screenshots + image QC (gallery + smoke) + tests (uses weston/Xwayland).
- `./gradlew :android:assembleDebug && scripts/verify-apk.sh` — APK build + badging/asset inspection.
