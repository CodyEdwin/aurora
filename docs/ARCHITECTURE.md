# Aurora Engine — Architecture

```
game (StarfallGame, SurfaceScene, Content, Vistas)
  ├── engine:world      TerrainField (+ TerrainProfile), Regions, WorldLayout, TerrainChunk, TerrainStreamer, GrassField
  ├── engine:sandbox    Universe/StarSystem/Planet catalogs, SandboxWorld (host-authoritative frontier state), Traffic (v1.1), ShipBlueprint/ShipModule/ShipPower, Item/Recipe/GatherNode/StructureType
  ├── engine:ui         StarMapScreen, CommsScreen, OutpostScreen, OrbitHud/SandboxHud/CraftingScreen/ShipyardScreen/SandboxScreens, UiBatch, FontAtlas
  ├── engine:render     Renderer, RenderScene, Environment, QualitySettings, GpuModel, MaterialLibrary, Camera, GL wrappers, ShaderLibrary
  ├── engine:assets     GltfLoader/GltfAsset, AnimationEvaluator, ImageLoader, HdrLoader, AssetStore
  ├── engine:physics    CollisionWorld, Obb, RayHit, HeightSampler
  ├── engine:core       ECS (World, ComponentType, GameSystem, WorldRunner, TransformSystem), EventBus, Services, FrameTime, Rng, Noise, Aabb, Frustum, Easing, SnapshotIO
  └── engine:{gameplay,ui,audio,net?}   scaffolds (see docs/ROADMAP.md)
desktop  LWJGL3 launcher + harness flags
android  AndroidApplication launcher, assets + jniLibs packaging
tools/assetgen   procedural PBR textures, GLB models, fonts, grass atlas
tools/glslcheck  C EGL/GLES 3.0 shader compile+link validator
tools/qc         ImgCheck.java image QC (single-file Java)
```

## Frame flow (harness / future game loop)
1. `StarfallGame.render()` → `scene.beginFrame()` (resets per-frame batches/lights), advances environment.
2. `SurfaceScene.populate()` streams terrain chunks, submits placed props (one instance batch per model), grass cards,
   lake water plane, nearest lights, ember/dust particles.
3. `Renderer.render(scene, dt)` runs the full pipeline (see RENDERING.md) and writes the final image to the back buffer.
4. Harness: after N warm-up frames `Screenshot.writePng` captures the back buffer and exits.

## ECS (engine:core)
- `World` stores entities in archetype tables keyed by sorted component-type ids. Components live in dense columns;
  structural changes (add/remove) move rows with swap-remove. Queries are cached per component-type set and invalidated
  when a new archetype appears.
- `forEach(...)` supports 1–4 component types with typed callbacks; `destroy()` inside a callback is deferred to the end
  of the outermost iteration; other structural changes during iteration throw (fail fast).
- Entity handles carry a generation counter to prevent ABA reuse; `WorldRunner` runs ordered `GameSystem`s and flushes
  deferred destroys after each system.
- `TransformSystem` recomputes local/world matrices for all entities with `Transform`, resolving `Hierarchy.Parent`
  chains depth-first with cycle protection.
- `SnapshotIO` serialises/restores entities + components as JSON (type by class name) and returns an old→new entity map.

## Assets (engine:assets)
- `GltfLoader` parses `.glb` (JSON + BIN chunks) and `.gltf` (embedded/data-URI/external buffers), all accessor
  component types/strides, meshes with multi-primitives, PBR metallic-roughness materials, textures/images/samplers,
  node hierarchy, skins (inverse bind matrices) and keyframe animations. It generates normals/tangents when missing and
  rejects unsupported features (sparse accessors, morph targets, non-triangle modes) with clear errors.
- `AnimationEvaluator` samples node animations (LINEAR/STEP, shortest-path slerp, cubic-spline value keys) on a pose
  buffer, computes global matrices and skinning matrices.
- `GpuModel.upload` interleaves vertices into static (`pos3,n3,uv2,tangent4`) or skinned (`+joints4,weights4`) layouts
  and creates an instance attribute stream (mat4 + tint, locations 4–8) per primitive.
- `ImageLoader` decodes PNG/JPG through LibGDX Pixmap to RGBA8888; `HdrLoader` decodes Radiance RGBE (flat + RLE).

## Physics (engine:physics)
- `CollisionWorld` combines a `HeightSampler` (the terrain) with yaw-rotated `Obb` colliders.
- `raycast` marches the heightfield with bisection refinement and slabs against boxes (nearest hit wins).
- `groundHeight` returns terrain or box tops within `stepHeight`; `resolveHorizontal` pushes a capsule footprint out of
  boxes along the shallowest axis (3 iterations) and skips low steps so the player can walk up kerbs.
- `WorldLayout.buildColliders` derives box colliders for buildings, containers, wreck hull sections, monoliths and the
  Aurora-7 from the same layout that drives rendering.

## World (engine:world)
See docs/WORLD.md.

