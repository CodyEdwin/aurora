# Aurora Renderer

Single deferred HDR pipeline using only GLES-3.0-safe `GL30` calls (runs on Android GLES 3.0 and desktop GL 3.3 core).

## Pass order
1. **Shadow pass** — 4 cascades in a `DEPTH24` 2D-array texture with hardware-compared `sampler2DArrayShadow`. Practical
   split scheme (λ = 0.72), sub-frustum corners fitted per cascade, square extent rounded to texel grid, bias + normal
   offset, 3×3 rotated PCF, blend into the next cascade near splits, fade-out at max distance.
2. **G-buffer** (`RGBA16F` × 3 + `DEPTH24`):
   - RT0: albedo (linear) + metallic
   - RT1: octahedral world normal (RG) + roughness + material AO
   - RT2: emissive (HDR) + 1
   - Geometry: instanced static meshes (`geometry.vert/frag`), GPU-skinned characters up to 32 bones
     (`geometry_skin.vert/frag`), terrain (`terrain.vert/frag`), alpha-cutout wind foliage (`foliage.vert/frag`).
3. **SSAO** (half-res) — 16-sample hemisphere kernel oriented by the G-buffer normal with interleaved-gradient-noise
   rotation; depth-aware 5×5 bilateral blur.
4. **Environment bake** (on first frame / sun movement) — analytic sky → RGBA16F cubemap (128² on HIGH/ULTRA, 96²
   MEDIUM, 64² LOW/MOBILE) → 16² irradiance convolution (cosine-weighted 98 taps) → GGX prefiltered specular chain
   (6/5/4 mips, 64/96/48/32 importance samples per texel, honours `uPrefilterSamples`) → split-sum BRDF LUT (128² or
   64²). All bake sizes come from `QualitySettings` and are rebuilt by `Renderer.setQuality` when they change.
5. **Deferred lighting** (`lighting.frag`) — reconstructs world position from depth, evaluates Cook-Torrance GGX
   (Smith height-correlated visibility, Schlick Fresnel) for the sun (shadowed) and 24 point / 12 spot lights with
   windowed inverse-square attenuation, adds IBL ambient/reflections modulated by SSAO, emissive, analytic exponential
   height fog with sun in-scattering, and renders the analytic sky where depth == far.
6. **Transparent pass** (into `hdrScene` sharing the G-buffer depth):
   - water: 4-octave scrolling height field → normal, screen-space refraction (scene-colour sampling with distortion
     rejection), Beer–Lambert absorption over thickness, fresnel blend to prefiltered environment reflection, GGX-ish
     sun glint, shore + wind-streak foam, `discard` when behind opaque geometry
   - particles: instanced camera-facing billboards, procedural soft disc/core shapes, depth-fade soft particles,
     additive (embers) and premultiplied-alpha (dust) batches
   - forward PBR viewmodel (`forward.vert/frag`: sun + IBL + local muzzle light)
7. **Post** — bloom: 13-tap down chain (6 levels, soft-knee threshold on first pass) + 9-tap tent up chain added to
   each level; luminance: 4×4 log-luma downsample to 64², 64²→1 reduction, 1×1 ping-pong adaptation
   (`key / avgLum * 2^EV`); sun shafts: 24-tap radial blur of bright samples toward the projected sun (half-res);
   composite: optional sharpen + bloom + shafts, exposure, ACES fitted (Stephen Hill RRT+ODT), sRGB encode, grading
   (temperature/tint/contrast/saturation), vignette, film grain, chromatic aberration; FXAA 3.11-style pass to the
   back buffer (bilinear blit when FXAA is off).

## Shader inventory (`engine/render/src/main/resources/shaders`)
| Pass | Files |
| --- | --- |
| Common | `common/{math,pbr,shadow,fog,sky,gbuffer}.glsl` (include-guarded) |
| Geometry | `geometry.vert/frag`, `geometry_skin.vert/frag`, `terrain.vert/frag`, `foliage.vert/frag`, `forward.vert/frag` |
| Shadows | `shadow.vert/frag`, `shadow_skin.vert/frag` |
| Fullscreen/post | `fullscreen.vert` + `lighting`, `ssao`, `ssao_blur`, `bloom_down`, `bloom_up`, `luminance`, `luminance_reduce`, `exposure`, `shafts`, `composite`, `fxaa` |
| Environment | `env_sky`, `env_irradiance`, `env_prefilter`, `env_brdf` |
| Transparent/UI | `water.vert/frag`, `particle.vert/frag`, `ui.vert/frag` |

