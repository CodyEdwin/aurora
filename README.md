# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java 21 + LibGDX** game engine with a modern **deferred HDR PBR renderer**, powering
**Starfall: Helios Reach** — a Starfield-inspired **multiplayer sandbox** set on the alien frontier world *Vesper*.
Host a shared world, invite friends with a join code, mine resources, build modular ships and fly them into orbit.

> **v0.8.0 — Procedural Frontier: a seeded, host-authoritative multi-planet universe.**
> - **Seeded universe catalog (`engine:sandbox`):** 3–5 star systems, each with 2–5 planets, moons and an asteroid
>   belt, all derived from the world seed — biome, atmosphere, hazard, gravity/temperature, palette, resource bias
>   and scan/survey dossiers. Vesper/Helios remains the authored starter world.
> - **Star Map (`M`) & grav-drive jumps:** new Grav Drive ship module/kit + `ship_grav.glb` model, GRAV pips gating
>   both charge speed and effective range (12 ly base, +4 ly for a second drive, up to +15% at 4 pips). The Star Map
>   lists systems/planets with scan & survey info, route distance, range, charge, ETA and block reason; PLOT & JUMP
>   sends the host-validated `jump:<system>,<planet>` command. Orbit scenes, planet radius/palette/atmosphere,
>   station/raider mix and chase/cockpit dashboards are destination-aware while Vesper Orbit stays unchanged.
> - **Multi-planet surfaces:** land on procedurally generated frontier worlds (seeded terrain/crater/lake relief,
>   palette/sky/water atmosphere, deterministic gather-node rings with hazard-thinned yields, seeded outcrops,
>   survey beacon and fauna), with planet-scoped outposts/bases and launch back to that planet's orbit.
> - **Asteroid belt mining (`X` / MINE button):** ship Mining Laser fires on shared belt asteroids (260 m range,
>   cooldown/rate limit, 5-hit depletion + 45 s respawn) with cargo hold capacity (10 + 20 per Cargo Bay); ore feeds
>   the crafting inventory; HUD asteroid brackets, mining beam FX and cargo/cooldown readouts.
> - **Outposts v2:** Ore Extractor + Cargo Link structures (27 recipes, Field Fabricator), extractors produce while
>   you are away (host tick + capped 8 h catch-up on load), solar arrays supply 3 power vs 2 per extractor, cargo
>   links route output/buffer into planet storage (60 + 40 per Storage Locker), and `V` collects on the surface.
> - **Still here from v0.1–v0.7:** survival crafting, STARBASE SHIPWORKS (now 9 cards), shared Vesper Orbit co-op
>   raiders, first-person canopy cockpit (`V`), walk-around ship interiors (`F`), docking/boarding/barter/
>   commandeering, multi-crew gunner seats, reactor power allocation (ENG/WPN/SHD/GRAV), and relay/LAN/direct P2P.
> - **Roadmap:** [docs/ROADMAP.md](docs/ROADMAP.md) — next v0.9.0 Paths & Paychecks (credits, backgrounds/traits,
>   contracts, factions, bounty hunter/smuggler/trader/explorer/pirate/colonist paths).
>
> See [docs/SANDBOX.md](docs/SANDBOX.md), [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) and [docs/ROADMAP.md](docs/ROADMAP.md).

![Starfall: Helios Reach — Helios Outpost sandbox with crew HUD](docs/screenshots/game_sandbox.png)

| | |
| --- | --- |
| ![](docs/screenshots/game_title.png) Main menu over the live vista | ![](docs/screenshots/game_host.png) Host lobby with join code & crew |
| ![](docs/screenshots/game_join.png) Join lobby (code + LAN lobbies) | ![](docs/screenshots/game_crafting.png) Field Fabricator recipe chain |
| ![](docs/screenshots/game_shipyard.png) STARBASE SHIPWORKS + live hangar bay | ![](docs/screenshots/game_orbit_cockpit.png) First-person cockpit view |
| ![](docs/screenshots/game_orbit_interior.png) Walk-around pilot deck (v0.7) | ![](docs/screenshots/game_orbit_dock.png) Docked trader panel + offers (v0.7) |
| ![](docs/screenshots/game_orbit_power.png) Reactor power allocation (v0.7) | ![](docs/screenshots/game_orbit.png) Vesper Orbit — built ship & station |
| ![](docs/screenshots/game_star_map.png) Star Map with catalog & route (v0.8) | ![](docs/screenshots/game_jump.png) Grav jump arrival at a frontier world (v0.8) |
| ![](docs/screenshots/game_orbit_mining.png) Asteroid belt mining laser + cargo HUD (v0.8) | ![](docs/screenshots/game_planet_surface.png) Procedural frontier planet surface (v0.8) |
| ![](docs/screenshots/game_outpost_v2.png) Extractor/cargo-link outpost v2 on a volcanic world (v0.8) | ![](docs/screenshots/game_hud.png) On-foot HUD (single-player legacy) |
| ![](docs/screenshots/outpost.png) Helios Outpost vista | ![](docs/screenshots/title.png) Vesper Frontier vista |

