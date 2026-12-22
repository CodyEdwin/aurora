# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java 21 + LibGDX** game engine with a modern **deferred HDR PBR renderer**, powering
**Starfall: Helios Reach** — a Starfield-inspired first-person space RPG set on the alien frontier world *Vesper*.

> **v0.2.1 — mobile performance & adaptive resolution.** The playable v0.2.0 surface loop now runs tuned for phones:
> Android defaults to a new **MOBILE** preset (`0.62` render scale, 2 short shadow cascades, 8+2 lights, 22 m grass,
> low-cost sky and 64² IBL bake) while keeping shadowed sun, bloom, ACES, IBL, water, particles and FXAA. A
> `PerformanceGovernor` adapts render scale from raw frame time, the pause menu `GRAPHICS: <preset>` row switches
> presets live, and low tiers use cheaper sky/cloud/gas-giant + prefilter shader paths. Vesper Orbit flight (v0.3) and
> Netty multiplayer with passphrase lobby (v0.4) remain on the roadmap: see [docs/ROADMAP.md](docs/ROADMAP.md).

![Starfall: Helios Reach — Helios Outpost with HUD](docs/screenshots/game_hud.png)

| | |
| --- | --- |
| ![](docs/screenshots/game_combat.png) Combat in the Dawn Expanse | ![](docs/screenshots/game_scanner.png) Scanner overlay at the Monolith Basin |
| ![](docs/screenshots/game_inventory.png) Pathfinder inventory | ![](docs/screenshots/game_title.png) Title screen over the live vista |
| ![](docs/screenshots/outpost.png) Helios Outpost (Aurora-7 on pad) | ![](docs/screenshots/monolith.png) Monolith ring at golden hour |

All screenshots are real frames rendered by the engine through Mesa llvmpipe at 1280×720 — no mockups, no retouching.

## Play it

```bash
./gradlew :tools:assetgen:run                      # regenerate procedural textures/models/fonts (~10 s)
./gradlew :desktop:run                             # interactive game (Title -> Enter/Click -> play)
./gradlew :android:assembleDebug                   # Android APK -> android/build/outputs/apk/debug/
# deterministic harness captures (headless friendly; see scripts/render-gallery.sh):
./gradlew :desktop:run --args="--script hud --shot out.png --width 1280 --height 720 --frames 4"
./gradlew :desktop:run --args="--view outpost --shot vista.png --width 1280 --height 720 --frames 6"
# any preset (MOBILE|LOW|MEDIUM|HIGH|ULTRA); desktop/harness default is HIGH, Android defaults to MOBILE:
./gradlew :desktop:run --args="--script hud --quality MOBILE --shot mobile.png --width 1120 --height 630 --frames 3"
```

### Controls (keyboard + mouse — primary on desktop and Android)
| Action | Binding |
| --- | --- |
| Move / look | `W A S D` / mouse (captured cursor; pointer capture on Android) |
| Sprint / jump / crouch / thruster dash | `Shift` / `Space` / `Left Ctrl` / `X` (dash costs 18 energy, 1.15 s cooldown) |
| Fire / aim down sights / charged shot | `LMB` / `RMB` / `F` (4 rounds, 88 damage) |
| Reload / interact / scanner | `R` (or auto when empty) / `E` / hold `Q` |
| Inventory / pause | `Tab` / `Esc` (also Android Back) |
| Mining cutter | Look at a crystal cluster (prompt) and hold `LMB` (~2.8 s, no ammo used) |
| Menus | `W/S` or mouse hover + `Enter`/click; `Esc` resumes/closes |
| Graphics preset (pause menu) | `GRAPHICS: <preset>` — `Enter`/click cycles `MOBILE → LOW → MEDIUM → HIGH → ULTRA`, `Left`/`Right` step; applies live |

Touch: on Android a virtual stick (left), drag-look (right) and FIRE / ADS / JUMP / RELOAD / DASH / USE / SCAN / pause
buttons appear automatically when a finger is used and no hardware mouse is active.

## Mobile performance & graphics presets (v0.2.1)

