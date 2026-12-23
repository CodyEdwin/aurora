# Roadmap & Gap Analysis — Aurora Engine / Starfall: Helios Reach

## What v0.4.0 is
**Shared Orbit & Shipyard Polish** — the multiplayer sandbox becomes a shared space sim: `SandboxWorld` stores ship
orbit poses and a shared wing of 4 co-op `OrbitRaider`s with a host `stepOrbit` (patrol clock, 14 s respawn, hit
validation/clamping, shared kills) and new `orbit:`/`orbitdock`/`orbithit:`/`shipstarter` commands; `OrbitSimulation`
gains an external-target mode that emits `SHARED_HIT` for aim-cone hits (no local raider AI); `SharedOrbitLink` /
`SandboxSession` bridge replicates remote ships, pose uploads (12.5 Hz), hits and dock flags end-to-end (relay test);
`OrbitScene`/`OrbitSession`/`OrbitHud` draw remote ships, shared target brackets/HP, name tags and a pure-logic
`OrbitTouchInput` overlay (floating left stick + FIRE/BOOST/DOCK/THR ±/ROLL L/R) wired through `GameInputProcessor`.
Built ships hover live above the outpost pad; the shipyard gains a right-side **HANGAR VIEW** bay with a framed
presentation camera; the main menu adds **CONTINUE SANDBOX** and host lobby **`L`** loads `saves/sandbox_slot1.txt`
(`prepareForHost`, legacy v0.3 snapshot compatible), regolith tile-seam fix (seamless ground; `TextureGenSeamTest`). 103 tests, glslcheck 25/25, gallery 23 images + QC, MOBILE QC,
APK v0.4.0 (versionCode 5).

## What v0.3.0 is
**Sandbox Protocol** — the multiplayer sandbox pivot: `engine:net` + `tools:relay` (passphrase lobby `SF-XXXX-XXXX`,
relay join without port forwarding, LAN discovery, direct connect), host-authoritative `SandboxWorld` replication
(players, props, ships, commands, chat), `engine:sandbox` ship blueprint/shipyard from mined resources, blueprint-driven
`OrbitSimulation` flight/combat, `OrbitScene`/`OrbitSession`/`OrbitHud` rendering Vesper Orbit with planet Vesper and
9 new module GLBs, `SandboxScreens` (menu/host/join/direct), `ShipyardScreen`, `SandboxHud`, toolgun with prop physics
and chat. 94 tests including real-socket loopback host/client and end-to-end relay `SandboxSession` tests.

## What v0.2.2 is
Real-device tuning on a rooted moto g play 2026 (MediaTek MT6835, Mali-G57 MC2, Android 16, 1604×720) on top of
v0.2.1: Android pointer-capture mouse look + captured buttons (`OnCapturedPointerListener`, `MouseButtons`), Y-axis
fix, WASD release fix, full edge-to-edge cutout rendering, `AuroraPerf` telemetry + `quality_override.txt`. CPU fixes
(distance-gated enemy LOS, material-merged model primitives, enemy/prop/terrain distance budgets, frustum + shadow
cascade culling, nearest-first single-sample terrain chunk builds, `uShadowCascadeCount`) lifted MOBILE gameplay from
~5 fps to 44–54 fps on the phone with ULTRA adaptive at ~24–30 fps and the high-end PBR look intact. 69 tests, 25/25
GLES shader checks, HIGH/MOBILE QC, APK v0.2.2.

## What v0.2.1 is
A mobile performance & adaptive-resolution pass on top of the playable v0.2.0 on-foot loop: `MOBILE` preset auto-selected
on Android, `PerformanceGovernor` dynamic render scaling, live pause-menu graphics switching, cheaper sky/IBL shader
paths on low tiers and quality-scaled grass/ambient particles/FX.

## What v0.2.0 is
The first **playable on-foot loop** on top of the v0.1.0 foundation: KBM-first FPS controller, VK-7 Pulse Rifle,
Sentinel Frame + Wisp drone AI, scanner overlay, mining cutter, interactions, RPG stats/inventory/loot, five-quest
chain, save/load, HUD, title/pause/inventory/death/victory screens, 27 procedural SFX, FX particles/tracers, Android
audio + pointer capture/relative mouse forwarding + touch overlay.

## What v0.1.0 is
A working Android-first LibGDX engine + procedural open-world vertical slice built by one autonomous agent in one
session: modern deferred HDR renderer (verified on real GLES 3.0 + desktop GL), deterministic 896 m world with five
distinct regions and hero landmarks, 22 generated GLB models + 15 PBR material sets, physics, tests, screenshot/QC
harness and a packaged APK. It is a **foundation**, not a finished game.

