# Roadmap & Gap Analysis — Aurora Engine / Starfall: Helios Reach

## North Star — "Living Universe" (user vision, Starfield-inspired sandbox)

The long-term goal is a **co-op Starfield-style space life sandbox** hosted peer-to-peer: you wake up on a random
starter planet with nothing, scavenge, craft and build a base, assemble a ship, and eventually leave the planet to
roam a procedurally generated universe of star systems. You can fly your ship from the **inside — a real first-person
cockpit** — or switch to third-person chase; land on other planets for rarer resources; mine asteroids; dock with,
board and even crew each other's ships; walk around inside your own ship while it drifts in orbit; build starbases on
any planet; and choose your own path like in Starfield (bounty hunter, smuggler, trader, explorer, pirate, colonist)
with credits, factions, contracts and consequences. No central server is required: any player hosts, friends join via
relay rendezvous (no port forwarding), LAN discovery or direct IP, and every universe is seeded so friends share the
same worlds.

Reference systems studied (Starfield): seeded systems/planets + planet scanning/survey data, landing spots and
outposts with extractors/cargo links, modular ship building and power allocation, grav-drive star-system jumps,
first-person/third-person toggle and physical ship interiors (cockpits, habs, cargo holds), docking/boarding and ship
commandeering, contraband + shielded cargo holds + scanner checkpoints, bounty missions, faction questlines
(Freestar Rangers / UC Vanguard / Crimson Fleet), backgrounds + traits, and skill challenges.

### Milestones

- **v0.5.0 — From Scratch: survival crafting, starbases & STARBASE SHIPWORKS.** 21 hand-gather nodes
  (6 raw resources, respawns), 24-recipe prerequisite/station crafting chain, 30 items, Field Fabricator + Storage
  Locker + Solar Array + Habitat Pod + Starbase Core placed in the world, simple 8-system STARBASE SHIPWORKS with
  live hangar bay and crafted kits, launch gating on flight readiness, host-authoritative multiplayer replication,
  Android touch controls + on-foot CRAFT/SHIPWORKS buttons, gallery 24 images, 110 tests, APK 0.5.0 (versionCode 6).
- **v0.6.0 — Cockpit View.** Starfield-style first-person pilot seat: procedural 1600x720 canopy
  frame (pillars, cyan conduits, brow sensor, dashboard, binnacle, instrument wells, glass lips), live speed/throttle
  dials with needles and boost arc, heading recess, hull/shield/weapon console, heading-up 700 m radar blips, target
  brackets/LOCK, dock prompts, damage warnings, cockpit camera with throttle/boost FOV kick and speed/boost/hit shake,
  `V` key + tappable CHASE/COCKPIT button with remembered preference, deterministic `orbit_cockpit` gallery shot,
  `CockpitFrameTest` + `UiLogicTest` cockpit geometry tests; 112 tests total. (Interiors/docking/power moved to v0.7.0.)
- **v0.7.0 — Living Ship.** Shipped: walk-around ship interiors derived from installed modules
  (`ShipInteriorLayout`/`InteriorWalker`/`InteriorScene`, `F` from chase or cockpit, coasting ship, real windows onto
  orbiting space, stations/crew/lights); docking panel with player ships and deterministic NPC traders/raiders
  (`board`/`comeaboard`/`leaveaboard`/`trade`/`commandeer`), `TradeOffer` barter, raider capture + Corsair Skiff
  commandeering with active-ship relaunch; multi-crew PASSENGER/GUNNER seats, host-validated gunner volleys, replicated
  interior poses + crew manifests; `ShipPower` ENG/WPN/SHD/GRAV allocation (identity 2/2/2/2 default, reserve pips from
  extra reactors, grav charge/readiness) in chase + cockpit dashboards with keyboard + touch controls and host-validated
  replication; snapshot `A|/W|/N|` rows; 130 tests, 28-image gallery, APK 0.7.0 (versionCode 8). Deferrals recorded
  below: actual star-system jump travel/star map (v0.8.0), credits economy (v0.9.0), container/loot UI in rooms,
  station collision props, fleet-switch UI for the previous hull after commandeering, NPC traffic/combat AI, encrypted
  relay traffic.
  - *Walk-around ship interior:* `F` unbuckles from the pilot seat into a first-person cabin view (cockpit, reactor
    corridor, cargo hold rooms assembled from the installed modules, landing gear/hangar pad view) while the ship keeps
    coasting in orbit; sit back down to fly. Simple walk/collide inside a procedural interior module; shows crew and
    passengers aboard. Docked players can come aboard and look around with you.
  - *Docking, boarding & commandeering:* hail/dock with other player ships and NPC traders/raiders; docked panel to
    trade, board (crew walks aboard), or commandeer captured raiders; shared "my ship" ownership, passenger list and
    multi-crew pilot/gunner seats.
  - *Ship systems depth:* power allocation (engines/weapons/shields/grav drive), weapon groups, hull/shield readouts
    in both views; advanced ship workshop stays optional beneath the simple STARBASE SHIPWORKS flow.
