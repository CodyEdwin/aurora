# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java 21 + LibGDX** game engine with a modern **deferred HDR PBR renderer**, powering
**Starfall: Helios Reach** — a Starfield-inspired **multiplayer sandbox** set on the alien frontier world *Vesper*.
Host a shared world, invite friends with a join code, mine resources, build modular ships and fly them into orbit.

> **v0.6.0 — Cockpit View: fly Vesper Orbit from inside the pilot seat, Starfield-style.**
> - **First-person cockpit (`V` or the CHASE/COCKPIT button):** a generated 1600x720 canopy frame wraps the live 3D
>   view — gunmetal A-pillars, cyan conduits, sensor brow, dashboard with binnacle hood and instrument wells, glass
>   edge reflections — while live instruments sit in the wells: speed dial with needle, throttle dial with boost arc,
>   heading readout, hull/shield console with HULL CRITICAL warning, weapon status, and a heading-up 700 m radar with
>   raider, crew-ship and dock-beacon blips. Target brackets/LOCK, dock prompt, kills, reticle and the view toggle
>   live in the window; the camera sits in the cockpit with throttle/boost FOV kick, subtle engine/turbulence shake
>   and carry-through ship roll; the chase camera remains one tap away.
> - **From Scratch survival crafting (v0.5):** start with nothing on Vesper, gather Cobalt Ore, Crystal Shards,
>   Regolith, Salvage, Alien Fiber and Ice from 21 glowing nodes with `E`, craft through 24 prerequisite-gated recipes
>   (ingots/plates/cores → hand-built Field Fabricator → components → ship kits + structures → Starbase Core), place
>   starbases with `P`, and assemble a flight-ready ship in the simple, flavourful **STARBASE SHIPWORKS** (`B`) from
>   eight system cards and crafted kits — no grid puzzles, launch gated on FLIGHT READY.
> - **Shared Vesper Orbit & multiplayer:** peer-to-peer hosting (direct, LAN discovery or relay without port
>   forwarding), host-authoritative shared world + shared orbit (remote ships, co-op raiders, pose sync, shared
>   hits/kills), chat/roster, CONTINUE SANDBOX and host-lobby snapshot loading, Android on-foot + orbit touch controls
>   with CRAFT / SHIPWORKS buttons, parked-ship previews and live hangar bay.
> - **Living Universe roadmap:** the Starfield-inspired plan continues in [docs/ROADMAP.md](docs/ROADMAP.md) — v0.7.0
>   Living Ship (walkable interiors, docking/boarding/commandeering, power allocation, multi-crew), v0.8.0 Procedural
>   Frontier (seeded star systems, multi-planet landings, asteroid mining, extractor outposts), v0.9.0 Paths &
>   Paychecks (credits, backgrounds/traits, bounty hunter, smuggler contraband + scans, trader, explorer, factions).
>
> See [docs/SANDBOX.md](docs/SANDBOX.md), [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) and [docs/ROADMAP.md](docs/ROADMAP.md).

![Starfall: Helios Reach — Helios Outpost sandbox with crew HUD](docs/screenshots/game_sandbox.png)

| | |
| --- | --- |
| ![](docs/screenshots/game_title.png) Main menu over the live vista | ![](docs/screenshots/game_host.png) Host lobby with join code & crew |
| ![](docs/screenshots/game_join.png) Join lobby (code + LAN lobbies) | ![](docs/screenshots/game_crafting.png) Field Fabricator recipe chain |
| ![](docs/screenshots/game_shipyard.png) STARBASE SHIPWORKS + live hangar bay | ![](docs/screenshots/game_orbit_cockpit.png) First-person cockpit view |
| ![](docs/screenshots/game_orbit.png) Vesper Orbit — built ship & station | ![](docs/screenshots/game_orbit_combat.png) Raider encounter with HUD |
| ![](docs/screenshots/game_hud.png) On-foot HUD (single-player legacy) | ![](docs/screenshots/outpost.png) Helios Outpost vista |

