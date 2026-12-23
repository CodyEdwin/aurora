# Sandbox & Shipyard (v0.4.0)

Starfall is a **multiplayer sandbox in a Starfield universe**: mine resources on Vesper, build a modular ship from
parts, watch it hover above the outpost pad, fly it into a shared Vesper Orbit with friends, and use the toolgun to
spawn/remove props and blast them around.

## Main menu

| Item | What it does |
| --- | --- |
| **Continue Sandbox** | Resumes `saves/sandbox_slot1.txt` as a local host (player 0 ensured, ships landed at the pad). Dimmed with `no save` when the file is missing. |
| **Single-Player Sandbox** | Instant local world (same shared-orbit path with host-only state, no sockets). |
| **Host Game (Multiplayer)** | Generates an `SF-XXXX-XXXX` join code, starts a direct TCP listener and registers with the configured relay. Host lobby: `C` creative/survival, `R` new code, **`L` load `saves/sandbox_slot1.txt`**, `Enter` start world. |
| **Join Lobby** | Type a passphrase or pick a LAN-discovered lobby; matches LAN codes for direct join, otherwise connects through the relay. |
| **Direct Connect** | `ip:port` + passphrase (`Tab` switches fields). |
| **Quit** | Exits the game. |

The six rows are laid out by `SandboxScreens.menuItemY` (46 px pitch, 40 px height) and fit above the footer at 720p
and phone scales; `mainItemAt` is the shared hit test and `mainItemEnabled(i, hasSave)` gates CONTINUE.

## Shipyard (`B` in a sandbox)

Top-down blueprint grid: X across (-5..5), Z along (-6..6), one height layer at a time (`Q`/`E`, -4..4). `LMB` places
the selected module, `RMB` removes it (full resource refund unless creative), `1-9` (or mouse wheel) selects a module.

The overlay is left-anchored so the right side stays open as a live 3D **HANGAR VIEW** window (`ShipyardScreen.bayX/
bayY/bayW/bayH`): `SurfaceSession` drives a framed 3/4 presentation camera that auto-fits the current blueprint,
offsets the hull into the bay rectangle and adds a soft fill light. Every placed/removed module updates grid, stats,
wallet and the bay hull on the next snapshot/frame (the camera reads the blueprint live). Validation shows
`FLIGHT READY` / `INCOMPLETE` with the concrete issues; power margin and resource wallet update live.
Everything is host-authoritative and replicated; the world snapshot stores each player's ship blueprint and pose.

### Modules (costs in mined resources: COBALT / CRYSTAL CORE / CELL / PLATING)

| # | Module | Mass | Thrust | Power | Hull | Shield | Weapon | Cargo | Cost |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | Cockpit | 8 | 0 | 4 | +40 | – | – | – | 6 COB, 2 PLT |
| 2 | Hull Plate | 4 | 0 | 0 | +30 | – | – | – | 3 COB, 2 PLT |
| 3 | Ion Engine | 6 | 26 | 8 | – | – | – | – | 4 COB, 1 CELL, 2 PLT |
| 4 | Maneuver Thruster | 3 | 14 | 5 | – | – | – | – | 3 COB, 1 CELL |
| 5 | Pulse Cannon | 4 | 0 | 6 | +5 | – | 14 dmg, 7/s | – | 4 COB, 1 CRY |
| 6 | Deflector Shield | 5 | 0 | 8 | – | +35 | – | – | 2 COB, 1 CRY, 2 PLT |
| 7 | Cargo Bay | 4 | 0 | 0 | – | – | – | +20 | 3 COB, 1 PLT |
| 8 | Mining Laser | 3 | 0 | 5 | – | – | – | – | 2 COB, 1 CRY, 1 CELL |
| 9 | Fusion Reactor | 6 | 0 | **-26** | – | – | – | – | 4 COB, 1 CRY, 2 CELL |

Derived stats (`ShipBlueprint.Stats`): top speed `clamp(70 + thrust/mass*55, 80, 420)` m/s, boost multiplier
`1.45 + min(0.45, thrust/(mass*160))`, turn rate `clamp(118 - mass*0.42, 35, 115)`, hull `60 + hull bonuses`,
shield + regen, cannons = count (each extra cannon adds +25% folded into DPS), power produced/used/margin, cargo.

Validation: exactly one Cockpit; at least one Ion Engine; every module connected to the cockpit through 6-neighbour
faces; power produced ≥ used. Max 120 modules. Creative host worlds ignore costs and allow free placement.

### Starter ship & parked preview

`Aurora-7` (cockpit, 2 hull, engine, reactor, shield, cannon) is valid out of the box: `maxSpeed ≈ 109 m/s`,
turn rate ≈ 102, hull 165, shield 35, 1 cannon (98 DPS, 14 dmg at 7/s). Launching without a ship auto-grants the
starter blueprint. A survival player starts with 40 cobalt, 8 crystal cores, 6 cells and 20 plating.

