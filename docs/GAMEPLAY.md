# Starfall: Helios Reach — Gameplay (v1.1.0)

v0.2.0 ships the **on-foot surface loop** as a headless-testable simulation (`engine:gameplay`) plus a presentation
layer (`engine:ui`, `engine:audio`, `game`). Simulation code has no GL/Gdx.app dependencies; the same code runs in
unit tests, the scripted screenshot harness and the live game.

## Controls (KBM primary, touch secondary)
- **v1.1 Living Frontier additions:** in orbit `H` (or the tappable COMMS button — top-right stack below GUIDE) opens
  the COMMS ARRAY: `W/S` or click a contact, `Enter`/`E`/click hails with its primary action (trade / submit to scan /
  buy ore / buy contraband / pay toll), `2`/`D`/click DEFY corsairs, `H`/`Esc`/CLOSE closes. Hails need piloting your
  own orbiting ship within 1400 m of the contact; cooldowns are 22 s (60 s after a toll/defy). On foot `O` (or the
  Android OUTPOST button, the sixth top-left shortcut) opens OUTPOST CONTROL: `W/S` or click a rig, `Enter`/click
  CYCLES its raw resource through the planet's richness profile (`rig:<id>`), `O`/`Esc`/CLOSE closes. The relay
  station is solid — its core, habitat ring, solar wings, cargo pods, solar arrays and comms mast push the ship clear
  and deal 14 damage on impact (1.2 s cooldown).
- **v1.0 Field Guide & fleet additions:** `F1` (or the tappable GUIDE button — Android on-foot column below CAREER,
  orbit stack below CAREER) opens the Field Guide overlay from on-foot sandbox or orbit: `W/S` or click a step,
  `Home`/`End` jump to the first/last step, `Enter` jumps to the current objective, `F1`/`Esc`/CLOSE closes. The
  on-foot and orbit HUDs show the next objective card at top-centre; completing a step raises a toast. The Career
  overlay (`K`) gains a sixth **FLEET** tab: `W/S` or click a hull, `Enter` or click SWITCH VESSEL (clicking an
  already-selected row also switches) submits the host-validated `ship:<id>` command; owners see `[ACTIVE]`, IN
  ORBIT / PARKED, module count and the hull's stats. Inside a ship interior walk within 2.4 m of a glowing container
  and press `E` (INTERACT) or tap the bottom prompt to search it; an emptied container turns dim.
- **Moons & Star Map:** moon rows sit under their parent planet; select a moon with `A/D`/click and `Enter`/`J`/
  PLOT & JUMP to land there (intra-system route, same rules as planets); moons have their own seeded biome, hazard,
  gather ring and outpost scope.
- **v0.9 career additions:** `K` contracts, `N` crew, `T` market, `J` factions & skills, `U` background — from the
  sandbox surface or orbit (tappable Android CAREER button top-left on foot; CAREER [K] button below STAR MAP in
  orbit). In the overlay: `A/D`/`Tab` or click tabs; `W/S` or click rows; `Enter` primary action (choose background,
  accept/claim contract, hire, sell/fence); Contracts `R` abandon, `Z` survey, `B` surface bounty, `O` upgrade
  outpost, `P` checkpoint; Crew `0-4` assign station, `F` fire; Market `B` buy 1, `Enter` sell 1, `F` fence 1,
  `Y` sell 1 survey data; `Esc` closes. Fresh characters open BACKGROUND automatically at start.
- **v0.8 orbit additions:** `M` / tap STAR MAP (W/S system, A/D destination, Enter/J plot & jump, Esc/M close);
  `X` / tap MINE fires the ship mining laser at the highlighted belt asteroid within 260 m; `V` on a planet surface
  collects outpost storage (Android COLLECT button). Chase and cockpit HUDs show destination system/world, cargo
  hold, GRAV %, effective jump range and CHARGING / JUMP READY / IN TRANSIT (ETA) state; the Star Map and HUD also
  show outpost extractor power/storage on foot.