All screenshots are real frames rendered by the engine through Mesa llvmpipe at 1280×720 — no mockups. The full
33-image gallery (8 world vistas + legacy gameplay/menus + sandbox/crafting/shipworks/lobbies/orbit/cockpit/interior/dock/power + v0.8 star map/jump/mining/frontier surface/outpost v2) lives in `docs/screenshots/`.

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
| Main menu | `W/S` or mouse hover + `Enter`/click; touch supported; CONTINUE SANDBOX applies outpost catch-up from save age |
| On foot (sandbox) | `WASD` move · mouse look · `LMB` fire · `RMB` ADS · `R` reload · `F` charged shot · `E` interact/gather/launch · `Space` jump · `X` dash · `Shift` sprint · `Q` scanner · `V` collect outpost storage · `Tab` inventory |
| Sandbox survival | `E` gather at glowing nodes (planet-specific ring) · `C` Field Fabricator (craft + place Extractor/Cargo Link/etc.) · `B` STARBASE SHIPWORKS · `V` collect base storage · `G` toolgun · `Enter` chat · `Esc` pause menu |
| Field Fabricator | `W/S` select recipe · `A/D` / `Tab` switch tab · `Enter` / click CRAFT · `P` / click PLACE structure · `C`/`Esc` close |
| STARBASE SHIPWORKS | `W/S` select system · `1-9` jump to system (includes GRAV DRIVE) · `Enter` / click INSTALL · `C` open crafting · `B`/`Esc` close |
| Vesper / Frontier Orbit | mouse steer · `W/S` throttle · `A/D` roll · `Shift` boost · `LMB` pulse cannons · `X` / touch MINE ship mining laser at belt asteroids · `M` / tappable STAR MAP (systems, planets, scan/survey, route, PLOT & JUMP) · `V` toggle first-person cockpit / chase view · `F` leave/return to pilot seat (walk interiors) · `E` dock at beacon / open ship dock panel / land on current planet · `1-4` select reactor channel · `Tab` cycle · `[`/`]` or `Left/Right` adjust pips · dock panel `B` board/come aboard, `T` trade, `C` commandeer, `I` invite crew, `L` leave ship · `Esc` return to surface (Android: stick + FIRE/BOOST/DOCK/THR ±/ROLL + MINE buttons, tappable CHASE/COCKPIT, INTERIOR, STAR MAP buttons) |
| Pause menu | Resume / `GRAPHICS: <preset>` live cycle (`Enter`/click, `Left/Right`) / Save snapshot / Quit to title |
| Lobbies | Host: `C` creative↔survival · `R` new code · `L` load `saves/sandbox_slot1.txt` · `Enter` start · `Esc` back. Join: type code, `W/S` LAN list, `Enter` join. Direct: `Tab` field, `Enter` connect |

Android touch: the on-foot stick/buttons auto-appear for fingers, with CRAFT, SHIPWORKS and COLLECT buttons top-left;
the Field Fabricator and STARBASE SHIPWORKS screens are fully tappable; in orbit the flight overlay (left stick +
FIRE, BOOST, DOCK, THR ±, ROLL L/R, MINE) is shown by default plus tappable CHASE/COCKPIT, INTERIOR and STAR MAP
buttons. Hardware keyboard + mouse remain primary.

## What is implemented