- **v0.8.0 — Procedural Frontier.** Shipped: seeded `Universe`/`StarSystem`/`Planet` catalogs in
  `engine:sandbox` (3–5 systems, 2–5 planets + moons + asteroid belt each, biome/atmosphere/hazard/palette/resource
  and scan/survey profiles from the world seed), backward-compatible snapshot rows; `ShipModule.GRAV`/Grav Drive
  Kit/recipe + procedural `ship_grav.glb` + range/charge gating via `ShipPower`; host-authoritative `jump:` travel
  with intra/inter-system time/range/cooldown; `StarMapScreen` (`M`/button) with catalogs, dossiers, route/ETA and
  PLOT & JUMP; destination-aware `OrbitSimulation`/`OrbitScene`/HUD; `TerrainProfile` frontier `TerrainField`/
  `WorldLayout`/`SurfaceScene`/`SurfaceSession.loadPlanet` with per-planet surfaces, hazard-thinned gather rings,
  planet-scoped outposts and launch/landing per planet; shared-belt `mine:` asteroid mining (miner module, WPN power,
  cooldown, cargo capacity, depletion/respawn, HUD markers/beam); Outposts v2 Ore Extractor + Cargo Link structures
  with solar power gating, per-planet storage, host tick + 8 h offline catch-up on load, `V` collect / Android
  button. 147 tests (+17), 33-image gallery (star map, jump arrival, asteroid mining, frontier surface, outpost v2),
  glslcheck 25/25, MOBILE/APK verification, version 0.8.0 (versionCode 9). Deferred honestly: moons are cataloged
  and shown in the Star Map dossier but not yet selectable jump targets; asteroid belts are orbit-mining sites, not
  landable; frontier planets reuse the four Vesper PBR splat textures tinted by biome palette instead of bespoke
  terrain texture sets; extractors always produce the planet's primary raw resource (no per-rig selection or
  multi-hop cargo networks); offline outpost catch-up uses save-file age on CONTINUE/host-lobby load (snapshots stay
  timestamp-free for deterministic round-trips); v0.7 deferrals (container loot UI, station collision props,
  fleet-switch UI, NPC traffic AI, encrypted relay traffic) remain open.
- **v0.9.0 — Paths & Paychecks (play your way).** Shipped: credits + background/trait start
  selection (Bounty Hunter, Smuggler, Explorer, Trader, Pirate, Colonist), host-authoritative per-location market
  (four trade goods, deterministic price factors, cargo limits, black-market fence, survey-data sales), rotating
  faction contract boards for six archetypes (BOUNTY, SMUGGLE, SURVEY, TRADE, RAID, COLONY) with accept/abandon/
  claim, three factions with reputation tiers, price favour and two questline outcomes each, contraband crafting +
  Shielded Cargo Hold module (`SHIELD_CARGO`, `ship_shield_cargo.glb`) + deterministic outpost checkpoint scans with
  fines/confiscation, surface bounties, NPC trader raids, colonist outpost tiers, crew recruitment + four stations
  with bonuses/wages, six use-based skills (ranks 0–4), `CareerScreen` 5-tab overlay + HUD lines/Android/orbit CAREER
  buttons + scan banner, host-authoritative snapshot rows `time=/E|/F|/Y|/Q|/H|` + `B|` tier/owner, 165 tests,
  40-image gallery, glslcheck 25/25, APK 0.9.0 (versionCode 10). Deferrals recorded under "What v0.9.0 is".
- **v1.0.1 — touch hotfix:** fixed inverted on-foot touch look Y, made on-foot touch controls visible
  from launch on Android (sandbox HUD draws the shared overlay), multi-touch pointer forwarding, working II pause
  button, caught Android Back, compact touch HUD layout, tappable CLOSE buttons on Career/Field Fabricator/
  STARBASE SHIPWORKS, main-menu hit boxes matched to the visible left-column buttons, Android touch no longer counts
  as holding the mouse trigger (stuck VK-7 fire), pause-menu LOOK SENSITIVITY setting (0.5x–2.0x, persisted), version
  label fixed, 187 tests, version 1.0.1 (versionCode 12).
- **v1.0.0 — A Living Universe (cohesion & onboarding).** Shipped: derived `FieldGuide` (4 chapters,
  13 steps, lifetime action counters in optional `V|` rows, legacy derivation), `FieldGuideScreen` overlay
  (F1 + GUIDE buttons on foot/orbit, checklist, objective card, 12-row controls cheat-sheet, hit-tested at three
  resolutions), HUD next-objective cards (surface + chase/cockpit orbit) + completion toast, fleet roster &
  host-validated `ship:<id>` switching with a sixth `CareerScreen` FLEET tab and orbit relaunch, landable moons in
  the Star Map/jump/surface/outpost pipeline (closing the v0.8 deferral), deterministic searchable interior loot
  containers with host-validated `loot:<containerId>`, `InteriorScene` opened/unopened rendering + E/tap prompt,
  optional `L|` snapshot row and `LocalState` replication; 185 tests, 44-image gallery, glslcheck 25/25, APK 1.0.0
  (versionCode 11). Deferrals recorded under "What v1.0.0 is".
- **v1.1.0 — Living Frontier (living lanes, solid stations, selectable rigs).** Shipped: deterministic five-contact
  `Traffic` per world (Free Traders hauler, Helios Authority patrol cutter, independent mining barge, Blackwake
  smuggler, corsair raider) with seeded call signs/offers/lanes/poses; `ShipBlueprint.patrolCutter()/minerBarge()`;
  host-validated `hail:<contactId>,<action>` actions TRADE (2 legal goods, credits + cargo), SCAN (voluntary
  contraband checkpoint sharing the caught/fooled roll; clean pass +2 Authority), BUY_ORE (3 raw for credits),
  BUY_CONTRABAND (1 contraband, cargo slot, scan risk), PAY_TOLL (60 s stand-down) and DEFY (60 s corsair ambush with
  +25 cr per raider kill and +3 Authority), 22 s/60 s cooldowns, 1400 m comms range; `CommsScreen` overlay (`H` /
  COMMS button in chase + cockpit) with contacts, dossier, offer, host status, action/alt buttons and 3-resolution
  geometry tests; orbit world call-sign markers + cockpit radar blips; `SharedOrbitLink.LocalState` traffic fields
  (`worldSeed`, `orbitTime`, `trafficMessage`, `trafficAmbush`, cooldown/price arrays) and optional `J|`/`X|` snapshot
  rows (legacy-compatible); `OrbitSimulation.StationProp` deterministic station-frame collision spheres (core, 8 ring
  segments, 4 wing volumes + visible cargo pods, solar arrays, comms mast using existing models) rotating with the
  station, push-out collision, 14 damage, 1.2 s cooldown, `HIT_STATION` sparks/audio/HUD status, two-pass relaxation
  and spacing so adjacent props cannot trap a ship; per-rig extractor selection (`Structure.rigResource`,
  `PlanetBase.buffers/rigCarry`, `extractorRigs`, `rigResource`, `rigRateMultiplier` primary 1.0 → scarce 0.4 by
  planet wealth, `rigCycleBlockReason`, `cycleRigResource`/`setRigResource`; commands `rig:<id>` / `rig:<id>,<item>`,
  id-ordered solar power, mixed-resource Cargo Link routing; optional 11th `T|` rig column and `B|` buffer/carry
  maps with legacy loads); `OutpostScreen` overlay (`O` / on-foot OUTPOST touch button, six-button column at 40 px
  pitch with relocated vitals, rig list, power/yield/resource, buffer/storage lists, cycle action, 3-resolution
  geometry tests). 210 tests (+23), 47-image gallery (`traffic_comms`, `traffic_lanes`, `outpost_rigs`), glslcheck
  25/25, APK 1.1.0 (versionCode 13). Deferrals: traffic is comms-menu driven (no dialogue trees, escorts or boardable
  civilian AI); DEFY scrambles the shared raider wing rather than spawning traffic-only fighters; station volumes
  are sphere clusters, not mesh-accurate collision; Cargo Links route only to the local world's outpost storage (no
  multi-hop inter-outpost logistics yet).