All screenshots are real frames rendered by the engine through Mesa llvmpipe at 1280×720 — no mockups. The full
25-image gallery (8 world vistas + legacy gameplay/menus + sandbox/crafting/shipworks/lobbies/orbit/cockpit) lives in `docs/screenshots/`.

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
| Vesper Orbit | mouse steer · `W/S` throttle · `A/D` roll · `Shift` boost · `LMB` pulse cannons · `V` toggle first-person cockpit / chase view · `E` dock at beacon · `Esc` return to surface (Android: left stick steer + FIRE/BOOST/DOCK/THR ±/ROLL buttons + tappable CHASE/COCKPIT button) |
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
| **Cockpit view (`game`, `engine:ui`, `tools:assetgen`)** | `UiGen` procedural 1600x720 RGBA canopy frame + instrument wells (`cockpit_frame.png`), `Content.uiTexture`, `OrbitScene` hide-local-hull flag, `OrbitHud.renderCockpit` live gauges/radar/brackets/warnings/view button, `OrbitSession` cockpit camera (seat offset, damping, FOV kick, shake/bob) + remembered `V` toggle, Android tappable view button, `orbit_cockpit` harness shot |
| **Crafting UI, Shipworks & Orbit (`game`)** | `CraftingScreen` (FIELD FABRICATOR tabs/cards/detail/CRAFT/PLACE) with `StarfallGame` state `CRAFTING`, E-gather interaction + HUD prompt/markers/SUPPLIES, Android CRAFT/SHIPWORKS buttons; `ShipyardScreen` rewritten as simple **STARBASE SHIPWORKS** (8 system cards, flavour/effects/kit have-need, INSTALL, live HANGAR VIEW bay, FLIGHT READY header, locked onboarding); structures + gather nodes rendered in `SurfaceSession.populateSandbox`; `OrbitScene`/`OrbitSession`/`OrbitHud`/`OrbitSimulation` shared orbit; parked ships hover above the pad |
| **UI (`engine:ui`)** | `SandboxScreens` (main menu with CONTINUE SANDBOX, host/join/direct lobbies with host `L` load), new `CraftingScreen`, rewritten `ShipyardScreen` (+ bay geometry helpers), `SandboxHud` (roster, code, chat, SUPPLIES, gather prompt/markers/on-foot buttons, toolgun, remote tags), `OrbitHud` (+ remote name tags, `drawTouch`), plus v0.2 HUD/screens and on-foot touch overlay |
| **Android** | GLES 3.0, 60 fps cap, MOBILE default, edge-to-edge cutout on Android 16, captured mouse look/buttons + absolute-hover fallback, Back handling, wakelock, audio, on-foot + orbit touch overlays; APK `versionName 0.6.0` `versionCode 7` |
| **Assets** | 100% procedural via `tools:assetgen`: 15 seamless PBR material sets (regolith tile V-seam fixed in v0.4.0, guarded by `TextureGenSeamTest`), 32 GLB models (22 world/ship + 9 shipyard modules + planet_vesper), grass card, font atlases |
| **Verification** | 112 JUnit tests (core 17, assets 5, assetgen 2, audio 2, gameplay 30 incl. 10 orbit + 4 orbit touch, net 5, physics 5, render 16, sandbox 14 incl. 5 crafting, ui 6, world 5, game 5), glslcheck 25/25, `verify-headless.sh` (HIGH smoke + gallery QC 31/31), MOBILE QC, APK verify, real-device ADB/AuroraPerf verification |

## Honest scope

v0.6.0 adds the **first-person cockpit view** on top of v0.5.0's survival crafting foundation: a procedural canopy
frame with live speed/throttle dials, hull/shield console, heading display, radar, target brackets and dock prompts,
a seated cockpit camera with shake and FOV kick, and keyboard/touch toggles back to the chase camera. Still on the
roadmap (see [docs/ROADMAP.md](docs/ROADMAP.md)): walk-around ship interiors, docking/boarding/commandeering and
multi-crew ships (v0.7.0), a procedurally generated multi-planet star system with grav jumps, asteroid mining and
extractor outposts (v0.8.0), and Starfield-style paths with credits, factions, bounty hunting, smuggling/contraband
scans, trading and exploration contracts (v0.9.0). Relay join works across networks once `relay.txt` points at a reachable `tools:relay` instance (peer-to-peer
style hosting, no central server required); LAN and direct play work without one. Desktop screenshots come from
software rendering (llvmpipe); performance numbers come from the Mali-G57 phone.

## Documentation
- [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) · [docs/SANDBOX.md](docs/SANDBOX.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/RENDERING.md](docs/RENDERING.md) · [docs/WORLD.md](docs/WORLD.md)
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) · [docs/ROADMAP.md](docs/ROADMAP.md)
- [AGENTS.md](AGENTS.md) · [CHANGELOG.md](CHANGELOG.md) · MIT License
