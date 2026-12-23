# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java 21 + LibGDX** game engine with a modern **deferred HDR PBR renderer**, powering
**Starfall: Helios Reach** — a Starfield-inspired **multiplayer sandbox** set on the alien frontier world *Vesper*.
Host a shared world, invite friends with a join code, mine resources, build modular ships and fly them into orbit.

> **v0.9.0 — Paths & Paychecks: credits, backgrounds, contracts, factions, crew and use-based skills.**
> - **Backgrounds & traits at start:** six origins — Bounty Hunter, Smuggler, Explorer, Trader, Pirate and Colonist —
>   each with starting credits/items, faction standing, a skill head start and persistent modifiers (bounty bonus,
>   scanner stealth, survey yield, trade margins/cargo, raid loot, outpost storage/wages). Chosen once at start
>   selection and persisted in saves.
> - **Credits & outpost market:** legal trade goods (Reactor Coolant, Med Vials) have deterministic per-location
>   price factors so buying low at one settlement and selling high at another pays; cargo capacity (base + ship bays
>   + Trader/Quartermaster bonuses) is enforced; survey data sells at the Free Traders board. All mutations are
>   host-validated commands and credits never go negative.
> - **Faction contract boards:** automatic contract boards at every outpost/station rotate every 10 minutes of host
>   world time and post six archetypes — Bounty (raider kills, surface bounties, board/capture bonus), Smuggle
>   (craft/acquire contraband, pass checkpoints, fence), Survey (scan worlds, sell data), Trade (buy low/sell high),
>   Raid (raid NPC trader haulers, fence loot) and Colony (build, upgrade, hire). Accept up to three, track progress,
>   claim credits + reputation + items, or abandon for a reputation hit.
> - **Smuggling:** Glow Spice and Uncut Stims are Fabricator-crafted contraband; the new **Shielded Cargo Hold**
>   ship module (`SHIELD_CARGO`, kit + recipe + `ship_shield_cargo.glb`) cuts checkpoint detection risk by 55%.
>   Landing at an outpost (or pressing CHECKPOINT) runs a deterministic scanner: caught smugglers are fined 40 cr per
>   unit, lose the contraband and Authority standing; clean passes build Smuggling skill.
> - **Factions, questlines & reputation:** Helios Authority, Free Traders Union and Blackwake Syndicate track
>   reputation −100..100 with tiers (Hostile boards lock, Wary, Neutral, Respected, Allied), price favour and two
>   one-time questline outcomes per faction at 30 and 70 standing.
> - **Crew & stations:** hire up to four (five with tier-2 outpost crew quarters) from rotating outpost recruits,
>   assign them to Gunner (+8% gun damage/level), Engineer (+6% outpost output/level), Quartermaster (+2 cargo and
>   +4% sales/level) or Surveyor (+6% survey data sales/level, +1 scan data at Lv2+). Wages are charged every 60 s;
>   unpaid hands walk out.
> - **Use-based skills:** Combat, Trade, Survey, Smuggling, Engineering and Piloting gain XP from doing (bounties,
>   raids, kills, trades, scans, fencing, building/upgrading, jumping) and rank 0–4 for passive bonuses.
> - **Colonist outposts:** upgrade an owned outpost through three tiers (+40 storage per tier, +10% output per tier,
>   extra crew berth at tier 2) to amplify extractors and cargo links.
> - **Screens & HUD:** one `CareerScreen` overlay with BACKGROUND / CONTRACTS / CREW / MARKET / CAREER tabs shared by
>   keyboard, mouse and touch; hotkeys `K` contracts, `N` crew, `T` market, `J` factions & skills, `U` background.
>   Sandbox and orbit (chase + cockpit) HUDs show credits, path, cargo, contraband scan risk and active contracts;
>   Android gets a CAREER button and orbit HUD gets a CAREER [K] button. Checkpoint results pop as a scan banner.
> - **Multiplayer:** credits, backgrounds, contracts, scan outcomes, crew, skills and the rotating board stay
>   host-authoritative and replicate through optional `time=/E|/F|/Y|/Q|/H|` snapshot rows; v0.3–v0.8 saves load with
>   Trader defaults (0 credits, empty crew/log). Relay e2e tests cover background selection, contracts, fencing,
>   crew assignment, checkpoint outcomes, tamper rejection and epoch sync.
> - **Still here from v0.1–v0.8:** survival crafting, STARBASE SHIPWORKS (10 cards), procedural frontier universe,
>   Star Map & grav jumps, asteroid mining, outposts v2, first-person cockpit (`V`), walk-around ship interiors (`F`),
>   docking/boarding/barter/commandeering, multi-crew gunner seats, reactor power allocation, and relay/LAN/direct P2P.
> - **Roadmap:** [docs/ROADMAP.md](docs/ROADMAP.md) — v0.9.0 Paths & Paychecks shipped; next up community & polish.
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
| ![](docs/screenshots/game_outpost_v2.png) Extractor/cargo-link outpost v2 on a volcanic world (v0.8) | ![](docs/screenshots/game_colonist_outpost.png) Tier-2 colonist outpost with Engineer crew (v0.9) |
| ![](docs/screenshots/game_background_select.png) Choose your background at start selection (v0.9) | ![](docs/screenshots/game_career.png) Contract board, progress & rewards (v0.9) |
| ![](docs/screenshots/game_career_skills.png) Faction reputation, questlines & use-based skills (v0.9) | ![](docs/screenshots/game_crew.png) Crew roster, stations & hiring (v0.9) |
| ![](docs/screenshots/game_market.png) Outpost market — buy low, sell high, fence (v0.9) | ![](docs/screenshots/game_contraband_scan.png) Checkpoint scan caught contraband (v0.9) |
| ![](docs/screenshots/game_hud.png) On-foot HUD (single-player legacy) | ![](docs/screenshots/outpost.png) Helios Outpost vista |