## GLES / desktop strategy
- Shader bodies omit `#version` and precision lines, use `in/out`, `texture()`, `layout(location=N)`.
  `ShaderPreprocessor` prepends `#version 330 core` (desktop) or `#version 300 es` + highp precision statements
  (Android), and expands `#include` with cycle detection.
- `tools/glslcheck` (C, EGL surfaceless + GLES 3.0) mirrors the include expansion + GLES prelude, compiles and links
  every pair. `tests` and `scripts/verify-headless.sh` run it; 25/25 programs pass.
- Only GLES-3.0 core calls are used (`glTexImage2D`, `glDrawBuffers`, `glFramebufferTextureLayer`,
  `glDrawElementsInstanced`, `glVertexAttribDivisor`, `glGenerateMipmap`, `glBlitFramebuffer`, 2D-array depth textures).
  No compute shaders, geometry shaders, SSBOs, UBOs or `textureLod` in vertex shaders beyond ES 3.0 rules.
- `GlCapabilities.probe()` tests RGBA16F/RGBA32F/RG16F/R16F framebuffer completeness on a 4×4 target; the renderer
  falls back to RGBA8 HDR targets when half-float render targets are unsupported.

## Style knobs (`Environment` + `QualitySettings`)
- Sun elevation/azimuth drive the whole palette (night → golden hour → noon): zenith/horizon/sun/sunset/cloud/fog
  colours are derived per frame. `Environment.space = true` switches to a deep-space palette.
- Sky bodies: procedural ringed gas giant (turbulent bands, storm oval, limb glow, terminator, ring plane with gap,
  occlusion of far ring half behind the planet) and a phase-lit moon; parameters via `gasGiant*` fields.
- Presets (cheapest → most expensive):

  | Preset | Render scale | Shadows | SSAO / shafts | Lights (point/spot) | Grass / ambient / FX | Sky & IBL | Post |
  | --- | --- | --- | --- | --- | --- | --- | --- |
  | `MOBILE` (Android default) | 0.62 | 1 cascade, 1024, 55 m | off / off | 8 / 2 | 22 m / 10 / 0.5× | low-cost sky, 64² cube, 4 mips, 32 samples, 64² BRDF | bloom, auto-exposure, FXAA, sharpen; no CA/grain |
  | `LOW` | 0.70 | 2 cascades, 1024, 90 m | off / off | 12 / 4 | 26 m / 16 / 0.65× | low-cost sky, 64² cube, 4 mips, 32 samples, 64² BRDF | + sharpen, no CA/grain |
  | `MEDIUM` | 0.85 | 3 cascades, 1024, 120 m | on / off | 16 / 8 | 32 m / 32 / 0.85× | full sky, 96² cube, 5 mips, 48 samples, 128² BRDF | full post |
  | `HIGH` (desktop default) | 1.00 | 4 cascades, 1536, 160 m | on / on | 24 / 12 | 38 m / 48 / 1.0× | full sky, 128² cube, 6 mips, 64 samples, 128² BRDF | full post |
  | `ULTRA` | 1.00 | 4 cascades, 2048, 190 m | on / on | 24 / 12 | 46 m / 64 / 1.25× | full sky, 128² cube, 6 mips, 96 samples, 128² BRDF | full post + sharpen |

  Individual flags still exist for bloom/auto-exposure/FXAA/CA/grain/vignette/water/particles/shadows/SSAO/shafts.
  Distance budgets: terrain `viewDistance` 200/250/300/345/345 m, static `propDrawDistance` 150/200/450/1000/1200 m
  and `terrainBuildBudget` 1/1/2/3/3 chunks per frame for MOBILE/LOW/MEDIUM/HIGH/ULTRA.
- Low-cost sky (`uLowCostSky = 1` on `MOBILE`/`LOW`): single star layer + hash galaxy band instead of 2 layers + fbm3,
  one-fbm clouds with a directional second lookup instead of the 5-fbm shape/high/toward path, and single-fbm gas
  giant bands. The look (ringed gas giant, moon, gradient, sun disc, horizon haze) is preserved.