| Area | Delivered |
| --- | --- |
| **Renderer** | Deferred HDR PBR pipeline (RGBA16F G-buffer + depth, CSM shadows with cascade-count support, GGX PBR with sun + point/spot lights, IBL baked from the analytic sky, SSAO + blur, bloom, GPU auto-exposure or fixed space exposure, sun shafts, ACES + grade, FXAA), analytic sky with clouds/stars/ringed gas giant, water, soft particles, GPU skinning, instanced wind grass, forward viewmodel; 25/25 shaders compile for GLES 3.0 (`tools/glslcheck`); `OrbitScene` deep-space palette, planet Vesper, 9 ship module GLBs |
| **Performance** | `MOBILE/LOW/MEDIUM/HIGH/ULTRA` presets, `PerformanceGovernor` adaptive resolution, material-merged model primitives (Sentinel 51→7), distance-gated enemy LOS, frustum/shadow caster culling, nearest-first fast terrain chunk builds; on-device MOBILE 44–54 fps / ULTRA adaptive (~24–30 fps) on a Mali-G57 moto g play 2026; `AuroraPerf` logcat telemetry |
| **On foot (legacy + sandbox)** | `PlayerController`, VK-7 rifle, Sentinels/Wisps, mining cutter, interactions, RPG stats/inventory/quests/save (legacy quest scripts), procedural audio (27 SFX), HUD/menus from v0.2.x; in sandbox the HUD switches to `SandboxHud` |
| **Multiplayer (`engine:net`, `tools:relay`)** | Netty 4.1 packet framing, `SF-XXXX-XXXX` lobby codes, `NetHost`/`NetClient` (direct TCP + relay), `RelayServer` rendezvous forwarding (no port forwarding), UDP LAN discovery, roster/snapshot/state/commands/chat, host-authoritative shared orbit (raider sync + remote ships), capacity & wrong-code rejection; real-socket loopback + relay e2e tests |
| **Survival crafting (`engine:sandbox`)** | `Item` (33 items incl. Grav Drive Kit, Ore Extractor, Cargo Link), `Recipe` (27 recipes: SURVIVAL → COMPONENTS → SHIP KITS → STRUCTURES with prerequisites + Field Fabricator station), `GatherNode` (21-node Vesper ring + deterministic per-planet rings, 20 s respawn), `StructureType` (Fabricator, Storage Locker, Solar Array, Habitat Pod, Starbase Core, Ore Extractor, Cargo Link); `SandboxWorld` inventories, crafted history, planet-scoped structures, gather cooldowns, host-validated `gather:/craft:/install:/place:/collect` commands, auto-layout `installModule`, `stepGather`, `stepOutposts`/`catchUpOutposts`, backward-compatible snapshots, `prepareForHost` |
| **Procedural Frontier (`engine:sandbox`, `engine:world`, `game`, `engine:ui`)** | `Universe`/`StarSystem`/`Planet` seeded catalog (3–5 systems, 2–5 planets + moons + asteroid belt, biome/atmosphere/hazard/palette/resource/scan/survey), `jump:` route validation + travel time, `ShipModule.GRAV`/`GRAV_DRIVE_KIT` + `ship_grav.glb` + `ShipPower.gravRangeMult`, `StarMapScreen` overlay + `OrbitHud` STAR MAP button/destination/cargo/jump lines, destination-aware `OrbitSimulation`/`OrbitScene`, `TerrainProfile` + frontier `TerrainField`/`WorldLayout`/`SurfaceScene`/`SurfaceSession.loadPlanet`, shared-belt `mine:` laser/cargo/depletion, extractor solar/cargo-link production + 8 h catch-up |
| **Living Ship (`game`, `engine:sandbox`, `engine:ui`, `engine:gameplay`)** | `ShipInteriorLayout` rooms/doorways/walls/consoles/windows/flavour derived from the blueprint + `InteriorWalker` collision walker; `InteriorScene` hull-panel deck with window cut-outs (space visible outside), stations, crew avatars and accent lights; `OrbitSession` interior mode (chase/cockpit, coasting ship, F toggle), dock panel (player ships + NPC traders/raiders, board/come aboard/invite/trade/commandeer/leave), gunner seat + host-validated volleys, active-ship relaunch on commandeer; `ShipPower` ENG/WPN/SHD/GRAV allocation with identity default + grav charge; `TradeOffer` barter; `NpcShip` traders/raiders; snapshot `A\|/W\|/N\|` rows (legacy compatible) and host-validated commands; `OrbitHud` power widget, dock panel, interior overlay, crew manifest |
| **Cockpit view (`game`, `engine:ui`, `tools:assetgen`)** | `UiGen` procedural 1600x720 RGBA canopy frame + instrument wells (`cockpit_frame.png`), `Content.uiTexture`, `OrbitScene` hide-local-hull flag, `OrbitHud.renderCockpit` live gauges/radar/brackets/warnings/view button, `OrbitSession` cockpit camera (seat offset, damping, FOV kick, shake/bob) + remembered `V` toggle, Android tappable view button, `orbit_cockpit` harness shot |
| **Crafting UI, Shipworks & Orbit (`game`)** | `CraftingScreen` (FIELD FABRICATOR tabs/cards/detail/CRAFT/PLACE) with `StarfallGame` state `CRAFTING`, E-gather interaction + HUD prompt/markers/SUPPLIES, Android CRAFT/SHIPWORKS/COLLECT buttons; `ShipyardScreen` rewritten as simple **STARBASE SHIPWORKS** (9 system cards incl. v0.8 Grav Drive, flavour/effects/kit have-need, INSTALL, live HANGAR VIEW bay, FLIGHT READY header, locked onboarding); structures + gather nodes rendered in `SurfaceSession.populateSandbox`; `OrbitScene`/`OrbitSession`/`OrbitHud`/`OrbitSimulation` shared orbit; parked ships hover above the pad |
| **UI (`engine:ui`)** | `SandboxScreens` (main menu with CONTINUE SANDBOX, host/join/direct lobbies with host `L` load), new `CraftingScreen`, rewritten `ShipyardScreen` (9 system cards + bay geometry helpers), `StarMapScreen` (v0.8 catalog/route modal), `SandboxHud` (roster, code, chat, SUPPLIES, gather prompt/markers per planet, COLLECT button, outpost summary, toolgun, remote tags), `OrbitHud` (+ remote name tags, `drawTouch` with MINE, STAR MAP button, destination/cargo/jump lines, mining/dock/power overlays), plus v0.2 HUD/screens and on-foot touch overlay |
| **Android** | GLES 3.0, 60 fps cap, MOBILE default, edge-to-edge cutout on Android 16, captured mouse look/buttons + absolute-hover fallback, Back handling, wakelock, audio, on-foot + orbit touch overlays (incl. MINE/STAR MAP/COLLECT); APK `versionName 0.8.0` `versionCode 9` |
| **Assets** | 100% procedural via `tools:assetgen`: 15 seamless PBR material sets (regolith tile V-seam fixed in v0.4.0, guarded by `TextureGenSeamTest`), 33 GLB models (22 world/ship + 10 shipyard modules incl. `ship_grav` + planet_vesper), grass card, font atlases |
| **Verification** | 147 JUnit tests (core 17, assets 5, assetgen 2, audio 2, gameplay 36 incl. 12 orbit incl. destination parameterization, 5 orbit touch, 3 power/interior, net 5, physics 5, render 16, sandbox 32 incl. Universe/Frontier world/outpost/mining, ui 11 incl. StarMap geometry, world 8 incl. frontier terrain, game 8 incl. relay living-ship + Frontier relay e2e), glslcheck 25/25, `verify-headless.sh` (HIGH smoke + 33-image gallery QC), MOBILE QC, APK verify, real-device ADB/AuroraPerf verification |

