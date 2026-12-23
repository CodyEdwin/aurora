# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java 21 + LibGDX** game engine with a modern **deferred HDR PBR renderer**, powering
**Starfall: Helios Reach** — a Starfield-inspired **multiplayer sandbox** set on the alien frontier world *Vesper*.
Host a shared world, invite friends with a join code, mine resources, build modular ships and fly them into orbit.

> **v1.1.0 — Living Frontier: ambient lane traffic & comms hailing, solid station collision props and per-rig extractor selection.**
> - **Ambient traffic & COMMS ARRAY (`H` / COMMS button):** every orbit now has five deterministic seeded lane
>   contacts — a Free Traders hauler, a Helios Authority patrol cutter, an independent mining barge, a Blackwake
>   smuggler and a corsair raider — with unique call signs, hulls, offers and orbital lanes that move with the shared
>   orbit clock. Hail them from the `CommsScreen` overlay (keyboard, mouse and touch): trade legal cargo, submit to a
>   voluntary patrol customs scan, buy raw ore or off-the-books contraband, pay a corsair toll or **DEFY** and scramble
>   the whole raider wing for a 60-second ambush bounty (+25 cr per kill). Every action is host-validated (`hail:`),
>   cooldown-gated and replicated through `LocalState`; cooldowns, ambush timers and results persist in optional
>   `J|`/`X|` snapshot rows. Contacts render as ships with HUD call-sign markers and cockpit radar blips.
> - **Station collision props:** the relay station is now solid — core, habitat-ring segments and solar-wing
>   volumes plus visible cargo pods, solar arrays and a comms mast bolted around the station rotate with its spin.
>   Collisions push your ship clear, deal hull/shield damage (`HIT_STATION` sparks/audio/status) and are spaced so
>   adjacent props cannot trap you.
> - **Per-rig extractor selection & OUTPOST CONTROL (`O` / OUTPOST button):** each Ore Extractor can pick any raw
>   resource from its planet's richness profile (`rig:<id>` cycles, `rig:<id>,<item>` sets; primary yields 100%,
>   scarcer resources fall to 40% by wealth). Solar power feeds rigs in id order, Cargo Links route every buffered
>   resource, and mixed rigs run side by side. The new `OutpostScreen` lists every rig with power/yield/resource,
>   buffer and storage contents; the Android on-foot column gains an OUTPOST button (six buttons total) with vitals
>   repositioned clear of it.
> - **Everything from v0.1–v1.0.1 is still here:** Field Guide onboarding, fleet switching, landable moons, interior
>   loot, survival crafting, STARBASE SHIPWORKS, the procedural universe, grav jumps, asteroid mining, outposts,
>   cockpit, interiors/docking/crew/power, careers/contracts/factions/crew/skills, P2P multiplayer, and the v1.0.1
>   touch hotfix (visible touch controls, correct look direction, no stuck fire, tappable menus, look sensitivity).
> - **By the numbers:** 210 JUnit tests, 25/25 GLES shader checks, 47-image deterministic gallery, version 1.1.0 /
>   versionCode 13.
> - **Roadmap:** [docs/ROADMAP.md](docs/ROADMAP.md) — v1.1.0 Living Frontier shipped; remaining community & polish
>   horizon (relay server browser, room passwords/TLS, snapshot deltas, multi-hop cargo routing, authored assets, TAA,
>   clustered lights, ASTC, moddable data files) is recorded under "What v1.1.0 is".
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
| ![](docs/screenshots/game_traffic_comms.png) COMMS ARRAY — trade hail & lane traffic (v1.1) | ![](docs/screenshots/game_traffic_lanes.png) Seeded trader contact with HUD call-sign marker (v1.1) |
| ![](docs/screenshots/game_outpost_rigs.png) OUTPOST CONTROL — mixed extractor rigs & storage (v1.1) | ![](docs/screenshots/game_hud.png) On-foot HUD (single-player legacy) |
| ![](docs/screenshots/outpost.png) Helios Outpost vista | |

