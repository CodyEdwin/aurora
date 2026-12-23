# Survival Crafting, Starbases, STARBASE SHIPWORKS, Living Ship, Procedural Frontier, Paths, A Living Universe & Living Frontier (v1.1.0)

> **v1.1.0 additions (Living Frontier)**
> - **Ambient lane traffic & COMMS ARRAY:** `Traffic` (engine:sandbox) deterministically seeds five contacts per
>   world's orbit from the world seed, system and planet — TRADER (Free Traders hauler, sells 2 legal goods),
>   PATROL (Helios Authority cutter, voluntary contraband scan), MINER (raw ore ×3), SMUGGLER (Blackwake, 1
>   contraband) and RAIDER (corsair, credit toll or DEFY). Names, call signs, goods, prices, lane radii/altitudes and
>   angular speeds all derive from the seed; `Traffic.orbitPose` moves them with the shared orbit clock.
>   `ShipBlueprint.patrolCutter()`/`minerBarge()` give the patrol and miner distinct hulls. In orbit press `H` or tap
>   **COMMS [H]** (top-right stack below GUIDE) to open `CommsScreen`: contacts list with distance/cooldown, dossier,
>   offer, host status, primary action and DEFY for raiders (`W/S`, `Enter`/`E`, `2`/`D`, `H`/`Esc`; mouse/touch rows
>   and buttons). Host `hailBlockReason`/`hailTraffic` + `hail:<contactId>,<action>` validate pilot seat on your own
>   orbiting ship, 1400 m comms range, contact kind and cooldown (22 s, or 60 s for toll/defy). Effects: TRADE buys 2
>   legal goods at market price (credits, cargo hold, Free Traders +1); SCAN runs the shared deterministic
>   contraband inspection (CLEAN +2 Authority, CAUGHT fine/confiscate + Authority −8, PASSED Smuggling XP + Blackwake
>   +1); BUY_ORE adds 3 raw crafting items for credits; BUY_CONTRABAND adds 1 contraband for credits with a cargo slot
>   and Smuggling XP; PAY_TOLL spends credits for 60 s stand-down; DEFY revives the whole corsair wing, sets a 60 s
>   ambush timer (+25 cr per raider kill, Authority +3). `trafficMessage` carries the result line; optional `J|`
>   (ambush + base64 message) and `X|` (cooldown) snapshot rows persist/replicate it with legacy-compatible loads;
>   traffic contacts render from their blueprints with HUD call-sign/role/distance markers and cockpit radar blips.
> - **Station collision props:** `OrbitSimulation.stationProps()` defines deterministic spheres in the relay
>   station's rotating frame — core spine (r=40), eight habitat-ring segments, four solar-wing volumes — plus five
>   visible exterior props drawn by `OrbitScene` from existing models (2× `cargo_container`, 2× `solar_array`,
>   `comms_tower`). `stationYawDeg(time)` is shared by render and collision; `stationPropWorld` gives world centres.
>   Impact pushes the ship clear with two relaxation passes, deals 14 damage on a 1.2 s cooldown and emits
>   `OrbitEvent.Type.HIT_STATION` (sparks, low-pitched impact, `STATION COLLISION - HULL DAMAGE` HUD status). Volumes
>   are spaced to avoid trapping ships and disappear with the station when `stationPresent` is false.
> - **Per-rig extractor selection & OUTPOST CONTROL:** `Structure.rigResource` stores an extractor's chosen raw
>   resource (null = planet primary); `extractorRigs(sys, body)` returns rigs in id order and the first
>   `outpostPoweredExtractors` are powered. `rigResource(st)`/`rigRateMultiplier(st)` yield 1.0× for the primary
>   resource and fall toward 0.4× for scarcer profile resources by relative planet wealth. `rigCycleBlockReason` +
>   `cycleRigResource`/`setRigResource` back `rig:<structureId>` (cycle) and `rig:<structureId>,<itemId>` (surface,
>   same world, extractor only). `PlanetBase.buffers`/`rigCarry` hold per-resource buffers (total cap 30) and fractional
>   carry while the legacy `buffer`/`bufferItem`/`carry` remain synced mirrors; `stepOutposts` produces each powered
>   rig's resource, Cargo Links route every buffered resource into storage and overflow goes to the per-resource
>   buffers. `T|` rows append an optional 11th rig-resource column; `B|` rows append optional 11th buffer and 12th
>   carry maps (legacy 7–10 column rows still load). Press `O` or the Android **OUTPOST [O]** button (six-button
>   on-foot column: CRAFT 132, SHIPWORKS 172, COLLECT 212, CAREER 252, GUIDE 292, OUTPOST 332, all 36 high at 40 px
>   pitch; touch vitals start at `h-342*s`) to open `OutpostScreen`: rigs with POWERED/UNPOWERED + yield %, current
>   resource, planet header, outpost summary, selected-rig card, extractor buffer and outpost storage lists, status
>   line and `CYCLE RIG RESOURCE [ENTER]` button; `W/S`/click selects, `Enter`/click cycles, `O`/`Esc`/CLOSE closes.
>
> **v1.0.0 additions (A Living Universe)**
> - **Field Guide / First Flight:** press `F1` (or tap the GUIDE button — on-foot Android column below CAREER, orbit
>   button stack below CAREER) to open the Field Guide overlay. Four chapters / 13 ordered steps walk from background
>   selection, gathering and a placed Field Fabricator through ship assembly, launch, asteroid mining, grav jumps and
>   surveys to trading, contracts, commandeering a raider and crew/outpost growth. Completion is derived from live
>   `SandboxWorld` state plus six lifetime counters (`gathered/launched/mined/jumped/traded/commandeered`, optional `V|`
>   snapshot row; legacy saves derive defaults). The overlay shows chapter checkboxes/counts, a progress bar, the
>   selected objective's hint and KEY chip, and a 12-row controls cheat-sheet (`W/S`/click selects, `Home`/`End` jump,
>   `Enter` returns to the current objective, `F1`/`Esc`/CLOSE closes). HUDs show a compact top-centre next-objective
>   card (title, `done/total`, key hint) on the surface and in chase/cockpit orbit; finishing a step raises a transient
>   `FIELD GUIDE: <STEP>` banner (final step: `FIRST FLIGHT COMPLETE - THE FRONTIER IS YOURS`).
> - **Fleet switching:** the Career overlay (`K`) has a sixth **FLEET** tab listing every owned hull with `[ACTIVE]` /
>   `[HULL]`, IN ORBIT / PARKED + ship id and module count, plus a detail card (hull/shield/speed/DPS/cargo/jump,
>   module tally, situation copy, `CANNOT SWITCH:` reason) and a host-validated `SWITCH VESSEL [ENTER]` action
>   (`ship:<id>`). In orbit the selected hull relaunches 26 m beside your current ship and the old hull stays parked in
>   orbit at throttle 0; on foot the active hull changes for STARBASE SHIPWORKS, the pad and launch. Rejected while
>   aboard another vessel, mid-interior, not piloting in orbit, switching to the already-active hull, or when the hull
>   is parked in another system. Persisted by the existing `A|`/`S|` rows (no new snapshot fields).
> - **Landable moons:** the Star Map body list nests each primary's moons directly beneath it, before the asteroid
>   belt; moons are selectable destinations with their own dossiers (`MOON of <parent>`, low gravity, landable) and
>   host-validated jumps. Moon surfaces use their seeded profile, hazard-thinned gather ring and moon-scoped outposts;
>   body rows compact automatically when a system has many planets and moons.
> - **Interior loot containers:** walk inside a player-owned hull to find deterministic searchable containers —
>   Pilot's Case (cockpit), Crew Locker (crew cabin), Cargo Crate (cargo hold, needs a Cargo Bay) and Engineering
>   Toolbox (engineering). Unopened containers glow in the room accent colour, opened ones are dimmed. Within 2.4 m the
>   interior prompt reads `E / TAP - SEARCH <CONTAINER>` (press `E`/INTERACT or tap the prompt plate); the host
>   validates aboard player hull + interior + reach + single use (`loot:<containerId>`), grants the deterministic
>   contents (seeded by blueprint name + ship id + container kind: cells/coolant/crystal shards, med vials, raw ore or
>   hull materials, ship components), marks the container emptied and logs it. Opened ids persist in the optional
>   `L|shipId|id,id` snapshot row and replicate through `LocalState.lootableShip/looted`; NPC ships are not lootable.
>
> **v0.9.0 additions (Paths & Paychecks)**
> - **Start selection & backgrounds:** fresh characters choose one of six origins in the Career overlay's BACKGROUND
>   tab: Bounty Hunter, Smuggler, Explorer, Trader, Pirate or Colonist. Each grants starting credits/items, faction
>   standing, a skill head start and persistent modifiers (see README). Legacy saves default to Trader with 0 credits.
> - **Career overlay (`K` contracts, `N` crew, `T` market, `J` factions & skills, `U` background; Android CAREER
>   button; orbit CAREER [K] button):** five tabs — BACKGROUND, CONTRACTS, CREW, MARKET, CAREER — navigated with
>   `W/S`/`A/D`/`Tab`, mouse or touch. All actions submit host-validated commands; credits, contracts, crew, skills
>   and standings replicate in snapshots.
> - **Market:** `buy:<item>,<count>` / `sell:<item>,<count>` for legal Reactor Coolant and Med Vials,
>   `fence:<item>,<count>` for any trade good on the Blackwake black market, `sellsurvey:<count>` for survey data.
>   Prices are deterministic per location (`locationFactor` 0.70–1.40×) × faction standing × background × Trade /
>   Smuggling skill × Quartermaster crew; cargo capacity (10 + ship bays + background + Quartermaster) is enforced.
> - **Contract boards:** every location posts six generated offers per epoch (10 minutes of host world time):
>   BOUNTY, SMUGGLE, SURVEY, TRADE, RAID, COLONY. `contract:accept,<id>` (max 3 active), `contract:abandon,<id>`
>   (−4 faction rep), `contract:claim,<id>` (credits × Bounty Hunter bonus for BOUNTY, reputation, item reward).
>   Hostile factions (< −25 rep) lock their offers.
> - **Smuggling:** craft Glow Spice / Uncut Stims at the Field Fabricator (GOODS tab). `checkpoint` (or landing via
>   `orbitdock`) runs the outpost scanner: risk = min(0.85, 0.55 + 0.05×units) × background × Smuggling skill
>   (×0.45 with a Shielded Cargo Hold installed). Caught = 40 cr/unit fine (wallet floor 0), all contraband removed,
>   −8 Authority rep; passed = Smuggling XP + Syndicate rep. `SHIELD_CARGO` is a 10th SHIPWORKS card (`shield_cargo_kit`).
> - **Bounty / survey / raid / colony actions:** `huntbounty` (surface, 15 s cooldown, 25 cr + Combat XP);
>   orbit raider kills and NPC raider captures progress BOUNTY, `commandeer` adds a capture-bonus tick; `survey`
>   scans the current world once per character (+1 + Explorer/crew bonuses survey data); `raid:<npcId>` steals
>   2–5 trade goods from an NPC trader in docking range (60 s cooldown, cargo-limited); `upgradebase` raises an owned
>   outpost through tiers 1–3 (180 × next tier credits; +40 storage/tier, +10% output/tier, extra crew berth at tier 2).
> - **Crew & skills:** `hire:<offerIndex>`, `fire:<crewId>`, `assign:<crewId>,<station>` (UNASSIGNED/GUNNER/ENGINEER/
>   QUARTERMASTER/SURVEYOR); wages charge every 60 s of host `stepCareer` time and unpaid hands quit. Six use-based
>   skills rank 0–4 at 40/110/220/400 XP with passive bonuses; two questline outcomes per faction pay at 30 and 70 rep.
> - **Snapshots:** `time=<worldTime>,<raidCount>`, per-player `E|` (credits/background/survey/scan), `F|` (reputation),
>   `Y|` (skill XP), `Q|` (active contracts) and `H|` (crew), plus trailing `B|` tier/owner columns; older saves load
>   unchanged.
>
> **v0.8.0 additions (Procedural Frontier)**
> - **Universe & Star Map (`M`):** `Universe.fromSeed(world.seed)` builds 3–5 star systems, each with 2–5 planets,
>   moons, an asteroid belt, biome/atmosphere/hazard/palette/resource profiles and scan/survey dossiers. The Star Map
>   lists every system, the selected system's planets + belt, dossiers, effective jump range, GRAV charge, cooldown,
>   ETA and block reason; `W/S` selects system, `A/D` destination, `Enter`/`J` or PLOT & JUMP submits the jump
>   (`Esc`/`M` closes). Keys, mouse clicks and Android taps share `StarMapScreen` geometry; the HUD STAR MAP button
>   sits below INTERIOR.
> - **Grav Drive & jumps:** craft `Grav Drive Kit` in SHIP KITs (Fabricator) and install `GRAV` at STARBASE SHIPWORKS
>   (needs a second reactor to cover its 12 power draw). One drive gives 12 ly, a second +4 ly; GRAV pips scale charge
>   rate and range (0 pips offline, 2 = 1.0x, 4 = 1.15x). Host validates `jump:<systemId>,<planetId>`: pilot at helm,
>   drive + GRAV power, destination in range (inter-system), jump cooldown 0 and 100% grav charge. Jumps consume the
>   charge, take 5 s intra-system or 8 s + 0.5 s/ly inter-system, reset the ship to the destination orbit and update
>   every player aboard. Orbit scenes/planets/raider wings and cockpit/chase dashboards follow the destination.
> - **Frontier surfaces:** landing uses the current planet; `SurfaceSession.loadPlanet` builds a `TerrainProfile`
>   world (seeded relief/mountains, optional lake basin, biome sky/water/particle palette, shared 6 m outpost
>   plateau), a seeded `WorldLayout` (pad, ship, crystals, rocks, flora, survey beacon, Sentinel/Wisp spawns) and the
>   planet's 21-node gather ring. Gathering on hostile worlds yields `round(3*(1-hazardSeverity))` (min 1). Structures
>   and gather cooldowns are planet-scoped; launching returns to that planet's orbit.
> - **Asteroid belt mining (`X` / MINE button):** the shared 34-rock belt mirrors the orbit render; `mine:<id>` is
>   host-validated (Miner module, WPN pips > 0, 1.4 s/miner cooldown, 260 m range, live asteroid, cargo capacity
>   10 + 20 per Cargo Bay). Ore goes to the ship hold and crafting inventory (1–2 per shot); 5 hits deplete a rock,
>   respawning after 45 s; landing unloads the hold. HUD marks nearby asteroids, the current target and cargo.
> - **Outposts v2:** craft/place `Ore Extractor` and `Cargo Link` structures (plus Solar Array/Storage Locker).
>   Each Solar Array supplies 3 power; each powered extractor (2 power) produces the planet's primary raw resource
>   at 1 per 12 s into a 30-item buffer, routed into planet storage (60 + 40 per Storage Locker) whenever a Cargo Link
>   is present. `stepOutposts` runs on the host tick (so production continues while you are away); `CONTINUE SANDBOX`
>   and host lobby `L` apply `catchUpOutposts` from the save file's age capped at 8 hours. Press `V` (Android
>   COLLECT button) on the surface to move stored resources into your crafting inventory. HUD shows extractor power,
>   buffer, storage and links for the current planet.
> - **Snapshots:** optional `U|` universe marker, `P|` location columns, `T|` planet columns, `S|` location/grav/jump/
>   mining columns, `K|` cargo, `B|` planet bases and `D|` asteroid state; v0.3–v0.7 saves load with Vesper defaults.

 You land on Vesper with nothing: scavenge raw resources from hand-gather nodes around Helios