All screenshots are real frames rendered by the engine through Mesa llvmpipe at 1280×720 — no mockups. The full
40-image gallery (8 world vistas + legacy gameplay/menus + sandbox/crafting/shipworks/lobbies/orbit/cockpit/interior/dock/power + v0.8 star map/jump/mining/frontier surface/outpost v2 + v0.9 background select/career/skills/crew/market/contraband scan/colonist outpost) lives in `docs/screenshots/`.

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
| Sandbox survival | `E` gather at glowing nodes (planet-specific ring) · `C` Field Fabricator (craft + place Extractor/Cargo Link/etc.) · `B` STARBASE SHIPWORKS · `V` collect base storage · `G` toolgun · `K` Career/contracts · `N` Crew · `T` Market · `J` Factions & skills · `U` Background · `Enter` chat · `Esc` pause menu |
| Career overlay | `A/D` / `Tab` / click tabs · `W/S` / click rows · `Enter` primary action (choose path / accept / claim / hire / sell or fence) · Contracts: `R` abandon, `Z` survey, `B` surface bounty, `O` upgrade outpost, `P` checkpoint · Crew: `0-4` assign station, `F` fire · Market: `B` buy 1, `Enter` sell 1, `F` fence 1, `Y` sell survey data · `Esc` close |
| Field Fabricator | `W/S` select recipe · `A/D` / `Tab` switch tab · `Enter` / click CRAFT · `P` / click PLACE structure · `C`/`Esc` close |
| STARBASE SHIPWORKS | `W/S` select system · `1-9`/`0` jump to system (includes SHIELDED CARGO) · `Enter` / click INSTALL · `C` open crafting · `B`/`Esc` close |
| Vesper / Frontier Orbit | mouse steer · `W/S` throttle · `A/D` roll · `Shift` boost · `LMB` pulse cannons · `X` / touch MINE ship mining laser at belt asteroids · `M` / tappable STAR MAP (systems, planets, scan/survey, route, PLOT & JUMP) · `V` toggle first-person cockpit / chase view · `F` leave/return to pilot seat (walk interiors) · `E` dock at beacon / open ship dock panel / land on current planet · `1-4` select reactor channel · `Tab` cycle · `[`/`]` or `Left/Right` adjust pips · dock panel `B` board/come aboard, `T` trade, `C` commandeer, `I` invite crew, `L` leave ship · `Esc` return to surface · `K/N/T/J/U` open Career overlay (Android: stick + FIRE/BOOST/DOCK/THR ±/ROLL + MINE buttons, tappable CHASE/COCKPIT, INTERIOR, STAR MAP, CAREER buttons) |
| Pause menu | Resume / `GRAPHICS: <preset>` live cycle (`Enter`/click, `Left/Right`) / Save snapshot / Quit to title |
| Lobbies | Host: `C` creative↔survival · `R` new code · `L` load `saves/sandbox_slot1.txt` · `Enter` start · `Esc` back. Join: type code, `W/S` LAN list, `Enter` join. Direct: `Tab` field, `Enter` connect |