All screenshots are real frames rendered by the engine through Mesa llvmpipe at 1280×720 — no mockups. The full
47-image gallery (8 world vistas + legacy gameplay/menus + sandbox/crafting/shipworks/lobbies/orbit/cockpit/interior/dock/power + v0.8 star map/jump/mining/frontier surface/outpost v2 + v0.9 background select/career/skills/crew/market/contraband scan/colonist outpost + v1.0 field guide/fleet/interior loot/moon star map + v1.1 comms traffic, lane contact and outpost rigs) lives in `docs/screenshots/`.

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
| On foot (sandbox) | `WASD` move · mouse look · `LMB` fire · `RMB` ADS · `R` reload · `F` charged shot · `E` interact/gather/launch · `Space` jump · `X` dash · `Shift` sprint · `Q` scanner · `V` collect outpost storage · `O` OUTPOST CONTROL (per-rig extractor resources) · `Tab` inventory · `F1` Field Guide |
| Sandbox survival | `E` gather at glowing nodes (planet-specific ring) · `C` Field Fabricator (craft + place Extractor/Cargo Link/etc.) · `B` STARBASE SHIPWORKS · `V` collect base storage · `O` OUTPOST CONTROL (rig resources) · `G` toolgun · `K` Career/contracts · `N` Crew · `T` Market · `J` Factions & skills · `U` Background · `F1` Field Guide (Android: CRAFT / SHIPWORKS / COLLECT / CAREER / GUIDE / OUTPOST buttons top-left) · `Enter` chat · `Esc` pause menu |
| Career overlay | `A/D` / `Tab` / click tabs · `W/S` / click rows · `Enter` primary action (choose path / accept / claim / hire / sell or fence / switch hull on FLEET) · Contracts: `R` abandon, `Z` survey, `B` surface bounty, `O` upgrade outpost, `P` checkpoint · Crew: `0-4` assign station, `F` fire · Market: `B` buy 1, `Enter` sell 1, `F` fence 1, `Y` sell survey data · Fleet: select a hull + `Enter` / click SWITCH VESSEL · `Esc` close |
| Field Guide overlay | `F1` / GUIDE button opens from on-foot sandbox or orbit · `W/S` or click a step · `Home`/`End` jump to first/last · `Enter` jump to current objective · `F1`/`Esc` or CLOSE closes |
| Field Fabricator | `W/S` select recipe · `A/D` / `Tab` switch tab · `Enter` / click CRAFT · `P` / click PLACE structure · `C`/`Esc` close |
| STARBASE SHIPWORKS | `W/S` select system · `1-9`/`0` jump to system (includes SHIELDED CARGO) · `Enter` / click INSTALL · `C` open crafting · `B`/`Esc` close |
| Vesper / Frontier Orbit | mouse steer · `W/S` throttle · `A/D` roll · `Shift` boost · `LMB` pulse cannons · `X` / touch MINE ship mining laser at belt asteroids · `M` / tappable STAR MAP (systems, planets & moons, scan/survey, route, PLOT & JUMP) · `V` toggle first-person cockpit / chase view · `F` leave/return to pilot seat (walk interiors) · in the interior walk to a glowing container and press `E` / tap the prompt to search it · `E` dock at beacon / open ship dock panel / land on current planet · `1-4` select reactor channel · `Tab` cycle · `[`/`]` or `Left/Right` adjust pips · dock panel `B` board/come aboard, `T` trade, `C` commandeer, `I` invite crew, `L` leave ship · `Esc` return to surface · `F1` Field Guide · `H` / tappable COMMS button opens the lane COMMS array (`W/S` contact, `Enter` hail, `2`/`D` DEFY corsairs, `H`/`Esc` close) · `K/N/T/J/U` open Career overlay (FLEET tab switches owned hulls) (Android: stick + FIRE/BOOST/DOCK/THR ±/ROLL + MINE buttons, tappable CHASE/COCKPIT, INTERIOR, STAR MAP, CAREER, GUIDE, COMMS buttons) |
| Pause menu | Resume / `GRAPHICS: <preset>` live cycle / `LOOK SENSITIVITY: <0.5x–2.0x>` (`Enter`/click cycles, `Left/Right` steps) / Save snapshot / Quit to title · Android: `II` button or Back opens it |
| Lobbies | Host: `C` creative↔survival · `R` new code · `L` load `saves/sandbox_slot1.txt` · `Enter` start · `Esc` back. Join: type code, `W/S` LAN list, `Enter` join. Direct: `Tab` field, `Enter` connect |