- Move `WASD` · look mouse (relative deltas; pointer capture on Android) · sprint `Shift` · jump `Space` · crouch `Ctrl`
- Dash `X` (18 energy, 16.5 m/s for 0.16 s, 1.15 s cooldown, cancelled by walls) · ADS `RMB`
- Fire `LMB` · charged shot `F` (4 rounds, 88 dmg, 1.25 s cooldown) · reload `R` · interact `E` · scanner hold `Q`
- Inventory `Tab` · pause `Esc`/Back · menus: `W/S`/hover + `Enter`/click
- Pause menu → `GRAPHICS: <preset>`: `Enter`/click cycles MOBILE → LOW → MEDIUM → HIGH → ULTRA live; `Left`/`Right`
  step presets. `LOOK SENSITIVITY: <0.5x..2.0x>` (`Enter`/click cycles, `Left`/`Right` steps) scales mouse look,
  on-foot touch drag look, orbit stick steering and interior drag look; saved as `look_sensitivity` in `starfall` prefs.
  On Android the pause menu opens from the on-screen `II` button or the system Back gesture. Android boots on `MOBILE`; desktop on `HIGH`. Adaptive resolution (PerformanceGovernor) then trims
  render scale within the preset to hold 42 fps (Android) / 55 fps (desktop) without touching the preset.
- Android hardware mouse (v0.2.2): pointer capture turns mouse motion into relative look (Y inverted so mouse-up
  looks up), LMB/RMB fire/ADS while captured, WASD release clears movement immediately; if pointer capture is
  unavailable the uncaptured cursor still drives look via hover-position deltas.
- Touch overlay: visible from the first frame on Android — floating left stick, drag the right side to look (drag up
  looks up), FIRE/ADS/JUMP/RELOAD/DASH/USE/SCAN buttons and a pause (II) button; all fingers are tracked
  independently (steer, look and fire at once). Career / Field Fabricator / STARBASE SHIPWORKS / STAR MAP / FIELD GUIDE
  have tappable CLOSE buttons, and Android Back is caught and acts like Esc. `-Dstarfall.touchPreview=true` renders
  the touch HUD on desktop for QA.

## Player (`PlayerController`)
Walk 5.4 m/s, sprint 8.2 m/s, crouch 2.9 m/s (eye 1.68 → 1.02 m, capsule 1.8 → 1.15 m), ADS speed ×0.62, gravity 22,
jump 7.4 m/s, step-up 0.55 m, capsule radius 0.42 m. Ground acceleration 58 m/s², air steering 42 %. Head bob, landing
dip, FOV kick (sprint +3.5°, dash +8°, ADS FOV 46°), additive recoil that slightly climbs real aim and recovers.

## Combat (`Weapon`, `EnemySystem`)
- **VK-7 Pulse Rifle**: 24-round cell, 96 reserve, 620 RPM hitscan (110 m), base 26 dmg, head weak point ×1.6, spread
  bloom (hip 0.38° + 0.26°/shot up to 3.4°, ADS 0.07°, crouch −0.14°, decay 1.7°/s), reload 1.55 s, charged alt-fire.
- **Sentinel Frame** (110 HP, 3.5 m/s, slam 18 dmg in 4.3 m arc): IDLE → ALERT (0.55 s) → CHASE → ATTACK (0.42 s windup,
  0.9 s total) with HIT stagger (0.28 s, not during wind-up) and DEAD collapse (1.5 s clip); reacts when damaged; loses
  aggro beyond 1.9× range. Drops cobalt (1–2), pulse cells (55 %), hull plating (40 %); 35 XP.
- **Wisp Drone** (48 HP): hovers ~2.15 m above terrain, orbits at 8.5–11.5 m, backs off when the player closes in,
  fires cover-blocked hitscan bolts (10 dmg) every 2 s; drops crystal core + 50 % cells; 20 XP.
- Player: 100 HP, 60 shield (regenerates 26/s after 4 s), 100 energy (30/s after 0.8 s). Death → respawn at outpost.

## Interaction, mining, progression
- **Mining cutter**: look at a crystal cluster (prompt) ≤ 6.5 m, hold `LMB` 2.8 s → +2–3 cobalt, 12 XP; rich ore
  clusters guaranteed that amount; ammo is not consumed.
