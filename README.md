# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java 21 + LibGDX** game engine with a modern **deferred HDR PBR renderer**, powering
**Starfall: Helios Reach** — a Starfield-inspired **multiplayer sandbox** set on the alien frontier world *Vesper*.
Host a shared world, invite friends with a join code, mine resources, build modular ships and fly them into orbit.

> **v1.0.0 — A Living Universe: Field Guide onboarding, fleet switching, landable moons and interior loot.**
> - **Field Guide / First Flight (`FieldGuide`, `FieldGuideScreen`):** one place that teaches the whole journey.
>   Four chapters and 13 ordered steps run from choosing a background, gathering and placing a Field Fabricator,
>   through ship assembly, launch, asteroid mining, grav jumps and surveying, to trading, contracts, commandeering a
>   raider and hiring crew/upgrading an outpost. Every completion test is derived from real host-authoritative
>   `SandboxWorld` state (lifetime action counters in an optional `V|` snapshot row, legacy saves derive defaults).
>   Open the overlay with `F1` or the tappable **GUIDE [F1]** button on foot and in orbit: chapter checklist with
>   completion boxes and counts, progress bar, selected-objective card (title, wrapped hint, key chip) and a
>   12-row controls cheat-sheet — keyboard, mouse and touch share one geometry model tested at 1280×720,
>   1604×720 and 1920×1080.
> - **Next-objective HUD + completion toast:** `SandboxHud` and `OrbitHud` show a compact top-centre next-objective
>   card (title, step count, key hint) fed from host state, never overlapping existing HUD controls. Completing a
>   step in play raises a transient "FIELD GUIDE: …" banner (final step: "FIRST FLIGHT COMPLETE").
> - **Fleet roster & switching:** `SandboxWorld.ownedShips`, `switchShipBlockReason`, `switchShip` and the
>   host-validated `ship:<id>` command let you switch between every hull you own. In orbit the selected hull
>   relaunches beside your current ship while the old hull stays parked; on foot it becomes the hull STARBASE
>   SHIPWORKS outfits, the pad launches and orbit flies. The `CareerScreen` gains a sixth **FLEET** tab with an
>   active marker, state/module summary, stats card, cannot-switch reason and a SWITCH VESSEL action (keyboard,
>   mouse and touch), replicated through existing `A|`/`S|` rows.
> - **Landable moons:** the Star Map now nests every moon under its parent planet as its own selectable destination
>   (before the asteroid belt), with dossiers, low-gravity/landable copy and host-validated moon jumps. Moons use
>   their seeded surface profiles, hazard-thinned gather rings and planet/moon-scoped outposts — the v0.8 deferral
>   is closed. Rows compact automatically for systems with many bodies.
> - **Searchable interior loot:** deterministic containers in ship interiors — Pilot's Case, Crew Locker, Cargo
>   Crate and Engineering Toolbox (only when the room exists) — with contents seeded by blueprint name, ship id and
>   container kind. Walk up, press `E`/INTERACT or tap the prompt to search: the host validates aboard/interior/reach
>   and single use via `loot:<containerId>`, grants the items once and marks the container empty. Unopened
>   containers glow in their room accent, opened ones dim; looted ids replicate in `LocalState` and persist in an
>   optional `L|` snapshot row (legacy saves load with everything unopened).
> - **Everything from v0.1–v0.9 is still here:** survival crafting (38 items, 32 recipes, 11 ship modules), STARBASE
>   SHIPWORKS, procedural frontier universe (3–5 systems with planets, moons, belts), grav jumps, asteroid mining,
>   outposts v2, first-person cockpit (`V`), walk-around interiors (`F`), docking/boarding/barter/commandeering,
>   multi-crew gunner seats, reactor power allocation, backgrounds/traits, credits & market, contract boards,
>   factions & questlines, contraband scans + Shielded Cargo Hold, crew stations, use-based skills and colonist
>   outpost tiers, plus relay/LAN/direct P2P host-authoritative multiplayer.
> - **By the numbers:** 187 JUnit tests, 25/25 GLES shader checks, 44-image deterministic gallery, version 1.0.1 /
>   versionCode 12.
> - **v1.0.1 touch patch:** on-foot touch look direction fixed (drag up = look up), on-foot touch stick/buttons visible
>   from the first frame on Android (sandbox HUD draws the shared overlay), all multi-touch pointers forwarded, the
>   on-screen `II` pause button works, Android Back stays in-game, the sandbox HUD rearranges around the touch
>   controls, Career / Field Fabricator / STARBASE SHIPWORKS gained tappable CLOSE buttons, the main menu hit-test now
>   matches the visible left-column buttons (all six rows tappable), touching the screen no longer counts as holding
>   the mouse trigger (stuck VK-7 fire fixed), the pause menu gained a persisted LOOK SENSITIVITY setting
>   (0.5x–2.0x), and the engine version label is correct. See CHANGELOG.md.
> - **Roadmap:** [docs/ROADMAP.md](docs/ROADMAP.md) — v1.0.0 A Living Universe shipped; community & polish horizon
>   (relay server browser, room passwords/TLS, snapshot deltas, authored assets, TAA, clustered lights, ASTC, moddable
>   data files, per-rig extractor selection, NPC traffic AI) is recorded under "What v1.0.0 is" and v1.0.0+.
>
> See [docs/SANDBOX.md](docs/SANDBOX.md), [docs/GAMEPLAY.md](docs/GAMEPLAY.md), [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) and [docs/ROADMAP.md](docs/ROADMAP.md).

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
| ![](docs/screenshots/game_outpost_v2.png) Extractor/cargo-link outpost v2 on a volcanic world (v0.8) | ![](docs/screenshots/game_colonist_outpost.png) Tier-2 colonist outpost with Engineer crew (v0.9) |
| ![](docs/screenshots/game_background_select.png) Choose your background at start selection (v0.9) | ![](docs/screenshots/game_career.png) Contract board, progress & rewards (v0.9) |
| ![](docs/screenshots/game_career_skills.png) Faction reputation, questlines & use-based skills (v0.9) | ![](docs/screenshots/game_crew.png) Crew roster, stations & hiring (v0.9) |
| ![](docs/screenshots/game_market.png) Outpost market — buy low, sell high, fence (v0.9) | ![](docs/screenshots/game_contraband_scan.png) Checkpoint scan caught contraband (v0.9) |
| ![](docs/screenshots/game_field_guide.png) Field Guide — chapters, objectives & controls cheat-sheet (v1.0) | ![](docs/screenshots/game_fleet.png) FLEET tab — owned hulls & host-validated switching (v1.0) |
| ![](docs/screenshots/game_interior_loot.png) Cargo hold loot container + search prompt (v1.0) | ![](docs/screenshots/game_star_map_moon.png) Star Map with a landable moon destination (v1.0) |
| ![](docs/screenshots/game_hud.png) On-foot HUD (single-player legacy) | ![](docs/screenshots/outpost.png) Helios Outpost vista |

