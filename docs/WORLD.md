# Vesper Frontier — World Design

**Starfall: Helios Reach** takes place on the frontier world *Vesper*, a moon/planet orbiting the ringed gas giant
**Helios** (visible in the sky with its ring system and a small moon).

## Regions (see `engine/world/.../Regions.java`)
| Region | Centre (x,z) | Identity |
| --- | --- | --- |
| **Helios Outpost** | (0, 22) | Abandoned Vanguard colony on a flattened 6 m plateau: landing pad with the **Aurora-7**, habitat domes, hub, comms tower, solar arrays, cargo containers, relay terminal, beacons |
| **Dawn Expanse** | (120, -150) | Teal/olive alien grassland, alien "canopy" trees, rocks, survey beacon; gentle swells + mesas |
| **Cobalt Flats** | (-172, -48) | Stepped mineral terraces around a sunken **cobalt lake** (water level 2.6 m): crystal clusters (ore nodes + cyan lights), cobalt-ore splat |
| **Meridian Wreck** | (118, 178) | Canyon grave of the freighter *Meridian*: tilted hull, torn bow, engine nacelle, spilled cargo, debris, beacon |
| **Monolith Basin** | (-120, 182) | Flat dark pan with a ring of 8 glowing monoliths, an alien arch, central crystal shrine and surrounding mesas |

Playable radius ~448 m (mountain rim rises from 235–430 m distance). All regions and their 19 enemy spawn markers,
36+ interactables (ship, relay, survey beacons, ore nodes, shrine) are produced deterministically by `WorldLayout`.

## Terrain (`TerrainField`)
Analytic, pure functions of (x,z) and seed — no heightmaps needed, so rendering, physics, AI and scattering agree:
- rolling fBm base + smaller octaves
- mountain ring: ridged multifractal + terrace modulation
- Dawn Expanse swells + two rim-noisy flat-top mesas
- Cobalt Flats: quantised terrace steps blended in, then a smooth lake basin depression (down to ~ -5 m)
- Meridian canyon: winding channel along the (84,108)→(150,236) axis, −15 m, end-faded
- Monolith Basin: flattened pan + two mesas
- Outpost plateau: smooth blend to 6.0 m inside 48–96 m
- Normals from finite differences; splat weights {regolith, alien grass, basalt rock, cobalt ore} bias by biome, slope,
  height above water, outpost apron and ore noise patches; weights always sum to 1.

## Rendering the world (`TerrainChunk`, `TerrainStreamer`, `GrassField`, `SurfaceScene`)
- Chunks: 64 m, LOD segments 40/20/10 selected by camera distance (<110 m, <215 m, beyond), built lazily with a
  per-frame budget, cached per (chunk, LOD), evicted after being unused; each mesh includes a skirt lowered below the
  edge to hide LOD seams; vertices are world-space (pos, normal, uv=xz, splat).
- Terrain shader blends four PBR layers (12 textures + emissive), triplanar rock projection for cliffs, derivative
  cotangent frame for world-space normal mapping, second-scale anti-tiling sample, macro noise variation.
- Grass: deterministic hash per 1.7 m cell (two layers), cached grass weight per 4 m cell, radius ~38 m, wind-swayed
  alpha cards (256² clump texture) with colour variation and dry clumps.
- Water: 360 m plane at the cobalt lake; shader described in RENDERING.md.
- Lights: `WorldLayout.lights` (beacons warm, hub cyan, crystal cyan, wreck orange); nearest 18 within 150 m are pushed
  into the scene with flicker. Embers rise from the 8 nearest lights; 26 dust motes drift around the camera.
- Layout colliders mirror the visual props (`WorldLayout.buildColliders`) for walking, ray casts and cover.

## Placement summary (counts)
Props: pad, ship, 2 domes, hub, tower, 3 solar arrays, 5 containers, terminal, ~10 outpost beacons, 16 cobalt crystals,
46 trees, 30+ rock formations, 8 monoliths + arch, shrine crystal, freighter wreck + debris/cargo. Ore nodes: 8+,
interactables: ship + relay + 4 survey beacons + ore nodes + shrine.