## Honest gap analysis vs Starfield / Creation Engine 2
| Dimension | Starfield-class target | Aurora v0.1.0 | Gap closure plan |
| --- | --- | --- | --- |
| Renderer architecture | Hybrid deferred/forward+, temporal AA, SSR, volumetrics, hardware RT options, aggressive GPU culling | Deferred HDR PBR, CSM, SSAO, IBL, bloom, auto-exposure, ACES, FXAA, sun shafts, fog | Add clustered light culling (or Forward+), TAA, SSR, volumetric fog/clouds, GPU culling, Vulkan backend later |
| Content & art | Hand-crafted AAA assets, scanned materials, motion-captured animation, bespoke lighting per location | 100% procedural textures/models, 22 GLB props, 1 skinned enemy rig (6 clips) | Blender-authored / CC0 scanned PBR sets, skinned humanoid + weapon animation sets, set-dressing passes, art direction bibles |
| World scale | 1,000+ procgen planets with hand-built POIs, fully streaming, ground-to-orbit | One 896 m region with 5 named areas, 64 m streamed chunks, meshes rebuilt on demand | Chunk disk cache/async build, planet-scale procgen + POI system, LOD impostors, region streaming, land-to-orbit transition |
| Gameplay | Full FPS/RPG/space sim, modular ships, outposts, crafting, companions, questlines | Playable on-foot loop: controller, VK-7 rifle, 2 enemy archetypes, scanner, mining, 5 quests, inventory/loot, save/load, HUD/menus, procedural audio | Next: orbit flight, more weapons/enemies/regions, ship modules, crafting, companions, deeper questlines |
| Multiplayer | Co-op/instancing at platform scale | Netty + relay + lobby design documented, not implemented | Milestone 2: `engine:net` + `tools:relay` + lobby UI, loopback tests |
| Android | Multi-year device tuning, ETC2/ASTC textures, thermal management | APK builds with GLES 3.0, arm64-v8a + armeabi-v7a natives, KBM-ready manifest; MOBILE preset default, dynamic render scaling, live preset switching, low-cost sky/IBL; profiled on moto g play 2026 / Mali-G57 (MOBILE 44–54 fps, v0.2.2) with working captured mouse look/buttons | ASTC/ETC2 texture pipeline, thermal throttling heuristics, further touch UI polish |
| Audio | Licensed music, FMOD/Wwise-quality mix | none yet | Procedural SFX synthesis first, then licensed/CC0 sound + music |
| Tooling | Full editor, hot reload, profiling suite | Headless harness, QC, GLES validator, assetgen CLI, deterministic world | RenderDoc/debug overlays, in-game console, asset hot-reload watcher |

## Milestones
- **v0.1.0** — engine core, assets, renderer, world "Vesper Frontier", physics, harness, gallery, Android APK, docs.
- **v0.2.0 — First playable surface loop**: player controller + capsule collision, VK-7 rifle, scanner,
  mining cutter, Sentinel/Wisp AI, HUD, title/pause/inventory/death/victory, quests, save/load, audio, FX; Android
  audio + mouse capture/relative motion + touch overlay.
- **v0.2.1 — Mobile performance & adaptive resolution**: MOBILE preset + retuned LOW cost levers,
  PerformanceGovernor dynamic resolution, pause-menu graphics cycling, low-cost sky/prefilter paths, quality-scaled
  grass/ambient/FX, Android 60 fps cap.
- **v0.2.2 (this release) — Real-device verification, input fixes & CPU optimization**: ADB/root profiling on Mali-G57,
  pointer-capture mouse look + buttons, Y-axis and WASD-release fixes, Android 16 cutout edge-to-edge, AuroraPerf
  telemetry, enemy LOS gating, material-merged primitives, shadow/frustum culling, fast nearest-first terrain builds.
- **v0.3.0 — Sandbox Protocol**: multiplayer foundation (`engine:net` + `tools:relay` + `SandboxSession`),
  shipyard from resources (`engine:sandbox`), blueprint-driven Vesper Orbit flight/combat, toolgun props/physics,
  menus/lobby/shipyard/sandbox HUD, real-socket loopback + relay e2e tests, 23-image gallery.
- **v0.4.0 (this release) — Shared Orbit & Shipyard Polish**: shared Vesper Orbit (remote ships, host-authoritative
  co-op raiders, pose uploads, shared hits/kills, dock flags), live parked ship preview above the pad + shipyard
  HANGAR VIEW bay camera, CONTINUE SANDBOX + host lobby `L` snapshot loading (legacy-compatible), Android orbit touch
  controls + HUD overlay, snapshot/API tests, docs, gallery & APK refresh.
- **v0.5.0 — Sandbox Tools & Community**: toolgun constraints/weld/dup, entity picker/permissions/creative rules UI,
  raider AI attacking players in shared orbit + more modules/weapons, blueprint sharing/duplication, community server
  list through the relay, optional TLS/account-less room passwords, authored/CC0 PBR assets, TAA, clustered lights,
  mobile texture compression, device benchmarks.

## Known limitations of v0.1.0
- Screenshots on this machine come from Mesa **llvmpipe software rendering** (no GPU); frame time ~1.6 s at 1280×720 is
  not representative of Android hardware.
- `Vistas` framing is tuned by eye on software renders; a few compositions (e.g., wreck foreground) are darker than desired.
- Enemy/prop animation is evaluated on the CPU per enemy (fine for tens of enemies; GPU bone palette/instancing is the next optimisation). Combat FX do not cast shadows; the player has no visible body in third-person/co-op yet.
- Android mouse capture uses `requestPointerCapture` + `AXIS_RELATIVE_X/Y` (API 26+); mouse-button mapping depends on LibGDX's Android mouse events and has not been verified on physical hardware in this environment (no authorized ADB device).
- The renderer is split across a few large files (`Renderer.java` orchestrates all passes); extracting `ShadowSystem`,
  `EnvironmentBaker` and `PostStack` is planned refactoring.
- Real-device profiling now runs over ADB (rooted phone, `adb connect 127.0.0.1:5555`); the desktop build host still
  has no GPU, so gallery screenshots come from llvmpipe. Remaining mobile headroom: ~120 draws/frame at ~19 ms —
  static world geometry could be merged further and terrain builds moved off the GL thread if a future device needs it.