## Harness & verification
- Desktop args become system properties (`starfall.view`, `starfall.shot`, `starfall.frames`, `starfall.quality`, …).
- `Screenshot` reads the back buffer via `Pixmap.createFromFrameBuffer` (call inside `render()` before swap).
- `tools/qc/ImgCheck.java` computes luminance mean/std, saturation, edge density, clipping and highlight fractions and
  enforces thresholds so blank/black/blown-out renders fail CI.

## Threading & determinism
- Runtime is single-threaded on the render thread; assetgen uses plain loops (fast enough: ~9 s for all textures/models).
- Terrain, layout, scattering and sampling are pure functions of world coordinates + seed; no global RNG state.


## v0.3.0 additions — multiplayer sandbox modules
- **`engine:net`** (Netty 4.1.93): `Packet` types + `PacketCodec` length-prefixed frame codec; `LobbyCode`
  (`SF-XXXX-XXXX`); `NetHost` (direct server or relay host; join/capacity/code validation; roster; snapshot, state,
  chat and command routing); `NetClient` (direct/relay, join handshake, snapshot/roster/chat/state listeners);
  `RelayServer` (rendezvous relay keyed by passphrase forwarding framed data between host and client slots);
  `LanDiscovery` (UDP beacon/browse).
- **`tools:relay`**: `RelayMain` standalone relay (`:tools:relay:run --args="7777"`).
- **`engine:sandbox`** (pure logic, no GL): `Resource`, `ShipModule`, `ShipBlueprint` (grid, costs, stats, validation,
  serialization), `SandboxWorld` (players, permissions, command parser, props physics, ships, deterministic snapshot
  save/load).
- **`engine:gameplay/orbit`**: `OrbitSimulation` + `OrbitEvent` — arcade flight, weapons, raider AI, asteroids, dock;
  takes a `ShipBlueprint` to derive speed/boost/turn/hull/shield/regen/weapon stats (depends on `engine:sandbox`).
- **`game`**: `SandboxSession` (network coordinator with thread-safe event queue, host/client replication, async join),
  `OrbitScene` (space scene/planet/station/asteroids/assembled ship/raiders), `OrbitSession` (chase cam, FX, audio,
  HUD), `StarfallGame` states `HOST_LOBBY/JOIN_LOBBY/DIRECT_CONNECT/JOINING/PLAYING/SHIPYARD/ORBIT/PAUSED` plus script
  harness (`menu|sandbox|shipyard|host|join|direct|orbit|orbit_combat`), `SurfaceSession.populateSandbox` for remote
  players/props.
- **`engine:ui`**: `SandboxScreens`, `ShipyardScreen` (shared grid geometry helpers for input), `SandboxHud`, `OrbitHud`.
- **`tools:assetgen`**: 9 `ship_*` module GLBs + `planet_vesper` sphere.
- Module dependency graph: `engine:net → engine:core`; `engine:sandbox → engine:core`; `engine:gameplay → engine:sandbox`;
  `game → engine:net, engine:ui, ...`; `tools:relay → engine:net`.

## v0.4.0 additions — shared orbit, hangar bay & persistence
- **`engine:sandbox/SandboxWorld`**: ship orbit pose (`inOrbit`, x/y/z, yaw/pitch/roll, `throttle`), shared
  `OrbitRaider` wing (`ORBIT_RAIDER_COUNT = 4`, 42 HP, 14 s respawn), deterministic `orbitRaiderPose` patrol, host
  `stepOrbit(dt)` (clamped 0.25 s steps), `applyOrbitHit` validation/clamping, `orbitTime`/`orbitKills`, commands
  `orbit:`/`orbitdock`/`orbithit:`/`shipstarter`, snapshot sections `orbit=` and `O|` plus throttle column in `S|`
  (backward compatible with v0.3.0), and `prepareForHost(name)` for CONTINUE/lobby snapshot import.
- **`engine:gameplay/orbit`**: new `OrbitTarget` view; `OrbitSimulation.setExternalTargets(list)` enables shared mode
  (internal raiders frozen, aim-cone firing emits `OrbitEvent.Type.SHARED_HIT` with id + per-shot damage, no local HP
  mutation); `OrbitEvent.Type.SHARED_HIT`.
- **`engine:gameplay/input/OrbitTouchInput`**: pure `InputSource` touch flight controller (floating left stick steering
  via look deltas, seven buttons FIRE/BOOST/DOCK/THR_UP/THR_DOWN/ROLL_L/ROLL_R, multi-touch pointer map, layout
  geometry for the HUD; 4 JUnit tests).
- **`game`**: `SharedOrbitLink` bridge interface; `SandboxSession` implements it plus host `stepOrbit`/dirty timer and
  client orbit clock prediction; `OrbitScene.populate(sim, scene, remoteShips, targets)` and shared `poseTransform`/
  `drawShip`; `OrbitSession` target refresh, 12.5 Hz pose upload, remote pose smoothing, SHARED_HIT routing, remote
  name tags, touch binding; `SurfaceSession.setSandboxPresentation` hides the static Aurora-7 and draws parked ships
  (local centre + crew flank pads) hovering above the pad; `SurfaceSession.setShipyardBay` drives the framed 3/4 bay
  presentation camera with auto-fit from live blueprint bounds, bay-rectangle projection offset and fill light;
  `StarfallGame` CONTINUE SANDBOX, host lobby `L`, orbit touch routing in `GameInputProcessor`.