- **v1.1+ — Community & polish.**
  - P2P hosting polish: relay server browser, optional room passwords/TLS, host migration-like rejoin/grace,
    snapshot deltas for bigger universes, seed-sharing/join-by-copying universe seed.
  - Authored/CC0 PBR assets + cockpit/interior models, TAA, clustered lights, ASTC/ETC2 mobile textures, device
    benchmark suite, moddable data files for recipes/items/contracts.
  - Living-frontier follow-ups: deeper NPC traffic/combat AI and scripts, passenger helm view, multi-hop cargo
    routing, encrypted relay traffic, bespoke frontier terrain texture sets, hand-authored quest chains/encounters.

### Technical notes for v0.8.0 (Procedural Frontier)
- Universe: `engine:sandbox/Universe` (systems, planets, belts, drives, scans) seeded from world seed; snapshots gain
  `U|`/`P|` planet/base rows; surface scene rebuilt per planet from a palette/seed descriptor without breaking the
  Vesper outpost experience; jump travel via `jump:<systemId>` with drive range + fuel/time cost gated on the v0.7
  `OrbitSimulation.gravCharge/gravReady` and GRAV pip rate; asteroid mining via existing mining laser stats.
- Living Ship follow-ups to fold in if time allows: room container/loot UI, station collision volumes, fleet switching
  between owned hulls (after commandeering), NPC trader/raider traffic AI and hailing, passenger helm view, interior
  variants per module arrangement (rooms are currently derived from module presence/counts), encrypted relay option.

## What v1.1.0 is
**Living Frontier** — the orbital lanes and outposts feel inhabited and controllable. Every world's orbit gets five
deterministic seeded `Traffic` contacts (Free Traders hauler, Helios Authority patrol cutter, independent mining
barge, Blackwake smuggler, corsair raider) with unique call signs, offers, lanes and poses driven by the shared orbit
clock. `CommsScreen` (keyboard `H` or the COMMS button in the chase/cockpit HUD; top-right stack below GUIDE) lists
contacts with distance and cooldown, shows the selected dossier, offer and host-authoritative status, and exposes the
host-validated actions: TRADE legal cargo, submit to a patrol SCAN, BUY_ORE, BUY_CONTRABAND, PAY_TOLL or DEFY the
corsairs (scrambles the raider wing for 60 s and pays +25 cr per kill). Hails need an orbiting pilot seat, are inside
1400 m comms range and cool down for 22 s (60 s for toll/defy); every outcome is logged and written to
`trafficMessage`, replicated to clients through `LocalState` and persisted in optional `J|`/`X|` rows. Traffic hulls
are drawn from their blueprints, tagged in the HUD with call sign/role/distance and shown as coloured radar blips.
The relay station is solid: deterministic sphere volumes wrap its core, habitat ring and solar wings, and five visible
exterior props (two cargo containers, two solar arrays, a comms mast) are bolted around it, all rotating with the
station. Impacts push the ship clear (two relaxation passes), deal 14 damage on a 1.2 s cooldown and emit
`HIT_STATION` FX/audio plus a HUD status. Extractor rigs can each select a raw resource from their planet's richness
profile (`rig:<id>` cycles, `rig:<id>,<item>` sets): the richest resource yields 100%, scarcer ones fall toward 40%
by planet wealth, solar power feeds rigs in id order and Cargo Links route every per-resource buffer (total cap 30)
into storage. The new `OutpostScreen` (`O` / on-foot OUTPOST touch button) shows the rigs, yield/power state, buffer
and storage; the touch shortcut column now holds six buttons with vitals lifted clear of it. 210 tests (+23),
47-image gallery (+ `traffic_comms`, `traffic_lanes`, `outpost_rigs`), glslcheck 25/25, version 1.1.0
(versionCode 13).

Deferred honestly for v1.1+: traffic hails are comms-menu actions (no full dialogue trees, wing escorts or boardable
civilian AI); DEFY scrambles the shared raider wing instead of spawning traffic-only fighters; station collision uses
generous sphere clusters instead of mesh-accurate hit volumes; Cargo Links still route only to local outpost storage
(no multi-hop inter-outpost networks); the market still has four goods with unlimited supply; crew remain stat
companions; and the community/polish items above remain open.