Outpost, refine them one recipe after another, build a Field Fabricator and a starbase, then craft ship kits and
assemble a flight-ready ship in the simple, flavourful STARBASE SHIPWORKS screen. The shared world stays
host-authoritative across multiplayer — inventories, crafted history, placed structures, gather cooldowns, ships and
shared orbit all replicate through snapshots.

## Main menu

| Item | What it does |
| --- | --- |
| **Continue Sandbox** | Resumes `saves/sandbox_slot1.txt` as a local host (player 0 ensured, ships landed at the pad, inventory/crafted/structures/cooldowns restored). Dimmed with `no save` when missing. |
| **Single-Player Sandbox** | Instant **survival** world (same shared-orbit path with host-only state, no sockets). Starts with no ship and no materials. |
| **Host Game (Multiplayer)** | Generates `SF-XXXX-XXXX`, starts direct TCP + relay registration. Host lobby: `C` creative/survival (default survival), `R` new code, `L` load save snapshot, `Enter` start. |
| **Join Lobby** | Type a code or pick a LAN-discovered lobby; matches LAN codes for direct join, otherwise connects through the relay. |
| **Direct Connect** | `ip:port` + passphrase (`Tab` switches fields). |
| **Quit** | Exits the game. |

`SandboxScreens.mainItemAt` / `mainItemEnabled` drive hit-testing and enable rules; six rows fit above the footer at
720p and phone scale.