| Preset | Render scale | Shadows | SSAO / shafts | Lights | Grass / ambient / FX | Sky & IBL | Post |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **MOBILE** (Android default) | 0.62 | 2 cascades, 1024, 65 m | off / off | 8 pt / 2 sp | 22 m / 10 / 0.5× | low-cost sky, 64² cube, 4 mips, 32 samples, 64² BRDF | bloom + exposure + FXAA + sharpen, no CA/grain |
| **LOW** | 0.70 | 2 cascades, 1024, 90 m | off / off | 12 / 4 | 26 m / 16 / 0.65× | low-cost sky, 64² cube, 4 mips, 32 samples, 64² BRDF | as MOBILE |
| **MEDIUM** | 0.85 | 3 cascades, 1024, 120 m | on / off | 16 / 8 | 32 m / 32 / 0.85× | full sky, 96² cube, 5 mips, 48 samples, 128² BRDF | full |
| **HIGH** (desktop/harness default) | 1.00 | 4 cascades, 1536, 160 m | on / on | 24 / 12 | 38 m / 48 / 1.0× | full sky, 128² cube, 6 mips, 64 samples, 128² BRDF | full |
| **ULTRA** | 1.00 | 4 cascades, 2048, 190 m | on / on | 24 / 12 | 46 m / 64 / 1.25× | full sky, 128² cube, 6 mips, 96 samples, 128² BRDF | full + sharpen |

- **Dynamic resolution (`PerformanceGovernor`)**: while playing, average raw frame time over 1 s windows; slower than
  42 fps (Android) / 55 fps (desktop) lowers render scale by 0.08, comfortably faster (< 0.78× target) raises it by
  0.05, clamped to `[0.45, preset base]`. One-off hitches (> 0.5 s) are ignored, so asset loads/GC pauses don't zap
  sharpness. `Renderer.setRenderScale` only reallocates screen targets when the rounded size changes.
- **Live switching**: pause → `GRAPHICS: <preset>` rebuilds only what changed (shadow array, IBL cubemaps, screen
  targets), updates grass radius/ambient particles/FX budgets and resets the governor to the new base. Android caps
  foreground FPS at 60; desktop harness stays deterministic (governor runs in interactive play only).
- **Cheaper low-tier shaders**: single star layer + hash galaxy band, one-fbm clouds with directional lighting, cheaper
  gas-giant bands, and quality-scaled GGX prefilter sample counts (`env_prefilter`). All 25 shader programs still
  compile under real GLES 3.0.
- **llvmpipe check (1120×630, software GL)**: HIGH Helios Outpost ~1.76 s/frame (≈968k tris) vs MOBILE ~1.15 s/frame
  (≈581k tris, 694×391 internal, 376 vs 752 shadow draws); MOBILE smoke renders pass image QC 6/6. See
  [docs/RENDERING.md](docs/RENDERING.md) for details.

## What is implemented (v0.2.0)

