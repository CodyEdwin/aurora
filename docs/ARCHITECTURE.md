# Aurora Engine — Architecture

```
game (StarfallGame, SurfaceScene, Content, Vistas)
  ├── engine:world      TerrainField, Regions, WorldLayout, TerrainChunk, TerrainStreamer, GrassField
  ├── engine:render     Renderer, RenderScene, Environment, QualitySettings, GpuModel, MaterialLibrary, Camera, GL wrappers, ShaderLibrary
  ├── engine:assets     GltfLoader/GltfAsset, AnimationEvaluator, ImageLoader, HdrLoader, AssetStore
  ├── engine:physics    CollisionWorld, Obb, RayHit, HeightSampler
  ├── engine:core       ECS (World, ComponentType, GameSystem, WorldRunner, TransformSystem), EventBus, Services, FrameTime, Rng, Noise, Aabb, Frustum, Easing, SnapshotIO
  └── engine:{gameplay,ui,audio,net?}   scaffolds (see docs/ROADMAP.md)
desktop  LWJGL3 launcher + harness flags
android  AndroidApplication launcher, assets + jniLibs packaging
tools/assetgen   procedural PBR textures, GLB models, fonts, grass atlas
tools/glslcheck  C EGL/GLES 3.0 shader compile+link validator
tools/qc         ImgCheck.java image QC (single-file Java)
```

## Frame flow (harness / future game loop)
1. `StarfallGame.render()` → `scene.beginFrame()` (resets per-frame batches/lights), advances environment.
2. `SurfaceScene.populate()` streams terrain chunks, submits placed props (one instance batch per model), grass cards,
   lake water plane, nearest lights, ember/dust particles.
3. `Renderer.render(scene, dt)` runs the full pipeline (see RENDERING.md) and writes the final image to the back buffer.
4. Harness: after N warm-up frames `Screenshot.writePng` captures the back buffer and exits.

## ECS (engine:core)
- `World` stores entities in archetype tables keyed by sorted component-type ids. Components live in dense columns;
  structural changes (add/remove) move rows with swap-remove. Queries are cached per component-type set and invalidated
  when a new archetype appears.
- `forEach(...)` supports 1–4 component types with typed callbacks; `destroy()` inside a callback is deferred to the end
  of the outermost iteration; other structural changes during iteration throw (fail fast).
- Entity handles carry a generation counter to prevent ABA reuse; `WorldRunner` runs ordered `GameSystem`s and flushes
  deferred destroys after each system.
- `TransformSystem` recomputes local/world matrices for all entities with `Transform`, resolving `Hierarchy.Parent`
  chains depth-first with cycle protection.
- `SnapshotIO` serialises/restores entities + components as JSON (type by class name) and returns an old→new entity map.

## Assets (engine:assets)
- `GltfLoader` parses `.glb` (JSON + BIN chunks) and `.gltf` (embedded/data-URI/external buffers), all accessor
  component types/strides, meshes with multi-primitives, PBR metallic-roughness materials, textures/images/samplers,
  node hierarchy, skins (inverse bind matrices) and keyframe animations. It generates normals/tangents when missing and
  rejects unsupported features (sparse accessors, morph targets, non-triangle modes) with clear errors.
- `AnimationEvaluator` samples node animations (LINEAR/STEP, shortest-path slerp, cubic-spline value keys) on a pose
  buffer, computes global matrices and skinning matrices.
- `GpuModel.upload` interleaves vertices into static (`pos3,n3,uv2,tangent4`) or skinned (`+joints4,weights4`) layouts
  and creates an instance attribute stream (mat4 + tint, locations 4–8) per primitive.
- `ImageLoader` decodes PNG/JPG through LibGDX Pixmap to RGBA8888; `HdrLoader` decodes Radiance RGBE (flat + RLE).

## Physics (engine:physics)
- `CollisionWorld` combines a `HeightSampler` (the terrain) with yaw-rotated `Obb` colliders.
- `raycast` marches the heightfield with bisection refinement and slabs against boxes (nearest hit wins).
- `groundHeight` returns terrain or box tops within `stepHeight`; `resolveHorizontal` pushes a capsule footprint out of
  boxes along the shallowest axis (3 iterations) and skips low steps so the player can walk up kerbs.
- `WorldLayout.buildColliders` derives box colliders for buildings, containers, wreck hull sections, monoliths and the
  Aurora-7 from the same layout that drives rendering.

## World (engine:world)
See docs/WORLD.md.

## Harness & verification
- Desktop args become system properties (`starfall.view`, `starfall.shot`, `starfall.frames`, `starfall.quality`, …).
- `Screenshot` reads the back buffer via `Pixmap.createFromFrameBuffer` (call inside `render()` before swap).
- `tools/qc/ImgCheck.java` computes luminance mean/std, saturation, edge density, clipping and highlight fractions and
  enforces thresholds so blank/black/blown-out renders fail CI.

## Threading & determinism
- Runtime is single-threaded on the render thread; assetgen uses plain loops (fast enough: ~9 s for all textures/models).
- Terrain, layout, scattering and sampling are pure functions of world coordinates + seed; no global RNG state.


## v0.3.0 additions — multiplayer sandbox modules
- **`engine:net`** (Netty 4.1.93): `Packet` types + `PacketCodec` length-prefixed frame codec; `LobbyCode`
  (`SF-XXXX-XXXX`); `NetHost` (direct server or relay host; join/capacity/code validation; roster; snapshot, state,
  chat and command routing); `NetClient` (direct/relay, join handshake, snapshot/roster/chat/state listeners);
  `RelayServer` (rendezvous relay keyed by passphrase forwarding framed data between host and client slots);
  `LanDiscovery` (UDP beacon/browse).
- **`tools:relay`**: `RelayMain` standalone relay (`:tools:relay:run --args="7777"`).
- **`engine:sandbox`** (pure logic, no GL): `Resource`, `ShipModule`, `ShipBlueprint` (grid, costs, stats, validation,
  serialization), `SandboxWorld` (players, permissions, command parser, props physics, ships, deterministic snapshot
  save/load).
- **`engine:gameplay/orbit`**: `OrbitSimulation` + `OrbitEvent` — arcade flight, weapons, raider AI, asteroids, dock;
  takes a `ShipBlueprint` to derive speed/boost/turn/hull/shield/regen/weapon stats (depends on `engine:sandbox`).
- **`game`**: `SandboxSession` (network coordinator with thread-safe event queue, host/client replication, async join),
  `OrbitScene` (space scene/planet/station/asteroids/assembled ship/raiders), `OrbitSession` (chase cam, FX, audio,
  HUD), `StarfallGame` states `HOST_LOBBY/JOIN_LOBBY/DIRECT_CONNECT/JOINING/PLAYING/SHIPYARD/ORBIT/PAUSED` plus script
  harness (`menu|sandbox|shipyard|host|join|direct|orbit|orbit_combat`), `SurfaceSession.populateSandbox` for remote
  players/props.
- **`engine:ui`**: `SandboxScreens`, `ShipyardScreen` (shared grid geometry helpers for input), `SandboxHud`, `OrbitHud`.
- **`tools:assetgen`**: 9 `ship_*` module GLBs + `planet_vesper` sphere.
- Module dependency graph: `engine:net → engine:core`; `engine:sandbox → engine:core`; `engine:gameplay → engine:sandbox`;
  `game → engine:net, engine:ui, ...`; `tools:relay → engine:net`.
