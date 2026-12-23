package com.codyedwin.aurora.game;

import com.codyedwin.aurora.gameplay.input.InputState;
import com.codyedwin.aurora.gameplay.orbit.OrbitTarget;
import com.codyedwin.aurora.gameplay.sim.SurfaceSimulation;
import com.codyedwin.aurora.net.LanDiscovery;
import com.codyedwin.aurora.net.LobbyCode;
import com.codyedwin.aurora.net.NetClient;
import com.codyedwin.aurora.net.NetHost;
import com.codyedwin.aurora.net.Packet;
import com.codyedwin.aurora.sandbox.Item;
import com.codyedwin.aurora.sandbox.Resource;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import com.codyedwin.aurora.sandbox.ShipBlueprint;
import com.codyedwin.aurora.sandbox.ShipModule;
import com.codyedwin.aurora.ui.Palette;
import com.codyedwin.aurora.ui.SandboxHud;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Multiplayer sandbox coordinator shared by the lobby screens and live gameplay. Wraps either a
 * {@link NetHost} (authoritative local world, direct TCP + optional relay registration) or a
 * {@link NetClient} (direct / relay / LAN). All network callbacks are marshalled onto the game
 * thread through a lock-free event queue drained by {@link #tick(float, SurfaceSimulation)}.
 *
 * <p>Replication model: the host owns {@link SandboxWorld} and applies every command (movement,
 * toolgun spawn/remove/explode, shipyard build/unbuild). Full world snapshots are broadcast at
 * 10 Hz while dirty (commands/movement) and to every newly joined player; clients send their own
 * pose ~15 Hz plus commands, then replace their world view with the latest host snapshot.
 */
public final class SandboxSession implements SharedOrbitLink {
    private static final float HOST_BROADCAST_INTERVAL = 0.10f;
    private static final float CLIENT_MOVE_INTERVAL = 0.066f;

    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "starfall-sandbox-io");
        t.setDaemon(true);
        return t;
    });
    private final ConcurrentLinkedQueue<Runnable> events = new ConcurrentLinkedQueue<>();
    private final List<SandboxHud.ChatLine> chat = new ArrayList<>();
    private final Consumer<SandboxHud.ChatLine> chatSink;

    public SandboxWorld world;
    public int localPlayerId = 0;
    public boolean isHost;
    public String lobbyCode = "";
    public String relayAddress;
    public boolean relayOnline;
    public int directPort;
    public boolean creative;
    public String status = "";
    // Async client connect state.
    private volatile boolean connecting;
    private volatile boolean connected;
    private volatile String connectError = "";
    private volatile SandboxWorld pendingWorld;
    private volatile int pendingPlayerId;
    private String pendingRelayInfo = "";
    private boolean pendingRelayOnline;
    private NetHost host;
    private NetClient client;
    private volatile boolean disconnected;
    private float hostStateTimer;
    private float hostPhysicsAccum;
    private float hostOrbitSyncTimer;
    private float clientMoveTimer;
    private final List<SharedOrbitLink.RemoteShip> orbitRemoteShips = new ArrayList<>();
    private boolean hostDirty;
    // LAN browser results (filled on background thread).
    public volatile List<LanDiscovery.LobbyInfo> lanLobbies = List.of();
    private long lastLanScan;

    public SandboxSession(Consumer<SandboxHud.ChatLine> chatSink) {
        this.chatSink = chatSink;
    }

    /** Reads the relay endpoint from -Dstarfall.relay=host:port, else local relay.txt, else loopback:7777. */
    public static String resolveRelayAddress() {
        String prop = System.getProperty("starfall.relay");
        if (prop != null && !prop.isBlank()) {
            return prop.trim();
        }
        try {
            com.badlogic.gdx.files.FileHandle f = com.badlogic.gdx.Gdx.files.local("relay.txt");
            if (f.exists()) {
                String t = f.readString().trim();
                if (!t.isEmpty()) {
                    return t.split("\\s+")[0];
                }
            }
        } catch (RuntimeException ignored) {
        }
        return "127.0.0.1:7777";
    }

    /** Parses "host:port" (default port 7777 when absent). Returns null when malformed. */
    public static int[] parseHostPort(String text, int defaultPort) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.isEmpty()) {
            return null;
        }
        try {
            int colon = t.lastIndexOf(':');
            if (colon < 0) {
                return new int[] {0};
            }
            int port = Integer.parseInt(t.substring(colon + 1));
            if (port <= 0 || port > 65535) {
                return null;
            }
            return new int[] {port};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String hostOf(String address) {
        int colon = address.lastIndexOf(':');
        return colon < 0 ? address.trim() : address.substring(0, colon).trim();
    }

    public static int portOf(String address, int defaultPort) {
        int colon = address.lastIndexOf(':');
        if (colon < 0) {
            return defaultPort;
        }
        try {
            return Integer.parseInt(address.substring(colon + 1).trim());
        } catch (NumberFormatException e) {
            return defaultPort;
        }
    }

    public List<SandboxHud.ChatLine> chat() {
        return chat;
    }

    // ------------------------------------------------------------------ hosting

    /** Offline single-player sandbox: local authoritative world with no sockets. */
    public void startLocal(String hostName, boolean creative) {
        this.isHost = true;
        this.connected = true;
        this.creative = creative;
        this.lobbyCode = "";
        this.relayOnline = false;
        this.world = new SandboxWorld("Vesper Yard", 1867L, creative);
        this.world.hostId = 0;
        this.localPlayerId = 0;
        this.world.join(0, hostName);
        this.status = "Local sandbox";
    }

    /** Creates the authoritative world + direct TCP listener and starts async relay registration. */
    public void startHosting(String hostName, boolean creative, String relayAddr) {
        this.isHost = true;
        this.creative = creative;
        this.relayAddress = relayAddr == null ? "" : relayAddr;
        this.lobbyCode = LobbyCode.generate();
        this.world = new SandboxWorld("Vesper Yard", 1867L, creative);
        this.world.hostId = 0;
        this.localPlayerId = 0;
        this.world.join(0, hostName);
        this.status = "Starting host...";
        NetHost.Listener listener = new NetHost.Listener() {
            @Override
            public void onPlayerJoined(int id, String name) {
                events.add(() -> {
                    world.join(id, name);
                    host.send(id, new Packet(Packet.SNAPSHOT, world.save().getBytes(StandardCharsets.UTF_8)));
                    hostDirty = true;
                    addChatLine(name + " joined the world", Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2]);
                });
            }

            @Override
            public void onPlayerLeft(int id, String name) {
                events.add(() -> {
                    world.removePlayer(id);
                    hostDirty = true;
                    addChatLine(name + " left", Palette.DIM[0], Palette.DIM[1], Palette.DIM[2]);
                });
            }

            @Override
            public void onCommand(int playerId, byte[] command) {
                String cmd = new String(command, StandardCharsets.UTF_8);
                events.add(() -> {
                    if (world.applyCommand(playerId, cmd)) {
                        hostDirty = true;
                    }
                });
            }

            @Override
            public void onChat(int playerId, String text) {
                events.add(() -> {
                    String name = world.players().containsKey(playerId) ? world.players().get(playerId).name : "Player " + playerId;
                    addChatLine(name + ": " + text, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2]);
                });
            }
        };
        host = new NetHost(lobbyCode, "Vesper Yard", world.seed, 8, creative, world.save().getBytes(StandardCharsets.UTF_8), listener);
        try {
            directPort = host.startDirect(7778);
            status = "Direct port " + directPort + " | relay " + relayAddress;
        } catch (Exception e) {
            status = "Direct listener failed: " + e.getMessage();
        }
        // Relay registration is best-effort: LAN/direct play still works without a reachable relay.
        io.submit(() -> {
            try {
                if (relayAddress != null && !relayAddress.isEmpty()) {
                    host.startRelay(hostOf(relayAddress), portOf(relayAddress, 7777));
                    events.add(() -> {
                        relayOnline = true;
                        status = "Relay online (" + relayAddress + ") | direct port " + directPort;
                        addChatLine("Relay registered - friends can join with " + lobbyCode, Palette.GREEN[0], Palette.GREEN[1], Palette.GREEN[2]);
                    });
                }
            } catch (Exception e) {
                events.add(() -> {
                    relayOnline = false;
                    status = "Relay unreachable (" + relayAddress + ") - LAN/direct only, port " + directPort;
                    addChatLine("Relay offline - LAN or direct connect only", Palette.AMBER[0], Palette.AMBER[1], Palette.AMBER[2]);
                });
            }
        });
    }

    /** Marks the lobby host as live so {@link #tick} begins host replication. */
    public void connectAsHost() {
        this.connected = true;
    }

    public void setCreative(boolean creative) {
        this.creative = creative;
        if (world != null) {
            world.creative = creative;
            hostDirty = true;
        }
        if (host != null) {
            host.setCreative(creative);
        }
    }

    public void regenerateCode() {
        // Keep the current listener; a fresh code only applies to a new lobby session.
        if (host != null) {
            host.close();
        }
        lobbyCode = LobbyCode.generate();
        String relay = relayAddress;
        boolean cr = creative;
        String name = world != null && world.players().containsKey(localPlayerId) ? world.players().get(localPlayerId).name : "Host";
        startHosting(name, cr, relay);
    }

    /** Host lobby roster labels (host first). */
    public List<String> rosterLabels() {
        List<String> out = new ArrayList<>();
        if (world == null) {
            return out;
        }
        for (SandboxWorld.Player p : world.players().values()) {
            out.add((p.id == world.hostId ? "* " : "  ") + p.name);
        }
        return out;
    }

    // ------------------------------------------------------------------ joining

    /** Starts an asynchronous direct or relay join; poll {@link #isConnected()} / {@link #error()}. */
    public void startJoin(String address, boolean relay, String relayAddr, String code, String playerName) {
        connecting = true;
        connected = false;
        connectError = "";
        pendingWorld = null;
        this.lobbyCode = LobbyCode.normalize(code);
        this.isHost = false;
        this.relayOnline = relay;
        this.relayAddress = relay ? relayAddr : address;
        io.submit(() -> {
            NetClient.Listener listener = new NetClient.Listener() {
                @Override
                public void onState(byte[] state) {
                    String text = new String(state, StandardCharsets.UTF_8);
                    events.add(() -> {
                        SandboxWorld nw = SandboxWorld.load(text);
                        pendingWorld = nw;
                        if (connected) {
                            world = nw;
                        }
                    });
                }

                @Override
                public void onChat(int playerId, String text) {
                    events.add(() -> {
                        SandboxWorld w = pendingWorld != null ? pendingWorld : world;
                        String name = w != null && w.players().containsKey(playerId) ? w.players().get(playerId).name
                                : (playerId == 0 ? "Host" : "Player " + playerId);
                        addChatLine(name + ": " + text, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2]);
                    });
                }

                @Override
                public void onDisconnected(String reason) {
                    if (connected) {
                        events.add(() -> {
                            disconnected = true;
                            status = "Disconnected: " + (reason == null || reason.isBlank() ? "connection closed" : reason);
                            addChatLine(status, Palette.RED[0], Palette.RED[1], Palette.RED[2]);
                        });
                    }
                }
            };
            NetClient c = new NetClient(listener);
            try {
                if (relay) {
                    String rh = hostOf(relayAddr);
                    int rp = portOf(relayAddr, 7777);
                    c.connectRelay(rh, rp, lobbyCode, playerName);
                } else {
                    c.connectDirect(hostOf(address), portOf(address, 7778), lobbyCode, playerName);
                }
                boolean ok = c.joinBlocking(7000);
                if (!ok) {
                    String reason = c.rejectReason();
                    c.close();
                    connectError = reason == null || reason.isBlank() ? "Join failed" : reason;
                } else {
                    client = c;
                    SandboxWorld w = SandboxWorld.load(new String(c.snapshot(), StandardCharsets.UTF_8));
                    pendingWorld = w;
                    pendingPlayerId = c.playerId();
                    pendingRelayInfo = relay ? relayAddr : address;
                    pendingRelayOnline = relay;
                    events.add(() -> {
                        // A newer snapshot (sent by the host when we joined its roster) may already
                        // have arrived before this completion event ran.
                        world = pendingWorld != null ? pendingWorld : w;
                        localPlayerId = pendingPlayerId;
                        connected = true;
                        disconnected = false;
                        status = "Joined " + lobbyCode;
                    });
                }
            } catch (Exception e) {
                try {
                    c.close();
                } catch (RuntimeException ignored) {
                }
                connectError = "Connect failed: " + e.getMessage();
            }
            connecting = false;
        });
    }

    public boolean isConnecting() {
        return connecting;
    }

    public boolean isConnected() {
        return connected && !disconnected;
    }

    public String error() {
        return connectError;
    }

    public boolean isDisconnected() {
        return disconnected;
    }

    // ------------------------------------------------------------------ per-frame

    /** Drains queued network callbacks, steps props, replicates state. Call on the game thread. */
    public void tick(float dt, SurfaceSimulation localSim, SurfaceScene surface) {
        drainEvents();
        if (world == null || !connected && !isHost) {
            return;
        }
        // Headless/tests without a SurfaceScene use a flat y=0 ground plane.
        SandboxWorld.GroundHeight ground = surface != null ? surface.terrain::height : (x, z) -> 0f;
        if (isHost) {
            hostStateTimer += dt;
            if (localSim != null && world.players().containsKey(localPlayerId)) {
                world.movePlayer(localPlayerId, localSim.player.position.x, localSim.player.position.y,
                        localSim.player.position.z, localSim.player.yawDeg, localSim.player.pitchDeg);
            }
            // Fixed-step physics at real-time rate (independent of the 10 Hz replication interval).
            hostPhysicsAccum = Math.min(0.25f, hostPhysicsAccum + dt);
            while (hostPhysicsAccum >= 0.05f) {
                world.step(0.05f, ground);
                hostPhysicsAccum -= 0.05f;
            }
            // v0.5 gather nodes: host advances respawn timers and marks the world dirty when one returns.
            if (world.stepGather(dt)) {
                hostDirty = true;
            }
            // Shared orbit: advance patrol clock / respawns and keep orbit clock synced while anyone flies.
            world.stepOrbit(dt);
            boolean orbitActive = false;
            for (SandboxWorld.Ship ship : world.ships().values()) {
                if (ship.inOrbit) {
                    orbitActive = true;
                    break;
                }
            }
            if (orbitActive) {
                hostOrbitSyncTimer += dt;
                if (hostOrbitSyncTimer >= 0.25f) {
                    hostOrbitSyncTimer = 0f;
                    hostDirty = true;
                }
            }
            if (hostStateTimer >= HOST_BROADCAST_INTERVAL) {
                hostStateTimer = 0f;
                if (hostDirty) {
                    if (host != null) {
                        host.broadcastState(world.save().getBytes(StandardCharsets.UTF_8));
                    }
                    hostDirty = false;
                }
            }
        } else {
            drainEvents();
            // Client-side orbit clock + gather cooldown prediction; host snapshots correct drift.
            if (world != null) {
                world.orbitTime += dt;
                world.stepGather(dt);
            }
            clientMoveTimer += dt;
            if (clientMoveTimer >= CLIENT_MOVE_INTERVAL && localSim != null && client != null) {
                clientMoveTimer = 0f;
                client.sendCommand(String.format(Locale.ROOT, "move:%.3f,%.3f,%.3f,%.2f,%.2f", localSim.player.position.x,
                        localSim.player.position.y, localSim.player.position.z, localSim.player.yawDeg, localSim.player.pitchDeg));
            }
        }
    }

    /** Applies queued network callbacks immediately (also called at the start of lobby frames). */
    public void drainEvents() {
        Runnable r;
        int guard = 0;
        while ((r = events.poll()) != null && guard++ < 256) {
            r.run();
        }
    }

    /** Applies a host-authoritative command locally (host) or forwards it to the host (client). */
    public boolean submitCommand(String cmd) {
        if (isHost) {
            if (world != null && world.applyCommand(localPlayerId, cmd)) {
                hostDirty = true;
                return true;
            }
            return false;
        }
        if (client != null) {
            client.sendCommand(cmd);
            return true;
        }
        return false;
    }

    public void sendChat(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        String clean = text.length() > 200 ? text.substring(0, 200) : text;
        String name = world != null && world.players().containsKey(localPlayerId) ? world.players().get(localPlayerId).name : "Pathfinder";
        addChatLine(name + ": " + clean, Palette.TEXT[0], Palette.TEXT[1], Palette.TEXT[2]);
        if (isHost && host != null) {
            host.broadcastChatFrom(localPlayerId, clean);
        } else if (client != null) {
            client.sendChat(clean);
        }
    }

    public void addChatLine(String text, float r, float g, float b) {
        SandboxHud.ChatLine line = new SandboxHud.ChatLine(text, r, g, b);
        chat.add(line);
        if (chat.size() > 40) {
            chat.remove(0);
        }
        if (chatSink != null) {
            chatSink.accept(line);
        }
    }

    /** Ages chat lines (called once per frame from the HUD path). */
    public void updateChat(float dt) {
        for (int i = chat.size() - 1; i >= 0; i--) {
            chat.get(i).age += dt;
            if (chat.get(i).age > SandboxHud.CHAT_LIFETIME) {
                chat.remove(i);
            }
        }
    }

    // ---- LAN discovery ----

    public void refreshLan(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastLanScan < 2500) {
            return;
        }
        if (connecting) {
            return;
        }
        lastLanScan = now;
        io.submit(() -> {
            try {
                lanLobbies = LanDiscovery.browse(650);
            } catch (RuntimeException ignored) {
            }
        });
    }

    public List<String> lanLabels() {
        List<String> out = new ArrayList<>();
        for (LanDiscovery.LobbyInfo info : lanLobbies) {
            out.add(String.format(Locale.ROOT, "%-16s  %s  %s  %d/%d  %s", info.host, info.port, info.worldName, info.players + 1, info.capacity, info.code));
        }
        return out;
    }

    public ShipBlueprint localShipBlueprint() {
        if (world == null) {
            return ShipBlueprint.starterShip();
        }
        SandboxWorld.Ship s = world.playerShip(localPlayerId);
        if (s != null && s.blueprint.isValid()) {
            return s.blueprint;
        }
        return ShipBlueprint.starterShip();
    }

    // ------------------------------------------------------------------ SharedOrbitLink (Vesper Orbit)

    @Override
    public void refreshTargets(List<OrbitTarget> out) {
        out.clear();
        if (world == null) {
            return;
        }
        float[] pose = new float[4];
        for (SandboxWorld.OrbitRaider r : world.orbitRaiders().values()) {
            SandboxWorld.orbitRaiderPose(r, world.orbitTime, pose);
            OrbitTarget t = new OrbitTarget(r.id);
            t.x = pose[0];
            t.y = pose[1];
            t.z = pose[2];
            t.yawDeg = pose[3];
            t.hp = r.hp;
            t.maxHp = r.maxHp;
            t.alive = r.alive;
            out.add(t);
        }
    }

    @Override
    public List<SharedOrbitLink.RemoteShip> remoteShips() {
        orbitRemoteShips.clear();
        if (world == null) {
            return orbitRemoteShips;
        }
        for (SandboxWorld.Ship ship : world.ships().values()) {
            if (!ship.inOrbit || ship.ownerId == localPlayerId) {
                continue;
            }
            SharedOrbitLink.RemoteShip rs = new SharedOrbitLink.RemoteShip();
            rs.ownerId = ship.ownerId;
            SandboxWorld.Player owner = world.players().get(ship.ownerId);
            rs.name = owner != null ? owner.name : "Ship " + ship.id;
            rs.x = ship.x;
            rs.y = ship.y;
            rs.z = ship.z;
            rs.yawDeg = ship.yawDeg;
            rs.pitchDeg = ship.pitchDeg;
            rs.rollDeg = ship.rollDeg;
            rs.throttle = ship.throttle;
            rs.blueprint = ship.blueprint;
            orbitRemoteShips.add(rs);
        }
        return orbitRemoteShips;
    }

    @Override
    public void onSharedHit(int targetId, float damage) {
        if (world == null) {
            return;
        }
        if (isHost) {
            if (world.applyOrbitHit(localPlayerId, targetId, damage)) {
                hostDirty = true;
                if (host != null) {
                    host.broadcastState(world.save().getBytes(StandardCharsets.UTF_8));
                    hostDirty = false;
                }
            }
        } else if (client != null) {
            client.sendCommand("orbithit:" + targetId + "," + damage);
        }
    }

    @Override
    public void publishOrbitPose(float x, float y, float z, float yaw, float pitch, float roll, float throttle) {
        submitCommand(String.format(Locale.ROOT, "orbit:%.3f,%.3f,%.3f,%.2f,%.2f,%.2f,%.3f", x, y, z, yaw, pitch, roll, throttle));
    }

    @Override
    public void setInOrbit(boolean inOrbit) {
        if (inOrbit) {
            ensureOrbitShip();
        } else {
            submitCommand("orbitdock");
        }
    }

    @Override
    public int sharedKills() {
        return world != null ? world.orbitKills : 0;
    }

    @Override
    public void ensureOrbitShip() {
        // v0.5: ships are crafted and assembled at STARBASE SHIPWORKS; never grant a free starter.
    }

    /** True when the local player's ship is assembled and valid to launch. */
    public boolean hasFlightReadyShip() {
        return world != null && world.isFlightReady(localPlayerId);
    }

    /** Host-validated gathering command for the nearest node (the host checks range + cooldown). */
    public void gatherNode(int nodeId) {
        submitCommand("gather:" + nodeId);
    }

    /** Requests crafting one recipe from the field fabricator. */
    public void craftRecipe(String recipeId) {
        submitCommand("craft:" + recipeId);
    }

    /** Requests installing a ship system kit at STARBASE SHIPWORKS. */
    public void installModule(ShipModule module) {
        submitCommand("install:" + module.name());
    }

    /** Requests placing a crafted structure kit in front of the player. */
    public void placeStructure(Item item) {
        submitCommand("place:" + item.name());
    }

    public void close() {
        if (host != null) {
            host.close();
            host = null;
        }
        if (client != null) {
            client.close();
            client = null;
        }
        io.shutdownNow();
        connecting = false;
        connected = false;
        disconnected = false;
    }
}