## Honest scope

v0.8.0 adds the **Procedural Frontier** on top of the v0.7 Living Ship and v0.5 survival foundation: seeded catalogs of
star systems/planets/moons/belts, a Star Map with scan/survey dossiers and host-validated grav jumps gated by the new
Grav Drive module and GRAV power pips, destination-aware orbit scenes/dashboards, procedurally generated frontier
surfaces with planet-scoped outposts and hazard-thinned gathering, shared asteroid-belt mining with cargo capacity,
and extractor/cargo-link outposts that keep producing while away with capped catch-up on load. Known limits (recorded
in [docs/ROADMAP.md](docs/ROADMAP.md)): moons are listed in the Star Map dossier but are not selectable jump targets
yet; frontier terrain reuses the four Vesper PBR splat textures tinted by biome palette rather than new texture sets;
extractors always produce the planet's primary raw resource (no per-rig choice or multi-hop cargo networks); offline
catch-up uses save-file age on CONTINUE/host-lobby load (snapshots stay timestamp-free for deterministic round-trips);
credits, factions, contracts, backgrounds/traits and paths remain v0.9.0. Previously deferred v0.7 items also remain:
container/loot UI, station collision props, fleet-switch UI, NPC traffic AI, encrypted relay traffic. Desktop
screenshots come from software rendering (llvmpipe); performance numbers come from the Mali-G57 phone.

## Documentation
- [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) · [docs/SANDBOX.md](docs/SANDBOX.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/RENDERING.md](docs/RENDERING.md) · [docs/WORLD.md](docs/WORLD.md)
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) · [docs/ROADMAP.md](docs/ROADMAP.md)
- [AGENTS.md](AGENTS.md) · [CHANGELOG.md](CHANGELOG.md) · MIT License