- **Interactables**: relay terminal (Signal Lost), four survey beacons (Dawn Expanse, Cobalt Flats, Meridian Wreck,
  Monolith Basin), Monolith shrine, Aurora-7 (flavour; orbit flight in v0.3), ore nodes.
- **Quest chain** (sequential, XP on completion): Signal Lost (60) → Survey the Frontier (90) → Ore Run, 3 deposits (70)
  → Echoes of the Builders (80) → Silence the Wardens, 6 Sentinels (150) → victory screen.
- **RPG**: XP curve 100 + 90·(level−1); each level +12 HP/+6 shield/+8 energy, full restore, +1 skill point. Inventory
  items: Cobalt Crystal, Crystal Core, Pulse Cell (+6 reserve), Medgel (+45 HP), Hull Plating.
- **Save/load**: `SaveCodec` JSON captures position/look, stats, weapon ammo, inventory, quest progress, used
  interactables, ore integrity and enemy state; pause → SAVE GAME writes `saves/slot1.json`.

## Events → presentation
`SurfaceSimulation` emits `SimEvent`s (shots, hits, kills, attacks, pickups, mining ticks, interactions, quest/level
updates, footsteps, jump/land/dash, victory). `SurfaceSession` consumes them for particles, tracers, muzzle light,
procedural audio, HUD feed and hit markers. `engine:ui` renders HUD/screens from simulation state with the generated
font atlases; `engine:audio` synthesizes all SFX at runtime.

## Graphics presets & mobile tuning (v0.2.1)
- `MOBILE` (Android default): 0.62 render scale, 2 shadow cascades @1024/65 m, no SSAO/sun shafts/CA/grain, 8 point
  + 2 spot lights, 22 m grass, 10 ambient particles, 0.5× event FX, low-cost sky and a 64² / 4-mip / 32-sample IBL
  bake. Shadowed sun, bloom, auto-exposure, ACES, IBL, water, particles and FXAA stay on.
- `LOW`/`MEDIUM`/`HIGH`/`ULTRA` scale those levers up; `HIGH` remains the desktop default and the reference for the
  docs gallery. Settings apply instantly from the pause menu; the governor resets to the new preset's base scale.
- See [docs/RENDERING.md](RENDERING.md) for the full preset comparison table and governor policy.

## v0.3.0 sandbox pivot — see docs/SANDBOX.md and docs/MULTIPLAYER.md
The main menu now offers Single-Player Sandbox, Host Game (Multiplayer), Join Lobby (LAN + code) and Direct Connect.
In a sandbox: `B` opens the shipyard grid builder (`LMB` place, `RMB` remove/refund, `1-9`/wheel select, `Q/E` layer),
`G` cycles the toolgun (OFF/SPAWN/REMOVE/EXPLODE), `R` cycles the spawn prop, `LMB` applies it, `Enter` opens chat,
`E` at the Aurora-7 pad launches into Vesper Orbit with your built ship, and `E` at the dock beacon / `Esc` lands.
Orbit: mouse steer, `W/S` throttle, `A/D` roll, `Shift` boost, `LMB` pulse cannons, HUD with hull/shield/boost/speed,
raider brackets + LOCK, dock marker. The legacy on-foot quest loop remains available through the scripted harness
(`--script hud|combat|scanner|inventory|pause|victory|death`) and its simulation code is unchanged.

## v0.6.0 Cockpit view — Starfield-style first-person flight — see docs/SANDBOX.md and docs/RENDERING.md
In Vesper Orbit press `V` (or tap the top-right CHASE/COCKPIT button) to switch from the chase camera to a seated
first-person cockpit. A generated canopy frame (pillars, brow, console, instrument wells) overlays the live 3D view;
the instrument wells show a speed dial, throttle/boost dial, heading, hull/shield/weapon console, and a 700 m heading-up
radar; the canopy window carries brackets/LOCK, dock prompt, kills, reticle and damage flashes. The camera adds
throttle/boost FOV kick and engine/turbulence/hit shake; the preference is remembered. Chase view remains one key/tap
away and is the default for existing saves.

