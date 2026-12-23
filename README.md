# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java 21 + LibGDX** game engine with a modern **deferred HDR PBR renderer**, powering
**Starfall: Helios Reach** — a Starfield-inspired **multiplayer sandbox** set on the alien frontier world *Vesper*.
Host a shared world, invite friends with a join code, mine resources, build modular ships and fly them into orbit.

> **v0.7.0 — Living Ship: walk the deck, dock and board, crew a gunner seat and route reactor power.**
> - **Walk-around ship interiors (`F` or the top-right INTERIOR button):** leave the pilot seat in orbit from chase or
>   cockpit view and walk a first-person interior generated from your installed modules — pilot deck with canopy
>   window, engineering bay with reactor and engine bus, crew cabin with bunks and porthole, cargo hold when a Cargo
>   Bay is fitted. Hull-panel walls have real door and window cut-outs so Vesper, the relay station, asteroids and
>   ships drift past outside while your ship coasts hands-off; consoles glow, crew avatars stand aboard and the
>   ABOARD manifest shows every player's role. Sit back down to fly.
> - **Docking, boarding, trading & commandeering:** approach another player's orbiting ship or an NPC trader/raider
>   and press `E` to open the dock panel — COME ABOARD / BOARD, barter with traders through five deterministic
>   offers, invite a nearby pilot to crew your ship, or disable a raider with cannons and COMMANDEER it into a twin-
>   cannon Corsair Skiff. Crew walk the boarded deck; the owner stays pilot and can promote a passenger to gunner,
>   whose turret volleys are host-validated for range, aim cone and cooldown.
> - **Starfield-style reactor power:** split reactor pips across **ENG / WPN / SHD / GRAV** (`1-4` select,
>   `Tab` cycle, `[`/`]` or `Left/Right` adjust, or tap the `-`/`+` buttons) with live readouts in both chase and
>   cockpit dashboards; ENG drives speed/boost, WPN gates weapons and fire rate/damage, SHD scales capacity/regen,
>   and GRAV charges jump readiness. Balanced 2/2/2/2 is the identity default so existing flight balance is unchanged;
>   extra reactors add reserve pips and allocations replicate host-authoritatively.
> - **Still here from v0.6/v0.5:** first-person canopy cockpit (`V`), survival crafting from 21 gather nodes and 24
>   recipes, starbases, STARBASE SHIPWORKS ship assembly, shared Vesper Orbit with co-op raiders, peer-to-peer
>   direct/LAN/relay multiplayer and Android touch controls.
> - **Roadmap:** [docs/ROADMAP.md](docs/ROADMAP.md) — v0.8.0 Procedural Frontier (seeded star systems, grav jumps,
>   multi-planet landings, asteroid mining, extractor outposts), v0.9.0 Paths & Paychecks (credits, backgrounds/traits,
>   bounty hunter, smuggler contraband + scans, trader, explorer, factions).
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
| ![](docs/screenshots/game_orbit_combat.png) Raider encounter with HUD | ![](docs/screenshots/game_hud.png) On-foot HUD (single-player legacy) |
| ![](docs/screenshots/outpost.png) Helios Outpost vista | ![](docs/screenshots/title.png) Vesper Frontier vista |

