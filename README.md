# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java 21 + LibGDX** game engine with a modern **deferred HDR PBR renderer**, powering
**Starfall: Helios Reach** — a Starfield-inspired **multiplayer sandbox** set on the alien frontier world *Vesper*.
Host a shared world, invite friends with a join code, mine resources, build modular ships and fly them into orbit.

> **v0.5.0 — From Scratch: survival crafting, starbases & STARBASE SHIPWORKS.**
> - **Gather → craft → build → fly:** Starfall is now an ARK-style survival-builder in a Starfield universe. You land
>   on Vesper with nothing: hand-gather Cobalt Ore, Crystal Shards, Regolith, Salvage, Alien Fiber and Ice from glowing
>   nodes around the outpost, then craft **one recipe after another** — ingots, hull plates, crystal cores, carbon
>   weave and pulse cells unlock the hand-built Field Fabricator, which unlocks circuits, power couplers, thruster
>   nozzles, shield emitters, cannon assemblies, mining laser heads, ship kits and starbase pieces.
> - **Build a starbase:** craft and place a Field Fabricator, Storage Locker, Solar Array, Habitat Pod and the
>   Starbase Core around the pad; they render in the world with glow lights and replicate to every player. Everything
>   is crafted — survival worlds start with **zero ship and zero free materials** (creative mode stays free for
>   tooling and screenshots).
> - **STARBASE SHIPWORKS — a ship builder you can actually read:** no more cryptic multi-layer grid. Pick one of eight
>   system cards (Cockpit Frame, Ion Engine, Maneuver Thruster, Fusion Reactor, Deflector Shield, Pulse Cannon, Cargo
>   Bay, Mining Laser), read its flavour/effects/needed kit and press one big INSTALL button. Crafted kits are installed
>   into a valid hidden hull layout, shown live in the right-hand **HANGAR VIEW** window; the header tells you FLIGHT
>   READY or exactly what is missing. Launching from the pad requires a flight-ready ship.
> - **FIELD FABRICATOR (`C`):** a tabbed recipe browser (SURVIVAL / COMPONENTS / SHIP KITS / STRUCTURES) with recipe
>   rows, flavour, have/need input counts, plain-language blockers, big CRAFT and PLACE buttons; works with keyboard,
>   mouse and phone touch (on-foot Android touch overlay regains working controls plus CRAFT and SHIPWORKS buttons).
> - **Still here from v0.4:** shared Vesper Orbit (remote ships, host-authoritative co-op raiders, pose sync, HUD
>   target brackets/name tags), live parked ships + hangar bay camera, CONTINUE SANDBOX + host-lobby `L` snapshot
>   loading, Android orbit touch controls, seamless regolith ground.
>
> See [docs/SANDBOX.md](docs/SANDBOX.md), [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) and the new Starfield-inspired
> multi-system roadmap in [docs/ROADMAP.md](docs/ROADMAP.md).

![Starfall: Helios Reach — Helios Outpost sandbox with crew HUD](docs/screenshots/game_sandbox.png)

| | |
| --- | --- |
| ![](docs/screenshots/game_title.png) Main menu over the live vista | ![](docs/screenshots/game_host.png) Host lobby with join code & crew |
| ![](docs/screenshots/game_join.png) Join lobby (code + LAN lobbies) | ![](docs/screenshots/game_crafting.png) Field Fabricator recipe chain |
| ![](docs/screenshots/game_shipyard.png) STARBASE SHIPWORKS + live hangar bay | ![](docs/screenshots/game_orbit_combat.png) Shared orbit raider encounter with HUD |
| ![](docs/screenshots/game_orbit.png) Vesper Orbit — built ship & station | ![](docs/screenshots/game_orbit_combat.png) Raider encounter with HUD |
| ![](docs/screenshots/game_hud.png) On-foot HUD (single-player legacy) | ![](docs/screenshots/outpost.png) Helios Outpost vista |

All screenshots are real frames rendered by the engine through Mesa llvmpipe at 1280×720 — no mockups. The full
24-image gallery (8 world vistas + legacy gameplay/menus + sandbox/crafting/shipworks/lobbies/orbit) lives in `docs/screenshots/`.

## Play it

```bash
./gradlew :tools:assetgen:run                      # regenerate procedural textures/models/fonts (~10 s)
./gradlew :desktop:run                             # interactive game (main menu -> sandbox / host / join)
./gradlew :android:assembleDebug                   # Android APK -> android/build/outputs/apk/debug/
./gradlew :tools:relay:run --args="7777"           # optional public relay for internet play (no port forwarding)
# deterministic harness captures (headless friendly; see scripts/render-gallery.sh):
./gradlew :desktop:run --args="--script orbit --shot orbit.png --width 1280 --height 720 --frames 4"
./gradlew :desktop:run --args="--script shipyard --shot yard.png --width 1280 --height 720 --frames 4"
./gradlew :desktop:run --args="--view outpost --shot vista.png --width 1280 --height 720 --frames 6"
```

