# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java 21 + LibGDX** game engine with a modern **deferred HDR PBR renderer**, powering
**Starfall: Helios Reach** — a Starfield-inspired **multiplayer sandbox** set on the alien frontier world *Vesper*.
Host a shared world, invite friends with a join code, mine resources, build modular ships and fly them into orbit.

> **v0.4.0 — Shared Orbit & Shipyard Polish.**
> - **Shared Vesper Orbit:** every player flying in a lobby shares one orbit instance — remote ships are drawn from
>   their live blueprints and replicated poses, and the four relay-station raiders are host-authoritative co-op targets
>   (patrol clock, HP, respawn after 14 s, shared kill counter). Firing reports aim-cone hits through the `orbithit:`
>   command channel; launch/dock flags replicate as `orbit:` / `orbitdock`; snapshots carry the orbit clock and raiders.
> - **Live parked ship & hangar bay:** built ships hover and slowly turn above Helios Outpost's landing pad, visible
>   in the world and framed live in a new right-side **HANGAR VIEW** window in the shipyard as you edit modules.
> - **Persistence polish:** main-menu **CONTINUE SANDBOX** resumes `saves/sandbox_slot1.txt` (dimmed when no save
>   exists) and host-lobby **`L`** loads that snapshot as the lobby's starting world; both restore crew/ships/assets,
>   keep player 0 as host and land ships back at the pad.
> - **Android orbit touch controls:** floating left stick steers yaw/pitch; right-side FIRE / BOOST / DOCK / THR ± /
>   ROLL L/R buttons with a HUD overlay drawn from the same pure-logic geometry.
> - **Still here from v0.3:** 100% multiplayer sandbox (join codes `SF-XXXX-XXXX`, relay without port forwarding, LAN
>   discovery, direct connect), shipyard from mined resources, toolgun with prop physics, chat/roster, and the v0.2.2
>   Mali-G57 mobile profile & on-device telemetry.
>
> See [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) and [docs/SANDBOX.md](docs/SANDBOX.md). Next milestone
> (v0.5) is in [docs/ROADMAP.md](docs/ROADMAP.md).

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
| Vesper Orbit | mouse steer · `W/S` throttle · `A/D` roll · `Shift` boost · `LMB` pulse cannons · `E` dock at beacon · `Esc` return to surface (Android: left stick steer + FIRE/BOOST/DOCK/THR ±/ROLL buttons) |
| Pause menu | Resume / `GRAPHICS: <preset>` live cycle (`Enter`/click, `Left/Right`) / Save snapshot / Quit to title |
| Lobbies | Host: `C` creative↔survival · `R` new code · `L` load `saves/sandbox_slot1.txt` · `Enter` start · `Esc` back. Join: type code, `W/S` LAN list, `Enter` join. Direct: `Tab` field, `Enter` connect |

Android touch: the on-foot stick/buttons auto-appear for fingers; in orbit the flight overlay (left stick + FIRE, BOOST,
DOCK, THR ±, ROLL L/R) is shown by default. Hardware keyboard + mouse remain primary.

## What is implemented