## Mobile performance & dynamic resolution
- **Adaptive render scale (`PerformanceGovernor`, `engine:render`)**: pure logic, 1 s sampling windows. Slow window
  (avg frame time > target: 42 fps Android / 55 fps desktop) lowers the scale by 0.08; fast window (avg < 0.78×target,
  hysteresis band between) raises it by 0.05; clamped to `[0.45, preset.renderScale]` (0.50 desktop). Single frames
  longer than 0.5 s (asset load, GC, backgrounding) are ignored, zero/negative samples are ignored, and `reset(base)`
  (new game, preset switch) restores the preset base scale.
- **`Renderer.setRenderScale(float)`**: dynamic resolution without touching the preset; only screen-sized targets are
  reallocated (and only when the rounded pixel size changes). The scale never exceeds the preset's base scale.
- **Runtime quality switching**: `StarfallGame` pause menu row `GRAPHICS: <preset>` cycles live
  (`renderer.setQuality` → shadow array/IBL rebuild only when sizes changed, `SurfaceSession.applyQuality` → grass
  radius/ambient particles/FX budgets) and resets the governor to the new preset base. Android defaults to `MOBILE`
  and caps foreground FPS at 60; desktop/harness defaults to `HIGH` (`--quality MOBILE|LOW|MEDIUM|HIGH|ULTRA`).
- **Measured on real hardware (v0.2.2, moto g play 2026: MediaTek MT6835, Mali-G57 MC2, 1604×720, Android 16):**
  before v0.2.2, MOBILE gameplay sat at 3–6 fps (175–240 ms/frame) at 722×324 because the frame was CPU-bound:
  `EnemySystem` spent ~55 ms/frame in always-on terrain LOS ray-marches for every enemy, and ~816 G-buffer + 1614
  shadow draws dominated the renderer (draw-call/driver overhead, not fill rate — the GPU stayed near idle clocks).
  v0.2.2 fixes (see below) bring MOBILE gameplay to **44–54 fps (avg 19–23 ms, p95 22–36 ms)** at 722–802 px wide
  internal resolution with ~120 draws, ~100 shadow draws and ~135k triangles; ULTRA with adaptive scaling runs
  ~24–30 fps. Live logs (`logcat -s AuroraPerf`) report fps, avg/p95/max frame ms, render scale, resolution, state,
  per-section CPU timings and player position/yaw every 2 s.
- **CPU-side changes that mattered on device (v0.2.2):**
  - `EnemySystem.update`: LOS only when within `max(aggroRange, maxAttackRange) + 1 m`; sentinel ground-height
    queries only while chasing (was every enemy every frame).
  - `GpuModel.upload` merges primitives sharing a material (Sentinel Frame 51 → 7); `SurfaceSession` skips enemy
    draw/skinning beyond 140 m; prop/terrain distance budgets come from `QualitySettings`; `TerrainStreamer` builds
    nearest chunks first.
  - `Renderer` frustum-culls terrain chunks in the G-buffer pass and submits only static batches / terrain / skinned
    instances that lie within each shadow cascade's range (`batchNearCamera` scan of instance translations).
  - `common/shadow.glsl` takes `uShadowCascadeCount` so 1–3 cascade presets never sample absent layers.
  - `TerrainChunk.build` samples each grid height once, derives normals from the height grid (reused for splat
    weights) and copies edge vertices for skirts: ~170 ms → ~6–15 ms per LOD0 chunk on the phone; skirts and
    nearest-first streaming removed the 150–220 ms terrain hitch while walking.
- **llvmpipe (desktop build host, 1120×630):** HIGH smoke renders ~1.6–1.7 s/frame; MOBILE ~0.8–1.3 s/frame with
  92 vs 722 draws and 104k–165k vs 475k–626k triangles. Image QC still passes (gallery 16/16, smoke 21/21,
  MOBILE 6/6) — visuals are unchanged apart from grid-derived terrain normals.


## Vesper Orbit rendering (v0.3.0)
- `OrbitScene` configures `Environment.space = true`, clouds/bodies off, sun elevation 42° / azimuth 142°, fixed
  exposure (`autoExposure = false`, bias EV 0.85 → ~1.8× fixed) because auto-exposure treats a black starfield as
  underexposed and drives adaptation to its maximum, lifting space to grey-blue and blowing out ships/planets.
  `Renderer.postPass` now uses `quality.autoExposure && env.autoExposure`.
- Deep-space palette (`Environment.updateSpace`): near-black zenith `(0.005, 0.008, 0.018)`, navy horizon
  `(0.016, 0.024, 0.046)`, faint galactic ground glow `(0.005, 0.008, 0.016)`; stars + analytic galaxy band from
  `common/sky.glsl`; sun disc and nebula band read through the same deferred lighting pass (no new shaders → 25/25
  GLES 3.0 programs unchanged).