## The survival loop

### 1. Gather raw resources (`E` at glowing nodes)

Twenty-one deterministic `GatherNode`s ring Helios Outpost on the flat plateau (y = 6 m): five Cobalt Outcrops, four
Crystal Clusters, four Regolith Mounds, four Crash Salvage piles, three Fiber Shrubs and two Ice Vents. A starter
cluster sits right behind spawn (12–20 m from the spawn point) so the first recipe is seconds away; the outer ring
reaches ~36–45 m. `SurfaceSession.populateSandbox` draws each node with a distinct model/tint and a soft glow light;
depleted nodes shrink and dim while their timer runs. `SandboxHud` projects world-fixed markers within 54 m (name +
distance, or respawn countdown while depleted) and shows a centre prompt when you are within `GATHER_RADIUS = 3.4 m`
(`[E] GATHER COBALT OUTCROP +3 Cobalt Ore`). Gathering adds `YIELD = 3` raw items and puts the node on a
`RESPAWN_SECONDS = 20 s` cooldown. On Android the on-foot `USE` touch button sends `INTERACT`, so the same loop works
with touch.

Host validation: `gather:<nodeId>` checks player existence, node validity, cooldown and 2D distance (plus a loose
vertical check) before granting items. `SandboxWorld.stepGather(dt)` ticks cooldowns; it returns true when a node just
returned so the host marks the snapshot dirty, while clients predict cooldowns locally between snapshots.