### Internet play without port forwarding

Run `tools:relay` on any reachable host (`./gradlew :tools:relay:run --args="7777"` or `:tools:relay:installDist`),
then point every device at it by writing `host:port` to `relay.txt` in the app's local files directory (or pass
`-Dstarfall.relay=host:port` on desktop). Default is `127.0.0.1:7777` for local testing. On the same Wi-Fi, Join Lobby
lists hosts automatically via UDP LAN discovery; direct `ip:port` remains available. Details:
[docs/MULTIPLAYER.md](docs/MULTIPLAYER.md).

### Controls (keyboard + mouse — primary on desktop and Android)

| Context | Controls |
| --- | --- |
| Main menu | `W/S` or mouse hover + `Enter`/click; touch supported |
| On foot (sandbox) | `WASD` move · mouse look · `LMB` fire · `RMB` ADS · `R` reload · `F` charged shot · `E` interact/board Aurora-7 · `Space` jump · `X` dash · `Shift` sprint · `Q` scanner · `Tab` inventory |
| Sandbox survival | `E` gather at glowing nodes · `C` Field Fabricator (craft + place) · `B` STARBASE SHIPWORKS · `G` toolgun · `Enter` chat · `Esc` pause menu |
| Field Fabricator | `W/S` select recipe · `A/D` / `Tab` switch tab · `Enter` / click CRAFT · `P` / click PLACE structure · `C`/`Esc` close |
| STARBASE SHIPWORKS | `W/S` select system · `1-8` jump to system · `Enter` / click INSTALL · `C` open crafting · `B`/`Esc` close |
| Vesper Orbit | mouse steer · `W/S` throttle · `A/D` roll · `Shift` boost · `LMB` pulse cannons · `E` dock at beacon · `Esc` return to surface (Android: left stick steer + FIRE/BOOST/DOCK/THR ±/ROLL buttons) |
| Pause menu | Resume / `GRAPHICS: <preset>` live cycle (`Enter`/click, `Left/Right`) / Save snapshot / Quit to title |
| Lobbies | Host: `C` creative↔survival · `R` new code · `L` load `saves/sandbox_slot1.txt` · `Enter` start · `Esc` back. Join: type code, `W/S` LAN list, `Enter` join. Direct: `Tab` field, `Enter` connect |

Android touch: the on-foot stick/buttons auto-appear for fingers, with CRAFT and SHIPWORKS buttons top-left; the
Field Fabricator and STARBASE SHIPWORKS screens are fully tappable; in orbit the flight overlay (left stick + FIRE,
BOOST, DOCK, THR ±, ROLL L/R) is shown by default. Hardware keyboard + mouse remain primary.

## What is implemented