## What v1.0.0 is
**A Living Universe** — the cohesive 1.0 release: everything shipped from v0.1 to v0.9 plus the onboarding,
fleet, moon and interior-loot closure that makes the whole journey learnable and playable end to end.
`FieldGuide` (engine:sandbox, pure) defines four chapters and 13 ordered steps — Choose Your Background; Gather Raw
Resources; Craft & Place a Field Fabricator; Install Your First Ship System; Assemble a Flight-Ready Ship; Launch Into
Orbit; Mine an Asteroid; Grav Jump to Another World; Survey a World; Make a Trade; Complete a Contract; Commandeer a
Raider; Hire Crew or Upgrade Your Outpost — each with a concrete hint and key hint. Completion is derived from real
`SandboxWorld`/`CareerState` state (crafted set, structures, installed modules, flight readiness, career fields, crew
and outpost tiers, `surveyedBodies`) plus six lifetime counters (`gathered`, `launched`, `mined`, `jumped`, `traded`,
`commandeered`) persisted in an optional `V|player|g|l|m|j|t|c` snapshot row; snapshots without it derive sensible
defaults (raw stock/crafted history, orbit/non-starter location, raw cargo, multiple owned hulls). `FieldGuideScreen`
opens with `F1` or the tappable GUIDE button (on-foot Android column and orbit top-right stack): left column lists
chapters, completion boxes, step counts and the NEXT marker; right column shows the selected objective (title, wrapped
hint, KEY chip, step position, completed/upcoming state) and a 12-row controls cheat-sheet; keyboard (`W/S`,
`Home`/`End`, `Enter`), mouse and touch share static hit-tested geometry at 1280×720, 1604×720 and 1920×1080. Both
`SandboxHud` and `OrbitHud` show a compact top-centre next-objective card (title, `done/total`, key hint, F1 hint,
green when complete; orbit data rides `LocalState.guideTitle/guideKey/guideProgress` from the host) and
`StarfallGame` raises a "FIELD GUIDE: <step>" toast (or "FIRST FLIGHT COMPLETE - THE FRONTIER IS YOURS") when a step
flips done, resetting its baseline per session/player/host-world so client snapshots never spam toasts.
**Fleet** (`SandboxWorld.ownedShips`, `switchShipBlockReason`, `switchShip`, command `ship:<id>`): makes any owned
hull the active vessel. In orbit (pilot seat, own ship, not interior) the target relaunches 26 m ahead/beside your
current ship and the hull you leave stays parked in orbit at throttle 0; on foot the active hull changes for
STARBASE SHIPWORKS and launch. Rejections: unknown/unowned hull, already active, aboard another vessel, interior,
not piloting in orbit, hull parked in another system. `CareerScreen` now has six tabs (BACKGROUND, CONTRACTS, CREW,
MARKET, CAREER, FLEET): FLEET lists owned hulls with `[ACTIVE]`/`[HULL]`, IN ORBIT/PARKED + id, module count, and a
detail card with stats, module tally, situation copy, cannot-switch reason and a SWITCH VESSEL action (`Enter` on the
selected row or double-click). Orbit relaunch reuses the existing active-ship-change path; `A|`/`S|` rows already
persist the active id and all hulls.
**Landable moons**: `StarMapScreen` body rows are now primaries with each primary's moons nested directly under it,
then the asteroid belt (`bodyRowCount = planets + moons + 1`, `bodyAt`, `beltRowIndex`, `rowIndexFor`); row heights
compact automatically (`bodyRowHeight`) so up to 16 rows stay above the footer with the dossier visible. Moon rows
show `MOON of <parent>`, biome/atmosphere/hazard/resource and a dossier with low gravity + landable copy; host
`jumpBlockReason`/`jumpTo` accept moon body ids, and moon surfaces use the seeded profile, hazard-thinned gather ring
and moon-scoped outposts. The v0.8 "moons non-landable" deferral is closed.
**Interior loot**: `ShipLoot` (pure engine:sandbox) defines deterministic containers that exist when their room
exists: Pilot's Case (cockpit), Crew Locker (crew cabin), Cargo Crate (cargo hold) and Engineering Toolbox
(engineering), each with a reachable spot in its room. Contents are a pure function of blueprint name, ship id and
kind (two stacks plus an optional third; pooled per kind: cells/coolant/crystal shards, med vials, raw ore/hull
materials, ship components). `SandboxWorld.lootBlockReason`/`lootContainer` + `loot:<containerId>` validate interior +
player-hull ship + room/container + 2.4 m reach + not yet looted, grant items once, record `Ship.looted` and log
`loot:player:ship:id`; `L|shipId|ids` is an optional snapshot row (legacy saves load unopened). `InteriorScene` renders
unopened containers in their room accent colour and opened ones dimmed; `OrbitSession` prompts
`E / TAP - SEARCH <CONTAINER>` near an unopened container (prompt plate clickable/tappable, `E`/INTERACT works) and
`LocalState.lootableShip/looted` carry the replicated state so opened containers stay open for every peer.
185 tests (+20), 44-image gallery (+ field_guide, fleet, interior_loot, star_map_moon), glslcheck 25/25, MOBILE/APK
verification, version 1.0.0 (versionCode 11).

Deferred honestly for v1.0.x/v1.1+: the Field Guide is an objective checklist derived from world state (not a
scripted tutorial, cinematic or branching questline); fleet switching swaps the active hull but owned hulls do not
yet escort/fly in formation or carry independent AI crews; moon surfaces reuse the biome-tinted terrain path (like
frontier planets) rather than bespoke texture sets; loot containers yield items only (no credits, notes or dialogue)
and exist only on player-owned hulls (NPC ships are not lootable); the market still has four goods with unlimited
supply; contracts still use generated titles and event-driven progress; crew remain stat companions. Carried over:
relay server browser, room passwords/TLS, encrypted relay traffic, rejoin grace, snapshot deltas, seed sharing,
authored/CC0 assets, TAA, clustered lights, ASTC/ETC2, benchmark suite, moddable data files, station collision props,
NPC traffic/combat AI, passenger helm view, per-rig extractor selection + multi-hop cargo routing, bespoke frontier
terrain textures, hand-authored quest chains/encounter set-pieces.