All screenshots are real frames rendered by the engine through Mesa llvmpipe at 1280×720 — no mockups. The full
44-image gallery (8 world vistas + legacy gameplay/menus + sandbox/crafting/shipworks/lobbies/orbit/cockpit/interior/dock/power + v0.8 star map/jump/mining/frontier surface/outpost v2 + v0.9 background select/career/skills/crew/market/contraband scan/colonist outpost + v1.0 field guide/fleet/interior loot/moon star map) lives in `docs/screenshots/`.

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
| On foot (sandbox) | `WASD` move · mouse look · `LMB` fire · `RMB` ADS · `R` reload · `F` charged shot · `E` interact/gather/launch · `Space` jump · `X` dash · `Shift` sprint · `Q` scanner · `V` collect outpost storage · `Tab` inventory · `F1` Field Guide |
| Sandbox survival | `E` gather at glowing nodes (planet-specific ring) · `C` Field Fabricator (craft + place Extractor/Cargo Link/etc.) · `B` STARBASE SHIPWORKS · `V` collect base storage · `G` toolgun · `K` Career/contracts · `N` Crew · `T` Market · `J` Factions & skills · `U` Background · `F1` Field Guide (Android: CRAFT / SHIPWORKS / COLLECT / CAREER / GUIDE buttons top-left) · `Enter` chat · `Esc` pause menu |
| Career overlay | `A/D` / `Tab` / click tabs · `W/S` / click rows · `Enter` primary action (choose path / accept / claim / hire / sell or fence / switch hull on FLEET) · Contracts: `R` abandon, `Z` survey, `B` surface bounty, `O` upgrade outpost, `P` checkpoint · Crew: `0-4` assign station, `F` fire · Market: `B` buy 1, `Enter` sell 1, `F` fence 1, `Y` sell survey data · Fleet: select a hull + `Enter` / click SWITCH VESSEL · `Esc` close |
| Field Guide overlay | `F1` / GUIDE button opens from on-foot sandbox or orbit · `W/S` or click a step · `Home`/`End` jump to first/last · `Enter` jump to current objective · `F1`/`Esc` or CLOSE closes |
| Field Fabricator | `W/S` select recipe · `A/D` / `Tab` switch tab · `Enter` / click CRAFT · `P` / click PLACE structure · `C`/`Esc` close |
| STARBASE SHIPWORKS | `W/S` select system · `1-9`/`0` jump to system (includes SHIELDED CARGO) · `Enter` / click INSTALL · `C` open crafting · `B`/`Esc` close |
| Vesper / Frontier Orbit | mouse steer · `W/S` throttle · `A/D` roll · `Shift` boost · `LMB` pulse cannons · `X` / touch MINE ship mining laser at belt asteroids · `M` / tappable STAR MAP (systems, planets & moons, scan/survey, route, PLOT & JUMP) · `V` toggle first-person cockpit / chase view · `F` leave/return to pilot seat (walk interiors) · in the interior walk to a glowing container and press `E` / tap the prompt to search it · `E` dock at beacon / open ship dock panel / land on current planet · `1-4` select reactor channel · `Tab` cycle · `[`/`]` or `Left/Right` adjust pips · dock panel `B` board/come aboard, `T` trade, `C` commandeer, `I` invite crew, `L` leave ship · `Esc` return to surface · `F1` Field Guide · `K/N/T/J/U` open Career overlay (FLEET tab switches owned hulls) (Android: stick + FIRE/BOOST/DOCK/THR ±/ROLL + MINE buttons, tappable CHASE/COCKPIT, INTERIOR, STAR MAP, CAREER, GUIDE buttons) |
| Pause menu | Resume / `GRAPHICS: <preset>` live cycle / `LOOK SENSITIVITY: <0.5x–2.0x>` (`Enter`/click cycles, `Left/Right` steps) / Save snapshot / Quit to title · Android: `II` button or Back opens it |
| Lobbies | Host: `C` creative↔survival · `R` new code · `L` load `saves/sandbox_slot1.txt` · `Enter` start · `Esc` back. Join: type code, `W/S` LAN list, `Enter` join. Direct: `Tab` field, `Enter` connect |