Android touch: the on-foot overlay is visible from the start — left floating stick, drag the right side to look (drag
up = look up), FIRE / ADS / JUMP / RELOAD / DASH / USE / SCAN buttons and the II pause button top-right — plus CRAFT,
SHIPWORKS, COLLECT, CAREER, GUIDE and OUTPOST buttons top-left. Career, Field Fabricator, STARBASE SHIPWORKS, STAR MAP,
FIELD GUIDE, OUTPOST CONTROL and COMMS all have tappable CLOSE/action buttons; Android Back is caught and behaves like Esc (pause/close/back). In orbit the
flight overlay (left stick + FIRE, BOOST, DOCK, THR ±, ROLL L/R, MINE) is shown by default plus tappable
CHASE/COCKPIT, INTERIOR, STAR MAP, CAREER, GUIDE and COMMS buttons. Hardware keyboard + mouse remain primary.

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
| **Living Frontier 1.1 (`engine:sandbox`, `engine:gameplay`, `engine:ui`, `game`)** | `Traffic` (5 deterministic lane contacts per world: trader, patrol, miner, smuggler, raider; seeded names/call signs/offers/lanes/poses), `ShipBlueprint.patrolCutter()/minerBarge()`, host-validated `hail:<id>,<action>` (TRADE, SCAN, BUY_ORE, BUY_CONTRABAND, PAY_TOLL, DEFY + 60 s corsair ambush bounty), optional `J\|`/`X\|` rows and `LocalState` traffic fields; `CommsScreen` overlay + `OrbitHud.commsButtonRect` + world call-sign markers/radar blips; `OrbitSimulation.StationProp` collision volumes + 5 visible exterior props (core, habitat ring, solar wings, cargo pods, arrays, comms mast; 14 dmg `HIT_STATION`); per-rig extractor selection (`Structure.rigResource`, `PlanetBase.buffers/rigCarry`, `rig:` commands, weighted yield, mixed Cargo Link routing, mixed `B\|`/11-column `T\|` snapshots); `OutpostScreen` overlay (O / touch) |
| **A Living Universe 1.0 (`engine:sandbox`, `engine:ui`, `game`)** | `FieldGuide` (4 chapters, 13 derived steps, lifetime counters in optional `V\|` row, legacy derivation), `FieldGuideScreen` overlay (checklist, objective card, 12-row controls sheet, keyboard/mouse/touch), HUD next-objective cards + GUIDE buttons + completion toast; `SandboxWorld.ownedShips`/`switchShipBlockReason`/`switchShip`/`ship:<id>` + `CareerScreen` **FLEET** tab (6 tabs) + orbit relaunch; moon rows/dossiers in `StarMapScreen` (`bodyAt`/`beltRowIndex`/`rowIndexFor`, compacting heights) with landable moon jumps/surfaces/outposts; `ShipLoot` deterministic containers + host-validated `loot:<containerId>` + optional `L\|` row + `InteriorScene` opened/unopened rendering + interior prompt (E/tap) + `LocalState.lootableShip/looted` replication |
| **UI (`engine:ui`)** | `SandboxScreens` (main menu with CONTINUE SANDBOX, host/join/direct lobbies with host `L` load), `CraftingScreen`, rewritten `ShipyardScreen` (10 system cards + bay geometry helpers), `StarMapScreen` (v0.8 catalog/route modal with v1.0 moon rows), `CareerScreen` (v0.9 Background/Contracts/Crew/Market/Career overlay + v1.0 FLEET tab), `FieldGuideScreen` (v1.0 onboarding overlay), `OutpostScreen` (v1.1 extractor rig control), `CommsScreen` (v1.1 traffic hailing), `SandboxHud` (roster, code, chat, SUPPLIES, gather prompt/markers per planet, COLLECT + CAREER + GUIDE + OUTPOST buttons, next-objective card, outpost summary, toolgun, remote tags), `OrbitHud` (+ remote name tags, `drawTouch` with MINE, STAR MAP + CAREER + GUIDE + COMMS buttons, next-objective card in chase/cockpit, career line, destination/cargo/jump lines, mining/dock/power/interior overlays), plus v0.2 HUD/screens and on-foot touch overlay |
| **Android** | GLES 3.0, 60 fps cap, MOBILE default, edge-to-edge cutout on Android 16, captured mouse look/buttons + absolute-hover fallback, caught Back key = Esc (pause/close/back), wakelock, audio, on-foot + orbit touch overlays (visible from the first frame, multi-touch stick + look + action buttons, II pause, MINE/STAR MAP/CAREER/GUIDE/COMMS/COLLECT/OUTPOST, tappable interior search prompt, CLOSE/action buttons on every full-screen overlay); APK `versionName 1.1.0` `versionCode 13` |
| **Assets** | 100% procedural via `tools:assetgen`: 15 seamless PBR material sets (regolith tile V-seam fixed in v0.4.0, guarded by `TextureGenSeamTest`), 34 GLB models (22 world/ship + 11 shipyard modules incl. `ship_grav` and `ship_shield_cargo` + planet_vesper), grass card, font atlases |
| **Verification** | 210 JUnit tests (core 17, assets 5, assetgen 2, audio 2, gameplay 40 incl. station collision props, net 5, physics 5, render 16, sandbox 71 incl. FieldGuide/Fleet/Loot/moon/Traffic/Rigs coverage, ui 25 incl. FieldGuideScreen/GuideHud/FleetScreen/CareerScreen/OverlayClose/CommsScreen/OutpostScreen and main-menu geometry at 3 resolutions, world 8, game 16 incl. Career/Fleet/Loot/Traffic local-host + relay e2e), glslcheck 25/25, `verify-headless.sh` (HIGH smoke + 47-image gallery QC), MOBILE QC, APK verify, real-device ADB/AuroraPerf verification |