All screenshots are real frames rendered by the engine through Mesa llvmpipe at 1280×720 — no mockups. The full
28-image gallery (8 world vistas + legacy gameplay/menus + sandbox/crafting/shipworks/lobbies/orbit/cockpit/interior/dock/power) lives in `docs/screenshots/`.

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
| Vesper Orbit | mouse steer · `W/S` throttle · `A/D` roll · `Shift` boost · `LMB` pulse cannons · `V` toggle first-person cockpit / chase view · `F` leave/return to pilot seat (walk interiors) · `E` dock at beacon / open ship dock panel · `1-4` select reactor channel · `Tab` cycle · `[`/`]` or `Left/Right` adjust pips · dock panel `B` board/come aboard, `T` trade, `C` commandeer, `I` invite crew, `L` leave ship · `Esc` return to surface (Android: stick + FIRE/BOOST/DOCK/THR ±/ROLL buttons, tappable CHASE/COCKPIT + INTERIOR buttons, tap power ± / dock rows, interior stick walk + drag look) |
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
| **Living Ship (`game`, `engine:sandbox`, `engine:ui`, `engine:gameplay`)** | `ShipInteriorLayout` rooms/doorways/walls/consoles/windows/flavour derived from the blueprint + `InteriorWalker` collision walker; `InteriorScene` hull-panel deck with window cut-outs (space visible outside), stations, crew avatars and accent lights; `OrbitSession` interior mode (chase/cockpit, coasting ship, F toggle), dock panel (player ships + NPC traders/raiders, board/come aboard/invite/trade/commandeer/leave), gunner seat + host-validated volleys, active-ship relaunch on commandeer; `ShipPower` ENG/WPN/SHD/GRAV allocation with identity default + grav charge; `TradeOffer` barter; `NpcShip` traders/raiders; snapshot `A\|/W\|/N\|` rows (legacy compatible) and host-validated commands; `OrbitHud` power widget, dock panel, interior overlay, crew manifest |
| **Cockpit view (`game`, `engine:ui`, `tools:assetgen`)** | `UiGen` procedural 1600x720 RGBA canopy frame + instrument wells (`cockpit_frame.png`), `Content.uiTexture`, `OrbitScene` hide-local-hull flag, `OrbitHud.renderCockpit` live gauges/radar/brackets/warnings/view button, `OrbitSession` cockpit camera (seat offset, damping, FOV kick, shake/bob) + remembered `V` toggle, Android tappable view button, `orbit_cockpit` harness shot |
| **Crafting UI, Shipworks & Orbit (`game`)** | `CraftingScreen` (FIELD FABRICATOR tabs/cards/detail/CRAFT/PLACE) with `StarfallGame` state `CRAFTING`, E-gather interaction + HUD prompt/markers/SUPPLIES, Android CRAFT/SHIPWORKS buttons; `ShipyardScreen` rewritten as simple **STARBASE SHIPWORKS** (8 system cards, flavour/effects/kit have-need, INSTALL, live HANGAR VIEW bay, FLIGHT READY header, locked onboarding); structures + gather nodes rendered in `SurfaceSession.populateSandbox`; `OrbitScene`/`OrbitSession`/`OrbitHud`/`OrbitSimulation` shared orbit; parked ships hover above the pad |
| **UI (`engine:ui`)** | `SandboxScreens` (main menu with CONTINUE SANDBOX, host/join/direct lobbies with host `L` load), new `CraftingScreen`, rewritten `ShipyardScreen` (+ bay geometry helpers), `SandboxHud` (roster, code, chat, SUPPLIES, gather prompt/markers/on-foot buttons, toolgun, remote tags), `OrbitHud` (+ remote name tags, `drawTouch`), plus v0.2 HUD/screens and on-foot touch overlay |
| **Android** | GLES 3.0, 60 fps cap, MOBILE default, edge-to-edge cutout on Android 16, captured mouse look/buttons + absolute-hover fallback, Back handling, wakelock, audio, on-foot + orbit touch overlays; APK `versionName 0.7.0` `versionCode 8` |
| **Assets** | 100% procedural via `tools:assetgen`: 15 seamless PBR material sets (regolith tile V-seam fixed in v0.4.0, guarded by `TextureGenSeamTest`), 32 GLB models (22 world/ship + 9 shipyard modules + planet_vesper), grass card, font atlases |
| **Verification** | 130 JUnit tests (core 17, assets 5, assetgen 2, audio 2, gameplay 34 incl. 10 orbit + 5 orbit touch + 3 power/interior, net 5, physics 5, render 16, sandbox 24 incl. 5 crafting + 3 interior + 3 power + 4 living-ship world, ui 9, world 5, game 6 incl. relay living-ship e2e), glslcheck 25/25, `verify-headless.sh` (HIGH smoke + gallery QC 35/35), MOBILE QC 8/8, APK verify, real-device ADB/AuroraPerf verification |

## Honest scope

v0.7.0 adds the **Living Ship** on top of the v0.6 cockpit and v0.5 survival foundation: walk-around ship interiors
with collision and real windows onto orbiting space, docking panels for player and NPC ships, boarding/crewing with a
host-validated gunner seat, deterministic trader barter, raider capture + commandeering into a new active ship, and
Starfield-style reactor power allocation across ENG/WPN/SHD/GRAV in both chase and cockpit dashboards. Known limits
(see [docs/ROADMAP.md](docs/ROADMAP.md)): GRAV pips only charge jump readiness — actual star-system jumps, the star map
and planet landings are v0.8.0; trading is barter without credits (v0.9.0); interiors collide with walls/doorways only
(stations are props, no container UI yet); NPC traders/raiders patrol deterministically without full traffic AI;
commandeering switches your active ship and leaves the previous hull coasting with no fleet-switch UI yet; relay
traffic is still unencrypted. Still ahead: procedural frontier (v0.8.0) and Starfield-style paths with credits,
factions, bounties, smuggling scans and contracts (v0.9.0). Relay join works across networks once `relay.txt` points at a reachable `tools:relay` instance (peer-to-peer
style hosting, no central server required); LAN and direct play work without one. Desktop screenshots come from
software rendering (llvmpipe); performance numbers come from the Mali-G57 phone.

## Documentation
- [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) · [docs/SANDBOX.md](docs/SANDBOX.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/RENDERING.md](docs/RENDERING.md) · [docs/WORLD.md](docs/WORLD.md)
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) · [docs/ROADMAP.md](docs/ROADMAP.md)
- [AGENTS.md](AGENTS.md) · [CHANGELOG.md](CHANGELOG.md) · MIT License