- **`engine:ui`**: `SandboxScreens` six-row menu (CONTINUE + `mainItemEnabled`, fit-tested geometry) and host lobby
  footer `L - load save`; `ShipyardScreen` left-anchored working panel + right HANGAR VIEW bay (`bayX/Y/W/H`,
  `panelCenterX`, grid `gridX = 294*s`); `OrbitHud` shared target list + static `drawTouch` overlay drawing.
- Module dependencies unchanged; all orbit/world logic remains GL-free and covered by unit tests.

## v0.5.0 additions — survival crafting, starbases & STARBASE SHIPWORKS
- **`engine:sandbox` catalogs:** `Item` (RAW/REFINED/COMPONENT/SHIP_KIT/STRUCTURE, 30 items), `Recipe` (24 recipes,
  output-id recipe ids, `Station.HAND|FABRICATOR`, `Tab.SURVIVAL|COMPONENTS|SHIP_KITS|STRUCTURES`, prerequisite recipe
  lists, tabs, `byId/forOutput/inTab`), `GatherNode` (21 static plateau nodes with yield/respawn/radius + `nearest`),
  `StructureType` (model/scale/flavour/glow metadata, `fromItem`).
- **`engine:sandbox/SandboxWorld`:** per-player `items` + `crafted`, `Structure` map + `nextStructureId`, gather
  cooldown map, `recipeUnlocked/recipeStationReady/canCraft/recipeBlockReason/craft`, `gather/stepGather`,
  `maxInstallable/installCell/installedCount/canInstall/installModule` (auto-layout valid `ShipBlueprint`),
  `placeStructure` (inventory + spacing validation), `hasStructure/structureCount`, `isFlightReady/flightReadinessIssues`,
  commands `gather:/craft:/install:/place:` with creative-only `build:/unbuild:/shipstarter`, snapshot `I|/C|/T|/G|`
  + 4-column `next=` (backward compatible loading), `prepareForHost` structure id safety.
- **`game/SandboxSession`:** host `stepGather` with dirty flag, client cooldown prediction, `hasFlightReadyShip`,
  command helpers `gatherNode/craftRecipe/installModule/placeStructure`; `ensureOrbitShip` is a no-op (no free ship).
- **`engine:ui`:** new `CraftingScreen` (tabs/rows/detail/buttons + geometry helpers `tabAt/recipeAt/hitTest/
  craftButtonRect/placeButtonRect`, `categoryColor/rowStatus/canPlace/inventorySummary/nextGoal`); `ShipyardScreen`
  rewritten as STARBASE SHIPWORKS (`SYSTEMS`, `systemAt/installButtonAt/systemOrInstallAt/installButtonRect`, title/
  flavour/effects copy, bay helpers kept for the camera); `SandboxHud` SUPPLIES/gather markers/prompt/Android shortcut
  buttons (`craftTouchRect/shipTouchRect`) and status toast repositioning.
- **`game`:** `StarfallGame` state `CRAFTING` (+ `C` shortcut, key/pointer/touch routing, `crafting` harness script),
  E-gather integration in sandbox update, launch gating in `launchOrbit`, setup scripts seed structures/inventory;
  `SurfaceSession.populateSandbox` draws placed structures (with glow lights) and gather nodes (tinted models, dimmed
  while depleted, proximity glow); `GameInputProcessor.touchDown` no longer marks touches as mouse activity so the
  on-foot Android overlay + CRAFT/SHIPWORKS buttons work.
- **Tests:** `CraftingTest` (5), `SandboxSessionTest` survival relay flow (1 new, 5 total), `UiLogicTest` (1 new, 5 total),
  updated `SandboxTest`/`SandboxSessionTest`; 110 tests total.
- **Roadmap:** docs/ROADMAP.md now carries the Starfield-inspired "Living Universe" north star (v0.6 cockpit/interiors/
  docking, v0.8 procedural star systems/multi-planet/outposts, v0.9 paths/credits/factions/contracts/smuggling/
  bounty hunting, P2P hosting + community tooling).

## v0.6.0 additions — first-person cockpit view
- **`tools/assetgen/UiGen`**: procedural cockpit canopy frame renderer (Java2D → 1600x720 ARGB PNG
  `generated/ui/cockpit_frame.png`): transparent canopy window with glass lip/reflections, gunmetal A-pillars with
  cyan conduit strips/rivets/caution chevrons, sensor brow, dashboard with light strip, raised binnacle hood and three
  recessed instrument wells at shared design coordinates (speed 610,596; throttle 990,596; radar 1320,614) inside the
  16:9-safe centre (x 160..1440). Wired into `Main` ui scope; guarded by `CockpitFrameTest`.
- **`game/Content`**: `uiTexture(name)` loads/caches generated UI PNGs as clamped, mipmapped `GpuTexture`s (disposed
  with Content).
- **`game/OrbitScene`**: `populate(..., boolean hideLocalShip)` skips drawing the local blueprint hull in cockpit mode
  while remote ships, raiders, station, planet, asteroids and FX still draw.