Android touch: the on-foot overlay is visible from the start — left floating stick, drag the right side to look (drag
up = look up), FIRE / ADS / JUMP / RELOAD / DASH / USE / SCAN buttons and the II pause button top-right — plus CRAFT,
SHIPWORKS, COLLECT, CAREER and GUIDE buttons top-left. Career, Field Fabricator, STARBASE SHIPWORKS, STAR MAP and FIELD
GUIDE all have tappable CLOSE buttons; Android Back is caught and behaves like Esc (pause/close/back). In orbit the
flight overlay (left stick + FIRE, BOOST, DOCK, THR ±, ROLL L/R, MINE) is shown by default plus tappable
CHASE/COCKPIT, INTERIOR, STAR MAP, CAREER and GUIDE buttons. Hardware keyboard + mouse remain primary.

## What is implemented

| Area | Delivered |
| --- | --- |
| **Renderer** | Deferred HDR PBR pipeline (RGBA16F G-buffer + depth, CSM shadows with cascade-count support, GGX PBR with sun + point/spot lights, IBL baked from the analytic sky, SSAO + blur, bloom, GPU auto-exposure or fixed space exposure, sun shafts, ACES + grade, FXAA), analytic sky with clouds/stars/ringed gas giant, water, soft particles, GPU skinning, instanced wind grass, forward viewmodel; 25/25 shaders compile for GLES 3.0 (`tools/glslcheck`); `OrbitScene` deep-space palette, planet Vesper, 9 ship module GLBs |
| **Performance** | `MOBILE/LOW/MEDIUM/HIGH/ULTRA` presets, `PerformanceGovernor` adaptive resolution, material-merged model primitives (Sentinel 51→7), distance-gated enemy LOS, frustum/shadow caster culling, nearest-first fast terrain chunk builds; on-device MOBILE 44–54 fps / ULTRA adaptive (~24–30 fps) on a Mali-G57 moto g play 2026; `AuroraPerf` logcat telemetry |
| **On foot (legacy + sandbox)** | `PlayerController`, VK-7 rifle, Sentinels/Wisps, mining cutter, interactions, RPG stats/inventory/quests/save (legacy quest scripts), procedural audio (27 SFX), HUD/menus from v0.2.x; in sandbox the HUD switches to `SandboxHud` |
| **Multiplayer (`engine:net`, `tools:relay`)** | Netty 4.1 packet framing, `SF-XXXX-XXXX` lobby codes, `NetHost`/`NetClient` (direct TCP + relay), `RelayServer` rendezvous forwarding (no port forwarding), UDP LAN discovery, roster/snapshot/state/commands/chat, host-authoritative shared orbit (raider sync + remote ships), capacity & wrong-code rejection; real-socket loopback + relay e2e tests |
| **Paths & Paychecks (`engine:sandbox`, `engine:ui`, `game`)** | `Background` (6 origins + traits), `Skill` (use-based XP/ranks 0–4), `Faction` (3 factions, tiers, standing price favour, milestones/outcomes), `CareerState` (credits, rep, skills, active contracts, crew, survey data, scan outcome), `Contract`/`ContractType`/`ContractBoard` (6 archetypes, deterministic 10-min rotation), `Market` (per-location seeded price factors, buy/sell/fence/survey prices), `CrewMember`/`CrewStation`/`CrewMarket` (rotating recruits, 4 stations, wages); `SandboxWorld` host-validated commands (`background:`, `buy:`, `sell:`, `fence:`, `sellsurvey:`, `survey`, `checkpoint`, `contract:accept/abandon/claim`, `hire:`, `fire:`, `assign:`, `upgradebase`, `raid:`, `huntbounty`) + `stepCareer` clock; `ShipModule.SHIELD_CARGO`/`SHIELD_CARGO_KIT`/`ship_shield_cargo.glb`; optional snapshot rows `time=`, `E\|/F\|/Y\|/Q\|/H\|` + `B\|` tier/owner columns; `CareerScreen` 5-tab overlay + HUD lines + scan banner |
| **Survival crafting (`engine:sandbox`)** | `Item` (38 items incl. Shielded Cargo Hold Kit, Reactor Coolant, Med Vials, Glow Spice, Uncut Stims), `Recipe` (32 recipes, five tabs: SURVIVAL → COMPONENTS → SHIP KITS → GOODS → STRUCTURES with prerequisites + Field Fabricator station), `GatherNode` (21-node Vesper ring + deterministic per-planet rings, 20 s respawn), `StructureType` (Fabricator, Storage Locker, Solar Array, Habitat Pod, Starbase Core, Ore Extractor, Cargo Link); `SandboxWorld` inventories, crafted history, planet-scoped structures, gather cooldowns, host-validated `gather:/craft:/install:/place:/collect` commands, auto-layout `installModule`, `stepGather`, `stepOutposts`/`catchUpOutposts`, backward-compatible snapshots, `prepareForHost` |
| **Procedural Frontier (`engine:sandbox`, `engine:world`, `game`, `engine:ui`)** | `Universe`/`StarSystem`/`Planet` seeded catalog (3–5 systems, 2–5 planets + moons + asteroid belt, biome/atmosphere/hazard/palette/resource/scan/survey), `jump:` route validation + travel time, `ShipModule.GRAV`/`GRAV_DRIVE_KIT` + `ship_grav.glb` + `ShipPower.gravRangeMult`, `StarMapScreen` overlay + `OrbitHud` STAR MAP button/destination/cargo/jump lines, destination-aware `OrbitSimulation`/`OrbitScene`, `TerrainProfile` + frontier `TerrainField`/`WorldLayout`/`SurfaceScene`/`SurfaceSession.loadPlanet`, shared-belt `mine:` laser/cargo/depletion, extractor solar/cargo-link production + 8 h catch-up |
| **Living Ship (`game`, `engine:sandbox`, `engine:ui`, `engine:gameplay`)** | `ShipInteriorLayout` rooms/doorways/walls/consoles/windows/flavour derived from the blueprint + `InteriorWalker` collision walker; `InteriorScene` hull-panel deck with window cut-outs (space visible outside), stations, crew avatars and accent lights; `OrbitSession` interior mode (chase/cockpit, coasting ship, F toggle), dock panel (player ships + NPC traders/raiders, board/come aboard/invite/trade/commandeer/leave), gunner seat + host-validated volleys, active-ship relaunch on commandeer; `ShipPower` ENG/WPN/SHD/GRAV allocation with identity default + grav charge; `TradeOffer` barter; `NpcShip` traders/raiders; snapshot `A\|/W\|/N\|` rows (legacy compatible) and host-validated commands; `OrbitHud` power widget, dock panel, interior overlay, crew manifest |
| **Cockpit view (`game`, `engine:ui`, `tools:assetgen`)** | `UiGen` procedural 1600x720 RGBA canopy frame + instrument wells (`cockpit_frame.png`), `Content.uiTexture`, `OrbitScene` hide-local-hull flag, `OrbitHud.renderCockpit` live gauges/radar/brackets/warnings/view button, `OrbitSession` cockpit camera (seat offset, damping, FOV kick, shake/bob) + remembered `V` toggle, Android tappable view button, `orbit_cockpit` harness shot |
| **Crafting UI, Shipworks & Orbit (`game`)** | `CraftingScreen` (FIELD FABRICATOR tabs/cards/detail/CRAFT/PLACE) with `StarfallGame` state `CRAFTING`, E-gather interaction + HUD prompt/markers/SUPPLIES, Android CRAFT/SHIPWORKS/COLLECT buttons; `ShipyardScreen` rewritten as simple **STARBASE SHIPWORKS** (10 system cards incl. v0.9 Shielded Cargo, flavour/effects/kit have-need, INSTALL, live HANGAR VIEW bay, FLIGHT READY header, locked onboarding); structures + gather nodes rendered in `SurfaceSession.populateSandbox`; `OrbitScene`/`OrbitSession`/`OrbitHud`/`OrbitSimulation` shared orbit; parked ships hover above the pad |
| **A Living Universe 1.0 (`engine:sandbox`, `engine:ui`, `game`)** | `FieldGuide` (4 chapters, 13 derived steps, lifetime counters in optional `V\|` row, legacy derivation), `FieldGuideScreen` overlay (checklist, objective card, 12-row controls sheet, keyboard/mouse/touch), HUD next-objective cards + GUIDE buttons + completion toast; `SandboxWorld.ownedShips`/`switchShipBlockReason`/`switchShip`/`ship:<id>` + `CareerScreen` **FLEET** tab (6 tabs) + orbit relaunch; moon rows/dossiers in `StarMapScreen` (`bodyAt`/`beltRowIndex`/`rowIndexFor`, compacting heights) with landable moon jumps/surfaces/outposts; `ShipLoot` deterministic containers + host-validated `loot:<containerId>` + optional `L\|` row + `InteriorScene` opened/unopened rendering + interior prompt (E/tap) + `LocalState.lootableShip/looted` replication |
| **UI (`engine:ui`)** | `SandboxScreens` (main menu with CONTINUE SANDBOX, host/join/direct lobbies with host `L` load), `CraftingScreen`, rewritten `ShipyardScreen` (10 system cards + bay geometry helpers), `StarMapScreen` (v0.8 catalog/route modal with v1.0 moon rows), `CareerScreen` (v0.9 Background/Contracts/Crew/Market/Career overlay + v1.0 FLEET tab), `FieldGuideScreen` (v1.0 onboarding overlay), `SandboxHud` (roster, code, chat, SUPPLIES, gather prompt/markers per planet, COLLECT + CAREER + GUIDE buttons, next-objective card, outpost summary, toolgun, remote tags), `OrbitHud` (+ remote name tags, `drawTouch` with MINE, STAR MAP + CAREER + GUIDE buttons, next-objective card in chase/cockpit, career line, destination/cargo/jump lines, mining/dock/power/interior overlays), plus v0.2 HUD/screens and on-foot touch overlay |
| **Android** | GLES 3.0, 60 fps cap, MOBILE default, edge-to-edge cutout on Android 16, captured mouse look/buttons + absolute-hover fallback, caught Back key = Esc (pause/close/back), wakelock, audio, on-foot + orbit touch overlays (visible from the first frame, multi-touch stick + look + action buttons, II pause, MINE/STAR MAP/CAREER/GUIDE/COLLECT, tappable interior search prompt, CLOSE buttons on every full-screen overlay); APK `versionName 1.0.1` `versionCode 12` |
| **Assets** | 100% procedural via `tools:assetgen`: 15 seamless PBR material sets (regolith tile V-seam fixed in v0.4.0, guarded by `TextureGenSeamTest`), 34 GLB models (22 world/ship + 11 shipyard modules incl. `ship_grav` and `ship_shield_cargo` + planet_vesper), grass card, font atlases |
| **Verification** | 187 JUnit tests (core 17, assets 5, assetgen 2, audio 2, gameplay 36, net 5, physics 5, render 16, sandbox 59 incl. FieldGuide/Fleet/Loot/moon coverage, ui 20 incl. FieldGuideScreen/GuideHud/FleetScreen/CareerScreen/OverlayClose and main-menu geometry at 3 resolutions, world 8, game 14 incl. Career/Fleet/Loot local-host + relay e2e), glslcheck 25/25, `verify-headless.sh` (HIGH smoke + 44-image gallery QC), MOBILE QC, APK verify, real-device ADB/AuroraPerf verification |