## What v0.9.0 is
**Paths & Paychecks** — the credits-and-consequences layer on top of the Procedural Frontier. Six `Background`
origins chosen at start selection grant starting credits/items, faction standing, a skill head start and persistent
modifiers (bounty +25%, contraband detection ×0.75, +1 survey data, −10% buys/+10% sells/+6 cargo, +1 raid loot,
+20 storage/−25% wages). `CareerState` on each player tracks credits (never negative), faction reputation −100..100
with five tiers and 0.90–1.10× price favour, six use-based skills (rank 0–4 at 40/110/220/400 XP), up to three active
contracts, a crew roster, survey data and the last checkpoint outcome. Every location's `ContractBoard` derives six
offers deterministically per 10-minute epoch: BOUNTY (raider kills/NPC captures, `commandeer` capture bonus, surface
`huntbounty`), SMUGGLE (craft SPICE/STIMS, `checkpoint`/`orbitdock` scanner with risk from units, background,
Smuggling skill and Shielded Cargo ×0.45; caught = 40 cr/unit fine + confiscation + Authority loss; fence on the
Blackwake market), SURVEY (`survey` once per world, sell data via `sellsurvey:`), TRADE (market buy/sell across
settlements), RAID (`raid:<npcId>` on NPC trader haulers within 75 m, seeded loot respecting cargo capacity) and
COLONY (place/upgrade/hire). `upgradebase` raises an owned outpost to tier 3 (+40 storage and +10% output per tier,
crew berth at tier 2) and feeds Engineer crew + Engineering skill multipliers into extractor production. Crew are
recruited from rotating candidates, assigned to GUNNER/ENGINEER/QUARTERMASTER/SURVEYOR stations, paid every 60 s of
host `stepCareer` time and quit if payroll fails. The `CareerScreen` overlay (BACKGROUND/CONTRACTS/CREW/MARKET/CAREER)
is shared by keyboard, mouse and touch; `SandboxHud`/`OrbitHud` add career lines and CAREER buttons; checkpoint
results show as a banner. Multiplayer stays host-authoritative: all mutations are validated commands and optional
`time=/E|/F|/Y|/Q|/H|` rows replicate host state (v0.8 saves load as Trader with 0 credits/empty crew). 165 tests,
40-image gallery, glslcheck 25/25, APK 0.9.0 (versionCode 10).

Deferred honestly for v1.0.0+: contracts use generated titles/objectives and a compact event model (no hand-authored
dialogue chains or branching quest scripts); surface bounties/checkpoints are host-validated sim actions rather than
bespoke encounters; crew are stat companions (ship avatars remain players, no companion AI/boarding); contraband lives
in the player's cargo inventory (no per-container stash); market has four goods with unlimited supply and no
player-to-player credit transfer; no dedicated contract/quest log history beyond counts/outcomes; seeded markets do
not drift with events. Carried over from v0.7/v0.8: container/loot UI in rooms, station collision props, fleet-switch
UI for the hull left after commandeering, NPC traffic/combat AI, encrypted relay traffic, moons non-landable,
bespoke frontier terrain textures, per-rig extractor selection/multi-hop cargo routing. Community/polish horizon:
relay server browser, room passwords/TLS, rejoin grace, snapshot deltas, seed sharing, authored/CC0 assets, TAA,
clustered lights, ASTC/ETC2, benchmark suite, moddable data files.

## What v0.8.0 is
**Procedural Frontier** — the seeded, host-authoritative multi-planet universe. `engine:sandbox` gains pure
`Universe`/`StarSystem`/`Planet` catalogs (3–5 star systems, 2–5 primary planets + moons + 1+ asteroid belt each,
biome/atmosphere/hazard/gravity/temperature/palette/raw-resource weights, scan & survey copy, light-year route graph,
deterministic per-planet 21-node gather rings; Helios/Vesper stays the authored starter). `SandboxWorld` persists
universe/location/grav charge/jump & mining cooldowns/cargo/per-planet bases, extractor buffers, storage and asteroid
state with optional `U|/K|/B|/D|` and extended `P|/T|/S|/G|` rows that leave v0.3–v0.7 snapshots loadable, and
validates `jump:<system>,<planet>`, `mine:<asteroid>` and `collect` host-side. The new `Grav Drive` module/kit
(`ship_grav.glb`) gives 12 ly range (+4 ly for a second drive) scaled by GRAV power pips (0 pips offline, 2 = 1.0x,
4 = 1.15x) and charged at the v0.7 GRAV rate; jumps consume full charge and take 5 s intra-system or 8 s + 0.5 s/ly
inter-system. `StarMapScreen` (`M`/HUD button) lists systems, planets and belt with dossiers, effective range, charge,
cooldown, ETA and block reason; Enter/J or PLOT & JUMP submits the host-validated jump. Orbit scenes, planet radius/
center/tints, station presence, raider wing, sky tint and chase/cockpit HUD destination/cargo/jump lines follow the
destination while Vesper Orbit visuals stay the v0.7 baseline. `TerrainProfile` + frontier `TerrainField`/`WorldLayout`/
`SurfaceScene`/`SurfaceSession.loadPlanet` build seeded surfaces (relief/mountains/optional lake basin, palettes,
deterministic outcrops/crystals/flora/beacon/fauna, hazard-thinned gather yields, planet-scoped placed structures,
planet-specific HUD) and `StarfallGame` syncs the surface to host-authoritative player location on landing/loading.
Shared deterministic 34-asteroid belts support `X`/MINE mining-laser shots (Miner module + WPN power + 1.4 s/miner
cooldown + 260 m range + 10+20-per-Cargo-Bay hold; 5-hit depletion, 45 s respawn; ore to ship hold + crafting
inventory; unloaded on landing). Outposts v2 adds Ore Extractor and Cargo Link structures: solar arrays supply 3
power vs 2 per extractor, powered extractors produce the planet's primary raw resource at 1 per 12 s into a 30-item
buffer or directly into storage when linked (60 + 40 per Storage Locker capacity), host ticks production while away
and `catchUpOutposts` applies up to 8 h from save-file age on CONTINUE/host-lobby load; `V`/BASE collects storage.
147 tests, 33-image gallery, glslcheck 25/25, MOBILE/APK verification, version 0.8.0 (versionCode 9). Deferred:
moons are displayed but not selectable jump targets; belts are mining sites not landable; frontier terrain reuses
Vesper's four PBR splat textures tinted by biome palette; extractors always produce the primary raw resource (no
per-rig selection or multi-hop cargo routing); outpost catch-up is save-load driven (no snapshot wall-clock).
Next: v0.9.0 Paths & Paychecks.