## v0.7.0 Living Ship — walk-around interiors, docking/crew & reactor power — see docs/SANDBOX.md and docs/MULTIPLAYER.md
In orbit press `F` (or tap **INTERIOR** below the view button) to leave the pilot seat in either chase or cockpit
view. The ship coasts hands-off while you walk its generated deck (cockpit, engineering bay, crew cabin and cargo hold
when fitted) with `WASD` + mouse, `Shift` sprint, collision sliding through doorways and real window cut-outs onto the
moving orbit scene; `F` returns to the seat. The interior HUD shows room/flavour, the ABOARD crew manifest, crosshair,
station prompts and hints; Android uses the left stick as a walk pad and drag-to-look.

Near another player's ship or an NPC trader/raider (75 m), press `E` for the dock panel: `B` board/come aboard,
`T` (or click an offer) trade via five deterministic barter offers, `C` commandeer a captured (0-hull) raider into a
twin-cannon Corsair Skiff, `I` invite a nearby pilot aboard your ship, `L` leave a ship you are aboard. Passengers
walk the owner's deck with replicated pose; the owner stays pilot and can promote a passenger to gunner
(`gunner:<id>`, or the passenger presses `F` at the turret console), whose `LMB` volleys are host-validated for
range, cone, cooldown and WPN power. Reactor pips split across **ENG / WPN / SHD / GRAV** via `1-4`/`Tab`,
`[`/`]`/`Left/Right` or the tappable `-`/`+` controls, with live readouts in both dashboards; balanced 2/2/2/2 is
the identity default, extra reactors add reserve pips, and GRAV builds grav-drive charge to READY. v0.8.0 added the
Star Map, grav jumps, frontier planets, moons, asteroid mining and outposts v2; v0.9.0 added credits,
backgrounds/traits, faction contract boards, market/fence, contraband checkpoint scans with the Shielded Cargo Hold,
crew stations, colonist outpost tiers and use-based skills; v1.0.0 adds the Field Guide (F1), next-objective HUD
cards + completion toasts, fleet switching (Career FLEET tab / `ship:<id>`), landable moons and searchable interior
loot containers (`E` / tappable prompt); v1.1.0 adds ambient lane traffic and COMMS ARRAY hailing (H), solid station
collision props with visible exterior pods/arrays/mast, and per-rig extractor resource selection in OUTPOST CONTROL (O)
with mixed Cargo Link routing. Known limits are recorded in docs/ROADMAP.md.

## v1.1.0 Living Frontier — lane traffic, station collision props & per-rig extractors — see docs/SANDBOX.md
Every orbit hosts five deterministic seeded traffic contacts — a Free Traders hauler, a Helios Authority patrol cutter,
an independent mining barge, a Blackwake smuggler and a corsair raider — each with a call sign, hull, offer and lane.
Press `H` or tap **COMMS [H]** below GUIDE in the chase/cockpit HUD stack to open the COMMS ARRAY: the left column
lists contacts with distance or remaining cooldown, the right column shows the selected contact's dossier, hail offer
and host-authoritative result. Actions: traders sell two legal goods at market price; patrols run a voluntary
contraband scan (clean pass grants +2 Authority standing, contraband uses the same caught/fooled odds and fines as the
outpost checkpoint); miners sell three raw ore; smugglers sell one contraband unit off the books; raiders demand a
credit toll (60 s stand-down) or can be defied, which scrambles the shared corsair wing for 60 s and pays 25 cr per
raider kill. Contacts render as ships with call-sign/role/distance HUD markers and coloured cockpit radar blips.
The relay station is now solid: its core, habitat ring segments and solar wings have collision volumes, and two cargo
pods, two solar arrays and a comms mast are visibly bolted around it, all rotating with the station. Impacts push the
ship clear, deal 14 damage (`HIT_STATION`) with a 1.2 s cooldown and show `STATION COLLISION - HULL DAMAGE`.
Each extractor rig can be switched to another raw resource from its planet's richness profile from OUTPOST CONTROL
(`O` or the on-foot Android OUTPOST button): `W/S` select a rig, `Enter` cycles its resource (`rig:<id>`); the richest
resource yields 100% while scarcer ones fall toward 40% by planet wealth. Solar power feeds rigs in id order, Cargo
Links route every per-resource buffer into storage, and the overlay lists rigs, power/yield, buffer and storage.