- `planet_vesper.glb`: unit sphere (64×40) + latitude torus bands + polar caps with flat PBR materials
  (`vesper_ocean` teal, `vesper_land` ochre, `vesper_clouds` pale) scaled to radius 2400 m at `(0, -2560, 0)`.
- Player ship = blueprint cells × 2.35 m spacing, each cell drawn with its `ship_<module>.glb` (9 procedural module
  models, forward -Z, emissive engine/glow accents, merged per material by `GpuModel.upload`). Raider fighters use
  `raider_fighter.glb`; relay station `relay_station.glb` ×3.4 rotating; asteroids `asteroid.glb` scaled per radius.
- Orbit scene stats in the `orbit` smoke capture: ~50 draws, ~128k triangles (vs ~475k for surface gameplay), 1 light
  (sun) — mobile-friendly by construction. Chase camera: near 0.35, far 14000, FOV 66–83 by throttle/boost.
- FX: additive particles for pulse bolts, impact sparks, explosions, engine trail (capped at 420 particles).
- **v0.4.0 shared orbit & hangar bay:** `OrbitScene` draws remote player ships (same blueprint module assembly at
  replicated/smoothed poses) and shared raiders from the host target list; remote ship name tags are projected in
  `OrbitSession`. Parked ships hover above the outpost pad using a cool underglow point light. The shipyard's right
  HANGAR VIEW window is a live 3D view: `SurfaceSession` places the camera in a slowly orbiting 3/4 front pose,
  auto-fits distance from the blueprint bounds, shifts the aim point so the hull lands in the bay rectangle and adds a
  soft studio fill light before world lights; enemies, FX and the viewmodel are skipped while the bay is active.
  Orbit touch controls are drawn in `OrbitHud.drawTouch` (texture quads only, no shader changes → 25/25 unchanged).
- **v0.4.0 ground seam fix:** `TextureGen.paintRegolith` now uses an integer ripple cycle count in both axes
  (`u*6 + v*5 + warp*1.6`), making the regolith albedo, normal, AO and packed-height maps wrap seamlessly at the V
  edge. Before the fix the 6 m `GL_REPEAT` tiling showed a world-fixed grid of subtle seams across the sand on
  device; `TextureGenSeamTest` asserts wrap-edge continuity for all four terrain layers (`regolith`, `alien_grass`,
  `rock_basalt`, `cobalt_ore`).

## First-person cockpit rendering (v0.6.0)
- **Frame art (`UiGen` → `cockpit_frame.png`):** 1600x720 RGBA generated with Java2D (gradients, radial bevels,
  antialiased polygons). The canopy window is cleared to alpha 0 with a soft inner shadow and translucent glare
  wedges; pillars/brow/dash are opaque gunmetal with cyan strips, sensors, vents, rivets and caution chevrons. Three
  instrument wells + a binnacle display recess are part of the art at fixed design coordinates shared with
  `OrbitHud` (unit-tested). On 16:9 screens the frame is cover-cropped horizontally (u 0.1..0.9); phone aspects
  (>= 20:9) use the full width — all instruments sit within design x 160..1440 so nothing is clipped.
- **Compositing:** `OrbitHud.renderCockpit` draws the frame as a single textured UI quad over the 3D HDR pass, then
  vector UI primitives and font atlas text on top (no new shaders → 25/25 GLES 3.0 programs unchanged). The cockpit
  camera hides the local ship hull (its GLB modules would otherwise intersect the near plane), lowers near plane to
  0.08 and keeps the full orbit scene (planet Vesper, banded cloud/land torus rings, relay station, asteroids,
  raiders, remote ships, FX) behind the frame. Planet limb, station and raider framing for the `orbit_cockpit`
  screenshot were tuned to avoid the ocean specular highlight at the pole and keep brackets legible.