## What v0.7.0 is
**Living Ship** — the ship becomes a place to live in and share. `ShipInteriorLayout`/`InteriorWalker` derive a
walkable deck from the installed blueprint (pilot deck, engineering bay, crew cabin, cargo hold when fitted) with
doorways, windows, consoles and flavour; `InteriorScene` renders hull-panel rooms with real window cut-outs onto the
moving orbit scene, stations, crew avatars and accent lights; `OrbitSession` lets `F` leave the pilot seat from
chase or cockpit while the ship coasts, and the deck is walked in first person on desktop and Android (stick walk
pad + drag look). `SandboxWorld` adds deterministic NPC traders/raiders, player aboard/interior/seat/active-ship
state, multi-crew roles and host-validated commands (`interior:`, `pilot`, `board:`, `comeaboard:`, `leaveaboard`,
`sitgunner`, `gunner:`, `gunnerfire:`, `trade:`, `commandeer:`, `power:`) with optional snapshot rows `A|/W|/N|`
(legacy saves load unchanged). `OrbitSession` and `OrbitHud` add the dock panel (board/come aboard, trade offers,
invite crew, commandeer captured raider, leave), reward commandeering with a twin-cannon Corsair Skiff and an
automatic helm relaunch, replicate passenger/gunner interior poses and crew manifests, and validate gunner volleys.
`ShipPower` splits reactor pips across ENG/WPN/SHD/GRAV with a balanced identity default 2/2/2/2, reserve pips from
extra reactors and grav-drive charge readiness; keyboard (`1-4`/`Tab`/brackets/arrows) and touch `-`/`+` controls
drive dashboards in both chase and cockpit views. 130 tests (+18), 28-image gallery (interior, dock, power shots),
glslcheck 25/25, MOBILE/APK verification, version 0.7.0 (versionCode 8). Deferred honestly: actual star-system jump
travel/star map (GRAV only charges readiness; v0.8.0), credits/economy (barter only; v0.9.0), room container/loot UI,
station collision props, fleet-switch UI for the hull left coasting after commandeering, NPC traffic/combat AI,
passenger helm HUD aboard another player's ship, encrypted relay traffic.

## What v0.4.0 is
**Shared Orbit & Shipyard Polish** — the multiplayer sandbox becomes a shared space sim: `SandboxWorld` stores ship
orbit poses and a shared wing of 4 co-op `OrbitRaider`s with a host `stepOrbit` (patrol clock, 14 s respawn, hit
validation/clamping, shared kills) and new `orbit:`/`orbitdock`/`orbithit:`/`shipstarter` commands; `OrbitSimulation`
gains an external-target mode that emits `SHARED_HIT` for aim-cone hits (no local raider AI); `SharedOrbitLink` /
`SandboxSession` bridge replicates remote ships, pose uploads (12.5 Hz), hits and dock flags end-to-end (relay test);
`OrbitScene`/`OrbitSession`/`OrbitHud` draw remote ships, shared target brackets/HP, name tags and a pure-logic
`OrbitTouchInput` overlay (floating left stick + FIRE/BOOST/DOCK/THR ±/ROLL L/R) wired through `GameInputProcessor`.
Built ships hover live above the outpost pad; the shipyard gains a right-side **HANGAR VIEW** bay with a framed
presentation camera; the main menu adds **CONTINUE SANDBOX** and host lobby **`L`** loads `saves/sandbox_slot1.txt`
(`prepareForHost`, legacy v0.3 snapshot compatible), regolith tile-seam fix (seamless ground; `TextureGenSeamTest`).
103 tests, glslcheck 25/25, gallery 23 images + QC, MOBILE QC, APK v0.4.0 (versionCode 5).

## What v0.4.0 is
**Shared Orbit & Shipyard Polish** — the multiplayer sandbox becomes a shared space sim: `SandboxWorld` stores ship
orbit poses and a shared wing of 4 co-op `OrbitRaider`s with a host `stepOrbit` (patrol clock, 14 s respawn, hit
validation/clamping, shared kills) and new `orbit:`/`orbitdock`/`orbithit:`/`shipstarter` commands; `OrbitSimulation`
gains an external-target mode that emits `SHARED_HIT` for aim-cone hits (no local raider AI); `SharedOrbitLink` /
`SandboxSession` bridge replicates remote ships, pose uploads (12.5 Hz), hits and dock flags end-to-end (relay test);
`OrbitScene`/`OrbitSession`/`OrbitHud` draw remote ships, shared target brackets/HP, name tags and a pure-logic
`OrbitTouchInput` overlay (floating left stick + FIRE/BOOST/DOCK/THR ±/ROLL L/R) wired through `GameInputProcessor`.
Built ships hover live above the outpost pad; the shipyard gains a right-side **HANGAR VIEW** bay with a framed
presentation camera; the main menu adds **CONTINUE SANDBOX** and host lobby **`L`** loads `saves/sandbox_slot1.txt`
(`prepareForHost`, legacy v0.3 snapshot compatible), regolith tile-seam fix (seamless ground; `TextureGenSeamTest`). 103 tests, glslcheck 25/25, gallery 23 images + QC, MOBILE QC,
APK v0.4.0 (versionCode 5).