### 2. Craft one recipe after another (`C` — FIELD FABRICATOR)

All recipes live in `Recipe.ALL` (24 recipes). Recipe ids are the lower-case output item name (`cobalt_ingot`,
`control_circuit`, `power_coupler`, …). Every recipe has explicit inputs, a station (`HAND` or `FABRICATOR`), and a
list of prerequisite recipe ids that must have been crafted at least once. Tabs: **SURVIVAL** (6 hand recipes),
**COMPONENTS** (6), **SHIP KITS** (8), **STRUCTURES** (4 station recipes; the Field Fabricator itself is in SURVIVAL
because it is hand-crafted). Stations are shared: once any crew member places a Field Fabricator, everyone can use it.

| Tier | Recipe | Inputs | Station | Unlocks after |
| --- | --- | --- | --- | --- |
| Survival | Cobalt Ingot | 2 Cobalt Ore | Hand | — |
| Survival | Crystal Core | 2 Crystal Shard + 1 Ice | Hand | Cobalt Ingot |
| Survival | Hull Plate | 2 Regolith + 1 Cobalt Ore | Hand | Cobalt Ingot |
| Survival | Carbon Weave | 2 Alien Fiber + 1 Salvage | Hand | Hull Plate |
| Survival | Pulse Cell | 1 Crystal Core + 1 Cobalt Ingot + 1 Salvage | Hand | Crystal Core |
| Survival | **Field Fabricator** (structure) | 3 Hull Plate + 1 Pulse Cell + 2 Cobalt Ingot | Hand | Pulse Cell, Hull Plate |
| Components | Control Circuit | 1 Crystal Core + 1 Pulse Cell + 1 Carbon Weave + 1 Salvage | Fabricator | Field Fabricator |
| Components | Power Coupler | 2 Cobalt Ingot + 1 Pulse Cell + 1 Hull Plate + 1 Control Circuit | Fabricator | Control Circuit |
| Components | Thruster Nozzle | 2 Hull Plate + 1 Cobalt Ingot + 1 Control Circuit | Fabricator | Power Coupler |
| Components | Shield Emitter | 1 Crystal Core + 1 Control Circuit + 1 Carbon Weave | Fabricator | Control Circuit |
| Components | Cannon Assembly | 2 Hull Plate + 1 Power Coupler + 1 Pulse Cell | Fabricator | Power Coupler |
| Components | Mining Laser Head | 1 Crystal Core + 1 Control Circuit + 1 Power Coupler | Fabricator | Power Coupler |
| Ship kit | Cockpit Frame Kit | 2 Hull Plate + 1 Control Circuit + 1 Carbon Weave | Fabricator | Power Coupler |
| Ship kit | Ion Engine Kit | 2 Hull Plate + 1 Thruster Nozzle + 1 Power Coupler | Fabricator | Thruster Nozzle |
| Ship kit | Maneuver Thruster Kit | 1 Hull Plate + 1 Thruster Nozzle + 1 Control Circuit | Fabricator | Thruster Nozzle |
| Ship kit | Fusion Reactor Kit | 2 Hull Plate + 2 Pulse Cell + 1 Power Coupler | Fabricator | Power Coupler |
| Ship kit | Deflector Shield Kit | 1 Hull Plate + 1 Shield Emitter + 1 Control Circuit | Fabricator | Shield Emitter |
| Ship kit | Pulse Cannon Kit | 1 Hull Plate + 1 Cannon Assembly + 1 Control Circuit | Fabricator | Cannon Assembly |
| Ship kit | Cargo Bay Kit | 2 Carbon Weave + 1 Hull Plate | Fabricator | Control Circuit |
| Ship kit | Mining Laser Kit | 1 Hull Plate + 1 Mining Laser Head + 1 Control Circuit | Fabricator | Mining Laser Head |
| Structure | Storage Locker | 2 Hull Plate + 2 Carbon Weave | Fabricator | Field Fabricator |
| Structure | Solar Array | 3 Hull Plate + 2 Cobalt Ingot + 1 Control Circuit | Fabricator | Control Circuit |
| Structure | Habitat Pod | 4 Hull Plate + 2 Carbon Weave + 1 Pulse Cell + 1 Control Circuit | Fabricator | Solar Array |
| Structure | **Starbase Core** | 4 Hull Plate + 2 Power Coupler + 2 Control Circuit + 1 Pulse Cell + 1 Carbon Weave | Fabricator | Power Coupler |