- **`engine/ui/OrbitHud`**: cockpit constants + pure geometry helpers (`cockpitFrameUv`, `cockpitDesignX/Y`,
  `cockpitScaleX`, `viewButtonRect/At`, `Blip`); `renderCockpit(...)` composites the frame and live instruments
  (speed/throttle dials with arcs + needles, boost arc, heading recess, hull/shield/weapon console, 700 m heading-up
  radar with blips, ship/score/lobby text, reticle, target brackets, dock marker/prompt, damage warning, hint);
  `drawViewButton` shown in both views; chase hints mention `V cockpit`.
- **`game/OrbitSession`**: `cockpitView` state + `isCockpitView/setCockpitView/toggleCockpitView`; cockpit camera in
  `updateCamera` (seat-local offset rotated by ship orientation, faster damping, FOV 72→87 with throttle/boost, speed/
  boost/hit shake + bob, near 0.08); `populateScene` passes `cockpitView` as hideLocalShip; `drawHud` builds radar
  blips (targets red, remote ships cyan, dock green) and calls `renderCockpit` in cockpit mode; `snapCamera` resets the
  right FOV base.
- **`game/StarfallGame`**: `cockpitPreferred` loaded/saved via `Gdx.app.getPreferences("starfall")`; `toggleOrbitView`;
  `V` in ORBIT; tappable view-button check in ORBIT `touchDown` before `OrbitTouchInput`; new `orbit_cockpit` harness
  script (deterministic pose near station/asteroids/raiders; adds gallery image).
- **Tests:** `tools/assetgen/CockpitFrameTest` and `UiLogicTest.cockpitFrameUvDesignMappingAndViewButtonGeometry`
  (112 tests total). No shader or network protocol changes.

## v0.7.0 additions — Living Ship
- **`engine:sandbox/ShipInteriorLayout`**: deterministic deck synthesis from a `ShipBlueprint` (module counts decide
  engineering/cargo/crew rooms; cockpit always). Exposes `Room` (rect, ceiling, windows, stations), overlapping
  `walkRects` (rooms + corridor + doorway thresholds), `canStand/clamp`, `roomAt`, `nearestStation`, `accent`, and
  shared constants (`WALK_RADIUS`, `EYE_HEIGHT`, room rects). Pure data, no GL/Gdx.
- **`engine:sandbox/InteriorWalker`**: pure first-person walker (yaw/pitch, WASD/strafe, sprint, pitch clamp,
  axis-separated sliding collision, out-of-bounds clamp, room tracking, nearest station, forward vector).
- **`engine:sandbox/ShipPower`**: four channels (ENG/WPN/SHD/GRAV), 0..4 pips, capacity `8 + clamp(floor(max(0,
  powerMargin)/12), 0, 4)`, balanced default 2/2/2/2 identity multipliers, `adjust/setPips/applyRaw/parse/copy`,
  effect accessors for speed/boost/drain/weapons/fire rate/damage/shield capacity/regen/grav rate, `serialize`,
  `summary`. `engine:sandbox/TradeOffer`: five deterministic barter offers with `canAfford/apply`.
- **`engine:sandbox/SandboxWorld`**: `Seat { NONE, PILOT, GUNNER, PASSENGER }`, player `activeShipId/aboardShipId/
  interior/interior pose/seat`, `Ship.power()` + `gunnerCooldown`, `NpcShip` (2 traders + 2 raiders; deterministic
  `orbitNpcPose`, hp, captured, commandeeredBy = -1 sentinel), `ShipBlueprint.raiderSkiff()/traderHauler()`,
  `ShipBlueprint.copyFrom`, `playerShip` active-ship selection, `blueprintAboard/layoutAboard/playersAboard/
  isPilotingOwnShip`, host-validated command handlers for `interior:/pilot/board:/comeaboard:/leaveaboard/sitgunner/
  gunner:/gunnerfire:/trade:/commandeer:/power:`, updated `orbit:`/`orbitdock`/`applyOrbitHit` (NPC ids ≥ 100)/
  `stepOrbit` (gunner cooldowns, NPC ensure)/`removePlayer`/`prepareForHost`, optional snapshot rows `A|/W|/N|` +
  legacy normalization. Pure logic; 14 new tests (interior, power, world).
- **`engine:gameplay/orbit/OrbitSimulation`**: mutable effective `maxSpeed/boostMult/shieldRegen/shotDamage/
  fireCooldownTime/maxShield` derived from `power` (`setPower/adjustPower/weaponsOnline/gravReady`), `gravCharge`,
  `interior` coasting flag (helm controls/weapons/dock ignored while walking, ship keeps velocity). Default
  allocation leaves every base value identical. `engine:gameplay/input/OrbitTouchInput` gains `walkMode`
  (stick → `InputState.moveX/moveY` instead of look deltas).
- **`engine:ui/OrbitHud`**: `PowerHit`, `DockPanelState`, `InteriorHudState`; power widget constants + geometry
  (`powerPanelRect/RowRect/ButtonRect/RowAt/Hit`, `drawPowerWidget`) in chase (left column) and cockpit (left window
  design 188,270..498,436); dock panel geometry/actions/offers/hit testing (`dockPanelRect/CloseRect/ActionRect/
  OfferRect/ActionCode/ActionLabel/dockHit/tradeCostLabel/renderDockPanel`), interior overlay (`interiorRoomPanelRect/
  CrewPanelRect/PromptRect/renderInterior`), INTERIOR button geometry (`interiorButtonRect/At/drawInteriorButton`),
  crew line on both flight dashboards. All GL-free geometry tested.
