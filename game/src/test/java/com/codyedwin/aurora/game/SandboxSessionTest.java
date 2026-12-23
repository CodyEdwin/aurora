package com.codyedwin.aurora.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.net.LobbyCode;
import com.codyedwin.aurora.net.RelayServer;
import com.codyedwin.aurora.sandbox.SandboxWorld;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

/**
 * End-to-end multiplayer sandbox test through the real {@link SandboxSession} + Netty stack:
 * host registers with a relay, a client joins by passphrase, spawns and builds via commands, and
 * both sides converge on the replicated {@link SandboxWorld}.
 */
class SandboxSessionTest {
    private static void await(BooleanSupplier condition, String what) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 6000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(15);
        }
        throw new AssertionError("Timed out waiting for: " + what);
    }

    @Test
    void addressesAndHostPortParsing() {
        assertEquals("192.168.2.5", SandboxSession.hostOf("192.168.2.5:7778"));
        assertEquals(7778, SandboxSession.portOf("192.168.2.5:7778", 7777));
        assertEquals(7777, SandboxSession.portOf("relay.example", 7777));
        assertEquals("relay.example", SandboxSession.hostOf("relay.example"));
        assertNotNull(SandboxSession.parseHostPort("host:1234", 7777));
        assertTrue(LobbyCode.normalize("sf-abcd-2345").matches("SF-[A-Z2-9]{4}-[A-Z2-9]{4}"));
    }

    @Test
    void hostStepsPropPhysicsAtRealTimeRate() {
        SandboxSession host = new SandboxSession(null);
        try {
            host.startLocal("Host", true);
            host.connectAsHost();
            assertTrue(host.submitCommand("spawn:cargo_container,3,8.0,5,0"));
            com.codyedwin.aurora.sandbox.SandboxWorld.Prop p = host.world.props().get(1);
            assertNotNull(p);
            for (int i = 0; i < 10; i++) {
                host.tick(0.05f, null, null); // 0.5 s total
            }
            // Free fall for 0.5 s at g=18 drops ~2.25 m; a half-rate 10 Hz step would only drop ~0.56 m.
            assertTrue(p.y < 6.2f, "prop y after 0.5 s = " + p.y);
            assertTrue(p.y > 5.0f, "prop y = " + p.y);
        } finally {
            host.close();
        }
    }

    @Test
    void sharedOrbitLinkSyncsShipsTargetsPoseAndHitsAcrossRelay() throws Exception {
        try (RelayServer relay = new RelayServer().start(0)) {
            String addr = "127.0.0.1:" + relay.port();
            SandboxSession host = new SandboxSession(null);
            SandboxSession guest = new SandboxSession(null);
            try {
                host.startHosting("Hostess", true, addr);
                await(() -> {
                    host.drainEvents();
                    return host.relayOnline;
                }, "host relay online");
                guest.startJoin("", true, addr, host.lobbyCode, "Guest");
                await(() -> {
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    guest.tick(0.05f, null, null);
                    return guest.isConnected() && host.world.players().size() == 2 && guest.world.players().size() == 2;
                }, "guest joined");
                // Both players get flight-ready ships (starter fallback) in the shared world.
                host.ensureOrbitShip();
                guest.ensureOrbitShip();
                await(() -> {
                    host.drainEvents();
                    return host.world.playerShip(guest.localPlayerId) != null && host.world.playerShip(guest.localPlayerId).blueprint.isValid()
                            && host.world.playerShip(host.localPlayerId) != null && host.world.playerShip(host.localPlayerId).blueprint.isValid();
                }, "starter ships created on host");
                // Guest publishes an orbital pose; host marks the ship in orbit and learns the pose.
                guest.publishOrbitPose(12f, 34f, 56f, 90f, 5f, 0f, 0.75f);
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Ship s = host.world.playerShip(guest.localPlayerId);
                    return s != null && s.inOrbit && Math.abs(s.x - 12f) < 0.01f && Math.abs(s.throttle - 0.75f) < 0.01f;
                }, "guest orbit pose applied on host");
                host.publishOrbitPose(-20f, 15f, 80f, 10f, 2f, 0f, 0.4f);
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    SandboxWorld.Ship hs = guest.world.playerShip(host.localPlayerId);
                    SandboxWorld.Ship gs = guest.world.playerShip(guest.localPlayerId);
                    return hs != null && hs.inOrbit && Math.abs(hs.x + 20f) < 0.05f && gs != null && gs.inOrbit;
                }, "orbit snapshots replicated to guest");
                // Remote ship lists are symmetric: each side sees the other ship, not its own.
                await(() -> {
                    boolean hostSeesGuest = host.remoteShips().stream().anyMatch(rs -> rs.ownerId == guest.localPlayerId && rs.name.equals("Guest"));
                    boolean guestSeesHost = guest.remoteShips().stream().anyMatch(rs -> rs.ownerId == host.localPlayerId && rs.name.equals("Hostess"));
                    return hostSeesGuest && guestSeesHost;
                }, "remote ship views");
                // Shared raider targets exist with deterministic ids and positions.
                java.util.List<com.codyedwin.aurora.gameplay.orbit.OrbitTarget> hostTargets = new java.util.ArrayList<>();
                java.util.List<com.codyedwin.aurora.gameplay.orbit.OrbitTarget> guestTargets = new java.util.ArrayList<>();
                host.refreshTargets(hostTargets);
                guest.refreshTargets(guestTargets);
                assertEquals(4, hostTargets.size());
                assertEquals(4, guestTargets.size());
                assertEquals(1, hostTargets.get(0).id);
                assertTrue(hostTargets.get(0).alive);
                assertTrue(hostTargets.get(0).hp > 0f);
                // Guest hit is routed as a host command and replicated back (hp and kill counter).
                guest.onSharedHit(1, 14f);
                await(() -> {
                    host.drainEvents();
                    return host.world.orbitRaiders().get(1).hp <= 28f + 1e-3f;
                }, "shared hit applied on host");
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.world.orbitRaiders().get(1).hp <= 28f + 1e-3f;
                }, "raider hp replicated to guest");
                guest.onSharedHit(1, 500f);
                await(() -> {
                    host.drainEvents();
                    return !host.world.orbitRaiders().get(1).alive && host.sharedKills() == 1;
                }, "kill applied on host");
                host.tick(0.1f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return !guest.world.orbitRaiders().get(1).alive && guest.sharedKills() == 1;
                }, "kill replicated to guest");
                assertFalse(guest.world.applyOrbitHit(guest.localPlayerId, 1, 10f), "dead raider ignores further hits");
                // Docking clears the inOrbit flag on the host and replicates.
                guest.setInOrbit(false);
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Ship s = host.world.playerShip(guest.localPlayerId);
                    return s != null && !s.inOrbit;
                }, "guest dock applied on host");
            } finally {
                guest.close();
                host.close();
            }
        }
    }

    @Test
    void hostAndClientJoinViaRelaySyncSpawnBuildAndChat() throws Exception {
        try (RelayServer relay = new RelayServer().start(0)) {
            String addr = "127.0.0.1:" + relay.port();
            SandboxSession host = new SandboxSession(null);
            SandboxSession guest = new SandboxSession(null);
            try {
                host.startHosting("Hostess", true, addr);
                await(() -> {
                    host.drainEvents();
                    return host.relayOnline;
                }, "host relay registration");
                assertEquals(1, relay.lobbyCount());
                assertTrue(host.lobbyCode.matches("SF-[A-Z2-9]{4}-[A-Z2-9]{4}"), host.lobbyCode);
                guest.startJoin("", true, addr, host.lobbyCode, "Guest");
                await(() -> {
                    guest.drainEvents();
                    host.drainEvents();
                    host.tick(0.05f, null, null);
                    guest.drainEvents();
                    return guest.isConnected() && host.world.players().size() == 2 && guest.world.players().size() == 2;
                }, "guest joined + replicated roster");
                assertTrue(guest.world.players().containsKey(guest.localPlayerId));
                assertEquals(2, guest.world.players().size());
                assertEquals("Guest", guest.world.players().get(guest.localPlayerId).name);

                // Client spawns a prop via a host-authoritative command.
                assertTrue(guest.submitCommand("spawn:cargo_container,3,8,5,30"));
                await(() -> {
                    host.drainEvents();
                    return host.world.props().size() == 1;
                }, "host applied spawn command");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    return guest.world.props().size() == 1;
                }, "spawn snapshot reached client");
                assertEquals("cargo_container", guest.world.props().get(1).model);

                // Client builds ship modules; creative host world accepts for free.
                SandboxWorld.Player guestPlayer = host.world.players().get(guest.localPlayerId);
                int before = guestPlayer.resources.count(com.codyedwin.aurora.sandbox.Resource.COBALT);
                assertTrue(guest.submitCommand("build:0,0,0,COCKPIT"));
                assertTrue(guest.submitCommand("build:0,0,1,ENGINE"));
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Ship s = host.world.playerShip(guest.localPlayerId);
                    return s != null && s.blueprint.moduleCount() == 2;
                }, "host applied shipyard builds");
                assertEquals(before, guestPlayer.resources.count(com.codyedwin.aurora.sandbox.Resource.COBALT), "creative build is free");
                host.tick(0.12f, null, null);
                await(() -> {
                    guest.drainEvents();
                    SandboxWorld.Ship s = guest.world.playerShip(guest.localPlayerId);
                    return s != null && s.blueprint.moduleCount() == 2;
                }, "ship snapshot reached client");
                assertTrue(host.submitCommand("spawn:habitat_dome,9,8,9,0"));
                await(() -> {
                    host.drainEvents();
                    return host.world.props().size() == 2;
                }, "host own command applied");

                // Chat is relayed from guest to host and echoed back to the client.
                guest.sendChat("hello from the guest");
                await(() -> {
                    host.drainEvents();
                    return host.chat().stream().anyMatch(l -> l.text.contains("Guest: hello from the guest"));
                }, "host received guest chat");
                await(() -> {
                    guest.drainEvents();
                    return guest.chat().stream().filter(l -> l.text.contains("hello from the guest")).count() >= 2;
                }, "guest received echoed chat");

                // Movement replication: the host applies guest move commands into its world.
                guest.submitCommand("move:12.5,7.25,-3.5,90,5");
                await(() -> {
                    host.drainEvents();
                    SandboxWorld.Player p = host.world.players().get(guest.localPlayerId);
                    return p != null && Math.abs(p.x - 12.5f) < 0.01f && Math.abs(p.yawDeg - 90f) < 0.01f;
                }, "movement command applied on host");

                // Wrong passphrase is rejected without disturbing the running lobby.
                SandboxSession intruder = new SandboxSession(null);
                try {
                    intruder.startJoin("", true, addr, "SF-XXXX-YYYY", "Mallory");
                    await(() -> !intruder.isConnecting(), "intruder join finished");
                    assertFalse(intruder.isConnected());
                    assertTrue(intruder.error().toLowerCase().contains("code") || intruder.error().toLowerCase().contains("lobby"),
                            "reject reason: " + intruder.error());
                } finally {
                    intruder.close();
                }
                assertTrue(guest.isConnected(), "existing client still connected");
            } finally {
                guest.close();
                host.close();
            }
        }
    }
}
