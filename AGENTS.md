# AGENTS — aurora

Binding instructions for humans and AI agents working on Aurora Engine / Starfall: Helios Reach.

## Overview
- **Aurora Engine** — Java 21 (source level 17), LibGDX 1.14.2, Gradle 8.13 Groovy DSL multi-project.
- **Android is the primary target**: GLES 3.0, hardware keyboard + mouse primary input, touch secondary.
  Desktop (LWJGL3, OpenGL 3.3 core) is the secondary target and the development/verification host.
- **Everything is generated**: textures, glTF/GLB models, animations, sounds and the world are produced by
  `tools:assetgen` and runtime generators; `assets/generated/` is git-ignored.

## Rules
- Keep `engine:*` modules game-agnostic; game content lives in `game` (`Starfall: Helios Reach`).
- Shaders live in `engine/render/src/main/resources/shaders` and must be valid under **GLES 3.0**
  (`#version 300 es` prelude) and desktop **GL 3.3 core** (`#version 330 core` prelude) from one body.
  Only GLES-3.0-safe GL30 calls are allowed in engine code.
- Update tests alongside code. `./gradlew test` must pass before every commit that touches code.
- Android builds use `local.properties` (`sdk.dir=/root/android-sdk`) and the arm64 `aapt2` override in
  `gradle.properties`. Keep memory settings low (build host has ~3 GB RAM).
- Do not commit `assets/generated/`, `local.properties`, build outputs or screenshots under `desktop/`.

## Current status (v0.2.2)
- Implemented: engine-core, engine-assets, engine-render, engine-physics, engine-world, engine-gameplay (input,
  player controller, VK-7 weapon, enemy AI, interactions/mining, RPG/quests/save, SurfaceSimulation), engine-ui
  (UiBatch, FontAtlas, Hud, Screens), engine-audio (Synth/SoundBank/AudioSystem), game (SurfaceSession + StarfallGame
  state machine + `--script` harness), android (GLES3 + audio + pointer capture/relative mouse + touch overlay),
  tools/assetgen, tools/glslcheck, tools/qc.
- v0.2.1 performance pass: `MOBILE` preset defaults on Android, `PerformanceGovernor` (engine:render, pure logic)
  drives `Renderer.setRenderScale` during interactive play, pause-menu `GRAPHICS: <preset>` switches presets live via
  `Renderer.setQuality` + `SurfaceSession/SurfaceScene.applyQuality`, `common/sky.glsl` `uLowCostSky` cheap path,
  quality-scaled IBL bake sizes and `env_prefilter` sample count. Quality tuning lives in `QualitySettings` presets.
- Keep simulation pure (no GL/Gdx.app) inside engine:gameplay so tests and the headless harness run identical code.
  New gameplay content goes through `WorldLayout`/data so physics, rendering, AI and (future) netcode agree.
- Not yet implemented: Vesper Orbit (v0.3), Netty multiplayer + relay + passphrase lobby (v0.4). See docs/ROADMAP.md.
- Harness scripts: `--script title|hud|combat|scanner|inventory|pause|victory|death --shot out.png`; vistas via `--view`.
  `--quality MOBILE|LOW|MEDIUM|HIGH|ULTRA` overrides the preset (desktop/harness default HIGH, Android default MOBILE).
- Unit tests: 69 (render: 16 incl. PerformanceGovernor/QualitySettings/FrameStats, ui: 3, gameplay: 16, core: 17,
  assets: 5, physics: 5, world: 6, audio: 2).
- Real device available over ADB: `adb -s 127.0.0.1:5555` (moto g play 2026, MT6835, Mali-G57 MC2, Android 16,
  1604×720). Root on-device commands: `adb shell su -c ...` or `sudo chroot /proc/1/root /system/bin/...` from the
  Arch userspace (KernelSU). adbd TCP can be re-enabled with `setprop service.adb.tcp.port 5555` + restart adbd; the
  host key is already in `/data/misc/adb/adb_keys`. Performance telemetry: `adb logcat -s AuroraPerf Aurora
  AuroraAndroid`; force a startup preset by writing `quality_override.txt` into the app files dir
  (`/data/user/0/com.codyedwin.aurora/files/`).
- v0.2.2 device fixes: `Launcher` applies edge-to-edge cutout mode on Android 15+, registers
  `setOnCapturedPointerListener` for captured mouse look/buttons (`AndroidMouseDelta` implements `MouseDeltaProvider`
  + `MouseButtons`), `GdxInputSource` inverts Y, always writes movement axes and drains look deltas. Engine perf:
  `EnemySystem` distance-gated LOS, `GpuModel` material-merged primitives, renderer terrain/skinned culling, shadow
  cascade caster culling + `uShadowCascadeCount`, fast `TerrainChunk` grid-normal builds + nearest-first streaming.

## Verification
- `./gradlew test` — unit + simulation tests.
- `./gradlew :tools:glslcheck:run` — real EGL/GLES 3.0 shader compilation of every shader pair.
- `scripts/verify-headless.sh` — deterministic screenshots + image QC + benchmark (uses weston/Xwayland).
- `./gradlew :android:assembleDebug && scripts/verify-apk.sh` — APK build + badging/asset inspection.
