# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java 21 + LibGDX** game engine with a modern **deferred HDR PBR renderer**, powering
**Starfall: Helios Reach** — a Starfield-inspired **multiplayer sandbox** set on the alien frontier world *Vesper*.
Host a shared world, invite friends with a join code, mine resources, build modular ships and fly them into orbit.

> **v0.3.0 — Sandbox Protocol (multiplayer foundation + shipyard + Vesper Orbit).**
> - **100% multiplayer sandbox:** Host Game (join code `SF-XXXX-XXXX`, direct TCP + optional relay registration),
>   Join Lobby (passphrase entry + LAN discovery), Direct Connect, or instant Single-Player Sandbox. The host is
>   authoritative for players, physics props, ship blueprints, toolgun actions and chat; clients converge via
>   deterministic snapshots through Netty 4.1. A self-hostable relay (`tools:relay`) lets hosts and clients connect
>   with outbound connections only — **no port forwarding**.
> - **Shipyard from mined resources:** 9 module types (cockpit, hull, engine, thruster, cannon, shield, cargo, miner,
>   reactor) placed on a grid, paid for with Cobalt, Crystal Cores, Cells and Plating. Costs, connectivity, power and
>   derived stats (mass, speed, boost, turn rate, hull, shield, DPS, cargo) are validated and replicated.
> - **Vesper Orbit:** launch from the Aurora-7 pad with your built ship — third-person chase flight and combat against
>   raider fighters, relay station, asteroid field, planet Vesper horizon and a full orbit HUD; dock or `Esc` to land.
> - **Garry's Mod-style tools:** toolgun spawn/remove/explode with prop gravity and bounce, chat, roster, live HUD.
> - **Android-first & verified on device:** Mali-G57 phone profile from v0.2.2 (MOBILE 44–54 fps, ULTRA adaptive),
>   display-cutout edge-to-edge, captured mouse look/buttons and `AuroraPerf` telemetry remain in place.
>
> See [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) and [docs/SANDBOX.md](docs/SANDBOX.md). Next milestones
> (v0.4+) are in [docs/ROADMAP.md](docs/ROADMAP.md).

![Starfall: Helios Reach — Helios Outpost sandbox with crew HUD](docs/screenshots/game_sandbox.png)

| | |
| --- | --- |
| ![](docs/screenshots/game_title.png) Main menu over the live vista | ![](docs/screenshots/game_host.png) Host lobby with join code & crew |
| ![](docs/screenshots/game_join.png) Join lobby (code + LAN lobbies) | ![](docs/screenshots/game_shipyard.png) Shipyard blueprint editor |
| ![](docs/screenshots/game_orbit.png) Vesper Orbit — built ship & station | ![](docs/screenshots/game_orbit_combat.png) Raider encounter with HUD |
| ![](docs/screenshots/game_hud.png) On-foot HUD (single-player legacy) | ![](docs/screenshots/outpost.png) Helios Outpost vista |

All screenshots are real frames rendered by the engine through Mesa llvmpipe at 1280×720 — no mockups. The full
23-image gallery (8 world vistas + legacy gameplay/menus + sandbox/shipyard/lobbies/orbit) lives in `docs/screenshots/`.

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
| Sandbox tools | `B` shipyard · `G` cycle toolgun (OFF/SPAWN/REMOVE/EXPLODE) · `R` cycle spawn prop · `LMB` apply tool · `Enter` chat · `Esc` pause menu |
| Shipyard | `LMB` place · `RMB` remove/refund · `1-9` / wheel select module · `Q/E` lower/raise layer · `B`/`Esc` close |
| Vesper Orbit | mouse steer · `W/S` throttle · `A/D` roll · `Shift` boost · `LMB` pulse cannons · `E` dock at beacon · `Esc` return to surface |
| Pause menu | Resume / `GRAPHICS: <preset>` live cycle (`Enter`/click, `Left/Right`) / Save snapshot / Quit to title |
| Lobbies | Host: `C` creative↔survival · `R` new code · `Enter` start · `Esc` back. Join: type code, `W/S` LAN list, `Enter` join. Direct: `Tab` field, `Enter` connect |

Android touch: the on-screen stick/buttons auto-appear for fingers on foot; hardware keyboard + mouse remain primary.

## What is implemented

