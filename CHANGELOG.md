# Changelog

## 1.1.0 — 2026-12-23
### Added — Living Frontier
- **Ambient lane traffic in every orbit:** `Traffic` (engine:sandbox) deterministically seeds five
  contacts per world from the world seed, system and planet — a Free Traders hauler, a Helios Authority
  patrol cutter, an independent mining barge, a Blackwake smuggler and a corsair raider — with unique
  names, call signs, offers, prices, lane radii, altitudes and angular speeds. `ShipBlueprint` gains
  `patrolCutter()` and `minerBarge()` hulls. Contacts render as blueprint ships in `OrbitScene`, get
  call-sign/role/distance world markers in the HUD and coloured blips on the cockpit radar, moving
  deterministically with the shared orbit clock.
- **COMMS ARRAY & hailing (`H` or the COMMS button):** a sixth top-right orbit HUD button opens the
  `CommsScreen` overlay (also reachable with `H`): live contact list with distance/cooldown, selected
  contact dossier, offer line, host-authoritative status and action buttons. Keyboard: `W/S` select,
  `Enter` hail, `2`/`D` DEFY corsairs, `H`/`Esc` close; mouse/touch rows and buttons share the same
  static geometry tested at 1280×720, 1604×720 and 1920×1080. Hailing requires piloting an orbiting ship
  within 1400 m of the contact and is rejected while walking the interior or aboard another vessel.
- **Host-validated hail actions (`hail:<contactId>,<action>`):** traders sell two units of legal cargo
  at market price (credits + cargo space checked, Free Traders standing +1); patrol cutters run a
  voluntary contraband scan (clean pass is CLEAN +2 Authority standing, contraband uses the same
  deterministic caught/fooled check as the outpost checkpoint with fines/confiscation or Smuggling XP);
  miners sell three raw-resource units for credits; smugglers sell one contraband unit off the books
  (cargo slot + credits, raises scan risk); raiders demand a credit toll (60 s stand-down, Blackwake
  +1) or can be defied — defying scrambles the whole corsair wing for 60 s, grants +3 Authority
  standing and pays 25 cr per raider kill during the ambush. Contacts cool down for 22 s (60 s after a
  toll/defy); every outcome writes a host-authoritative message and log entry.
- **Traffic replication & snapshots:** `SharedOrbitLink.LocalState` now carries `worldSeed`, `orbitTime`,
  `trafficMessage`, `trafficAmbush`, and per-contact `trafficCooldown`/`trafficPrice`;
  `SandboxSession.requestHail` sends `hail:` commands over the normal host channel. Cooldowns, ambush
  timers and the last comms result persist in optional `J|`/`X|` snapshot rows so host and clients stay
  in sync and saves round-trip deterministically; legacy snapshots load with clear channels.
- **Solid station collision props:** `OrbitSimulation.StationProp` adds deterministic collision spheres
  in the relay station's rotating frame — core spine, eight habitat-ring segments and four solar wing
  volumes that wrap the existing model, plus five visible exterior props rendered by `OrbitScene` with
  existing procedural models (two cargo containers, two solar arrays and a comms mast). Flying into any
  prop pushes the ship clear (two relaxation passes), deals 14 damage with a 1.2 s cooldown and emits
  `HIT_STATION` sparks, low-pitched impact audio and a "STATION COLLISION - HULL DAMAGE" HUD status.
  Volume spacing avoids trapping a ship between adjacent props; props vanish with the station on
  destinations without one.
- **Per-rig extractor selection:** each Ore Extractor can now choose its output raw resource from the
  planet's richness profile. `SandboxWorld.extractorRigs`, `rigResource`, `rigRateMultiplier` (1.0× for
  the primary resource, falling to 0.4× for scarce ones weighted by planet wealth),
  `rigCycleBlockReason`, `cycleRigResource` and `setRigResource` back the host-validated
  `rig:<structureId>` (cycle) and `rig:<structureId>,<itemId>` commands (surface, same world, extractor
  only). Solar power supplies rigs in id order. `PlanetBase` gains per-resource `buffers`/`rigCarry`
  while keeping the legacy `buffer`/`bufferItem`/`carry` mirrors; Cargo Links route every buffered
  resource into storage and mixed rigs produce simultaneously. `T|` rows append an optional rig-resource
  column and `B|` rows append optional buffer/carry maps; legacy snapshots keep working.
- **OUTPOST CONTROL overlay (`O` / on-foot OUTPOST button):** a new full-screen `OutpostScreen` shows the
  world header, one-line status, solar/powered/link/tier readout, every extractor rig with its selected
  resource, power state and yield multiplier, plus the extractor buffer and outpost storage lists. The
  selected rig can be cycled through the planet's profile with `Enter`/click/tap (`W/S`/`Up/Down` or
  click selects a rig; `O`/`Esc`/CLOSE closes). The Android on-foot shortcut column now has six buttons
  (CRAFT, SHIPWORKS, COLLECT, CAREER, GUIDE, OUTPOST) with tighter 40 px pitch; vitals move to sit
  between the column and the stick so nothing overlaps.

### Verification
- **210 JUnit tests** pass (+23): `TrafficTest` (7), `RigsTest` (5), `StationPropsTest` (4),
  `CommsScreenTest` (2), `OutpostScreenTest` (3), `TrafficSessionTest` (2, local-host + real Netty relay
  e2e for hails, cooldowns, messages, ambush and rig selection), plus existing regressions unchanged.
- 47-image deterministic gallery (+ `traffic_comms`, `traffic_lanes`, `outpost_rigs`); glslcheck 25/25.
- Version 1.1.0 / versionCode 13.

## 1.0.1 — 2026-12-23
### Fixed
- **On-foot touch look no longer inverted:** `TouchInputSource` now converts screen-Y touch deltas to the
  `InputState` convention (positive `lookDeltaY` = look up, same as mouse look). Dragging up looks up and dragging
  down looks down in the sandbox, legacy single-player and every on-foot scene; covered by updated `GameplayTest`
  assertions (and the correct vertical direction is verified alongside horizontal turn).
- **Touch controls visible from the moment you land on Android:** the on-foot overlay (left virtual stick +
  FIRE / ADS / JUMP / RELOAD / DASH / USE / SCAN / II buttons) was only shown after the first touch arrived in the
  legacy HUD and was not drawn at all by the sandbox HUD. `session.touch` is now visible by default on Android and
  the sandbox HUD draws the shared touch overlay explicitly (`Hud.drawTouchOnly`, `SurfaceSession.drawTouchOverlay`).
- **Multi-touch on foot:** `GameInputProcessor.touchDown` previously forwarded only pointer 0 to the touch source,
  so a second finger (look while holding the stick, or firing while steering) was ignored. All pointers are now
  forwarded once touch is active.
- **Touch `II` pause button now pauses:** the on-screen pause button produced `GameAction.PAUSE` but nothing consumed
  it. `pollInputAndStep` now opens the pause menu on a PAUSE edge (keyboard Esc/Back keeps its existing path), and
  Android Back is caught (`Gdx.input.setCatchKey(BACK, true)`) so it closes overlays / pauses instead of leaving the
  activity.
- **Sandbox HUD no longer collides with the touch controls:** when the touch overlay is active, vitals sit above the
  stick, the credits/career line moves under the next-objective card, the toolgun/SUPPLIES block moves to a compact
  top-right stack, the crew roster shifts left of the pause button and the bottom hint describes the touch controls.
- **Sub-frame taps register:** `TouchInputSource` and `OrbitTouchInput` latch a button press on touch-down, so a
  very quick tap that goes down and up inside one frame still produces its one-frame press edge (FIRE, PAUSE, USE,
  MINE, etc.) and then releases cleanly on the next poll.
- **Touch-closeable full-screen overlays:** Career/FLEET (`CLOSE [ESC]`), Field Fabricator (`CLOSE [C]`) and
  STARBASE SHIPWORKS (`CLOSE [B]`) now have tappable header CLOSE buttons, joining STAR MAP and FIELD GUIDE. Touch
  players no longer need the system Back key to leave these screens. Header wallet/hints were shifted left to make
  room; geometry is covered by `OverlayCloseTest` at 1280×720, 1604×720 and 1920×1080.
- **Main menu taps hit the buttons you see:** `SandboxScreens.mainItemAt` used the legacy centred `Screens.
  menuItemX/W` geometry while `drawMainMenu` draws its six rows in the left column at x=64..454, so tapping the
  visible buttons did nothing (only a ghost column in the middle of the screen selected items). Both now share
  `MAIN_MENU_X/MAIN_MENU_W` constants, so every title-menu row (Continue, Single-Player Sandbox, Host, Join, Direct,
  Quit) is tappable/clickable and hover-highlighted where drawn; covered by `UiLogicTest.mainMenuHitTesting...`.
- **Touch no longer fires the VK-7 (stuck automatic fire):** LibGDX's Android backend reports every active touch
  pointer as mouse button `LEFT` through `Input.isButtonPressed`, so touching the stick or dragging to look made the
  hardware input source press FIRE continuously. `GdxInputSource` now has a touch-device mode (enabled by
  `StarfallGame` on Android) that reads mouse buttons only from the injected hardware-mouse provider, while
  `Launcher` forwards uncaptured hardware-mouse button press/release events into that provider too. The gun now fires
  only when the FIRE button (or a real mouse button) is held and stops as soon as it is released.
- **Pause menu LOOK SENSITIVITY setting:** a new pause-menu row cycles 0.5x / 0.75x / 1.0x / 1.25x / 1.5x / 2.0x
  (`Enter`/click/tap cycles forward, `Left`/`Right` steps either way); the value is saved as `look_sensitivity` in the
  `starfall` preferences and scales on-foot touch drag look, hardware mouse look, orbit analog stick steering and
  interior touch-drag look immediately. The pause panel uses a five-row layout so everything fits at 1280×720,
  1604×720 and 1920×1080.
- **Version label fixed:** the title/main-menu corner read a hardcoded `AURORA ENGINE v0.7.0`; it now uses
  `Screens.ENGINE_VERSION = "v1.0.1"`.
