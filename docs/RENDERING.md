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
4. **Environment bake** (on first frame / sun movement) — analytic sky → 128² RGBA16F cubemap (with bodies) → 16²
   irradiance convolution (cosine-weighted 98 taps) → GGX prefiltered specular chain (6 mips, 64 importance samples per
   texel) → 128² split-sum BRDF LUT (128 samples).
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
- Presets: LOW (0.7 scale, 2 cascades/1024, no SSAO/shafts), MEDIUM (0.85, 3 cascades, no shafts), HIGH (1.0, 1536,
  4 cascades), ULTRA (2048, 4 cascades, sharpen). Individual flags for bloom/auto-exposure/FXAA/CA/grain/vignette/water.
- Performance notes: on this GPU-less build host (llvmpipe, 8 cores) a 1280×720 frame of Helios Outpost takes ~1.6 s
  (≈960k triangles incl. shadow pass); this is software rasterization, not representative of Android GPUs.
