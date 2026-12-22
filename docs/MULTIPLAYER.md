# Multiplayer — Sandbox Protocol (v0.3.0)

Starfall's v0.3.0 milestone turns the game into a **multiplayer sandbox**: host a shared Vesper world and let
friends join by passphrase — over the internet through a relay (no port forwarding), on the same Wi-Fi via LAN
discovery, or by direct IP. The host is authoritative for the world; clients receive snapshots and send commands.

> **Status:** the transport, lobby, relay, LAN discovery, authoritative world state, remote players, props, chat and
> shipyard builds are implemented and covered by real-socket loopback tests. Orbit flight is currently instanced per
> player (ships are stored in the shared world and launched from the surface pad, but two players do not see each
> other's orbit instance yet). Passphrases gate lobby entry; traffic is **not encrypted** yet.

## Modules

| Module | Responsibility |
| --- | --- |
| `engine:net` | Netty 4.1 transport: `Packet`/`PacketCodec` (length-prefixed frames), `LobbyCode` (`SF-XXXX-XXXX`), `NetHost` (direct TCP server + relay-host registration, join validation, roster, snapshot/state broadcast, commands, chat), `NetClient` (direct + relay), `RelayServer` (passphrase rendezvous relay), `LanDiscovery` (UDP beacons). |
| `tools:relay` | Standalone relay server entry point (`RelayMain`): `./gradlew :tools:relay:run --args="7777"`. |
| `engine:sandbox` | Pure-logic shared world: `SandboxWorld` (players, props with gravity/bounce, ships, permissions, commands, `save()`/`load()` snapshots), `ShipBlueprint`/`ShipModule`/`Resource`. |
| `game/SandboxSession` | Multiplayer coordinator: owns `NetHost`/`NetClient`, marshals Netty callbacks onto the game thread, runs host replication (~10 Hz when dirty) and client pose uploads (~15 Hz), chat, commands, LAN refresh. |
| `engine:ui/SandboxScreens` | Main menu, host lobby (join code, relay/direct status, roster, creative toggle), join lobby (passphrase entry + LAN list), direct connect. |

## Joining a world

1. **Host Game (Multiplayer)** on the main menu → the host lobby shows a generated code like `SF-K7X2-9Q4M`, the
   relay status and the direct TCP port (default 7778). `C` toggles creative/survival, `R` generates a new lobby,
   `Enter` starts the world.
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
  `build:x,y,z,MODULE`, `unbuild:x,y,z`) sent over the `COMMAND` packet.
- **Lobby handshake:** `JOIN_REQUEST {name, code}` → `JOIN_ACCEPT {playerId, worldName, seed, capacity, creative}`
  + `SNAPSHOT` (full deterministic `SandboxWorld.save()` text), or `JOIN_REJECT {reason}` for a wrong code or a full
  lobby. `NetHost` drops rejected relay slots without closing the shared relay link.
- **State snapshots:** `SandboxWorld.save()` is a deterministic text snapshot (`SANDBOX1` header, players with
  resources, props with physics state, ships with serialized blueprints). The host broadcasts a fresh snapshot at
  10 Hz whenever the world is dirty (commands, joins, host movement) and immediately after each accepted command.
  Clients replace their world view with the latest snapshot.
- **Movement:** clients send `move:` commands at ~15 Hz from their local `SurfaceSimulation` player pose; the host
  applies them to its world. The host's own pose is written directly before each replication tick.
- **Remote rendering:** the host and clients draw other players as Pathfinder avatars (feet origin, facing -yaw)
  with projected name tags; props are drawn from replicated `SandboxWorld.Props`; the local player's built ship is
  assembled from module GLBs in orbit.
- **Chat:** `CHAT` frames carry `playerId + text`; the host attributes names from its roster and broadcasts to
  everyone (the sender sees the line once from the host echo; host lines are added locally and broadcast).
- **Threading:** all Netty callbacks enqueue `Runnable`s into a `ConcurrentLinkedQueue`, drained on the game/render
  thread by `SandboxSession.drainEvents()`/`tick()`. No GL/UI calls happen on Netty threads.

## Sandbox gameplay hooks

- `B` opens the shipyard (blueprint edits are submitted as host commands and replicated).
- `G` cycles the toolgun (`OFF → SPAWN → REMOVE → EXPLODE`), `R` cycles the spawn prop, `LMB` applies the tool
  (aim point = terrain ray-march up to 26 m). Toolgun mode holsters the VK-7 so firing doesn't conflict.
- `Enter` opens chat (`Enter` sends, `Esc` cancels; hardware input is disabled while typing so WASD doesn't move).
- `E` uses the Aurora-7 pad to launch into orbit with your built ship (or the starter Aurora-7 if your blueprint is
  incomplete); in orbit `E` at the dock beacon or `Esc` returns to the outpost.
- `Esc → Save` writes `saves/sandbox_slot1.txt` (deterministic `SandboxWorld.save()` snapshot).

## Tests & verification

- `engine:net/NetSessionTest` (5 tests, real TCP loopback): lobby code format/normalization; direct host + 2 clients
  with roster/snapshot/state/chat/commands; wrong-code and full-lobby rejection; relay host + 2 clients through
  `RelayServer`; LAN beacon round-trip.
- `game/SandboxSessionTest` (3 tests): parses addresses; verifies host prop physics runs at real time via fixed 0.05 s substeps; starts a real `RelayServer`, hosts with `SandboxSession`,
  joins with a second `SandboxSession`, verifies roster/snapshot convergence, guest spawn + build commands applied on
  the host and replicated back, host commands, chat both ways, movement replication and wrong-code rejection without
  disturbing the lobby.
- Real device: APK installs and runs on the rooted moto g play 2026 (Mali-G57 MC2); host/join paths share the same
  Netty code tested on desktop loopback. On-device two-phone play is not reproducible from this single-device
  environment — run `tools:relay` on a reachable host and use Join Lobby from a second device to play.

## Known limitations / next steps (v0.4+)

- Orbit instances are per-player; shared orbit entities (other ships, co-op raiders) come with the v0.4 flight pass.
- Commands and chat are trusted from the host's perspective; add per-player permissions/rate limits and optional
  password-authenticated TLS for public relays.
- Full snapshots at 10 Hz are fine for small sandbox worlds; switch to entity deltas/dirty sets when prop/ship counts
  grow.