- **Headless touch QA hook:** `-Dstarfall.touchPreview=true` forces the Android touch overlays and compact touch HUD
  layout on desktop so the touch UI can be rendered/QC'd without a device. Verified on the moto g play 2026: fresh
  sandbox start → background select (tappable card, CHOOSE THIS PATH, CLOSE) → on-foot HUD with stick/buttons/vitals
  and the gather objective; drag up looked up and drag down looked down; stale-header bug fixed.

## 1.0.0 — 2026-12-23
### Added
- **Field Guide / First Flight onboarding (`FieldGuide`, `FieldGuideScreen`):**
  - Pure `engine:sandbox` `FieldGuide`: four chapters (I First Steps on Vesper, II Build a Ship, III Fly the
    Frontier, IV Live Your Way) with 13 ordered steps covering background choice, gathering, crafting/placing a
    Field Fabricator, first ship system install, a flight-ready hull, first launch, asteroid mining, grav jump,
    survey, trade, a completed contract, commandeering a raider, and hiring crew or upgrading an outpost. Every
    completion test is derived from real host-authoritative `SandboxWorld`/`CareerState` state; no new progress
    fields are needed for the checklist itself.
  - Lifetime action counters (`gathered`, `launched`, `mined`, `jumped`, `traded`, `commandeered`) track one-time
    milestones, persisted in the optional `V|player|gathered|launched|mined|jumped|traded|commandeered` snapshot row
    with legacy derivation for v0.3–v0.9 saves (raw stock/crafted history → gathered, orbit/non-starter location →
    launched/jumped, raw cargo → mined, multiple hulls → commandeered).
  - `FieldGuideScreen` overlay (F1 key or the tappable GUIDE button on the on-foot Android column and the orbit
    top-right button stack): chapter checklist with completion boxes and counts, progress bar, selected-objective
    card (title, wrapped hint, key chip, step position), and a 12-row controls cheat-sheet. Keyboard (`W/S`,
    `Home`/`End`, `Enter` jump to current, `F1`/`Esc` close), mouse and touch share one hit-test model; geometry is
    tested at 1280×720, 1604×720 and 1920×1080.
  - `SandboxHud` and `OrbitHud` gain a compact top-centre next-objective card (title, step count, key hint, F1
    prompt; complete state shown green) that never overlaps existing HUD controls, fed in orbit from the host
    snapshot (`LocalState.guideTitle/guideKey/guideProgress`). Completing a step during play raises a transient
    "FIELD GUIDE: …" banner (final step: "FIRST FLIGHT COMPLETE").
- **Fleet roster & switching (`SandboxWorld`, `CareerScreen` FLEET tab):**
  - `SandboxWorld.ownedShips(playerId)`, `switchShipBlockReason(playerId, shipId)` and host-validated `switchShip` /
    `ship:<id>` command. In orbit, switching relaunches the selected owned hull beside your current ship (the old
    hull stays parked in orbit at throttle 0); on foot it changes the active hull used by STARBASE SHIPWORKS, the pad
    and launch. Rejects unknown/unowned hulls, the already-active hull, boarding another vessel, being mid-interior,
    swapping while not in the pilot seat in orbit, and hulls parked in another system.
  - `CareerScreen` now has six tabs — BACKGROUND / CONTRACTS / CREW / MARKET / CAREER / **FLEET** — with owned hulls
    listed (active marker, in-orbit/parked state, module count), a detail card (hull/shield/speed/DPS/cargo/jump,
    module tally, situation copy, cannot-switch reason) and a host-validated SWITCH VESSEL button (`Enter` on the
    selected hull or clicking it twice). Orbit relaunch reuses the existing active-ship-change path.
- **Landable moons (`StarMapScreen`, host jump, surfaces):**
  - Star Map body lists now nest every moon under its parent planet, then the asteroid belt. Moons are selectable
    destinations with their own dossier (scan/survey, moon-of-parent line, low gravity, landable) and host-validated
    jump support; rows compact automatically when a system has many planets and moons so every row stays on screen.
  - Landing on a moon uses its seeded surface profile, hazard-thinned gather ring and planet/moon-scoped outposts;
    jumps back to the parent planet or another moon work like any intra-system route. `rowIndexFor` keeps the star
    map, selection and current-location highlighting aligned. Closes the v0.8 "moons non-landable" deferral.
- **Interior loot containers (`ShipLoot`, `SandboxWorld`, `InteriorScene`, `OrbitSession`):**
  - Deterministic searchable containers in ship interiors: Pilot's Case (cockpit), Crew Locker (crew cabin), Cargo
    Crate (cargo hold) and Engineering Toolbox (engineering), each present only when its room exists on the deck.
    Contents are a pure function of blueprint name + ship id + container kind (2–3 stacks from kind-specific pools:
    pulse cells/coolant/crystal shard, med vials, raw ore, ship components).
  - Host-validated `loot:<containerId>` command (`lootBlockReason`/`lootContainer`): requires being inside the
    walked ship (NPC ships are not lootable), standing within 2.4 m of the container and the container not yet
    emptied; grants the deterministic items once, records the id on `Ship.looted` and logs `loot:player:ship:id`.
    Optional `L|shipId|id,id` snapshot row persists opened containers (legacy saves load with everything unopened).
  - `InteriorScene` renders unopened containers in their room accent colour and opened ones dimmed; the interior HUD
    prompts `E / TAP - SEARCH <CONTAINER>` at the bottom prompt plate (also clickable/tappable) and the hint line
    mentions searching; `E`/INTERACT or tapping searches via `SharedOrbitLink.requestLoot`. LocalState exposes
    `lootableShip` and `looted` ids, so opened containers stay opened for every peer and across save/load.
- **Gallery, docs and tests:** four new harness scripts — `field_guide`, `fleet`, `interior_loot`, `star_map_moon`
  (with existing `star_map`, `orbit_interior` refreshed) — grow the deterministic gallery to 44 images; new tests
  `FieldGuideTest` (5), `FieldGuideScreenTest` (2), `GuideHudTest` (2), `FleetTest` (3), `FleetScreenTest` (1),
  `FleetSessionTest` (2), `LootTest` (4), `LootSessionTest` (2) plus moon coverage in `StarMapScreenTest` and
  `FrontierWorldTest` → **185 JUnit tests**. Version 1.0.0 / versionCode 11.
### Changed
- `StarMapScreen` body rows are state-aware (`bodyRowCount = planets + moons + 1`, `bodyAt(state, row)`,
  `beltRowIndex`, `rowIndexFor`, dynamic `bodyRowHeight` compaction); `StarMapScreenTest` updated for the new moon
  rows (additional assertions, no dropped checks) and extended with moon-destination coverage.
- `CareerScreen.TAB_COUNT` is 6; sandbox HUD helpers expose `SandboxHud.guideCardRect/guideTouchRect` and
  `OrbitHud.guideCardRect/guideButtonRect` for geometry tests.
- `StarfallGame` state machine gains `GUIDE` (F1/touch from on-foot sandbox or orbit, ESC/F1 closes back to the
  previous state), a guide completion toast watcher, and the new harness scripts.
- `commandeer`/fleet relaunch status now names the new helm ("Helm active: <ship>").

## 0.9.0 — 2026-12-23
### Added
- **Backgrounds & traits (start selection, `engine:sandbox`):**
  - `Background` catalog: Bounty Hunter (Marked Hunter: +25% bounty rewards, +30% Combat XP, 250 cr), Smuggler
    (False Hull: −25% contraband detection, +15% fence prices, 400 cr), Explorer (Field Cartographer: +1 survey data
    per scan, +10% survey sales, 300 cr), Trader (Haggler: −10% buys, +10% sales, +6 cargo, 500 cr), Pirate
    (Corsair: +1 raid loot, +10% fence prices, 200 cr) and Colonist (Homesteader: +20 outpost storage, +4 cargo,
    −25% wages, 350 cr). Each grants starting items, faction standing and a skill head start exactly once.
  - Fresh characters auto-open the BACKGROUND tab on entering the sandbox; legacy v0.8 saves load as Trader with
    0 credits, empty crew/log and no prompt.
- **Credits, market & fencing (`Market`, `SandboxWorld`):**
  - Host-authoritative credits (never negative) with `buy:<item>,<count>`, `sell:<item>,<count>`,
    `fence:<item>,<count>` and `sellsurvey:<count>`; deterministic per-location price factors (0.70–1.40×) for
    Reactor Coolant, Med Vials, Glow Spice and Uncut Stims; legal vs contraband separation; cargo capacity
    (10 base + ship bays + Trader/Colonist bonuses + Quartermaster crew) enforced and displayed.
  - New trade goods/contraband items and Fabricator recipes (COOLANT, MED_VIALS, SPICE, STIMS) with a new GOODS
    crafting tab; `Skill.TRADE`/`SMUGGLING` XP and Faction standing follow every trade.
- **Faction contract boards (`Contract`, `ContractType`, `ContractBoard`, `Faction`):**
  - Deterministic board per location + epoch (10 minutes of host career clock) with six rotating offers: BOUNTY,
    SMUGGLE, SURVEY, TRADE, RAID and COLONY; accept up to 3, track progress, claim credits + reputation + item
    rewards (Bounty Hunter background bonus applies) or abandon for a −4 reputation hit. Hostile reputation
    (< −25) locks a faction's offers.
  - Helios Authority, Free Traders Union and Blackwake Syndicate with −100..100 reputation, tiers (HOSTILE / WARY /
    NEUTRAL / RESPECTED / ALLIED), price favour 0.90–1.10×, and two one-time questline outcomes per faction at 30
    and 70 standing (title, outcome key persisted, credit reward).