- **`game/InteriorScene`**: procedural deck renderer from the layout using generated models only (hull-panel slabs/
  walls with window + doorway openings, terminal/reactor/engine/crate/seat/table stations, pathfinder crew avatars,
  room-accent point lights; 5 lights total). No new shaders/GLBs.
- **`game/OrbitSession`**: interior mode (own or host-confirmed aboard another vessel), walker + camera carried by
  the ship pose, interior HUD/prompt/crew updates, pose publish throttle, dock candidate discovery + panel state +
  actions (B/T/C/I/L/click), power selection/adjust with optimistic publish + host confirm/revert, gunner aim/volley
  from the interior camera, NPC hull rendering, exposure lift while inside, commandeer relaunch support.
- **`game/SharedOrbitLink` / `SandboxSession`**: nested `RemoteShip` extensions (shipId/crewCount/pilotName),
  `NpcView`, `CrewMember`, `LocalState`; default interface hooks implemented by `SandboxSession` (NPC refresh, local
  state, crew list, interior/power publish, request commands, shared power); `localActiveShipId/localShipPose` for
  relaunch. Pure relay plumbing, no wire framing changes (commands/snapshots carry the new payloads).
- **`game/StarfallGame`**: ORBIT key routing (`V`, `F`, `1-4`, `Tab`, brackets/arrows, dock `B/T/C/I/L`), UI click
  routing before `OrbitTouchInput`, interior touch look drag, walk-mode toggle, dock panel swallow, active-ship
  change detection → `relaunchOrbitForActiveShip`, new scripts `orbit_interior`, `orbit_dock`, `orbit_power`.
- **Tests (130 total, +18):** `ShipInteriorTest` (3), `ShipPowerTest` (3), `LivingShipWorldTest` (4),
  `OrbitPowerInteriorTest` (3), `OrbitTouchInputTest` walk mode (+1), `UiLogicTest` (+3), relay e2e
  `livingShipInteriorDockingMultiCrewPowerTradeAndCommandeerAcrossRelay` (+1); `SandboxSessionTest` shared-orbit
  target count updated to 4 wing + 2 NPC raiders.

## v0.8.0 additions — Procedural Frontier

- **`engine:sandbox/Universe`, `StarSystem`, `Planet` (pure catalogs):** deterministic `Universe.fromSeed(seed)`
  generates 3–5 star systems, each 2–5 primary planets, 0–2 moons per planet (at least one moon per system) and an
  asteroid belt. Planets carry biome/atmosphere/hazard enums, gravity/temperature/radius/orbit, terrain/accent/sky/
  ocean palettes, six raw-resource weights, `hasStation`/`raiderCount`/`asteroidDensity`, scan/survey copy and a
  deterministic 21-node gather ring (`Planet.generateNodes`; Vesper keeps `GatherNode.NODES`). Systems carry map
  coordinates for the light-year route graph.
- **`engine:sandbox/SandboxWorld` (v0.8 state):** per-player `systemId/planetId`; per-ship location, `gravCharge`,
  `jumpCooldown`, `miningCooldown`, cargo hold; planet-scoped `Structure.systemId/planetId`; `PlanetBase` storage/
  buffer/carry/simulatedSeconds; per-system `AsteroidNode` fields mirroring `OrbitSimulation.buildField()` (seed
  20261); `jumpBlockReason/jumpTo`, `miningBlockReason/mineAsteroid`, `stepOutposts/catchUpOutposts/collectBase`,
  `gather`/`stepGather` per planet. New commands `jump:<sys>,<planet>`, `mine:<id>`, `collect`; optional snapshot
  rows `U|/K|/B|/D|` and extended `P|/T|/S|/G|` columns (legacy v0.3–v0.7 compatible).
- **`engine:sandbox/ShipModule/Item/Recipe/ShipBlueprint/ShipPower`:** `GRAV` module, `GRAV_DRIVE_KIT`, three new
  recipes (27 total: Grav Drive, Ore Extractor, Cargo Link), `Stats.jumpRangeLy/gravDrives/miners`,
  `ShipBlueprint.jumpRangeLy`, `ShipPower.gravRangeMult`.
- **`engine:gameplay/OrbitSimulation`:** `setDestination(Universe, system, body)` (planet radius/center/tints,
  station presence, sky/asteroid tints, raider wing rebuilt from profile; Vesper unchanged), `jumpRangeLy()`,
  `jumpCooldown` decay, `isVesperDestination()`. `OrbitTouchInput` adds `MINE` (ALT_FIRE).
- **`engine:world/TerrainProfile`, `TerrainField`, `WorldLayout`:** immutable profile with `VESPER` baseline and
  `frontier(...)` builder; frontier height/splat/water functions; frontier layout (landing pad, ship, seeded
  crystals/rocks/flora, survey beacon, fauna).