## Living Ship rendering (v0.7.0)
- **Interior shell:** `InteriorScene` draws the deck from the same generated `ship_hull` module model flattened into
  floor/ceiling slabs and thin wall panels (single static batch), with openings cut out for every doorway and every
  shipped window in `ShipInteriorLayout` — the normal `OrbitScene` (planet Vesper, relay station, asteroids,
  raiders, remote ships, NPC hulls) keeps rendering around the camera and therefore shows through the canopy and
  portholes while the ship coasts. Stations reuse existing generated models (`terminal`, `ship_power`, `ship_engine`,
  `cargo_container`, `ship_cockpit`, `ship_cannon`, `ship_hull` table) and crew figures use `pathfinder`. No new
  models or shaders (25/25 GLES 3.0 programs unchanged); five point lights (corridor + up to four rooms, room-accent
  coloured) and a +0.55 EV fixed-exposure lift keep the cabin readable and pass ImgCheck's clipLow gate. The orbit
  interior capture renders at ~55 static instances in 8 model batches, well inside the MOBILE draw budget.
- **UI overlays:** `OrbitHud.renderInterior` draws the room header/flavour panel, ABOARD crew manifest, soft
  crosshair, prompt and control hint with vector primitives + font atlas text; `drawPowerWidget` adds the reactor
  panel (pip sockets, effect strings, GRAV charge %, selected row highlight, touch +/ buttons) to both chase and
  cockpit dashboards; `renderDockPanel` draws the docked modal (target header, action buttons, offer rows with
  cost/affordability, vessel info, status, close X); `drawInteriorButton` adds the tappable INTERIOR/RETURN/LEAVE
  button below the view toggle. All are texture-quad/vector/font draws over the HDR frame — no shader or render-pass
  changes. `orbit_interior`, `orbit_dock` and `orbit_power` provide deterministic 1280×720 gallery captures.
- **v0.9 Paths & Paychecks UI:** no shader or render-pass changes — `CareerScreen` draws a dimmed scrim, a dark
  terminal panel, five tabs, list rows, detail panes, progress/standing bars, rank pips and action buttons purely
  with `UiBatch` vector quads and the font atlases; the checkpoint banner reuses the same pass. `SandboxHud` gains a
  gold career line (credits/path/cargo/contraband risk/active contract) above the vitals and a fourth Android touch
  button; `OrbitHud` adds the chase/cockpit career line and the CAREER [K] button under STAR MAP; `ShipyardScreen`
  shows a 10th card (`ship_shield_cargo.glb`: dark container, emitter-cage rails, cyan dampener strips).
- **v1.0 A Living Universe UI:** no shader/pass changes and no new textures/models. `FieldGuideScreen` is pure
  `UiBatch` quads + font atlases (scrim, terminal panel, completion boxes, progress bar, objective and controls
  cards); `SandboxHud`/`OrbitHud` add the top-centre next-objective card and GUIDE button; `CareerScreen` FLEET tab
  reuses the six-tab geometry; `StarMapScreen` body rows compact from two-line 44*s rows down to single-line rows
  when planets + moons exceed the list area (so every moon fits above the dossier/footer on desktop and phone);
  `InteriorScene` draws unopened loot containers in their room accent tint and opened ones dimmed (crate model only,
  no extra point lights, staying inside the MOBILE light budget); interior prompt uses the existing bottom prompt
  plate. New gallery captures: `field_guide`, `fleet`, `interior_loot`, `star_map_moon` (plus refreshed `star_map`
  and `orbit_interior` showing moons/containers).
- **v1.1 Living Frontier visuals:** no shader/pass/texture changes. `OrbitScene` renders ambient traffic hulls
  through `drawBlueprintShip` (new `patrolCutter`/`minerBarge` blueprints assembled from existing ship-module GLBs) and
  draws five solid station exterior props (`cargo_container`, `solar_array`, `comms_tower`) parented to the station's
  rotating frame with destination tint; `OrbitSession` adds call-sign/role/distance HUD plates, coloured cockpit radar
  blips and `HIT_STATION` spark/FX bursts. `CommsScreen` and `OutpostScreen` are pure `UiBatch` quads + font atlases
  (scrim, terminal panels, list rows, detail cards, status lines, action/cycle buttons), fitting the 720p mobile
  budget with no extra point lights. New gallery captures: `traffic_comms`, `traffic_lanes`, `outpost_rigs`.
- **Deterministic gallery:** 47 images (8 vistas + 39 gameplay/menu/HUD scripts incl. v0.8 star map, jump, mining,
  frontier surface, outpost v2; v0.9 background select, contracts, career/skills, crew, market, contraband scan and
  colonist outpost; v1.0 field guide, fleet, interior loot and moon star map; v1.1 comms traffic, lane contact and
  outpost rigs), all checked by `tools/qc/ImgCheck`
  (mean luma, tonal spread, saturation, edge density, clip high/low, bright fraction).