Android touch: the on-foot stick/buttons auto-appear for fingers, with CRAFT, SHIPWORKS, COLLECT and CAREER buttons top-left;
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
| **Paths & Paychecks (`engine:sandbox`, `engine:ui`, `game`)** | `Background` (6 origins + traits), `Skill` (use-based XP/ranks 0–4), `Faction` (3 factions, tiers, standing price favour, milestones/outcomes), `CareerState` (credits, rep, skills, active contracts, crew, survey data, scan outcome), `Contract`/`ContractType`/`ContractBoard` (6 archetypes, deterministic 10-min rotation), `Market` (per-location seeded price factors, buy/sell/fence/survey prices), `CrewMember`/`CrewStation`/`CrewMarket` (rotating recruits, 4 stations, wages); `SandboxWorld` host-validated commands (`background:`, `buy:`, `sell:`, `fence:`, `sellsurvey:`, `survey`, `checkpoint`, `contract:accept/abandon/claim`, `hire:`, `fire:`, `assign:`, `upgradebase`, `raid:`, `huntbounty`) + `stepCareer` clock; `ShipModule.SHIELD_CARGO`/`SHIELD_CARGO_KIT`/`ship_shield_cargo.glb`; optional snapshot rows `time=`, `E\|/F\|/Y\|/Q\|/H\|` + `B\|` tier/owner columns; `CareerScreen` 5-tab overlay + HUD lines + scan banner |
| **Survival crafting (`engine:sandbox`)** | `Item` (38 items incl. Shielded Cargo Hold Kit, Reactor Coolant, Med Vials, Glow Spice, Uncut Stims), `Recipe` (32 recipes, five tabs: SURVIVAL → COMPONENTS → SHIP KITS → GOODS → STRUCTURES with prerequisites + Field Fabricator station), `GatherNode` (21-node Vesper ring + deterministic per-planet rings, 20 s respawn), `StructureType` (Fabricator, Storage Locker, Solar Array, Habitat Pod, Starbase Core, Ore Extractor, Cargo Link); `SandboxWorld` inventories, crafted history, planet-scoped structures, gather cooldowns, host-validated `gather:/craft:/install:/place:/collect` commands, auto-layout `installModule`, `stepGather`, `stepOutposts`/`catchUpOutposts`, backward-compatible snapshots, `prepareForHost` |
| **Procedural Frontier (`engine:sandbox`, `engine:world`, `game`, `engine:ui`)** | `Universe`/`StarSystem`/`Planet` seeded catalog (3–5 systems, 2–5 planets + moons + asteroid belt, biome/atmosphere/hazard/palette/resource/scan/survey), `jump:` route validation + travel time, `ShipModule.GRAV`/`GRAV_DRIVE_KIT` + `ship_grav.glb` + `ShipPower.gravRangeMult`, `StarMapScreen` overlay + `OrbitHud` STAR MAP button/destination/cargo/jump lines, destination-aware `OrbitSimulation`/`OrbitScene`, `TerrainProfile` + frontier `TerrainField`/`WorldLayout`/`SurfaceScene`/`SurfaceSession.loadPlanet`, shared-belt `mine:` laser/cargo/depletion, extractor solar/cargo-link production + 8 h catch-up |
| **Living Ship (`game`, `engine:sandbox`, `engine:ui`, `engine:gameplay`)** | `ShipInteriorLayout` rooms/doorways/walls/consoles/windows/flavour derived from the blueprint + `InteriorWalker` collision walker; `InteriorScene` hull-panel deck with window cut-outs (space visible outside), stations, crew avatars and accent lights; `OrbitSession` interior mode (chase/cockpit, coasting ship, F toggle), dock panel (player ships + NPC traders/raiders, board/come aboard/invite/trade/commandeer/leave), gunner seat + host-validated volleys, active-ship relaunch on commandeer; `ShipPower` ENG/WPN/SHD/GRAV allocation with identity default + grav charge; `TradeOffer` barter; `NpcShip` traders/raiders; snapshot `A\|/W\|/N\|` rows (legacy compatible) and host-validated commands; `OrbitHud` power widget, dock panel, interior overlay, crew manifest |
| **Cockpit view (`game`, `engine:ui`, `tools:assetgen`)** | `UiGen` procedural 1600x720 RGBA canopy frame + instrument wells (`cockpit_frame.png`), `Content.uiTexture`, `OrbitScene` hide-local-hull flag, `OrbitHud.renderCockpit` live gauges/radar/brackets/warnings/view button, `OrbitSession` cockpit camera (seat offset, damping, FOV kick, shake/bob) + remembered `V` toggle, Android tappable view button, `orbit_cockpit` harness shot |
| **Crafting UI, Shipworks & Orbit (`game`)** | `CraftingScreen` (FIELD FABRICATOR tabs/cards/detail/CRAFT/PLACE) with `StarfallGame` state `CRAFTING`, E-gather interaction + HUD prompt/markers/SUPPLIES, Android CRAFT/SHIPWORKS/COLLECT buttons; `ShipyardScreen` rewritten as simple **STARBASE SHIPWORKS** (10 system cards incl. v0.9 Shielded Cargo, flavour/effects/kit have-need, INSTALL, live HANGAR VIEW bay, FLIGHT READY header, locked onboarding); structures + gather nodes rendered in `SurfaceSession.populateSandbox`; `OrbitScene`/`OrbitSession`/`OrbitHud`/`OrbitSimulation` shared orbit; parked ships hover above the pad |
| **UI (`engine:ui`)** | `SandboxScreens` (main menu with CONTINUE SANDBOX, host/join/direct lobbies with host `L` load), new `CraftingScreen`, rewritten `ShipyardScreen` (9 system cards + bay geometry helpers), `StarMapScreen` (v0.8 catalog/route modal), `CareerScreen` (v0.9 Background/Contracts/Crew/Market/Career overlay), `SandboxHud` (roster, code, chat, SUPPLIES, gather prompt/markers per planet, COLLECT button, outpost summary, toolgun, remote tags), `OrbitHud` (+ remote name tags, `drawTouch` with MINE, STAR MAP + CAREER buttons, career line, destination/cargo/jump lines, mining/dock/power overlays), plus v0.2 HUD/screens and on-foot touch overlay |
| **Android** | GLES 3.0, 60 fps cap, MOBILE default, edge-to-edge cutout on Android 16, captured mouse look/buttons + absolute-hover fallback, Back handling, wakelock, audio, on-foot + orbit touch overlays (incl. MINE/STAR MAP/COLLECT); APK `versionName 0.9.0` `versionCode 10` |
| **Assets** | 100% procedural via `tools:assetgen`: 15 seamless PBR material sets (regolith tile V-seam fixed in v0.4.0, guarded by `TextureGenSeamTest`), 34 GLB models (22 world/ship + 11 shipyard modules incl. `ship_grav` and `ship_shield_cargo` + planet_vesper), grass card, font atlases |
| **Verification** | 165 JUnit tests (core 17, assets 5, assetgen 2, audio 2, gameplay 36, net 5, physics 5, render 16, sandbox 46 incl. 14 Career/Paths tests, ui 13 incl. CareerScreen geometry at 3 resolutions, world 8, game 10 incl. CareerSession relay e2e), glslcheck 25/25, `verify-headless.sh` (HIGH smoke + 40-image gallery QC), MOBILE QC, APK verify, real-device ADB/AuroraPerf verification |