| Area | Delivered |
| --- | --- |
| **Renderer** | Deferred HDR PBR pipeline: RGBA16F G-buffer + depth, 4-cascade CSM shadows (PCF, texel snapping, cascade blend), GGX PBR with sun + 24 point/12 spot lights, IBL baked from the analytic sky (sky cubemap, irradiance, GGX prefilter chain, BRDF LUT), SSAO + bilateral blur, physically based bloom, GPU auto-exposure, sun shafts, ACES tonemap + grade, FXAA; analytic sky with clouds, stars, ringed gas giant and moon; water, soft particles, GPU skinning, instanced wind grass, forward viewmodel pass; quality presets with render scale and float-format fallback |
| **GLES 3.0** | Single shader source per pass compiles for Android (`#version 300 es`) and desktop (`#version 330 core`); 25/25 programs compile+link under real EGL-surfaceless GLES 3.0 (`tools/glslcheck`) |
| **World** | *Vesper Frontier*: deterministic 896 m open region, 5 named regions, 64 m streamed terrain chunks (3 LODs + skirts), splat-mapped PBR terrain with triplanar rock and glowing cobalt veins, cobalt lake, Helios Outpost with the Aurora-7, crashed freighter *Meridian*, monolith ring, crystal fields, instanced grass, lights, embers/dust |
| **Gameplay (`engine:gameplay`)** | Headless-testable simulation: KBM-first input layer (`InputState`/`GameAction`/binds, auto edge detection, Android relative-mouse provider, touch overlay logic); `PlayerController` (accelerated walk/sprint/crouch, jump, energy dash, capsule-vs-world collision + step-up, head bob, landing dip, recoil/FOV kick); VK-7 Pulse Rifle (24-round cell, 620 RPM hitscan, spread bloom, recoil, ADS FOV + tighter spread, 1.55 s reload, charged alt-fire, crits); Sentinel Frame AI (IDLE → ALERT → CHASE → ATTACK slam, HIT stagger, DEAD; LOS checks, box collision) and Wisp drones (orbit, strafe, hitscan bolts blocked by cover); mining cutter on crystal deposits; interaction system (relay terminal, 4 survey beacons, Monolith shrine, Aurora-7, ore nodes); RPG stats (health/shield regen/energy, XP, level-ups), inventory, loot pickups with magnet + effects; five-quest chain (Signal Lost → Survey the Frontier → Ore Run → Echoes of the Builders → Silence the Wardens) with XP rewards and victory state; JSON save/load (`SaveCodec`) |
| **Presentation (`engine:ui`, `engine:audio`, `game`)** | HUD: dynamic crosshair, hit markers/kill ring, reload + mining rings, vitals bars, ammo, level/XP, region header, compass with cardinal ticks and interactable pings, quest tracker, interaction prompts, event feed, scanner overlay with projected enemy brackets/HP bars and interactable markers, damage flash; screens: title, pause (Resume / `GRAPHICS: <preset>` live cycle / Save / Quit with KBM + mouse + touch), inventory/character sheet, death, victory; skinned Sentinels animated with real pose evaluation (idle/run/attack/hit/death), hovering Wisps, first-person VK-7 viewmodel with sway/bob/ADS/recoil/muzzle flash light, plasma tracers, impact sparks, dust, explosions, dash trails; 27 procedurally synthesized sound effects + wind ambience played through LibGDX audio |
| **Android** | GLES 3.0 launcher, audio enabled, wakelock, immersive landscape, render under cutout; `MOBILE` default preset, 60 fps foreground cap, adaptive render scale via `PerformanceGovernor`, live preset switching in pause; hardware-mouse pointer capture + `AXIS_RELATIVE_X/Y` forwarding (`AndroidMouseDelta`), Back key handled as Escape, touch overlay auto-appears for fingers; APK packages arm64-v8a + armeabi-v7a natives, shaders and generated assets (verified by `scripts/verify-apk.sh`) |
| **Assets** | 100% procedural: 15 PBR material sets, 22 GLB models (incl. skinned Sentinel Frame with 6 clips), grass card, JetBrains Mono regular/bold font atlases; glTF 2.0 loader (materials, skins, animations), PNG/HDR loaders |
| **Verification** | 63 JUnit tests (core 17, assets 5, render 11 incl. 5 `PerformanceGovernor` + 4 `QualitySettings`, physics 5, world 5, gameplay 15, audio 2, ui 3), 25/25 GLES shader checks, 16 deterministic 1280×720 screenshots (8 vistas + 8 gameplay/menu scripts) passing image QC + 5 HIGH smoke renders + 6 MOBILE smoke renders (vistas/gameplay) passing QC, `scripts/verify-headless.sh`, `scripts/verify-apk.sh`, desktop distribution |

## Honest scope
v0.2.1 is a real, playable **single-region vertical slice** tuned for phones: one on-foot zone, two enemy archetypes,
one weapon, five quests, no orbit flight, no multiplayer, no hand-authored art/audio, and screenshots come from
software rendering (no GPU on the build host). Mobile gains have not been profiled on a physical phone from this
environment (no authorized ADB device), so the governor defaults are validated by unit tests + llvmpipe relative
timings. Gameplay/multiplayer/art targets and the gap analysis are in [docs/ROADMAP.md](docs/ROADMAP.md).

## Documentation
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/RENDERING.md](docs/RENDERING.md) · [docs/WORLD.md](docs/WORLD.md)
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) (implemented mechanics, tunings, next steps) · [docs/ROADMAP.md](docs/ROADMAP.md)
- [AGENTS.md](AGENTS.md) · [CHANGELOG.md](CHANGELOG.md) · MIT License