- **`engine:render/Environment`:** `spaceTintR/G/B` for orbit atmospheres and `surfaceSkyTintR/G/B` for surface
  biome tinting (defaults 1 preserve Vesper).
- **`engine:ui/StarMapScreen`:** State + static geometry/hit-testing (`panelRect`, `systemRowRect`, `bodyRowRect`,
  `closeButtonRect`, `jumpButtonRect`, `hitTest`), route validation (`jumpBlockReason`, `travelSeconds`), overlay
  drawing. `OrbitHud` adds `starMapButtonRect/At/drawStarMapButton`, destination/cargo/spot strings and updated
  control hints. `SandboxHud` adds location header, planet-specific gather markers, outpost summary, COLLECT touch
  button; `ShipyardScreen` adds GRAV (9 cards, retuned row metrics).
- **`game/OrbitScene`, `OrbitSession`, `SharedOrbitLink`, `SandboxSession`:** destination-aware scene drawing;
  Star Map/Esc/Enter/J/WASD/X routing and map-button click priority; shared-belt refresh (0.15 s cadence), mining
  targeting/beam FX/status; host destination-change detection (`placeShip` at host pose on arrival); `LocalState`
  gains universe/planet/location/grav/jump/cargo/mining flags and ship pose; `AsteroidView`, `asteroids()`,
  `requestJump/requestMine`; host tick steps outposts; remote ship list filtered by location.