In sandbox presentation (`SurfaceSession.populateSandbox` + `setSandboxPresentation(true)`) the layout's static
Aurora-7 is hidden and **built ships that are not in orbit hover above Helios Outpost's pad**: the local player's
ship at pad centre and other crew on flanking pads (owner-id slots), bobbing and slowly turning with a cool
anti-grav underglow light. The preview reads live `SandboxWorld.ships()` so shipyard edits appear immediately in the
world and in the hangar bay.

## Flight — shared Vesper Orbit

`E` at the outpost pad launches into orbit with your built blueprint (or the starter ship). Launch sets the ship
`inOrbit` + pose in the shared world (`orbit:` command); docking at the beacon (`E`, 55 m radius) or `Esc` clears it
(`orbitdock`) and returns you to the pad.

### Shared orbit model

- `SandboxWorld` owns the authoritative orbital state: each `Ship` has `inOrbit`, pose (x/y/z/yaw/pitch/roll) and
  `throttle`; a shared wing of `ORBIT_RAIDER_COUNT = 4` `OrbitRaider`s patrols the relay station on deterministic
  inclined circles (`orbitRaiderPose(raider, orbitTime)`), tracking hp/maxHp/phase/alive/respawnTimer plus the world
  `orbitTime` clock and `orbitKills` counter. `stepOrbit(dt)` (host only, clamped to 0.25 s steps) advances the clock
  and respawns dead raiders after `ORBIT_RAIDER_RESPAWN = 14 s`.
- **Co-op raiders:** firing is detected client-side by `OrbitSimulation` in external-target mode: it tests the aim
  cone against `OrbitTarget` views built from the host world and emits `SHARED_HIT {raiderId, per-shot damage}`.
  `SandboxSession.onSharedHit` applies `orbithit:raiderId,damage` on the host (or sends the command as a client);
  the host validates the player, clamps damage to 200, rejects dead raiders, credits kills and broadcasts a fresh
  snapshot. Every player sees the same HP bars, deaths, respawn timers, kill counter and patrol positions.
- **Remote ships:** `SandboxSession.remoteShips()` exposes each other player's in-orbit ship (name, blueprint, pose);
  `OrbitScene` assembles their modules, `OrbitSession` smooths 10 Hz poses (exponential blend, shortest-arc rotation,
  snap on > 400 m teleports) and draws projected name tags. The local pose is uploaded at 12.5 Hz (`0.08 s`). The
  host marks the world dirty every 0.25 s while anyone is in orbit; clients predict `orbitTime` between snapshots.
- **Single-player sandbox** uses the same code path with `SandboxSession.startLocal` — the raider wing is host-owned
  locally, so offline play has the same co-op targets and HUD.

### Controls

