# Multiplayer — Sandbox Protocol (v1.1.0)

Starfall turns the game into a **multiplayer sandbox**: host a shared Vesper world (and now a shared Vesper Orbit)
and let friends join by passphrase — over the internet through a relay (no port forwarding), on the same Wi-Fi via
LAN discovery, or by direct IP. The host is authoritative for the world; clients receive snapshots and send commands.

> **Status:** the transport, lobby, relay, LAN discovery, authoritative world state, remote players, props, chat,
> **survival crafting** (gather nodes, inventories, crafted unlock history, placed structures, ship kit installs) and
> **shared orbit** (remote ships, co-op raiders, pose uploads, shared hits/kills, dock flags) and the **v0.7 Living
> Ship** layer (walk-around interior pose replication, boarding/come aboard/leave, multi-crew gunner + validated gunner
> volleys, NPC traders/raiders, barter trade, raider commandeering, reactor power replication) are implemented and
> covered by real-socket loopback tests, including relay survival gather/craft/place/install, shared-orbit and full
> living-ship multi-crew/docking/trade/commandeer scenarios. **v0.8 Procedural Frontier** adds host-validated
> `jump:<systemId>,<planetId>`, `mine:<asteroidId>` and `collect` commands, per-planet structures/outposts/storage,
> destination-scoped remote ships and shared-belt asteroid state, covered by `FrontierSessionTest` (local host + real
> relay replication of jumps/outpost production). **v0.9 Paths & Paychecks** and **v1.0 A Living Universe** add
> host-validated `ship:<id>` fleet switching and `loot:<containerId>` interior searches, with the Field Guide next
> objective and opened-container state replicated in `LocalState` (`CareerSessionTest`, `FleetSessionTest`,
> `LootSessionTest`). **v1.1 Living Frontier** adds host-validated `hail:<contactId>,<action>` traffic hails (trades,
> patrol scans, ore/contraband sales, corsair tolls/defy ambushes) and `rig:<id>` / `rig:<id>,<item>` extractor rig
> selection; `LocalState` carries `worldSeed`, `orbitTime`, `trafficMessage`, `trafficAmbush` and per-contact
> cooldown/price arrays, and optional `J|`/`X|` snapshot rows persist comms state (`TrafficSessionTest`, local host +
> real relay e2e). Passphrases gate lobby entry; traffic is **not encrypted** yet.
> Hosting stays peer-to-peer style: any player can host, others join via relay (no port forwarding), LAN discovery
> or direct IP.

## Modules

| Module | Responsibility |
| --- | --- |
| `engine:net` | Netty 4.1 transport: `Packet`/`PacketCodec` (length-prefixed frames), `LobbyCode` (`SF-XXXX-XXXX`), `NetHost` (direct TCP server + relay-host registration, join validation, roster, snapshot/state broadcast, commands, chat), `NetClient` (direct + relay), `RelayServer` (passphrase rendezvous relay), `LanDiscovery` (UDP beacons). |
| `tools:relay` | Standalone relay server entry point (`RelayMain`): `./gradlew :tools:relay:run --args="7777"`. |
| `engine:sandbox` | Pure-logic shared world: `SandboxWorld` (players, props with gravity/bounce, ships, permissions, commands, `save()`/`load()` snapshots), `ShipBlueprint`/`ShipModule`/`Resource`. |
| `game/SandboxSession` | Multiplayer coordinator (also implements `SharedOrbitLink`): owns `NetHost`/`NetClient`, marshals Netty callbacks onto the game thread, runs host replication (~10 Hz when dirty), host orbit tick (`world.stepOrbit`), client pose uploads (~15 Hz), chat, commands, LAN refresh, shared raider/ship bridge. |
| `engine:ui/SandboxScreens` | Main menu, host lobby (join code, relay/direct status, roster, creative toggle), join lobby (passphrase entry + LAN list), direct connect. |

## Joining a world