## v0.5.0 From Scratch — survival crafting, starbases & simple ship assembly — see docs/SANDBOX.md
The default sandbox is now a survival progression: gather raw resources with `E` at 21 hand-gather nodes around Helios
Outpost (3 per gather, 20 s respawn, projected HUD markers + prompt), open the **FIELD FABRICATOR** with `C` and craft
through 24 recipes with prerequisite unlocks and Field Fabricator station gating (hand-refined ingots/plates/cores →
hand-built Field Fabricator → components → ship kits + structures → Starbase Core). Structures (Field Fabricator,
Storage Locker, Solar Array, Habitat Pod, Starbase Core) are crafted as kits and placed with `P`; they render in-world
with glow lights and replicate. **STARBASE SHIPWORKS** (`B`) replaces the grid builder with eight system cards,
flavour/effects, kit have/need counts and one INSTALL button backed by an auto-laid-out valid ship blueprint; launch
requires FLIGHT READY. Survival worlds start with zero ship and zero free materials; creative stays free. On Android
the on-foot touch overlay works again and adds CRAFT/SHIPWORKS buttons; both new screens are tap-driven.

## v0.4.0 shared orbit, hangar bay, persistence & touch — see docs/SANDBOX.md and docs/MULTIPLAYER.md
- **Shared Vesper Orbit:** raiders are host-authoritative co-op targets (deterministic patrol around the relay station,
  42 HP, shared kill counter, 14 s respawn); firing emits `SHARED_HIT` and routes damage through `orbithit:` commands.
  Other players' in-orbit ships render from their replicated blueprints/poses with smoothed motion and name tags. The
  orbit clock, raider rows and ship throttle persist in snapshots.
- **Live parked ship & hangar bay:** built ships that are not in orbit hover above the outpost landing pad with a
  gentle bob/turn and underglow; the shipyard now has a live right-side HANGAR VIEW framed by a dedicated presentation
  camera, so edits are visible in 3D while building. The yaw/pitch/roll order matches the flight transform.
- **Persistence:** main menu **CONTINUE SANDBOX** resumes `saves/sandbox_slot1.txt`; host lobby `L` loads it into the
  lobby world. `prepareForHost` guarantees host player 0, keeps ids safe and lands ships at the pad.
- **Orbit touch:** floating left stick steers yaw/pitch; buttons FIRE, BOOST, DOCK, THR ±, ROLL L/R. Hardware
  keyboard/mouse stay active simultaneously. On-foot touch overlay, legacy quest scripts and all v0.2.x gameplay are
  unchanged.

## On-device telemetry & dev hooks (v0.2.2)
- **`AuroraPerf` logcat tag:** in interactive play a line is emitted every 2 s with `fps`, `avgMs`, `p95Ms`,
  `maxMs`, `scale`, internal `res`, `preset`, `state`, `updMs`/`popMs`/`renMs`, `streamMs`/`grassMs`, triangle/draw
  counts, per-pass renderer timings (`env/shadow/gbuffer/lighting/transparent/post`), `pos` and `yaw`; a companion
  line breaks down simulation timing (`sim/simPlayer/simPrompt/simEnemy/simOther`). Script/vista harnesses never log
  telemetry, keeping deterministic renders quiet.
- **`quality_override.txt`:** create this file in the app's local files directory (e.g.
  `/data/user/0/com.codyedwin.aurora/files/quality_override.txt` on Android via root/ADB) containing one preset name
  (comments starting with `#` allowed) to force the startup preset for automated ADB profiling. `-Dstarfall.quality`
  / `--quality` still take precedence.
- Example: `adb logcat -s AuroraPerf Aurora AuroraAndroid` while playing.

## Next milestones (see docs/ROADMAP.md)
v0.3: Vesper Orbit (Aurora-7 flight/combat, land/launch, orbit HUD). v0.4: Netty multiplayer (authoritative server,
prediction, delta snapshots), `tools:relay`, LAN discovery and passphrase lobby (Host / Join / Direct Connect).