| Input | Action |
| --- | --- |
| Mouse | Steer yaw / pitch (inverted correctly: mouse up = nose up) |
| `W` / `S` | Throttle up / down (persistent 0..100%, 40..420 m/s by ship stats) |
| `A` / `D` | Roll |
| `Shift` | Boost (multiplier from blueprint; drains boost energy, recharges when idle) |
| `LMB` | Fire pulse cannons (aim-assist cone ~10°, 600 m range; cooldown = 1/weapon rate; unarmed ships can't fire) |
| `E` | Dock when inside the dock beacon |
| `Esc` | Leave orbit (also docks the shared ship) |

Android touch overlay (`OrbitTouchInput`, shown by default on Android, hidden in desktop harness shots):

| Touch | Action |
| --- | --- |
| Left-half drag (floating stick) | Steer yaw (horizontal) / pitch (vertical); analog look deltas scaled by ship turn rate |
| `FIRE` | Hold to fire pulse cannons |
| `BOOST` | Hold to boost |
| `DOCK` | Tap to dock when in the beacon radius (edge-triggered `INTERACT`) |
| `THR +` / `THR -` | Hold to raise / lower throttle |
| `ROLL L` / `ROLL R` | Hold to roll |

The overlay geometry comes from `OrbitTouchInput.layout(w, h, s)` (stick radius 96 px at 720p, seven round buttons
clustered bottom-right, non-overlapping at tested phone scales) and is drawn by `OrbitHud.drawTouch`; hardware
keyboard/mouse are still polled alongside it every frame.

Orbit simulation: shared raiders patrol the relay station (standalone single-player orbit scripts still use internal
raider AI); asteroids push the ship out and deal 10 damage (1.2 s cooldown); shields absorb damage first and
regenerate after 4 s without hits; arena is softly clamped to 1400 m. Third-person chase camera with speed/boost FOV
kick, engine trail, pulse bolts, impact sparks, explosions, HUD with hull/shield/boost/speed/throttle/heading/kills,
projected target brackets + LOCK + HP, remote ship name tags, dock marker and prompt.

## Toolgun (`G`)

Cycles `OFF → SPAWN → REMOVE → EXPLODE`; `R` cycles the spawn model (`cargo_container`, `habitat_dome`, `solar_array`,
`alien_tree`, `crystal_cluster`, `rock_formation`, `monolith_arch`). `LMB` applies the tool at the look ray's terrain
hit (`aimPoint()` marches the eye ray up to 26 m). Spawn places the prop at the ground with your yaw; Remove deletes
the nearest prop within 6 m of the aim point; Explode applies a radial impulse (radius 7.5 m, falloff 26 m/s) that
wakes props into gravity/bounce physics (host steps props at 10 Hz in 0.05 s substeps; snapshots replicate state).

In multiplayer every tool action is a host-authoritative command: the host validates permissions (`locked` restricts
edits to the host) and capacity (256 props), applies it, and broadcasts the new world snapshot.

## Chat, roster, HUD

`Enter` opens chat (hardware input disabled while typing, `Esc` cancels). `SandboxHud` shows world/session header
(`HOST`/`CLIENT`, `RELAY ONLINE` or `LAN / DIRECT`, seed), join code card, crew roster with host star and `(you)`,
vitals from the local simulation, resource wallet or `CREATIVE WALLET`, active toolgun mode, chat lines with fade,
status toasts, projected remote-player name tags and key hints. On foot, the touch overlay (virtual stick, drag-look,
FIRE/ADS/JUMP/RELOAD/DASH/USE/SCAN/II) auto-shows for fingers.

## Persistence & saves

`SandboxWorld.save()` / `load()` is a deterministic text format (`SANDBOX1`) used for snapshots, host join payloads,
`Esc → Save` (`saves/sandbox_slot1.txt`) and both load paths. It stores world name, seed, creative/locked rules, host
id, id counters, players + resources, props (position, velocity, settled, scale), ships (pose, in-orbit flag,
throttle, serialized blueprint) and orbit state (`orbit=<time>,<kills>` + `O|id|hp|maxHp|phase|alive|timer` rows).

- **Continue Sandbox** (main menu): `SandboxWorld.load(text).prepareForHost("Pathfinder")` → local host session with
  the loaded world. `prepareForHost` enforces `hostId = 0`, joins player 0 if the snapshot lacks it, keeps ids
  collision-free and clears `inOrbit`/throttle so ships land at the pad (shared orbit progress is preserved for the
  next launch).
- **Host lobby `L`**: loads the same snapshot as the lobby world, adopts its `creative` flag, keeps the generated
  join code and reports `Loaded saves/sandbox_slot1.txt - N crew, M ships` (or `No save snapshot` / `Load failed`).
- **Legacy compatibility:** v0.3.0 snapshots (no `orbit=` header, no `O|` rows, 11-column `S|` without throttle) load
  cleanly; missing raider rows seed the default wing and missing orbit clock starts at 0.

## Controls quick reference

- `WASD` move, mouse look, `LMB` fire, `RMB` ADS, `F` charged shot, `R` reload, `E` interact, `Q` scanner, `Tab`
  inventory (legacy on-foot mode), `Space` jump, `X` dash, `Shift` sprint — unchanged from v0.2.2.
- Sandbox: `B` shipyard, `G` toolgun mode, `R` spawn prop (in SPAWN mode), `Enter` chat, `Esc` pause menu
  (Resume / `GRAPHICS: <preset>` live cycle / Save snapshot / Quit to title).
- Shipyard: `LMB` place, `RMB` remove, `1-9`/wheel select, `Q/E` layer, `B`/`Esc` close.
- Orbit: mouse steer, `W/S` throttle, `A/D` roll, `Shift` boost, `LMB` cannons, `E` dock, `Esc` surface; Android
  overlay: left stick steer, FIRE, BOOST, DOCK, THR ±, ROLL L/R.
- Host lobby: `C` creative/survival, `R` new code, `L` load save snapshot, `Enter` start, `Esc` back.

## Headless harness scripts

`--script title|menu|host|join|direct|sandbox|shipyard|orbit|orbit_combat` (plus the legacy v0.2 scripts
`hud|combat|scanner|inventory|pause|victory|death`) render deterministic 1280×720 screenshots used by the gallery and
image QC. `sandbox` builds Alex's Dart so the parked ship appears above the outpost pad; `shipyard` shows the hangar
bay with that ship; `orbit` and `orbit_combat` drive the standalone `OrbitSimulation` with a custom built ship and
render space via `OrbitScene`/`OrbitSession`.