| Area | Delivered |
| --- | --- |
| **Renderer** | Deferred HDR PBR pipeline (RGBA16F G-buffer + depth, CSM shadows with cascade-count support, GGX PBR with sun + point/spot lights, IBL baked from the analytic sky, SSAO + blur, bloom, GPU auto-exposure or fixed space exposure, sun shafts, ACES + grade, FXAA), analytic sky with clouds/stars/ringed gas giant, water, soft particles, GPU skinning, instanced wind grass, forward viewmodel; 25/25 shaders compile for GLES 3.0 (`tools/glslcheck`); `OrbitScene` deep-space palette, planet Vesper, 9 ship module GLBs |
| **Performance** | `MOBILE/LOW/MEDIUM/HIGH/ULTRA` presets, `PerformanceGovernor` adaptive resolution, material-merged model primitives (Sentinel 51→7), distance-gated enemy LOS, frustum/shadow caster culling, nearest-first fast terrain chunk builds; on-device MOBILE 44–54 fps / ULTRA adaptive (~24–30 fps) on a Mali-G57 moto g play 2026; `AuroraPerf` logcat telemetry |
| **On foot (legacy + sandbox)** | `PlayerController`, VK-7 rifle, Sentinels/Wisps, mining cutter, interactions, RPG stats/inventory/quests/save (legacy quest scripts), procedural audio (27 SFX), HUD/menus from v0.2.x; in sandbox the HUD switches to `SandboxHud` |
| **Multiplayer (`engine:net`, `tools:relay`)** | Netty 4.1 packet framing, `SF-XXXX-XXXX` lobby codes, `NetHost`/`NetClient` (direct TCP + relay), `RelayServer` rendezvous forwarding (no port forwarding), UDP LAN discovery, roster/snapshot/state/commands/chat, host-authoritative shared orbit (raider sync + remote ships), capacity & wrong-code rejection; real-socket loopback + relay e2e tests |
| **Survival crafting (`engine:sandbox`)** | `Item` (30 items), `Recipe` (24 recipes: SURVIVAL → COMPONENTS → SHIP KITS → STRUCTURES with prerequisites + Field Fabricator station), `GatherNode` (21-node raw-material ring, 20 s respawn), `StructureType` (Field Fabricator, Storage Locker, Solar Array, Habitat Pod, Starbase Core); `SandboxWorld` per-player inventory + crafted history + structures + gather cooldowns, host-validated `gather:/craft:/install:/place:` commands, auto-layout `installModule`, `stepGather`, v0.5 snapshot sections (backward compatible), `prepareForHost`. Legacy `ShipBlueprint`/`ShipModule`/`OrbitRaider` shared-orbit state retained |
| **Crafting UI, Shipworks & Orbit (`game`)** | `CraftingScreen` (FIELD FABRICATOR tabs/cards/detail/CRAFT/PLACE) with `StarfallGame` state `CRAFTING`, E-gather interaction + HUD prompt/markers/SUPPLIES, Android CRAFT/SHIPWORKS buttons; `ShipyardScreen` rewritten as simple **STARBASE SHIPWORKS** (8 system cards, flavour/effects/kit have-need, INSTALL, live HANGAR VIEW bay, FLIGHT READY header, locked onboarding); structures + gather nodes rendered in `SurfaceSession.populateSandbox`; `OrbitScene`/`OrbitSession`/`OrbitHud`/`OrbitSimulation` shared orbit; parked ships hover above the pad |
| **UI (`engine:ui`)** | `SandboxScreens` (main menu with CONTINUE SANDBOX, host/join/direct lobbies with host `L` load), new `CraftingScreen`, rewritten `ShipyardScreen` (+ bay geometry helpers), `SandboxHud` (roster, code, chat, SUPPLIES, gather prompt/markers/on-foot buttons, toolgun, remote tags), `OrbitHud` (+ remote name tags, `drawTouch`), plus v0.2 HUD/screens and on-foot touch overlay |
| **Android** | GLES 3.0, 60 fps cap, MOBILE default, edge-to-edge cutout on Android 16, captured mouse look/buttons + absolute-hover fallback, Back handling, wakelock, audio, on-foot + orbit touch overlays; APK `versionName 0.5.0` `versionCode 6` |
| **Assets** | 100% procedural via `tools:assetgen`: 15 seamless PBR material sets (regolith tile V-seam fixed in v0.4.0, guarded by `TextureGenSeamTest`), 32 GLB models (22 world/ship + 9 shipyard modules + planet_vesper), grass card, font atlases |
| **Verification** | 110 JUnit tests (core 17, assets 5, assetgen 1, audio 2, gameplay 30 incl. 10 orbit + 4 orbit touch, net 5, physics 5, render 16, sandbox 14 incl. 5 crafting, ui 5, world 5, game 5), glslcheck 25/25, `verify-headless.sh` (HIGH smoke + gallery QC 30/30), MOBILE smoke QC, APK verify, real-device ADB/AuroraPerf verification |

## Honest scope

v0.5.0 delivers the **survival-crafting foundation**: a complete recipe chain from hand-gathering raw nodes to a
crafted base, Starbase Core and a flight-ready ship, with a simple, readable STARBASE SHIPWORKS screen and shared
multiplayer replication of inventories, structures and ships. Still on the roadmap for v0.6+ (see
[docs/ROADMAP.md](docs/ROADMAP.md)): a procedurally generated multi-planet star system/universe with grav jumps,
flyable/boardable ships and walk-around ship interiors with a first-person cockpit view, docking/boarding other ships,
and Starfield-style paths (bounty hunter, smuggler/contraband scans, trader, explorer with credits, factions and
contracts). Relay join works across networks once `relay.txt` points at a reachable `tools:relay` instance (peer-to-peer
style hosting, no central server required); LAN and direct play work without one. Desktop screenshots come from
software rendering (llvmpipe); performance numbers come from the Mali-G57 phone.

## Documentation
- [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) · [docs/SANDBOX.md](docs/SANDBOX.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/RENDERING.md](docs/RENDERING.md) · [docs/WORLD.md](docs/WORLD.md)
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) · [docs/ROADMAP.md](docs/ROADMAP.md)
- [AGENTS.md](AGENTS.md) · [CHANGELOG.md](CHANGELOG.md) · MIT License
