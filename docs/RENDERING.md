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
  | `MOBILE` (Android default) | 0.62 | 2 cascades, 1024, 65 m | off / off | 8 / 2 | 22 m / 10 / 0.5× | low-cost sky, 64² cube, 4 mips, 32 samples, 64² BRDF | bloom, auto-exposure, FXAA, sharpen; no CA/grain |
  | `LOW` | 0.70 | 2 cascades, 1024, 90 m | off / off | 12 / 4 | 26 m / 16 / 0.65× | low-cost sky, 64² cube, 4 mips, 32 samples, 64² BRDF | + sharpen, no CA/grain |
  | `MEDIUM` | 0.85 | 3 cascades, 1024, 120 m | on / off | 16 / 8 | 32 m / 32 / 0.85× | full sky, 96² cube, 5 mips, 48 samples, 128² BRDF | full post |
  | `HIGH` (desktop default) | 1.00 | 4 cascades, 1536, 160 m | on / on | 24 / 12 | 38 m / 48 / 1.0× | full sky, 128² cube, 6 mips, 64 samples, 128² BRDF | full post |
  | `ULTRA` | 1.00 | 4 cascades, 2048, 190 m | on / on | 24 / 12 | 46 m / 64 / 1.25× | full sky, 128² cube, 6 mips, 96 samples, 128² BRDF | full post + sharpen |

  Individual flags still exist for bloom/auto-exposure/FXAA/CA/grain/vignette/water/particles/shadows/SSAO/shafts.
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
- **Measured on the GPU-less build host** (llvmpipe, 1120×630, 8 cores): HIGH Helios Outpost vista averages ~1.76 s
  per frame (≈968k triangles incl. shadow pass, internal 1120×630); MOBILE averages ~1.15 s (≈581k triangles, 376
  shadow draws vs 752, internal 694×391) — software rasterization, so treat the relative reduction (≈35% fewer
  triangles, half the shadow draws, ≈35% fewer pixels, cheaper sky/IBL) as the signal, not the absolute numbers.
  MOBILE smoke renders (3 vistas + hud/combat/scanner) pass image QC 6/6.