## What v0.3.0 is
**Sandbox Protocol** — the multiplayer sandbox pivot: `engine:net` + `tools:relay` (passphrase lobby `SF-XXXX-XXXX`,
relay join without port forwarding, LAN discovery, direct connect), host-authoritative `SandboxWorld` replication
(players, props, ships, commands, chat), `engine:sandbox` ship blueprint/shipyard from mined resources, blueprint-driven
`OrbitSimulation` flight/combat, `OrbitScene`/`OrbitSession`/`OrbitHud` rendering Vesper Orbit with planet Vesper and
9 new module GLBs, `SandboxScreens` (menu/host/join/direct), `ShipyardScreen`, `SandboxHud`, toolgun with prop physics
and chat. 94 tests including real-socket loopback host/client and end-to-end relay `SandboxSession` tests.

## What v0.2.2 is
Real-device tuning on a rooted moto g play 2026 (MediaTek MT6835, Mali-G57 MC2, Android 16, 1604×720) on top of
v0.2.1: Android pointer-capture mouse look + captured buttons (`OnCapturedPointerListener`, `MouseButtons`), Y-axis
fix, WASD release fix, full edge-to-edge cutout rendering, `AuroraPerf` telemetry + `quality_override.txt`. CPU fixes
(distance-gated enemy LOS, material-merged model primitives, enemy/prop/terrain distance budgets, frustum + shadow
cascade culling, nearest-first single-sample terrain chunk builds, `uShadowCascadeCount`) lifted MOBILE gameplay from
~5 fps to 44–54 fps on the phone with ULTRA adaptive at ~24–30 fps and the high-end PBR look intact. 69 tests, 25/25
GLES shader checks, HIGH/MOBILE QC, APK v0.2.2.

## What v0.2.1 is
A mobile performance & adaptive-resolution pass on top of the playable v0.2.0 on-foot loop: `MOBILE` preset auto-selected
on Android, `PerformanceGovernor` dynamic render scaling, live pause-menu graphics switching, cheaper sky/IBL shader
paths on low tiers and quality-scaled grass/ambient particles/FX.

## What v0.2.0 is
The first **playable on-foot loop** on top of the v0.1.0 foundation: KBM-first FPS controller, VK-7 Pulse Rifle,
Sentinel Frame + Wisp drone AI, scanner overlay, mining cutter, interactions, RPG stats/inventory/loot, five-quest
chain, save/load, HUD, title/pause/inventory/death/victory screens, 27 procedural SFX, FX particles/tracers, Android
audio + pointer capture/relative mouse forwarding + touch overlay.

## What v0.1.0 is
A working Android-first LibGDX engine + procedural open-world vertical slice built by one autonomous agent in one
session: modern deferred HDR renderer (verified on real GLES 3.0 + desktop GL), deterministic 896 m world with five
distinct regions and hero landmarks, 22 generated GLB models + 15 PBR material sets, physics, tests, screenshot/QC
harness and a packaged APK. It is a **foundation**, not a finished game.

## Honest gap analysis vs Starfield / Creation Engine 2
| Dimension | Starfield-class target | Aurora v0.1.0 | Gap closure plan |
| --- | --- | --- | --- |
| Renderer architecture | Hybrid deferred/forward+, temporal AA, SSR, volumetrics, hardware RT options, aggressive GPU culling | Deferred HDR PBR, CSM, SSAO, IBL, bloom, auto-exposure, ACES, FXAA, sun shafts, fog | Add clustered light culling (or Forward+), TAA, SSR, volumetric fog/clouds, GPU culling, Vulkan backend later |
| Content & art | Hand-crafted AAA assets, scanned materials, motion-captured animation, bespoke lighting per location | 100% procedural textures/models, 22 GLB props, 1 skinned enemy rig (6 clips) | Blender-authored / CC0 scanned PBR sets, skinned humanoid + weapon animation sets, set-dressing passes, art direction bibles |
| World scale | 1,000+ procgen planets with hand-built POIs, fully streaming, ground-to-orbit | One 896 m region with 5 named areas, 64 m streamed chunks, meshes rebuilt on demand | Chunk disk cache/async build, planet-scale procgen + POI system, LOD impostors, region streaming, land-to-orbit transition |
| Gameplay | Full FPS/RPG/space sim, modular ships, outposts, crafting, companions, questlines | Playable on-foot loop: controller, VK-7 rifle, 2 enemy archetypes, scanner, mining, 5 quests, inventory/loot, save/load, HUD/menus, procedural audio | Next: orbit flight, more weapons/enemies/regions, ship modules, crafting, companions, deeper questlines |
| Multiplayer | Co-op/instancing at platform scale | Netty + relay + lobby design documented, not implemented | Milestone 2: `engine:net` + `tools:relay` + lobby UI, loopback tests |
| Android | Multi-year device tuning, ETC2/ASTC textures, thermal management | APK builds with GLES 3.0, arm64-v8a + armeabi-v7a natives, KBM-ready manifest; MOBILE preset default, dynamic render scaling, live preset switching, low-cost sky/IBL; profiled on moto g play 2026 / Mali-G57 (MOBILE 44–54 fps, v0.2.2) with working captured mouse look/buttons | ASTC/ETC2 texture pipeline, thermal throttling heuristics, further touch UI polish |
| Audio | Licensed music, FMOD/Wwise-quality mix | none yet | Procedural SFX synthesis first, then licensed/CC0 sound + music |
| Tooling | Full editor, hot reload, profiling suite | Headless harness, QC, GLES validator, assetgen CLI, deterministic world | RenderDoc/debug overlays, in-game console, asset hot-reload watcher |

## Milestones
- **v0.1.0** — engine core, assets, renderer, world "Vesper Frontier", physics, harness, gallery, Android APK, docs.
- **v0.2.0 — First playable surface loop**: player controller + capsule collision, VK-7 rifle, scanner,
  mining cutter, Sentinel/Wisp AI, HUD, title/pause/inventory/death/victory, quests, save/load, audio, FX; Android
  audio + mouse capture/relative motion + touch overlay.