Items are grouped in `Item` (RAW / REFINED / COMPONENT / SHIP_KIT / STRUCTURE). Creative worlds treat every recipe as
unlocked and station-ready and do not consume inputs, but crafted items still enter the inventory so the UI and
placement code follow one path.

`SandboxWorld.recipeUnlocked / recipeStationReady / canCraft / recipeBlockReason / craft` are the single source of
truth for host validation and UI hints:
- `"LOCKED - craft Cobalt Ingot first"` (missing prerequisite recipe),
- `"NEEDS A PLACED FIELD FABRICATOR"` (station missing),
- `"MISSING 2 COBALT ORE"` (missing input, enum order),
- `null` when craftable.

### 3. Place your base (`P` in the crafting screen)

Crafting a structure writes a structure kit item into your inventory. With that recipe selected in the FIELD
FABRICATOR, press `P` (or click/tap **PLACE**) to place it 2.8 m ahead of your character (`place:<STRUCTURE_ITEM>`).
The host validates inventory, spacing (2.6 m between structures, 4 m for the Starbase Core) and ownership rules, then
records a `SandboxWorld.Structure` and replicates it. Structures render in-world via `SurfaceSession` using existing
procedural GLB models:

| Structure | Model (scale) | Glow | Purpose |
| --- | --- | --- | --- |
| Field Fabricator | `terminal` (2.1) | cyan | Unlocks component, kit and base recipes |
| Storage Locker | `cargo_container` (0.6) | amber | Base storage dressing |
| Solar Array | `solar_array` (1.0) | pale green | Powers a growing starbase |
| Habitat Pod | `habitat_dome` (0.45) | warm | Pressurised shelter |
| Starbase Core | `comms_tower` (0.85) | cyan | Command spire; unlocks STARBASE SHIPWORKS ship assembly |

### 4. Assemble a ship — STARBASE SHIPWORKS (`B`)

No more height layers or grid puzzles. Craft ship kits at the Field Fabricator, then open **STARBASE SHIPWORKS**:
eight system cards on the left, a detail pane in the middle, and the live **HANGAR VIEW** bay on the right.

| # | System | Kit | Effect | Max | Power |
| --- | --- | --- | --- | --- | --- |
| 1 | Cockpit Frame | Cockpit Frame Kit | Required to fly, +40 hull | 1 | uses 4 |
| 2 | Ion Engine | Ion Engine Kit | Required to fly, +26 thrust | 1 | uses 8 |
| 3 | Maneuver Thruster | Maneuver Thruster Kit | +14 thrust, sharper turning | 1 | uses 5 |
| 4 | Fusion Reactor | Fusion Reactor Kit | +26 power | 2 | produces 26 each |
| 5 | Deflector Shield | Deflector Shield Kit | +35 shield, regenerates | 1 | uses 8 |
| 6 | Pulse Cannon | Pulse Cannon Kit | 14 dmg × 7/s, 600 m cone | 1 | uses 6 |
| 7 | Cargo Bay | Cargo Bay Kit | +20 cargo | 1 | none |
| 8 | Mining Laser | Mining Laser Kit | mining laser, +5 hull | 1 | uses 5 |