- **Path mechanics:**
  - **Bounty Hunter:** orbit raider kills and NPC raider captures progress BOUNTY; boarding a captured raider via
    `commandeer` adds the board/capture bonus tick; new `huntbounty` surface bounty action (15 s cooldown, 25 cr +
    Combat XP + Authority rep).
  - **Smuggler:** Fabricator-crafted contraband; new `ShipModule.SHIELD_CARGO` + `SHIELD_CARGO_KIT` recipe +
    procedural `ship_shield_cargo.glb` (+8 cargo, 3 power, ×0.45 scan risk) installed at STARBASE SHIPWORKS (10
    system cards); landing (`orbitdock`) or `checkpoint` runs a deterministic outpost scanner — risk grows with
    units, drops with Smuggler background/Smuggling skill/Shielded Cargo; caught = 40 cr/unit fine (capped at
    wallet), contraband confiscated, −8 Authority rep; clean pass grants Smuggling XP; black-market fence accepts
    any trade good and progresses SMUGGLE for contraband.
  - **Explorer/Surveyor:** `survey` scans the current world once per character (+1 base + background/crew bonuses
    survey data), advances SURVEY contracts and is sellable at the Free Traders board (`sellsurvey:`).
  - **Trader/Hauler:** per-location legal goods market; selling units advances TRADE contracts and Trader rep.
  - **Pirate:** `raid:<npcId>` while piloting in docking range of an NPC trader hauler (60 s target cooldown,
    seeded loot 2–5 items incl. +1 for Pirate, cargo-limited) advances RAID, grants Combat XP and shifts
    Authority/Trader/Syndicate standing; loot fences on the black market.
  - **Colonist:** `upgradebase` upgrades an owned outpost to tier 1–3 (cost 180 × next tier): +40 storage/tier,
    +10% extractor output/tier, extra crew berth at tier 2; places/upgrades/hires advance COLONY.
- **Crew & stations (`CrewMember`, `CrewStation`, `CrewMarket`):**
  - Rotating deterministic recruits (4 per location/epoch, levels 1–3, hire cost 125–235 cr, wage 20–46 cr/min);
    `hire:`, `fire:`, `assign:<id>,<station>`; stations GUNNER (+8% gun damage/level in host-validated gunner
    fire), ENGINEER (+6% outpost output/level), QUARTERMASTER (+2 cargo, +4% sell prices/level), SURVEYOR (+6%
    survey data sales/level, +1 scan data at Lv2+); wages charged every 60 s of host time by `stepCareer` (most
    recent hire walks out if payroll fails); roster persists in snapshots.
- **Use-based skills (`Skill`, `CareerState`):**
  - COMBAT, TRADE, SURVEY, SMUGGLING, ENGINEERING and PILOTING gain XP from play (kills/captures/raids/bounties,
    buys/sells, scans/survey sales, fencing/checkpoint runs, building/upgrading/hiring, grav jumps) with rank
    thresholds 40/110/220/400 (ranks 0–4) and passive bonuses (damage, prices, survey sales, scan risk/fence,
    outpost output/storage, jump range), persisted per player.
- **Career UI & HUD (`engine:ui`, `game`):**
  - `CareerScreen` overlay with five tabs — BACKGROUND (six cards + detail + CHOOSE), CONTRACTS (active/offer rows,
    detail, progress bar, ACCEPT/CLAIM/ABANDON + SURVEY/BOUNTY/UPGRADE/CHECKPOINT), CREW (roster/offers, team
    bonuses, HIRE/FIRE + station buttons), MARKET (goods rows with buy/sell/fence prices, cargo/credits/survey data,
    checkpoint status, BUY/SELL/FENCE/SELL SURVEY) and CAREER (three faction cards with reputation bars/outcomes +
    six skill rows with rank pips and XP). Keyboard, mouse and touch share one geometry/hit-test model tested at
    1280x720, 1604x720 and 1920x1080.
  - `StarfallGame` `CAREER` state with hotkeys `K/N/T/J/U`, tab/row navigation, action keys, Android CAREER touch
    button and orbit `CAREER [K]` button; checkpoint scan banner toast; `SandboxHud` and chase/cockpit `OrbitHud`
    career lines (credits, path, cargo, contraband risk, active contract).
- **Snapshots & multiplayer (`SandboxWorld`, `SandboxSession`, `SharedOrbitLink`):**
  - Optional `time=<worldTime>,<raidCount>` and per-player `E|/F|/Y|/Q|/H|` rows plus trailing `B|` tier/owner
    columns; v0.3–v0.8 snapshots load unchanged. `SharedOrbitLink.LocalState` carries a defensive `CareerState`
    copy, contraband risk, trade cargo and active-contract line; host tick steps the career clock and marks dirty
    on epoch/wage changes; commands remain host-validated.
- **Assets, harness, docs & release:**
  - `ship_shield_cargo.glb` via `tools:assetgen`; `ShipyardScreen` 10 cards with compact 41 px rows;
    `CraftingScreen` GOODS tab + new category colours; 7 deterministic harness scripts (`background_select`,
    `career`, `career_skills`, `crew`, `market`, `contraband_scan`, `colonist_outpost`) wired into
    `scripts/render-gallery.sh`; docs (README, SANDBOX, MULTIPLAYER, GAMEPLAY, ARCHITECTURE, RENDERING, ROADMAP,
    AGENTS) updated; version 0.9.0 / versionCode 10.

### Tests
- 165 JUnit tests (+18): `CareerTest` (14) covers backgrounds, legacy/default loading, market price determinism and
  arbitrage, cargo limits, contracts rotation/gating/rewards for all six archetypes, reputation tiers/milestones,
  bounty kills/captures/surface bounty, smuggler contraband/scan/confiscation/shield cargo, explorer survey/sale, pirate
  raids/fence, crew hire/assign/bonuses/wages/quit/persist, use-based skills, colonist upgrade/storage/production,
  and full career snapshot round-trip; `CareerScreenTest` (2) validates geometry/hit tests at three resolutions and
  HUD/career button layout; `CareerSessionTest` (2) covers local host validation/clock and a real relay e2e for
  backgrounds, contracts, fencing, crew assignment, checkpoint capture, tamper rejection and epoch sync.

### Deferred
- Contracts use generated titles/objectives rather than hand-authored dialogue chains; surface bounties and
  checkpoints are host-validated sim actions, not bespoke encounter set-pieces; crew are stat companions (ship
  avatars remain players); contraband is tracked in the player's cargo inventory; four trade goods with unlimited
  market supply; moons remain non-landable; v0.7/v0.8 deferrals (container loot UI, station collision props,
  fleet-switch UI, NPC traffic AI, encrypted relay traffic, bespoke frontier textures, per-rig extractor selection)
  remain open; v0.9.0+ items (relay server browser, room passwords/TLS, rejoin grace, snapshot deltas, moddable
  data files) follow.

## 0.8.0 — 2026-12-23
### Added
- **Procedural Frontier universe (`engine:sandbox`, pure Java):**
  - `Universe`/`StarSystem`/`Planet`: seeded catalogs derived from the world seed — 3–5 star systems, each with
    2–5 planets, 1+ moons and a seeded asteroid belt; biome/atmosphere/hazard profiles, gravity/temperature,
    terrain/accent/sky/ocean palettes, raw-resource bias, scan & survey dossiers and a light-year route graph.
    Helios/Vesper remains the authored starter system/world (with its exact authored 21-node gather ring).
  - Deterministic per-planet gather-node rings (`Planet.gatherNodes`, `GatherNode.create/nearest(list)`) with
    hazard-thinned yields (risky worlds yield less per hand gather) and seeded layout metadata.
  - Backward-compatible snapshot persistence: optional `U|` universe marker, `P|` location columns, `T|` planet
    columns, `S|` location/grav/jump/mining columns, `K|` ship cargo, `B|` per-planet outpost storage/buffer/catch-up
    clock, `D|` asteroid depletion/respawn and frontier `G|` cooldown rows; v0.3–v0.7 snapshots load unchanged with
    Vesper defaults (covered by round-trip/legacy tests).
- **Grav-drive travel & Star Map (`M`):**
  - New `ShipModule.GRAV` + `Item.GRAV_DRIVE_KIT` + Fabricator recipe, procedural `ship_grav.glb` model, auto-layout
    slots, blueprint `jumpRangeLy` (12 ly for one drive, +4 ly for a second) and `ShipPower.gravRangeMult` (0 pips
    offline; 2 pips identity; 4 pips +15%) — GRAV allocation gates both charge rate and effective jump range.
  - Host-authoritative `jump:<systemId>,<planetId>` validation (pilot at helm, GRAV drive, GRAV power, route range,
    travel cooldown, full grav charge, destination validity) with intra-system (5 s) and inter-system (8 s + 0.5 s/ly)
    travel time, charge consumption, location update for all aboard, pose reset and snapshot replication.
  - Pure `StarMapScreen` (engine:ui) + `OrbitHud` STAR MAP button (`M` / tap): lists systems (distance, star class,
    rank), selected system planets + asteroid belt with biome/atmosphere/hazard/resource/moon summaries, full
    scan/survey dossier, effective range/charge/cooldown/ETA/block reason and PLOT & JUMP; keyboard (`W/S`, `A/D`,
    `Enter`/`J`, `Esc`) + mouse/touch selection. Harness script `star_map`.
  - `OrbitSimulation`/`OrbitScene` destination parameterization: Vesper keeps the exact v0.7 geometry/palette/wing;
    frontier worlds scale the planet radius/center, tint planet/station/asteroids/space environment and rebuild the
    raider wing (and station presence) from the planet profile while keeping the shared 34-rock belt grid aligned.
    Cockpit + chase HUD show destination system/world/biome, cargo, GRAV %, range and CHARGING/JUMP READY/IN TRANSIT;
    arrival/departure toasts and harness script `jump`.
- **Multi-planet surface sites:**
  - `TerrainProfile` + parameterized `TerrainField` (seeded frontier relief/roughness/mountains, optional lake basin,
    profile-driven splat weights) with Vesper bit-identical; `WorldLayout` frontier mode generates a landing pad,
    parked ship, seeded outcrops/crystals/flora, survey beacon and seeded Sentinel/Wisp fauna; `SurfaceScene` uses
    profile water/sky/particle palettes (new `Environment` surface tint); `SurfaceSession.loadPlanet` rebuilds the
    surface + simulation per planet and disposes old terrain streamers.
  - `StarfallGame` syncs the on-foot world from host-authoritative player location (landing, launching, continuing a
    save, co-op travel); per-planet structures/gather cooldowns/outpost storage are planet-scoped; Android on-foot
    BASE/COLLECT (`V`) button; collision-safe relaunch to that planet's orbit. Harness scripts `planet_surface` and
    `outpost_v2`.
