# Sandbox & Shipyard (v0.3.0)

Starfall v0.3.0 is a **multiplayer sandbox in a Starfield universe**: mine resources on Vesper, build a modular ship
from parts, fly it into Vesper Orbit, and use the toolgun to spawn/remove props and blast them around with friends.

## Main menu

| Item | What it does |
| --- | --- |
| **Single-Player Sandbox** | Instant local world (same rules/UI, no sockets). |
| **Host Game (Multiplayer)** | Generates a `SF-XXXX-XXXX` join code, starts a direct TCP listener and registers with the configured relay. Host lobby: `C` creative/survival, `R` new code, `Enter` start world. |
| **Join Lobby** | Type a passphrase or pick a LAN-discovered lobby; matches LAN codes for direct join, otherwise connects through the relay. |
| **Direct Connect** | `ip:port` + passphrase (`Tab` switches fields). |
| **Quit** | Exits the game. |

The title vista stays live behind the menus.

## Shipyard (`B` in a sandbox)

Top-down blueprint grid: X across (-5..5), Z along (-6..6), one height layer at a time (`Q`/`E`, -4..4). `LMB` places
the selected module, `RMB` removes it (full resource refund unless creative), `1-9` (or mouse wheel) selects a module.
Right panel shows live derived performance, wallet, power margin and validation (`FLIGHT READY` / `INCOMPLETE`).
Everything is host-authoritative and replicated; the world snapshot stores each player's ship blueprint.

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

### Starter ship

`Aurora-7` (cockpit, 2 hull, engine, reactor, shield, cannon) is valid out of the box: `maxSpeed ≈ 109 m/s`,
turn rate ≈ 102, hull 165, shield 35, 1 cannon (98 DPS, 14 dmg at 7/s). A survival player starts with
40 cobalt, 8 crystal cores, 6 cells and 20 plating — enough for a first custom ship plus mining runs.

## Flight — Vesper Orbit

`E` at the Aurora-7 pad on Vesper launches into orbit with your saved blueprint (or the starter Aurora-7 if your
ship is incomplete). `E` at the dock beacon (`DOCK_POS`, 55 m radius, shown on the HUD) or `Esc` returns to the outpost.

| Input | Action |
| --- | --- |
| Mouse | Steer yaw / pitch (inverted correctly: mouse up = nose up) |
| `W` / `S` | Throttle up / down (persistent 0..100%, 40..420 m/s by ship stats) |
| `A` / `D` | Roll |
| `Shift` | Boost (multiplier from blueprint; drains boost energy, recharges when idle) |
| `LMB` | Fire pulse cannons (aim-assist cone ~10°, 600 m range; cooldown = 1/weapon rate; unarmed ships can't fire) |
| `E` | Dock when inside the dock beacon |
| `Esc` | Leave orbit |

Orbit simulation: raiders patrol the relay station then chase/fire when within range; asteroids push the ship out and
deal 10 damage (1.2 s cooldown); shields absorb damage first and regenerate after 4 s without hits; arena is softly
clamped to 1400 m. Third-person chase camera with speed/boost FOV kick, engine trail, pulse bolts, impact sparks,
explosions, HUD with hull/shield/boost/speed/throttle/heading/kills, projected raider brackets + `LOCK`, dock marker
and prompt.

## Toolgun (`G`)

Cycles `OFF → SPAWN → REMOVE → EXPLODE`; `R` cycles the spawn model (`cargo_container`, `habitat_dome`, `solar_array`,
`alien_tree`, `crystal_cluster`, `rock_formation`, `monolith_arch`). `LMB` applies the tool at the look ray's terrain
hit (`aimPoint()` marches the eye ray up to 26 m). Spawn places the prop at the ground with your yaw; Remove deletes
the nearest prop within 6 m of the aim point; Explode applies a radial impulse (radius 7.5 m, falloff 26 m/s) that
wakes props into gravity/bounce physics (host steps props at 10 Hz; snapshots replicate positions/velocities).

In multiplayer every tool action is a host-authoritative command: the host validates permissions (`locked` restricts
edits to the host) and capacity (256 props), applies it, and broadcasts the new world snapshot.

## Chat, roster, HUD

`Enter` opens chat (hardware input disabled while typing, `Esc` cancels). `SandboxHud` shows world/session header
(`HOST`/`CLIENT`, `RELAY ONLINE` or `LAN / DIRECT`, seed), join code card, crew roster with host star and `(you)`,
vitals from the local simulation, resource wallet or `CREATIVE WALLET`, active toolgun mode, chat lines with fade,
status toasts, projected remote-player name tags and key hints.

## Persistence & saves

`SandboxWorld.save()` / `load()` is a deterministic text format (`SANDBOX1`) used for snapshots, host join payloads
and `Esc → Save` (`saves/sandbox_slot1.txt`). It stores world name, seed, creative/locked rules, host id, id counters,
players + resources, props (position, velocity, settled, scale) and ships (pose, in-orbit flag, serialized blueprint).

## Controls quick reference

- `WASD` move, mouse look, `LMB` fire, `RMB` ADS, `F` charged shot, `R` reload, `E` interact, `Q` scanner, `Tab`
  inventory (legacy on-foot mode), `Space` jump, `X` dash, `Shift` sprint — unchanged from v0.2.2.
- Sandbox: `B` shipyard, `G` toolgun mode, `R` spawn prop (in SPAWN mode), `Enter` chat, `Esc` pause menu
  (Resume / `GRAPHICS: <preset>` live cycle / Save snapshot / Quit to title).
- Orbit: mouse steer, `W/S` throttle, `A/D` roll, `Shift` boost, `LMB` cannons, `E` dock, `Esc` surface.

## Headless harness scripts

`--script title|menu|host|join|direct|sandbox|shipyard|orbit|orbit_combat` (plus the legacy v0.2 scripts
`hud|combat|scanner|inventory|pause|victory|death`) render deterministic 1280×720 screenshots used by the gallery and
image QC. `orbit` and `orbit_combat` drive the real `OrbitSimulation` with a custom built ship and render space via
`OrbitScene`/`OrbitSession`.
