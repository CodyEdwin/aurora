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

## Current status (v0.1.0)
- Implemented: engine-core, engine-assets, engine-render, engine-physics, engine-world, game harness + vista renderer,
  android APK packaging, tools/assetgen, tools/glslcheck, tools/qc. See docs/ROADMAP.md for the gap analysis.
- Playable gameplay, UI, audio, orbit scene and networking are designed in docs/GAMEPLAY.md but NOT yet implemented;
  `engine:gameplay`, `engine:ui`, `engine:audio` are scaffolds. Put new engine code in the owning `engine:*` module,
  never in `game`, and new gameplay content only through `WorldLayout`/data so physics, rendering and netcode agree.

## Verification
- `./gradlew test` — unit + simulation tests.
- `./gradlew :tools:glslcheck:run` — real EGL/GLES 3.0 shader compilation of every shader pair.
- `scripts/verify-headless.sh` — deterministic screenshots + image QC + benchmark (uses weston/Xwayland).
- `./gradlew :android:assembleDebug && scripts/verify-apk.sh` — APK build + badging/asset inspection.