## Honest scope

v1.1.0 is **Living Frontier**: the living-universe release that fills the orbital lanes and makes the outpost
economy selectable. Ambient traffic contacts give every orbit a trader, patrol, miner, smuggler and raider to hail over
the COMMS ARRAY with host-validated trades, scans, contraband deals, tolls and corsair ambushes; the relay station is
now solid with visible collision props that rotate with it; and each Ore Extractor rig can be switched to any raw
resource on its planet's profile from the new OUTPOST CONTROL overlay (mixed buffers, weighted yields and Cargo Link
routing). Everything from v0.1–v1.0.1 remains (Field Guide, fleet switching, landable moons, interior loot, survival
crafting, STARBASE SHIPWORKS, procedural universe, grav jumps, asteroid mining, outposts, cockpit, interiors/docking/
crew/power, careers/contracts/factions/crew/skills, P2P multiplayer and the v1.0.1 touch hotfix) and 210 tests are
green.

Known limits recorded in [docs/ROADMAP.md](docs/ROADMAP.md) under "What v1.1.0 is": traffic hails are comms-menu
actions rather than full dialogue trees, escorts or boardable civilian AI; corsair DEFY scrambles the shared raider
wing rather than spawning new traffic-only fighters; station collision volumes are generous sphere clusters around the
existing model and exterior props (not mesh-accurate collision); extractor output is per-rig selected from the planet
profile but Cargo Links still route only to that world's outpost storage (no multi-hop inter-outpost logistics yet);
the market still has four goods with unlimited supply; crew remain stat companions; and the community/polish horizon
(relay server browser, room passwords/TLS, snapshot deltas, seed sharing, authored/CC0 assets, TAA, clustered lights,
ASTC/ETC2, device benchmark suite, moddable data files, multi-hop cargo routing, encrypted relay traffic, bespoke
frontier terrain textures, hand-authored quests) remains open. Desktop screenshots come from software rendering
(llvmpipe); performance numbers come from the Mali-G57 phone.

## Documentation
- [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) · [docs/SANDBOX.md](docs/SANDBOX.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/RENDERING.md](docs/RENDERING.md) · [docs/WORLD.md](docs/WORLD.md)
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) · [docs/ROADMAP.md](docs/ROADMAP.md)
- [AGENTS.md](AGENTS.md) · [CHANGELOG.md](CHANGELOG.md) · MIT License