- Selecting a card shows flavour text, effects, kit ownership and the kit recipe's inputs with have/need counts.
- **INSTALL** (`Enter` / click / tap) consumes one kit and calls `install:<MODULE>`. In survival a placed Starbase Core
  is required first (banner + button label explain this); creative worlds skip that gate but still require the kit.
- `SandboxWorld.installModule` auto-places the module into a deterministic valid hull layout: cockpit (0,0,0),
  engine (0,0,-1), thruster (0,0,1), reactors (1,0,0) and (-1,0,0), shield (0,1,0), cannon (1,0,-1), cargo (0,-1,0),
  miner (0,-1,1). The resulting `ShipBlueprint` is validated by the existing rules and consumed unchanged by
  `OrbitSimulation` and `OrbitScene`; the right-hand bay camera shows the hull updating live.
- The header reports **FLIGHT READY** or **NOT FLIGHT READY** with plain-language issues (e.g. "Missing cockpit",
  "Power deficit"). Launching with `E` at the outpost pad is gated on `SandboxSession.hasFlightReadyShip()`. A
  recommended full build is Cockpit + Engine + two Reactors (power 52 ≥ 36 for every system) plus whichever systems
  you want.
- Legacy grid ships (v0.3/v0.4 saves) still load and fly unchanged; the legacy `build:`/`unbuild:` commands and
  `shipstarter` are now creative-only so survival cannot bypass crafting.

### 5. Fly from the cockpit (v0.6.0)

Launching marks the ship `inOrbit` and publishes its pose (`orbit:`); docking clears it (`orbitdock`). Vesper Orbit is
shared and host-authoritative: remote ships render from replicated blueprints, the four relay-station raiders are co-op
targets with HP/respawn/kill counters (`orbithit:`), and the HUD shows shared target brackets + remote name tags. See
[docs/MULTIPLAYER.md](MULTIPLAYER.md) for the transport and replication model, and the Android orbit touch overlay
(floating left stick + FIRE / BOOST / DOCK / THR ± / ROLL L/R).

**Cockpit view (v0.6.0):** press `V` (or tap the **CHASE / COCKPIT** button top-right on Android, checked before the
touch overlay) to toggle between the third-person chase camera and Starfield-style first-person flight from the pilot
seat. The choice is remembered in preferences. In cockpit mode the local hull exterior is hidden
(`OrbitScene.populate(..., hideLocalShip)`), the camera sits at ship-local (0, 0.62, 0.18) rotated by the ship
attitude with tighter look damping, throttle/boost FOV kick (72 → 87°), speed/boost/hit-scaled roll/yaw/pitch shake
and seat bob. `OrbitHud.renderCockpit` draws the generated 1600x720 canopy frame (`UiGen` → `cockpit_frame.png`,
16:9-safe instrument zone, cover-cropped via `cockpitFrameUv`) and seats live instruments in its wells: sweep-arc speed
dial with needle; throttle dial with boost-energy inner arc; heading value in the binnacle recess; hull/shield bars,
weapon status, fire-ready bar and flashing HULL CRITICAL; a heading-up 700 m radar with blips for raiders, remote
crew ships and the dock beacon; ship tag, raiders killed, lobby code, reticle, target brackets with HP + LOCK, dock
beacon/prompt, damage flash, controls hint and the COCKPIT/CHASE toggle. The same physics, shared hits, FX, audio and
touch steering/flight buttons work identically in both views; `orbit_cockpit` renders a deterministic showcase shot.

### 6. Living Ship — interiors, docking, crew & power (v0.7.0)

**Walk-around interior (`F` or the top-right INTERIOR button):** in orbit, from chase or cockpit view, leave the pilot
seat and walk your ship in first person. The deck is generated deterministically from the installed modules
(`ShipInteriorLayout`): the pilot deck is always present (helm console, pilot + gunner seats, full-width canopy
window); an engineering bay opens when an engine, reactor or thruster is fitted (reactor core, engine bus, console, aft
window); a crew cabin opens for hull/larger ships (bunks, table, console, port window); a cargo hold opens when a
Cargo Bay is installed (crates, manifest console, starboard window). Rooms connect to the central corridor through
inset-safe doorways; walls, floor and ceiling are hull panels with real cut-outs for doors and windows, so the regular
orbit scene (planet Vesper, relay station, asteroids, raiders, remote ships) drifts past outside while the interior
adds stations, crew avatars, room-accent point lights and a slight fixed-exposure lift. The ship keeps coasting at its
current speed/throttle while you walk (steering, boost, weapons and docking are ignored); `F` returns to the pilot
seat. Movement: `WASD`, `Shift` sprint, mouse look, collision slides along walls/doorways; the overlay shows room
title/flavour, ABOARD crew manifest, soft crosshair, interaction prompts and the control hint. On Android the left
stick becomes a walk pad, dragging elsewhere turns the camera and the top-right button shows INTERIOR / RETURN.

**Docking panel (`E` near a ship):** flying within 75 m of another player's orbiting ship or an NPC trader/raider
shows an approach/dock prompt; `E` opens the dock panel (the Helios Outpost beacon still docks to the surface when
closest). The panel shows target name, type and distance, plus:

| Action | Key | Behaviour |
| --- | --- | --- |
| COME ABOARD / BOARD | `B` | Board another player's ship as PASSENGER (host checks pilot seat, own ship in orbit, 75 m range) or visit an NPC trader/raider deck. Your own ship keeps coasting in orbit. |
| TRADE | `T` / click offer | NPC trader barter: Hull Plate (3 Cobalt Ore), Pulse Cell (2 Ice + 2 Salvage), Control Circuit (2 Crystal Shard + 2 Alien Fiber), Cobalt Ingot (2 Cobalt Ore + 2 Regolith), Reactor Kit (3 Cobalt Ingot + 1 Crystal Core). Unaffordable rows are dimmed; the host validates range, inventory and offer. |
| COMMANDEER | `C` | Disable an NPC raider (0 hull via pulse cannons / gunner fire) then dock to claim its Corsair Skiff (twin cannons, twin reactors, three hull plates) as your new active ship at the raider's pose. |
| INVITE crew | `I` | As owner pilot, bring a nearby docked player aboard your ship as PASSENGER. |
| LEAVE SHIP | `L` | As passenger, return to your own helm (also available in the crew panel opened with `E` while aboard). |
| Close | `E` / click X | Closes the panel. |

**Multi-crew aboard:** the owner stays PILOT and can assign a passenger as GUNNER (dock panel or host command
`gunner:<playerId>`); a passenger can also take/leave the gunner seat at the turret console with `F`
(`sitgunner`). Gunner fire (`LMB`) aims through the walking camera; the client sends direction + target id and the
host validates gunner seat, owner piloting, cannons fitted, WPN online, host cooldown (blueprint rate × WPN power),
600 m range and 10° cone, then derives damage itself and applies it to shared raiders/NPC raiders. Interior pose
(`interior:x,z,yaw,pitch`) is clamped by the host to the aboard ship's walkable layout and replicated; the crew
manifest lists every player aboard with role and highlights `(YOU)` when you are a guest. Owner docking releases
passengers back to their own ships; leaving the ship returns you to your own helm.

**Reactor power (ENG / WPN / SHD / GRAV):** every ship has a `ShipPower` allocation. Capacity is 8 pips plus one
reserve pip per 12 surplus reactor power (max +4; the starter reactor carries exactly 8). Each channel takes 0–4 pips;
the balanced default `2,2,2,2` is calibrated as 1.0× so existing flight balance is unchanged. Select with `1-4` or
`Tab`, adjust with `[`/`]`, `-`/`=` or `Left/Right`, or tap the `-`/`+` buttons on the REACTOR widget in
chase or cockpit view (the readout shows used/capacity pips, GRAV charge %/READY, pip sockets and live SPD / RATE /
CAP / seconds / OFFLINE per row). Effects: **ENG** speed ×0.88–1.12, boost ×0.90–1.10, boost drain ×1.12–0.88;
**WPN** offline at 0, fire rate ×0.90–1.20 and damage ×0.92–1.16 at 1–4; **SHD** offline at 0, capacity ×0.90–1.20
and regen ×0.85–1.30 at 1–4; **GRAV** grav-drive charge rate 0–0.15/s (0.08/s default, READY at 100%; actual
star-system jumps are v0.8.0). Allocations publish through `power:eng,wpn,shd,grav`; the host strictly validates
range and capacity and snapshots carry `W|` rows.

## FIELD FABRICATOR screen (`C`)

- Four tabs (SURVIVAL, COMPONENTS, SHIP KITS, STRUCTURES) with recipe counts; `A/D`, `Left/Right` or `Tab` switches
  tabs (click/tap the tab bar works too).
- Recipe rows show the item's colour family, name, status (`READY`, `MISSING`, `LOCKED`, `NEEDS FABRICATOR`) and how
  many you already own; `W/S` or the scroll wheel moves the selection.
- Detail pane: name, station/category/owned, flavour paragraph, NEEDS with `have / need` counts coloured green/amber,
  GIVES, unlock-after list for locked recipes and placement hint for structures.
- A blocker/hint box above the buttons always states exactly why CRAFT is disabled; **CRAFT** (`Enter` or click/tap)
  sends `craft:<recipe>`; **PLACE** (`P` or click/tap) sends `place:<STRUCTURE_ITEM>` for crafted structures.
- Status toasts confirm crafts, placements and rejections; `C` or `Esc` closes the screen.

## Materialiser & HUD

On foot in a sandbox, `SandboxHud` shows the session header/join code, crew roster, projected remote-player tags,
crosshair, vitals, toolgun mode, **SUPPLIES** (first five inventory items by declaration order + "+more", or
`NO SUPPLIES - GATHER RAW NODES [E]`), projected gather-node markers, the nearby gather prompt/respawn countdown,
status toast, chat lines and updated key hints. On Android it adds **CRAFT [C]** and **SHIPWORKS [B]** touch buttons
(top-left) and the on-foot touch overlay works again: `GameInputProcessor.touchDown` no longer marks touches as mouse
activity, which previously made `mouseActiveWithin(0.6)` always true and skipped the overlay.

## Persistence & snapshots