- **Asteroid belt mining in orbit (`X` / tappable MINE):**
  - Shared deterministic 34-asteroid belt per star system (positions match `OrbitSimulation`'s seed-20261 field);
    host-validated `mine:<asteroidId>` requires Miner module, WPN power, cooldown/rate limit (1.4 s / miner count,
    min 0.35 s), 260 m range, live asteroid and ship cargo capacity (10 + 20 per Cargo Bay); yields raw ore into
    both the ship hold and crafting inventory; asteroids deplete after 5 hits and respawn after 45 s; landing
    unloads the hold; replicated through snapshots. HUD asteroid labels/target bracket, mining beam FX, status toast,
    cargo/cooldown readouts; harness script `orbit_mining`.
- **Outposts v2:**
  - New `Item.EXTRACTOR`/`StructureType.EXTRACTOR` and `Item.CARGO_LINK`/`StructureType.CARGO_LINK` + Fabricator
    recipes (27 recipes / 10 ship modules total, STARBASE SHIPWORKS 9 cards) rendered with existing procedural models.
  - Pure host tick (`stepOutposts`) + capped offline catch-up (`catchUpOutposts`, max 8 h): extractors produce the
    planet's primary raw resource at 1 per 12 s, solar arrays supply 3 power vs 2 per extractor (unpowered extractors
    idle), product buffers up to 30, Cargo Links route output/buffer into per-planet storage (60 + 40 per Storage
    Locker); `collect` transfers storage on the surface; persisted per planet; host tick runs while away and
    `CONTINUE SANDBOX`/host lobby `L` apply file-age catch-up on load. On-foot HUD shows outpost summary + COLLECT [V].
- **Verification & release:** new unit/simulation tests (Universe determinism/ranges, persistence/legacy snapshots,
  GRAV/jump gating, asteroid mining/cargo, outpost power/routing/catch-up, frontier terrain/layout, StarMap geometry,
  OrbitSimulation destination), real Netty relay e2e for shared jumps/outposts, 5 new deterministic harness scripts
  (33-image gallery), version 0.8.0 / versionCode 9 APK, glslcheck, verify-headless, real-device smoke.

### Changed
- 24 recipes → 27, 9 ship modules → 10 (Grav Drive), 8 → 9 STARBASE SHIPWORKS cards (layouts retuned to fit 720p);
  Smelter/Field Fabricator structure placement is now planet-scoped; existing v0.3–v0.7 behavior and saves preserved.
- `OrbitScene`/`OrbitSimulation` planet drawing, station tint/visibility, raider wing and HUD destination lines are
  destination-aware while Vesper Orbit remains visually identical.
- `SandboxSession` host tick also steps outpost production and dirty-syncs snapshots; remote-ship lists are
  location-scoped so ships in different orbits are not drawn/dockable across planets.

### Deferred (recorded in docs/ROADMAP.md)
- Moons are cataloged/displayed in the Star Map dossier but cannot be selected as jump destinations yet; asteroid
  belts are orbit-mining sites rather than landable bodies.
- Frontier worlds reuse the four Vesper PBR splat textures (tinted by biome sky/water/particulate palettes) rather
  than bespoke terrain texture sets; ships/fauna are the existing procedural models.