## Honest scope

v1.0.0 is **A Living Universe**: the cohesion and onboarding release that closes the most visible gaps left by
v0.7–v0.9. A derived **Field Guide** turns the whole journey (gather → fabricate → assemble → launch → mine → jump →
survey → trade → contracts → commandeer → crew/colony) into a checklist with a next-objective HUD card, F1/touch
overlay and completion toast; **Fleet switching** lets you move between every owned hull (including a commandeered
Corsair Skiff) from a new FLEET tab; **moons are landable** jump destinations with their own seeded surfaces, gather
rings and outposts; and ship interiors now have deterministic **searchable loot containers** with host-validated,
replicated and persisted opened state. Everything from v0.1–v0.9 remains (survival crafting, STARBASE SHIPWORKS,
procedural universe, grav jumps, asteroid mining, outposts v2, cockpit, interiors/docking/crew/power, paths, credits,
contracts, factions, crew, skills, P2P multiplayer) and 185 tests are green.

Known limits recorded in [docs/ROADMAP.md](docs/ROADMAP.md) under "What v1.0.0 is": the Field Guide is an objective
checklist, not a scripted tutorial or hand-authored questline; fleet switching swaps the active hull but there is no
multi-ship AI escort/formation; moon surfaces reuse the biome-palette terrain path (like frontier planets); containers
yield items only (no credits/dialogue) and only on player hulls; NPC ships are not lootable; the market still has
four goods with unlimited supply; contracts still use generated titles and event-driven progress; crew remain stat
companions; and the community/polish horizon (relay server browser, room passwords/TLS, snapshot deltas, seed sharing,
authored/CC0 assets, TAA, clustered lights, ASTC/ETC2, device benchmark suite, moddable data files, per-rig extractor
selection/multi-hop cargo routing, NPC traffic/combat AI, encrypted relay traffic, station collision props, bespoke
frontier terrain textures) remains open for v1.0.x/v1.1+. Desktop screenshots come from software rendering (llvmpipe);
performance numbers come from the Mali-G57 phone.

## Documentation
- [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) · [docs/SANDBOX.md](docs/SANDBOX.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/RENDERING.md](docs/RENDERING.md) · [docs/WORLD.md](docs/WORLD.md)
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) · [docs/ROADMAP.md](docs/ROADMAP.md)
- [AGENTS.md](AGENTS.md) · [CHANGELOG.md](CHANGELOG.md) · MIT License