| Area | Delivered |
| --- | --- |
| **Renderer** | Deferred HDR PBR pipeline (RGBA16F G-buffer + depth, CSM shadows with cascade-count support, GGX PBR with sun + point/spot lights, IBL baked from the analytic sky, SSAO + blur, bloom, GPU auto-exposure or fixed space exposure, sun shafts, ACES + grade, FXAA), analytic sky with clouds/stars/ringed gas giant, water, soft particles, GPU skinning, instanced wind grass, forward viewmodel; 25/25 shaders compile for GLES 3.0 (`tools/glslcheck`); `OrbitScene` deep-space palette, planet Vesper, 9 ship module GLBs |
| **Performance** | `MOBILE/LOW/MEDIUM/HIGH/ULTRA` presets, `PerformanceGovernor` adaptive resolution, material-merged model primitives (Sentinel 51→7), distance-gated enemy LOS, frustum/shadow caster culling, nearest-first fast terrain chunk builds; on-device MOBILE 44–54 fps / ULTRA adaptive (~24–30 fps) on a Mali-G57 moto g play 2026; `AuroraPerf` logcat telemetry |
| **On foot (legacy + sandbox)** | `PlayerController`, VK-7 rifle, Sentinels/Wisps, mining cutter, interactions, RPG stats/inventory/quests/save (legacy quest scripts), procedural audio (27 SFX), HUD/menus from v0.2.x; in sandbox the HUD switches to `SandboxHud` |
| **Multiplayer (`engine:net`, `tools:relay`)** | Netty 4.1 packet framing, `SF-XXXX-XXXX` lobby codes, `NetHost`/`NetClient` (direct TCP + relay), `RelayServer` rendezvous forwarding (no port forwarding), UDP LAN discovery, roster/snapshot/state/commands/chat, host-authoritative shared orbit (raider sync + remote ships), capacity & wrong-code rejection; real-socket loopback + relay e2e tests |
| **Sandbox (`engine:sandbox`)** | `SandboxWorld` (players, permissions/lock, commands incl. `orbit:`/`orbitdock`/`orbithit:`/`shipstarter`, physics props, ships with parked/orbit poses, shared `OrbitRaider` wing + host `stepOrbit`, starter resource pools, deterministic `save()`/`load()` incl. orbit state, `prepareForHost` for CONTINUE/lobby loads), `ShipModule` catalog (9 modules), `ShipBlueprint` (grid, costs/refunds, creative, stats, validation, serialization, starter Aurora-7) |
| **Shipyard & Orbit (`game`)** | `ShipyardScreen` grid editor + live **HANGAR VIEW** bay (left-anchored palette/grid/stats, right bay framed by a presentation camera on the parked ship); `OrbitScene` (space env, planet Vesper, relay station, asteroids, shared raider targets, assembled local + remote ships), `OrbitSession` (chase camera, pose smoothing, 12.5 Hz orbit pose upload, shared-hit routing, FX, audio), `OrbitHud` (hull/shield/boost/throttle/speed, shared target brackets/lock/HP, remote ship name tags, dock prompt, touch overlay), `OrbitSimulation` (blueprint flight, shared-target mode, raider AI, asteroids, docking); parked player ships hover above the outpost pad (`SurfaceSession.populateSandbox`) |
| **UI (`engine:ui`)** | `SandboxScreens` (main menu with CONTINUE SANDBOX, host/join/direct lobbies with host `L` load), `ShipyardScreen` (+ bay geometry helpers), `SandboxHud` (roster, code, chat, wallet, toolgun, remote tags), `OrbitHud` (+ remote name tags, `drawTouch`), plus v0.2 HUD/screens and on-foot touch overlay |
| **Android** | GLES 3.0, 60 fps cap, MOBILE default, edge-to-edge cutout on Android 16, captured mouse look/buttons + absolute-hover fallback, Back handling, wakelock, audio, on-foot + orbit touch overlays; APK `versionName 0.4.0` `versionCode 5` |
| **Assets** | 100% procedural via `tools:assetgen`: 15 seamless PBR material sets (regolith tile V-seam fixed in v0.4.0, guarded by `TextureGenSeamTest`), 32 GLB models (22 world/ship + 9 shipyard modules + planet_vesper), grass card, font atlases |
| **Verification** | 103 JUnit tests (core 17, assets 5, assetgen 1, audio 2, gameplay 30 incl. 10 orbit + 4 orbit touch, net 5, physics 5, render 16, sandbox 9, ui 4, world 5, game 4), glslcheck 25/25, `verify-headless.sh` (HIGH smoke + gallery QC 29/29), MOBILE smoke QC, APK verify, real-device ADB/AuroraPerf verification |

## Honest scope

v0.4.0 is a **shared-orbit multiplayer sandbox**: one shared Vesper world + one shared Vesper Orbit per lobby,
host-authoritative sync for players, props, ships, raiders and orbit kills, ship building from mined resources,
live parked-ship previews, continue/load snapshots and Android orbit touch controls. Not yet: encrypted/authenticated
public relays, a public community server browser, in-orbit station docking interiors, welded contraptions or a full
physics engine, and authored art/audio. Relay join works across networks once `relay.txt` points at a reachable
`tools:relay` instance; LAN and direct play work without one. Desktop screenshots come from software rendering
(llvmpipe); performance numbers come from the Mali-G57 phone. See [docs/ROADMAP.md](docs/ROADMAP.md).

## Documentation
- [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) · [docs/SANDBOX.md](docs/SANDBOX.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/RENDERING.md](docs/RENDERING.md) · [docs/WORLD.md](docs/WORLD.md)
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) · [docs/ROADMAP.md](docs/ROADMAP.md)
- [AGENTS.md](AGENTS.md) · [CHANGELOG.md](CHANGELOG.md) · MIT License
