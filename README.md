# Aurora Engine — Starfall: Helios Reach

**Aurora** is an Android-first **Java + LibGDX** game engine with a modern **deferred HDR PBR renderer**, built for
**Starfall: Helios Reach** — a Starfield-inspired space RPG set on the alien frontier world *Vesper* and in orbit above it.

> **v0.1.0 status:** the renderer, procedural asset pipeline, open world "Vesper Frontier", physics queries, Android APK
> packaging and deterministic screenshot/QC harness are implemented and verified. Full FPS gameplay, UI, orbit flight and
> the Netty multiplayer layer are specified in [docs/ROADMAP.md](docs/ROADMAP.md) and not part of this release yet —
> this release is the engine + world foundation. See [Honest scope](#honest-scope) below.

![Starfall: Helios Reach — Aurora-7 on the landing pad at Helios Outpost](docs/screenshots/title.png)

| Region | Screenshot |
| --- | --- |
| Helios Outpost (Aurora-7 on the pad) | ![](docs/screenshots/outpost.png) |
| Monolith Basin (alien ring at golden hour) | ![](docs/screenshots/monolith.png) |
| Dawn Expanse (teal grassland, gas giant) | ![](docs/screenshots/dawn_expanse.png) |
| Cobalt Flats (crystal terraces at sunset) | ![](docs/screenshots/cobalt_flats.png) |
| Lake (refraction, fresnel, glints, shore foam) | ![](docs/screenshots/lake.png) |
| Meridian Wreck (crashed freighter canyon) | ![](docs/screenshots/wreck.png) |

All screenshots are real frames rendered by the engine through Mesa llvmpipe (software OpenGL) at 1280×720 — no mockups,
no post-editing.

## What is implemented (v0.1.0)

| Area | Delivered |
| --- | --- |
| **Renderer** | Deferred HDR pipeline (RGBA16F MRT + depth), 4-cascade CSM shadows (PCF, texel snapping, cascade blend), GGX PBR with sun + 24 point + 12 spot lights, IBL prefiltered from the analytic sky (cubemap, irradiance, GGX prefilter chain, BRDF LUT), SSAO + bilateral blur, physically-based bloom mip chain, GPU auto-exposure, sun shafts, ACES tonemap + colour grade (saturation/contrast/temperature/tint/vignette/grain/chromatic aberration/sharpen), FXAA, analytic Rayleigh-style sky with clouds, stars, a **ringed gas giant and moon**, height/distance fog, water (wave normals, refraction, depth absorption, fresnel reflections, sun glints, foam), soft particles (additive + alpha), forward path for the viewmodel, quality presets LOW/MEDIUM/HIGH/ULTRA with render-scale and feature toggles, float-render-target probe with RGBA8 fallback |
| **GLES 3.0** | One shader body per pass; `#version 330 core` (desktop) / `#version 300 es` + precision (Android) preludes; every shader pair (25/25) compile+links in a real EGL-surfaceless GLES 3.0 context via `tools/glslcheck`; renderer restricted to GLES-3.0-safe GL30 calls |
| **World** | *Vesper Frontier*: deterministic 896 m open region with five named regions (Dawn Expanse, Cobalt Flats, Helios Outpost, Meridian Wreck, Monolith Basin), analytic terrain (mesas, terraces, canyon, lake basin, mountain rim), 64 m streamed chunks with 3 LODs + skirts, splat-mapped PBR terrain (regolith, alien grass, triplanar basalt, glowing cobalt ore) with anti-tiling, cobalt lake, instanced wind-animated grass (~2.3k clumps near camera), hand-placed outpost (landing pad, Aurora-7, hab domes, hub, comms tower, solar arrays, cargo, terminal, beacons), crashed freighter, monolith ring + arch, crystal clusters, alien trees, rocks, 19 enemy spawn markers, 50+ lights (nearest 20 flicker in-scene), ember/dust particles, golden-hour sun palette |
| **Assets** | 100% procedural & first-party: `tools:assetgen` generates 15 tileable PBR material sets (albedo, normal, roughness/metal/AO/height mask, emissive), 22 glTF 2.0 binary models (including the skinned **Sentinel Frame** robot with 6 animations), grass card, JetBrains Mono UI font atlases; engine loads glTF/GLB (meshes, PBR materials, skins, animations, hierarchy), PNG and Radiance HDR |
| **Core** | Archetype ECS (deferred destroy, cached typed queries, 1–4 component iteration, hierarchy transforms), typed event bus, service registry, frame clock, deterministic RNG (xoshiro256**), Perlin/Worley/fBm/ridged/tileable noise, AABB/frustum/easing, JSON snapshot IO |
| **Physics** | Analytic heightfield + yaw-oriented box colliders, ray casts (terrain + boxes), ground queries with step-up, capsule-vs-box horizontal push-out/slide, line-of-sight |
| **Android** | `:android:assembleDebug` produces `android-debug.apk` (22 MB) with `useGL30`, immersive landscape, `uses-gl-es 0x30000`, arm64-v8a + armeabi-v7a `libgdx.so`, all shaders + generated assets packaged (verified by `scripts/verify-apk.sh`) |
| **Verification** | 33 JUnit tests across core/assets/render/physics/world, 25/25 GLES shader checks, deterministic headless screenshot harness (9 vistas), image QC (`tools/qc/ImgCheck.java`), APK verification |

## Quick start

```bash
# 1. Generate procedural assets (also runs automatically before desktop/Android builds)
./gradlew :tools:assetgen:run

# 2. Render a vista (needs a display; headless recipe below)
./gradlew :desktop:run --args="--view title --shot out.png --width 1280 --height 720 --frames 6"
#    views: outpost, title, dawn_expanse, cobalt_flats, lake, wreck, monolith, overview

# 3. Headless (no GPU / no monitor): weston + Xwayland + llvmpipe
scripts/render-gallery.sh docs/screenshots 1280 720
scripts/verify-headless.sh          # GLES shader check + smoke renders + QC + unit tests

# 4. Android APK
./gradlew :android:assembleDebug && scripts/verify-apk.sh
```

Requires JDK 21 (source level 17) and a local Android SDK (`local.properties`: `sdk.dir=/root/android-sdk`; arm64 aapt2
override is preconfigured in `gradle.properties` for the build host).

### Desktop harness flags
`--view <name>` · `--shot <png>` · `--width/--height <px>` · `--frames <n>` · `--quality LOW|MEDIUM|HIGH|ULTRA` ·
`--noshadows` · `--debugshadow`

## Honest scope

"AAA graphics like Starfield/GTA" is a production-scale goal (hundreds of artists, a decade of engine work, bespoke
content pipelines). What v0.1.0 delivers is a **real modern deferred renderer and a living, explorable open-world
slice** built entirely from code — with the techniques that make modern games look modern (HDR, PBR, IBL, CSM, SSAO,
bloom, auto-exposure, ACES, volumetrics-ish shafts, atmospheric sky). What is **not** here yet: first-person gameplay,
weapons, enemies, UI/menus, orbit flight, multiplayer lobby/relay, touch controls, audio, and hand-authored art. The
full gap analysis and next milestones are in [docs/ROADMAP.md](docs/ROADMAP.md).

## Documentation

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — modules, data flow, ECS, physics, harness
- [docs/RENDERING.md](docs/RENDERING.md) — pipeline diagram, passes, shader inventory, GLES strategy, quality presets
- [docs/WORLD.md](docs/WORLD.md) — Vesper Frontier regions, landmarks, terrain formula, scattering
- [docs/GAMEPLAY.md](docs/GAMEPLAY.md) — target gameplay design & current status (roadmap)
- [docs/ROADMAP.md](docs/ROADMAP.md) — gap analysis vs Starfield / Creation Engine 2 and milestone plan
- [AGENTS.md](AGENTS.md) — contributor/agent rules · [CHANGELOG.md](CHANGELOG.md)

MIT licensed. Built with [LibGDX](https://libgdx.com).
