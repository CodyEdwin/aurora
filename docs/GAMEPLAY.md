# Starfall: Helios Reach — Gameplay Design & Status

> **v0.1.0 status:** gameplay code is **not implemented yet** — v0.1.0 ships the engine and the explorable world.
> This document is the binding design for the next milestone so gameplay builds on the existing world/physics layers.

## Pillars
1. **NASA-punk frontier wonder** — grounded tech, warm utility colours, huge alien sky with Helios and its rings.
2. **Tight first-person mechanics** — keyboard+mouse first on desktop *and* Android (pointer capture, relative mouse
   deltas); touch controls are a complete secondary scheme.
3. **Starship ↔ on-foot loop** — explore Vesper on foot, launch the Aurora-7 into Vesper Orbit, fight raiders, land.
4. **Co-op from the first menu** — Host / Join LAN list / enter passphrase / Direct Connect, authoritative server,
   prediction + reconciliation, relay service for zero-config online play.

## On-foot loop (next milestone)
- **Player controller** (`engine:gameplay`): capsule on `CollisionWorld`, walk 5.2 m/s, sprint 8 m/s, crouch, jump
  (2.2 m/s vertical), thruster dash, step-up 0.55 m, head-bob, FOV kick, camera sway.
- **Scanner** (hold Q/Tab): highlights resources, enemies and interactables through geometry with world markers and an
  info card; slows time slightly.
- **Mining cutter**: hold fire on an ore node (`WorldLayout.oreNodes`) — beam, sparks, node HP → shards → cobalt
  resource; node depletes and respawns after a cooldown.
- **VK-7 Pulse Rifle**: hitscan with spread bloom, recoil kick, ADS (FOV 48), 24-round cell, reload 1.6 s, alt-fire
  charged orb, muzzle flash point light + viewmodel kick, tracer, impact sparks/decal, hit markers.
- **Enemies**: skinned **Sentinel Frame** (idle/patrol/alert/chase/attack/hit/death animations already authored in
  `sentinel_frame.glb`) with LOS checks via `CollisionWorld.lineOfSight`, melee slam + short-range bolt; hovering
  **Wisp** drones with strafing bolts. 19 spawn markers exist in `WorldLayout.enemySpawns`.
- **RPG layer**: health 100, shield 50 (regenerates), energy 100; XP + levels; inventory (cobalt, crystal cores,
  cells); quests: *Signal Lost* (restore outpost relay terminal), *Survey the Frontier* (4 beacons), *Ore Run*
  (cobalt), *Attune* (shrine), *Clear the Basin* (sentinels at the monolith); JSON save/load via `SnapshotIO` pattern.

## Vesper Orbit (next milestone)
- Third-person Aurora-7 flight: thrust, pitch/yaw/roll, boost (energy), inertial drift toggle, chase camera with lag.
- Pulse cannons with convergence + heat, hull/shield, raider fighters (AI approach/strafe/evade).
- Set dressing: `relay_station.glb`, `asteroid.glb`, `raider_fighter.glb` already generated; environment `space=true`
  with deep-space palette + stars/galaxy band.

## Multiplayer (next milestone — Netty)
- `engine:net` built on Netty 4.1 (NIO transports, Android-compatible): length-prefixed TCP frames for control and
  replication, UDP datagrams for LAN discovery beacons.
- Authoritative 30 Hz simulation (host-integrated or headless `--server`); 20 Hz snapshots with per-client interest
  radius and baseline-acked delta compression; local-player prediction + reconciliation; remote entity interpolation
  (100–150 ms buffer).
- **Lobby UX**: Main menu → Multiplayer → **Host Game** (LAN + online passphrase), **Join Lobby** (auto LAN list +
  passphrase entry), **Direct Connect**. Hosting "on any network" registers a room with `tools:relay` (Netty rendezvous
  + opaque relay, no port forwarding): the host receives a short passphrase like `SF-7K2M-9QXA`; a joiner typing it is
  paired through the relay. Lobby screen: large passphrase, LAN address, player list with ready/ping, chat, host
  settings, Start. Loopback integration tests planned with real sockets.

## Android KBM
- Hardware keyboard + mouse are the primary control scheme on Android: pointer capture (`requestPointerCapture` API 26+)
  with `AXIS_RELATIVE_X/Y` forwarding into the engine mouse-delta input, regular key/mouse-button events via
  `InputProcessor`; touch overlay appears only after touch input is detected.