## Honest scope

v0.9.0 adds **Paths & Paychecks** on top of the v0.8 Procedural Frontier: six background/trait paths chosen at start,
host-authoritative credits and a seeded per-location market, rotating faction contract boards for six archetypes
(bounty, smuggle, survey, trade, raid, colony), contraband crafting/checkpoints/fines/fences with the new Shielded
Cargo Hold module, three factions with reputation tiers/price favour and one-time questline outcomes, hired crew with
station bonuses and wages, colonist outpost tiers, and use-based skills. Everything is visible through the shared
`CareerScreen` overlay, HUD lines and Android/orbit CAREER buttons, and replicates in co-op through optional snapshot
rows. Known limits recorded in [docs/ROADMAP.md](docs/ROADMAP.md): contracts progress from a compact set of world
events (orbit kills/captures, surface bounty cooldown action, scan/fence/sell counts, structures/upgrades/hiring) and
have generated titles rather than hand-authored dialogue chains; the "surface bounty" and "checkpoint" actions are
host-validated sim actions rather than bespoke encounter set-pieces; crew are statistic companions (avatars aboard are
still the player crew); contraband lives in the player's cargo inventory rather than a separate per-container stash;
the market has four trade goods and an unlimited supply; moons remain non-landable and other v0.7/v0.8 deferrals
(container loot UI, station collision props, fleet-switch UI, NPC traffic AI, encrypted relay traffic, bespoke
frontier textures, per-rig extractor selection) remain open. Desktop screenshots come from software rendering
(llvmpipe); performance numbers come from the Mali-G57 phone.

## Documentation
- [docs/MULTIPLAYER.md](docs/MULTIPLAYER.md) · [docs/SANDBOX.md](docs/SANDBOX.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/RENDERING.md](docs/RENDERING.md) · [docs/WORLD.md](docs/WORLD.md)
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) · [docs/ROADMAP.md](docs/ROADMAP.md)
- [AGENTS.md](AGENTS.md) · [CHANGELOG.md](CHANGELOG.md) · MIT License