1. **Host Game (Multiplayer)** on the main menu → the host lobby shows a generated code like `SF-K7X2-9Q4M`, the
   relay status and the direct TCP port (default 7778). `C` toggles creative/survival, `R` generates a new lobby,
   **`L` loads `saves/sandbox_slot1.txt` as the lobby world** (crew, ships, assets, creative flag; host becomes player
   0 and ships are landed at the pad), `Enter` starts the world.
2. **Join Lobby** → type the host's `SF-XXXX-XXXX` code and press `Enter`, or select a LAN-discovered lobby with
   `W/S` and press `Enter`. If the typed code matches a LAN lobby, the client connects directly over LAN; otherwise
   it joins through the relay.
3. **Direct Connect** → `ip:port` + passphrase (both fields editable, `Tab` switches).
4. `Esc` returns from a lobby; in-game `Esc` opens the pause menu (Resume / Graphics / Save snapshot / Quit to title).

### Why relay means "no port forwarding"

Hosts and clients only make **outbound** TCP connections to the relay:

```
host  --(register SF-CODE)-->  relay  <--(join SF-CODE)--  clients
host  <--(forwarded frames)--- relay  ---(forwarded frames)--> clients
```

`RelayServer` pairs sessions by normalized passphrase, enforces capacity, assigns client slots and forwards opaque
framed packets between the host and each client slot. The host wraps per-client frames with a 4-byte slot id, so one
relay connection multiplexes every player. If the relay is unreachable the host falls back to LAN/direct mode and
still lists the direct port.

### Relay address

The game reads the relay endpoint from (in order):

1. `-Dstarfall.relay=host:port` (desktop launcher),
2. a local file `relay.txt` in the app's local files directory (Android: `/data/user/0/com.codyedwin.aurora/files/relay.txt`),
3. `127.0.0.1:7777` (local development relay).

Run your own relay on any small VPS/PC with Java 21: `./gradlew :tools:relay:run --args="7777"` (or build a
distribution with `:tools:relay:installDist`). Put its public `host:port` in `relay.txt` on every device that wants
internet play. The relay forwards game frames without inspecting or modifying them and needs no game data.

### LAN discovery

Hosts broadcast a UDP beacon on port `47777`:
`STARFALL1|<tcpPort>|<code>|<worldName>|<players>|<capacity>`. Join Lobby scans for beacons every few seconds in the
background and lists `host  port  world  players/capacity  code`.

## Replication model