- Offline catch-up is driven by the local save-file age on `CONTINUE SANDBOX`/host-lobby `L` (relay join clients get
  the host's live world); no wall-clock timestamp is embedded in snapshots to keep deterministic round-trips.
- Extractors all produce the planet's primary raw resource; no per-structure resource selection UI, no multi-hop
  cargo-link network routing, no manual fuel/disable switches beyond GRAV/WPN reactor pips.
- Credits/economy/contracts/factions/backgrounds remain v0.9.0; other v0.7 deferrals (container loot UI, station
  collision props, fleet-switch UI, NPC traffic AI, encrypted relay) remain open.

## 0.7.0 — 2026-12-23
### Added
- **Living Ship — walk-around interiors (`F` / tappable INTERIOR button):**
  - `engine:sandbox/ShipInteriorLayout` deterministically derives a walkable deck from the installed `ShipBlueprint`:
    cockpit always (helm console, pilot + gunner seats, full-width canopy window), engineering bay when engine/reactor/
    thruster modules are fitted (fusion reactor, engine bus, engineering console, aft window), crew cabin when hull/
    larger frames are present (bunks, table, crew console, port window) and cargo hold when a Cargo Bay is fitted
    (crates, manifest console, starboard window). Rooms, overlapping walk rects, doorway thresholds, stations, windows
    and flavour copy are pure data (no GL/Gdx) so tests, harness and game share one layout.
  - `engine:sandbox/InteriorWalker` — pure first-person walker (WASD/strafe, mouse look, sprint, pitch clamp, axis-
    separated sliding collision through doorways, out-of-bounds clamp, current room tracking, nearest station).
  - `game/InteriorScene` renders the deck procedurally from hull-panel slabs/walls with real door openings and window
    cut-outs (the regular orbit scene shows through, so planet/station/asteroids drift past the canopy and portholes),
    station models (terminal consoles, reactor, engine bus, crates, bunks, pilot/gunner seats), crew avatars
    (`pathfinder`) and accent point lights; the interior view hides the local hull exterior, lifts fixed exposure
    slightly and stays batched on existing generated models (no new shaders).
  - `OrbitSession` interior mode works from both chase and cockpit flight: the pilot leaves the seat, the ship coasts
    hands-off at its current velocity/throttle (`OrbitSimulation.interior`, steering/boost/fire/dock ignored while
    walking), `F` at the pilot deck returns to the seat; guest passengers/gunners walk another ship's interior.
  - `OrbitHud.renderInterior` overlay: room title/code + flavour, ship/aboard header, ABOARD crew manifest with roles,
    soft crosshair, interaction prompt (pilot seat / gunner seat / gunner fire) and control hints; Android left stick
    becomes a walk pad, dragging elsewhere turns the camera, and the top-right INTERIOR/RETURN/LEAVE button is tappable.
- **Docking, boarding, trading & commandeering:**
  - `SandboxWorld` gains deterministic NPC vessels (`NpcShip`: traders *Vesper Trader 'Mule'* / *Helios Freighter
    'Atlas'*, raiders *Corsair Raider* / *Marauder*) with orbital patrol poses, 2 extra NPC raider shared targets
    (`100 + npcId`) that can be shot to 0 hull to capture, per-player aboard/interior/seat state, active-ship selection,
    multi-crew roles (PILOT/GUNNER/PASSENGER) and `ShipPower` per ship.
  - Host-validated commands: `board:ship,<owner>` / `board:npc,<id>` (dock range 75 m, pilot only), `comeaboard:<player>`
    (owner invite), `leaveaboard`, `pilot`, `sitgunner` (guest takes/leaves gunner seat at the console),
    `gunner:<player>` (owner assigns/demotes), `gunnerfire:<dx>,<dy>,<dz>,<targetId>` (gunner only, owner piloting,
    cannons + WPN power online, host cooldown using blueprint rate × power, range 600 m, 10° aim cone, host-derived
    damage, host applies to raider/NPC), `trade:<npc>,<offer>` (trader in dock range; 5 deterministic barter offers in
    `TradeOffer`: Hull Plate / Pulse Cell / Control Circuit / Cobalt Ingot / Reactor Kit), `commandeer:<npc>` (captured
    raider in range becomes a new owned active ship from `ShipBlueprint.raiderSkiff()` at the raider's pose).
  - `OrbitSession` dock panel (`OrbitHud.renderDockPanel`): opens with `E` near another player's orbiting ship or an
    NPC trader/raider (or outpost beacon falls through to the existing landing). Shows target name/type/distance,
    readable action buttons (COME ABOARD / BOARD, TRADE, COMMANDEER, INVITE crew, LEAVE SHIP, close X), trade offer
    rows with cost + affordability, vessel info and status line; keyboard `B`/`T`/`C`/`I`/`L`, clickable rows/actions
    and touch taps all route through `OrbitSession.dockAction`; `E` toggles the panel. Boarded players switch to the
    target ship's interior, their own ship coasts in orbit, and the owner sees crew + can promote a gunner; gunner fire
    aims through the interior camera and is validated by the host. Commandeering triggers an automatic OrbitSession
    relaunch with the new raider-skiff blueprint/pose.
- **Starfield-style reactor power allocation (ENG / WPN / SHD / GRAV):**
  - `engine:sandbox/ShipPower`: pip capacity `8 + floor(max(0, powerMargin)/12)` capped +4 (second/third reactors add
    reserve pips); four channels 0..4; balanced default `2,2,2,2` is the identity calibration so existing v0.6 flight
    balance and all balance tests are unchanged. Effects: ENG speed ×0.88..1.12 / boost ×0.90..1.10 / boost drain
    ×1.12..0.88; WPN offline at 0, fire rate ×0.90/1.00/1.10/1.20 and damage ×0.92/1.00/1.08/1.16 at 1..4; SHD offline
    at 0, capacity ×0.90/1.00/1.10/1.20 and regen ×0.85/1.00/1.15/1.30 at 1..4; GRAV charge rate 0/0.045/0.080/0.115/
    0.150 per second (grav-drive charge 0..1 + READY state; actual star-system jump travel is v0.8).
  - `OrbitSimulation`: effective max speed/boost/shield/regen/damage/fire cooldown derived from `ShipPower`,
    `gravCharge`/`gravReady`, `weaponsOnline()`, `setPower`/`adjustPower`; interior coasting ignores helm controls.
  - `SandboxWorld` persists power per ship (`W|` snapshot rows, `power:eng,wpn,shd,grav` command with strict range +
    capacity validation); `OrbitSession` syncs host-authoritative allocation with optimistic confirm/revert.
  - `OrbitHud.drawPowerWidget` (chase and cockpit): REACTOR header with used/capacity pips + GRAV charge %, four channel
    rows with four pip sockets, live effect readout (SPD/RATE/CAP/seconds/READY/OFFLINE), selected-row highlight and
    touch `-`/`+` buttons; keyboard `1-4` select, `Tab` cycles, `[`/`]` or `Left/Right` adjust. `powerHit`,
    `powerPanelRect`, `powerRowRect`, `powerButtonRect` expose pure geometry; crew summary line added to both flight
    dashboards.
- **Multiplayer replication & validation:**
  - Snapshot additions (all optional/backward compatible; v0.3–v0.6 saves still load): `A|` player aboard/active ship/
    seat/interior pose, `W|` ship power allocation, `N|` NPC vessel hp/captured/commandeered state. `next=` stays
    4 columns. `prepareForHost` clears orbit/aboard/interior/seat; `removePlayer` lands departing ships and releases
    crew; owner `orbitdock` releases passengers back to their own ships.
  - `SharedOrbitLink` + `SandboxSession` v0.7 bridge: NPC views, local authoritative state (aboard/crew/nearby guest/
    trade affordability), crew list, interior pose publish, power publish/sync, board/come aboard/leave/pilot/sitgunner/
    gunner/trade/commandeer/gunner-fire requests; remote ship views carry shipId/crewCount/pilotName; shared targets
    include NPC raiders. Relay e2e test covers boarding, interior pose clamp replication, gunner promotion + validated
    volley/cooldown, power sync + over-capacity rejection, leave/return to helm, NPC trade and raider commandeering.
- **Harness/gallery/tests/docs:**
  - New deterministic scripts `orbit_interior` (expanded Dart, Blake aboard as gunner, pilot-deck view through the
    canopy), `orbit_dock` (docked panel with affordable trader offers and the Mule hauler ahead) and `orbit_power`
    (asymmetric 4/2/1/4 allocation in cockpit view); gallery now 28 images (`game_orbit_interior/dock/power.png`),
    `verify-headless.sh` smoke includes `orbit_interior`.
  - Tests: 130 JUnit tests (+18): `ShipInteriorTest` (layout derivation/determinism, doorway traversal/wall sliding),
    `ShipPowerTest` (default identity, capacity clamp, channel effects, wire/serialize), `LivingShipWorldTest` (NPCs,
    boarding/invite/gunner/leave/dock release, trade/board/commandeer, power validation + snapshot round-trip + legacy
    v0.6 strip test), `OrbitPowerInteriorTest` (identity balance, system scaling, grav charge, interior coasting),
    `OrbitTouchInputTest` walk-mode stick, `UiLogicTest` power/dock/interior geometry + interior button, relay e2e
    `livingShipInteriorDockingMultiCrewPowerTradeAndCommandeerAcrossRelay`.
  - Docs updated (README, CHANGELOG, SANDBOX, GAMEPLAY, MULTIPLAYER, ARCHITECTURE, RENDERING, ROADMAP, AGENTS);
    version 0.7.0 (versionCode 8).
### Known limitations / deferred (recorded in docs/ROADMAP.md)
- GRAV pips only build grav-drive charge/readiness; actual multi-system jump travel, star map and range fuel costs are
  v0.8.0.
- Interiors collide with walls/doorways only (stations are walk-through props); NPC interiors reuse the raider/trader
  blueprint layouts; there is no inventory/loot container UI inside rooms yet.
- Trading is deterministic barter (no credits/economy until v0.9.0); NPC traders/raiders patrol deterministically and
  do not run full traffic/combat AI; the relay raider wing remains shared target practice.
- Commandeering switches your active ship to the captured raider and leaves the previous ship coasting in orbit; there
  is no in-game fleet switcher UI yet (it remains in the world and snapshot).
- Boarding another player's ship switches you to walking its interior; passengers do not get a full flight HUD or
  helm view (gunner fires from the walking camera). Relay traffic remains unencrypted.

## 0.6.0 — 2026-12-23
### Added
- **Starfield-style first-person cockpit view (V key / tappable CHASE·COCKPIT button):**
  - `tools:assetgen/UiGen` generates a deterministic 1600x720 RGBA canopy frame (`generated/ui/cockpit_frame.png`):
    clear trapezoid canopy window with curved glass lip and subtle reflection wedges, gunmetal A-pillars with ribs,
    cyan conduit strips, rivets and caution chevrons, top brow with sensor lens + status LEDs, dashboard with gradient
    lighting, cyan light strip, raised centre binnacle hood with status recess, three recessed instrument wells
    (speed 610,596; throttle 990,596; radar 1320,614) and lower vent grilles. Critical instruments live in the central
    16:9-safe zone (design x 160..1440) so the frame survives horizontal cover-cropping.
  - `Content.uiTexture(name)` loads generated UI PNGs as cached clamped/mipmapped `GpuTexture`s; `OrbitScene.populate`
    gained a `hideLocalShip` flag so the first-person camera never clips through its own hull (remote ships, raiders,
    station, asteroids, planet and FX still render).
  - `OrbitHud.renderCockpit`: aspect-correct frame quad (`cockpitFrameUv` / `cockpitDesignX/Y` helpers) plus live
    instruments laid out over the frame art — circular speed dial with sweep arc, ticks and needle; throttle dial with
    boost-energy inner arc; heading readout in the binnacle recess; left console with hull/shield bars, weapon status,
    fire-ready bar and flashing HULL CRITICAL warning; right console radar (700 m, heading-up) with sweep line,
    range rings and blips for raiders, remote crew ships and the dock beacon; window overlays for ship tag, raiders
    killed, lobby code, reticle, target brackets with HP + LOCK, dock beacon/prompt, damage flash, controls hint and
    the COCKPIT/CHASE toggle button (`OrbitHud.viewButtonRect/viewButtonAt`).
  - `OrbitSession` cockpit mode: `isCockpitView/setCockpitView/toggleCockpitView`, camera seated at ship-local
    (0, 0.62, 0.18) rotated by the ship orientation, tighter look damping, throttle/boost FOV kick (72 → 87°),
    speed/boost/hit-scaled roll/yaw/pitch shake plus seat bob, near plane 0.08; chase camera unchanged; `snapCamera`
    resets both modes. The shared/local raider targets, remote ships, FX, audio and touch controls behave identically
    in both views.
  - `StarfallGame`: `V` toggles cockpit/chase in ORBIT; the HUD view button is tappable on Android before the orbit
    touch overlay; preference is remembered via LibGDX Preferences (`starfall/orbit_cockpit`); chase HUD hint and
    new orbit view button show the shortcut. New deterministic `orbit_cockpit` harness script (planet limb, relay
    station, asteroid field and four raiders framed through the canopy) + gallery image.
- **Tests:** 112 JUnit tests (+2): `tools:assetgen/CockpitFrameTest` verifies image size/alpha (transparent canopy,
  opaque frame/pillars/brow/dash, dark instrument wells), 16:9-safe well placement and byte-for-byte determinism;
  `UiLogicTest.cockpitFrameUvDesignMappingAndViewButtonGeometry` covers UV cover-cropping, design→screen mapping at
  720p/1080p/phone aspect, well spacing and view-button hit-testing across scales.
- **Docs/version:** README, CHANGELOG, SANDBOX, GAMEPLAY, MULTIPLAYER, ARCHITECTURE, RENDERING, ROADMAP and AGENTS
  updated (roadmap: v0.6.0 cockpit view shipped; v0.7.0 Living Ship for interiors/docking/boarding/power; v0.8.0
  Procedural Frontier; v0.9.0 Paths & Paychecks). Version 0.6.0 (versionCode 7).

## 0.5.0 — 2026-12-23
### Added
- **ARK-style survival progression — everything is crafted ("From Scratch"):**
  - `engine:sandbox` catalog: `Item` (30 items across RAW / REFINED / COMPONENT / SHIP_KIT / STRUCTURE), `Recipe`
    (24 recipes across SURVIVAL / COMPONENTS / SHIP KITS / STRUCTURES with explicit inputs, HAND vs FIELD FABRICATOR
    station, prerequisite recipe unlocks and flavour text), `GatherNode` (deterministic 21-node ring around Helios
    Outpost: 6 raw resources with 3-item yields and 20 s respawns, starter nodes close to spawn) and `StructureType`
    (Field Fabricator, Storage Locker, Solar Array, Habitat Pod, Starbase Core mapped to procedural GLB models + glow).
  - Unlock chain: Cobalt Ingot + Crystal Core/Hull Plate → Carbon Weave/Pulse Cell → hand-crafted Field Fabricator →
    Control Circuit/Power Coupler/Thruster Nozzle/Shield Emitter/Cannon Assembly/Mining Laser Head → 8 ship kits →
    Storage/Solar/Habitat/Starbase Core. `SandboxWorld.recipeUnlocked/recipeStationReady/canCraft/
    recipeBlockReason/craft` are host-authoritative and expose plain-language blockers ("LOCKED - craft Cobalt Ingot
    first", "NEEDS A PLACED FIELD FABRICATOR", "MISSING 2 COBALT ORE").
  - `SandboxWorld.Player` inventory (`items`), crafted history (`crafted`), placed `Structure` records and gather
    cooldowns; `gather/second` (range 3.4 m, cooldown, yield), `craft:<recipe>`, `install:<MODULE>`,
    `place:<STRUCTURE_ITEM>` commands; `stepGather(dt)` returns true when a node respawns (host marks dirty, clients
    predict cooldown). Snapshot gains `I|`, `C|`, `T|`, `G|` sections and a 4th `next=` column; v0.4 snapshots load
    with empty inventory/structures (backward compatible, tested).
  - Survival worlds start from nothing: legacy grid `build:`/`unbuild:` and `shipstarter` are creative-only, `orbit:`
    requires a valid assembled ship, and `prepareForHost` still lands ships for CONTINUE/lobby loads.
- **Simple, flavourful STARBASE SHIPWORKS (replaces the grid-layer shipyard as the default builder):**
  - Eight system cards (Cockpit Frame, Ion Engine, Maneuver Thruster, Fusion Reactor, Deflector Shield, Pulse Cannon,
    Cargo Bay, Mining Laser) each with flavour text, plain effects, installed/max counters, kit ownership and one big
    INSTALL button; `SandboxWorld.installModule` consumes the crafted kit and auto-lays-out a valid `ShipBlueprint`
    (cockpit centre, engine/thruster fore/aft, two reactor slots, shield/cannon/cargo/miner around the frame) so
    `OrbitSimulation`/`OrbitScene` work unchanged. Starbase Core must be placed first in survival; creative is free.
  - Live right-hand **HANGAR VIEW** bay camera retained; header shows FLIGHT READY / NOT FLIGHT READY with plain
    reasons; locked onboarding explains how to craft/place the Starbase Core; keyboard (`W/S`, `1-8`, `Enter`, `B`,
    `Esc`) + mouse/touch hit tests via `ShipyardScreen.systemAt/installButtonAt/systemOrInstallAt`.
  - Launching from the outpost pad is gated on `SandboxSession.hasFlightReadyShip()` with a clear status message;
    `SharedOrbitLink.ensureOrbitShip()` no longer grants a free starter ship.
- **FIELD FABRICATOR crafting & building UI (`C`):**
  - New `CraftingScreen` (engine:ui): four tabs with recipe counts, recipe rows showing READY / MISSING / LOCKED /
    NEEDS FABRICATOR + owned count, detail pane with flavour, inputs have/need, gives, unlock-after list, blocker/hint
    box, big CRAFT and PLACE buttons, status toast and full keyboard (`W/S`, `A/D`/`Tab`, `Enter`, `P`, `C`/`Esc`),
    mouse and touch routing (`CraftingScreen.tabAt/recipeAt/hitTest/craftButtonRect/placeButtonRect`).
  - New `StarfallGame` state `CRAFTING` with `openCrafting/closeCrafting/craftingSelectTab/craftingMove/craftingCraft/
    craftingPlace/craftingClick`; `P` places the selected crafted structure kit ~2.8 m ahead (host validates spacing
    and inventory); toolbar hint, status toasts and chat preserved.
  - In-world loop: `E` near a gather node sends `gather:<id>` (host checks range/cooldown); `SurfaceSession.
    populateSandbox` renders all placed structures (with glow lights) and the 21 gather nodes (distinct models/tints,
    dimmed while respawning); `SandboxHud` adds projected gather-node markers within 54 m, a centre `[E] GATHER ...`
    prompt or respawn countdown, a SUPPLIES inventory summary, updated hints, and Android on-foot CRAFT / SHIPWORKS
    shortcut buttons so touch-only players can reach both screens.
  - Fixed on-foot Android touch overlay: `GameInputProcessor.touchDown` no longer marks every touch as mouse activity
    (which had made `mouseActiveWithin(0.6)` always true and skipped the overlay/buttons).
- **Tests:** 110 JUnit tests (+7): new `engine:sandbox/CraftingTest` (5 tests: catalog integrity/acyclic chain/all raw
  gatherable, gathering range/cooldown/respawn, full survival progression + station gating + assembly gating +
  snapshot round-trip + legacy snapshot, creative crafting, empty-hangar readiness + full 9-cell build), new
  `SandboxSessionTest.survivalGatherCraftPlaceAndInstallFlowAcrossRelay` (5 game tests; host rejects out-of-range
  gather and legacy build, validates craft/place/install, replicates structures + flight-ready ship), extended
  `UiLogicTest` (CraftingScreen geometry, inventory summary, row status) and updated shipyard tests. Updated
  `SandboxTest`/`SandboxSessionTest` for no free starter ship.
- **Assets/harness/docs:** new deterministic `crafting` script + gallery screenshot (gallery now 24 images, ImgCheck
  30/30); `sandbox` script shows Blake's crafted starbase around the pad; `shipyard` script shows a fully installed
  ship and kit costs; `render-gallery.sh` includes `crafting`; README, CHANGELOG, SANDBOX, GAMEPLAY, MULTIPLAYER,
  ARCHITECTURE, RENDERING, ROADMAP (new Starfield-inspired multi-system "Living Universe" plan), AGENTS updated;
  version 0.5.0 (versionCode 6).

## 0.4.0 — 2026-12-23
### Added
- **Shared Vesper Orbit (multiplayer & single-player sandbox):**
  - `SandboxWorld` now stores each ship's orbital pose (`inOrbit`, x/y/z, yaw/pitch/roll, `throttle`) and a shared
    co-op raider wing (`OrbitRaider` ×4, deterministic inclined patrol around the relay station via
    `orbitRaiderPose`, host tick `stepOrbit(dt)` advancing the orbit clock and respawning dead raiders after 14 s).
    Host-authoritative `applyOrbitHit` validates the player, clamps damage to 200, credits `orbitKills` and rejects
    dead raiders. New commands: `orbit:x,y,z,yaw,pitch,roll,throttle` (creates a starter ship on first launch),
    `orbitdock`, `orbithit:raiderId,damage`, `shipstarter`. Snapshots store `orbit=` clock/kills, `O|` raider rows and
    a throttle column on `S|` ship rows (v0.3.0 snapshots without them still load; tested).
  - `OrbitSimulation` shared-target mode (`OrbitTarget` views, `setExternalTargets`): internal raiders no longer chase
    or fire; firing tests the aim cone against supplied host targets and emits `OrbitEvent.Type.SHARED_HIT` with the
    raider id and per-shot damage without mutating authoritative HP; kills come from the host world.
  - `SharedOrbitLink` bridge (implemented by `SandboxSession`): `refreshTargets`, `remoteShips`, `onSharedHit` (host
    applies immediately + broadcasts; clients send `orbithit:`), `publishOrbitPose` (`orbit:` command), `setInOrbit`
    (`orbitdock`), `sharedKills`, `ensureOrbitShip` (`shipstarter`). Host `tick` runs `world.stepOrbit(dt)` and marks
    the world dirty every 0.25 s while any ship is in orbit; clients predict `orbitTime` between snapshots.
  - `OrbitScene` draws remote players' ships assembled from their replicated blueprints and poses plus shared raiders
    from the target list. `OrbitSession` smooths remote poses between 10 Hz snapshots (exponential position blend,
    shortest-arc rotation, teleport snap > 400 m), refreshes targets each frame, uploads the local pose at 12.5 Hz,
    routes `SHARED_HIT` to `link.onSharedHit`, shows remote ship name tags, and feeds `OrbitHud` shared target
    brackets/HP + host kill counter. Launch/dock sets/clears `inOrbit` in the shared world. Offline single-player
    sandbox uses the same path with host-only state.
- **Live parked ship preview & hangar bay:**
  - `SurfaceSession.populateSandbox` renders built ships that are not in orbit hovering above Helios Outpost's pad
    (local ship at pad centre, other crew on flanking pads, gentle bob/yaw/pitch/roll, cool anti-grav underglow);
    the layout's static Aurora-7 is hidden in sandbox presentation. Blueprint edits replicate live.
  - `ShipyardScreen` re-laid out as a left-anchored working panel (palette, grid, stats, validation/resources; new
    `panelCenterX`, `bayX/Y/W/H` helpers) plus a **right-side HANGAR VIEW window**: `SurfaceSession` uses a framed 3/4
    presentation camera that auto-fits the current blueprint bounds, offsets the ship into the bay rectangle, slowly
    orbits, and adds a soft studio fill light; no enemies/FX/viewmodel in the bay. Overlay dim reduced (global 0.24,
    working panel 0.80, bay clear) and axis labels moved above the grid.
- **Persistence polish:**
  - Main menu gains **CONTINUE SANDBOX** (first row; dimmed with "no save" unless `saves/sandbox_slot1.txt` exists;
    `SandboxScreens.mainItemEnabled`), which starts a local sandbox from the snapshot with the player at the pad.
  - Host lobby **`L`** loads `saves/sandbox_slot1.txt` as the lobby's starting world (crew/ships/assets/creative flag,
    status line with crew/ship counts or a clear error). `SandboxWorld.prepareForHost(name)` guarantees host player 0,
    keeps existing ids collision-free and clears live orbit flags so saved ships land at the pad.
  - Menu geometry tightened (6 rows, 46 px pitch, 40 px height, centre 180) to stay above the footer at all scales;
    UI tests cover item indices, enable rules, fit and no-overlap.
- **Android orbit touch controls:**
  - New pure `engine:gameplay` `OrbitTouchInput` (`InputSource`, zero GL/Gdx): floating left-half stick produces analog
    yaw/pitch look deltas (1.75 / 1.30 rad/s at full deflection, scaled by ship turn rate), seven buttons FIRE, BOOST,
    DOCK, THR +/-, ROLL L/R with multi-touch pointer isolation and edge-triggered DOCK; `layout()` publishes geometry.
  - `OrbitHud.drawTouch` renders the stick ring/knob/crosshair and buttons from that geometry; `OrbitSession.setTouchInput`;
    `StarfallGame` polls hardware input plus `OrbitTouchInput` in `ORBIT`, routes Android touch down/drag/up to it in
    `GameInputProcessor`, and shows the overlay by default on Android (hidden in desktop harness captures).
  - `OrbitTouchInputTest` (4 tests): layout bounds/non-overlap across phone scales, analog steering into
    `OrbitSimulation` yaw/pitch, multi-touch throttle/roll/fire/boost/dock, cancel/hidden/re-grab/capture edge cases.
- **Tests:** 102 JUnit tests total (+8): `SandboxTest` shared orbit step/respawn/hit commands/save-load determinism and
  `prepareForHost`/legacy snapshot test (9), `OrbitSimulationTest` shared-target mode (10 orbit + 16 gameplay = 30
  gameplay), `OrbitTouchInputTest` (4), `SandboxSessionTest` end-to-end relay shared orbit (pose/hit/kill/dock, 4).
  `UiLogicTest` extended for CONTINUE SANDBOX geometry/enable rules.
- **Docs & harness:** `sandbox` script now builds Alex's Dart so its screenshot shows the parked ship hovering above
  the pad; `shipyard` screenshot shows the hangar bay; README, CHANGELOG, SANDBOX, MULTIPLAYER, GAMEPLAY, ARCHITECTURE,
  RENDERING, ROADMAP, AGENTS updated; version 0.4.0 (versionCode 5); gallery regenerated (23 images) + QC.
### Fixed (user-reported on device)
- **Moving grid lines / seams across the ground:** `TextureGen.paintRegolith` computed its ripple wave as
  `sin((u*6 + warp*1.6 + v*1.5) * 2π)`. The `v*1.5` term is not an integer number of cycles, so the ripple flipped
  sign at the V tile edge and the regolith albedo/AO/height maps were not seamless; the terrain shader's 6 m
  `GL_REPEAT` tiling then drew a visible world-fixed grid of seams over the sand. Changed to `v*5` (periodic) and
  regenerated the procedural textures. New `tools:assetgen/TextureGenSeamTest` generates the four terrain layers and
  asserts every albedo/normal/mask channel's wrap edge is continuous with its neighbouring interior pixels (and that
  the textures are not flat), so non-tileable terrain textures fail CI. Verified by before/after MOBILE renders of the
  outpost sand looking down (seams gone) and re-checked on the phone.

## 0.3.0 — 2026-12-22
### Added
- **Sandbox Protocol — multiplayer sandbox foundation** (pivot requested by the user: "Garry's Mod in a Starfield universe"):
  - `engine:net` (new module, Netty 4.1.93): length-prefixed `Packet`/`PacketCodec`, `LobbyCode` (`SF-XXXX-XXXX` 
    generate/normalize/match), `NetHost` (direct TCP server + relay registration, join/code/capacity validation, roster,
    snapshot/state broadcast, commands, chat, `broadcastChatFrom`), `NetClient` (direct + relay, blocking join,
    snapshot/roster/state/chat listeners), `RelayServer` (passphrase rendezvous relay forwarding opaque frames between
    a registered host and up to `capacity` clients through outbound connections — no port forwarding), `LanDiscovery`
    (UDP beacon on 47777, `browse()`), `tools:relay` `RelayMain` entry point.
  - `engine:sandbox` (new module, pure logic): `Resource`/`SimplePool`, `ShipModule` catalog (9 modules with mass,
    thrust, power, hull/shield/weapon/cargo stats and cobalt/crystal/cell/plating costs), `ShipBlueprint` (integer
    grid placement/costs/refunds/creative, single-cockpit rule, derived `Stats`, validation of cockpit/engine/
    6-neighbour connectivity/power, deterministic serialize/deserialize, `starterShip()` Aurora-7), `SandboxWorld`
    (players + starter resource pool, host id/lock permissions `canBuild`, command parser `move/spawn/remove/explode/
    build/unbuild`, per-player shipyard, prop gravity/bounce/settle physics, deterministic `save()`/`load()` text
    snapshot).
  - **Vesper Orbit flight & combat:** `engine:gameplay/orbit/OrbitSimulation` + `OrbitEvent` (arcade flight steer/
    throttle/roll/boost, blueprint-driven max speed/boost/turn rate/hull/shield/regen/weapon rate/damage/cannon count,
    unarmed ships cannot fire, aim-cone hitscan cannons, raider fighters patrol/chase/fire/respawn, asteroid push +
    damage, 1400 m soft arena, 4 s shield regen delay, dock beacon) + 9 tests; `OrbitSimulation(seed, blueprint)`
    wires shipyard stats to flight.
  - **Presentation:** `OrbitScene` (Environment.space deep-space palette with fixed exposure since auto-exposure
    maxes out on black space, planet Vesper model scaled to 2400 m radius, relay station, asteroid field, raider
    fighters, player ship assembled from blueprint cells using the 9 new module GLBs), `OrbitSession` (smoothed
    chase camera with FOV kick, pulse bolts/sparks/explosions/engine trail FX, event→audio, HUD), `OrbitHud` (hull/
    shield/boost/throttle/speed/heading/kills, raider brackets + LOCK + HP, dock beacon marker/prompt, damage flash),
    `SandboxScreens` (main menu with live vista, host lobby with join code/relay status/roster/creative toggle, join
    lobby with passphrase entry + LAN list, direct connect), `ShipyardScreen` (blueprint grid, module palette, live
    stats, wallet, validation, cursor ghost), `SandboxHud` (session header, join code card, crew roster, projected
    remote-player name tags, vitals, toolgun/wallet, chat lines, chat input, key hints).
  - **Game integration:** new `StarfallGame` states `HOST_LOBBY/JOIN_LOBBY/DIRECT_CONNECT/JOINING/SHIPYARD/ORBIT`;
    `SandboxSession` coordinator (NetHost/NetClient ownership, thread-safe event queue, host 10 Hz dirty snapshots,
    client 15 Hz `move:` uploads, command submit, chat, LAN refresh, async join with error reporting); single-player
    sandbox (local authoritative world, no sockets), host lobby with direct port + async relay registration, join by
    typed code (LAN match → direct, else relay), direct connect, shipyard edits submitted as commands, toolgun
    (SPAWN/REMOVE/EXPLODE + prop cycling, holsters VK-7), chat (Enter/Esc, input disabled while typing), remote
    players + props rendered via `SurfaceSession.populateSandbox`, Aurora-7 boarding launches orbit with the local
    ship blueprint (or starter Aurora-7), dock/Esc returns to the outpost, `Esc → Save` writes
    `saves/sandbox_slot1.txt`.
  - **Assets:** 9 procedural shipyard module GLBs (`ship_cockpit/hull/engine/thruster/cannon/shield/cargo/miner/power`,
    ~2 m grid cell size, forward -Z, emissive engine/glow materials) and `planet_vesper.glb` (unit sphere with
    `vesper_ocean`, `vesper_land`, `vesper_clouds` materials + latitude bands/polar caps) in process — 32 models total.
  - **Harness:** new deterministic scripts `menu`, `sandbox`, `shipyard`, `host`, `join`, `direct`, `orbit`,
    `orbit_combat`; gallery expanded to 23 screenshots; `verify-headless.sh` renders an orbit smoke shot too.
  - **Docs:** new `docs/MULTIPLAYER.md`, `docs/SANDBOX.md`; README, RENDERING, GAMEPLAY, ROADMAP, ARCHITECTURE,
    AGENTS updated; version 0.3.0 (versionCode 4).
- **Renderer:** `Environment.autoExposure` is now honoured by the renderer (`quality.autoExposure && env.autoExposure`),
  enabling fixed-exposure space scenes; `Environment.updateSpace()` palette brightened to deep navy horizon/ground so
  the starfield isn't crushed to black.
### Fixed after review
- `SandboxWorld.spawnProp` only accepts models in `SPAWN_MODELS` (cargo_container, habitat_dome, solar_array,
  alien_tree, crystal_cluster, rock_formation, monolith_arch); unknown/path-like spawn commands are rejected and
  covered by tests (prevents a bad client command from crashing peers while loading models).
- Orbit cannons split the blueprint's folded multi-cannon damage across the cannon bank per volley so effective
  DPS matches `ShipBlueprint.Stats.dps`; host prop physics now runs fixed 0.05 s substeps at real-time rate
  independent of the 10 Hz replication timer (+ test).

### Tests
- 94 JUnit tests total: new `OrbitSimulationTest` (9), `SandboxTest` (7), `NetSessionTest` (5, real TCP loopback
  direct + relay + lobby rejection + LAN beacon), `SandboxSessionTest` (2, real relay end-to-end host↔client roster/
  snapshot/spawn/build/chat/move/reject), `UiLogicTest` shipyard grid + menu geometry (1 new). `glslcheck` 25/25, gallery/smoke QC, APK verify and real-device
  check in the run artifacts.

## 0.2.2 — 2026-12-22
### Fixed (real-device pass on moto g play 2026 / Mali-G57 MC2 / Android 16)
- **Android mouse look & buttons:** pointer capture delivers all mouse events to
  `View.onCapturedPointerEvent` / `OnCapturedPointerListener`, which LibGDX does not consume — captured mouse
  motion and clicks were silently dropped. The launcher now registers `setOnCapturedPointerListener` (API 26+),
  forwards relative look deltas (`AXIS_RELATIVE_X/Y`, with `getX/getY` fallback) and tracks captured mouse buttons
  through a new `MouseButtons` provider used by `GdxInputSource` (left = fire, right = ADS). Uncaptured hover motion
  now diffs absolute `AXIS_X/Y` positions so mouse look also works if pointer capture is unavailable.
- **Inverted Y look:** screen/mouse `dy` is positive downward but `InputState.lookDeltaY` is positive upward;
  `GdxInputSource` now negates Y so moving the mouse up looks up.
- **Stuck movement after key release:** `GdxInputSource` only wrote movement axes when the new value was non-zero
  (or the previous state was already zero), so releasing `W`/`A`/`S`/`D` left the last axis held forever. Axes are
  now written every poll (each source owns an isolated `InputState`), and look motion is always drained so it
  cannot bank across pause. Regression test added.
- **Display cutout / black side strip:** LibGDX 1.14 skips `layoutInDisplayCutoutMode` on API 35+; on Android 16 the
  landscape surface was 1534×720 instead of 1604×720 (70 px camera-cutout strip). The launcher now applies
  edge-to-edge (`setDecorFitsSystemWindows(false)`, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, modern
  `WindowInsetsController` hiding) on create and on focus regain: full 1604×720 surface.
### Added
- **On-device telemetry:** interactive play logs `AuroraPerf` every 2 s with fps, avg/p95/max frame ms, effective
  render scale, internal resolution, preset, state, section timings (update/populate/render, streamer, grass, renderer
  passes) and player position/yaw. Harness modes stay deterministic and quiet. `quality_override.txt` in the app's
  local files directory chooses the startup preset for automated ADB sweeps; `FrameStats` is a tested pure helper.
- **CPU-side mobile optimizations (measured on device):**
  - `EnemySystem` now gates line-of-sight ray-marching and sentinel ground-height queries by distance/state; the
    previous always-on LOS over every enemy cost ~55 ms/frame (now <1 ms). `simPlayer`/`simPrompt`/`simEnemy`
    timings are exposed for telemetry.
  - `GpuModel.upload` merges primitives sharing a material (Sentinel Frame 51 → 7 primitives), cutting skinned draw
    calls ~7×.
  - Enemy draw/skinning distance culling (140 m in `SurfaceSession`); static prop draw distance, terrain view
    distance and terrain build budget are quality knobs (`propDrawDistance`, `viewDistance`, `terrainBuildBudget`).
  - Frustum culling of terrain chunks in the G-buffer pass; shadow cascades only submit static batches, terrain
    chunks and skinned instances that can affect that cascade's range.
  - `common/shadow.glsl` honours `uShadowCascadeCount` so 1–3 cascade presets never sample or blend into absent
    shadow layers.
  - `TerrainChunk.build` samples heights once per grid vertex, derives normals from the height grid and reuses
    them for splat weights (was 9 `height()` calls per vertex; ~170 ms → ~6–15 ms per LOD0 chunk), and copies edge
    vertices for skirts. `TerrainStreamer` builds nearest chunks first, caches chunk centre heights, and uses
    quality build budgets (1 on MOBILE/LOW).
- `Scene`/`Renderer` per-pass CPU timings (`env/shadow/gbuffer/ssao/lighting/transparent/post`) recorded in
  `RenderStats.passMillis()`.
### Changed
- MOBILE/LOW/MEDIUM presets retuned for the measured bottlenecks: MOBILE uses 1 shadow cascade @1024 / 55 m,
  200 m terrain view, 150 m prop distance, 1 chunk build/frame; LOW 2 cascades / 250 m / 200 m; MEDIUM 3 cascades /
  300 m / 450 m. HIGH and ULTRA visuals are unchanged (ULTRA prop distance 1200 m). Presets are not modified further.
- Title screen shows v0.2.2.
### Verification
- **Real device (moto g play 2026, MediaTek MT6835, Mali-G57 MC2, 1604×720, Android 16):** MOBILE gameplay
  44–54 fps (avg ~19–23 ms, 722–802 px wide internal, ~120 draws / ~100 shadow draws, 135k tris) vs 5–6 fps
  before; ULTRA with adaptive scale ~24–30 fps and stable; terrain streaming hitching reduced from ~150–220 ms
  stalls to a few ms. Full-width 1604×720 screenshots verified; mouse look, captured buttons, W release and Y axis
  verified live.
- 69 JUnit tests pass (incl. `FrameStatsTest` 4, `QualitySettingsTest` 5, `GameplayTest` 16), `glslcheck` 25/25,
  `verify-headless.sh` PASS (21/21 image QC), 6/6 MOBILE smoke renders pass QC, APK 22 MB `versionName 0.2.2`
  `versionCode 3` passes `verify-apk.sh`.

## 0.2.1 — 2026-12-22
### Added
- **MOBILE quality preset + retuned LOW** (`engine:render/QualitySettings`): Android now defaults to `MOBILE`
  (0.62 render scale, 2 shadow cascades @1024 / 65 m, SSAO/sun shafts/CA/grain off, 8 point + 2 spot lights, 22 m
  grass, 10 ambient particles, 0.5× FX, low-cost sky, 64² IBL cubemap with 4 prefilter mips / 32 GGX samples and a
  64² BRDF LUT) while keeping shadowed sun, bloom, auto-exposure, ACES, IBL, water, particles and FXAA. New quality
  knobs: `grassRadius`, `ambientParticles`, `fxScale`, `lowCostSky`, `envSkySize`, `envPrefilterLevels`,
  `envPrefilterSamples`, `brdfSize`. Presets ordered `MOBILE < LOW < MEDIUM < HIGH < ULTRA` with cycle/parse helpers.
- **PerformanceGovernor** (`engine:render`, pure logic + 5 tests): 1 s sampling windows, drop step 0.08 when average
  frame time exceeds the target (42 fps Android / 55 fps desktop), raise step 0.05 with a hysteresis band, clamps to
  `[minScale, baseScale]`, ignores single hitches and invalid frames, resettable. 9 new JUnit tests total
  (`PerformanceGovernorTest`, `QualitySettingsTest`).
- **Dynamic resolution**: `Renderer.setRenderScale(float)` and `Renderer.renderScale()` reallocate only screen-sized
  targets when the rounded size changes; `setQuality()` now also rebuilds IBL targets when bake sizes change.
- **Cheaper sky / IBL paths**: `common/sky.glsl` `uLowCostSky` path (single star layer, hash galaxy band, one-fbm
  clouds with directional lighting, cheaper gas giant bands); `env_prefilter.frag` honours `uPrefilterSamples`
  (`4..64`). Still 25/25 GLES 3.0 programs in `glslcheck`.
- **Runtime graphics switching**: pause menu now has `GRAPHICS: <preset>` (Enter/click cycles, Left/Right steps
  presets) that applies a preset live via `renderer.setQuality` + `SurfaceSession.applyQuality` (grass radius,
  ambient particles, FX particle budgets) and resets the governor base. `--quality` accepts `MOBILE`; Android caps
  foreground FPS at 60 and defaults to `MOBILE` unless `-Dstarfall.quality` is set (desktop harness default stays
  `HIGH`).
### Changed
- Grass scatter radius and ambient particle counts moved onto the quality preset; FX particle counts scale with
  `fxScale` while keeping every effect visible. Title screen shows v0.2.1 and mentions pause-menu graphics switching.
### Verification
- 63 JUnit tests pass, `glslcheck` 25/25, `verify-headless.sh` PASS (HIGH smoke renders + 21/21 image QC), 6/6
  MOBILE smoke renders (vistas + gameplay) pass image QC at 694×391 internal resolution (about 35% fewer triangles,
  half the shadow draws and ~25–35% lower software-render frame time on llvmpipe), Android APK rebuilt at
  versionName 0.2.1 and `verify-apk.sh` PASS.

## 0.2.0 — 2026-12-22
### Added
- **engine:gameplay** (new implementation, 15 tests): KBM-first input layer (`InputState`, `GameAction`, `InputBindings`, `InputSource`, `CompositeInputSource`, `VirtualInputSource`, `GdxInputSource`, `TouchInputSource`, `MouseDeltaProviders`); `PlayerController` (walk/sprint/crouch/jump/energy dash, capsule-vs-world collision + step-up, head bob, landing dip, recoil, FOV kick); `Weapon` VK-7 Pulse Rifle (bloom, recoil, ADS, reload, charged alt-fire); `EnemySystem` (Sentinel Frame state machine + Wisp drone orbit/bolts, capsule/sphere ray hits, crits, LOS); `InteractionSystem`, mining cutter, `PlayerStats`, `Inventory`, `ItemType`, `QuestLog` (5-quest chain), `SurfaceSimulation` (deterministic events, loot pickups, save/load), `SaveData`/`SaveCodec` JSON.
- **engine:ui**: `UiBatch` (GLES-safe pixel-space 2D batch on ui shaders), `FontAtlas` (JetBrains Mono regular/bold atlases), `Hud` (crosshair, hit markers, vitals, ammo, compass with pings, quest tracker, prompts, feed, scanner overlay, touch overlay), `Screens` (title, pause, inventory, death, victory), `Palette`, `TextUtil`; logic tests.
- **engine:audio**: runtime WAV synthesizer (`Synth`), `SoundBank` (27 deterministic clips), `AudioSystem` (LibGDX Sound playback, positional pan/attenuation, loops, ambience, graceful headless no-op); tests.
- **game**: `SurfaceSession` (camera/viewmodel feel, skinned Sentinel animation via AnimationEvaluator, Wisp drawing, FX particles/tracers/explosions, event→audio/HUD routing, HUD projection); `StarfallGame` state machine (TITLE/PLAYING/PAUSED/INVENTORY/DEAD/VICTORY) + deterministic `--script` harness (title, hud, combat, scanner, inventory, pause, victory, death).
- **android**: audio enabled + wakelock; pointer capture controller, generic-motion listener forwarding relative mouse axes (`AndroidMouseDelta`), Back key mapped to Escape; APK rebuilt & verified.
- **assets**: UI fonts (`ui_font`, `ui_font_bold`) in assetgen; sparser regolith pebbles, brighter solar cells, painted-metal flake wear.
- **verification**: 8 new 1280x720 gameplay screenshots (`docs/screenshots/game_*.png`), QC thresholds tuned for dark menu overlays (16/16 pass), `scripts/render-gallery.sh` covers scripts, `scripts/verify-headless.sh` renders vistas + gameplay scripts.
### Changed
- `WorldLayout` spawn moved back from the landing pad for a clearer first view; title vista camera fixed; version 0.2.0.

## 0.1.0 — 2026-12-22
### Added
- **engine-core**: archetype ECS (deferred destroy, cached typed queries, hierarchy transforms), typed EventBus, Services, FrameTime, deterministic xoshiro256** RNG, tileable Perlin/Worley/fBm/ridged noise, Aabb/Frustum/Easing, SnapshotIO JSON, 17 tests.
- **engine-assets**: glTF 2.0 `.gltf`/`.glb` loader (PBR materials, skins, animations, hierarchy), animation evaluator (slerp/skinning), PNG + Radiance HDR loaders, AssetStore, tests.
- **engine-render**: deferred HDR PBR pipeline — 4-cascade CSM shadows, RGBA16F G-buffer MRT, SSAO + blur, sun + 24 point/12 spot lights, IBL prefilter bake (sky cube, irradiance, GGX chain, BRDF LUT), analytic sky with ringed gas giant/moon/clouds/stars, water, soft particles, bloom, GPU auto-exposure, sun shafts, ACES composite + grading, FXAA; material/model libraries, scene batches, render stats, screenshot helper, GL capability probe with float-format fallback.
- **engine-physics**: heightfield + OBB ray casts, ground height with step-up, capsule push-out/slide, LOS, tests.
- **engine-world**: Vesper Frontier — analytic terrain with 5 regions, cobalt lake, splat weights, WorldLayout (props, colliders, lights, spawns, interactables), 64 m LOD terrain chunks + streamer, instanced wind grass.
- **game/desktop**: StarfallGame harness with 9 camera/lighting vistas, SurfaceScene, Content cache; desktop launcher flags (`--view --shot --width --height --frames --quality --noshadows --debugshadow`).
- **tools/assetgen**: 15 procedural tileable PBR material sets + emissive maps, 22 GLB models (outpost modules, freighter wreck, monoliths, crystals, flora, Aurora-7, raider fighter, VK-7 rifle, Wisp drone, Pathfinder, relay station, asteroid, skinned Sentinel Frame with 6 animations), grass card, JetBrains Mono UI font atlases.
- **tools/glslcheck**: C EGL-surfaceless GLES 3.0 validator; 25/25 shader programs pass.
- **android**: GLES 3.0 AndroidApplication launcher, manifest/theme/icon, native libs (arm64-v8a, armeabi-v7a), assets; debug APK builds and verifies (22 MB).
- **verification**: deterministic headless renders under weston/Xwayland/llvmpipe, 1280×720 screenshot gallery in `docs/screenshots`, image QC (`tools/qc/ImgCheck.java`, 8/8 pass), `scripts/verify-headless.sh`, `scripts/verify-apk.sh`, `scripts/render-gallery.sh`.
- **docs**: README, ARCHITECTURE, RENDERING, WORLD, GAMEPLAY (design), ROADMAP (gap analysis vs Starfield), AGENTS, CHANGELOG, MIT LICENSE.

### Not yet implemented (see docs/ROADMAP.md)
- FPS gameplay (player, weapons, enemies, RPG systems), HUD/menus, audio, Vesper Orbit flight, Netty multiplayer (`engine:net`, `tools:relay`, lobby), touch controls, Android pointer-capture mouse look.