- **`game/SurfaceScene`, `SurfaceSession`, `StarfallGame`:** profile-based world construction, water/sky/particle
  palettes, `loadPlanet` rebuild + streamer disposal, per-planet structures/nodes/remote-player filters;
  `syncSurfacePlanet` on gameplay render/enter/landing; V/\`collect\`, Android COLLECT tap; save-file age catch-up;
  scripts `star_map`, `jump`, `orbit_mining`, `planet_surface`, `outpost_v2`.
- **`tools:assetgen/ModelGen`:** `ship_grav` GLB.
- **Tests (147 total, +17):** `UniverseTest` (2), `FrontierWorldTest` (6), `OrbitFrontierTest` (2), `FrontierTerrainTest`
  (3), `StarMapScreenTest` (2), `FrontierSessionTest` (2 incl. real relay e2e); updated `CraftingTest`/`SandboxTest`/
  `UiLogicTest` catalog counts (27 recipes, 10 modules, 9 shipyard cards).

## v0.9.0 additions — Paths & Paychecks
- **`engine:sandbox` career model (pure Java):** `Background` (six origins with starting credits/items/standing/skill
  XP and persistent modifier fields), `Skill` (COMBAT/TRADE/SURVEY/SMUGGLING/ENGINEERING/PILOTING, rank thresholds
  40/110/220/400, rank 0–4), `Faction` (HELIOS_AUTHORITY/FREE_TRADERS/BLACKWAKE, tiers, standing price favour,
  milestone questline outcomes at 30/70), `CareerState` (credits, reputation, skill XP, active contracts, crew roster,
  survey data, surveyed bodies, outcomes, last checkpoint result, deep `copy()`), `Contract`/`ContractType`/
  `ContractBoard` (deterministic per-location/epoch offers, 10-minute rotation), `Market` (per-location seeded price
  factors, buy/sell/fence/survey prices folded with standing, background, skills and crew), `CrewMember`/
  `CrewStation`/`CrewMarket` (station bonuses, rotating recruits, wages), `CareerMath` (seed mixing).
- **`Item`/`ShipModule`/`Recipe`:** +5 items (SHIELD_CARGO_KIT, COOLANT, MED_VIALS, SPICE, STIMS → 38 items),
  `ShipModule.SHIELD_CARGO` (11 modules, install cell `0,-1,1`), 32 recipes with a new `Recipe.Tab.GOODS` tab.
- **`SandboxWorld`:** `Player.career`; `worldTime`/`raidCount`; `PlanetBase.tier/ownerId`; `NpcShip.raidCooldown`;
  `stepCareer(dt)` (clock, bounty cooldown, contract epoch change detection, wage payroll/quit); `chooseBackground`,
  `addReputation`+milestones, `addSkillXp`; contract offers/accept/abandon/claim/progress; buy/sell/fence/sell-survey;
  `survey`; `inspectionChance`/`scanAtOutpost`/`contrabandUnits`; `crewOffers`/`hireCrew`/`fireCrew`/`assignCrew`/
  `maxCrew`; `upgradeOutpost`/`outpostUpgradeCost`/`outpostBonusStorage`/`outpostProductionMultiplier` (tier + owner
  Engineering skill + Engineer crew); `raidShipping`/`raidBlockReason`; `huntSurfaceBounty`. Hooks: `applyOrbitHit`
  (kills/captures), `commandeerNpc` (capture bonus), `gunnerFire` (crew + Combat multipliers), `jumpRange` (Piloting),
  `placeStructure` (owner/xp/colony), `orbitdock` (checkpoint scan), `stepOutposts` (multiplier). Commands:
  `background:`, `buy:`, `sell:`, `fence:`, `sellsurvey:`, `survey`, `checkpoint`, `contract:*`, `hire:`, `fire:`,
  `assign:`, `upgradebase`, `raid:`, `huntbounty`. Snapshots append `time=`, `E|/F|/Y|/Q|/H|` and `B|` tier/owner.
- **`tools:assetgen/ModelGen`:** `ship_shield_cargo` GLB (baffled hold with emitter cage/cyan dampener strips).
- **`engine:ui`:** `CareerScreen` (five tabs, static panel/tab/row/action geometry, `hitTest`, `actionCounts`,
  `contractRows`/`crewRows`/`rowCount`, `hudLine`, `drawScanBanner`); `SandboxHud` career line + `careerTouchRect`
  (Android CAREER button); `OrbitHud` `careerLine` + `careerButtonRect/At/drawCareerButton`; `ShipyardScreen` 10 cards
  (rowH 41, gap 3, COLS 10) + SHIELD_CARGO copy/colour; `CraftingScreen` GOODS tab colours + rowH 45.
- **`game`:** `StarfallGame` `CAREER` state (open from surface/orbit, auto-open for fresh characters, keyboard/mouse/
  touch action routing, scan banner toast via career `scanCount`, 7 harness scripts); `SandboxSession.tick` steps
  `stepCareer`; `SharedOrbitLink.LocalState` carries `career` copy, contraband risk, trade cargo and contract line;
  `OrbitSession` career line/button request.
- **Tests (165 total, +18):** `CareerTest` (14), `CareerScreenTest` (2), `CareerSessionTest` (2 incl. relay e2e);
  updated catalog-count assertions in `CraftingTest`/`SandboxTest`/`UiLogicTest`.

## v1.1.0 additions — Living Frontier
- **`engine:sandbox` — `Traffic` (pure):** `Kind` ×5 (TRADER, PATROL, MINER, SMUGGLER, RAIDER), `Action` ×6 (TRADE,
  SCAN, BUY_ORE, BUY_CONTRABAND, PAY_TOLL, DEFY), `Contact` (id, kind, faction, name, callSign, shipName, hailLine,
  goods, itemCount, basePrice, phase, radius, altitude, angularSpeed, primaryAction/altAction, cached blueprint);
  `contactsFor(universe, systemId, planetId, worldSeed)` seeds names/callsigns/offers/lanes via
  `CareerMath.hash(seed, system*7919+body, 5500)`; `orbitPose(contact, t, out)` circles the relay station;
  `offerSummary`. `ShipBlueprint.patrolCutter()`/`minerBarge()`. `SandboxWorld` traffic state: TreeMap
  `trafficCooldowns`/`trafficAmbush`/`trafficMessages`, `trafficForPlayer`, `trafficPrice`, `trafficCooldown`,
  `trafficMessage`, `trafficAmbushTimer`, `hailBlockReason`, `hailTraffic`, `hail:` command; `runContrabandScan`
  factored out of `scanAtOutpost` so patrol SCAN shares the deterministic checkpoint roll; ambush kills pay
  `TRAFFIC_AMBUSH_KILL_CREDITS` in `applyOrbitHit`; optional `J|`/`X|` rows; `stepOrbit` ticks cooldowns/ambushes.
- **`engine:sandbox` — per-rig extractors:** `Structure.rigResource`; `extractorRigs`, `rigResource`,
  `rigRateMultiplier`, `rigCycleBlockReason`, `setRigResource`, `cycleRigResource`, `rig:` command; `PlanetBase`
  `buffers`/`rigCarry` maps with `syncLegacyBuffer`/`baseIsEmpty`; `stepOutposts` produces per-powered-rig resources
  and routes all buffers through Cargo Links; optional 11th `T|` column and 11th/12th `B|` columns.
- **`engine:gameplay` — `OrbitSimulation`:** `StationProp` (model, local xyz, radius, modelScale, yawDeg),
  `STATION_PROPS`, `stationProps()`, `stationYawDeg(time)`, `stationPropWorld(prop, t, out)`, two-pass collision in
  `update` (push-out, 14 damage, 1.2 s hit cooldown, `OrbitEvent.Type.HIT_STATION`). Validated `stationPresent=false`
  skips props.
- **`engine:ui`:** `CommsScreen` (State/Row, panel/left/right/row/detail/close/action/alt rects, state-aware
  `hitTest`, draw with wrapped copy and status/cooldown/ambush lines); `OutpostScreen` (`sync(State, world, playerId)`
  builds rows/power/storage/buffer/selected copy; `rigRowHeight` compacts many rigs; rects/hitTest/draw);
  `OrbitHud.commsButtonRect/At/drawCommsButton` (y=358*s below GUIDE) + updated control hints;
  `SandboxHud.outpostTouchRect` (y=332*s) + six-button touch column + relocated touch vitals (`h-342*s`).
- **`game`:** `OrbitSession` traffic views refresh from `LocalState` (seed/clock cached by location key), traffic
  blueprint rendering in `populateScene`, call-sign/role/distance markers + radar blips, `commsOpen`/`commsState`,
  `toggleComms/commsSelect/commsAction/commsSelectContact`, H/Up/Down/Enter/2/Esc key routing, mouse/touch routing,
  comms panel drawing, `HIT_STATION` FX; `SharedOrbitLink.LocalState` traffic fields + `requestHail(contactId, action)`;
  `SandboxSession` fills prices/cooldowns/messages/ambush and submits `hail:<id>,<action>`;
  `OrbitScene.populate` draws visible station props parented to the station frame; `StarfallGame` `State.OUTPOST`
  (O key, touch button, outpostKey/outpostClick/outpostCycle/syncOutpost, script + interactive render branches) and
  scripts `traffic_comms`, `traffic_lanes`, `outpost_rigs`; H key forwarded to OrbitSession.
- **Tests (210 total, +23):** `TrafficTest` (7), `RigsTest` (5), `StationPropsTest` (4), `CommsScreenTest` (2),
  `OutpostScreenTest` (3), `TrafficSessionTest` (2, local-host + real relay e2e), plus updated existing counts
  (sandbox 71, gameplay 40, ui 25, game 16).

## v1.0.0 additions — A Living Universe
- **`engine:sandbox` — `FieldGuide` (pure):** `Chapter` ×4 (FIRST_STEPS, SHIPWRIGHT, FRONTIER, LIVING), `Step` with
  `id/title/hint/key`, 13 statically ordered steps; `isDone(world, playerId, step)` derives completion from real
  state (background chosen, structures by owner, blueprint cells/validity, career fields, crew/outpost tier,
  `surveyedBodies`) plus `Player.gathered/launched/mined/jumped/traded/commandeered` counters; `doneFlags`,
  `completedCount`, `nextIndex`, `nextStep`, `progress`, `isComplete`, `nextLine`, `stepsIn`. `SandboxWorld` bumps
  the counters in `gather`, `orbit:` accept, `mineAsteroid`, `jumpTo`, `tradeWithNpc`/`buyGoods`/`sellGoods`,
  `commandeerNpc`; `V|player|g|l|m|j|t|c` is an optional snapshot row and `applyLegacyGuideDefaults` fills counters
  for v0.3–v0.9 saves.
- **`engine:sandbox` — fleet & loot:** `ownedShips`, `switchShipBlockReason`, `switchShip` (`ship:<id>`) swap the
  active hull using the existing `Player.activeShipId`; in orbit the target relaunches beside the current ship and
  the old hull throttles to 0. `Ship.looted`; `ShipLoot` (pure) defines `ContainerKind` ×4 (PILOT_CASE, CREW_LOCKER,
  CARGO_CRATE, TOOLBOX) with `containers(layout)`, `find`, `nearest`, `distanceTo`, deterministic `items(bp, shipId,
  kind)` seeded by blueprint name + ship id + kind, and `summary`; `lootBlockReason`/`lootContainer` (`loot:<id>`)
  validate aboard player hull + interior + reach (`ShipLoot.REACH = 2.4`) + single use. `L|shipId|ids` optional row.
- **`engine:ui`:** `FieldGuideScreen` (panel/close/body, chapter headers, step rows, objective/controls cards,
  `hitTest`, stateless draw); `SandboxHud.guideCardRect/guideTouchRect/drawGuideCard` + GUIDE button;
  `OrbitHud.guideButtonRect/At/drawGuideButton`, `guideCardRect(w,h,s,cockpit)`, `guideTitle/guideKey/guideProgress`
  card; `CareerScreen` 6 tabs (+ `TAB_FLEET`, `fleetRows`, `isActiveShip`, `moduleSummary`, FLEET rows/detail/action);
  `StarMapScreen` state-aware moon rows (`bodyRowCount`, `beltRowIndex`, `bodyAt`, `rowIndexFor`,
  `bodyRowHeight`, `bodyRowRect(State, index, ...)`, compact single-line mode under 30*s row height, moon dossier).
- **`game`:** `StarfallGame` adds `State.GUIDE` (F1/touch from on-foot sandbox or orbit, `guideReturnState`,
  `openGuide/closeGuide/guideKey/guideClick`, update/draw toast watcher keyed on session/player/host-world, script
  rendering case), surface/orbit GUIDE touch routing, new scripts `field_guide`, `fleet`, `interior_loot`,
  `star_map_moon`; `OrbitSession` guide button request + `nearLoot` tracking, `refreshNearLoot`, `requestLootNow`,
  interior prompt/click handling, `InteriorScene.populate(..., looted, scene)` container rendering, `StarMapScreen.
  rowIndexFor` selection; `SharedOrbitLink` adds `LocalState.guideTitle/guideKey/guideProgress`, `lootableShip`,
  `looted`, `requestLoot(id)`; `SandboxSession` fills them and submits `loot:<id>`; `relaunchOrbitForActiveShip`
  status names the active helm.
- **Tests (185 total, +20):** `FieldGuideTest` (5), `FieldGuideScreenTest` (2), `GuideHudTest` (2), `FleetTest` (3),
  `FleetScreenTest` (1), `FleetSessionTest` (2 incl. relay e2e), `LootTest` (4), `LootSessionTest` (2 incl. relay
  e2e), plus moon coverage in `StarMapScreenTest` (1 new + updated assertions) and `FrontierWorldTest` (1).