`SandboxWorld.save()` remains the deterministic `SANDBOX1` text format; v0.5 adds:
- `next=players,props,ships,structures` (4th field optional for old snapshots),
- `I|<playerId>|<itemId>:<count>,...` inventory,
- `C|<playerId>|<recipeId>,...` crafted recipe history (unlock gates),
- `T|<id>|<ownerId>|<STRUCTURE_TYPE>|<x>|<y>|<z>|<yaw>` placed structures,
- `G|<nodeId>|<seconds>` active gather cooldowns,

alongside the existing players, props, ships (pose/throttle/blueprint), orbit clock/kills and `O|` raider rows.
Missing v0.5 sections load as empty inventory/history/structures and ready cooldowns, so v0.3/v0.4 snapshots remain
usable. `prepareForHost(name)` guarantees host player 0, keeps ids safe and lands ships at the pad for CONTINUE SANDBOX
and host-lobby `L` loads.

## Legacy / scripted surface mode

The original v0.2 on-foot quest loop (VK-7 rifle, Sentinels, Wisps, scanner, quests, legacy HUD) remains available
through the deterministic harness scripts (`hud`, `combat`, `scanner`, `inventory`, `pause`, `victory`, `death`) and
its pure simulation code is unchanged. The toolgun (`G`) remains for spawning/removing/exploding physics props in
sandbox worlds.

## Controls quick reference

- On foot: `WASD` move, mouse look, `LMB` fire, `RMB` ADS, `R` reload, `F` charged shot, `E` interact/gather, `Space`
  jump, `X` dash, `Shift` sprint, `Q` scanner, `Tab` inventory (legacy scripts). Sandbox: `E` gather/use/launch,
  `C` Field Fabricator, `B` STARBASE SHIPWORKS, `G` toolgun, `R` spawn prop, `LMB` apply tool, `Enter` chat, `Esc`
  pause (Resume / Graphics / Save snapshot / Quit).
- Field Fabricator: `W/S` select, `A/D`/`Tab` tab, `Enter` craft, `P` place, `C`/`Esc` close.
- STARBASE SHIPWORKS: `W/S` select, `1-8` select, `Enter`/`Space` install, `B`/`Esc` close.
- Orbit: mouse steer, `W/S` throttle, `A/D` roll, `Shift` boost, `LMB` cannons, `V` toggle cockpit/chase view, `F`
  leave/return to pilot seat (interior), `E` dock at beacon / open ship dock panel, `1-4` select reactor channel,
  `Tab` cycle, `[`/`]` or `Left/Right` adjust pips, dock panel `B` board/come aboard, `T` trade, `C` commandeer,
  `I` invite crew, `L` leave ship, `Esc` leave; Android overlay: left stick steer (walk pad inside), FIRE, BOOST,
  DOCK, THR ±, ROLL L/R + tappable CHASE/COCKPIT and INTERIOR/RETURN buttons, power ±, dock rows/actions.
- Lobby: host `C` creative/survival, `R` new code, `L` load save, `Enter` start, `Esc` back.

## Headless harness scripts

`--script title|menu|host|join|direct|sandbox|shipyard|crafting|orbit|orbit_combat|orbit_cockpit|orbit_interior|orbit_dock|orbit_power|star_map|jump|orbit_mining|planet_surface|outpost_v2|background_select|career|career_skills|crew|market|contraband_scan|colonist_outpost|field_guide|fleet|interior_loot|star_map_moon` plus legacy scripts
`hud|combat|scanner|inventory|pause|victory|death` render deterministic 1280×720 gallery images. `field_guide` opens the
Field Guide at 6/13 with Mine an Asteroid selected; `fleet` opens the FLEET tab with the Aurora-7 and a commandeered
Corsair Skiff; `interior_loot` stands in the cargo hold beside the unopened Cargo Crate prompt (crew locker already
opened); `star_map_moon` selects Vesper I in the Helios Star Map with a ready moon route. `sandbox` shows
Blake's crafted starbase around the pad and Alex's crafting supplies; `crafting` opens the Field Fabricator on the
COMPONENTS tab with a READY Power Coupler; `shipyard` shows STARBASE SHIPWORKS with a nearly complete ship and live
HANGAR VIEW; `orbit` / `orbit_combat` drive the standalone orbit simulation in chase view; `orbit_cockpit` shows the
first-person cockpit framing Vesper's limb, the relay station, asteroid field and raider wing; `orbit_interior` shows the
expanded Dart's pilot deck with Blake aboard as gunner through the canopy window; `orbit_dock` shows the docked panel
with the Vesper Trader 'Mule' and affordable offers; `orbit_power` shows the cockpit dashboard with an asymmetric
4/2/1/4 reactor allocation.

Snapshot additions (v0.7.0, all optional for backward compatibility): `A|<playerId>|<activeShipId>|<aboardShipId>|<interior>|<SEAT>|<x>|<z>|<yaw>|<pitch>`,
`W|<shipId>|<eng>,<wpn>,<shd>,<grav>`, and `N|<npcId>|<hp>|<maxHp>|<captured>|<commandeeredBy>|<phase>`; `next=` stays
4 columns and legacy snapshots load with defaults (single active ship, no interior/aboard state, balanced power,
full-health deterministic NPCs). `prepareForHost` clears in-orbit/aboard/interior/seat state so CONTINUE/lobby loads
land cleanly.
