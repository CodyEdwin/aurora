# Changelog

## 0.2.0 — 2026-12-22
### Added
- **engine:gameplay** (new implementation, 15 tests): KBM-first input layer (`InputState`, `GameAction`, `InputBindings`, `InputSource`, `CompositeInputSource`, `VirtualInputSource`, `GdxInputSource`, `TouchInputSource`, `MouseDeltaProviders`); `PlayerController` (walk/sprint/crouch/jump/energy dash, capsule-vs-world collision + step-up, head bob, landing dip, recoil, FOV kick); `Weapon` VK-7 Pulse Rifle (bloom, recoil, ADS, reload, charged alt-fire); `EnemySystem` (Sentinel Frame state machine + Wisp drone orbit/bolts, capsule/sphere ray hits, crits, LOS); `InteractionSystem`, mining cutter, `PlayerStats`, `Inventory`, `ItemType`, `QuestLog` (5-quest chain), `SurfaceSimulation` (deterministic events, loot pickups, save/load), `SaveData`/`SaveCodec` JSON.
- **engine:ui**: `UiBatch` (GLES-safe pixel-space 2D batch on ui shaders), `FontAtlas` (JetBrains Mono regular/bold atlases), `Hud` (crosshair, hit markers, vitals, ammo, compass with pings, quest tracker, prompts, feed, scanner overlay, touch overlay), `Screens` (title, pause, inventory, death, victory), `Palette`, `TextUtil`; logic tests.
- **engine:audio**: runtime WAV synthesizer (`Synth`), `SoundBank` (27 deterministic clips), `AudioSystem` (LibGDX Sound playback, positional pan/attenuation, loops, ambience, graceful headless no-op); tests.
- **game**: `SurfaceSession` (camera/viewmodel feel, skinned Sentinel animation via AnimationEvaluator, Wisp drawing, FX particles/tracers/explosions, event→audio/HUD routing, HUD projection); `StarfallGame` state machine (TITLE/PLAYING/PAUSED/INVENTORY/DEAD/VICTORY) + deterministic `--script` harness (title, hud, combat, scanner, inventory, pause, victory, death).
- **android**: audio enabled + wakelock; pointer capture controller, generic-motion listener forwarding relative mouse axes (`AndroidMouseDelta`), Back key mapped to Escape; APK rebuilt & verified.
- **assets**: UI fonts (`ui_font`, `ui_font_bold`) in assetgen; sparser regolith pebbles, brighter solar cells, painted-metal flake wear.
- **verification**: 8 new 1280x720 gameplay screenshots (`docs/screenshots/game_*.png`), QC thresholds tuned for dark menu overlays (16/16 pass), `scripts/render-gallery.sh` covers scripts, `scripts/verify-headless.sh` renders vistas + gameplay scripts.
### Changed
- `WorldLayout` spawn moved back from the landing pad for a clearer first view; title vista camera fixed; version 0.2.0.

## 0.1.0 — 2026-12-22
### Added
- **engine-core**: archetype ECS (deferred destroy, cached typed queries, hierarchy transforms), typed EventBus, Services, FrameTime, deterministic xoshiro256** RNG, tileable Perlin/Worley/fBm/ridged noise, Aabb/Frustum/Easing, SnapshotIO JSON, 17 tests.
- **engine-assets**: glTF 2.0 `.gltf`/`.glb` loader (PBR materials, skins, animations, hierarchy), animation evaluator (slerp/skinning), PNG + Radiance HDR loaders, AssetStore, tests.
- **engine-render**: deferred HDR PBR pipeline — 4-cascade CSM shadows, RGBA16F G-buffer MRT, SSAO + blur, sun + 24 point/12 spot lights, IBL prefilter bake (sky cube, irradiance, GGX chain, BRDF LUT), analytic sky with ringed gas giant/moon/clouds/stars, water, soft particles, bloom, GPU auto-exposure, sun shafts, ACES composite + grading, FXAA; material/model libraries, scene batches, render stats, screenshot helper, GL capability probe with float-format fallback.
- **engine-physics**: heightfield + OBB ray casts, ground height with step-up, capsule push-out/slide, LOS, tests.
- **engine-world**: Vesper Frontier — analytic terrain with 5 regions, cobalt lake, splat weights, WorldLayout (props, colliders, lights, spawns, interactables), 64 m LOD terrain chunks + streamer, instanced wind grass.
- **game/desktop**: StarfallGame harness with 9 camera/lighting vistas, SurfaceScene, Content cache; desktop launcher flags (`--view --shot --width --height --frames --quality --noshadows --debugshadow`).
- **tools/assetgen**: 15 procedural tileable PBR material sets + emissive maps, 22 GLB models (outpost modules, freighter wreck, monoliths, crystals, flora, Aurora-7, raider fighter, VK-7 rifle, Wisp drone, Pathfinder, relay station, asteroid, skinned Sentinel Frame with 6 animations), grass card, JetBrains Mono UI font atlases.
- **tools/glslcheck**: C EGL-surfaceless GLES 3.0 validator; 25/25 shader programs pass.
- **android**: GLES 3.0 AndroidApplication launcher, manifest/theme/icon, native libs (arm64-v8a, armeabi-v7a), assets; debug APK builds and verifies (22 MB).
- **verification**: deterministic headless renders under weston/Xwayland/llvmpipe, 1280×720 screenshot gallery in `docs/screenshots`, image QC (`tools/qc/ImgCheck.java`, 8/8 pass), `scripts/verify-headless.sh`, `scripts/verify-apk.sh`, `scripts/render-gallery.sh`.
- **docs**: README, ARCHITECTURE, RENDERING, WORLD, GAMEPLAY (design), ROADMAP (gap analysis vs Starfield), AGENTS, CHANGELOG, MIT LICENSE.

### Not yet implemented (see docs/ROADMAP.md)
- FPS gameplay (player, weapons, enemies, RPG systems), HUD/menus, audio, Vesper Orbit flight, Netty multiplayer (`engine:net`, `tools:relay`, lobby), touch controls, Android pointer-capture mouse look.