- **Authoritative host:** `SandboxWorld` lives on the host. Clients never mutate it directly. Commands are plain
  text strings (`move:x,y,z,yaw,pitch`, `spawn:model,x,y,z,yaw`, `remove:id`, `explode:x,y,z,radius`,
  `build:x,y,z,MODULE`, `unbuild:x,y,z`, `orbit:x,y,z,yaw,pitch,roll,throttle`, `orbitdock`, `orbithit:raiderId,damage`,
  `shipstarter`, `gather:nodeId`, `craft:recipeId`, `install:MODULE`, `place:STRUCTURE_ITEM`, plus the v0.7 commands
  `interior:x,z,yaw,pitch`, `pilot`, `board:ship,<ownerId>`, `board:npc,<npcId>`, `comeaboard:<playerId>`,
  `leaveaboard`, `sitgunner`, `gunner:<playerId>`, `gunnerfire:dx,dy,dz,targetId`, `trade:<npcId>,<offerId>`,
  `commandeer:<npcId>`, `power:eng,wpn,shd,grav`, plus v0.8 `jump:<systemId>,<planetId>`, `mine:<asteroidId>`,
  `collect`, plus v0.9 `background:<BACKGROUND>`, `buy:<item>,<count>`, `sell:<item>,<count>`, `fence:<item>,<count>`,
  `sellsurvey:<count>`, `survey`, `checkpoint`, `contract:accept|abandon|claim,<id>`, `hire:<index>`, `fire:<crewId>`,
  `assign:<crewId>,<STATION>`, `upgradebase`, `raid:<npcId>`, `huntbounty`, plus v1.0 `ship:<id>` and
  `loot:<containerId>`) sent over the `COMMAND` packet. Host
  validation: `orbithit`
  checks player/raider/damage (0 < damage ≤ 200, dead raiders/captured raiders ignored; ids ≥ 100 address NPC raiders,
  capturing at 0 hull); `orbit:` and `shipstarter` require a flight-ready/creative ship; `gather:` checks node
  cooldown + 3.4 m range; `craft:` checks unlock prerequisites, station (placed Field Fabricator) and inputs
  (creative is free); `install:` checks placed Starbase Core (survival), slot caps, free cell and a crafted kit in
  the inventory; `place:` checks a crafted structure kit and spacing between structures; `interior:` clamps the pose
  to the walkable deck of the ship the player is aboard and attaches the player to their orbiting ship if needed;
  `pilot` requires being aboard your own ship; `board`/`comeaboard`/`trade`/`commandeer` require the PILOT seat
  of your own orbiting ship within 75 m of a valid target (trade also checks offer affordability; commandeer requires
  a captured raider); `gunnerfire` requires the GUNNER seat, owner piloting, cannons + WPN power online, host
  cooldown, target alive within 600 m and 10° of the supplied direction, and derives damage from the owner's blueprint
  × WPN multiplier (now also × owner's Combat skill and Gunner crew bonus); `power` requires integers 0–4 per
  channel summing to ≤ the ship's pip capacity. Legacy `build:`/`unbuild:` are creative-only since v0.5. v0.9 host
  validation: `background:` only once per fresh character; `buy:` legal goods only, affordable and within trade cargo
  capacity; `sell:` legal goods you own; `fence:` any trade good you own; `survey` once per world per character;
  `checkpoint` on the surface (outcome stored in `career.lastScanResult` and broadcast); `contract:*` checks the
  current epoch/location board, 3-contract log cap, hostile-faction lock, completion before claim; `hire:` checks
  offer index, roster cap and credits; `assign:` swaps the previous holder out; `upgradebase` requires an owned
  structure on the current planet and credits; `raid:` requires piloting in 75 m of a trader off cooldown with cargo
  room; `huntbounty` requires surface + cooldown. v1.0 validation: `ship:<id>` requires an owned non-active hull, no
  other vessel boarded, not mid-interior, pilot seat in orbit and the target in the same system/planet; `loot:<id>`
  requires being interior on a player-owned hull, a container that exists on that hull's layout, within 2.4 m of its
  deck spot and not yet looted (NPC ships reject as "Board a ship first"). v1.1 validation: `hail:<id>,<action>`
  requires piloting your own orbiting ship within 1400 m of a valid contact for the current orbit, an action valid
  for that contact kind, no active channel cooldown, and (for purchases/tolls) credits, trade cargo space or cargo
  room as applicable — the outcome (accepted or rejected) is written to `trafficMessage` and always returns true so
  the message broadcasts; `rig:<id>` / `rig:<id>,<item>` requires being on the surface of the rig's planet, not in
  orbit or an interior, an extractor structure there and (for explicit selection) a raw resource from that planet's
  profile. Invalid commands never mutate state (covered by `CareerSessionTest`, `FleetSessionTest`, `LootSessionTest`,
  `TrafficSessionTest`).
- **Lobby handshake:** `JOIN_REQUEST {name, code}` → `JOIN_ACCEPT {playerId, worldName, seed, capacity, creative}`
  + `SNAPSHOT` (full deterministic `SandboxWorld.save()` text), or `JOIN_REJECT {reason}` for a wrong code or a full
  lobby. `NetHost` drops rejected relay slots without closing the shared relay link.
- **State snapshots:** `SandboxWorld.save()` is a deterministic text snapshot (`SANDBOX1` header, players with legacy
  resources + `I|` crafting inventory + `C|` crafted history + v0.9 `E|/F|/Y|/Q|/H|` career rows + v1.0 `V|` guide
  counters, `time=` career clock, optional v1.1 `J|` (traffic ambush + last comms message) and `X|` (comms cooldown)
  rows, props with physics state, ships with
  pose/throttle/blueprint + optional `L|` looted-container row, orbit clock/kills and `O|` raider rows, `T|` placed
  structures (optional 11th rig-resource column for extractors), `B|` outpost bases (optional 11th per-resource buffer
  and 12th per-resource carry maps) and `G|` gather cooldowns). The
  host broadcasts a fresh snapshot at 10 Hz whenever the world is dirty (commands, joins, host movement, orbit hits)
  and immediately after each accepted command; while any ship is in orbit it also marks the world dirty every 0.25 s so
  raider HP/respawn/pose and remote ships stay current. Clients replace their world view with the latest snapshot and
  predict `orbitTime` locally between snapshots.
- **Movement:** clients send `move:` commands at ~15 Hz from their local `SurfaceSimulation` player pose; the host
  applies them to its world. The host's own pose is written directly before each replication tick.
- **Remote rendering:** the host and clients draw other players as Pathfinder avatars (feet origin, facing -yaw)
  with projected name tags; props are drawn from replicated `SandboxWorld.Props`; parked built ships hover above the
  outpost pad (local at centre, crew on flanking pads); in orbit remote ships are assembled from their replicated
  blueprints at smoothed poses with projected name tags, and shared raiders come from `OrbitTarget` views.
- **Survival crafting replication:** the host runs `world.stepGather(dt)` each tick (marking dirty when a node
  respawns); clients predict cooldown timers locally. Gather/craft/install/place commands are host-authoritative and
  validated before a fresh snapshot is broadcast, so inventories, unlock history, structures, gather nodes and ship
  assembly stay in sync for every player. Station access (Field Fabricator) and the Starbase Core assembly gate are
  shared across the crew.
- **Shared orbit bridge:** `SharedOrbitLink` (implemented by `SandboxSession`) exposes `refreshTargets`,
  `remoteShips`, `onSharedHit`, `publishOrbitPose`, `setInOrbit`, `sharedKills` and `ensureOrbitShip`.
  `OrbitSimulation` runs in external-target mode: it freezes local raider AI and emits `SHARED_HIT` for aim-cone hits;
  the host applies damage and snapshots replicate HP/kills. `OrbitSession` uploads the local pose at 12.5 Hz and
  `SandboxSession.tick` runs the fixed-step prop physics plus `world.stepOrbit(dt)` on the host.
- **Chat:** `CHAT` frames carry `playerId + text`; the host attributes names from its roster and broadcasts to
  everyone (the sender sees the line once from the host echo; host lines are added locally and broadcast).
- **Threading:** all Netty callbacks enqueue `Runnable`s into a `ConcurrentLinkedQueue`, drained on the game/render
  thread by `SandboxSession.drainEvents()`/`tick()`. No GL/UI calls happen on Netty threads.

## Sandbox gameplay hooks

- `B` opens the shipyard (blueprint edits are submitted as host commands and replicated).
- `G` cycles the toolgun (`OFF → SPAWN → REMOVE → EXPLODE`), `R` cycles the spawn prop, `LMB` applies the tool
  (aim point = terrain ray-march up to 26 m). Toolgun mode holsters the VK-7 so firing doesn't conflict.
- `Enter` opens chat (`Enter` sends, `Esc` cancels; hardware input is disabled while typing so WASD doesn't move).
- `E` at the outpost pad launches into the shared orbit with your built ship (starter auto-granted if none); launch
  sets `inOrbit` and the pose via `orbit:`, docks clears it via `orbitdock`; in orbit `E` at the dock beacon or `Esc`
  returns to the outpost. Raider kills are shared (`RAIDERS n` is the host counter) and raiders respawn after 14 s.
- `Esc → Save` writes `saves/sandbox_slot1.txt` (deterministic `SandboxWorld.save()` snapshot); main menu **CONTINUE
  SANDBOX** and host lobby `L` load it (see docs/SANDBOX.md).
- Android: in orbit `OrbitTouchInput` provides a floating steering stick + FIRE/BOOST/DOCK/THR ±/ROLL L/R buttons;
  the HUD overlay is drawn from the same geometry and touch events are routed by `GameInputProcessor` in `ORBIT`.

## Tests & verification

- `engine:net/NetSessionTest` (5 tests, real TCP loopback): lobby code format/normalization; direct host + 2 clients
  with roster/snapshot/state/chat/commands; wrong-code and full-lobby rejection; relay host + 2 clients through
  `RelayServer`; LAN beacon round-trip.
- `game/SandboxSessionTest` (5 tests): parses addresses; verifies host prop physics runs at real time via fixed 0.05 s
  substeps; starts a real `RelayServer`, hosts with `SandboxSession`, joins with a second `SandboxSession`, verifies
  roster/snapshot convergence, guest spawn + build commands applied on the host and replicated back, host commands,
  chat both ways, movement replication and wrong-code rejection without disturbing the lobby; **shared orbit end-to-end**
  (both sides craft + install a flight-ready ship, guest `orbit:` pose applied on host, host pose replicated, symmetric
  remote ship lists, 4 shared raider targets, guest `orbithit` HP/kill replication, `orbitdock` clearing `inOrbit`);
  **survival gather/craft/place/install over relay** (legacy build rejected, out-of-range gather rejected, range
  gather with cooldown replicated, craft consumes ore and unlocks the next recipe, host-validated structure placement,
  Starbase Core gate + kit installs producing a replicated flight-ready ship); **living-ship e2e** (creative starter
  ships on both sides, boarding the host ship as passenger, crew manifest + interior pose replication with host
  clamping, owner gunner promotion + validated volley/cooldown/damage replication, power command replication +
  rejection of over-capacity requests, leaving back to own helm, NPC trader barter, capturing an NPC raider and
  commandeering it into a new replicated active ship).
- `engine:sandbox/CraftingTest` (5 tests) covers catalog integrity/acyclic unlocks, gathering, survival progression,
  creative crafting and empty-hangar readiness; `UiLogicTest` (5 tests) covers crafting and shipworks geometry.
- `engine:sandbox/SandboxTest` (9 tests) cover shared orbit stepping/respawn/hit validation/commands/save-load
  determinism, `prepareForHost` and legacy v0.3.0 snapshot loading; `OrbitSimulationTest` (10 tests) covers shared-target
  mode; `OrbitTouchInputTest` (4 tests) covers orbit touch geometry/steering/buttons/multi-touch.
- Real device: APK installs and runs on the rooted moto g play 2026 (Mali-G57 MC2); host/join paths share the same
  Netty code tested on desktop loopback. On-device two-phone play is not reproducible from this single-device
  environment — run `tools:relay` on a reachable host and use Join Lobby from a second device to play.

## v0.7.0 Living Ship replication notes

- **Snapshot rows (optional, backward compatible):** `A|playerId|activeShipId|aboardShipId|interior|SEAT|x|z|yaw|pitch`,
  `W|shipId|eng,wpn,shd,grav`, `N|npcId|hp|maxHp|captured|commandeeredBy|phase`. Legacy v0.3–v0.6 snapshots without
  these rows load with defaults (single active ship, no interior/aboard state, balanced 2/2/2/2 power, full-health
  deterministic NPCs). `next=` remains 4 columns.
- **Aboard encoding:** `aboardShipId > 0` is a player ship id; `< 0` is `-npcId`. `Players aboard NPC ships share the
  same interior layout as their blueprint (Mule hauler cargo hold / Corsair skiff) and see NPC crew figures.
- **Ownership & release:** the host releases passengers to their own orbiting ships when the owner docks or leaves;
  `removePlayer` lands departing ships and releases crew. Commandeering creates a new owned `Ship` and switches the
  player's `activeShipId`; the previous ship stays in orbit/world for future fleet switching.
- **Dock range:** `SandboxWorld.DOCK_RANGE = 75 m`; contacts are shown from 3× range (225 m). NPC ids 1–2 are traders
  (dock contacts/trade, not shared targets); 3–4 are raiders (shared target ids 103/104, capturable at 0 hull).
- **No protocol encryption / rate limits yet**; commands remain plain text over the relay/direct channel. Full
  snapshots at 10 Hz include the new rows but stay small for sandbox player/ship counts.

## Known limitations / next steps (v0.7+)

- Passphrases gate lobby entry but traffic is not encrypted; there is no hosted public relay or community server
  browser yet (self-host `tools:relay` + `relay.txt`).
- The v0.6.0 first-person cockpit view is purely client-side presentation over the same shared orbit simulation
  (no protocol change): each player can independently fly in chase or cockpit view and still sees remote ships, shared
  raiders, brackets and name tags in both views.
- Orbit positions are replicated in 10 Hz snapshots and smoothed on receivers; there is no client-side prediction of
  your own ship (local flight is simulated locally and only its pose is published). Raider AI does not attack players
  in shared mode yet (co-op target practice with patrol/respawn/kill counter).
- v0.9 Paths & Paychecks is live in co-op: credits, backgrounds, contracts, contraband scan outcomes, crew, skills
  and the rotating contract board replicate through snapshots and are advanced by the host career clock
  (`SandboxSession.tick` → `SandboxWorld.stepCareer`). `SharedOrbitLink.LocalState` exposes a defensive career
  snapshot (`career`, `contrabandRisk`, `tradeCargoUsed/Capacity`, `activeContractLine`) for clients' UI.
- v1.0 A Living Universe is live in co-op: the Field Guide is derived from the host-authoritative world on both
  sides (clients receive the next objective via `LocalState.guideTitle/guideKey/guideProgress`); fleet switches are
  host-validated `ship:<id>` commands replicated through existing `A|`/`S|` rows plus the active-ship relaunch path;
  interior loot uses host-validated `loot:<containerId>` with opened ids replicated in `LocalState.looted` and the
  optional `L|` snapshot row; moons are landable destinations for every peer.
- v1.1 Living Frontier is live in co-op: ambient traffic lanes are deterministic from the host-shared world seed,
  system, body and orbit clock on every peer; traffic hails (`hail:<id>,<action>`) are host-validated with outcomes
  written to `LocalState.trafficMessage` and cooldown/ambush timers persisted in optional `J|`/`X|` rows; extractor
  rig selection (`rig:`) replicates through the 11th `T|` column and mixed buffers/carries through extra `B|` fields;
  station collision props are local flight collisions resolved identically on every client.
- Remaining limits: trade is a seeded per-location market (four goods, unlimited supply) with no player-to-player
  credit transfer yet; NPC trader raids are a host-validated action rather than full trader combat AI; station
  collision uses sphere clusters rather than mesh-accurate volumes; stations in interiors are walk-through props;
  passengers do not get a helm/flight HUD aboard another ship; traffic hails are comms-menu actions (no dialogue
  trees, escorts or boardable civilian AI); owned hulls do not fly in formation/escort; loot containers exist on
  player hulls only (NPC ships are not lootable) and yield items only; Cargo Links route only to local outpost
  storage (no multi-hop inter-outpost networks yet); Field Guide progress is derived from state rather than a
  scripted tutorial/quest log; relay traffic is still unencrypted and lobbies have no room password yet.
- Commands and chat are trusted from the host's perspective; add per-player permissions/rate limits and optional
  password-authenticated TLS for public relays.
- Full snapshots at 10 Hz are fine for small sandbox worlds; switch to entity deltas/dirty sets when prop/ship counts
  grow.
- Two-device cross-network play is not reproducible from this single-device environment; relay/LAN/direct paths are
  covered by desktop loopback tests and the on-device smoke install.