| Area | Delivered |
| --- | --- |
| **Renderer** | Deferred HDR PBR pipeline (RGBA16F G-buffer + depth, CSM shadows with cascade-count support, GGX PBR with sun + point/spot lights, IBL baked from the analytic sky, SSAO + blur, bloom, GPU auto-exposure or fixed space exposure, sun shafts, ACES + grade, FXAA), analytic sky with clouds/stars/ringed gas giant, water, soft particles, GPU skinning, instanced wind grass, forward viewmodel; 25/25 shaders compile for GLES 3.0 (`tools/glslcheck`); `OrbitScene` deep-space palette, planet Vesper, 9 ship module GLBs |
| **Performance** | `MOBILE/LOW/MEDIUM/HIGH/ULTRA` presets, `PerformanceGovernor` adaptive resolution, material-merged model primitives (Sentinel 51→7), distance-gated enemy LOS, frustum/shadow caster culling, nearest-first fast terrain chunk builds; on-device MOBILE 44–54 fps / ULTRA adaptive (~24–30 fps) on a Mali-G57 moto g play 2026; `AuroraPerf` logcat telemetry |
| **On foot (legacy + sandbox)** | `PlayerController`, VK-7 rifle, Sentinels/Wisps, mining cutter, interactions, RPG stats/inventory/quests/save (legacy quest scripts), procedural audio (27 SFX), HUD/menus from v0.2.x; in sandbox the HUD switches to `SandboxHud` |
| **Multiplayer (`engine:net`, `tools:relay`)** | Netty 4.1 packet framing, `SF-XXXX-XXXX` lobby codes, `NetHost`/`NetClient` (direct TCP + relay), `RelayServer` rendezvous forwarding (no port forwarding), UDP LAN discovery, roster/snapshot/state/commands/chat, capacity & wrong-code rejection; real-socket loopback tests |
| **Sandbox (`engine:sandbox`)** | `SandboxWorld` (players, permissions/lock, commands, physics props with gravity/bounce/settle, ships, starter resource pools, deterministic `save()`/`load()`), `ShipModule` catalog (9 modules), `ShipBlueprint` (grid, costs/refunds, creative, stats, validation, serialization, starter Aurora-7) |
| **Shipyard & Orbit (`game`)** | `ShipyardScreen` grid editor with live stats/wallet/validation; `OrbitScene` (space env, planet Vesper, relay station, asteroids, raider fighters, assembled player ship), `OrbitSession` (chase camera, FX bolts/sparks/explosions/engine trail, audio routing), `OrbitHud` (hull/shield/boost/throttle/speed, raider brackets/lock, dock beacon/prompt), `OrbitSimulation` (blueprint-driven flight, boost, cannons, raider AI, asteroids, docking, shield regen) |
| **UI (`engine:ui`)** | `SandboxScreens` (main menu, host/join/direct lobbies), `ShipyardScreen`, `SandboxHud` (roster, code, chat, wallet, toolgun, remote tags), `OrbitHud`, plus v0.2 HUD/screens (title, pause, inventory, death, victory) and touch overlay |
| **Android** | GLES 3.0, 60 fps cap, MOBILE default, edge-to-edge cutout on Android 16, captured mouse look/buttons + absolute-hover fallback, Back handling, wakelock, audio, touch overlay; APK `versionName 0.3.0` `versionCode 4` |
| **Assets** | 100% procedural via `tools:assetgen`: 15 PBR material sets, 32 GLB models (22 world/ship + 9 shipyard modules + planet_vesper), grass card, font atlases |
| **Verification** | 94 JUnit tests (core 17, assets 5, render 16, physics 5, world 6, gameplay 25 incl. 9 orbit, ui 4, audio 2, sandbox 7, net 5, game 3), glslcheck 25/25, `verify-headless.sh` (HIGH smoke + gallery QC 24/24), MOBILE smoke QC, APK verify, real-device ADB/AuroraPerf verification |

## Honest scope

v0.3.0 is a **multiplayer sandbox vertical slice**: one shared Vesper world, host-authoritative sync, ship building
from mined resources, solo orbit flight/combat and a functional toolgun. Not yet: shared orbit instances (other
players' ships in orbit), encrypted/authenticated public relays, a public community server browser, welded contraptions
or a full physics engine, and authored art/audio. Relay join works across networks once `relay.txt` points at a
reachable `tools:relay` instance; LAN and direct play work without one. Desktop screenshots come from software
rendering (llvmpipe); performance numbers come from the Mali-G57 phone. See [docs/ROADMAP.md](docs/ROADMAP.md).

## Documentation
- [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) · [docs/SANDBOX.md](docs/SANDBOX.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/RENDERING.md](docs/RENDERING.md) · [docs/WORLD.md](docs/WORLD.md)
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) · [docs/ROADMAP.md](docs/ROADMAP.md)
- [AGENTS.md](AGENTS.md) · [CHANGELOG.md](CHANGELOG.md) · MIT License