- **v0.2.1 — Mobile performance & adaptive resolution**: MOBILE preset + retuned LOW cost levers,
  PerformanceGovernor dynamic resolution, pause-menu graphics cycling, low-cost sky/prefilter paths, quality-scaled
  grass/ambient/FX, Android 60 fps cap.
- **v0.2.2 — Real-device verification, input fixes & CPU optimization**: ADB/root profiling on Mali-G57,
  pointer-capture mouse look + buttons, Y-axis and WASD-release fixes, Android 16 cutout edge-to-edge, AuroraPerf
  telemetry, enemy LOS gating, material-merged primitives, shadow/frustum culling, fast nearest-first terrain builds.
- **v0.3.0 — Sandbox Protocol**: multiplayer foundation (`engine:net` + `tools:relay` + `SandboxSession`),
  shipyard from resources (`engine:sandbox`), blueprint-driven Vesper Orbit flight/combat, toolgun props/physics,
  menus/lobby/shipyard/sandbox HUD, real-socket loopback + relay e2e tests, 23-image gallery.
- **v0.4.0 — Shared Orbit & Shipyard Polish**: shared Vesper Orbit (remote ships, host-authoritative
  co-op raiders, pose uploads, shared hits/kills, dock flags), live parked ship preview above the pad + shipyard
  HANGAR VIEW bay camera, CONTINUE SANDBOX + host lobby `L` snapshot loading (legacy-compatible), Android orbit touch
  controls + HUD overlay, snapshot/API tests, docs, gallery & APK refresh.
- **v0.5.0 — From Scratch**: survival gathering → 24-recipe crafting chain → starbases → simple
  STARBASE SHIPWORKS ship assembly from crafted kits, launch gating, multiplayer replication, touch UI fixes, 24-image
  gallery, 110 tests, APK 0.5.0 (versionCode 6).
- **v0.6.0 — Cockpit View**: Starfield-style first-person cockpit with procedural canopy frame, live
  gauges/radar/brackets, seated camera with shake/FOV kick, keyboard + touch toggle, 25-image gallery, 112 tests,
  APK 0.6.0 (versionCode 7).
- **v0.7.0 — Living Ship**: walk-around interiors with windows onto orbiting space, docking/boarding/
  commandeering + NPC traders/raiders/barter, multi-crew passenger/gunner seats with host-validated gunner fire,
  ENG/WPN/SHD/GRAV reactor power with grav readiness, 28-image gallery, 130 tests, APK 0.7.0 (versionCode 8).
- **v0.8.0 — Procedural Frontier**: seeded star systems/planets/moons/belts, Star Map (`M`),
  Grav Drive module + host-validated grav jumps, destination-aware orbit scenes/dashboards, procedural frontier
  surfaces + per-planet outposts/launch, asteroid belt mining laser/cargo, extractor/cargo-link outposts with solar
  gating + capped offline catch-up, 33-image gallery, 147 tests, APK 0.8.0 (versionCode 9).
- **v0.9.0 — Paths & Paychecks**: credits, backgrounds/traits, rotating contract boards & factions
  (bounty hunter, smuggler, explorer, trader, pirate, colonist), market/fence, contraband scans + Shielded Cargo,
  crew stations/bonuses/wages, colonist outpost tiers, use-based skills, Career overlay/HUD integration, host-
  authoritative replication, 165 tests, 40-image gallery, APK 0.9.0 (versionCode 10).
- **v1.0.0 — A Living Universe**: Field Guide onboarding (4 chapters, 13 derived steps, F1/touch
  overlay, HUD next-objective cards, completion toast), fleet roster + host-validated `ship:<id>` switching +
  Career FLEET tab, landable moons in the Star Map/jump/surface/outpost pipeline, deterministic searchable interior
  loot containers with host-validated `loot:<id>`, E/tap prompt, opened/unopened rendering, optional `L|` row and
  `LocalState` replication, 185 tests, 44-image gallery, glslcheck 25/25, APK 1.0.0 (versionCode 11).
- **v1.1.0 — Living Frontier**: ambient five-contact seeded lane traffic and COMMS ARRAY hailing (trades, patrol
  scans, ore/contraband sales, corsair tolls/defy ambush, replicated cooldowns/messages, optional `J|`/`X|` rows),
  solid relay-station collision props with visible exterior cargo pods/arrays/comms mast, per-rig extractor
  resource selection with weighted yields and mixed Cargo Link buffers, OUTPOST CONTROL overlay + Android OUTPOST
  button, 210 tests, 47-image gallery, glslcheck 25/25, APK 1.1.0 (versionCode 13).

## Known limitations of v0.1.0
- Screenshots on this machine come from Mesa **llvmpipe software rendering** (no GPU); frame time ~1.6 s at 1280×720 is
  not representative of Android hardware.
- `Vistas` framing is tuned by eye on software renders; a few compositions (e.g., wreck foreground) are darker than desired.
- Enemy/prop animation is evaluated on the CPU per enemy (fine for tens of enemies; GPU bone palette/instancing is the next optimisation). Combat FX do not cast shadows; the player has no visible body in third-person/co-op yet.
- Android mouse capture uses `requestPointerCapture` + `AXIS_RELATIVE_X/Y` (API 26+); mouse-button mapping depends on LibGDX's Android mouse events and has not been verified on physical hardware in this environment (no authorized ADB device).
- The renderer is split across a few large files (`Renderer.java` orchestrates all passes); extracting `ShadowSystem`,
  `EnvironmentBaker` and `PostStack` is planned refactoring.
- Real-device profiling now runs over ADB (rooted phone, `adb connect 127.0.0.1:5555`); the desktop build host still
  has no GPU, so gallery screenshots come from llvmpipe. Remaining mobile headroom: ~120 draws/frame at ~19 ms —
  static world geometry could be merged further and terrain builds moved off the GL thread if a future device needs it.
